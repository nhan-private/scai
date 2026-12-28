package app.scai.core.transfer

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.exifinterface.media.ExifInterface
import app.scai.core.camera.CameraSession
import app.scai.core.camera.Capability
import app.scai.core.camera.ConnectionKind
import app.scai.core.camera.CaptureReceiver
import app.scai.core.camera.IncomingFile
import app.scai.core.camera.IncomingHandle
import app.scai.core.camera.MediaKind
import app.scai.core.camera.RemoteMediaItem
import app.scai.core.camera.TransferOrigin
import app.scai.core.error.ErrorMapper
import app.scai.core.error.UserFacingException
import app.scai.core.log.ScaiLog
import app.scai.settings.CameraSaveTarget
import app.scai.settings.FormatFilter
import app.scai.settings.SettingsRepository
import app.scai.settings.StorageDestination
import app.scai.settings.TransferSettings
import app.scai.settings.TransferSize
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.ConcurrentLinkedDeque

data class TransferSummary(
    val active: Int = 0,
    val queued: Int = 0,
    val failed: Int = 0,
    val savedThisSession: Int = 0,
    val bytesPerSecond: Long = 0,
    val currentName: String? = null,
    val currentProgress: Float = 0f,
    /**
     * A photo is being received from the camera right now (remote capture or a photo taken with
     * the camera's own shutter). On PTP connections the download shares the link with live view,
     * so live view pauses until it finishes (Phase 08 P8-K1, measured in the simulator).
     */
    val cameraPhotoDownloading: Boolean = false,
)

/**
 * Receives every file the camera produces and every card import, and turns it into a verified
 * file in Android storage. A transfer is only marked SAVED after:
 *  - the received byte count equals the size announced by the camera,
 *  - the file's signature matches its type (JPEG SOI/EOI, TIFF/ARW header, ftyp box, TS sync),
 *  - the size stored by Android equals the bytes written,
 *  - and the item was published (MediaStore IS_PENDING cleared / file renamed from .part).
 * Duplicates are detected by camera identity + name + size + capture id, and by SHA-256.
 */
class TransferManager(
    private val settingsRepo: SettingsRepository,
    private val db: TransferDatabase,
    private val writer: MediaWriter,
    private val scope: CoroutineScope,
    /** Free bytes at the destination, or null when unknown (test hook; defaults to [MediaWriter.availableBytes]). */
    private val freeSpace: (TransferSettings) -> Long? = writer::availableBytes,
) : CaptureReceiver {

    private val records = ConcurrentHashMap<Long, TransferRecord>()
    private val _items = MutableStateFlow<List<TransferRecord>>(emptyList())
    val items: StateFlow<List<TransferRecord>> = _items
    private val _summary = MutableStateFlow(TransferSummary())
    val summary: StateFlow<TransferSummary> = _summary
    private val _saved = MutableSharedFlow<TransferRecord>(extraBufferCapacity = 32)
    /** Emits every verified, published file (drives capture confirmation and library refresh). */
    val saved = _saved.asSharedFlow()

    private data class CardJob(val recordId: Long, val item: RemoteMediaItem, val serial: String)
    private val queue = ConcurrentLinkedDeque<CardJob>()
    private val jobsById = ConcurrentHashMap<Long, CardJob>()
    private val wake = Channel<Unit>(Channel.CONFLATED)
    private val cancelled = ConcurrentHashMap.newKeySet<Long>()
    @Volatile var session: CameraSession? = null
        set(value) {
            field = value
            wake.trySend(Unit)
            if (value != null) scope.launch(Dispatchers.IO) { runCatching { resumeInterrupted(value) }.onFailure { ScaiLog.w(TAG, "Resume failed", it) } }
        }
    private val _notices = MutableSharedFlow<String>(extraBufferCapacity = 16)
    /** User-facing notes about captures that were not saved as configured (skipped, saved elsewhere). */
    val notices = _notices.asSharedFlow()
    @Volatile private var lastSkipNotice = 0L
    private var savedThisSession = 0
    @Volatile private var lastEmit = 0L

    private val settings: TransferSettings get() = settingsRepo.current.transfer

    private val startedAt = System.currentTimeMillis()

    init {
        scope.launch(Dispatchers.IO) {
            // Partial files left by a previous run that was killed mid-transfer (never published). The clock that dates files
            // runs a few milliseconds behind, so a file of this run could look older than its start: leave the last seconds alone.
            runCatching { writer.cleanupOrphans(before = startedAt - 2_000) }.onFailure { ScaiLog.w(TAG, "Orphan cleanup failed", it) }
            inList {
                db.failInterrupted(before = startedAt, reason = INTERRUPTED)
                // In-memory records are always newer than the stored history: a transfer that started
                // while the history was loading must not be overwritten by its older database row.
                db.recent(400).forEach { records.putIfAbsent(it.id, it) }
            }
            emit(force = true)
            worker()
        }
    }

    // ------------------------------------------------------------------ state

    /** SCAI's own list lies on the phone too. When not a byte is left there, copying goes on without it, and nothing closes the app. */
    private fun <T> inList(block: () -> T): T? = runCatching(block).onFailure { ScaiLog.w(TAG, "The list of transfers could not be used", it) }.getOrNull()

    /**
     * Records a state change. Every state change is published immediately; only byte-progress
     * updates ([emit] without force) are throttled. (Throttling state changes too could drop a
     * final SKIPPED/DUPLICATE state from the UI: the throttle has no trailing emit.)
     */
    private fun put(r: TransferRecord, persist: Boolean = true) {
        val u = r.copy(updatedAt = System.currentTimeMillis())
        records[u.id] = u
        if (persist) inList { db.update(u) }
        emit(force = true)
    }

    /**
     * Publishes a snapshot of [records]. Synchronised: emitters run on several threads (camera
     * download, queue worker, history load), and an unsynchronised snapshot could overwrite a
     * newer state with an older one (e.g. FAILED replaced by RECEIVING).
     */
    @Synchronized
    private fun emit(force: Boolean = false) {
        val now = System.nanoTime()
        if (!force && now - lastEmit < 80_000_000L) return
        lastEmit = now
        val list = records.values.sortedByDescending { it.id }.take(400)
        _items.value = list
        val active = list.filter { it.state == TransferState.RECEIVING || it.state == TransferState.VERIFYING }
        val cur = active.firstOrNull()
        _summary.value = TransferSummary(
            active = active.size,
            queued = list.count { it.state == TransferState.QUEUED },
            failed = list.count { it.state == TransferState.FAILED },
            savedThisSession = savedThisSession,
            bytesPerSecond = active.sumOf { it.speed },
            currentName = cur?.name,
            currentProgress = cur?.progress ?: 0f,
            cameraPhotoDownloading = active.any { it.origin == TransferOrigin.REMOTE_CAPTURE || it.origin == TransferOrigin.AUTO_IMPORT },
        )
    }

    private fun accepts(kind: MediaKind, name: String, s: TransferSettings): Pair<Boolean, String?> {
        if (kind == MediaKind.VIDEO && !s.transferVideos) return false to "Saving movies is off"
        val isJpegLike = kind == MediaKind.PHOTO
        return when (s.formatFilter) {
            FormatFilter.ALL -> true to null
            FormatFilter.JPEG_ONLY -> if (kind == MediaKind.RAW) false to "Only JPEG files are saved" else true to null
            FormatFilter.RAW_ONLY -> if (isJpegLike) false to "Only RAW files are saved" else true to null
        }.also { if (name.isEmpty()) ScaiLog.w(TAG, "empty name") }
    }

    // ------------------------------------------------------------------ capture path (CaptureReceiver)

    override fun open(request: IncomingFile): IncomingHandle {
        val s = settings
        val base = TransferRecord(
            name = request.name, kind = request.kind, origin = request.origin,
            cameraModel = request.camera.model, cameraSerial = request.camera.serial, sourceId = request.sourceId,
            expectedSize = request.expectedSize, state = TransferState.RECEIVING, reducedPostview = request.reducedPostview,
            retryable = false,
        )
        val (accepted, filterReason) = accepts(request.kind, request.name, s)
        val isCapture = request.origin == TransferOrigin.REMOTE_CAPTURE || request.origin == TransferOrigin.AUTO_IMPORT
        val skipReason: String? = when {
            isCapture && !autoTransferAllowed(s, request.connection) -> autoTransferOffReason(s, request.connection)
            !accepted -> filterReason
            request.kind == MediaKind.RAW && s.size == TransferSize.OPTIMIZED_PREVIEW -> "RAW files are not saved while “Small copy” is chosen"
            else -> null
        }
        // A file the camera did not keep (save destination "phone only") is never discarded:
        // after it is drained from the camera's buffer, this is the only copy in existence.
        var keptNote: String? = null
        if (skipReason != null) {
            if (!request.onlyCopy) {
                ScaiLog.i(TAG, "Skipped ${request.name}: $skipReason")
                if (request.origin == TransferOrigin.REMOTE_CAPTURE) noticeSkipped(skipReason)
                return Discard(db.insert(base.copy(state = TransferState.SKIPPED, error = skipReason)).also { put(it, false) })
            }
            keptNote = "Saved anyway, because the camera kept no copy of this file."
            ScaiLog.w(TAG, "Keeping ${request.name} despite filter ($skipReason) — camera has no copy")
        }
        inList { db.findSaved(request.camera.serial, request.name, request.expectedSize, request.sourceId) }?.takeIf { writer.exists(it.destUri) }?.let { prev ->
            return Discard(db.insert(base.copy(state = TransferState.DUPLICATE, destUri = prev.destUri, destLabel = prev.destLabel,
                error = "Already on this phone")).also { put(it, false) })
        }
        storageShortfall(s, request.expectedSize, forceOriginal = keptNote != null)?.let { why ->
            if (request.onlyCopy) {
                // Never read the only copy into nothing: leave it in the camera's buffer. The camera
                // keeps it until it is downloaded (SCAI retries with back-off), and the user is told.
                noticeOnce("$why The photo waits in the camera until there is room.")
                throw InsufficientStorageException(why)
            }
            ScaiLog.w(TAG, "Not saved (${request.name}): $why")
            if (request.origin == TransferOrigin.REMOTE_CAPTURE || request.origin == TransferOrigin.AUTO_IMPORT) noticeOnce("$why The photo stays on the memory card.")
            return Discard(db.insert(base.copy(state = TransferState.FAILED, error = "$why It stays on the memory card.", retryable = false)).also { put(it, false) })
        }
        val record = db.insert(base.copy(error = keptNote))
        put(record, false)
        return try {
            Live(record, s, forceOriginal = keptNote != null, fallback = isCapture)
        } catch (e: Throwable) {
            ScaiLog.e(TAG, "Could not store ${record.name}", e)
            put(record.copy(state = TransferState.FAILED, error = ErrorMapper.map(e, fallback = ErrorMapper.FILE).message))
            Discard(record, failed = true)
        }
    }

    /** Auto Transfer as configured: master switch, then per link (USB / Wi-Fi). */
    private fun autoTransferAllowed(s: TransferSettings, link: ConnectionKind?): Boolean = s.autoTransfer && when {
        link == null -> true
        link.isUsb -> s.overUsb
        link.isWifi -> s.overWifi
        else -> true
    }

    private fun autoTransferOffReason(s: TransferSettings, link: ConnectionKind?): String =
        if (!s.autoTransfer) "Saving right after shooting is off" else "Saving over ${if (link?.isUsb == true) "USB" else "Wi-Fi"} is off"

    /**
     * Null when the destination has room for [expected] bytes plus a reserve, otherwise the reason.
     * Unknown free space (chosen folder) or unknown size never blocks a transfer.
     */
    private fun storageShortfall(s: TransferSettings, expected: Long, forceOriginal: Boolean = false): String? {
        val free = freeSpace(s) ?: return null
        val size = expected.coerceAtLeast(0) // "4 GB or more" counts as 4 GB
        // Optimized preview keeps a temporary original in cache plus a small JPEG: same need.
        val need = size + STORAGE_RESERVE_BYTES
        if (free >= need) return null
        ScaiLog.w(TAG, "Storage: $free B free, $need B needed (forceOriginal=$forceOriginal)")
        return "$NOT_ENOUGH_STORAGE (${formatMb(free)} free, ${formatMb(need)} needed)."
    }

    private fun formatMb(b: Long) = "%.0f MB".format(java.util.Locale.US, b / 1_048_576.0)

    @Volatile private var lastStorageNotice = 0L
    private fun noticeOnce(msg: String) {
        val now = System.currentTimeMillis()
        if (now - lastStorageNotice < 30_000) return
        lastStorageNotice = now
        _notices.tryEmit(msg)
    }

    private fun noticeSkipped(reason: String) {
        val now = System.currentTimeMillis()
        if (now - lastSkipNotice < 3000) return // RAW+JPEG / bursts: one notice
        lastSkipNotice = now
        _notices.tryEmit("The photo stays on the memory card. $reason.")
    }

    /**
     * Opens the configured destination. For captures, if it cannot be opened (folder permission
     * revoked, OEM MediaStore refusal), the photo is saved to SCAI's private library instead of
     * being lost: once drained from the camera's buffer there may be no other copy.
     */
    private fun createTarget(s: TransferSettings, name: String, kind: MediaKind, fallback: Boolean): Pair<WriteTarget, String?> {
        return try {
            writer.create(s, name, kind) to null
        } catch (e: Exception) {
            if (!fallback || s.destination == StorageDestination.SCAI_PRIVATE) throw e
            ScaiLog.w(TAG, "Destination failed for $name; saving to SCAI library instead", e)
            val note = "The chosen place could not be used, so the file was kept in SCAI."
            _notices.tryEmit(note)
            writer.create(s.copy(destination = StorageDestination.SCAI_PRIVATE), name, kind) to note
        }
    }

    private inner class Discard(private val record: TransferRecord, failed: Boolean = false) : IncomingHandle {
        override val keep = false
        override val output: OutputStream = object : OutputStream() {
            override fun write(b: Int) {}
            override fun write(b: ByteArray, off: Int, len: Int) {}
        }
        override fun progress(bytes: Long, total: Long) {}
        override fun complete(bytesWritten: Long) { if (record.state.isActive) put(record.copy(state = TransferState.SKIPPED)) }
        override fun fail(reason: String) {}
        init { if (failed) ScaiLog.w(TAG, "Discarding after failure: ${record.name}") }
    }

    private inner class Live(
        private var record: TransferRecord,
        private val s: TransferSettings,
        forceOriginal: Boolean = false,
        private val fallback: Boolean = false,
    ) : IncomingHandle {
        private val previewMode = !forceOriginal && s.size == TransferSize.OPTIMIZED_PREVIEW && record.kind == MediaKind.PHOTO
        private val temp: File? = if (previewMode) writer.tempFile(record.name) else null
        private val opened: Pair<WriteTarget, String?>? = if (previewMode) null else createTarget(s, record.name, record.kind, fallback)
        private val target: WriteTarget? = opened?.first
        private val verifying = VerifyingOutputStream(temp?.let { FileOutputStream(it).buffered(256 * 1024) } ?: target!!.output)
        override val keep = true
        override val output: OutputStream get() = verifying
        private var t0 = System.nanoTime()
        private var lastBytes = 0L

        init {
            val note = listOfNotNull(record.error, opened?.second).joinToString(" ").ifEmpty { null }
            record = record.copy(destLabel = target?.label, error = note); put(record, false)
        }

        override fun progress(bytes: Long, total: Long) {
            val now = System.nanoTime()
            val dt = now - t0
            val speed = if (dt > 250_000_000L) ((bytes - lastBytes) * 1_000_000_000L / dt).also { t0 = now; lastBytes = bytes } else record.speed
            record = record.copy(bytes = bytes, expectedSize = if (record.expectedSize > 0) record.expectedSize else total, speed = speed)
            records[record.id] = record
            emit()
        }

        override fun complete(bytesWritten: Long) {
            record = finishVerification(record, verifying, target, temp, s, fallback)
        }

        override fun fail(reason: String) {
            runCatching { verifying.close() }
            target?.abort(); temp?.delete()
            val hint = if (record.origin == TransferOrigin.REMOTE_CAPTURE &&
                settingsRepo.current.transfer.cameraSaveTarget == CameraSaveTarget.PHONE_AND_CARD
            ) " The original is still on the memory card. Copy it from Library → Camera." else ""
            put(record.copy(state = TransferState.FAILED, error = reason + hint, bytes = verifying.count))
        }
    }

    // ------------------------------------------------------------------ verification & publish

    private fun finishVerification(
        rec: TransferRecord, v: VerifyingOutputStream, target: WriteTarget?, temp: File?, s: TransferSettings,
        fallback: Boolean = false,
    ): TransferRecord {
        var record = rec.copy(state = TransferState.VERIFYING, bytes = v.count)
        put(record, false)
        try {
            v.flush(); v.close()
            val expected = record.expectedSize
            if (!SizeCheck.complete(v.count, expected)) {
                ScaiLog.w(TAG, "Incomplete ${record.name}: ${v.count} of $expected bytes")
                throw UserFacingException(INCOMPLETE)
            }
            if (!SizeCheck.exact(expected)) v.missingMovieBytes(record.name)?.let { missing ->
                ScaiLog.w(TAG, "Incomplete ${record.name}: its own structure names $missing bytes more than the ${v.count} that came")
                throw UserFacingException(INCOMPLETE)
            }
            FormatCheck.check(record.name, v.head, v.tail(), v.count)?.let { why ->
                ScaiLog.w(TAG, "Check failed for ${record.name}: $why")
                throw UserFacingException(DAMAGED)
            }
            val hash = v.sha256()
            inList { db.findByHash(hash, record.id) }?.takeIf { writer.exists(it.destUri) }?.let { prev ->
                target?.abort(); temp?.delete()
                record = record.copy(state = TransferState.DUPLICATE, sha256 = hash, destUri = prev.destUri, destLabel = prev.destLabel, error = "The same file is already on this phone")
                put(record); return record
            }
            val (uri, label, name) = if (temp != null) {
                savePreview(temp, record, s, fallback)
            } else {
                val stored = target!!.storedSize()
                if (stored >= 0 && stored != v.count) {
                    ScaiLog.w(TAG, "Storage reports $stored bytes for ${record.name}, expected ${v.count}")
                    throw UserFacingException(NOT_WRITTEN)
                }
                Triple(target.publish().toString(), target.label, record.name)
            }
            val notes = listOfNotNull(
                if (record.reducedPostview) "Small copy: the camera did not send the original." else null,
                rec.error,
            )
            record = record.copy(state = TransferState.SAVED, sha256 = hash, destUri = uri, destLabel = label,
                savedName = name, preview = temp != null, error = notes.joinToString(" ").ifEmpty { null })
            savedThisSession++
            ScaiLog.i(TAG, "Saved ${record.name} (${v.count} B) → $label")
            put(record)
            _saved.tryEmit(record)
            return record
        } catch (e: Throwable) { // too little memory for a small copy is no Exception
            ScaiLog.e(TAG, "Verification failed for ${record.name}", e)
            target?.abort(); temp?.delete()
            record = record.copy(state = TransferState.FAILED, error = ErrorMapper.map(e, fallback = ErrorMapper.FILE).message)
            put(record)
            return record
        }
    }

    /** Optimized preview: verified original (in cache) → 2048 px JPEG with EXIF → destination. */
    private fun savePreview(temp: File, rec: TransferRecord, s: TransferSettings, fallback: Boolean = false): Triple<String, String, String> {
        try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(temp.path, bounds)
            var sample = 1
            while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= 2048) sample *= 2
            val bmp = BitmapFactory.decodeFile(temp.path, BitmapFactory.Options().apply { inSampleSize = sample })
                ?: throw UserFacingException("The small copy could not be made. The original stays on the memory card.")
            val scale = 2048f / maxOf(bmp.width, bmp.height)
            val scaled = if (scale < 1f) Bitmap.createScaledBitmap(bmp, (bmp.width * scale).toInt(), (bmp.height * scale).toInt(), true) else bmp
            val out = writer.tempFile("preview.jpg")
            FileOutputStream(out).use { scaled.compress(Bitmap.CompressFormat.JPEG, 92, it) }
            runCatching {
                val src = ExifInterface(temp.path); val dst = ExifInterface(out.path)
                listOf(ExifInterface.TAG_DATETIME_ORIGINAL, ExifInterface.TAG_DATETIME, ExifInterface.TAG_MAKE, ExifInterface.TAG_MODEL,
                    ExifInterface.TAG_ORIENTATION, ExifInterface.TAG_F_NUMBER, ExifInterface.TAG_EXPOSURE_TIME,
                    ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY, ExifInterface.TAG_FOCAL_LENGTH, ExifInterface.TAG_LENS_MODEL)
                    .forEach { tag -> src.getAttribute(tag)?.let { dst.setAttribute(tag, it) } }
                dst.saveAttributes()
            }
            val name = rec.name.substringBeforeLast('.') + "_preview.jpg"
            val t = createTarget(s, name, MediaKind.PHOTO, fallback).first
            val v = VerifyingOutputStream(t.output)
            try {
                out.inputStream().use { it.copyTo(v, 256 * 1024) }
                v.close()
                if (FormatCheck.check(name, v.head, v.tail(), v.count) != null || (t.storedSize() >= 0 && t.storedSize() != v.count)) {
                    throw UserFacingException(NOT_WRITTEN)
                }
                return Triple(t.publish().toString(), t.label, name)
            } catch (e: Throwable) { t.abort(); throw e } finally { out.delete() }
        } finally {
            temp.delete()
        }
    }

    // ------------------------------------------------------------------ card imports (queue)

    /** True when [item] from camera [serial] was saved before and the saved copy still exists. */
    fun wasSaved(serial: String, item: RemoteMediaItem): Boolean =
        inList { db.findSaved(serial, item.name, item.size, cardSourceId(item)) }?.let { writer.exists(it.destUri) } == true

    /** Queues files on the camera card for import. Returns the number queued (duplicates excluded). */
    fun enqueue(items: List<RemoteMediaItem>, origin: TransferOrigin): Int {
        val cam = session?.identity ?: return 0
        val s = settings
        var n = 0
        for (item in items) {
            val sourceId = cardSourceId(item)
            val (ok, why) = accepts(item.kind, item.name, s)
            if (!ok && origin != TransferOrigin.CARD_IMPORT) continue
            val prev = inList { db.findSaved(cam.serial, item.name, item.size, sourceId) }
            if (prev != null && writer.exists(prev.destUri)) {
                if (origin == TransferOrigin.CARD_IMPORT) {
                    put(db.insert(TransferRecord(name = item.name, kind = item.kind, origin = origin, cameraModel = cam.model,
                        cameraSerial = cam.serial, sourceId = sourceId, expectedSize = item.size, state = TransferState.DUPLICATE,
                        destUri = prev.destUri, destLabel = prev.destLabel, error = "Already on this phone")), false)
                }
                continue
            }
            if (records.values.any { it.state.isActive && it.sourceId == sourceId && it.cameraSerial == cam.serial }) continue
            val r = db.insert(TransferRecord(name = item.name, kind = item.kind, origin = origin, cameraModel = cam.model,
                cameraSerial = cam.serial, sourceId = sourceId, expectedSize = item.size, state = TransferState.QUEUED, retryable = true,
                error = why))
            put(r, false)
            val job = CardJob(r.id, item, cam.serial)
            jobsById[r.id] = job
            queue.add(job)
            n++
        }
        wake.trySend(Unit)
        return n
    }

    private suspend fun worker() {
        while (scope.isActive) {
            withTimeoutOrNull(1000) { wake.receive() }
            while (scope.isActive) {
                if (settings.paused) break
                val job = queue.pollFirst() ?: break
                val rec = records[job.recordId] ?: continue
                if (job.recordId in cancelled) { put(rec.copy(state = TransferState.CANCELLED)); cancelled.remove(job.recordId); continue }
                val sess = session
                if (sess == null || sess.identity.serial != job.serial) {
                    put(rec.copy(state = TransferState.FAILED, error = DISCONNECTED))
                    continue
                }
                runJob(sess, job, rec)
            }
        }
    }

    private suspend fun runJob(sess: CameraSession, job: CardJob, rec0: TransferRecord) {
        val s = settings
        var rec = rec0.copy(state = TransferState.RECEIVING, attempts = rec0.attempts + 1, bytes = 0, error = null)
        put(rec)
        val previewMode = s.size == TransferSize.OPTIMIZED_PREVIEW && rec.kind == MediaKind.PHOTO
        var target: WriteTarget? = null
        var temp: File? = null
        try {
            storageShortfall(s, job.item.size)?.let { throw InsufficientStorageException(it) }
            if (previewMode) temp = writer.tempFile(rec.name) else target = writer.create(s, rec.name, rec.kind, job.item.dateMillis)
            rec = rec.copy(destLabel = target?.label)
            val v = VerifyingOutputStream(temp?.let { FileOutputStream(it).buffered(256 * 1024) } ?: target!!.output) {
                job.recordId in cancelled || settings.paused
            }
            var t0 = System.nanoTime(); var b0 = 0L
            sess.download(job.item, v) { written, total ->
                val now = System.nanoTime()
                if (now - t0 > 300_000_000L) {
                    rec = rec.copy(speed = (written - b0) * 1_000_000_000L / (now - t0)); t0 = now; b0 = written
                }
                rec = rec.copy(bytes = written, expectedSize = if (rec.expectedSize > 0) rec.expectedSize else total)
                records[rec.id] = rec; emit()
            }
            finishVerification(rec, v, target, temp, s)
        } catch (e: Throwable) {
            target?.abort(); temp?.delete()
            when {
                e is InsufficientStorageException -> put(rec.copy(state = TransferState.FAILED, bytes = 0, attempts = rec.attempts - 1,
                    error = "${e.message} Free some space, then try again."))
                job.recordId in cancelled -> { cancelled.remove(job.recordId); put(rec.copy(state = TransferState.CANCELLED, error = null)) }
                settings.paused -> { put(rec.copy(state = TransferState.QUEUED, bytes = 0, error = "Paused")); queue.addFirst(job) }
                // The link dropped: keep the job for automatic resume on reconnect (no retry used).
                session?.identity?.serial != job.serial || session !== sess ->
                    put(rec.copy(state = TransferState.FAILED, bytes = 0, attempts = rec.attempts - 1, error = DISCONNECTED))
                rec.attempts < s.maxRetries -> {
                    put(rec.copy(state = TransferState.QUEUED, error = "Trying again. ${ErrorMapper.map(e, fallback = ErrorMapper.FILE).message}"))
                    delay(1500L * rec.attempts)
                    queue.addFirst(job)
                }
                else -> put(rec.copy(state = TransferState.FAILED, error = ErrorMapper.map(e, fallback = ErrorMapper.FILE).message))
            }
        }
    }

    fun retry(id: Long) {
        val rec = records[id] ?: return
        val job = jobsById[id]
        if (job == null) {
            // Job lost (app restarted): look the file up on the card again.
            if (rec.retryable) {
                scope.launch(Dispatchers.IO) {
                    val sess = session
                    val n = if (sess != null) runCatching { requeueFromCard(sess, listOf(rec)) }.getOrDefault(0) else 0
                    if (n == 0) put(rec.copy(error = NOT_ON_CARD))
                }
            } else {
                put(rec.copy(error = "SCAI can only try again while the file is on the memory card. Copy it from Library → Camera."))
            }
            return
        }
        put(rec.copy(state = TransferState.QUEUED, attempts = 0, error = null, bytes = 0))
        queue.add(job); wake.trySend(Unit)
    }

    /**
     * Interrupted-transfer recovery: when a camera (re)connects, card transfers that were cut off
     * by a disconnect or by the app being closed are queued again (once per reconnect). Jobs from
     * this run are re-queued directly; jobs from a previous run are found on the card again by
     * name, date and size. Only files from the last [RESUME_WINDOW_MS] are resumed.
     */
    internal suspend fun resumeInterrupted(sess: CameraSession): Int {
        val serial = sess.identity.serial
        val since = System.currentTimeMillis() - RESUME_WINDOW_MS
        val candidates = records.values.filter {
            it.state == TransferState.FAILED && it.retryable && it.cameraSerial == serial &&
                it.updatedAt >= since && it.error in RESUMABLE
        }
        if (candidates.isEmpty()) return 0
        var n = 0
        val lost = ArrayList<TransferRecord>()
        for (rec in candidates) {
            val job = jobsById[rec.id]
            if (job != null && job.serial == serial) {
                put(rec.copy(state = TransferState.QUEUED, error = "Continuing after reconnecting", bytes = 0))
                queue.add(job); n++
            } else lost += rec
        }
        if (lost.isNotEmpty() && Capability.CONTENT_TRANSFER in sess.capabilities.value) n += requeueFromCard(sess, lost)
        wake.trySend(Unit)
        if (n > 0) { ScaiLog.i(TAG, "Resuming $n interrupted transfer(s)"); _notices.tryEmit("Copying ${files(n)} again after the interruption") }
        return n
    }

    private suspend fun requeueFromCard(sess: CameraSession, recs: List<TransferRecord>): Int {
        if (Capability.CONTENT_TRANSFER !in sess.capabilities.value) return 0
        val card = sess.listMedia().associateBy { cardSourceId(it) }
        var n = 0
        for (rec in recs) {
            val item = card[rec.sourceId]?.takeIf { rec.expectedSize <= 0 || it.size == rec.expectedSize } ?: continue
            val job = CardJob(rec.id, item, sess.identity.serial)
            jobsById[rec.id] = job
            put(rec.copy(state = TransferState.QUEUED, attempts = 0, error = "Continuing after reconnecting", bytes = 0))
            queue.add(job); n++
        }
        wake.trySend(Unit)
        return n
    }

    fun retryAllFailed() = records.values.filter { it.state == TransferState.FAILED && it.retryable }.forEach { retry(it.id) }

    fun cancel(id: Long) {
        cancelled += id
        records[id]?.let { if (it.state == TransferState.QUEUED) { queue.removeIf { j -> j.recordId == id }; put(it.copy(state = TransferState.CANCELLED)); cancelled.remove(id) } }
    }

    fun setPaused(paused: Boolean) {
        settingsRepo.updateTransfer { it.copy(paused = paused) }
        wake.trySend(Unit)
    }

    fun clearFinished() {
        inList { db.clearFinished() }
        records.values.filter { it.state.isFinal && it.state != TransferState.FAILED }.forEach { records.remove(it.id) }
        emit(force = true)
    }

    fun remove(id: Long) { inList { db.delete(id) }; records.remove(id); emit(force = true) }

    companion object {
        private const val TAG = "TransferManager"
        const val INCOMPLETE = "The file arrived incomplete."
        const val DAMAGED = "The file arrived damaged or incomplete."
        const val NOT_WRITTEN = "The file could not be written completely."
        const val DISCONNECTED = "The camera disconnected. Copying continues when it reconnects, or choose Try again."
        const val INTERRUPTED = "SCAI was closed while copying. Copying continues when the camera reconnects, or choose Try again."
        /** Failures that continue by themselves after a reconnect; the last two are the wording used up to 0.6.7. */
        private val RESUMABLE = setOf(DISCONNECTED, INTERRUPTED,
            "Camera disconnected. The transfer resumes when the camera reconnects (or tap Retry).",
            "Interrupted (app was closed during transfer). It resumes when the camera reconnects (or tap Retry).")
        const val NOT_ON_CARD = "This file is not on the memory card of the connected camera. Connect the camera that took it, or copy it from Library → Camera."
        const val RESUME_WINDOW_MS = 7L * 24 * 3600 * 1000
        const val NOT_ENOUGH_STORAGE = "Not enough free space on this phone"
        /** Kept free beyond the file itself so Android and other apps are not starved. */
        const val STORAGE_RESERVE_BYTES = 64L * 1024 * 1024

        /** Stable identity of a card file across sessions (object handles change on reconnect). */
        fun cardSourceId(item: RemoteMediaItem) = "card:${item.name}:${item.dateMillis ?: 0}"
    }
}

/** "1 file", "3 files": counts inside messages that are shown to people. */
fun files(n: Int): String = if (n == 1) "1 file" else "$n files"

/** The destination has too little free space; nothing was read from the camera. */
class InsufficientStorageException(message: String) : UserFacingException(message)

package app.scai.core.transfer

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.exifinterface.media.ExifInterface
import app.scai.core.camera.CameraSession
import app.scai.core.camera.CaptureReceiver
import app.scai.core.camera.IncomingFile
import app.scai.core.camera.IncomingHandle
import app.scai.core.camera.MediaKind
import app.scai.core.camera.RemoteMediaItem
import app.scai.core.camera.TransferOrigin
import app.scai.core.log.ScaiLog
import app.scai.settings.CameraSaveTarget
import app.scai.settings.FormatFilter
import app.scai.settings.SettingsRepository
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
        set(value) { field = value; wake.trySend(Unit) }
    private var savedThisSession = 0
    @Volatile private var lastEmit = 0L

    private val settings: TransferSettings get() = settingsRepo.current.transfer

    private val startedAt = System.currentTimeMillis()

    init {
        scope.launch(Dispatchers.IO) {
            db.failInterrupted(before = startedAt)
            // In-memory records are always newer than the stored history: a transfer that started
            // while the history was loading must not be overwritten by its older database row.
            db.recent(400).forEach { records.putIfAbsent(it.id, it) }
            emit(force = true)
            worker()
        }
    }

    // ------------------------------------------------------------------ state

    private fun put(r: TransferRecord, persist: Boolean = true) {
        val u = r.copy(updatedAt = System.currentTimeMillis())
        records[u.id] = u
        if (persist) db.update(u)
        emit(force = persist)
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
        )
    }

    private fun accepts(kind: MediaKind, name: String, s: TransferSettings): Pair<Boolean, String?> {
        if (kind == MediaKind.VIDEO && !s.transferVideos) return false to "Video transfer is turned off"
        val isJpegLike = kind == MediaKind.PHOTO
        return when (s.formatFilter) {
            FormatFilter.ALL -> true to null
            FormatFilter.JPEG_ONLY -> if (kind == MediaKind.RAW) false to "Filtered: JPEG-only transfer" else true to null
            FormatFilter.RAW_ONLY -> if (isJpegLike) false to "Filtered: RAW-only transfer" else true to null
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
        val skipReason: String? = when {
            !s.autoTransfer && request.origin == TransferOrigin.AUTO_IMPORT -> "Auto Transfer is off"
            !accepted -> filterReason
            request.kind == MediaKind.RAW && s.size == TransferSize.OPTIMIZED_PREVIEW -> "RAW files are not kept in optimized-preview mode"
            else -> null
        }
        // A file the camera did not keep (save destination "phone only") is never discarded:
        // after it is drained from the camera's buffer, this is the only copy in existence.
        var keptNote: String? = null
        if (skipReason != null) {
            if (!request.onlyCopy) {
                ScaiLog.i(TAG, "Skipped ${request.name}: $skipReason")
                return Discard(db.insert(base.copy(state = TransferState.SKIPPED, error = skipReason)).also { put(it, false) })
            }
            keptNote = "Saved although \"$skipReason\": the camera kept no copy of this file."
            ScaiLog.w(TAG, "Keeping ${request.name} despite filter ($skipReason) — camera has no copy")
        }
        db.findSaved(request.camera.serial, request.name, request.expectedSize, request.sourceId)?.takeIf { writer.exists(it.destUri) }?.let { prev ->
            return Discard(db.insert(base.copy(state = TransferState.DUPLICATE, destUri = prev.destUri, destLabel = prev.destLabel,
                error = "Already saved")).also { put(it, false) })
        }
        val record = db.insert(base.copy(error = keptNote))
        put(record, false)
        return try {
            Live(record, s, forceOriginal = keptNote != null)
        } catch (e: Exception) {
            put(record.copy(state = TransferState.FAILED, error = e.message))
            Discard(record, failed = true)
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
    ) : IncomingHandle {
        private val previewMode = !forceOriginal && s.size == TransferSize.OPTIMIZED_PREVIEW && record.kind == MediaKind.PHOTO
        private val temp: File? = if (previewMode) writer.tempFile(record.name) else null
        private val target: WriteTarget? = if (previewMode) null else writer.create(s, record.name, record.kind)
        private val verifying = VerifyingOutputStream(temp?.let { FileOutputStream(it).buffered(256 * 1024) } ?: target!!.output)
        override val keep = true
        override val output: OutputStream get() = verifying
        private var t0 = System.nanoTime()
        private var lastBytes = 0L

        init { record = record.copy(destLabel = target?.label); put(record, false) }

        override fun progress(bytes: Long, total: Long) {
            val now = System.nanoTime()
            val dt = now - t0
            val speed = if (dt > 250_000_000L) ((bytes - lastBytes) * 1_000_000_000L / dt).also { t0 = now; lastBytes = bytes } else record.speed
            record = record.copy(bytes = bytes, expectedSize = if (record.expectedSize > 0) record.expectedSize else total, speed = speed)
            records[record.id] = record
            emit()
        }

        override fun complete(bytesWritten: Long) {
            record = finishVerification(record, verifying, target, temp, s)
        }

        override fun fail(reason: String) {
            runCatching { verifying.close() }
            target?.abort(); temp?.delete()
            val hint = if (record.origin == TransferOrigin.REMOTE_CAPTURE &&
                settingsRepo.current.transfer.cameraSaveTarget == CameraSaveTarget.PHONE_AND_CARD
            ) " The original is still on the camera card; import it from Library → Camera." else ""
            put(record.copy(state = TransferState.FAILED, error = reason + hint, bytes = verifying.count))
        }
    }

    // ------------------------------------------------------------------ verification & publish

    private fun finishVerification(
        rec: TransferRecord, v: VerifyingOutputStream, target: WriteTarget?, temp: File?, s: TransferSettings,
    ): TransferRecord {
        var record = rec.copy(state = TransferState.VERIFYING, bytes = v.count)
        put(record, false)
        try {
            v.flush(); v.close()
            val expected = record.expectedSize
            if (expected in 1 until 0xFFFFFFFFL && v.count != expected) {
                throw IllegalStateException("Incomplete transfer: ${v.count} of $expected bytes")
            }
            FormatCheck.check(record.name, v.head, v.tail(), v.count)?.let { throw IllegalStateException(it) }
            val hash = v.sha256()
            db.findByHash(hash, record.id)?.takeIf { writer.exists(it.destUri) }?.let { prev ->
                target?.abort(); temp?.delete()
                record = record.copy(state = TransferState.DUPLICATE, sha256 = hash, destUri = prev.destUri, destLabel = prev.destLabel, error = "Identical file already saved")
                put(record); return record
            }
            val (uri, label, name) = if (temp != null) {
                savePreview(temp, record, s)
            } else {
                val stored = target!!.storedSize()
                if (stored >= 0 && stored != v.count) throw IllegalStateException("Storage reports $stored bytes, expected ${v.count}")
                Triple(target.publish().toString(), target.label, record.name)
            }
            val notes = listOfNotNull(
                if (record.reducedPostview) "Reduced postview: the camera did not provide the original over this connection" else null,
                rec.error,
            )
            record = record.copy(state = TransferState.SAVED, sha256 = hash, destUri = uri, destLabel = label,
                savedName = name, preview = temp != null, error = notes.joinToString(" ").ifEmpty { null })
            savedThisSession++
            ScaiLog.i(TAG, "Saved ${record.name} (${v.count} B) → $label")
            put(record)
            _saved.tryEmit(record)
            return record
        } catch (e: Exception) {
            ScaiLog.e(TAG, "Verification failed for ${record.name}", e)
            target?.abort(); temp?.delete()
            record = record.copy(state = TransferState.FAILED, error = e.message ?: "Verification failed")
            put(record)
            return record
        }
    }

    /** Optimized preview: verified original (in cache) → 2048 px JPEG with EXIF → destination. */
    private fun savePreview(temp: File, rec: TransferRecord, s: TransferSettings): Triple<String, String, String> {
        try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(temp.path, bounds)
            var sample = 1
            while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= 2048) sample *= 2
            val bmp = BitmapFactory.decodeFile(temp.path, BitmapFactory.Options().apply { inSampleSize = sample })
                ?: throw IllegalStateException("Could not decode image for preview")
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
            val t = writer.create(s, name, MediaKind.PHOTO)
            val v = VerifyingOutputStream(t.output)
            try {
                out.inputStream().use { it.copyTo(v, 256 * 1024) }
                v.close()
                if (FormatCheck.check(name, v.head, v.tail(), v.count) != null || (t.storedSize() >= 0 && t.storedSize() != v.count)) {
                    throw IllegalStateException("Preview verification failed")
                }
                return Triple(t.publish().toString(), t.label, name)
            } catch (e: Exception) { t.abort(); throw e } finally { out.delete() }
        } finally {
            temp.delete()
        }
    }

    // ------------------------------------------------------------------ card imports (queue)

    /** Queues files on the camera card for import. Returns the number queued (duplicates excluded). */
    fun enqueue(items: List<RemoteMediaItem>, origin: TransferOrigin): Int {
        val cam = session?.identity ?: return 0
        val s = settings
        var n = 0
        for (item in items) {
            val sourceId = "card:${item.name}:${item.dateMillis ?: 0}"
            val (ok, why) = accepts(item.kind, item.name, s)
            if (!ok && origin != TransferOrigin.CARD_IMPORT) continue
            val prev = db.findSaved(cam.serial, item.name, item.size, sourceId)
            if (prev != null && writer.exists(prev.destUri)) {
                if (origin == TransferOrigin.CARD_IMPORT) {
                    put(db.insert(TransferRecord(name = item.name, kind = item.kind, origin = origin, cameraModel = cam.model,
                        cameraSerial = cam.serial, sourceId = sourceId, expectedSize = item.size, state = TransferState.DUPLICATE,
                        destUri = prev.destUri, destLabel = prev.destLabel, error = "Already saved")), false)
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
                    put(rec.copy(state = TransferState.FAILED, error = "Camera disconnected. Reconnect it and tap Retry."))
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
            if (previewMode) temp = writer.tempFile(rec.name) else target = writer.create(s, rec.name, rec.kind)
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
        } catch (e: Exception) {
            target?.abort(); temp?.delete()
            when {
                job.recordId in cancelled -> { cancelled.remove(job.recordId); put(rec.copy(state = TransferState.CANCELLED, error = null)) }
                settings.paused -> { put(rec.copy(state = TransferState.QUEUED, bytes = 0, error = "Paused")); queue.addFirst(job) }
                rec.attempts < s.maxRetries -> {
                    put(rec.copy(state = TransferState.QUEUED, error = "Retrying: ${e.message}"))
                    delay(1500L * rec.attempts)
                    queue.addFirst(job)
                }
                else -> put(rec.copy(state = TransferState.FAILED, error = e.message ?: "Transfer failed"))
            }
        }
    }

    fun retry(id: Long) {
        val rec = records[id] ?: return
        val job = jobsById[id]
        if (job == null) {
            put(rec.copy(error = (rec.error ?: "") + " — Retry is only possible for files still on the camera card; import it from Library → Camera."))
            return
        }
        put(rec.copy(state = TransferState.QUEUED, attempts = 0, error = null, bytes = 0))
        queue.add(job); wake.trySend(Unit)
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
        db.clearFinished()
        records.values.filter { it.state.isFinal && it.state != TransferState.FAILED }.forEach { records.remove(it.id) }
        emit(force = true)
    }

    fun remove(id: Long) { db.delete(id); records.remove(id); emit(force = true) }

    companion object { private const val TAG = "TransferManager" }
}

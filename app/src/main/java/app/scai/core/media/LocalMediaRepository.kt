package app.scai.core.media

import android.app.PendingIntent
import android.app.RecoverableSecurityException
import android.content.ContentUris
import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.StatFs
import android.provider.MediaStore
import android.util.LruCache
import android.util.Size
import androidx.core.content.FileProvider
import androidx.core.net.toUri
import androidx.documentfile.provider.DocumentFile
import androidx.exifinterface.media.ExifInterface
import app.scai.core.camera.TransferOrigin
import app.scai.core.camera.MediaKind
import app.scai.core.error.ErrorMapper
import app.scai.core.error.UserFacingException
import app.scai.core.log.ScaiLog
import app.scai.core.transfer.TransferDatabase
import app.scai.core.transfer.TransferManager
import app.scai.core.video.MovieStill
import app.scai.settings.SettingsRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

enum class MediaLocation { GALLERY, PRIVATE, FOLDER }

data class LocalMedia(
    val uri: Uri,
    val name: String,
    val mime: String,
    val size: Long,
    val dateMillis: Long,
    val width: Int,
    val height: Int,
    val durationMs: Long,
    val kind: MediaKind,
    val location: MediaLocation,
    val folder: String,
    val mediaStoreId: Long? = null,
    /** When the file arrived on this phone (MediaStore DATE_ADDED, or the file's modification time). */
    val addedMillis: Long = dateMillis,
    /** Camera model from SCAI's transfer record; null when SCAI did not receive this file from a camera. */
    val cameraModel: String? = null,
) {
    val key: String get() = uri.toString()
}

/** Where a metadata value was read from (brief §5: read-from-file vs camera vs other). */
enum class MetaSource { FILE, ANDROID, TRANSFER }

data class MetaRow(val label: String, val value: String, val source: MetaSource)

data class MediaDetails(val rows: List<MetaRow>)

/** Outcome of a rename. */
sealed interface RenameResult {
    data class Done(val media: LocalMedia) : RenameResult
    data class Invalid(val reason: String) : RenameResult
    /** Android 11+: the Gallery item belongs to another app; the user must allow the change, then rename again. */
    data class NeedsPermission(val intent: PendingIntent) : RenameResult
    data class Failed(val reason: String) : RenameResult
}

/**
 * Outcome of a delete. [failed] files could not be deleted. When [question] is set, Android wants to ask the user first:
 * a yes deletes [asked]; [next] have to be deleted again after a yes.
 */
class DeleteResult(val failed: Int, val question: PendingIntent?, val asked: List<LocalMedia>, val next: List<LocalMedia>)

/** Phase 12 storage overview. Sizes are what Android reports; nothing is estimated. */
data class StorageReport(
    val deviceFreeBytes: Long,
    val deviceTotalBytes: Long,
    val libraryBytes: Long,
    val libraryCount: Int,
    /** Format label → (count, bytes), largest first. */
    val byFormat: List<Triple<String, Int, Long>>,
    /** Location label → (count, bytes). */
    val byLocation: List<Triple<String, Int, Long>>,
    val thumbnailMemoryBytes: Long,
    val thumbnailMemoryMaxBytes: Long,
    /** SCAI's cache folder excluding in-progress transfer files. */
    val cacheBytes: Long,
    /** Temporary files of transfers (never removed by "Clear cache"). */
    val transferTempBytes: Long,
    /** In-memory camera-card thumbnail cache (filled in by MediaController). */
    val cardThumbBytes: Long = 0,
) {
    val lowSpace: Boolean get() = deviceTotalBytes > 0 && deviceFreeBytes in 0 until LOW_SPACE_BYTES

    companion object { const val LOW_SPACE_BYTES = 1L shl 30 }
}

data class StorageStats(val freeBytes: Long, val totalBytes: Long, val scaiBytes: Long, val scaiCount: Int)

/** Local media: SCAI's own folders (Gallery album, private library, chosen folder) or all device media. */
class LocalMediaRepository(
    private val context: Context,
    private val settings: SettingsRepository,
    private val db: TransferDatabase,
) {
    private val resolver = context.contentResolver
    private val _items = MutableStateFlow<List<LocalMedia>>(emptyList())
    val items: StateFlow<List<LocalMedia>> = _items
    private val _favorites = MutableStateFlow<Set<String>>(emptySet())
    val favorites: StateFlow<Set<String>> = _favorites
    private val _albums = MutableStateFlow<List<TransferDatabase.Album>>(emptyList())
    val albums: StateFlow<List<TransferDatabase.Album>> = _albums
    // True from the start: until the list was read once, an empty one says nothing about the phone.
    private val _loading = MutableStateFlow(true)
    /** The list is being read, or nobody has read it yet. */
    val loading: StateFlow<Boolean> = _loading
    // At most 1/8 of the app's heap (48 MB cap): a fixed 48 MB was a third of a small device's heap.
    private val thumbs = object : LruCache<String, Bitmap>(minOf(48L * 1024 * 1024, Runtime.getRuntime().maxMemory() / 8).toInt()) {
        override fun sizeOf(key: String, value: Bitmap) = value.allocationByteCount
    }

    suspend fun refresh(allDeviceMedia: Boolean) = withContext(Dispatchers.IO) {
        _loading.value = true
        try {
            val out = ArrayList<LocalMedia>()
            val album = settings.current.transfer.albumName
            out += queryStore(MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL), allDeviceMedia, album, false)
            out += queryStore(MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL), allDeviceMedia, album, true)
            if (!allDeviceMedia) {
                out += queryDownloadsRaw(album)
            }
            out += privateFiles()
            out += folderFiles()
            // Phase 12: camera model for files SCAI received from a camera (from its transfer records).
            val models = runCatching { db.savedModelsByUri() }.getOrDefault(emptyMap())
            _items.value = out.distinctBy { it.key }
                .map { m -> models[m.key]?.let { m.copy(cameraModel = it.ifBlank { MediaQuery.UNKNOWN_MODEL }) } ?: m }
                .sortedByDescending { it.dateMillis }
            _favorites.value = db.favorites()
            _albums.value = db.albums()
        } finally {
            _loading.value = false
        }
    }

    private fun queryStore(collection: Uri, all: Boolean, album: String, video: Boolean): List<LocalMedia> {
        val proj = mutableListOf(
            MediaStore.MediaColumns._ID, MediaStore.MediaColumns.DISPLAY_NAME, MediaStore.MediaColumns.MIME_TYPE,
            MediaStore.MediaColumns.SIZE, MediaStore.MediaColumns.DATE_ADDED, MediaStore.MediaColumns.WIDTH,
            MediaStore.MediaColumns.HEIGHT, MediaStore.MediaColumns.RELATIVE_PATH, MediaStore.MediaColumns.DATE_TAKEN,
        )
        if (video) proj += MediaStore.MediaColumns.DURATION
        // The album folder itself and its date subfolders (Settings → Organise by date).
        val sel = if (all) null else List(4) { "${MediaStore.MediaColumns.RELATIVE_PATH} LIKE ?" }.joinToString(" OR ")
        val args = if (all) null else arrayOf("%/$album/", "%/SCAI/", "%/$album/$DATE_DIR_PATTERN/", "%/SCAI/$DATE_DIR_PATTERN/")
        return runCatching {
            resolver.query(collection, proj.toTypedArray(), sel, args, "${MediaStore.MediaColumns.DATE_ADDED} DESC")?.use { c ->
                val out = ArrayList<LocalMedia>(c.count)
                val iId = c.getColumnIndexOrThrow(MediaStore.MediaColumns._ID)
                val iName = c.getColumnIndexOrThrow(MediaStore.MediaColumns.DISPLAY_NAME)
                val iMime = c.getColumnIndexOrThrow(MediaStore.MediaColumns.MIME_TYPE)
                val iSize = c.getColumnIndexOrThrow(MediaStore.MediaColumns.SIZE)
                val iAdded = c.getColumnIndexOrThrow(MediaStore.MediaColumns.DATE_ADDED)
                val iTaken = c.getColumnIndexOrThrow(MediaStore.MediaColumns.DATE_TAKEN)
                val iW = c.getColumnIndexOrThrow(MediaStore.MediaColumns.WIDTH)
                val iH = c.getColumnIndexOrThrow(MediaStore.MediaColumns.HEIGHT)
                val iPath = c.getColumnIndexOrThrow(MediaStore.MediaColumns.RELATIVE_PATH)
                val iDur = if (video) c.getColumnIndex(MediaStore.MediaColumns.DURATION) else -1
                while (c.moveToNext()) {
                    val id = c.getLong(iId)
                    val name = c.getString(iName) ?: continue
                    val taken = c.getLong(iTaken)
                    out += LocalMedia(
                        uri = ContentUris.withAppendedId(collection, id), name = name,
                        mime = c.getString(iMime) ?: "", size = c.getLong(iSize),
                        dateMillis = if (taken > 0) taken else c.getLong(iAdded) * 1000,
                        width = c.getInt(iW), height = c.getInt(iH), durationMs = if (iDur >= 0) c.getLong(iDur) else 0,
                        kind = if (video) MediaKind.VIDEO else MediaKind.fromName(name).let { if (it == MediaKind.OTHER) MediaKind.PHOTO else it },
                        location = MediaLocation.GALLERY, folder = c.getString(iPath) ?: "", mediaStoreId = id,
                        addedMillis = c.getLong(iAdded) * 1000,
                    )
                }
                out
            }
        }.getOrNull().orEmpty()
    }

    /** RAW files that a MediaProvider refused in Pictures were stored in Download/<album>. */
    private fun queryDownloadsRaw(album: String): List<LocalMedia> = runCatching {
        val col = MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL)
        resolver.query(col, arrayOf(MediaStore.MediaColumns._ID, MediaStore.MediaColumns.DISPLAY_NAME, MediaStore.MediaColumns.MIME_TYPE,
            MediaStore.MediaColumns.SIZE, MediaStore.MediaColumns.DATE_ADDED, MediaStore.MediaColumns.RELATIVE_PATH),
            "${MediaStore.MediaColumns.RELATIVE_PATH} LIKE ? OR ${MediaStore.MediaColumns.RELATIVE_PATH} LIKE ?",
            arrayOf("%/$album/", "%/$album/$DATE_DIR_PATTERN/"), null)?.use { c ->
            buildList {
                while (c.moveToNext()) {
                    val name = c.getString(1) ?: continue
                    val kind = MediaKind.fromName(name)
                    if (kind == MediaKind.OTHER) continue
                    add(LocalMedia(ContentUris.withAppendedId(col, c.getLong(0)), name, c.getString(2) ?: "", c.getLong(3),
                        c.getLong(4) * 1000, 0, 0, 0, kind, MediaLocation.GALLERY, c.getString(5) ?: "", c.getLong(0)))
                }
            }
        }
    }.getOrNull().orEmpty()

    private fun privateFiles(): List<LocalMedia> {
        val dir = app.scai.core.transfer.MediaWriter.privateDir(context)
        return dir.listFiles().orEmpty().filter { it.isFile && !it.name.startsWith(".") }.mapNotNull { f ->
            val kind = MediaKind.fromName(f.name)
            if (kind == MediaKind.OTHER) return@mapNotNull null
            LocalMedia(FileProvider.getUriForFile(context, "${context.packageName}.files", f), f.name,
                app.scai.core.transfer.FormatCheck.mime(f.name, kind), f.length(), f.lastModified(), 0, 0, 0, kind,
                MediaLocation.PRIVATE, "SCAI private")
        }
    }

    private fun folderFiles(): List<LocalMedia> {
        val uri = settings.current.transfer.folderUri ?: return emptyList()
        val dir = runCatching { DocumentFile.fromTreeUri(context, Uri.parse(uri)) }.getOrNull() ?: return emptyList()
        return runCatching {
            // Files in the folder and in its date subfolders (Settings → Organise by date).
            val dated = dir.listFiles().filter { it.isDirectory && it.name?.matches(DATE_DIR) == true }.flatMap { it.listFiles().toList() }
            (dir.listFiles().toList() + dated).filter { it.isFile && it.name?.endsWith(".part") == false }.mapNotNull { d ->
                val name = d.name ?: return@mapNotNull null
                val kind = MediaKind.fromName(name)
                if (kind == MediaKind.OTHER) null
                else LocalMedia(d.uri, name, d.type ?: "", d.length(), d.lastModified(), 0, 0, 0, kind, MediaLocation.FOLDER,
                    settings.current.transfer.folderLabel ?: dir.name ?: "Folder")
            }
        }.getOrDefault(emptyList())
    }

    fun cachedThumb(key: String): Bitmap? = thumbs.get(key)

    suspend fun thumbnail(m: LocalMedia, px: Int = 320): Bitmap? = withContext(Dispatchers.IO) {
        thumbs.get(m.key)?.let { return@withContext it }
        val bmp = (if (m.kind == MediaKind.VIDEO) MovieStill.poster(context, m.uri, m.name, px) else null) ?: runCatching { resolver.loadThumbnail(m.uri, Size(px, px), null) }.getOrNull()
            ?: when (m.kind) { MediaKind.RAW -> rawPreview(m.uri); MediaKind.VIDEO -> videoFrame(m.uri, m.name, px); else -> null }
        bmp?.also { thumbs.put(m.key, it) }
    }

    /** Large still of a video for the full-screen viewer. Not kept in memory. */
    suspend fun poster(m: LocalMedia): Bitmap? = withContext(Dispatchers.IO) {
        MovieStill.poster(context, m.uri, m.name, 1280) ?: runCatching { resolver.loadThumbnail(m.uri, Size(1280, 1280), null) }.getOrNull() ?: videoFrame(m.uri, m.name, 1280)
    }

    /** A page of the library asks for a dozen frames at once, and each of them holds one of the phone's decoders. */
    private val frames = Semaphore(2)

    /**
     * A frame of a video that Android keeps no picture of, for example one in SCAI's private library. Android's reader refuses some
     * videos that the phone plays (ten bits, on emulated phones with Android 13 to 15) and gives up on a busy phone when the decoder
     * is late: then SCAI's own decoder reads the frame. For a format that this one does not know, Android is asked again a little later.
     */
    private suspend fun videoFrame(uri: Uri, name: String, px: Int): Bitmap? {
        for (wait in FRAME_WAITS) {
            delay(wait)
            frames.withPermit {
                runCatching { MediaMetadataRetriever().use { r -> r.setDataSource(context, uri); r.getScaledFrameAtTime(-1, MediaMetadataRetriever.OPTION_CLOSEST_SYNC, px, px) } }.getOrNull()
            }?.let { return it }
            if (wait == 0L) MovieStill.poster(context, uri, name, px, any = true)?.let { return it }
        }
        return null
    }

    /** Thumbnail for a saved file by URI (capture confirmation, last-capture button); RAW uses its embedded preview. */
    suspend fun thumbnail(uri: Uri, kind: MediaKind?, px: Int = 200): Bitmap? = withContext(Dispatchers.IO) {
        thumbs.get(uri.toString())?.let { return@withContext it }
        val bmp = (if (kind == MediaKind.VIDEO) MovieStill.poster(context, uri, "video", px) else null) ?: runCatching { resolver.loadThumbnail(uri, Size(px, px), null) }.getOrNull()
            ?: when (kind) { MediaKind.RAW, null -> rawPreview(uri); MediaKind.VIDEO -> videoFrame(uri, "video", px); else -> null }
        bmp?.also { thumbs.put(uri.toString(), it) }
    }

    data class SaveResult(val saved: Int, val alreadyInGallery: Int, val failed: List<String>)

    /**
     * Save to Gallery: copies files from SCAI's private library or the chosen folder into the
     * Gallery album (MediaStore), with the same verification as camera transfers (byte count,
     * format signature, size stored by Android). The original stays where it was.
     */
    suspend fun saveToGallery(items: Collection<LocalMedia>): SaveResult = withContext(Dispatchers.IO) {
        val writer = app.scai.core.transfer.MediaWriter(context)
        val s = settings.current.transfer.copy(destination = app.scai.settings.StorageDestination.GALLERY)
        var saved = 0; var already = 0
        val failed = ArrayList<String>()
        for (m in items) {
            if (m.location == MediaLocation.GALLERY) { already++; continue }
            val t = runCatching { writer.create(s, m.name, m.kind) }.getOrElse { failed += "${m.name}: ${ErrorMapper.map(it, fallback = ErrorMapper.FILE).message}"; continue }
            try {
                val v = app.scai.core.transfer.VerifyingOutputStream(t.output)
                (resolver.openInputStream(m.uri) ?: throw UserFacingException("The file could not be read.")).use { it.copyTo(v, 256 * 1024) }
                v.close()
                app.scai.core.transfer.FormatCheck.check(m.name, v.head, v.tail(), v.count)?.let { why ->
                    ScaiLog.w("Library", "Check failed for ${m.name}: $why"); throw UserFacingException(TransferManager.DAMAGED)
                }
                if (m.size > 0 && v.count != m.size) throw UserFacingException(TransferManager.INCOMPLETE)
                val stored = t.storedSize()
                if (stored >= 0 && stored != v.count) throw UserFacingException(TransferManager.NOT_WRITTEN)
                t.publish(); saved++
            } catch (e: Exception) {
                t.abort(); failed += "${m.name}: ${ErrorMapper.map(e, fallback = ErrorMapper.FILE).message}"
            }
        }
        SaveResult(saved, already, failed)
    }

    /** RAW (ARW) files carry an embedded JPEG preview; use it when the system cannot thumbnail RAW. */
    private fun rawPreview(uri: Uri): Bitmap? = rawPreview(resolver, uri)

    /**
     * Metadata as read, never inferred. Each row says where it came from: the file itself (EXIF /
     * the video container), Android's media database, or SCAI's transfer record (what the camera
     * session reported when the file was received). Missing values are left out, not guessed.
     * [locale] formats sizes and dates; camera values keep the decimal point, as on the camera.
     */
    suspend fun details(m: LocalMedia, locale: Locale = Locale.US): MediaDetails = withContext(Dispatchers.IO) {
        val dates = java.text.DateFormat.getDateTimeInstance(java.text.DateFormat.MEDIUM, java.text.DateFormat.SHORT, locale)
        val rows = mutableListOf<MetaRow>()
        fun a(l: String, v: String) { rows += MetaRow(l, v, MetaSource.ANDROID) }
        fun f(l: String, v: String) { rows += MetaRow(l, v, MetaSource.FILE) }
        a("File", m.name)
        a("Format", MediaFormat.of(m.name, m.mime).label + (m.mime.takeIf { it.isNotBlank() }?.let { " ($it)" } ?: ""))
        a("File size", formatBytes(m.size, locale))
        when (m.location) {
            MediaLocation.PRIVATE -> a("Saved in", "Only in SCAI")
            MediaLocation.GALLERY -> a("Saved in", "Gallery · ${m.folder}")
            MediaLocation.FOLDER -> a("Saved in", "Folder · ${m.folder}")
        }
        if (m.width > 0) a("Dimensions", "${m.width} × ${m.height}")
        a("Added", dates.format(java.util.Date(m.addedMillis)))
        if (m.kind == MediaKind.VIDEO) {
            runCatching {
                MediaMetadataRetriever().use { r ->
                    r.setDataSource(context, m.uri)
                    r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()?.let { f("Duration", formatDuration(it)) }
                    val w = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH); val h = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
                    if (w != null && h != null) f("Resolution", "$w × $h")
                    r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITRATE)?.toLongOrNull()?.let { f("Bitrate", String.format(locale, "%.1f Mbps", it / 1_000_000.0)) }
                    r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_MIMETYPE)?.let { f("Container", it) }
                    if (Build.VERSION.SDK_INT >= 30) r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_COLOR_TRANSFER)?.let {
                        f("Gamma", when (it) { "6" -> "HLG"; "7" -> "PQ"; "3" -> "SDR (BT.709)"; else -> it })
                    }
                    r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DATE)?.let { f("Recorded", it) }
                    r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_LOCATION)?.let { f("Location data", it) }
                }
            }
            // Codec and frame rate come from the video track format, not from the container summary.
            runCatching {
                val ex = android.media.MediaExtractor()
                try {
                    ex.setDataSource(context, m.uri, null)
                    for (t in 0 until ex.trackCount) {
                        val fmt = ex.getTrackFormat(t)
                        val mime = fmt.getString(android.media.MediaFormat.KEY_MIME) ?: continue
                        if (mime.startsWith("video/")) {
                            f("Codec", videoCodecName(mime))
                            if (fmt.containsKey(android.media.MediaFormat.KEY_FRAME_RATE)) {
                                val fr = runCatching { fmt.getInteger(android.media.MediaFormat.KEY_FRAME_RATE).toFloat() }
                                    .getOrElse { fmt.getFloat(android.media.MediaFormat.KEY_FRAME_RATE) }
                                f("Frame rate", String.format(Locale.US, "%.2f fps", fr))
                            }
                        } else if (mime.startsWith("audio/")) f("Audio", mime.removePrefix("audio/"))
                    }
                } finally { ex.release() }
            }
        } else {
            runCatching {
                resolver.openInputStream(m.uri)?.use { input ->
                    val e = ExifInterface(input)
                    fun add(label: String, tag: String, fmt: (String) -> String = { it }) { e.getAttribute(tag)?.takeIf { it.isNotBlank() }?.let { f(label, fmt(it)) } }
                    add("Make", ExifInterface.TAG_MAKE)
                    add("Camera", ExifInterface.TAG_MODEL)
                    add("Lens", ExifInterface.TAG_LENS_MODEL)
                    add("Captured", ExifInterface.TAG_DATETIME_ORIGINAL) { v -> exifDate(v)?.let(dates::format) ?: v }
                    add("Shutter speed", ExifInterface.TAG_EXPOSURE_TIME) { v -> v.toDoubleOrNull()?.let { if (it < 1) "1/${Math.round(1 / it)}" else "${it}s" } ?: v }
                    add("Aperture", ExifInterface.TAG_F_NUMBER) { "f/$it" }
                    add("ISO", ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY)
                    add("Exposure compensation", ExifInterface.TAG_EXPOSURE_BIAS_VALUE) { v -> exposureBias(v) }
                    add("Focal length", ExifInterface.TAG_FOCAL_LENGTH) { v -> rational(v)?.let { String.format(Locale.US, "%.0f mm", it) } ?: v }
                    add("Focal length (35 mm equivalent)", ExifInterface.TAG_FOCAL_LENGTH_IN_35MM_FILM) { "$it mm" }
                    // EXIF WhiteBalance only says auto (0) or manual (1); the preset itself is in Sony's maker note, which SCAI does not read.
                    add("White balance", ExifInterface.TAG_WHITE_BALANCE) { when (it) { "0" -> "Auto"; "1" -> "Manual"; else -> it } }
                    add("Metering", ExifInterface.TAG_METERING_MODE) { v -> EXIF_METERING[v] ?: v }
                    add("Exposure mode", ExifInterface.TAG_EXPOSURE_PROGRAM) { v -> EXIF_PROGRAM[v] ?: v }
                    add("Flash", ExifInterface.TAG_FLASH) { v -> v.toIntOrNull()?.let { if (it and 1 == 1) "Fired" else "Did not fire" } ?: v }
                    if (e.getAttributeInt(ExifInterface.TAG_PIXEL_X_DIMENSION, 0) > 0)
                        f("Pixels", "${e.getAttribute(ExifInterface.TAG_PIXEL_X_DIMENSION)} × ${e.getAttribute(ExifInterface.TAG_PIXEL_Y_DIMENSION)}")
                    else if (e.getAttributeInt(ExifInterface.TAG_IMAGE_WIDTH, 0) > 0)
                        f("Pixels", "${e.getAttribute(ExifInterface.TAG_IMAGE_WIDTH)} × ${e.getAttribute(ExifInterface.TAG_IMAGE_LENGTH)}")
                    e.latLong?.let { f("GPS", String.format(Locale.US, "%.5f, %.5f", it[0], it[1])) }
                    add("Software", ExifInterface.TAG_SOFTWARE)
                }
            }
        }
        db.findByUri(m.uri.toString())?.let { r ->
            rows += MetaRow("Received from", r.cameraModel, MetaSource.TRANSFER)
            rows += MetaRow("How it got here", when (r.origin) {
                TransferOrigin.REMOTE_CAPTURE -> "Taken with SCAI"; TransferOrigin.CARD_IMPORT -> "Copied from the card"
                TransferOrigin.AUTO_IMPORT -> "Copied automatically"; TransferOrigin.RECORDED_MOVIE -> "Recorded with SCAI"
            }, MetaSource.TRANSFER)
            if (r.name != m.name) rows += MetaRow("Name on the camera", r.name, MetaSource.TRANSFER)
            r.sha256?.let { rows += MetaRow("Checksum when saved (SHA-256)", it.take(16) + "…", MetaSource.TRANSFER) }
            if (r.reducedPostview) rows += MetaRow("Note", "Small copy, because the camera did not send the original", MetaSource.TRANSFER)
            if (r.preview) rows += MetaRow("Note", "Small copy made by SCAI", MetaSource.TRANSFER)
        }
        MediaDetails(rows)
    }

    // ---------------------------------------------------------------- rename (Phase 12)

    /**
     * Renames a file in place, keeping its extension and its bytes (metadata untouched). Refuses
     * names that already exist in the same place instead of overwriting or silently numbering.
     */
    suspend fun rename(m: LocalMedia, newBase: String): RenameResult = withContext(Dispatchers.IO) {
        val ext = m.name.substringAfterLast('.', "")
        val base = newBase.trim().removeSuffix(".$ext")
        validateName(base)?.let { return@withContext RenameResult.Invalid(it) }
        val name = if (ext.isEmpty()) base else "$base.$ext"
        if (name == m.name) return@withContext RenameResult.Done(m)
        val renamed: LocalMedia = when (m.location) {
            MediaLocation.PRIVATE -> {
                val dir = app.scai.core.transfer.MediaWriter.privateDir(context)
                val src = File(dir, m.name); val dst = File(dir, name)
                if (dst.exists()) return@withContext RenameResult.Invalid("There is already a file named $name")
                if (!src.exists()) return@withContext RenameResult.Failed("The file is no longer there")
                if (!src.renameTo(dst)) return@withContext RenameResult.Failed("Android did not allow the new name")
                m.copy(uri = FileProvider.getUriForFile(context, "${context.packageName}.files", dst), name = name)
            }
            MediaLocation.FOLDER -> {
                val doc = DocumentFile.fromSingleUri(context, m.uri) ?: return@withContext RenameResult.Failed("The file is no longer there")
                val parent = settings.current.transfer.folderUri?.let { DocumentFile.fromTreeUri(context, it.toUri()) }
                if (parent?.findFile(name) != null) return@withContext RenameResult.Invalid("There is already a file named $name")
                val newUri = runCatching { android.provider.DocumentsContract.renameDocument(resolver, doc.uri, name) }.getOrNull()
                    ?: return@withContext RenameResult.Failed("The app that manages this folder did not allow the new name")
                m.copy(uri = newUri, name = name)
            }
            MediaLocation.GALLERY -> {
                if (existsInGallery(m, name)) return@withContext RenameResult.Invalid("There is already a file named $name")
                try {
                    val n = resolver.update(m.uri, android.content.ContentValues().apply { put(MediaStore.MediaColumns.DISPLAY_NAME, name) }, null, null)
                    if (n <= 0) return@withContext RenameResult.Failed("Android did not allow the new name")
                } catch (e: SecurityException) {
                    if (Build.VERSION.SDK_INT >= 30) return@withContext RenameResult.NeedsPermission(MediaStore.createWriteRequest(resolver, listOf(m.uri)))
                    return@withContext RenameResult.Failed("This file belongs to another app, so SCAI cannot rename it")
                }
                m.copy(name = name)
            }
        }
        runCatching { db.renameUri(m.key, renamed.key, name) }.onFailure { ScaiLog.w("Library", "New name not noted: $name", it) }
        _items.update { l -> l.map { if (it.key == m.key) renamed else it } }
        _favorites.value = db.favorites(); _albums.value = db.albums()
        RenameResult.Done(renamed)
    }

    private fun existsInGallery(m: LocalMedia, name: String): Boolean = runCatching {
        val col = m.uri.toString().substringBeforeLast('/').toUri()
        resolver.query(col, arrayOf(MediaStore.MediaColumns._ID), "${MediaStore.MediaColumns.DISPLAY_NAME}=? AND ${MediaStore.MediaColumns.RELATIVE_PATH}=?",
            arrayOf(name, m.folder), null)?.use { it.count > 0 } ?: false
    }.getOrDefault(false)

    // ---------------------------------------------------------------- storage (Phase 12)

    fun storageReport(): StorageReport {
        val stat = runCatching { StatFs(context.getExternalFilesDir(null)?.path ?: context.filesDir.path) }.getOrNull()
        val items = _items.value
        val byFormat = items.groupBy { MediaFormat.of(it.name, it.mime).label }
            .map { (k, v) -> Triple(k, v.size, v.sumOf { it.size }) }.sortedByDescending { it.third }
        val byLocation = items.groupBy { it.location.name }
            .map { (k, v) -> Triple(k, v.size, v.sumOf { it.size }) }.sortedByDescending { it.third }
        val transferDir = File(context.cacheDir, "transfer")
        val all = dirSize(context.cacheDir)
        val temp = dirSize(transferDir)
        return StorageReport(stat?.availableBytes ?: -1, stat?.totalBytes ?: -1, items.sumOf { it.size }, items.size, byFormat, byLocation,
            thumbs.size().toLong(), thumbs.maxSize().toLong(), all - temp, temp)
    }

    /** Phase 16: drops in-memory thumbnails when Android reports memory pressure. Disk is untouched. */
    fun trimMemory() { thumbs.evictAll() }

    /**
     * Clears SCAI's caches only: the in-memory thumbnail cache and files in the app's cache folder,
     * except the transfer folder (files of transfers that may still be running). Never touches the
     * library, the Gallery, the chosen folder, LUTs, presets or settings. Returns bytes freed on disk.
     */
    fun clearCaches(): Long {
        thumbs.evictAll()
        val keep = File(context.cacheDir, "transfer").canonicalFile
        var freed = 0L
        context.cacheDir.listFiles().orEmpty().forEach { f ->
            if (f.canonicalFile == keep) return@forEach
            val size = dirSize(f)
            if (f.deleteRecursively()) freed += size
        }
        return freed
    }

    private fun dirSize(f: File): Long = if (!f.exists()) 0 else if (f.isFile) f.length() else f.walkTopDown().filter { it.isFile }.sumOf { it.length() }

    fun setFavorite(m: Collection<LocalMedia>, fav: Boolean) {
        m.forEach { db.setFavorite(it.key, fav) }
        _favorites.value = db.favorites()
    }

    fun createAlbum(name: String, items: Collection<LocalMedia>) {
        val id = db.createAlbum(name).takeIf { it > 0 } ?: db.albums().firstOrNull { it.name == name.trim() }?.id ?: return
        db.addToAlbum(id, items.map { it.key })
        _albums.value = db.albums()
    }

    fun addToAlbum(id: Long, items: Collection<LocalMedia>) { db.addToAlbum(id, items.map { it.key }); _albums.value = db.albums() }
    fun removeFromAlbum(id: Long, items: Collection<LocalMedia>) { db.removeFromAlbum(id, items.map { it.key }); _albums.value = db.albums() }
    fun deleteAlbum(id: Long) { db.deleteAlbum(id); _albums.value = db.albums() }

    /**
     * Deletes items. Android protects gallery files that another app saved: it wants to ask the user itself, once for
     * many files on Android 11+, file by file on Android 10. Until the user has answered, those files keep their place in
     * the library, their favourite mark and their albums.
     */
    suspend fun delete(items: Collection<LocalMedia>): DeleteResult = withContext(Dispatchers.IO) {
        val gone = ArrayList<LocalMedia>(); val protected = ArrayList<LocalMedia>()
        var failed = 0
        var ask: PendingIntent? = null
        for (m in items) try {
            val ok = when (m.location) {
                MediaLocation.PRIVATE -> File(app.scai.core.transfer.MediaWriter.privateDir(context), m.name).let { it.delete() || !it.exists() }
                MediaLocation.FOLDER -> DocumentFile.fromSingleUri(context, m.uri)?.let { it.delete() || !it.exists() } ?: false
                MediaLocation.GALLERY -> resolver.delete(m.uri, null, null) > 0 || !inGallery(m.uri)
            }
            if (ok) gone += m else failed++
        } catch (e: SecurityException) {
            val question = (e as? RecoverableSecurityException)?.userAction?.actionIntent
            if (m.location == MediaLocation.GALLERY && (Build.VERSION.SDK_INT >= 30 || question != null)) { protected += m; ask = ask ?: question } else failed++
        } catch (e: Exception) {
            ScaiLog.w("Library", "Delete ${m.name}", e); failed++
        }
        forgetDeleted(gone)
        when {
            protected.isEmpty() -> DeleteResult(failed, null, emptyList(), emptyList())
            Build.VERSION.SDK_INT >= 30 -> {
                val asked = protected.take(MAX_DELETE_REQUEST)
                DeleteResult(failed, MediaStore.createDeleteRequest(resolver, asked.map { it.uri }), asked, protected.drop(MAX_DELETE_REQUEST))
            }
            // The answer only allows SCAI to delete that one file, so it is deleted (again) afterwards.
            else -> DeleteResult(failed, ask, emptyList(), protected)
        }
    }

    /** Takes files that no longer exist out of the library, the favourites and the albums. */
    suspend fun forgetDeleted(items: Collection<LocalMedia>) = withContext(Dispatchers.IO) {
        if (items.isEmpty()) return@withContext
        val keys = items.mapTo(HashSet()) { it.key }
        runCatching { db.forgetUris(keys) }.onFailure { ScaiLog.w("Library", "Deleted files not noted", it) }
        _items.update { l -> l.filterNot { it.key in keys } }
        _favorites.value = db.favorites(); _albums.value = db.albums()
    }

    private fun inGallery(uri: Uri): Boolean = resolver.query(uri, arrayOf(MediaStore.MediaColumns._ID), null, null, null)?.use { it.count > 0 } ?: false

    fun storageStats(): StorageStats {
        val stat = StatFs(context.getExternalFilesDir(null)?.path ?: context.filesDir.path)
        val scai = _items.value
        return StorageStats(stat.availableBytes, stat.totalBytes, scai.sumOf { it.size }, scai.size)
    }

    companion object {
        /** Android 16 accepts at most this many files in one delete request (MediaStore.createDeleteRequest). */
        const val MAX_DELETE_REQUEST = 2000
        /** Milliseconds before each attempt to get the frame of a video. */
        private val FRAME_WAITS = longArrayOf(0, 400, 1500)

        /**
         * The embedded JPEG preview of a RAW file, turned upright with the file's EXIF orientation
         * (Phase 13, P12-K6). The orientation tag describes the main image; the preview is assumed
         * to be stored the same way, as viewers commonly assume. NOT VERIFIED with real FX30 ARW files.
         */
        fun rawPreview(resolver: android.content.ContentResolver, uri: Uri): Bitmap? = runCatching {
            resolver.openInputStream(uri)?.use { s ->
                val exif = ExifInterface(s)
                exif.thumbnailBitmap?.let { orient(it, exif.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)) }
            }
        }.getOrNull()

        /** Matrix for an EXIF orientation value (1–8); null when the image is already upright or the value is unknown. */
        fun orientationMatrix(orientation: Int): android.graphics.Matrix? {
            val m = android.graphics.Matrix()
            when (orientation) {
                ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> m.setScale(-1f, 1f)
                ExifInterface.ORIENTATION_ROTATE_180 -> m.setRotate(180f)
                ExifInterface.ORIENTATION_FLIP_VERTICAL -> m.setScale(1f, -1f)
                ExifInterface.ORIENTATION_TRANSPOSE -> { m.setRotate(90f); m.postScale(-1f, 1f) }
                ExifInterface.ORIENTATION_ROTATE_90 -> m.setRotate(90f)
                ExifInterface.ORIENTATION_TRANSVERSE -> { m.setRotate(-90f); m.postScale(-1f, 1f) }
                ExifInterface.ORIENTATION_ROTATE_270 -> m.setRotate(-90f)
                else -> return null
            }
            return m
        }

        fun orient(bmp: Bitmap, orientation: Int): Bitmap {
            val m = orientationMatrix(orientation) ?: return bmp
            return Bitmap.createBitmap(bmp, 0, 0, bmp.width, bmp.height, m, true).also { if (it !== bmp) bmp.recycle() }
        }

        private val ILLEGAL = Regex("[/\\\\:*?\"<>|\\u0000-\\u001F]")
        const val MAX_NAME = 120

        /** Null when [base] is usable as a file name on every SCAI destination; otherwise why not. */
        fun validateName(base: String): String? = when {
            base.isBlank() -> "Enter a name"
            base.startsWith(".") -> "The name cannot start with a dot"
            base.length > MAX_NAME -> "The name is too long. Use up to $MAX_NAME characters"
            ILLEGAL.containsMatchIn(base) -> "The name cannot contain / \\ : * ? \" < > |"
            base.endsWith(".part") -> "The name cannot end with .part"
            else -> null
        }

        fun videoCodecName(mime: String): String = when (mime) {
            "video/avc" -> "H.264 / AVC"
            "video/hevc" -> "H.265 / HEVC"
            "video/av01" -> "AV1"
            "video/x-vnd.on2.vp9" -> "VP9"
            "video/mp4v-es" -> "MPEG-4 Part 2"
            "video/mpeg2" -> "MPEG-2"
            else -> mime
        }

        private fun rational(v: String): Double? = v.split('/').let { p ->
            if (p.size == 2) p[0].toDoubleOrNull()?.let { n -> p[1].toDoubleOrNull()?.takeIf { it != 0.0 }?.let { n / it } } else v.toDoubleOrNull()
        }

        fun exposureBias(v: String): String = rational(v)?.let { String.format(Locale.US, "%+.1f EV", it) } ?: "$v EV"

        // Names for the numeric EXIF codes (Exif 2.3: MeteringMode, ExposureProgram). Unknown codes are shown as they are.
        private val EXIF_METERING = mapOf("1" to "Average", "2" to "Center", "3" to "Spot", "4" to "Multi-spot", "5" to "Multi", "6" to "Partial")
        private val EXIF_PROGRAM = mapOf("1" to "M", "2" to "P", "3" to "A", "4" to "S")

        /** EXIF writes local camera time as "2026:01:31 09:05:00". */
        private fun exifDate(v: String): java.util.Date? =
            runCatching { java.text.SimpleDateFormat("yyyy:MM:dd HH:mm:ss", Locale.US).apply { isLenient = false }.parse(v.trim()) }.getOrNull()

        /** SQL LIKE pattern and regex for `yyyy-MM-dd` date subfolders. */
        const val DATE_DIR_PATTERN = "____-__-__"
        val DATE_DIR = Regex("\\d{4}-\\d{2}-\\d{2}")
        fun formatBytes(b: Long, locale: Locale = Locale.getDefault()): String = when {
            b < 0 -> "—"
            b < 1024 -> "$b B"
            b < 1024 * 1024 -> String.format(locale, "%.1f KB", b / 1024.0)
            b < 1024L * 1024 * 1024 -> String.format(locale, "%.1f MB", b / 1048576.0)
            else -> String.format(locale, "%.2f GB", b / 1073741824.0)
        }

        fun formatDuration(ms: Long): String {
            val s = ms / 1000
            return if (s >= 3600) String.format(Locale.US, "%d:%02d:%02d", s / 3600, (s / 60) % 60, s % 60) else String.format(Locale.US, "%d:%02d", s / 60, s % 60)
        }
    }
}

package app.scai.core.media

import android.app.PendingIntent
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
import androidx.documentfile.provider.DocumentFile
import androidx.exifinterface.media.ExifInterface
import app.scai.core.camera.MediaKind
import app.scai.core.transfer.TransferDatabase
import app.scai.settings.SettingsRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.withContext
import java.io.File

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
) {
    val key: String get() = uri.toString()
}

data class MediaDetails(val rows: List<Pair<String, String>>)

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
    private val _loading = MutableStateFlow(false)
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
            _items.value = out.distinctBy { it.key }.sortedByDescending { it.dateMillis }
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
        val bmp = runCatching { resolver.loadThumbnail(m.uri, Size(px, px), null) }.getOrNull()
            ?: if (m.kind == MediaKind.RAW) rawPreview(m.uri) else null
        bmp?.also { thumbs.put(m.key, it) }
    }

    /** Thumbnail for a saved file by URI (capture confirmation, last-capture button); RAW uses its embedded preview. */
    suspend fun thumbnail(uri: Uri, kind: MediaKind?, px: Int = 200): Bitmap? = withContext(Dispatchers.IO) {
        thumbs.get(uri.toString())?.let { return@withContext it }
        val bmp = runCatching { resolver.loadThumbnail(uri, Size(px, px), null) }.getOrNull()
            ?: if (kind == MediaKind.RAW || kind == null) rawPreview(uri) else null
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
            val t = runCatching { writer.create(s, m.name, m.kind) }.getOrElse { failed += "${m.name}: ${it.message}"; continue }
            try {
                val v = app.scai.core.transfer.VerifyingOutputStream(t.output)
                (resolver.openInputStream(m.uri) ?: throw java.io.IOException("Cannot read ${m.name}")).use { it.copyTo(v, 256 * 1024) }
                v.close()
                app.scai.core.transfer.FormatCheck.check(m.name, v.head, v.tail(), v.count)?.let { throw java.io.IOException(it) }
                if (m.size > 0 && v.count != m.size) throw java.io.IOException("Copied ${v.count} of ${m.size} bytes")
                val stored = t.storedSize()
                if (stored >= 0 && stored != v.count) throw java.io.IOException("Storage reports $stored bytes, expected ${v.count}")
                t.publish(); saved++
            } catch (e: Exception) {
                t.abort(); failed += "${m.name}: ${e.message}"
            }
        }
        SaveResult(saved, already, failed)
    }

    /** RAW (ARW) files carry an embedded JPEG preview; use it when the system cannot thumbnail RAW. */
    private fun rawPreview(uri: Uri): Bitmap? = runCatching {
        resolver.openInputStream(uri)?.use { ExifInterface(it).thumbnailBitmap }
    }.getOrNull()

    suspend fun details(m: LocalMedia): MediaDetails = withContext(Dispatchers.IO) {
        val rows = mutableListOf<Pair<String, String>>()
        rows += "File" to m.name
        rows += "Size" to formatBytes(m.size)
        rows += "Type" to m.mime.ifBlank { m.kind.name }
        rows += "Location" to "${m.location.name.lowercase().replaceFirstChar { it.uppercase() }} · ${m.folder}"
        if (m.width > 0) rows += "Dimensions" to "${m.width} × ${m.height}"
        if (m.kind == MediaKind.VIDEO) {
            runCatching {
                MediaMetadataRetriever().use { r ->
                    r.setDataSource(context, m.uri)
                    r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull()?.let { rows += "Duration" to formatDuration(it) }
                    val w = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH); val h = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
                    if (w != null && h != null) rows += "Resolution" to "$w × $h"
                    r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_CAPTURE_FRAMERATE)?.let { rows += "Frame rate" to "${it.toFloatOrNull()?.let { f -> "%.2f".format(f) } ?: it} fps" }
                    r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITRATE)?.toLongOrNull()?.let { rows += "Bit rate" to "${it / 1_000_000} Mbps" }
                    r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_MIMETYPE)?.let { rows += "Container" to it }
                    if (Build.VERSION.SDK_INT >= 30) r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_COLOR_TRANSFER)?.let {
                        rows += "Transfer" to when (it) { "6" -> "HLG"; "7" -> "PQ"; "3" -> "SDR (BT.709)"; else -> it }
                    }
                    r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DATE)?.let { rows += "Recorded" to it }
                    r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_LOCATION)?.let { rows += "Location data" to it }
                }
            }
        } else {
            runCatching {
                resolver.openInputStream(m.uri)?.use { input ->
                    val e = ExifInterface(input)
                    fun add(label: String, tag: String, fmt: (String) -> String = { it }) { e.getAttribute(tag)?.takeIf { it.isNotBlank() }?.let { rows += label to fmt(it) } }
                    add("Camera", ExifInterface.TAG_MODEL)
                    add("Lens", ExifInterface.TAG_LENS_MODEL)
                    add("Captured", ExifInterface.TAG_DATETIME_ORIGINAL)
                    add("Shutter", ExifInterface.TAG_EXPOSURE_TIME) { v -> v.toDoubleOrNull()?.let { if (it < 1) "1/${(1 / it).toInt()}" else "${it}s" } ?: v }
                    add("Aperture", ExifInterface.TAG_F_NUMBER) { "f/$it" }
                    add("ISO", ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY)
                    add("Exposure comp.", ExifInterface.TAG_EXPOSURE_BIAS_VALUE) { "$it EV" }
                    add("Focal length", ExifInterface.TAG_FOCAL_LENGTH) { v -> v.split('/').let { p -> if (p.size == 2) "${(p[0].toDouble() / p[1].toDouble()).toInt()} mm" else v } }
                    add("Focal length (35mm)", ExifInterface.TAG_FOCAL_LENGTH_IN_35MM_FILM) { "$it mm" }
                    add("White balance", ExifInterface.TAG_WHITE_BALANCE) { if (it == "0") "Auto" else "Manual" }
                    add("Metering", ExifInterface.TAG_METERING_MODE)
                    add("Program", ExifInterface.TAG_EXPOSURE_PROGRAM)
                    add("Flash", ExifInterface.TAG_FLASH)
                    if (e.getAttributeInt(ExifInterface.TAG_PIXEL_X_DIMENSION, 0) > 0)
                        rows += "Pixels" to "${e.getAttribute(ExifInterface.TAG_PIXEL_X_DIMENSION)} × ${e.getAttribute(ExifInterface.TAG_PIXEL_Y_DIMENSION)}"
                    e.latLong?.let { rows += "GPS" to "%.5f, %.5f".format(it[0], it[1]) }
                    add("Software", ExifInterface.TAG_SOFTWARE)
                }
            }
        }
        db.recent(2000).firstOrNull { it.destUri == m.uri.toString() }?.let { r ->
            rows += "Transferred from" to "${r.cameraModel} (${r.origin.name.lowercase().replace('_', ' ')})"
            r.sha256?.let { rows += "SHA-256" to it.take(16) + "…" }
            if (r.reducedPostview) rows += "Note" to "Reduced postview (camera did not provide the original)"
            if (r.preview) rows += "Note" to "Optimized preview copy"
        }
        MediaDetails(rows)
    }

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
     * Deletes items. Gallery items not created by SCAI need user confirmation on Android 11+;
     * in that case a PendingIntent is returned for the UI to launch.
     */
    suspend fun delete(items: Collection<LocalMedia>): PendingIntent? = withContext(Dispatchers.IO) {
        val gallery = items.filter { it.location == MediaLocation.GALLERY }
        items.filter { it.location != MediaLocation.GALLERY }.forEach { m ->
            when (m.location) {
                MediaLocation.PRIVATE -> File(app.scai.core.transfer.MediaWriter.privateDir(context), m.name).delete()
                MediaLocation.FOLDER -> runCatching { DocumentFile.fromSingleUri(context, m.uri)?.delete() }
                else -> {}
            }
        }
        var pending: PendingIntent? = null
        if (gallery.isNotEmpty()) {
            val failed = gallery.filter { m -> runCatching { resolver.delete(m.uri, null, null) > 0 }.getOrDefault(false).not() }
            if (failed.isNotEmpty() && Build.VERSION.SDK_INT >= 30) pending = MediaStore.createDeleteRequest(resolver, failed.map { it.uri })
        }
        db.forgetUris(items.map { it.key })
        _items.value = _items.value.filterNot { i -> items.any { it.key == i.key } }
        pending
    }

    fun storageStats(): StorageStats {
        val stat = StatFs(context.getExternalFilesDir(null)?.path ?: context.filesDir.path)
        val scai = _items.value
        return StorageStats(stat.availableBytes, stat.totalBytes, scai.sumOf { it.size }, scai.size)
    }

    companion object {
        /** SQL LIKE pattern and regex for `yyyy-MM-dd` date subfolders. */
        const val DATE_DIR_PATTERN = "____-__-__"
        val DATE_DIR = Regex("\\d{4}-\\d{2}-\\d{2}")
        fun formatBytes(b: Long): String = when {
            b < 0 -> "—"
            b < 1024 -> "$b B"
            b < 1024 * 1024 -> "%.1f KB".format(b / 1024.0)
            b < 1024L * 1024 * 1024 -> "%.1f MB".format(b / 1048576.0)
            else -> "%.2f GB".format(b / 1073741824.0)
        }

        fun formatDuration(ms: Long): String {
            val s = ms / 1000
            return if (s >= 3600) "%d:%02d:%02d".format(s / 3600, (s / 60) % 60, s % 60) else "%d:%02d".format(s / 60, s % 60)
        }
    }
}

package app.scai.core.transfer

import android.content.ContentResolver
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.os.ParcelFileDescriptor
import android.provider.DocumentsContract
import android.provider.MediaStore
import android.system.Os
import android.system.OsConstants
import androidx.core.content.FileProvider
import androidx.documentfile.provider.DocumentFile
import app.scai.core.ptp.PtpObjectInfo
import app.scai.core.camera.MediaKind
import app.scai.core.error.UserFacingException
import app.scai.settings.StorageDestination
import app.scai.settings.TransferSettings
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.io.OutputStream
import java.security.MessageDigest

/** Counts, hashes and samples the head/tail of everything written, for verification. */
class VerifyingOutputStream(
    private val delegate: OutputStream,
    private val cancelled: () -> Boolean = { false },
) : OutputStream() {
    private val digest = MessageDigest.getInstance("SHA-256")
    val head = ByteArray(32)
    private val tailRing = ByteArray(32)
    private val boxes = BoxChain()
    var count = 0L; private set

    override fun write(b: Int) = write(byteArrayOf(b.toByte()), 0, 1)

    override fun write(b: ByteArray, off: Int, len: Int) {
        if (cancelled()) throw IOException("Cancelled")
        delegate.write(b, off, len)
        digest.update(b, off, len)
        boxes.add(b, off, len)
        for (i in 0 until len) {
            val pos = count + i
            if (pos < head.size) head[pos.toInt()] = b[off + i]
            tailRing[(pos % tailRing.size).toInt()] = b[off + i]
        }
        count += len
    }

    /** Last up to 32 bytes in order. */
    fun tail(): ByteArray {
        val n = minOf(count, tailRing.size.toLong()).toInt()
        return ByteArray(n) { i -> tailRing[((count - n + i) % tailRing.size).toInt()] }
    }

    /** For an MP4 or MOV file called [name]: how many bytes it lacks by its own structure, or null when nothing is known to be missing. */
    fun missingMovieBytes(name: String): Long? =
        if (name.substringAfterLast('.', "").lowercase() in setOf("mp4", "mov", "m4v")) boxes.missing() else null

    fun sha256(): String = digest.digest().joinToString("") { "%02x".format(it) }

    override fun flush() = delegate.flush()
    override fun close() = delegate.close()
}

/** Compares what arrived with the size that the camera gave. */
object SizeCheck {
    /** The camera gave the exact size; "4 GB or more" is none. */
    fun exact(expected: Long): Boolean = expected > 0 && expected != PtpObjectInfo.SIZE_4GB_OR_MORE

    fun complete(count: Long, expected: Long): Boolean = when {
        expected <= 0 -> true // no size given
        expected == PtpObjectInfo.SIZE_4GB_OR_MORE -> count >= expected
        // A camera that only gives the lower 32 bits of a larger file's size is not wrong about the file.
        else -> count == expected || (expected < PtpObjectInfo.SIZE_4GB_OR_MORE && count > expected && (count and PtpObjectInfo.SIZE_4GB_OR_MORE) == expected)
    }
}

/**
 * Follows the outermost boxes of an MP4 or MOV file while it is written. Each box says how long it is, so a box that reaches
 * beyond the end of the file shows that data is missing: the only sign of it when the camera cannot tell the size (4 GB or more).
 */
class BoxChain {
    private val header = ByteArray(16)
    private var have = 0
    private var next = 0L // where the box starts whose header is awaited or being read
    private var pos = 0L
    private var following = true

    fun add(b: ByteArray, off: Int, len: Int) {
        var i = 0
        while (following && i < len) {
            if (have == 0 && pos + i < next) { // inside a box
                i += minOf(next - (pos + i), (len - i).toLong()).toInt()
                continue
            }
            header[have++] = b[off + i++]
            if (have == 8) {
                val size = number(0, 4)
                when {
                    (4..7).any { header[it] < 0x20 } -> following = false // no box: something else that the camera put behind the movie
                    size == 1L -> Unit // the size follows in 64 bits
                    size < 8 -> following = false // 0: up to the end of the file
                    else -> { next += size; have = 0 }
                }
            } else if (have == 16) {
                val size = number(8, 8)
                if (size < 16) following = false else { next += size; have = 0 }
            }
        }
        pos += len
    }

    private fun number(at: Int, bytes: Int) = (at until at + bytes).fold(0L) { n, i -> (n shl 8) or (header[i].toLong() and 0xFF) }

    /** Bytes that the last box promises and that never came; null when there are none or the structure could not be followed. */
    fun missing(): Long? = (next - pos).takeIf { following && it > 0 }
}

object FormatCheck {
    /** Returns null if the content looks like a valid file of its extension, else a reason. */
    fun check(name: String, head: ByteArray, tail: ByteArray, size: Long): String? {
        if (size <= 0) return "Empty file"
        val ext = name.substringAfterLast('.', "").lowercase()
        fun headIs(vararg b: Int) = b.indices.all { head.size > it && (head[it].toInt() and 0xFF) == b[it] }
        fun box() = String(head.copyOfRange(4, 8), Charsets.ISO_8859_1)
        return when (ext) {
            "jpg", "jpeg" -> when {
                !headIs(0xFF, 0xD8) -> "Not a JPEG (missing start marker)"
                !containsEoi(tail) -> "JPEG is truncated (missing end marker)"
                else -> null
            }
            "arw", "srf", "sr2", "dng", "tif", "tiff" ->
                if (headIs(0x49, 0x49, 0x2A, 0x00) || headIs(0x4D, 0x4D, 0x00, 0x2A)) null else "Not a TIFF-based RAW file"
            "hif", "heif", "heic", "mp4", "m4v", "3gp" ->
                if (size >= 8 && box() == "ftyp") null else "Container header missing (ftyp)"
            "mov" -> if (size >= 8 && box() in setOf("ftyp", "wide", "mdat", "moov", "free", "skip", "pnot")) null else "QuickTime header missing"
            "mts", "m2ts" -> if (size >= 5 && (head[4].toInt() and 0xFF) == 0x47) null else "MPEG-TS sync byte missing"
            else -> null
        }
    }

    private fun containsEoi(tail: ByteArray): Boolean {
        for (i in tail.size - 2 downTo 0) {
            if ((tail[i].toInt() and 0xFF) == 0xFF && (tail[i + 1].toInt() and 0xFF) == 0xD9) return true
        }
        return false
    }

    fun mime(name: String, kind: MediaKind): String = when (name.substringAfterLast('.', "").lowercase()) {
        "jpg", "jpeg" -> "image/jpeg"
        "hif", "heif" -> "image/heif"
        "heic" -> "image/heic"
        "arw", "srf", "sr2" -> "image/x-sony-arw"
        "dng" -> "image/x-adobe-dng"
        "tif", "tiff" -> "image/tiff"
        "png" -> "image/png"
        "mp4", "m4v" -> "video/mp4"
        "mov" -> "video/quicktime"
        "mts", "m2ts" -> "video/mp2t"
        "avi" -> "video/x-msvideo"
        "mxf" -> "application/mxf"
        else -> when (kind) { MediaKind.VIDEO -> "video/mp4"; MediaKind.PHOTO -> "image/jpeg"; else -> "application/octet-stream" }
    }
}

/** An open destination. Nothing becomes visible until [publish] is called. */
class WriteTarget(
    val output: OutputStream,
    val label: String,
    private val sizeOnDisk: () -> Long,
    private val doPublish: () -> Uri,
    private val doAbort: () -> Unit,
    private val doOpen: () -> ParcelFileDescriptor? = { null },
) {
    /** The same file, still empty, for reading and writing at any place; null where that is not possible. [output] is not used then. */
    fun open(): ParcelFileDescriptor? {
        val f = runCatching { doOpen() }.getOrNull() ?: return null
        // Some folders belong to an online drive and only take one byte after the other.
        if (runCatching { Os.lseek(f.fileDescriptor, 0, OsConstants.SEEK_CUR) }.isFailure) { runCatching { f.close() }; return null }
        runCatching { output.close() }; return f
    }
    fun storedSize(): Long = runCatching { sizeOnDisk() }.getOrDefault(-1L)
    fun publish(): Uri = doPublish()
    fun abort() = runCatching { output.close() }.also { runCatching { doAbort() } }
}

/** Creates destinations in MediaStore (Gallery), SCAI's private library, or a user-selected folder. */
class MediaWriter(private val context: Context) {
    private val resolver: ContentResolver = context.contentResolver

    val privateDir: File get() = privateDir(context)

    /**
     * Opens a destination for [name]. With [TransferSettings.organizeByDate] the Gallery and
     * chosen-folder destinations use a `yyyy-MM-dd` subfolder of [dateMillis] (the capture date
     * the camera reported, or the time of receipt). SCAI's private library stays flat.
     */
    fun create(settings: TransferSettings, name: String, kind: MediaKind, dateMillis: Long? = null): WriteTarget {
        val sub = if (settings.organizeByDate) dateFolder(dateMillis ?: System.currentTimeMillis()) else null
        return when (settings.destination) {
            StorageDestination.GALLERY -> mediaStore(settings.albumName, name, kind, sub)
            StorageDestination.SCAI_PRIVATE -> private(name)
            StorageDestination.FOLDER -> settings.folderUri?.let { folder(Uri.parse(it), name, kind, settings.folderLabel, sub) }
                ?: mediaStore(settings.albumName, name, kind, sub)
        }
    }

    /**
     * Free bytes where [settings] would save, or null when it cannot be known (a chosen folder may
     * be an SD card, USB drive or cloud provider).
     */
    fun availableBytes(settings: TransferSettings): Long? {
        @Suppress("DEPRECATION") val shared = Environment.getExternalStorageDirectory()
        val dir = when (settings.destination) {
            StorageDestination.SCAI_PRIVATE -> context.filesDir
            StorageDestination.GALLERY -> shared
            StorageDestination.FOLDER -> if (settings.folderUri == null) shared else return null
        }
        return allocatableBytes(dir)?.takeIf { it > 0 }
    }

    /**
     * Bytes that can be written to [dir]'s volume, including cached data Android would clear for
     * the write (StorageManager). Falls back to the file system's free bytes.
     */
    private fun allocatableBytes(dir: File): Long? {
        val sm = context.getSystemService(android.os.storage.StorageManager::class.java)
        return runCatching { sm!!.getAllocatableBytes(sm.getUuidForPath(dir)) }.getOrNull()
            ?: runCatching { android.os.StatFs(dir.path).availableBytes }.getOrNull()
    }

    private fun mediaStore(album: String, name: String, kind: MediaKind, sub: String? = null): WriteTarget {
        val safeAlbum = album.replace(Regex("[^A-Za-z0-9 _.-]"), "_").ifBlank { "SCAI" } + (sub?.let { "/$it" } ?: "")
        val mime = FormatCheck.mime(name, kind)
        val (collection, base) = when (kind) {
            MediaKind.PHOTO, MediaKind.RAW -> MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY) to Environment.DIRECTORY_PICTURES
            MediaKind.VIDEO -> MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY) to Environment.DIRECTORY_MOVIES
            MediaKind.OTHER -> MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY) to Environment.DIRECTORY_DOWNLOADS
        }
        fun insert(col: Uri, dir: String, m: String): Uri? = runCatching {
            resolver.insert(col, ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, name)
                put(MediaStore.MediaColumns.MIME_TYPE, m)
                put(MediaStore.MediaColumns.RELATIVE_PATH, "$dir/$safeAlbum")
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            })
        }.getOrNull()
        // Some OEM MediaProviders reject RAW mime types in Pictures; fall back to Downloads/<album>.
        var dirUsed = base
        val uri = insert(collection, base, mime)
            ?: insert(MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY), Environment.DIRECTORY_DOWNLOADS, mime)
                ?.also { dirUsed = Environment.DIRECTORY_DOWNLOADS }
            ?: throw UserFacingException("Android did not let SCAI create the file. The phone may be full.")
        val out = resolver.openOutputStream(uri, "w") ?: run { resolver.delete(uri, null, null); throw UserFacingException("The file could not be written.") }
        return WriteTarget(
            output = out.buffered(256 * 1024),
            label = "Gallery · $dirUsed/$safeAlbum",
            // The bytes actually on disk, from the file itself. MediaStore's SIZE column is 0 for a
            // pending item until it is published and scanned (seen on Android 10), so checking it
            // rejected every correctly written photo and deleted it.
            sizeOnDisk = {
                resolver.openFileDescriptor(uri, "r")?.use { it.statSize } ?: -1L
            },
            doPublish = {
                resolver.update(uri, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
                uri
            },
            doAbort = { resolver.delete(uri, null, null) },
            doOpen = { resolver.openFileDescriptor(uri, "rw") },
        )
    }

    private fun uniqueFile(dir: File, name: String): File {
        var f = File(dir, name)
        var i = 1
        val base = name.substringBeforeLast('.'); val ext = name.substringAfterLast('.', "")
        while (f.exists()) { f = File(dir, if (ext.isEmpty()) "$base ($i)" else "$base ($i).$ext"); i++ }
        return f
    }

    private fun private(name: String): WriteTarget {
        val final = uniqueFile(privateDir, name)
        val part = File(privateDir, ".${final.name}.part")
        val out = FileOutputStream(part)
        return WriteTarget(
            output = out.buffered(256 * 1024),
            label = "Only in SCAI",
            sizeOnDisk = { part.length().takeIf { part.exists() } ?: final.length() },
            doPublish = {
                // Resolve the URI before renaming so a failure can never orphan a published file.
                val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", final)
                if (!part.renameTo(final)) throw UserFacingException("The file could not be written.")
                uri
            },
            doAbort = { part.delete() },
            doOpen = { ParcelFileDescriptor.open(part, ParcelFileDescriptor.MODE_READ_WRITE) },
        )
    }

    private fun folder(tree: Uri, name: String, kind: MediaKind, label: String?, sub: String? = null): WriteTarget {
        val root = DocumentFile.fromTreeUri(context, tree) ?: throw UserFacingException("The folder you chose is no longer there. Choose another one in Settings.")
        if (!root.canWrite()) throw UserFacingException("SCAI may no longer write to the folder you chose. Choose it again in Settings.")
        val dir = if (sub == null) root else (root.findFile(sub)?.takeIf { it.isDirectory } ?: root.createDirectory(sub)
            ?: throw UserFacingException("The file could not be written to the folder you chose."))
        val doc = dir.createFile("application/octet-stream", "$name.part") ?: throw UserFacingException("The file could not be written to the folder you chose.")
        val out = resolver.openOutputStream(doc.uri, "w") ?: throw UserFacingException("The file could not be written to the folder you chose.")
        return WriteTarget(
            output = out.buffered(256 * 1024),
            label = "Folder · ${label ?: root.name ?: "selected"}" + (sub?.let { "/$it" } ?: ""),
            sizeOnDisk = { DocumentFile.fromSingleUri(context, doc.uri)?.length() ?: -1L },
            doPublish = {
                val existing = dir.findFile(name)
                val finalName = if (existing == null) name else {
                    val base = name.substringBeforeLast('.'); val ext = name.substringAfterLast('.', "")
                    "$base (${System.currentTimeMillis() % 100000}).$ext"
                }
                DocumentsContract.renameDocument(resolver, doc.uri, finalName) ?: doc.uri
            },
            doAbort = { doc.delete() },
            doOpen = { resolver.openFileDescriptor(doc.uri, "rw") },
        )
    }

    fun exists(uriString: String?): Boolean {
        if (uriString == null) return false
        return runCatching {
            resolver.openFileDescriptor(Uri.parse(uriString), "r")?.use { true } ?: false
        }.getOrDefault(false)
    }

    companion object {
        /** Date subfolder name (`yyyy-MM-dd`, local time). */
        fun dateFolder(millis: Long): String = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date(millis))

        /** SCAI's private library (internal app storage; hidden from gallery apps). */
        fun privateDir(context: Context): File = File(context.filesDir, "Library").apply { mkdirs() }
    }

    /**
     * Removes partial files left by a run that was killed mid-transfer (created before [before]):
     * private-library `.part` files, preview temp files, and SCAI's own still-pending MediaStore
     * items (never published, invisible in the gallery). Published files are never touched.
     * @return number of items removed
     */
    fun cleanupOrphans(before: Long): Int {
        var n = 0
        privateDir.listFiles()?.filter { it.name.startsWith(".") && it.name.endsWith(".part") && it.lastModified() < before }
            ?.forEach { if (it.delete()) n++ }
        File(context.cacheDir, "transfer").listFiles()?.filter { it.lastModified() < before }?.forEach { if (it.delete()) n++ }
        n += cleanupPendingMediaStore(before)
        return n
    }

    private fun cleanupPendingMediaStore(before: Long): Int {
        var n = 0
        val beforeSec = (before / 1000).toString()
        for (base in listOf(MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY),
            MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY),
            MediaStore.Downloads.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY))) {
            runCatching {
                // Files that another app is still writing can be listed too, and are none of SCAI's business.
                val sel = "${MediaStore.MediaColumns.IS_PENDING}=1 AND ${MediaStore.MediaColumns.DATE_ADDED}<? AND ${MediaStore.MediaColumns.OWNER_PACKAGE_NAME}=?"
                val with = arrayOf(beforeSec, context.packageName)
                val cursor = if (android.os.Build.VERSION.SDK_INT >= 30) {
                    resolver.query(base, arrayOf(MediaStore.MediaColumns._ID), android.os.Bundle().apply {
                        putString(ContentResolver.QUERY_ARG_SQL_SELECTION, sel)
                        putStringArray(ContentResolver.QUERY_ARG_SQL_SELECTION_ARGS, with)
                        putInt(MediaStore.QUERY_ARG_MATCH_PENDING, MediaStore.MATCH_ONLY)
                    }, null)
                } else {
                    @Suppress("DEPRECATION")
                    resolver.query(MediaStore.setIncludePending(base), arrayOf(MediaStore.MediaColumns._ID), sel, with, null)
                }
                cursor?.use { c ->
                    while (c.moveToNext()) {
                        val uri = android.content.ContentUris.withAppendedId(base, c.getLong(0))
                        if (runCatching { resolver.delete(uri, null, null) }.getOrDefault(0) > 0) n++
                    }
                }
            }
        }
        return n
    }

    fun tempFile(name: String): File = File(context.cacheDir, "transfer").apply { mkdirs() }.let { File(it, "${System.nanoTime()}_$name") }
}

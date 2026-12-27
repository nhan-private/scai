package app.scai.core.frames

import android.app.ActivityManager
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import app.scai.core.camera.MediaKind
import app.scai.core.error.UserFacingException
import app.scai.core.log.ScaiLog
import app.scai.core.transfer.FormatCheck
import app.scai.core.transfer.MediaWriter
import app.scai.core.transfer.TransferManager
import app.scai.core.transfer.VerifyingOutputStream
import app.scai.settings.TransferSettings
import java.io.File
import java.time.ZoneId
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

/** Writes a framed photo as a new JPEG. The photo itself is only read. */
class FrameExporter(private val context: Context, private val loader: PhotoLoader, private val renderer: FrameRenderer, private val writer: MediaWriter, private val settings: () -> TransferSettings) {
    /** [smaller]: the phone had too little memory for every pixel of the photo. */
    class Saved(val uri: Uri, val name: String, val place: String, val width: Int, val height: Int, val smaller: Boolean)

    /** Pixels that a picture may have here; four bytes each while it is drawn. */
    private fun room(): Long {
        val m = ActivityManager.MemoryInfo().also { (context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager).getMemoryInfo(it) }
        return ((m.availMem - m.threshold) / 2 / 4).coerceIn(LEAST, MOST)
    }

    fun save(photo: FramePhoto, style: FrameStyle, room: Long = room()): Saved {
        val sheet = renderer.compose(photo, style)
        // One unit of the sheet in pixels of the photo, so that the photo keeps its own size in the frame.
        val full = Kit.unit(photo.width, photo.height)
        var k = min(1.0, sqrt(room / (sheet.w.toDouble() * full * sheet.h * full))).toFloat()
        var out: Bitmap? = null; var smaller = k < .999f
        repeat(3) {
            if (out == null) try { out = draw(photo, style, sheet, full * k, room) } catch (_: OutOfMemoryError) { ScaiLog.w("Frames", "Too little memory at ${(k * 100).roundToInt()} %"); k *= .6f; smaller = true }
        }
        val b = out ?: throw UserFacingException("This phone has too little memory for the photo. Close other apps, then try again.")
        val tmp = File.createTempFile("frame", ".jpg", context.cacheDir)
        try {
            val w = b.width; val h = b.height
            if (!tmp.outputStream().buffered().use { b.compress(Bitmap.CompressFormat.JPEG, QUALITY, it) }) throw UserFacingException(TransferManager.NOT_WRITTEN)
            b.recycle(); out = null
            details(Uri.parse(photo.key), tmp, w, h)
            val name = photo.name.substringBeforeLast('.').take(100) + "_SCAI.jpg"
            val taken = photo.info.taken?.atZone(ZoneId.systemDefault())?.toInstant()?.toEpochMilli()
            val target = writer.create(settings(), name, MediaKind.PHOTO, taken)
            try {
                val v = VerifyingOutputStream(target.output)
                tmp.inputStream().use { it.copyTo(v, 256 * 1024) }; v.close()
                if (v.count != tmp.length()) throw UserFacingException(TransferManager.INCOMPLETE)
                FormatCheck.check(name, v.head, v.tail(), v.count)?.let { ScaiLog.w("Frames", "Check failed: $it"); throw UserFacingException(TransferManager.DAMAGED) }
                val stored = target.storedSize(); if (stored >= 0 && stored != v.count) throw UserFacingException(TransferManager.NOT_WRITTEN)
                return Saved(target.publish(), name, target.label, w, h, smaller)
            } catch (e: Exception) { target.abort(); throw e }
        } finally { out?.recycle(); tmp.delete() }
    }

    /** The finished picture with [scale] pixels per unit. The photo lies on whole pixels: in full size every one of its pixels stays what it is. */
    internal fun draw(photo: FramePhoto, style: FrameStyle, sheet: Comp, scale: Float, room: Long = 0): Bitmap {
        val fit = Fit.of(sheet, scale); val b = Bitmap.createBitmap(fit.w, fit.h, Bitmap.Config.ARGB_8888)
        // [room] is half of the free memory in pixels; of what the picture leaves of all of it, a strip gets a third.
        try { loader.full(photo, scale, (2 * room - fit.w.toLong() * fit.h) / 3).use { p -> renderer.paint(Canvas(b), renderer.compose(photo, style, p), fit) } } catch (e: Throwable) { b.recycle(); throw e }
        return b
    }

    /** The details of the photo go along; the place does not, because framed photos are made to be shown around. */
    private fun details(from: Uri, to: File, w: Int, h: Int) {
        runCatching {
            val source = context.contentResolver.openInputStream(from)?.use { ExifInterface(it) } ?: return
            val e = ExifInterface(to)
            TAGS.forEach { tag -> source.getAttribute(tag)?.let { e.setAttribute(tag, it) } }
            e.setAttribute(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL.toString())
            e.setAttribute(ExifInterface.TAG_PIXEL_X_DIMENSION, w.toString()); e.setAttribute(ExifInterface.TAG_PIXEL_Y_DIMENSION, h.toString())
            e.setAttribute(ExifInterface.TAG_SOFTWARE, "SCAI")
            e.saveAttributes()
        }.onFailure { ScaiLog.w("Frames", "Details not copied: ${it.javaClass.simpleName}: ${it.message}") }
    }

    private companion object {
        const val QUALITY = 95; const val LEAST = 4_000_000L; const val MOST = 90_000_000L
        val TAGS = listOf(
            ExifInterface.TAG_MAKE, ExifInterface.TAG_MODEL, ExifInterface.TAG_LENS_MAKE, ExifInterface.TAG_LENS_MODEL, ExifInterface.TAG_LENS_SPECIFICATION, ExifInterface.TAG_FOCAL_LENGTH, ExifInterface.TAG_FOCAL_LENGTH_IN_35MM_FILM,
            ExifInterface.TAG_F_NUMBER, ExifInterface.TAG_EXPOSURE_TIME, ExifInterface.TAG_PHOTOGRAPHIC_SENSITIVITY, ExifInterface.TAG_SENSITIVITY_TYPE, ExifInterface.TAG_EXPOSURE_BIAS_VALUE, ExifInterface.TAG_EXPOSURE_PROGRAM, ExifInterface.TAG_EXPOSURE_MODE,
            ExifInterface.TAG_METERING_MODE, ExifInterface.TAG_WHITE_BALANCE, ExifInterface.TAG_LIGHT_SOURCE, ExifInterface.TAG_FLASH, ExifInterface.TAG_DATETIME, ExifInterface.TAG_DATETIME_ORIGINAL, ExifInterface.TAG_DATETIME_DIGITIZED,
            ExifInterface.TAG_OFFSET_TIME, ExifInterface.TAG_OFFSET_TIME_ORIGINAL, ExifInterface.TAG_OFFSET_TIME_DIGITIZED, ExifInterface.TAG_ARTIST, ExifInterface.TAG_COPYRIGHT,
        )
    }
}

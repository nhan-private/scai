package app.scai.core.frames

import android.content.ContentResolver
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapRegionDecoder
import android.graphics.Canvas
import android.graphics.ColorSpace
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.net.Uri
import android.provider.OpenableColumns
import androidx.exifinterface.media.ExifInterface
import app.scai.core.error.UserFacingException
import app.scai.core.log.ScaiLog
import app.scai.core.media.LocalMediaRepository
import app.scai.core.media.RawPicture
import java.io.Closeable
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Opens photos for framing: a small copy for the screen, the whole file for saving. The file itself is only ever read. */
class PhotoLoader(context: Context) {
    private val resolver: ContentResolver = context.contentResolver
    private val movies = MovieLoader(context)
    fun isMovie(uri: Uri, name: String = name(uri)): Boolean = movies.isMovie(uri, name)

    fun name(uri: Uri): String = runCatching {
        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null }
    }.getOrNull()?.takeIf { it.isNotBlank() } ?: uri.lastPathSegment?.substringAfterLast('/')?.takeIf { it.isNotBlank() } ?: "photo.jpg"

    private fun exif(uri: Uri): ExifInterface? = runCatching { resolver.openInputStream(uri)?.use { ExifInterface(it) } }.getOrNull()

    /** What the photo or the video says about itself, without opening the picture. */
    fun details(uri: Uri): PhotoInfo = if (isMovie(uri)) movies.details(uri) else details(exif(uri))
    private fun details(e: ExifInterface?): PhotoInfo = e?.let { runCatching { PhotoInfo.of(it) }.getOrNull() } ?: PhotoInfo()

    fun open(uri: Uri, name: String = name(uri), long: Int = FramePhoto.SMALL): FramePhoto {
        if (isMovie(uri, name)) return movies.open(uri, name, long)
        val e = exif(uri); val info = details(e)
        if (raw(uri, name)) {
            // SCAI does not develop RAW files for a frame: it uses the finished JPEG that the camera puts into each of them.
            val jpeg = RawPicture.largest(resolver, uri); val turn = e.turn()
            if (jpeg != null) {
                val size = BitmapFactory.Options().apply { inJustDecodeBounds = true }.also { BitmapFactory.decodeByteArray(jpeg, 0, jpeg.size, it) }
                if (size.outWidth > 0) {
                    var sample = 1; while (max(size.outWidth, size.outHeight) / (sample * 2) >= long) sample *= 2
                    val b = BitmapFactory.decodeByteArray(jpeg, 0, jpeg.size, BitmapFactory.Options().apply { inSampleSize = sample; inPreferredColorSpace = ColorSpace.get(ColorSpace.Named.SRGB) })
                    if (b != null) return FramePhoto(uri.toString(), name, small(LocalMediaRepository.orient(b, turn), long), if (swaps(turn)) size.outHeight else size.outWidth, if (swaps(turn)) size.outWidth else size.outHeight, info)
                }
            }
            LocalMediaRepository.rawPreview(resolver, uri)?.let { b -> return FramePhoto(uri.toString(), name, small(b, long), b.width, b.height, info) }
        }
        var w = 0; var h = 0
        val b = runCatching {
            ImageDecoder.decodeBitmap(ImageDecoder.createSource(resolver, uri)) { d, i, _ ->
                w = i.size.width; h = i.size.height // already upright
                val f = FramePhoto.fits(w, h, long)
                if (f < 1f) d.setTargetSize(max(1, (w * f).roundToInt()), max(1, (h * f).roundToInt()))
                d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                d.setTargetColorSpace(ColorSpace.get(ColorSpace.Named.SRGB))
            }
        }.getOrElse { ScaiLog.w("Frames", "$name: ${it.javaClass.simpleName}: ${it.message}"); throw UserFacingException(UNREADABLE) }
        return FramePhoto(uri.toString(), name, small(b, long), w, h, info)
    }

    private fun raw(uri: Uri, name: String) = isRaw(name) || runCatching { resolver.getType(uri) }.getOrNull() in RAW_TYPES
    private fun ExifInterface?.turn() = this?.getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL) ?: ExifInterface.ORIENTATION_NORMAL
    private fun swaps(turn: Int) = turn >= ExifInterface.ORIENTATION_TRANSPOSE && turn <= ExifInterface.ORIENTATION_ROTATE_270

    private fun small(b: Bitmap, long: Int): Bitmap = FramePhoto.fits(b.width, b.height, long).let { f ->
        if (f >= 1f && b.config == Bitmap.Config.ARGB_8888) b else Raster.scaled(b, max(1, (b.width * f).roundToInt()), max(1, (b.height * f).roundToInt()))
    }

    /**
     * The photo in full size, handed to a frame in strips so that it never lies in the memory as a whole beside the finished picture. A strip has
     * [pixels] at most: a JPEG is read again from its beginning for each of them, so larger ones are faster.
     */
    internal fun full(photo: FramePhoto, scale: Float, pixels: Long = 0): FullPhoto {
        val uri = Uri.parse(photo.key)
        val turn = exif(uri).turn()
        val jpeg = if (raw(uri, photo.name)) RawPicture.largest(resolver, uri) else null
        val regions = runCatching {
            @Suppress("DEPRECATION")
            if (jpeg != null) BitmapRegionDecoder.newInstance(jpeg, 0, jpeg.size, false) else resolver.openInputStream(uri)?.use { BitmapRegionDecoder.newInstance(it, false) }
        }.getOrNull()
        // The decoder does not turn the photo; its size tells whether it counts the same way as ImageDecoder did.
        val matrix = LocalMediaRepository.orientationMatrix(turn)
        if (regions != null) {
            val swapped = swaps(turn)
            if (regions.width == (if (swapped) photo.height else photo.width) && regions.height == (if (swapped) photo.width else photo.height)) return Strips(regions, matrix, scale, pixels.coerceIn(STRIP, 4 * STRIP).toInt())
            regions.recycle()
        }
        val b = runCatching {
            ImageDecoder.decodeBitmap(ImageDecoder.createSource(resolver, uri)) { d, i, _ ->
                val f = min(1f, scale); if (f < 1f) d.setTargetSize(max(1, (i.size.width * f).roundToInt()), max(1, (i.size.height * f).roundToInt()))
                d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE; d.setTargetColorSpace(ColorSpace.get(ColorSpace.Named.SRGB))
            }
        }.getOrElse { if (it is OutOfMemoryError) throw it else (if (raw(uri, photo.name)) LocalMediaRepository.rawPreview(resolver, uri) else null) ?: throw UserFacingException(UNREADABLE) }
        return Whole(b)
    }

    internal interface FullPhoto : PhotoPainter, Closeable

    private class Whole(private val b: Bitmap) : FullPhoto {
        override fun draw(c: Canvas, to: RectF, crop: RectF) {
            val part = RectF((crop.left * b.width).roundToInt().toFloat(), (crop.top * b.height).roundToInt().toFloat(), (crop.right * b.width).roundToInt().toFloat(), (crop.bottom * b.height).roundToInt().toFloat())
            c.save(); c.clipRect(to); c.concat(Matrix().apply { setRectToRect(part, to, Matrix.ScaleToFit.FILL) })
            c.drawBitmap(b, 0f, 0f, if (c.onWholePixels(max(b.width, b.height))) COPY else PAINT); c.restore()
        }
        override fun close() {}
    }

    private class Strips(private val d: BitmapRegionDecoder, private val turn: Matrix?, private val scale: Float, private val pixels: Int) : FullPhoto {
        override fun draw(c: Canvas, to: RectF, crop: RectF) {
            val w = d.width; val h = d.height
            // From the file's own pixels to the upright photo, 0..1 in both directions, and from there to its place in the frame.
            val m = Matrix(turn ?: Matrix())
            val box = RectF(0f, 0f, w.toFloat(), h.toFloat()).also { m.mapRect(it) }
            m.postTranslate(-box.left, -box.top); m.postScale(1 / box.width(), 1 / box.height())
            m.postTranslate(-crop.left, -crop.top); m.postScale(to.width() / crop.width(), to.height() / crop.height()); m.postTranslate(to.left, to.top)
            // On the small screen of a drawn camera the photo needs only a part of its pixels.
            val drawn = max(to.width(), to.height()) * c.density1() / max(crop.width(), crop.height()) / max(w, h)
            var sample = 1; while (drawn * sample * 2 <= 1.02f) sample *= 2
            c.save(); c.clipRect(to); c.concat(m); val paint = if (c.onWholePixels(max(w, h)) && sample == 1) COPY else PAINT
            val step = max(256L, pixels.toLong() * sample / w * sample).toInt() / 16 * 16
            var y = 0
            while (y < h) {
                // One line more on each side, so that the smoothing meets the same pixels on both sides of a joint.
                val top = max(0, y - 2 * sample); val bottom = min(h, y + step + 2 * sample)
                val part = Rect(0, top, w, bottom)
                val b = d.decodeRegion(part, BitmapFactory.Options().apply { inSampleSize = sample; inPreferredConfig = Bitmap.Config.ARGB_8888; inPreferredColorSpace = ColorSpace.get(ColorSpace.Named.SRGB) })
                    ?: throw UserFacingException(UNREADABLE)
                c.save(); c.clipRect(0f, y.toFloat(), w.toFloat(), min(h, y + step).toFloat()); c.drawBitmap(b, null, RectF(part), paint); c.restore()
                b.recycle(); y += step
            }
            c.restore()
        }
        /** Pixels per unit of the frame. */
        private fun Canvas.density1(): Float = scale
        override fun close() = d.recycle()
    }

    companion object {
        /**
         * Where one pixel of the photo is one of the picture, also after a quarter turn, the last trace of rounding goes: the photo is copied
         * then, not drawn anew. That is faster, and every pixel stays what it is. [long] is the longer side of the photo. True where it can be copied.
         */
        private fun Canvas.onWholePixels(long: Int): Boolean {
            @Suppress("DEPRECATION") val now = matrix; val v = FloatArray(9).also(now::getValues)
            val whole = FloatArray(9) { v[it].roundToInt().toFloat() }; val moves = setOf(Matrix.MTRANS_X, Matrix.MTRANS_Y)
            val turnedOnly = whole.withIndex().all { (i, n) -> i in moves || abs(n) <= 1f } && abs(whole[Matrix.MSCALE_X]) + abs(whole[Matrix.MSKEW_X]) == 1f
            val copied = turnedOnly && v.withIndex().all { (i, n) -> abs(n - whole[i]) < if (i in moves) .05f else .05f / long }
            if (copied) setMatrix(Matrix().apply { setValues(whole) }); return copied
        }

        const val UNREADABLE = "SCAI cannot open this photo. The file may be damaged or in a format that this phone does not know."
        private const val STRIP = 6_000_000L
        private val PAINT = Paint(Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG)
        /** For pixels that keep their size: smoothing and dithering would change nothing and cost most of the time. */
        private val COPY = Paint().apply { isFilterBitmap = false; isDither = false; isAntiAlias = false }
        private val RAW_TYPES = setOf("image/x-sony-arw", "image/x-adobe-dng")
        fun isRaw(name: String) = name.substringAfterLast('.', "").lowercase() in setOf("arw", "sr2", "srf", "dng")
    }
}

package app.scai

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapRegionDecoder
import android.graphics.Canvas
import android.graphics.ImageDecoder
import android.graphics.Paint
import android.graphics.Rect
import android.net.Uri
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.shadow.api.Shadow
import org.robolectric.shadows.ShadowNativeImageDecoder
import org.robolectric.util.ReflectionHelpers
import java.io.InputStream
import java.nio.ByteBuffer

/**
 * Robolectric's native library looks up a few Java classes when they are needed first, and keeps the thread that asked in a variable without a
 * lock. When two background threads load their first picture at the same moment, one works with the other's thread and the whole test run ends
 * with "Class not found: java/nio/…". On a phone Android has done this long before an app starts. A test that loads pictures in the background
 * calls this first, on one thread.
 */
internal fun settleNativeRuntime() { Bitmap.createBitmap(1, 1, Bitmap.Config.ARGB_8888).copyPixelsToBuffer(ByteBuffer.allocate(4)) }

/**
 * Robolectric cannot decode a photo through a file descriptor, and its region decoder returns empty pictures. These two read the
 * bytes and decode them for real, so that the tests see the pixels of the photo.
 */
@Implements(value = ImageDecoder::class, callNativeMethodsByDefault = true)
class RealImageDecoder : ShadowNativeImageDecoder() {
    companion object {
        @JvmStatic @Implementation fun createSource(r: ContentResolver, u: Uri): ImageDecoder.Source = ImageDecoder.createSource(ByteBuffer.wrap(r.openInputStream(u)!!.use { it.readBytes() }))
    }
}

@Implements(BitmapRegionDecoder::class)
class RealRegionDecoder {
    private lateinit var whole: Bitmap

    @Implementation fun getWidth() = whole.width
    @Implementation fun getHeight() = whole.height
    @Implementation fun recycle() {}
    @Implementation fun decodeRegion(r: Rect, o: BitmapFactory.Options?): Bitmap {
        val s = (o?.inSampleSize ?: 1).coerceAtLeast(1)
        return Bitmap.createBitmap((r.width() + s - 1) / s, (r.height() + s - 1) / s, Bitmap.Config.ARGB_8888).also { b -> Canvas(b).drawBitmap(whole, r, Rect(0, 0, b.width, b.height), Paint(Paint.FILTER_BITMAP_FLAG)) }
    }

    companion object {
        private fun of(bytes: ByteArray): BitmapRegionDecoder = ReflectionHelpers.callConstructor(BitmapRegionDecoder::class.java, ReflectionHelpers.ClassParameter.from(Long::class.javaPrimitiveType, 0L))
            .also { Shadow.extract<RealRegionDecoder>(it).whole = BitmapFactory.decodeByteArray(bytes, 0, bytes.size) }
        @JvmStatic @Implementation fun newInstance(i: InputStream, shared: Boolean): BitmapRegionDecoder = of(i.readBytes())
        @JvmStatic @Implementation fun newInstance(b: ByteArray, from: Int, length: Int, shared: Boolean): BitmapRegionDecoder = of(b.copyOfRange(from, from + length))
    }
}

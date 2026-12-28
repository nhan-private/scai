package app.scai.core.media

import android.app.Application
import android.graphics.Bitmap
import android.graphics.Color
import androidx.exifinterface.media.ExifInterface
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Phase 13 (P12-K6): a RAW file's embedded preview is turned upright with the EXIF orientation.
 * Synthetic bitmaps only; behaviour with real FX30 ARW files is NOT VERIFIED.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class RawPreviewOrientationTest {
    /** 4×2 landscape bitmap, red pixel at the top-left corner. */
    private fun marked(): Bitmap = Bitmap.createBitmap(4, 2, Bitmap.Config.ARGB_8888).apply {
        eraseColor(Color.BLACK); setPixel(0, 0, Color.RED)
    }

    @Test fun uprightImagesAreReturnedUnchanged() {
        val b = marked()
        assertSame(b, LocalMediaRepository.orient(b, ExifInterface.ORIENTATION_NORMAL))
        assertNull(LocalMediaRepository.orientationMatrix(ExifInterface.ORIENTATION_UNDEFINED))
        assertNull(LocalMediaRepository.orientationMatrix(42))
    }

    @Test fun rotate90TurnsAPortraitShotUpright() {
        val r = LocalMediaRepository.orient(marked(), ExifInterface.ORIENTATION_ROTATE_90)
        assertEquals(2, r.width); assertEquals(4, r.height)
        // Clockwise: the top-left pixel moves to the top-right corner.
        assertEquals(Color.RED, r.getPixel(1, 0))
    }

    @Test fun rotate270AndRotate180() {
        val r270 = LocalMediaRepository.orient(marked(), ExifInterface.ORIENTATION_ROTATE_270)
        assertEquals(2, r270.width); assertEquals(Color.RED, r270.getPixel(0, 3))
        val r180 = LocalMediaRepository.orient(marked(), ExifInterface.ORIENTATION_ROTATE_180)
        assertEquals(4, r180.width); assertEquals(Color.RED, r180.getPixel(3, 1))
    }

    @Test fun mirroredOrientations() {
        assertEquals(Color.RED, LocalMediaRepository.orient(marked(), ExifInterface.ORIENTATION_FLIP_HORIZONTAL).getPixel(3, 0))
        assertEquals(Color.RED, LocalMediaRepository.orient(marked(), ExifInterface.ORIENTATION_FLIP_VERTICAL).getPixel(0, 1))
        // Transpose: mirror across the main diagonal, so (0,0) stays at (0,0).
        val tp = LocalMediaRepository.orient(marked(), ExifInterface.ORIENTATION_TRANSPOSE)
        assertEquals(2, tp.width); assertEquals(Color.RED, tp.getPixel(0, 0))
        // Transverse: mirror across the anti-diagonal, so (0,0) goes to the opposite corner.
        val tv = LocalMediaRepository.orient(marked(), ExifInterface.ORIENTATION_TRANSVERSE)
        assertEquals(2, tv.width); assertEquals(Color.RED, tv.getPixel(1, 3))
    }
}

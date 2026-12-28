package app.scai.core.live

import android.graphics.Bitmap
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Phase 17 (P17-B3): the LUT library preview must never use a picture that already went through a LUT. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class LutPreviewSourceTest {
    private fun bmp() = Bitmap.createBitmap(8, 8, Bitmap.Config.ARGB_8888)
    private fun frame(image: Bitmap?, original: Bitmap?, transformed: Boolean) =
        MonitorFrame(image, null, null, null, 8, 8, 1, 0f, 0f, original = original, transformed = transformed)

    @Test fun plainPictureIsUsedAsIs() { val b = bmp(); assertSame(b, frame(b, null, false).untransformedPicture()) }
    @Test fun jpegPathUsesTheOriginalWhenALutIsOn() { val o = bmp(); assertSame(o, frame(bmp(), o, true).untransformedPicture()) }
    @Test fun uvcPathWithALutHasNoUntouchedPicture() { assertNull(frame(bmp(), null, true).untransformedPicture()) }
}

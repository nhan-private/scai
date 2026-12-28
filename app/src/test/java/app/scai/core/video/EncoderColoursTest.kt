package app.scai.core.video

import android.app.Application
import android.media.MediaFormat
import app.scai.HostVideo
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/**
 * By which rule an encoder turned green into brightness and colour. The pictures were made with FFmpeg, once by each rule; that real encoders
 * are judged rightly was tried on Android (docs/VIDEO_FRAMES.md).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class EncoderColoursTest {
    /** The parameter sets of a stream and the picture after them. */
    private fun stream(name: String, isSetup: (Int) -> Boolean): Pair<ByteArray, ByteArray> {
        val b = File(javaClass.getResource("/video/$name")!!.toURI()).readBytes()
        val starts = (0 until b.size - 3).filter { b[it].toInt() == 0 && b[it + 1].toInt() == 0 && b[it + 2].toInt() == 1 }; var setup = ByteArray(0); var picture = ByteArray(0)
        for ((i, s) in starts.withIndex()) { val unit = b.copyOfRange(s, starts.getOrElse(i + 1) { b.size }); if (isSetup(b[s + 3].toInt() and 255)) setup += unit else picture += unit }
        assertTrue(setup.isNotEmpty() && picture.isNotEmpty()); return setup to picture
    }
    private fun green(name: String): FloatArray {
        val avc = name.endsWith("h264"); val (setup, picture) = stream(name) { if (avc) it and 31 in 7..8 else it shr 1 and 63 in 32..34 }
        return EncoderColours.middle(if (avc) SoftDecoder.Kind.AVC else SoftDecoder.Kind.HEVC, 320, 240, setup, listOf(picture))!!
    }

    @Test fun `the rule of an encoder is read from its green, with eight and with ten bits`() {
        assumeTrue("no libraries for this computer", HostVideo.ready)
        for (f in listOf("h264", "h265")) {
            assertArrayEquals(floatArrayOf(145f, 54f, 34f), green("green601.$f"), 1f); assertTrue(f, EncoderColours.isOld(green("green601.$f")))
            assertArrayEquals(floatArrayOf(173f, 42f, 26f), green("green709.$f"), 1f); assertFalse(f, EncoderColours.isOld(green("green709.$f")))
        }
        assertNull("an encoder that writes nothing", EncoderColours.middle(SoftDecoder.Kind.AVC, 320, 240, ByteArray(0), emptyList()))
    }

    @Test fun `in doubt the file keeps the usual note`() {
        assertTrue("a strong compression shifts the numbers a little", EncoderColours.isOld(floatArrayOf(142f, 57f, 38f)))
        for (v in listOf(null, floatArrayOf(159f, 48f, 30f), floatArrayOf(16f, 128f, 128f), floatArrayOf(182f, 30f, 12f))) assertFalse(EncoderColours.isOld(v))
    }

    @Test fun `a second try that is not ready in time does not hide what the first one found`() {
        assertTrue(EncoderColours.verdict(true, true, false)); assertTrue(EncoderColours.verdict(true, true, true)); assertTrue("on an overloaded phone", EncoderColours.verdict(true, null, false))
        assertFalse("the plainest way of saving takes no risk", EncoderColours.verdict(true, null, true)); assertFalse("the mark changes how it counts", EncoderColours.verdict(true, false, false))
        for (second in listOf(null, true, false)) for (first in listOf(null, false)) assertFalse(EncoderColours.verdict(first, second, false))
    }

    @Test fun `the note for the old rule`() {
        val m = MediaFormat.createVideoFormat("video/avc", 1920, 1080).apply { setInteger(MediaFormat.KEY_COLOR_STANDARD, MediaFormat.COLOR_STANDARD_BT709) }; EncoderColours.note(m)
        assertEquals(MediaFormat.COLOR_STANDARD_BT601_PAL, m.getInteger(MediaFormat.KEY_COLOR_STANDARD)); assertEquals(MediaFormat.COLOR_RANGE_LIMITED, m.getInteger(MediaFormat.KEY_COLOR_RANGE)); assertEquals(MediaFormat.COLOR_TRANSFER_SDR_VIDEO, m.getInteger(MediaFormat.KEY_COLOR_TRANSFER))
        assertFalse("no such encoder on this computer: as asked for", EncoderColours.byOldRule("c2.phone.avc.encoder", m, false))
    }
}

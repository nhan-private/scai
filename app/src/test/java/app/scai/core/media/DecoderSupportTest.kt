package app.scai.core.media

import android.media.MediaCodecInfo.CodecProfileLevel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class DecoderSupportTest {
    @Test fun namesKnownProfilesAndKeepsUnknownOnesNumeric() {
        assertEquals("High 4:2:2", DecoderSupport.profileName("video/avc", CodecProfileLevel.AVCProfileHigh422))
        assertEquals("Main 10", DecoderSupport.profileName("video/hevc", CodecProfileLevel.HEVCProfileMain10))
        assertEquals("profile 123456", DecoderSupport.profileName("video/hevc", 123456))
    }

    @Test fun reportNeverThrowsAndHasItsHeader() {
        val r = DecoderSupport.report()
        assertTrue(r.contains("phone decoders"))
        assertTrue(r.contains("video/hevc"))
    }
}

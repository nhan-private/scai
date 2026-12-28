package app.scai.core.camera

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Media support levels come from what the session reports, never from a model name. */
class MediaSupportTest {
    private fun level(f: MediaFeature, caps: Set<Capability>, kind: ConnectionKind = ConnectionKind.USB_PTP_REMOTE, recState: Boolean = true) =
        MediaSupport.evaluate(f, caps, kind, recState).level

    private val pcRemote = setOf(Capability.STILL_CAPTURE, Capability.MOVIE_RECORD, Capability.DIRECT_TRANSFER_ORIGINAL)
    private val mtp = setOf(Capability.CONTENT_BROWSE, Capability.CONTENT_TRANSFER, Capability.MOVIE_TRANSFER)

    @Test fun pcRemoteTransfersOriginalsButNotMovies() {
        assertEquals(SupportLevel.FULL, level(MediaFeature.PHOTO_TRANSFER, pcRemote))
        assertEquals(SupportLevel.FULL, level(MediaFeature.RAW_TRANSFER, pcRemote))
        assertEquals(SupportLevel.FULL, level(MediaFeature.HEIF_TRANSFER, pcRemote))
        assertEquals(SupportLevel.UNSUPPORTED, level(MediaFeature.VIDEO_TRANSFER, pcRemote))
        assertEquals(SupportLevel.UNSUPPORTED, level(MediaFeature.MEDIA_LISTING, pcRemote))
    }

    @Test fun recordingWithoutAReportedStateIsPartial() {
        assertEquals(SupportLevel.FULL, level(MediaFeature.REMOTE_VIDEO_RECORDING, pcRemote, recState = true))
        assertEquals(SupportLevel.PARTIAL, level(MediaFeature.REMOTE_VIDEO_RECORDING, pcRemote, recState = false))
    }

    @Test fun mtpBrowsesAndTransfersButDeletesOnlyWhenOffered() {
        assertEquals(SupportLevel.FULL, level(MediaFeature.VIDEO_TRANSFER, mtp, ConnectionKind.USB_MTP))
        assertEquals(SupportLevel.PARTIAL, level(MediaFeature.THUMBNAILS, mtp, ConnectionKind.USB_MTP))
        assertEquals(SupportLevel.UNSUPPORTED, level(MediaFeature.DELETE_ON_CAMERA, mtp, ConnectionKind.USB_MTP))
        assertEquals(SupportLevel.FULL, level(MediaFeature.DELETE_ON_CAMERA, mtp + Capability.CONTENT_DELETE, ConnectionKind.USB_MTP))
        assertEquals(SupportLevel.UNSUPPORTED, level(MediaFeature.REMOTE_PHOTO_CAPTURE, mtp, ConnectionKind.USB_MTP))
    }

    @Test fun remoteApiPostviewIsPartialAndNeverRaw() {
        val caps = setOf(Capability.STILL_CAPTURE, Capability.DIRECT_TRANSFER_POSTVIEW, Capability.CONTENT_BROWSE, Capability.CONTENT_TRANSFER)
        assertEquals(SupportLevel.PARTIAL, level(MediaFeature.PHOTO_TRANSFER, caps - Capability.CONTENT_TRANSFER, ConnectionKind.WIFI_REMOTE_API))
        assertEquals(SupportLevel.UNSUPPORTED, level(MediaFeature.RAW_TRANSFER, caps, ConnectionKind.WIFI_REMOTE_API))
    }

    @Test fun nothingIsMarkedHardwareVerified() {
        val all = MediaSupport.evaluate(Capability.entries.toSet(), ConnectionKind.USB_PTP_REMOTE, true)
        assertEquals(MediaFeature.entries.size, all.size)
        assertFalse(all.any { it.hardwareVerified })
        assertTrue(MediaSupport.report(emptySet(), ConnectionKind.USB_MTP, false).contains("NOT VERIFIED"))
    }
}

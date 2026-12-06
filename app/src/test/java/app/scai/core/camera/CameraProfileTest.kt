package app.scai.core.camera

import app.scai.core.ptp.LinkSpeed
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Pure unit tests of the capability profile builder. No camera, no transport. */
class CameraProfileTest {
    private val id = CameraIdentity("Sony Corporation", "ILME-FX30", firmware = "2.01")

    private fun prop(id: PropId, code: String, writable: Boolean = true, enabled: Boolean = true) =
        CameraProp(id, code, id.name, "v", "k", emptyList(), writable, enabled)

    private fun build(
        kind: ConnectionKind = ConnectionKind.USB_PTP_REMOTE,
        caps: Set<Capability> = emptySet(),
        props: List<CameraProp> = emptyList(),
        level: Int? = null,
    ) = CameraProfiles.build(id, kind, caps, mapOf(Capability.LIVE_VIEW to "GetObject + SDIO"), props, LinkSpeed.USB_HIGH_SPEED, "USB 2.0", level)

    @Test fun familyFollowsConnectionKind() {
        assertEquals(ProtocolFamily.SONY_PTP_SDIO, ProtocolFamily.of(ConnectionKind.USB_PTP_REMOTE))
        assertEquals(ProtocolFamily.SONY_PTP_SDIO, ProtocolFamily.of(ConnectionKind.WIFI_PTP_IP))
        assertEquals(ProtocolFamily.PTP_MTP, ProtocolFamily.of(ConnectionKind.USB_MTP))
        assertEquals(ProtocolFamily.SONY_REMOTE_API, ProtocolFamily.of(ConnectionKind.WIFI_REMOTE_API))
        assertEquals(ProtocolFamily.UVC, ProtocolFamily.of(ConnectionKind.USB_STREAMING))
        assertEquals(ProtocolFamily.SONY_BLE_REMOTE, ProtocolFamily.of(ConnectionKind.BLUETOOTH))
    }

    @Test fun nothingIsGrantedFromTheModelName() {
        // An FX30 identity with no reported capabilities gets no capabilities.
        val p = build()
        assertTrue(p.capabilities.isEmpty())
        assertFalse(p.liveView.reported)
        assertEquals(LiveViewMethod.NONE, p.liveView.method)
        assertFalse(p.controls.stillCapture)
        assertFalse(p.media.directTransferOriginal)
        assertNull(p.lens)
    }

    @Test fun liveViewMethodOnlyWhenReported() {
        val p = build(caps = setOf(Capability.LIVE_VIEW))
        assertTrue(p.liveView.reported)
        assertEquals(LiveViewMethod.PTP_PULL, p.liveView.method)
        assertEquals("GetObject + SDIO", p.liveView.evidence)
        assertFalse("rate is only known from measurement", p.liveView.rateKnown)
        assertEquals(LiveViewMethod.REMOTE_API_PUSH, build(ConnectionKind.WIFI_REMOTE_API, setOf(Capability.LIVE_VIEW)).liveView.method)
    }

    @Test fun liveViewPropertiesDetectedFromTheTable() {
        val p = build(props = listOf(prop(PropId.OTHER, "0xD26A"), prop(PropId.OTHER, "0xd221")))
        assertTrue(p.liveView.qualityPropertyReported)
        assertTrue(p.liveView.statusPropertyReported)
        assertFalse(build().liveView.qualityPropertyReported)
    }

    @Test fun writableAndReadOnlyFollowCameraFlags() {
        val p = build(props = listOf(
            prop(PropId.ISO, "0xD21E"),
            prop(PropId.SHUTTER, "0x500D", enabled = false),
            prop(PropId.APERTURE, "0x5007", writable = false),
            prop(PropId.OTHER, "0xD2FF"),
        ))
        assertEquals(setOf(PropId.ISO), p.controls.writable)
        assertEquals(setOf(PropId.SHUTTER, PropId.APERTURE), p.controls.readOnly)
    }

    @Test fun postviewOnlyIsNotReportedWhenOriginalsAreAvailable() {
        assertTrue(build(caps = setOf(Capability.DIRECT_TRANSFER_POSTVIEW)).media.directTransferPostviewOnly)
        assertFalse(build(caps = setOf(Capability.DIRECT_TRANSFER_POSTVIEW, Capability.DIRECT_TRANSFER_ORIGINAL)).media.directTransferPostviewOnly)
    }

    @Test fun protocolLevelZeroMeansNotReported() {
        assertNull(build(level = 0).protocolLevel)
        assertEquals(300, build(level = 300).protocolLevel)
    }

    @Test fun describeNeverClaimsHardwareVerification() {
        val text = build(caps = setOf(Capability.LIVE_VIEW), level = 300).describe()
        assertTrue(text.contains("ILME-FX30"))
        assertTrue(text.contains("level 3.0"))
        assertTrue(text.contains("USB 2.0 High Speed"))
        assertTrue(text.endsWith("Hardware verification: NOT VERIFIED"))
    }

    @Test fun linkSpeedFromUsbPacketSize() {
        assertEquals(LinkSpeed.USB_SUPER_SPEED, LinkSpeed.fromUsbPacketSize(1024))
        assertEquals(LinkSpeed.USB_HIGH_SPEED, LinkSpeed.fromUsbPacketSize(512))
        assertEquals(LinkSpeed.USB_FULL_SPEED, LinkSpeed.fromUsbPacketSize(64))
        assertEquals(LinkSpeed.USB_UNKNOWN, LinkSpeed.fromUsbPacketSize(0))
    }
}

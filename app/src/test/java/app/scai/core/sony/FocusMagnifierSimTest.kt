package app.scai.core.sony

import app.scai.core.camera.Capability
import app.scai.core.camera.ConnectionKind
import app.scai.core.camera.MagnifierAction
import app.scai.core.camera.UnsupportedByCameraException
import app.scai.core.ptp.PtpIpTransport
import app.scai.core.ptp.PtpSession
import app.scai.core.ptp.PtpType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.util.UUID

/**
 * SIMULATOR tests of the Phase 13 focus-magnifier control. The simulated camera only *lists* the
 * libgphoto2-documented magnifier controls; these tests prove that SCAI offers the control only
 * when the camera lists it and sends exactly the key presses libgphoto2 sends (SetControlDeviceB,
 * u16 2 then 1). They say nothing about how an FX30 reacts — that is NOT VERIFIED.
 */
class FocusMagnifierSimTest {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    @After fun tearDown() = scope.cancel()

    private fun connect(sim: SimulatedSonyCamera): SonyPtpCamera = runBlocking {
        val t = PtpIpTransport.connect("127.0.0.1", UUID.randomUUID(), "magnifier-test", port = sim.port)
        SonyPtpCamera(PtpSession(t), ConnectionKind.WIFI_PTP_IP, SonyPtpCameraSimulationTest.RecordingReceiver(), scope, { 0x0011 },
            pollIntervalMs = { 60_000 }).also { it.start() }
    }

    @Test fun notOfferedWhenTheCameraDoesNotListTheControls() = SimulatedSonyCamera(photoProps = true).use { sim ->
        val cam = connect(sim)
        assertFalse(Capability.FOCUS_MAGNIFY in cam.capabilities.value)
        assertFalse(Capability.FOCUS_MAGNIFY_MOVE in cam.capabilities.value)
        try {
            runBlocking { cam.focusMagnifier(MagnifierAction.STEP) }
            fail("must refuse without the capability")
        } catch (_: UnsupportedByCameraException) {}
        assertTrue("nothing may be sent", sim.buttonCalls.none { it.first in SonyCode.magnifierControls })
        runBlocking { cam.close() }
    }

    @Test fun stepAndExitPressAndReleaseTheCameraKeys() = SimulatedSonyCamera(photoProps = true, magnifier = true).use { sim ->
        val cam = connect(sim)
        assertTrue(Capability.FOCUS_MAGNIFY in cam.capabilities.value)
        assertFalse("arrows are not listed", Capability.FOCUS_MAGNIFY_MOVE in cam.capabilities.value)
        runBlocking { cam.focusMagnifier(MagnifierAction.STEP); cam.focusMagnifier(MagnifierAction.EXIT) }
        assertEquals(listOf(SonyCode.FocusMagnifier to 2, SonyCode.FocusMagnifier to 1,
            SonyCode.FocusMagnifierCancel to 2, SonyCode.FocusMagnifierCancel to 1),
            sim.buttonCalls.filter { it.first in SonyCode.magnifierControls })
        // An arrow the camera did not list is refused before anything is sent.
        try {
            runBlocking { cam.focusMagnifier(MagnifierAction.LEFT) }
            fail("unlisted arrow key must be refused")
        } catch (_: UnsupportedByCameraException) {}
        assertTrue(sim.buttonCalls.none { it.first == SonyCode.RemoteKeyLeft })
        runBlocking { cam.close() }
    }

    @Test fun arrowsAreOfferedOnlyWhenListed() = SimulatedSonyCamera(photoProps = true, magnifier = true, magnifierKeys = true).use { sim ->
        val cam = connect(sim)
        assertTrue(Capability.FOCUS_MAGNIFY_MOVE in cam.capabilities.value)
        runBlocking {
            cam.focusMagnifier(MagnifierAction.UP); cam.focusMagnifier(MagnifierAction.DOWN)
            cam.focusMagnifier(MagnifierAction.LEFT); cam.focusMagnifier(MagnifierAction.RIGHT)
        }
        val presses = sim.buttonCalls.filter { it.first in SonyCode.magnifierControls && it.second == 2 }.map { it.first }
        assertEquals(listOf(SonyCode.RemoteKeyUp, SonyCode.RemoteKeyDown, SonyCode.RemoteKeyLeft, SonyCode.RemoteKeyRight), presses)
        runBlocking { cam.close() }
    }

    /** Bodies from 2020 on list no keys in protocol 3.00 but one value: the ratio and the position in one number. The list holds ratios only. */
    @Test fun newBodiesTakeOneValueForRatioAndPosition() = SimulatedSonyCamera(photoProps = true).use { sim ->
        val ratios = listOf(0L, 10, 21, 41) // off, 1.0, 2.1 and 4.1, as recorded from an α7S III
        sim.props += SimulatedSonyCamera.SimProp(SonyCode.FocusMagnifierSetting, PtpType.UINT64, 0, ratios.map { (it shl 32) or 0xFFFFFFFFL })
        val cam = connect(sim)
        assertTrue(Capability.FOCUS_MAGNIFY in cam.capabilities.value); assertTrue(Capability.FOCUS_MAGNIFY_MOVE in cam.capabilities.value)
        fun now() = sim.prop(SonyCode.FocusMagnifierSetting).current.let { Triple(it ushr 32, (it ushr 16) and 0xFFFF, it and 0xFFFF) }
        runBlocking {
            cam.focusMagnifier(MagnifierAction.LEFT)
            assertEquals("nothing to move while the whole picture is shown", Triple(0L, 0L, 0L), now())
            cam.focusMagnifier(MagnifierAction.STEP); assertEquals(10L, now().first)
            cam.focusMagnifier(MagnifierAction.STEP); assertEquals(21L, now().first)
            val (_, x, y) = now()
            cam.focusMagnifier(MagnifierAction.RIGHT); cam.focusMagnifier(MagnifierAction.DOWN)
            assertTrue("${now()}", now().first == 21L && now().second > x && now().third > y)
            cam.focusMagnifier(MagnifierAction.STEP); assertEquals(41L, now().first)
            cam.focusMagnifier(MagnifierAction.STEP); assertEquals("from the largest back to the smallest", 10L, now().first)
            cam.focusMagnifier(MagnifierAction.EXIT); assertEquals(0L, now().first)
        }
        assertTrue("no keys", sim.buttonCalls.none { it.first in SonyCode.magnifierControls })
        runBlocking { cam.close() }
    }

    @Test fun thePositionStaysInsideThePicture() {
        val listed = listOf(0L, 10, 42, 85).map { (it shl 32) or 0xFFFFFFFFL }
        var v = SonyMagnifier.target(0, listed, MagnifierAction.STEP)!!
        assertEquals("starts in the middle", 10L, SonyMagnifier.ratio(v))
        repeat(50) { v = SonyMagnifier.target(v, listed, MagnifierAction.LEFT)!!; v = SonyMagnifier.target(v, listed, MagnifierAction.UP)!! }
        assertEquals(0L, v and 0xFFFFFFFFL)
        repeat(50) { v = SonyMagnifier.target(v, listed, MagnifierAction.RIGHT)!!; v = SonyMagnifier.target(v, listed, MagnifierAction.DOWN)!! }
        assertEquals((639L shl 16) or 479L, v and 0xFFFFFFFFL)
        // A camera that lists nothing cannot be asked to enlarge.
        assertEquals(null, SonyMagnifier.target(0, emptyList(), MagnifierAction.STEP))
    }

    @Test fun magnifierKeysAreNotShownAsEditableProperties() {
        assertTrue(SonyCode.magnifierControls.all { it in SonyCode.buttons })
    }
}

package app.scai.core.sony

import app.scai.core.camera.Capability
import app.scai.core.camera.CameraProfiles
import app.scai.core.camera.ConnectionKind
import app.scai.core.camera.PropId
import app.scai.core.compat.CompatibilityRegistry
import app.scai.core.compat.EvidenceClassifier
import app.scai.core.compat.EvidenceLevel
import app.scai.core.compat.Generation
import app.scai.core.ptp.PtpIpTransport
import app.scai.core.ptp.PtpSession
import app.scai.core.ptp.PtpType
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.take
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.UUID

/**
 * Phase 15 SIMULATOR personas: the same SCAI code path (connect → identify → capabilities →
 * compatibility statement → live view → control → capture → reconnect) against simulated cameras
 * that report different model strings and protocol behaviours.
 *
 * A persona only changes what the simulator reports (model name, SDIO version, absolute vs step-only
 * properties). It is NOT a model of the real body. These tests are SOFTWARE VERIFIED evidence for SCAI's
 * protocol paths and prove nothing about any Sony camera.
 */
class MultiGenerationPersonaSimTest {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    @After fun tearDown() = scope.cancel()

    private fun connect(sim: SimulatedSonyCamera, rx: SonyPtpCameraSimulationTest.RecordingReceiver = SonyPtpCameraSimulationTest.RecordingReceiver()) = runBlocking {
        val t = PtpIpTransport.connect("127.0.0.1", UUID.randomUUID(), "persona-test", port = sim.port)
        SonyPtpCamera(PtpSession(t), ConnectionKind.WIFI_PTP_IP, rx, scope, { 0x0011 }, pollIntervalMs = { 60_000 }).also { it.start() }
    }

    private fun SonyPtpCamera.profile() = CameraProfiles.of(this, capabilities.value, properties.value)

    private fun frames(cam: SonyPtpCamera, n: Int) = runBlocking { withTimeout(10_000) { cam.liveView().take(n).toList() } }

    @Test fun creatorsEraPersona_absoluteSettings_fullPath() = SimulatedSonyCamera(twoEnumLists = true, photoProps = true, videoProps = true,
        recordingStateProp = true, model = "ILME-FX30", firmware = "SIM-1.00", serial = "SIMFX30").use { sim ->
        sim.liveUniqueFrames = true; sim.liveNewFrameEveryMs = 33
        val rx = SonyPtpCameraSimulationTest.RecordingReceiver()
        val cam = connect(sim, rx)
        assertEquals("ILME-FX30", cam.identity.model)
        assertEquals("SIM-1.00", cam.identity.firmware)

        val statement = CompatibilityRegistry.Default.statement(cam.profile())
        assertEquals("ILME-FX30", statement.model?.code)
        assertEquals(Generation.CREATORS, statement.model?.generation)
        assertEquals("Wi-Fi PTP/IP is listed for this model", true, statement.connectionDocumented)
        assertFalse("no hardware evidence exists", statement.anyVerified)
        assertEquals(EvidenceLevel.DOCUMENTED_SUPPORT, EvidenceClassifier.model(statement.model))

        val caps = cam.capabilities.value
        for (c in listOf(Capability.LIVE_VIEW, Capability.STILL_CAPTURE, Capability.PROPERTY_CONTROL)) assertTrue("$c in $caps", c in caps)

        assertEquals(5, frames(cam, 5).size)

        runBlocking { cam.setProperty(PropId.ISO, "0x%04X".format(SonyCode.Iso), "1600") }
        assertEquals(1600L, sim.prop(SonyCode.Iso).current)

        runBlocking { withTimeout(20_000) { cam.capture() } }
        assertEquals(2, rx.files.size)
        assertTrue("files carry the reported model", rx.files.all { it.req.camera.model == "ILME-FX30" })
        runBlocking { cam.close() }

        // Reconnect to the same body: identity and capabilities come back from the camera, not from a cache.
        val again = connect(sim)
        assertEquals("ILME-FX30", again.identity.model)
        assertEquals(caps, again.capabilities.value)
        assertEquals(3, frames(again, 3).size)
        runBlocking { again.close() }
    }

    @Test fun pcRemoteEraPersona_stepOnlySettings() = SimulatedSonyCamera(twoEnumLists = false, model = "ILCE-7M3", firmware = "SIM-3.10").use { sim ->
        val idx = sim.props.indexOfFirst { it.code == SonyCode.Iso }
        sim.props[idx] = SimulatedSonyCamera.SimProp(SonyCode.Iso, PtpType.UINT32, 400, stepList = listOf(100L, 200L, 400L, 800L))
        sim.liveUniqueFrames = true; sim.liveNewFrameEveryMs = 33
        val cam = connect(sim)
        val statement = CompatibilityRegistry.Default.statement(cam.profile())
        assertEquals("ILCE-7M3", statement.model?.code)
        assertEquals(Generation.PC_REMOTE, statement.model?.generation)
        assertEquals("Sony lists no Wi-Fi PTP/IP for this body", false, statement.connectionDocumented)

        val iso = cam.properties.value.first { it.id == PropId.ISO }
        assertTrue("older bodies change settings in steps", iso.stepOnly)
        runBlocking { cam.stepProperty(PropId.ISO, iso.code, +1) }
        assertEquals(SonyCode.Iso to 1, sim.stepCalls.last())
        runBlocking { withTimeout(5000) { while (sim.prop(SonyCode.Iso).current != 800L) delay(20) } }
        assertEquals(3, frames(cam, 3).size)
        runBlocking { cam.close() }
    }

    @Test fun unknownModel_isNotVerified_butSessionCapabilitiesStillApply() = SimulatedSonyCamera(twoEnumLists = true, photoProps = true,
        model = "ILCE-9M4", firmware = "SIM-0.10").use { sim ->
        sim.liveUniqueFrames = true; sim.liveNewFrameEveryMs = 33
        val cam = connect(sim)
        val statement = CompatibilityRegistry.Default.statement(cam.profile())
        assertNull("not mistaken for an older α9", statement.model)
        assertNull(statement.connectionDocumented)
        assertEquals(EvidenceLevel.NOT_VERIFIED, EvidenceClassifier.model(statement.model))
        // The registry restricts nothing here and grants nothing: capabilities are the session's.
        assertTrue(Capability.LIVE_VIEW in cam.capabilities.value)
        assertEquals(3, frames(cam, 3).size)
        runBlocking { cam.close() }
    }

    @Test fun droppedLinkEndsLiveViewAndAFreshSessionRecovers() = SimulatedSonyCamera(twoEnumLists = true, model = "ILME-FX3", firmware = "SIM-4.00").use { sim ->
        sim.liveUniqueFrames = true; sim.liveNewFrameEveryMs = 33
        val cam = connect(sim)
        assertEquals(2, frames(cam, 2).size)
        sim.dropLink()
        val ended = runCatching { runBlocking { withTimeout(10_000) { cam.liveView().toList() } } }
        assertTrue("live view must end (or fail), not hang: $ended", ended.isSuccess || ended.exceptionOrNull() !is kotlinx.coroutines.TimeoutCancellationException)
        runCatching { runBlocking { cam.close() } }
        val again = connect(sim)
        assertNotNull(CompatibilityRegistry.Default.lookup(again.identity.model))
        assertEquals(3, frames(again, 3).size)
        runBlocking { again.close() }
    }
}

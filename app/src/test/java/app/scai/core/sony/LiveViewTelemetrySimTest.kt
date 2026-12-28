package app.scai.core.sony

import app.scai.core.camera.ConnectionKind
import app.scai.core.diag.LimitingStageClassifier
import app.scai.core.diag.TelemetrySnapshot
import app.scai.core.ptp.PtpIpTransport
import app.scai.core.ptp.PtpRc
import app.scai.core.ptp.PtpSession
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.UUID

/**
 * SIMULATOR ONLY. Checks that the Phase 05 telemetry measures the real SonyPtpCamera loop: when
 * the simulated camera answers early requests with a non-Busy error, the retry wait and the learned
 * frame period are measured, and the classifier reports CAMERA_BOUND (SCAI waits for the camera;
 * before Phase 06 the fixed 250 ms back-off made the same case RETRY_BOUND). This proves SCAI's measurement code, not any
 * camera's behaviour.
 */
class LiveViewTelemetrySimTest {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    @After fun tearDown() = scope.cancel()

    @Test fun retryWaitIsMeasuredAndClassified() {
        SimulatedSonyCamera(photoProps = true).use { sim ->
            sim.liveNewFrameEveryMs = 100
            sim.liveUniqueFrames = true
            sim.liveNotReadyCode = PtpRc.GeneralError
            val cam = runBlocking {
                val t = PtpIpTransport.connect("127.0.0.1", UUID.randomUUID(), "telemetry-test", port = sim.port)
                SonyPtpCamera(PtpSession(t), ConnectionKind.WIFI_PTP_IP, SonyPtpCameraSimulationTest.RecordingReceiver(), scope, { 0x0011 },
                    pollIntervalMs = { 60_000 }).also { it.start() }
            }
            val job = scope.launch { cam.liveView().collect { } }
            runBlocking { delay(3_500) }
            job.cancel()
            val c = cam.liveViewCounters()!!
            runBlocking { cam.close() }
            assertTrue("not-OK replies ${c.notOk}", c.notOk > 0)
            // Phase 06 scheduler: it waits for the next frame (≈ 95 % of the 100 ms period), not a fixed 250 ms.
            assertTrue("retry wait ${c.retryWaitTotalMicros} µs", c.retryWaitTotalMicros > 0)
            assertTrue("frame period ${c.framePeriodMs}", c.framePeriodMs != null && c.framePeriodMs!! in 90.0..130.0)
            assertTrue("frames/s ${c.framesPerSecond}", c.framesPerSecond >= 7.5)
            assertTrue(c.requestP95Micros != null)
            val snap = TelemetrySnapshot("test", "jvm", 0, cam.identity.model, null, cam.kind.name, cam.linkSpeed.name, cam.protocolLevel,
                c, 0f, 0f, 0f, 0f, 0f, 0f, 0, 0, 0, 0, 0, 0)
            assertEquals(LimitingStageClassifier.Stage.CAMERA_BOUND, snap.verdict.stage)
            assertEquals("WIFI", snap.fields()["camera.link"])
        }
    }
}

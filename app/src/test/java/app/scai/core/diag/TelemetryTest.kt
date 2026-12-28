package app.scai.core.diag

import app.scai.core.diag.LimitingStageClassifier.Stage
import app.scai.core.live.LiveViewCounters
import app.scai.core.live.LiveViewMetrics
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** T-DG-1 (one case per verdict), T-DG-2 (round trip), T-DG-3 (required fields). Synthetic counters only. */
class TelemetryTest {
    private fun loop(
        elapsed: Long = 10_000, requests: Long = 100, frames: Long = 90, nonJpeg: Long = 0, notOk: Long = 0,
        lockMs: Long = 0, txMs: Long = 2_000, retryMs: Long = 0,
    ) = LiveViewCounters(elapsed, requests, frames, nonJpeg, notOk, 0, lockMs * 1000, txMs * 1000, retryMs * 1000,
        15_000, 30_000, 500, 60_000, 1024, 680)

    private fun snap(camera: LiveViewCounters? = loop(), received: Long = 100, drop: Float = 0f, decodeMs: Float = 5f, recvFps: Float = 10f) =
        TelemetrySnapshot("0.5.2-beta (7)", "Test Phone", 34, "ILME-FX30", "2.01", "USB_PTP_REMOTE", "USB_HIGH_SPEED", 300,
            camera, presentedFps = recvFps * (1 - drop), receivedFps = recvFps, dropRatio = drop, decodeMillis = decodeMs, analysisMillis = 2f,
            arrivalToDisplayMillis = 12f, frameAgeMillis = 40, pipelineReceived = received, pipelineDisplayed = received,
            corruptFrames = 0, bitmapAllocations = 3, mainThreadFrames = 0)

    @Test fun insufficientData() {
        assertEquals(Stage.INSUFFICIENT_DATA, snap(camera = null).verdict.stage)
        assertEquals(Stage.INSUFFICIENT_DATA, snap(camera = loop(requests = 5)).verdict.stage)
        assertEquals(Stage.INSUFFICIENT_DATA, snap(camera = loop(elapsed = 500)).verdict.stage)
    }

    @Test fun decodeBound() = assertEquals(Stage.DECODE_BOUND, snap(drop = 0.5f, decodeMs = 40f, recvFps = 30f).verdict.stage)
    @Test fun displayBound() = assertEquals(Stage.DISPLAY_BOUND, snap(drop = 0.5f, decodeMs = 5f, recvFps = 30f).verdict.stage)
    @Test fun retryBound() = assertEquals(Stage.RETRY_BOUND, snap(camera = loop(notOk = 30, retryMs = 7_500)).verdict.stage)
    @Test fun waitingForTheCameraIsCameraBoundNotRetryBound() {
        // 90 frames, 3.2 s of retry waits (32 % of loop time) = 35.6 ms per frame, learned period 33 ms.
        val c = loop(frames = 90, notOk = 90, retryMs = 3_200).copy(framePeriodMs = 33.0)
        assertEquals(Stage.CAMERA_BOUND, snap(camera = c).verdict.stage)
        // The same waits with frames arriving far less often than they are waited for stay RETRY_BOUND.
        assertEquals(Stage.RETRY_BOUND, snap(camera = loop(frames = 10, notOk = 30, retryMs = 7_500).copy(framePeriodMs = 33.0)).verdict.stage)
    }

    @Test fun lockBound() = assertEquals(Stage.LOCK_BOUND, snap(camera = loop(lockMs = 4_000)).verdict.stage)
    @Test fun cameraBound() = assertEquals(Stage.CAMERA_BOUND, snap(camera = loop(frames = 30, nonJpeg = 70)).verdict.stage)
    @Test fun transferBound() = assertEquals(Stage.TRANSFER_BOUND, snap(camera = loop(txMs = 9_000)).verdict.stage)
    @Test fun pushedStreamWaitingForPacketsIsCameraPaced() {
        val pushed = loop(txMs = 9_000).copy(pushed = true)
        val v = snap(camera = pushed).verdict
        assertEquals(Stage.CAMERA_BOUND, v.stage)
        assertTrue(v.reasons.single().startsWith("pushed stream"))
        assertEquals("true", snap(camera = pushed).fields()["loop.pushed_stream"])
    }
    @Test fun unclassified() = assertEquals(Stage.UNCLASSIFIED, snap().verdict.stage)

    @Test fun fewPipelineFramesDoNotTriggerPhoneVerdicts() {
        assertEquals(Stage.UNCLASSIFIED, snap(received = 5, drop = 0.9f, decodeMs = 80f, recvFps = 30f).verdict.stage)
    }

    @Test fun exportRoundTrips() {
        val s = snap(camera = loop(lockMs = 4_000))
        val text = "header\n" + s.toKeyValue() + "trailer\n"
        assertEquals(s.fields(), TelemetrySnapshot.parse(text))
        assertNull(TelemetrySnapshot.parse("no block"))
    }

    @Test fun exportContainsTheRequiredFields() {
        val f = snap().fields()
        for (k in listOf("schema", "app.version", "phone.model", "phone.api", "camera.model", "camera.firmware", "camera.connection",
            "camera.link", "camera.protocol_level", "loop.request_p95_us", "loop.retry_wait_share", "pipe.presented_fps", "pipe.drop_ratio",
            "pipe.arrival_to_display_ms", "verdict", "hardware_verified")) assertTrue(k, k in f)
        assertEquals("2", f["schema"]); assertEquals("no", f["hardware_verified"]); assertEquals("1024x680", f["loop.frame_size"])
    }

    @Test fun missingCameraLoopIsWrittenAsNa() {
        val f = snap(camera = null).fields()
        assertEquals(TelemetrySnapshot.NA, f["loop.requests"])
    }

    @Test fun rollingStatsPercentiles() {
        val r = RollingStats(capacity = 100)
        assertNull(r.percentile(50.0))
        (1L..100L).forEach(r::add)
        assertEquals(50L, r.percentile(50.0)); assertEquals(95L, r.percentile(95.0)); assertEquals(100L, r.percentile(100.0))
        (101L..150L).forEach(r::add) // window keeps the last 100
        assertEquals(51L, r.percentile(0.0)); assertEquals(150L, r.count())
    }

    @Test fun metricsCountersIncludeRetryWaitAndPercentiles() {
        val m = LiveViewMetrics()
        assertNull(m.counters())
        m.reset()
        repeat(10) { m.request(lockWaitMicros = 100, requestMicros = (it + 1) * 1000L) }
        m.notOk(0x2019); m.retryWait(60_000)
        val c = assertNotNull(m.counters()).let { m.counters()!! }
        assertEquals(10, c.requests); assertEquals(60_000, c.retryWaitTotalMicros); assertEquals(1, c.notOk)
        assertEquals(5_000L, c.requestP50Micros); assertEquals(10_000L, c.requestP95Micros)
    }
}

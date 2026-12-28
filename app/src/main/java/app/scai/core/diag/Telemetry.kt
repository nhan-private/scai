package app.scai.core.diag

import app.scai.core.live.LiveViewCounters

/**
 * One live-view telemetry sample for the diagnostics export (format v2, `key=value`).
 * Every number is measured on the phone. Nothing here is the camera's own frame rate.
 */
data class TelemetrySnapshot(
    val appVersion: String,
    val phone: String,
    val androidApi: Int,
    val cameraModel: String?,
    val firmware: String?,
    val connection: String?,
    val linkSpeed: String?,
    val protocolLevel: Int?,
    /** Camera request loop; null when the backend does not measure it (Remote API, UVC). */
    val camera: LiveViewCounters?,
    val presentedFps: Float,
    val receivedFps: Float,
    val dropRatio: Float,
    val decodeMillis: Float,
    val analysisMillis: Float,
    val arrivalToDisplayMillis: Float,
    val frameAgeMillis: Long,
    val pipelineReceived: Long,
    val pipelineDisplayed: Long,
    val corruptFrames: Long,
    val bitmapAllocations: Long,
    val mainThreadFrames: Long,
) {
    val verdict: LimitingStageClassifier.Verdict get() = LimitingStageClassifier.classify(this)

    /** Ordered fields of the export block. Missing values are written as `na`. */
    fun fields(): LinkedHashMap<String, String> {
        val m = LinkedHashMap<String, String>()
        fun put(k: String, v: Any?) { m[k] = when (v) { null -> NA; is Float -> "%.2f".format(java.util.Locale.US, v); is Double -> "%.3f".format(java.util.Locale.US, v); else -> v.toString() } }
        put("schema", SCHEMA)
        put("app.version", appVersion); put("phone.model", phone); put("phone.api", androidApi)
        put("camera.model", cameraModel); put("camera.firmware", firmware); put("camera.connection", connection)
        put("camera.link", linkSpeed); put("camera.protocol_level", protocolLevel)
        val c = camera
        put("loop.elapsed_ms", c?.elapsedMillis); put("loop.requests", c?.requests); put("loop.frames", c?.frames)
        put("loop.frames_per_s", c?.framesPerSecond); put("loop.non_jpeg", c?.nonJpeg); put("loop.not_ok", c?.notOk)
        put("loop.exceptions", c?.exceptions); put("loop.request_p50_us", c?.requestP50Micros); put("loop.request_p95_us", c?.requestP95Micros)
        put("loop.lock_wait_p95_us", c?.lockWaitP95Micros); put("loop.retry_wait_share", c?.retryWaitShare)
        put("loop.lock_wait_share", c?.lockWaitShare); put("loop.transaction_share", c?.transactionShare)
        put("loop.empty_reply_share", c?.emptyReplyShare); put("loop.mean_object_bytes", c?.meanObjectBytes)
        for (rc in app.scai.core.live.ReplyClass.entries) put("loop.reply." + rc.name.lowercase(), c?.let { it.replies[rc] ?: 0L })
        put("loop.frame_period_ms", c?.framePeriodMs); put("loop.pacing_wait_share", c?.pacingWaitShare)
        put("loop.property_reads", c?.propertyReads); put("loop.property_read_share", c?.propertyReadShare)
        put("loop.property_refreshes_coalesced", c?.propertyRefreshesDeferred)
        put("loop.receive_buffers_allocated", c?.receiveBuffersAllocated); put("loop.receive_buffers_reused", c?.receiveBuffersReused)
        put("loop.pushed_stream", c?.pushed)
        put("loop.frame_size", c?.takeIf { it.frameWidth > 0 }?.let { "${it.frameWidth}x${it.frameHeight}" })
        put("pipe.presented_fps", presentedFps); put("pipe.received_fps", receivedFps); put("pipe.drop_ratio", dropRatio)
        put("pipe.decode_ms", decodeMillis); put("pipe.analysis_ms", analysisMillis); put("pipe.arrival_to_display_ms", arrivalToDisplayMillis)
        put("pipe.frame_age_ms", frameAgeMillis); put("pipe.received", pipelineReceived); put("pipe.displayed", pipelineDisplayed)
        put("pipe.corrupt", corruptFrames); put("pipe.bitmap_allocations", bitmapAllocations); put("pipe.main_thread_frames", mainThreadFrames)
        val v = verdict
        put("verdict", v.stage); put("verdict.reasons", v.reasons.joinToString("; ").ifEmpty { null })
        put("hardware_verified", "no")
        return m
    }

    /** The export block: begin/end markers around one `key=value` per line. */
    fun toKeyValue(): String = buildString {
        appendLine(BEGIN)
        fields().forEach { (k, v) -> append(k).append('=').appendLine(v.replace('\n', ' ')) }
        appendLine(END)
    }

    companion object {
        const val SCHEMA = 2
        const val NA = "na"
        const val BEGIN = "--- scai telemetry v2 ---"
        const val END = "--- end telemetry ---"

        /** Reads the first telemetry block in [text] back into its fields (round trip of [toKeyValue]). */
        fun parse(text: String): LinkedHashMap<String, String>? {
            val lines = text.lines()
            val start = lines.indexOf(BEGIN).takeIf { it >= 0 } ?: return null
            val out = LinkedHashMap<String, String>()
            for (line in lines.drop(start + 1)) {
                if (line == END) return out
                val i = line.indexOf('=')
                if (i > 0) out[line.substring(0, i)] = line.substring(i + 1)
            }
            return null
        }
    }
}

/**
 * Names the stage that most likely limits the presented frame rate, from measured counters.
 * This is an inference with fixed thresholds (estimates, not tuned on hardware): it says where
 * the phone spends its time, never what the camera could deliver.
 */
object LimitingStageClassifier {
    enum class Stage {
        /** Too little data to judge. */
        INSUFFICIENT_DATA,
        /** Frames arrive faster than they are decoded. */
        DECODE_BOUND,
        /** Frames are decoded but dropped before display (not decode-limited). */
        DISPLAY_BOUND,
        /** The request loop spends much of its time in back-off delays after failed requests. */
        RETRY_BOUND,
        /** Live-view requests wait for other transactions holding the session lock. */
        LOCK_BOUND,
        /** Most replies carried no new frame: the camera had nothing new when asked. */
        CAMERA_BOUND,
        /** Time goes into the transactions themselves: camera response or link, not separable from the phone. */
        TRANSFER_BOUND,
        /** No stage dominates by these rules. */
        UNCLASSIFIED,
    }

    data class Verdict(val stage: Stage, val reasons: List<String>)

    const val MIN_REQUESTS = 20
    const val MIN_ELAPSED_MS = 2000L
    const val MIN_PIPELINE_FRAMES = 20
    const val DROP_RATIO = 0.2f
    const val DECODE_OCCUPANCY = 0.8
    const val RETRY_SHARE = 0.3
    const val LOCK_SHARE = 0.3
    const val EMPTY_REPLY_SHARE = 0.5
    const val TRANSACTION_SHARE = 0.7

    /** True when retry waits average no more than 1.1 learned frame periods per new frame. */
    fun waitsTrackCamera(c: app.scai.core.live.LiveViewCounters): Boolean {
        val period = c.framePeriodMs ?: return false
        if (c.frames <= 0) return false
        return c.retryWaitTotalMicros / 1000.0 / c.frames <= period * 1.1
    }

    fun classify(s: TelemetrySnapshot): Verdict {
        val reasons = mutableListOf<String>()
        // Phone side first: it is measured directly.
        if (s.pipelineReceived >= MIN_PIPELINE_FRAMES && s.dropRatio > DROP_RATIO) {
            val occupancy = s.decodeMillis * s.receivedFps / 1000.0
            reasons += "drop ratio %.2f > %.2f".format(java.util.Locale.US, s.dropRatio, DROP_RATIO)
            return if (occupancy > DECODE_OCCUPANCY) {
                reasons += "decode occupancy %.2f > %.2f".format(java.util.Locale.US, occupancy, DECODE_OCCUPANCY)
                Verdict(Stage.DECODE_BOUND, reasons)
            } else {
                reasons += "decode occupancy %.2f ≤ %.2f".format(java.util.Locale.US, occupancy, DECODE_OCCUPANCY)
                Verdict(Stage.DISPLAY_BOUND, reasons)
            }
        }
        val c = s.camera
        if (c == null || c.requests < MIN_REQUESTS || c.elapsedMillis < MIN_ELAPSED_MS) {
            reasons += if (c == null) "no request-loop counters for this connection" else "only ${c.requests} requests over ${c.elapsedMillis} ms"
            return Verdict(Stage.INSUFFICIENT_DATA, reasons)
        }
        fun pct(x: Double) = "%.0f%%".format(java.util.Locale.US, x * 100)
        return when {
            // Waiting at most about one learned frame period per new frame is waiting *for the camera*
            // (adaptive scheduler), not a retry penalty; only longer waits make the loop retry-bound.
            c.retryWaitShare > RETRY_SHARE && !waitsTrackCamera(c) -> Verdict(Stage.RETRY_BOUND, listOf("retry wait ${pct(c.retryWaitShare)} of loop time"))
            c.lockWaitShare > LOCK_SHARE -> Verdict(Stage.LOCK_BOUND, listOf("lock wait ${pct(c.lockWaitShare)} of loop time"))
            c.emptyReplyShare > EMPTY_REPLY_SHARE -> Verdict(Stage.CAMERA_BOUND, listOf("${pct(c.emptyReplyShare)} of replies had no new frame"))
            // A pushed stream has no requests: its "transaction" time is the wait for the camera's next
            // packet, so a high share means the camera (or the Wi-Fi link) sets the pace, not a slow transfer.
            c.pushed && c.transactionShare > TRANSACTION_SHARE -> Verdict(Stage.CAMERA_BOUND, listOf("pushed stream: waiting for the camera's next packet ${pct(c.transactionShare)} of loop time (camera or network pace)"))
            c.transactionShare > TRANSACTION_SHARE -> Verdict(Stage.TRANSFER_BOUND, listOf("transactions ${pct(c.transactionShare)} of loop time"))
            else -> Verdict(Stage.UNCLASSIFIED, listOf("retry ${pct(c.retryWaitShare)}, lock ${pct(c.lockWaitShare)}, transactions ${pct(c.transactionShare)}"))
        }
    }
}

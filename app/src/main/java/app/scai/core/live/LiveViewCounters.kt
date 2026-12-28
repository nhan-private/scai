package app.scai.core.live

/**
 * Snapshot of the camera live-view request loop ([LiveViewMetrics]). Measured on the phone:
 * it describes what SCAI asked for and received, not the camera's internal frame rate.
 */
data class LiveViewCounters(
    val elapsedMillis: Long,
    val requests: Long,
    val frames: Long,
    val nonJpeg: Long,
    val notOk: Long,
    val exceptions: Long,
    val lockWaitTotalMicros: Long,
    val requestTotalMicros: Long,
    /** Time spent in the fixed back-off delays after a not-OK reply or an exception. */
    val retryWaitTotalMicros: Long,
    val requestP50Micros: Long?,
    val requestP95Micros: Long?,
    val lockWaitP95Micros: Long?,
    val meanObjectBytes: Long,
    val frameWidth: Int,
    val frameHeight: Int,
    /** Count per reply class (only classes that occurred). */
    val replies: Map<ReplyClass, Long> = emptyMap(),
    val pacingWaitTotalMicros: Long = 0,
    /** The scheduler's learned interval between new frames; null until learned. */
    val framePeriodMs: Double? = null,
    val propertyReads: Long = 0,
    val propertyReadTotalMicros: Long = 0,
    val propertyRefreshesDeferred: Long = 0,
    /** Receive buffers allocated by the frame pool (flat in steady state = buffers are reused). */
    val receiveBuffersAllocated: Long = 0,
    /** Frames received into a reused buffer. */
    val receiveBuffersReused: Long = 0,
    /**
     * True for a stream the camera pushes (Remote API liveview): "request" time is then the wait for the
     * camera's next packet, i.e. the camera's (or the network's) pacing, not a request/response transfer.
     */
    val pushed: Boolean = false,
) {
    private fun share(micros: Long) = if (elapsedMillis > 0) micros / 1000.0 / elapsedMillis else 0.0
    val retryWaitShare: Double get() = share(retryWaitTotalMicros)
    val lockWaitShare: Double get() = share(lockWaitTotalMicros)
    val transactionShare: Double get() = share(requestTotalMicros)
    /** Replies that carried no new frame (not-OK or no JPEG), as a share of requests. */
    val emptyReplyShare: Double get() = if (requests > 0) (nonJpeg + notOk + (replies[ReplyClass.FRAME_DUP] ?: 0)).toDouble() / requests else 0.0
    val pacingWaitShare: Double get() = share(pacingWaitTotalMicros)
    /** Share of loop time the session spent in full property-table reads (they block live view). */
    val propertyReadShare: Double get() = share(propertyReadTotalMicros)
    val framesPerSecond: Double get() = if (elapsedMillis > 0) frames * 1000.0 / elapsedMillis else 0.0
}

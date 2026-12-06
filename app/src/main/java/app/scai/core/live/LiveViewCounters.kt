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
) {
    private fun share(micros: Long) = if (elapsedMillis > 0) micros / 1000.0 / elapsedMillis else 0.0
    val retryWaitShare: Double get() = share(retryWaitTotalMicros)
    val lockWaitShare: Double get() = share(lockWaitTotalMicros)
    val transactionShare: Double get() = share(requestTotalMicros)
    /** Replies that carried no new frame (not-OK or no JPEG), as a share of requests. */
    val emptyReplyShare: Double get() = if (requests > 0) (nonJpeg + notOk).toDouble() / requests else 0.0
    val framesPerSecond: Double get() = if (elapsedMillis > 0) frames * 1000.0 / elapsedMillis else 0.0
}

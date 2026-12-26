package app.scai.domain

import android.graphics.SurfaceTexture
import app.scai.core.camera.Capability
import app.scai.core.error.ErrorCategory
import app.scai.core.error.ErrorMapper
import app.scai.core.error.ErrorReporter
import app.scai.core.error.UserFacingException
import app.scai.core.live.MonitorPipeline
import app.scai.core.live.PipelineCounters
import app.scai.core.log.ScaiLog
import app.scai.core.uvc.ExternalVideoSource
import app.scai.settings.SettingsRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

enum class MonitorSourceKind { CAMERA, VIDEO_DEVICE }

/** Where live view is in its lifecycle. A frozen image is never presented as live. */
enum class LiveViewPhase {
    /** No screen needs live view. */
    OFF,
    /** No camera session. */
    NO_CAMERA,
    /** The camera does not report live view on this connection. */
    UNSUPPORTED,
    /** Requested; waiting for the first frame. */
    STARTING,
    /** Frames are arriving. */
    LIVE,
    /** A photo from the camera is arriving over the link that also carries the picture: the last picture waits, nothing is wrong. */
    PAUSED,
    /** Frames stopped arriving (camera busy, menu open, link trouble); last image is not live. */
    STALLED,
    /** The live view stream failed and is being restarted. */
    RECOVERING,
    /** Gave up after repeated failures. */
    FAILED,
    /** An external video device (UVC/HDMI) is the source; it renders itself. */
    EXTERNAL,
}

data class LiveViewStatus(
    val phase: LiveViewPhase = LiveViewPhase.OFF,
    /** Frames displayed per second (last second). */
    val fps: Float = 0f,
    /** Frames received from the camera per second. */
    val receivedFps: Float = 0f,
    /** Share of received frames skipped because a newer one arrived first (0..1). */
    val dropRatio: Float = 0f,
    val decodeMillis: Float = 0f,
    val analysisMillis: Float = 0f,
    /** Arrival-to-display time of the last frame. */
    val pipelineLatencyMillis: Float = 0f,
    val frameWidth: Int = 0,
    val frameHeight: Int = 0,
    /** Age of the newest displayed frame. */
    val frameAgeMillis: Long = 0,
    val recoveryAttempt: Int = 0,
    val message: String? = null,
)

/** Pure phase rules (unit-tested). */
object LiveViewHealth {
    /** No new frame for this long → STALLED. Far longer than any frame interval SCAI expects; real body rates are not verified. */
    const val STALL_MS = 2000L
    /** No first frame this long after start → STALLED (instead of STARTING forever). */
    const val FIRST_FRAME_MS = 6000L
    /** A photo has to hold up the picture this long before that is worth a word: small photos pass unnoticed. */
    const val PAUSE_MS = 700L

    fun phase(
        wanted: Boolean, connected: Boolean, supported: Boolean, external: Boolean,
        nowMs: Long, startedAtMs: Long, lastFrameAtMs: Long?, recovering: Boolean, failed: Boolean,
        /** The last moment a photo was seen arriving from the camera. */
        photoAtMs: Long? = null,
    ): LiveViewPhase = when {
        !wanted -> LiveViewPhase.OFF
        external -> LiveViewPhase.EXTERNAL
        !connected -> LiveViewPhase.NO_CAMERA
        !supported -> LiveViewPhase.UNSUPPORTED
        failed -> LiveViewPhase.FAILED
        recovering -> LiveViewPhase.RECOVERING
        lastFrameAtMs == null || lastFrameAtMs < startedAtMs ->
            if (nowMs - maxOf(startedAtMs, photoAtMs ?: 0) > FIRST_FRAME_MS) LiveViewPhase.STALLED else LiveViewPhase.STARTING
        // While a photo holds the link, and as long after it as a picture may take at any other time.
        photoAtMs != null && photoAtMs >= lastFrameAtMs && nowMs - photoAtMs <= STALL_MS ->
            if (nowMs - lastFrameAtMs > PAUSE_MS) LiveViewPhase.PAUSED else LiveViewPhase.LIVE
        nowMs - lastFrameAtMs > STALL_MS -> LiveViewPhase.STALLED
        else -> LiveViewPhase.LIVE
    }
}

/**
 * Live view lifecycle. Screens that show live view call [acquire]/[release]; live view runs while
 * at least one holder exists, the camera reports [Capability.LIVE_VIEW] and the source is the
 * camera. Decoding and analysis run on [Dispatchers.Default], never on the main thread.
 * A health monitor publishes [status] (phase, fps, drops, latency) twice a second.
 */
class LiveViewController(
    private val store: CameraStateStore,
    private val pipeline: MonitorPipeline,
    private val videoSource: ExternalVideoSource,
    private val settings: SettingsRepository,
    private val errors: ErrorReporter,
    private val scope: CoroutineScope,
    /** Phase 14: phone battery / thermal / memory samples for the diagnostics export (null in tests). */
    private val health: app.scai.core.diag.DeviceHealthTracker? = null,
    /** True while a photo arrives from the camera. */
    private val photoArriving: () -> Boolean = { false },
) {
    private val _source = MutableStateFlow(MonitorSourceKind.CAMERA)
    val source: StateFlow<MonitorSourceKind> = _source
    val frames = pipeline.frames

    /** For a page that draws the pictures. It has to be closed when the page is gone. */
    fun viewer() = pipeline.Viewer()
    private val _status = MutableStateFlow(LiveViewStatus())
    val status: StateFlow<LiveViewStatus> = _status

    private val lock = Any()
    private var demand = 0
    private var liveJob: Job? = null
    private var liveSession: app.scai.core.camera.CameraSession? = null
    private var uvcJob: Job? = null
    private var monitorJob: Job? = null
    @Volatile private var startedAtMs = 0L
    @Volatile private var attempt = 0
    @Volatile private var recovering = false
    @Volatile private var failedMessage: String? = null
    @Volatile private var photoAtMs: Long? = null

    init {
        scope.launch {
            store.state.map { it.session to it.has(Capability.LIVE_VIEW) }.distinctUntilChanged().collect { restart() }
        }
    }

    val holders: Int get() = synchronized(lock) { demand }

    fun acquire() { synchronized(lock) { demand++ }; restart(); ensureMonitor() }

    fun release() {
        val stop = synchronized(lock) { demand = (demand - 1).coerceAtLeast(0); demand == 0 }
        if (stop) { stopCamera(); pipeline.release(); sample() }
    }

    private fun stopCamera() = synchronized(lock) { liveJob?.cancel(); liveJob = null; liveSession = null }

    /**
     * Starts live view if it is wanted and not already running for the current session.
     * Repeated triggers (screen opened while connecting, unchanged capabilities) keep the running
     * stream; [force] restarts it (manual retry).
     */
    private fun restart(force: Boolean = false) {
        val (want, s) = synchronized(lock) {
            val st = store.state.value
            val want = demand > 0 && _source.value == MonitorSourceKind.CAMERA && st.has(Capability.LIVE_VIEW)
            if (!force && want && liveJob?.isActive == true && liveSession === st.session) return
            liveJob?.cancel(); liveJob = null; liveSession = null
            want to st.session
        }
        // No session: never keep showing the last camera image as if it were live.
        if (s == null) { pipeline.clear(); return }
        if (!want) return
        startedAtMs = System.currentTimeMillis()
        attempt = 0; recovering = false; failedMessage = null
        val job = scope.launch(Dispatchers.Default) {
            while (isActive) {
                val shownBefore = pipeline.counters().displayed
                try {
                    pipeline.runJpeg(s.liveView())
                    if (store.state.value.session !== s) break // session closed: nothing to recover
                    throw UserFacingException("The camera stopped sending the picture.", ErrorCategory.CONNECTION_LOST)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    // A stream that delivered frames after a recovery counts as healthy again: a later,
                    // unrelated interruption starts a fresh series of attempts (Phase 06 fix; before,
                    // five interruptions spread over a long session ended live view for good).
                    if (pipeline.counters().displayed - shownBefore >= RECOVERED_FRAMES) attempt = 0
                    attempt++
                    ScaiLog.w(TAG, "Live view interrupted (attempt $attempt/$MAX_ATTEMPTS)", e)
                    if (attempt >= MAX_ATTEMPTS) {
                        recovering = false
                        failedMessage = ErrorMapper.map(e, fallback = ErrorMapper.PICTURE).message
                        errors.report(e, "Live View", TAG, ErrorMapper.PICTURE)
                        break
                    }
                    recovering = true
                    delay(800L * attempt)
                    recovering = false
                }
            }
        }
        synchronized(lock) { liveJob = job; liveSession = s }
    }

    /** Manually restarts a failed live view. */
    fun retry() = restart(force = true)

    private fun ensureMonitor() {
        if (monitorJob?.isActive == true) return
        monitorJob = scope.launch {
            var prev = pipeline.counters(); var prevAt = System.nanoTime()
            // A new monitoring session: battery, temperature and CPU are compared with this moment.
            health?.let { h -> runCatching { h.reset(); h.track() } }
            var ticks = 0L
            while (isActive) {
                delay(SAMPLE_MS)
                val now = pipeline.counters(); val at = System.nanoTime()
                sample(prev, now, (at - prevAt) / 1e9f)
                prev = now; prevAt = at
                if (++ticks % HEALTH_EVERY == 0L) health?.let { h -> runCatching { h.track() } }
                if (holders == 0 && _source.value == MonitorSourceKind.CAMERA) break
            }
        }
    }

    private fun sample(prev: PipelineCounters? = null, now: PipelineCounters = pipeline.counters(), seconds: Float = 1f) {
        val st = store.state.value
        val nowMs = System.currentTimeMillis()
        val lastFrameMs = now.lastDisplayedNanos.takeIf { it > 0 }?.let { nowMs - (System.nanoTime() - it) / 1_000_000 }
        if (photoArriving()) photoAtMs = nowMs
        val phase = LiveViewHealth.phase(
            wanted = holders > 0, connected = st.session != null, supported = st.has(Capability.LIVE_VIEW),
            external = _source.value == MonitorSourceKind.VIDEO_DEVICE, nowMs = nowMs, startedAtMs = startedAtMs,
            lastFrameAtMs = lastFrameMs, recovering = recovering, failed = failedMessage != null, photoAtMs = photoAtMs,
        )
        val dRecv = if (prev != null) (now.received - prev.received).coerceAtLeast(0) else 0
        val dShown = if (prev != null) (now.displayed - prev.displayed).coerceAtLeast(0) else 0
        val f = pipeline.frames.value
        _status.value = LiveViewStatus(
            phase = phase,
            fps = if (seconds > 0) dShown / seconds else 0f,
            receivedFps = if (seconds > 0) dRecv / seconds else 0f,
            dropRatio = if (dRecv > 0) (1f - dShown.toFloat() / dRecv).coerceIn(0f, 1f) else 0f,
            decodeMillis = f?.decodeMillis ?: 0f,
            analysisMillis = f?.analysisMillis ?: 0f,
            pipelineLatencyMillis = if (f != null && f.receivedNanos > 0 && now.lastDisplayedNanos >= f.receivedNanos)
                (now.lastDisplayedNanos - f.receivedNanos) / 1e6f else 0f,
            frameWidth = f?.sourceWidth ?: 0, frameHeight = f?.sourceHeight ?: 0,
            frameAgeMillis = lastFrameMs?.let { nowMs - it } ?: 0,
            recoveryAttempt = attempt,
            message = failedMessage,
        )
        if (phase != lastPhase) { ScaiLog.i(TAG, "Live view ${lastPhase ?: "-"} → $phase"); lastPhase = phase }
    }
    @Volatile private var lastPhase: LiveViewPhase? = null

    fun setSource(kind: MonitorSourceKind) {
        _source.value = kind
        pipeline.clear()
        if (kind == MonitorSourceKind.CAMERA) { closeVideoDevice(); restart() } else stopCamera()
    }

    fun openVideoDevice(id: String, surface: SurfaceTexture?) {
        settings.setVideoSource(id)
        uvcJob?.cancel()
        uvcJob = pipeline.startArgbWorker(scope)
        videoSource.open(id, surface, settings.current.processingWidth) { pipeline.submitArgb(it) }
    }

    fun closeVideoDevice() {
        videoSource.close()
        uvcJob?.cancel(); uvcJob = null
    }

    /** Stops everything (activity finished). */
    fun reset() {
        synchronized(lock) { demand = 0 }
        stopCamera()
        closeVideoDevice()
        pipeline.release()
    }

    companion object {
        private const val TAG = "LiveView"
        const val MAX_ATTEMPTS = 5
        /** Frames a restarted stream must deliver before its failure counter starts over. */
        const val RECOVERED_FRAMES = 10L
        const val SAMPLE_MS = 500L
        /** Device health is sampled every this many status samples (10 s). */
        private const val HEALTH_EVERY = 20L
    }
}

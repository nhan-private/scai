package app.scai.domain

import android.graphics.SurfaceTexture
import app.scai.core.camera.Capability
import app.scai.core.error.ErrorReporter
import app.scai.core.live.MonitorPipeline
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
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class MonitorSourceKind { CAMERA, VIDEO_DEVICE }

/**
 * Live view lifecycle. Screens that show live view call [acquire]/[release]; live view runs while
 * at least one holder exists, the camera reports [Capability.LIVE_VIEW] and the source is the
 * camera. Decoding and analysis run on [Dispatchers.Default], never on the main thread.
 */
class LiveViewController(
    private val store: CameraStateStore,
    private val pipeline: MonitorPipeline,
    private val videoSource: ExternalVideoSource,
    private val settings: SettingsRepository,
    private val errors: ErrorReporter,
    private val scope: CoroutineScope,
) {
    private val _source = MutableStateFlow(MonitorSourceKind.CAMERA)
    val source: StateFlow<MonitorSourceKind> = _source
    val frames = pipeline.frames

    private val lock = Any()
    private var demand = 0
    private var liveJob: Job? = null
    private var uvcJob: Job? = null

    init {
        scope.launch {
            store.state.map { it.session to it.has(Capability.LIVE_VIEW) }.distinctUntilChanged().collect { restart() }
        }
    }

    val holders: Int get() = synchronized(lock) { demand }

    fun acquire() { synchronized(lock) { demand++ }; restart() }

    fun release() {
        val stop = synchronized(lock) { demand = (demand - 1).coerceAtLeast(0); demand == 0 }
        if (stop) stopCamera()
    }

    private fun stopCamera() = synchronized(lock) { liveJob?.cancel(); liveJob = null }

    private fun restart() {
        val (want, s) = synchronized(lock) {
            liveJob?.cancel(); liveJob = null
            val st = store.state.value
            (demand > 0 && _source.value == MonitorSourceKind.CAMERA && st.has(Capability.LIVE_VIEW)) to st.session
        }
        if (s == null) { pipeline.clear(); return }
        if (!want) return
        val job = scope.launch(Dispatchers.Default) {
            var attempt = 0
            while (attempt < MAX_ATTEMPTS) {
                try {
                    withContext(Dispatchers.Default) { pipeline.runJpeg(s.liveView()) }
                    break // stream ended normally (session closed)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    attempt++
                    ScaiLog.w(TAG, "Live view interrupted (attempt $attempt/$MAX_ATTEMPTS)", e)
                    if (attempt >= MAX_ATTEMPTS) errors.report(e, "Live view", TAG) else delay(800L * attempt)
                }
            }
        }
        synchronized(lock) { liveJob = job }
    }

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
    }

    private companion object {
        const val TAG = "LiveView"
        const val MAX_ATTEMPTS = 5
    }
}

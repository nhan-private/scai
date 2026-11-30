package app.scai.domain

import app.scai.core.camera.Capability
import app.scai.core.camera.ConnectionKind
import app.scai.core.camera.UnsupportedByCameraException
import app.scai.core.error.ErrorReporter
import app.scai.core.log.ScaiLog
import app.scai.core.remoteapi.RemoteApiCamera
import app.scai.settings.SettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

/**
 * Remote shooting: shutter (single, self-timer, burst), movie recording and focus actions.
 * Every action checks the capability the camera reported, so an unsupported action fails with a
 * clear message instead of sending an undocumented command. Results of a capture arrive through
 * the transfer pipeline (`TransferManager.saved`), not through this controller.
 */
class ShootingController(
    private val store: CameraStateStore,
    private val settings: SettingsRepository,
    private val errors: ErrorReporter,
    private val scope: CoroutineScope,
    /** Movie recording (confirmation, duration, connection loss) lives in [VideoController]. */
    private val video: VideoController = VideoController(store, errors, scope),
) {
    private val _capturing = MutableStateFlow(false)
    val capturing: StateFlow<Boolean> = _capturing
    private val _countdown = MutableStateFlow(0)
    val countdown: StateFlow<Int> = _countdown

    private fun launch(action: String, block: suspend () -> Unit): Job = scope.launch { errors.guard(action, block) }

    /** Releases the shutter after an optional self-timer. Ignored while a capture is running. */
    fun capture(timerSeconds: Int = 0): Job? {
        if (!_capturing.compareAndSet(false, true)) return null
        return scope.launch {
            try {
                errors.guard("Capture") {
                    val s = store.requireCapability(Capability.STILL_CAPTURE, "Remote shutter")
                    for (i in timerSeconds downTo 1) { _countdown.value = i; delay(1000) }
                    _countdown.value = 0
                    if (settings.current.ui.halfPressBeforeCapture && Capability.HALF_PRESS in s.capabilities.value &&
                        s.kind == ConnectionKind.WIFI_REMOTE_API
                    ) runCatching { s.halfPress(true) }
                    ScaiLog.i(TAG, "Shutter release (${s.kind})")
                    s.capture()
                }
            } finally {
                _countdown.value = 0
                _capturing.value = false
            }
        }
    }

    fun continuous(start: Boolean) = launch("Burst") {
        val s = store.requireCapability(Capability.CONTINUOUS_SHOOTING, "Burst shooting")
        if (start) s.startContinuous() else s.stopContinuous()
    }

    fun toggleRecording(): Job? = video.toggle()
    val recordingState get() = video.state

    fun halfPress(down: Boolean) = launch("Autofocus") {
        store.requireCapability(Capability.HALF_PRESS, "Half-press AF").halfPress(down)
    }

    fun touchFocus(x: Float, y: Float) = launch("Touch AF") {
        store.requireCapability(Capability.TOUCH_AF, "Touch AF").touchFocus(x.coerceIn(0f, 1f), y.coerceIn(0f, 1f))
    }

    fun driveFocus(step: Int) = launch("Focus") {
        store.requireCapability(Capability.MANUAL_FOCUS_DRIVE, "Manual focus drive").driveFocus(step)
    }

    fun zoom(tele: Boolean) = launch("Zoom") {
        val s = store.requireCapability(Capability.ZOOM, "Zoom")
        (s as? RemoteApiCamera)?.zoom(if (tele) "in" else "out")
            ?: throw UnsupportedByCameraException("Zoom is not available on this connection")
    }

    private companion object { const val TAG = "Shooting" }
}

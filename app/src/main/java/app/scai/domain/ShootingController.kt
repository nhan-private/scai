package app.scai.domain

import app.scai.core.camera.CameraSession
import app.scai.core.camera.Capability
import app.scai.core.camera.ConnectionKind
import app.scai.core.camera.UnsupportedByCameraException
import app.scai.core.error.ErrorReporter
import app.scai.core.log.ScaiLog
import app.scai.core.remoteapi.RemoteApiCamera
import app.scai.settings.SettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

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

    private val burstLock = Mutex()
    @Volatile private var burstSession: CameraSession? = null
    private val _bursting = MutableStateFlow(false)
    /** True while SCAI holds the camera's shutter for burst shooting. */
    val bursting: StateFlow<Boolean> = _bursting

    init {
        // A burst cannot outlive its session: after a disconnect the next press must start a new one.
        scope.launch { store.session.collect { if (it !== burstSession) { burstSession = null; _bursting.value = false } } }
    }

    /**
     * Burst: press (start) and release (stop) the shutter. Commands run strictly in call order
     * (UNDISPATCHED + a fair mutex): a quick release can no longer overtake the press and leave
     * the shutter held. Stop never re-checks capabilities, so the shutter is always released on the
     * session that pressed it, even if the drive mode changed meanwhile.
     */
    fun continuous(start: Boolean): Job = scope.launch(start = CoroutineStart.UNDISPATCHED) {
        burstLock.withLock {
            errors.guard("Burst") {
                if (start) {
                    if (burstSession == null || burstSession !== store.session.value) {
                        val s = store.requireCapability(Capability.CONTINUOUS_SHOOTING, "Burst shooting")
                        s.startContinuous()
                        burstSession = s; _bursting.value = true
                        // The connection can end while the camera is still taking the press; nobody else would notice.
                        if (store.session.value !== s) { burstSession = null; _bursting.value = false }
                    }
                } else {
                    val s = burstSession
                    burstSession = null; _bursting.value = false
                    s?.stopContinuous()
                }
            }
        }
    }

    fun toggleRecording(): Job? = video.toggle()
    val recordingState get() = video.state

    private val focusLock = Mutex()
    private var focusSession: CameraSession? = null

    /** Autofocus while held. As with [continuous], press and release reach the camera in order, and the release always follows. */
    fun halfPress(down: Boolean): Job = scope.launch(start = CoroutineStart.UNDISPATCHED) {
        focusLock.withLock {
            errors.guard("Autofocus") {
                if (down) store.requireCapability(Capability.HALF_PRESS, "Half-press AF").let { focusSession = it; it.halfPress(true) }
                else {
                    val s = focusSession; focusSession = null
                    if (s != null && s === store.session.value) s.halfPress(false)
                }
            }
        }
    }

    fun touchFocus(x: Float, y: Float) = launch("Touch AF") {
        store.requireCapability(Capability.TOUCH_AF, "Touch AF").touchFocus(x.coerceIn(0f, 1f), y.coerceIn(0f, 1f))
    }

    fun driveFocus(step: Int) = launch("Focus") {
        store.requireCapability(Capability.MANUAL_FOCUS_DRIVE, "Manual focus drive").driveFocus(step)
    }

    /** Presses one of the camera's own focus-magnifier keys; the camera magnifies its live view. */
    fun focusMagnifier(action: app.scai.core.camera.MagnifierAction) = launch("Focus magnifier") {
        store.requireCapability(Capability.FOCUS_MAGNIFY, "Focus magnifier").focusMagnifier(action)
    }

    fun zoom(tele: Boolean) = launch("Zoom") {
        val s = store.requireCapability(Capability.ZOOM, "Zoom")
        (s as? RemoteApiCamera)?.zoom(if (tele) "in" else "out")
            ?: throw UnsupportedByCameraException("The camera does not offer this on the current connection.")
    }

    private companion object { const val TAG = "Shooting" }
}

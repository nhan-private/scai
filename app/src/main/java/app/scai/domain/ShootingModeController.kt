package app.scai.domain

import app.scai.core.camera.CameraProp
import app.scai.core.camera.ModeKind
import app.scai.core.camera.PropId
import app.scai.core.camera.UnsupportedByCameraException
import app.scai.core.compat.ModeSelector
import app.scai.core.error.ErrorCategory
import app.scai.core.error.ErrorReporter
import app.scai.core.error.UserFacingException
import app.scai.core.log.ScaiLog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Changes the shooting mode of cameras without a mode dial. A mode counts as set only once the camera reports it. While the
 * camera decides its modes itself, the first change asks it to let the phone decide; it gets that back when it is disconnected.
 */
class ShootingModeController(
    private val store: CameraStateStore,
    private val controls: CameraControlsController,
    private val errors: ErrorReporter,
    private val scope: CoroutineScope,
    /** A camera rebuilds its live picture for a new mode, which takes longer than a new ISO value. */
    private val verifyMs: Long = 6000,
    private val waitMs: Long = 4000,
) {
    /** Null for a camera with a mode dial: there the dial decides. */
    val dial: StateFlow<ModeDial?> = store.state.map { st -> st.session?.let { ModeDial.of(it.identity.model, st.properties) } }
        .stateIn(scope, SharingStarted.Eagerly, null)

    private val _pending = MutableStateFlow<ModeChoice?>(null)
    /** The mode on its way to the camera. */
    val pending: StateFlow<ModeChoice?> = _pending
    private val _notices = MutableSharedFlow<String>(extraBufferCapacity = 4)
    val notices: SharedFlow<String> = _notices.asSharedFlow()

    /** The variant used last of every kind, for as long as the camera is connected. */
    private val last = java.util.concurrent.ConcurrentHashMap<ModeKind, String>()
    private val lock = Mutex()

    init {
        scope.launch { store.session.collect { last.clear() } }
        scope.launch { dial.collect { d -> d?.current?.current?.tag?.let { tag -> ModeKind.of(tag)?.let { last[it] = tag } } } }
    }

    /** The user tapped a position of the dial. */
    fun choose(position: ModePosition): Job? {
        val d = dial.value ?: return null
        // While another mode is on its way, a tap on the one still shown goes back to it.
        if (position.selected && position.current != null) return if (_pending.value == null) null else choose(position.current)
        val choice = d.pick(position, position.kind?.let { last[it] })
        if (choice != null) return choose(choice)
        errors.report(UserFacingException(whyNot(d, position), ErrorCategory.UNSUPPORTED), ACTION)
        return null
    }

    /** Taps while a change runs: the last one wins. */
    fun choose(choice: ModeChoice): Job {
        _pending.value = choice
        return scope.launch {
            lock.withLock {
                if (_pending.value !== choice) return@withLock
                try {
                    errors.guard(ACTION) {
                        if (store.now().status.recording) throw UserFacingException("Stop recording before you change the mode.", ErrorCategory.CAMERA_BUSY)
                        ScaiLog.i("Mode", "To ${choice.label} (${choice.tag})")
                        for (step in way(choice)) go(step)
                        // It is on its way until the dial shows it: a moment between the two would turn the strip back and forth.
                        withTimeoutOrNull(SHOWN_MS) { dial.first { it == null || it.current?.current?.tag == choice.tag } }
                    }
                } finally { _pending.compareAndSet(choice, null) }
            }
        }
    }

    /** The way to a mode starts at the one the camera is in by now, which another tap may have changed since [choice] was offered. */
    private fun way(choice: ModeChoice): List<ModeStep> {
        val offered = dial.value?.positions.orEmpty().flatMap { it.choices }
        return (offered.firstOrNull { it == choice } ?: offered.firstOrNull { choice.tag != null && it.tag == choice.tag } ?: choice).steps
    }

    private suspend fun go(step: ModeStep) {
        changeable(step.prop)
        // The exposure modes for photos are only listed once the camera has gone from movies to photos.
        val p = withTimeoutOrNull(waitMs) { store.state.map { st -> st.properties.firstOrNull { it.id == step.prop && it.writable && step.option(it) != null } }.first { it != null } }
            ?: throw UnsupportedByCameraException("The camera does not offer this value.")
        val option = step.option(p)!!
        if (p.currentKey != option.key) controls.setVerifiedExclusive(p, option.key, verifyMs)
    }

    /** Waits until the camera takes a change of [id], and asks it to let the phone decide where that is what holds it up. */
    private suspend fun changeable(id: PropId) {
        fun now(): CameraProp? = store.now().prop(id)
        val p = now() ?: throw UnsupportedByCameraException(ON_CAMERA)
        if (p.writable) return
        DialPriority.of(store.now().properties)?.takeIf { !it.phoneDecides }?.let { d ->
            controls.setVerifiedExclusive(d.prop, d.target.key, verifyMs)
            _notices.tryEmit("SCAI now decides the camera's settings until you disconnect. To give them back, open Control.")
        }
        // Also without a hand-over: from movies to photos, an older camera needs a moment until it takes an exposure mode.
        withTimeoutOrNull(waitMs) { store.state.first { st -> st.properties.any { it.id == id && it.writable } } } ?: throw UnsupportedByCameraException(ON_CAMERA)
    }

    companion object {
        const val ACTION = "Shooting mode"
        private const val SHOWN_MS = 500L
        private const val ON_CAMERA = "The camera does not let the phone change the mode now. Choose it on the camera."

        /** Why a position of the dial cannot be chosen from here. */
        fun whyNot(d: ModeDial, p: ModePosition): String = when {
            p.kind == ModeKind.RECALL -> "Stored settings (MR) can only be recalled on the camera."
            !d.changeable -> ON_CAMERA
            d.selector == ModeSelector.SWITCH -> "The camera does not offer this mode now. Set the photo, video and S&Q switch on the camera first."
            else -> "The camera does not offer this mode to the phone now. Choose it on the camera."
        }
    }
}

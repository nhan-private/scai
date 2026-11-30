package app.scai.domain

import app.scai.core.camera.CameraProp
import app.scai.core.camera.Capability
import app.scai.core.camera.ControlDomain
import app.scai.core.error.ErrorReporter
import app.scai.core.error.NotAppliedException
import app.scai.core.camera.UnsupportedByCameraException
import app.scai.core.log.ScaiLog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Photography and video settings. Values shown are always the camera's reported values.
 * A change counts as successful only when the camera reports the requested value back
 * (read-back verification); otherwise the user gets a NOT_APPLIED error with what the camera
 * actually kept.
 */
class CameraControlsController(
    private val store: CameraStateStore,
    private val errors: ErrorReporter,
    private val scope: CoroutineScope,
    private val verifyTimeoutMs: Long = 2000,
) {
    /** Settings that apply to stills (plus shared exposure/colour/focus settings). */
    val photoProperties: StateFlow<List<CameraProp>> = store.properties
        .map { list -> list.filter { it.id.domain != ControlDomain.VIDEO } }
        .stateIn(scope, SharingStarted.Eagerly, emptyList())

    /** Settings that apply to movies (plus shared exposure/colour/focus settings). */
    val videoProperties: StateFlow<List<CameraProp>> = store.properties
        .map { list -> list.filter { it.id.domain != ControlDomain.PHOTO } }
        .stateIn(scope, SharingStarted.Eagerly, emptyList())

    /** Video controls (movie modes, video exposure/focus, recording settings). */
    val videoControls: StateFlow<List<PhotoControl>> = store.properties
        .map { PhotoControls.build(it, ControlsMode.VIDEO) }
        .stateIn(scope, SharingStarted.Eagerly, emptyList())

    /** Photography controls built from the camera's current properties. */
    val photoControls: StateFlow<List<PhotoControl>> = store.properties
        .map { PhotoControls.build(it) }
        .stateIn(scope, SharingStarted.Eagerly, emptyList())

    private val _pending = MutableStateFlow<Set<String>>(emptySet())
    /** Property codes with a change in flight (UI shows progress). */
    val pending: StateFlow<Set<String>> = _pending
    private val _feedback = MutableStateFlow<Map<String, String>>(emptyMap())
    /** Last failure per property code (cleared by the next success); shown next to the control. */
    val feedback: StateFlow<Map<String, String>> = _feedback
    /** Last manual value per code, restored when Auto is switched off. */
    private val lastManual = java.util.concurrent.ConcurrentHashMap<String, String>()

    private suspend fun tracked(p: CameraProp, block: suspend () -> Unit) {
        _pending.update { it + p.code }
        try {
            block()
            _feedback.update { it - p.code }
        } catch (t: Throwable) {
            if (t is kotlinx.coroutines.CancellationException) throw t
            errors.report(t, p.label, TAG)?.let { e -> _feedback.update { it + (p.code to e.message) } }
        } finally {
            _pending.update { it - p.code }
        }
    }

    fun setProperty(p: CameraProp, key: String): Job = scope.launch { tracked(p) { setAndVerify(p, key) } }

    fun stepProperty(p: CameraProp, delta: Int): Job = scope.launch {
        tracked(p) {
            val s = store.requireCapability(Capability.PROPERTY_CONTROL, "Camera settings")
            if (!p.writable) throw UnsupportedByCameraException("${p.label} cannot be changed right now")
            s.stepProperty(p.id, p.code, delta)
        }
    }

    /** Previous/next value: absolute set from the camera's list, or a relative step on step-only bodies. */
    fun step(c: PhotoControl, delta: Int): Job? {
        if (!c.adjustable) return null
        if (c.prop.stepOnly) return stepProperty(c.prop, delta)
        val target = c.scale.getOrNull(c.index + delta) ?: return null
        return setProperty(c.prop, target.key)
    }

    /** Selects a value of the camera's list (slider position or picker choice). */
    fun select(c: PhotoControl, key: String): Job? {
        if (!c.adjustable || key == c.prop.currentKey) return null
        if (!c.isAuto) lastManual[c.code] = c.prop.currentKey
        return setProperty(c.prop, key)
    }

    /** Switches the camera's Auto value on, or back to the last manual value (or the first offered). */
    fun setAuto(c: PhotoControl, on: Boolean): Job? {
        val auto = c.autoOption ?: return null
        if (!c.adjustable || on == c.isAuto) return null
        return if (on) {
            lastManual[c.code] = c.prop.currentKey
            setProperty(c.prop, auto.key)
        } else {
            val back = lastManual[c.code]?.takeIf { k -> c.scale.any { it.key == k } } ?: c.scale.firstOrNull()?.key ?: return null
            setProperty(c.prop, back)
        }
    }

    /** Sets [key] on [p] and waits until the camera reports it. Throws on failure. */
    suspend fun setAndVerify(p: CameraProp, key: String) {
        val s = store.requireCapability(Capability.PROPERTY_CONTROL, "Camera settings")
        if (!p.writable) throw UnsupportedByCameraException("${p.label} cannot be changed right now")
        if (p.options.isNotEmpty() && p.options.none { it.key == key }) {
            throw UnsupportedByCameraException("${p.label}: value not offered by the camera")
        }
        ScaiLog.i(TAG, "Set ${p.label} (${p.code}) ${p.currentKey} → $key")
        s.setProperty(p.id, p.code, key)
        val applied = withTimeoutOrNull(verifyTimeoutMs) {
            store.properties.first { list -> list.firstOrNull { it.code == p.code }?.currentKey == key }
        }
        if (applied == null) {
            val now = store.state.value.propByCode(p.code)
            val wanted = p.options.firstOrNull { it.key == key }?.label ?: key
            throw NotAppliedException("The camera kept ${now?.valueLabel ?: "its previous value"} instead of $wanted")
        }
    }

    private companion object { const val TAG = "Controls" }
}

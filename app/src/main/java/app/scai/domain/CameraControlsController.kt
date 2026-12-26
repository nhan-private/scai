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
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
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
            // A newer request for the same setting keeps the spinner on.
            _pending.update { if (wanted.containsKey(p.code)) it else it - p.code }
        }
    }

    /** Latest value the user asked for, per property code, until the camera has handled it. */
    private val wanted = java.util.concurrent.ConcurrentHashMap<String, String>()
    private val locks = java.util.concurrent.ConcurrentHashMap<String, Mutex>()

    /**
     * Sets a value. Requests for the same setting run one at a time and the latest wins: a request
     * overtaken by a newer one before it reached the camera is dropped (not reported as a
     * failure), so quick taps can never leave the camera on an older choice.
     */
    fun setProperty(p: CameraProp, key: String): Job {
        wanted[p.code] = key
        _pending.update { it + p.code }
        return scope.launch {
            locks.getOrPut(p.code) { Mutex() }.withLock {
                try {
                    if (wanted[p.code] == key) tracked(p) { setAndVerify(p, key) }
                } finally {
                    wanted.remove(p.code, key)
                    if (!wanted.containsKey(p.code)) _pending.update { it - p.code }
                }
            }
        }
    }

    fun stepProperty(p: CameraProp, delta: Int): Job = scope.launch {
        tracked(p) {
            val s = store.requireCapability(Capability.PROPERTY_CONTROL, "Camera settings")
            if (!p.writable) throw UnsupportedByCameraException("The camera does not allow this change right now.")
            val before = store.state.value.propByCode(p.code)?.currentKey ?: p.currentKey
            s.stepProperty(p.id, p.code, delta)
            // Same rule as absolute changes: success only when the camera reports a different value.
            val moved = withTimeoutOrNull(verifyTimeoutMs) {
                store.properties.first { list -> list.firstOrNull { it.code == p.code }?.let { it.currentKey != before } ?: false }
            }
            if (moved == null) {
                if (store.status.value.propertiesStale) throw NotAppliedException(CANNOT_CONFIRM)
                throw NotAppliedException("The camera stayed at ${p.valueLabel}.")
            }
        }
    }

    /** Previous/next value: absolute set from the camera's list, or a relative step on step-only bodies. */
    fun step(c: PhotoControl, delta: Int): Job? {
        if (!c.adjustable) return null
        if (c.prop.stepOnly) return stepProperty(c.prop, delta)
        // Step from the value already on its way to the camera, so three quick taps move three stops.
        val base = wanted[c.code]?.let { k -> c.scale.indexOfFirst { it.key == k } }?.takeIf { it >= 0 } ?: c.index
        val target = c.scale.getOrNull(base + delta) ?: return null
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

    /**
     * Phase 11 (presets): [setAndVerify] under the same per-setting lock as [setProperty], with the
     * busy spinner, but the failure is thrown to the caller (which reports a combined result) instead
     * of being shown per control. A user tap on the same setting waits for this change, then wins.
     */
    suspend fun setVerifiedExclusive(p: CameraProp, key: String, timeoutMs: Long = verifyTimeoutMs) {
        locks.getOrPut(p.code) { Mutex() }.withLock {
            _pending.update { it + p.code }
            try {
                setAndVerify(p, key, timeoutMs)
                _feedback.update { it - p.code }
            } finally {
                if (!wanted.containsKey(p.code)) _pending.update { it - p.code }
            }
        }
    }

    /** Sets [key] on [p] and waits until the camera reports it. Throws on failure. */
    suspend fun setAndVerify(p: CameraProp, key: String, timeoutMs: Long = verifyTimeoutMs) {
        val s = store.requireCapability(Capability.PROPERTY_CONTROL, "Camera settings")
        if (!p.writable) throw UnsupportedByCameraException("The camera does not allow this change right now.")
        if (p.options.isNotEmpty() && p.options.none { it.key == key }) {
            throw UnsupportedByCameraException("The camera does not offer this value.")
        }
        ScaiLog.i(TAG, "Set ${p.label} (${p.code}) ${p.currentKey} → $key")
        s.setProperty(p.id, p.code, key)
        val applied = withTimeoutOrNull(timeoutMs) {
            store.properties.first { list -> list.firstOrNull { it.code == p.code }?.currentKey == key }
        }
        if (applied == null) {
            if (store.status.value.propertiesStale) throw NotAppliedException(CANNOT_CONFIRM)
            val now = store.state.value.propByCode(p.code)
            val wanted = p.options.firstOrNull { it.key == key }?.label ?: key
            throw NotAppliedException(now?.let { "The camera kept ${it.valueLabel} instead of $wanted." } ?: "The camera did not apply the change.")
        }
    }

    private companion object {
        const val TAG = "Controls"
        const val CANNOT_CONFIRM = "The change is not confirmed. Check the value on the camera."
    }
}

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
import kotlinx.coroutines.flow.SharingStarted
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

    fun setProperty(p: CameraProp, key: String): Job = scope.launch { errors.guard(p.label) { setAndVerify(p, key) } }

    fun stepProperty(p: CameraProp, delta: Int): Job = scope.launch {
        errors.guard(p.label) {
            val s = store.requireCapability(Capability.PROPERTY_CONTROL, "Camera settings")
            if (!p.writable) throw UnsupportedByCameraException("${p.label} cannot be changed right now")
            s.stepProperty(p.id, p.code, delta)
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

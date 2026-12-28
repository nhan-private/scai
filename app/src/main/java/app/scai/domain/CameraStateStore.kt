package app.scai.domain

import app.scai.core.camera.CameraProfile
import app.scai.core.camera.CameraProfiles
import app.scai.core.camera.CameraProp
import app.scai.core.camera.CameraSession
import app.scai.core.camera.CameraStatus
import app.scai.core.camera.Capability
import app.scai.core.camera.PropId
import app.scai.core.connection.LinkState
import app.scai.core.error.NotConnectedException
import app.scai.core.camera.UnsupportedByCameraException
import app.scai.core.log.ScaiLog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn

/** Everything the app knows about the connected camera, as one consistent snapshot. */
data class CameraState(
    val link: LinkState = LinkState.Idle,
    val session: CameraSession? = null,
    val capabilities: Set<Capability> = emptySet(),
    val status: CameraStatus = CameraStatus(),
    val properties: List<CameraProp> = emptyList(),
) {
    val connected: Boolean get() = session != null
    fun has(c: Capability) = c in capabilities
    fun prop(id: PropId): CameraProp? = properties.firstOrNull { it.id == id }
    fun propByCode(code: String): CameraProp? = properties.firstOrNull { it.code == code }

    /** Capability profile of the connected camera; null when no session is open. */
    val profile: CameraProfile? get() = session?.let { CameraProfiles.of(it, capabilities, properties) }
}

/**
 * Single source of truth for camera state. Sessions publish their own state flows (the camera is
 * authoritative: values come from camera reports, never from what SCAI last sent); this store
 * follows whichever session is current and combines it with the link state, so every feature
 * module and screen observes the same snapshot.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class CameraStateStore(
    private val link: StateFlow<LinkState>,
    private val sessionFlow: StateFlow<CameraSession?>,
    scope: CoroutineScope,
) {
    val state: StateFlow<CameraState> = combine(
        link,
        sessionFlow.flatMapLatest { s ->
            if (s == null) flowOf(CameraState())
            else combine(s.capabilities, s.status, s.properties) { c, st, p -> CameraState(session = s, capabilities = c, status = st, properties = p) }
        },
    ) { l, cam -> cam.copy(link = l) }
        .stateIn(scope, SharingStarted.Eagerly, CameraState(link = link.value))

    /**
     * The same, read from the session itself. [state] follows it a moment later, and its parts below another moment after that: right for
     * the screens, but whoever decides something asks here.
     */
    fun now(): CameraState = when (val s = sessionFlow.value) {
        null -> CameraState(link = link.value)
        else -> CameraState(link.value, s, s.capabilities.value, s.status.value, s.properties.value)
    }

    val session: StateFlow<CameraSession?> get() = sessionFlow
    val status: StateFlow<CameraStatus> = state.map { it.status }.stateIn(scope, SharingStarted.Eagerly, CameraStatus())
    val properties: StateFlow<List<CameraProp>> = state.map { it.properties }.stateIn(scope, SharingStarted.Eagerly, emptyList())
    val capabilities: StateFlow<Set<Capability>> = state.map { it.capabilities }.stateIn(scope, SharingStarted.Eagerly, emptySet())
    val profile: StateFlow<CameraProfile?> = state.map { it.profile }.stateIn(scope, SharingStarted.Eagerly, null)

    /** The current session, or [NotConnectedException]. */
    fun requireSession(): CameraSession = sessionFlow.value ?: throw NotConnectedException()

    /** The current session if it reports [capability], else a clear "unsupported" error. */
    fun requireCapability(capability: Capability, what: String): CameraSession {
        val s = requireSession()
        if (capability !in s.capabilities.value) {
            val why = s.capabilityEvidence[capability]
            // The evidence is for the log and the diagnostics report; people only need to know that it cannot be done here.
            ScaiLog.w("Capability", "$what refused: ${why ?: "not reported on this connection"}")
            throw UnsupportedByCameraException("The camera does not offer this on the current connection.")
        }
        return s
    }
}

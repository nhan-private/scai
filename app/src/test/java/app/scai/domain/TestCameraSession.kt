package app.scai.domain

import app.scai.core.camera.CameraIdentity
import app.scai.core.camera.CameraProp
import app.scai.core.camera.CameraSession
import app.scai.core.camera.CameraStatus
import app.scai.core.camera.Capability
import app.scai.core.camera.ConnectionKind
import app.scai.core.camera.LiveFrame
import app.scai.core.camera.PropId
import app.scai.core.camera.RemoteMediaItem
import app.scai.core.camera.SessionEvent
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.update
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger

/**
 * TEST DOUBLE ONLY (test sources, never shipped): a scriptable in-memory [CameraSession] used to
 * test the feature modules' logic independently of any protocol.
 */
class TestCameraSession(
    caps: Set<Capability>,
    props: List<CameraProp> = emptyList(),
    /** When false, setProperty "succeeds" on the wire but the camera keeps its old value. */
    var applySets: Boolean = true,
    var captureDelayMs: Long = 0,
    /** Time until the camera reports a set value (per value: links are not always in order). */
    var setLatencyMs: (String) -> Long = { 30 },
    /** Live view stream returned by [liveView] (a new flow per call). */
    var liveFrames: () -> Flow<LiveFrame> = { emptyFlow() },
    model: String = "TEST",
) : CameraSession {
    override val kind = ConnectionKind.USB_PTP_REMOTE
    override val identity = CameraIdentity("Sony", model, serial = "T1")
    override val capabilities = MutableStateFlow(caps)
    override val status = MutableStateFlow(CameraStatus())
    override val properties = MutableStateFlow(props)
    override val events = MutableSharedFlow<SessionEvent>()
    val captures = AtomicInteger()
    val calls = CopyOnWriteArrayList<String>()

    override fun liveView(): Flow<LiveFrame> = liveFrames()

    override suspend fun setProperty(id: PropId, code: String, key: String) {
        calls += "set $code=$key"
        if (applySets) {
            delay(setLatencyMs(key)) // the camera reports the change on its next property poll
            properties.update { list -> list.map { if (it.code == code) it.copy(currentKey = key, valueLabel = it.options.first { o -> o.key == key }.label, currentTag = it.options.first { o -> o.key == key }.tag) else it } }
            onSet?.invoke(id, key)
        }
    }
    /** What else changes in the camera when a setting takes a value. */
    var onSet: ((PropId, String) -> Unit)? = null
    /** When true, a relative step changes the (numeric) value by [delta]; when false the camera ignores steps. */
    var stepsApply: Boolean = false
    override suspend fun stepProperty(id: PropId, code: String, delta: Int) {
        calls += "step $code $delta"
        if (stepsApply) properties.update { list -> list.map { if (it.code == code) (it.currentKey.toInt() + delta).toString().let { k -> it.copy(currentKey = k, valueLabel = k) } else it } }
    }
    override suspend fun halfPress(pressed: Boolean) { calls += "half $pressed" }
    override suspend fun capture() { calls += "capture"; delay(captureDelayMs); captures.incrementAndGet() }
    /** Time the camera takes to accept the burst press (USB/Wi-Fi round trips). */
    var continuousDelayMs: Long = 0
    override suspend fun startContinuous() { calls += "burst press"; delay(continuousDelayMs); calls += "burst pressed" }
    override suspend fun stopContinuous() { calls += "burst release" }
    override suspend fun startRecording() { calls += "rec start"; status.update { it.copy(recording = true) } }
    override suspend fun stopRecording() { calls += "rec stop"; status.update { it.copy(recording = false) } }
    /** What the card holds, and how long the camera takes to say so. */
    var card: suspend () -> List<RemoteMediaItem> = { emptyList() }
    override suspend fun listMedia() = card()
    override suspend fun touchFocus(x: Float, y: Float) { calls += "touch $x,$y" }
    override suspend fun driveFocus(step: Int) { calls += "drive $step" }
    override suspend fun focusMagnifier(action: app.scai.core.camera.MagnifierAction) { calls += "magnifier $action" }
    override suspend fun close() {}
}

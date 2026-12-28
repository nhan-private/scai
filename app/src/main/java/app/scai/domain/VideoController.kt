package app.scai.domain

import app.scai.core.camera.Capability
import app.scai.core.camera.CameraStatus
import app.scai.core.error.ErrorReporter
import app.scai.core.log.ScaiLog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

enum class RecPhase {
    /** No camera, or the camera does not report movie recording on this connection. */
    UNAVAILABLE,
    IDLE,
    STARTING,
    RECORDING,
    STOPPING,
    /** SCAI sent a command but the camera did not confirm the result (or cannot report it). */
    UNCONFIRMED,
    /** The link dropped while recording; the camera normally keeps recording to its card. */
    CONNECTION_LOST,
}

data class RecordingState(
    val phase: RecPhase = RecPhase.UNAVAILABLE,
    /** Whether the camera is (believed to be) recording. */
    val recording: Boolean = false,
    /** True when [recording] was reported by the camera itself. */
    val confirmed: Boolean = false,
    /** Start time for the duration display (from the camera confirmation or the command). */
    val startedAtMillis: Long? = null,
    /** True when the camera reports a recording-state property on this connection. */
    val stateReported: Boolean = false,
    val issue: String? = null,
)

/**
 * Movie recording: start/stop with confirmation, duration and connection-loss handling.
 * The camera is authoritative: the phase follows what the session reports; while the link is
 * down the last known recording is kept as CONNECTION_LOST and reconciled after reconnection.
 */
class VideoController(
    private val store: CameraStateStore,
    private val errors: ErrorReporter,
    private val scope: CoroutineScope,
    private val confirmWaitMs: Long = 4000,
) {
    private val _state = MutableStateFlow(RecordingState())
    val state: StateFlow<RecordingState> = _state

    /** Camera and start time of a recording that was running when the link dropped. */
    private data class Lost(val cameraKey: String, val startedAtMillis: Long?)
    @Volatile private var lost: Lost? = null
    @Volatile private var busy: RecPhase? = null
    /**
     * Outcome of reconciling after a reconnection. Sticky: kept until the camera confirms its state,
     * the user starts/stops recording, or the recording state changes (so it is not lost on the
     * next routine status update).
     */
    private data class AfterReconnect(val stillRecordingUnknown: Boolean, val startedAtMillis: Long?, val notice: String)
    @Volatile private var afterReconnect: AfterReconnect? = null
    @Volatile private var lastCameraKey: String? = null

    init {
        scope.launch { store.state.collect { reconcile() } }
    }

    /** Asks for the newest state itself. When two threads each brought one along, the older could be written last: "not recording" while the camera records. */
    @Synchronized
    private fun reconcile() {
        val st = store.now()
        val prev = _state.value
        val s = st.session
        if (s == null) {
            if (prev.recording && lastCameraKey != null) {
                if (lost == null) {
                    lost = Lost(lastCameraKey!!, prev.startedAtMillis)
                    ScaiLog.w(TAG, "Connection lost while recording")
                }
                _state.value = prev.copy(phase = RecPhase.CONNECTION_LOST, confirmed = false,
                    issue = "Connection lost while recording. The camera usually keeps recording to its memory card; check it." +
                        if (st.link.recovering) " Reconnecting…" else " Reconnect to continue.")
            } else if (lost == null) _state.value = RecordingState()
            return
        }
        val key = "${s.identity.model}#${s.identity.serial}"
        lastCameraKey = key
        if (!st.has(Capability.MOVIE_RECORD)) { _state.value = RecordingState(); return }
        val status = st.status
        val l = lost
        if (l != null && l.cameraKey == key) {
            lost = null
            if (status.recordingConfirmed && status.recording) {
                resumedStart = l.startedAtMillis
            } else {
                afterReconnect = if (status.recordingConfirmed) AfterReconnect(false, null, "The recording ended while SCAI was disconnected.")
                else AfterReconnect(true, l.startedAtMillis, "Reconnected, but SCAI cannot tell whether the camera is still recording. Check the REC mark on its screen.")
            }
        }
        if (l != null && l.cameraKey != key) { lost = null; afterReconnect = null; resumedStart = null }
        val b = busy
        val a = afterReconnect
        if (a != null && b == null) {
            when {
                // Camera confirmed its state since: the notice is resolved.
                a.stillRecordingUnknown && status.recordingConfirmed -> afterReconnect = null
                a.stillRecordingUnknown -> {
                    _state.value = RecordingState(RecPhase.UNCONFIRMED, recording = true, startedAtMillis = a.startedAtMillis,
                        stateReported = status.recordingStateReported, issue = a.notice)
                    return
                }
                status.recording -> afterReconnect = null
                else -> { _state.value = fromStatus(status).copy(issue = status.recordingIssue ?: a.notice); return }
            }
        }
        val base = fromStatus(status).let { st -> resumedStart?.takeIf { st.recording }?.let { st.copy(startedAtMillis = it) } ?: st }
        if (!status.recording) resumedStart = null
        _state.value = if (b != null) base.copy(phase = b) else base
    }

    /** Original start time of a recording that continued across a reconnection (for the duration). */
    @Volatile private var resumedStart: Long? = null

    private fun fromStatus(s: CameraStatus): RecordingState {
        val phase = when {
            s.recordingIssue != null -> RecPhase.UNCONFIRMED
            s.recording && !s.recordingConfirmed && s.recordingStateReported -> RecPhase.STARTING
            s.recording -> if (s.recordingConfirmed || !s.recordingStateReported) RecPhase.RECORDING else RecPhase.UNCONFIRMED
            else -> RecPhase.IDLE
        }
        return RecordingState(phase, s.recording, s.recordingConfirmed, if (s.recording) s.recordingSinceMillis else null,
            s.recordingStateReported, s.recordingIssue)
    }

    /** Starts or stops depending on the camera's current state. Ignored while a command runs. */
    fun toggle(): Job? {
        val st = _state.value
        val stop = st.recording || st.phase == RecPhase.CONNECTION_LOST
        return if (stop) stop() else start()
    }

    fun start(): Job? = command(start = true)
    fun stop(): Job? = command(start = false)

    private fun command(start: Boolean): Job? {
        synchronized(this) {
            if (busy != null) return null
            busy = if (start) RecPhase.STARTING else RecPhase.STOPPING
            afterReconnect = null // the user acted on the camera; old notices no longer apply
        }
        reconcile()
        return scope.launch {
            try {
                errors.guard(if (start) "Start recording" else "Stop recording") {
                    val s = store.requireCapability(Capability.MOVIE_RECORD, "Movie recording")
                    if (start) s.startRecording() else s.stopRecording()
                    if (s.status.value.recordingStateReported) {
                        // Wait for the camera's confirmation (or its refusal to confirm).
                        withTimeoutOrNull(confirmWaitMs) {
                            s.status.first { it.recordingIssue != null || (it.recordingConfirmed && it.recording == start) }
                        }
                    }
                }
            } finally {
                busy = null
                reconcile()
            }
        }
    }

    private companion object { const val TAG = "Video" }
}

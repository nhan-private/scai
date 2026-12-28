package app.scai.domain

import app.scai.core.camera.CameraSession
import app.scai.core.camera.Capability
import app.scai.core.connection.LinkState
import app.scai.core.camera.ConnectionKind
import app.scai.core.error.ErrorReporter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Recording phases, confirmation and connection-loss reconciliation (protocol-independent). */
class VideoControllerTest {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val link = MutableStateFlow<LinkState>(LinkState.Idle)
    private val session = MutableStateFlow<CameraSession?>(null)
    private val store = CameraStateStore(link, session, scope)
    private val video = VideoController(store, ErrorReporter(), scope, confirmWaitMs = 1500)

    @After fun tearDown() = scope.cancel()

    private fun connect(s: TestCameraSession) { session.value = s; link.value = LinkState.Connected(s) }
    private fun await(cond: (RecordingState) -> Boolean): RecordingState = runBlocking { withTimeout(4000) { video.state.first(cond) } }

    @Test fun unavailableWithoutMovieRecordCapability() {
        connect(TestCameraSession(setOf(Capability.STILL_CAPTURE)))
        assertEquals(RecPhase.UNAVAILABLE, await { true }.phase)
    }

    @Test fun startWaitsForCameraConfirmation() = runBlocking {
        val s = TestCameraSession(setOf(Capability.MOVIE_RECORD)).apply { status.update { it.copy(recordingStateReported = true) } }
        connect(s)
        await { it.phase == RecPhase.IDLE }
        val job = video.start()!!
        assertNull("a second press while starting is ignored", video.stop())
        await { it.phase == RecPhase.STARTING }
        delay(200)
        s.status.update { it.copy(recordingConfirmed = true, recordingSinceMillis = 1234L) } // camera confirms
        job.join()
        val st = await { it.phase == RecPhase.RECORDING }
        assertTrue(st.confirmed); assertEquals(1234L, st.startedAtMillis)
    }

    @Test fun unconfirmedCommandIsShownAsSuch() {
        val s = TestCameraSession(setOf(Capability.MOVIE_RECORD)).apply { status.update { it.copy(recordingStateReported = true) } }
        connect(s)
        runBlocking { video.start()!!.join() } // camera never confirms
        s.status.update { it.copy(recordingIssue = "The camera did not confirm the recording change.") }
        val st = await { it.phase == RecPhase.UNCONFIRMED }
        assertTrue(st.issue!!.contains("did not confirm"))
    }

    @Test fun cameraThatDoesNotReportStateRecordsUnconfirmed() {
        connect(TestCameraSession(setOf(Capability.MOVIE_RECORD)))
        runBlocking { video.toggle()!!.join() }
        val st = await { it.recording }
        assertEquals(RecPhase.RECORDING, st.phase); assertTrue(!st.confirmed && !st.stateReported)
    }

    /** What the camera's session says counts at once: the state for the screens comes a moment later and must not be written over it. */
    @Test fun theStateIsRightAsSoonAsTheCommandEnds() {
        repeat(300) { n ->
            connect(TestCameraSession(setOf(Capability.MOVIE_RECORD)))
            await { it.phase == RecPhase.IDLE }
            runBlocking { video.start()!!.join() }
            assertEquals("start $n", RecPhase.RECORDING, video.state.value.phase)
            runBlocking { video.stop()!!.join() }
            assertEquals("stop $n", RecPhase.IDLE, video.state.value.phase)
        }
    }

    private fun recordingSession(start: Long = 5000L) = TestCameraSession(setOf(Capability.MOVIE_RECORD)).apply {
        status.update { it.copy(recording = true, recordingConfirmed = true, recordingStateReported = true, recordingSinceMillis = start) }
    }

    private fun loseConnection() {
        session.value = null; link.value = LinkState.Reconnecting(ConnectionKind.USB_PTP_REMOTE, 1, "USB read failed")
    }

    @Test fun connectionLossWhileRecordingKeepsTheRecordingAndResumes() {
        connect(recordingSession(start = 5000L))
        await { it.phase == RecPhase.RECORDING }
        loseConnection()
        val lost = await { it.phase == RecPhase.CONNECTION_LOST }
        assertTrue(lost.recording); assertEquals(5000L, lost.startedAtMillis)
        assertTrue(lost.issue!!.contains("keeps recording"))
        // Same body reconnects and confirms it is still recording: duration continues from the original start.
        connect(recordingSession(start = 9999L))
        val back = await { it.phase == RecPhase.RECORDING }
        assertEquals(5000L, back.startedAtMillis)
    }

    @Test fun recordingThatEndedWhileDisconnectedIsReported() {
        connect(recordingSession()); await { it.phase == RecPhase.RECORDING }
        loseConnection(); await { it.phase == RecPhase.CONNECTION_LOST }
        connect(TestCameraSession(setOf(Capability.MOVIE_RECORD)).apply { status.update { it.copy(recordingConfirmed = true, recordingStateReported = true) } })
        val st = await { it.phase == RecPhase.IDLE }
        assertTrue(st.issue!!.contains("ended while SCAI was disconnected"))
    }

    @Test fun reconnectWithoutConfirmationIsUnconfirmed() {
        connect(recordingSession()); await { it.phase == RecPhase.RECORDING }
        loseConnection(); await { it.phase == RecPhase.CONNECTION_LOST }
        connect(TestCameraSession(setOf(Capability.MOVIE_RECORD)))
        val st = await { it.phase == RecPhase.UNCONFIRMED }
        assertTrue(st.recording && st.issue!!.contains("cannot tell"))
    }

    @Test fun reconnectOutcomeSurvivesRoutineStatusUpdates() = runBlocking {
        // "Can't tell": later status updates (battery, focus…) must not turn it into Standby.
        connect(recordingSession()); await { it.phase == RecPhase.RECORDING }
        loseConnection(); await { it.phase == RecPhase.CONNECTION_LOST }
        val unknown = TestCameraSession(setOf(Capability.MOVIE_RECORD))
        connect(unknown); await { it.phase == RecPhase.UNCONFIRMED }
        repeat(5) { n -> unknown.status.update { it.copy(batteryPercent = 50 + n) }; delay(50) }
        assertEquals(RecPhase.UNCONFIRMED, video.state.value.phase)
        assertTrue(video.state.value.recording)
        // The camera later confirms it is idle: resolved.
        unknown.status.update { it.copy(recordingConfirmed = true, recordingStateReported = true) }
        await { it.phase == RecPhase.IDLE && it.issue == null }

        // "Ended while disconnected" stays visible across updates until the user acts.
        unknown.status.update { it.copy(recording = true, recordingConfirmed = true, recordingSinceMillis = 1L) }
        await { it.phase == RecPhase.RECORDING }
        loseConnection(); await { it.phase == RecPhase.CONNECTION_LOST }
        val idle = TestCameraSession(setOf(Capability.MOVIE_RECORD)).apply { status.update { it.copy(recordingConfirmed = true, recordingStateReported = true) } }
        connect(idle); await { it.issue?.contains("ended while") == true }
        repeat(5) { n -> idle.status.update { it.copy(batteryPercent = 40 + n) }; delay(50) }
        assertTrue(video.state.value.issue!!.contains("ended while"))
        video.start()!!.join()
        assertTrue(video.state.value.issue?.contains("ended while") != true)
    }
}

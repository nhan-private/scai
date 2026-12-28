package app.scai.domain

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import app.scai.core.camera.CameraSession
import app.scai.core.camera.Capability
import app.scai.core.connection.LinkState
import app.scai.core.error.ErrorReporter
import app.scai.settings.SettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Burst press/release must reach the camera in order, or the shutter stays held. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class BurstOrderingTest {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    @After fun tearDown() = scope.cancel()

    private fun setup(cam: TestCameraSession): ShootingController {
        val link = MutableStateFlow<LinkState>(LinkState.Connected(cam))
        val session = MutableStateFlow<CameraSession?>(cam)
        val store = CameraStateStore(link, session, scope)
        runBlocking { withTimeout(2000) { store.state.first { it.session === cam } } }
        return ShootingController(store, SettingsRepository(ApplicationProvider.getApplicationContext<Application>()), ErrorReporter(), scope)
    }

    @Test fun aQuickReleaseNeverOvertakesThePress() {
        repeat(20) { i ->
            val cam = TestCameraSession(setOf(Capability.STILL_CAPTURE, Capability.CONTINUOUS_SHOOTING)).apply { continuousDelayMs = 40 }
            val shooting = setup(cam)
            shooting.continuous(true)
            val release = shooting.continuous(false) // finger lifted while the press is still in flight
            runBlocking { release.join() }
            assertEquals("iteration $i", listOf("burst press", "burst pressed", "burst release"), cam.calls.toList())
            assertFalse(shooting.bursting.value)
        }
    }

    @Test fun aConnectionThatEndsDuringThePressLeavesNothingHeld() {
        fun cam() = TestCameraSession(setOf(Capability.STILL_CAPTURE, Capability.CONTINUOUS_SHOOTING)).apply { continuousDelayMs = 60 }
        val first = cam(); val second = cam(); val session = MutableStateFlow<CameraSession?>(first)
        val shooting = ShootingController(CameraStateStore(MutableStateFlow<LinkState>(LinkState.Connected(first)), session, scope),
            SettingsRepository(ApplicationProvider.getApplicationContext<Application>()), ErrorReporter(), scope)
        val press = shooting.continuous(true)
        Thread.sleep(20); session.value = null // unplugged while the camera is still taking the press
        runBlocking { press.join() }
        assertFalse(shooting.bursting.value)
        session.value = second
        runBlocking { shooting.continuous(true).join() }
        assertEquals("burst pressed", second.calls.last())
        assertTrue(shooting.bursting.value)
    }

    @Test fun releaseIsSentEvenIfTheCameraStoppedReportingBurst() {
        val cam = TestCameraSession(setOf(Capability.STILL_CAPTURE, Capability.CONTINUOUS_SHOOTING))
        val shooting = setup(cam)
        runBlocking { shooting.continuous(true).join() }
        cam.capabilities.value = setOf(Capability.STILL_CAPTURE) // drive mode changed on the body
        runBlocking { shooting.continuous(false).join() }
        assertEquals("burst release", cam.calls.last())
    }

    /** Autofocus held by the user, on a camera that stops reporting the function while it focuses. */
    @Test fun autofocusIsReleasedInOrderAndAlsoWhenTheCameraStoppedReportingIt() {
        val cam = TestCameraSession(setOf(Capability.HALF_PRESS))
        val shooting = setup(cam)
        shooting.halfPress(true)
        cam.capabilities.value = emptySet()
        runBlocking { shooting.halfPress(false).join() }
        assertEquals(listOf("half true", "half false"), cam.calls.toList())
        runBlocking { shooting.halfPress(false).join() } // nothing is held any more
        assertEquals(2, cam.calls.size)
    }
}

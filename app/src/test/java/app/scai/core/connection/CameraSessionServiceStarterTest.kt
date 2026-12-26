package app.scai.core.connection

import android.app.Service
import android.content.ComponentName
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import app.scai.core.transfer.CameraSessionService
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * After startForegroundService() Android gives the app 10 seconds (30 from Android 14 on) to show the notification and closes it otherwise.
 * A phone that is still drawing SCAI's first screen can miss that, so the time limit must not apply while SCAI is on the screen.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class CameraSessionServiceStarterTest {
    /** Records how the service was asked for; [refuse] names the ways Android refuses. */
    private class Phone(base: Context, private val refuse: Set<String> = emptySet()) : ContextWrapper(base) {
        val asked = mutableListOf<String>()
        private fun ask(how: String, intent: Intent?): ComponentName? {
            asked += how
            assertEquals(CameraSessionService::class.java.name, intent?.component?.className)
            check(how !in refuse) { "Not allowed to start service: app is in background" }
            return intent?.component
        }
        override fun startService(service: Intent?) = ask("plain", service)
        override fun startForegroundService(service: Intent?) = ask("with a time limit", service)
    }

    private val app: Context get() = RuntimeEnvironment.getApplication()

    @Test fun onTheScreenThereIsNoTimeLimit() {
        val phone = Phone(app)
        CameraSessionServiceStarter.start(phone)
        assertEquals(listOf("plain"), phone.asked)
    }

    /** Up to Android 11 this second way works from the background. */
    @Test fun inTheBackgroundTheOtherWayIsTried() {
        val phone = Phone(app, setOf("plain"))
        CameraSessionServiceStarter.start(phone)
        assertEquals(listOf("plain", "with a time limit"), phone.asked)
    }

    /** From Android 12 on both are refused in the background; the connection must go on without the service. */
    @Test fun aRefusalDoesNotReachTheConnection() {
        val phone = Phone(app, setOf("plain", "with a time limit"))
        CameraSessionServiceStarter.start(phone)
        assertEquals(listOf("plain", "with a time limit"), phone.asked)
    }

    /** Without a camera and without files on their way the service ends, and it ends the start it knows of, not one that came in between. */
    @Test fun theServiceEndsTheStartItHasSeen() {
        val controller = Robolectric.buildService(CameraSessionService::class.java, Intent()).create().startCommand(0, 7)
        val service: Service = controller.get()
        val until = System.currentTimeMillis() + 8000
        while (!shadowOf(service).isStoppedBySelf && System.currentTimeMillis() < until) {
            Thread.sleep(20); shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofMillis(200))
        }
        assertTrue("the service is still running", shadowOf(service).isStoppedBySelf)
        assertEquals(7, shadowOf(service).stopSelfResultId)
        controller.destroy()
    }
}

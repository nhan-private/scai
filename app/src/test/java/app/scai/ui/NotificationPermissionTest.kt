package app.scai.ui

import android.Manifest
import android.app.NotificationManager
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import app.scai.MainActivity
import app.scai.ScaiApplication
import app.scai.core.transfer.CameraSessionService
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Android's question about notifications comes when there is something to tell: once a camera is connected, not over the first screen. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class NotificationPermissionTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private val graph get() = (compose.activity.application as ScaiApplication).graph
    private val asked get() = shadowOf(compose.activity).lastRequestedPermission?.requestedPermissions?.toList().orEmpty()

    private fun waitFor(what: String, ms: Long = 8000, cond: () -> Boolean) {
        val end = System.currentTimeMillis() + ms
        while (System.currentTimeMillis() < end) { if (cond()) return; Thread.sleep(50); compose.waitForIdle() }
        assertTrue("timed out: $what", cond())
    }

    @Test fun askedWhenACameraIsConnectedAndNotBefore() {
        compose.waitForIdle(); Thread.sleep(500); compose.waitForIdle()
        assertEquals("asked over the first screen", emptyList<String>(), asked)
        compose.runOnIdle { graph.connection.attachForTest(ScriptedCamera.session()) }
        waitFor("the question") { asked == listOf(Manifest.permission.POST_NOTIFICATIONS) }
    }

    /** Android drops what was sent before the user said yes; the connected camera must then show up without a new connection. */
    @Test fun theConnectedCameraIsShownAfterAYes() {
        compose.runOnIdle { graph.connection.attachForTest(ScriptedCamera.session()) }
        val service = Robolectric.buildService(CameraSessionService::class.java).create()
        val notifications = compose.activity.getSystemService(NotificationManager::class.java)
        waitFor("the camera's notification") { shadowOf(notifications).size() == 1 }
        notifications.cancelAll()
        assertEquals(0, shadowOf(notifications).size())
        CameraSessionService.showAgain()
        waitFor("the notification again") { shadowOf(notifications).size() == 1 }
        service.destroy()
    }
}

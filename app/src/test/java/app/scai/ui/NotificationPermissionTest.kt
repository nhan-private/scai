package app.scai.ui

import android.Manifest
import android.app.Notification
import android.app.NotificationManager
import android.os.Looper
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import app.scai.MainActivity
import app.scai.ScaiApplication
import app.scai.core.camera.CameraIdentity
import app.scai.core.camera.IncomingFile
import app.scai.core.camera.MediaKind
import app.scai.core.camera.TransferOrigin
import app.scai.core.sony.SimulatedSonyCamera
import app.scai.core.transfer.CameraSessionService
import app.scai.core.transfer.TransferState
import app.scai.domain.FrameSaving
import app.scai.domain.FramesController
import app.scai.forgetFileProviderPaths
import app.scai.settings.StorageDestination
import kotlinx.coroutines.flow.MutableStateFlow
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
import java.time.Duration

/** Android's question about notifications comes when there is something to tell: once a camera is connected or a framed video is being saved, not over the first screen. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class NotificationPermissionTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private val graph get() = (compose.activity.application as ScaiApplication).graph
    private val asked get() = shadowOf(compose.activity).lastRequestedPermission?.requestedPermissions?.toList().orEmpty()

    private fun waitFor(what: String, ms: Long = 8000, cond: () -> Boolean) {
        val end = System.currentTimeMillis() + ms
        while (System.currentTimeMillis() < end) { if (cond()) return; Thread.sleep(50); shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(50)); compose.waitForIdle() }
        assertTrue("timed out: $what; the notification says ${shadowOf(compose.activity.getSystemService(NotificationManager::class.java)).allNotifications.map { it.extras.getCharSequence(Notification.EXTRA_TEXT) }}", cond())
    }

    @Test fun askedWhenACameraIsConnectedAndNotBefore() {
        compose.waitForIdle(); Thread.sleep(500); compose.waitForIdle()
        assertEquals("asked over the first screen", emptyList<String>(), asked)
        compose.runOnIdle { graph.connection.attachForTest(ScriptedCamera.session()) }
        waitFor("the question") { asked == listOf(Manifest.permission.POST_NOTIFICATIONS) }
    }

    /** Frames need no camera: without the question, someone who only frames videos would never be told that one is finished. A photo is saved at once and asks nothing. */
    @Test fun askedWhenAFramedVideoIsBeingSaved() {
        @Suppress("UNCHECKED_CAST") val saving = FramesController::class.java.getDeclaredField("_saving").apply { isAccessible = true }.get(graph.frames) as MutableStateFlow<FrameSaving>
        compose.waitForIdle()
        saving.value = FrameSaving.Working(0, 1); compose.waitForIdle(); Thread.sleep(300); shadowOf(Looper.getMainLooper()).idle(); compose.waitForIdle()
        assertEquals("asked for a photo", emptyList<String>(), asked)
        saving.value = FrameSaving.Working(0, 1, part = .02f)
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

    /** A file arrives in many small steps, faster than Android accepts notifications. What stays at the end is "saved", not a half-full bar. */
    @Test fun afterManyFastStepsTheLastStateIsShown() {
        forgetFileProviderPaths()
        graph.settings.updateTransfer { it.copy(destination = StorageDestination.SCAI_PRIVATE) }
        compose.runOnIdle { graph.connection.attachForTest(ScriptedCamera.session()) }
        val service = Robolectric.buildService(CameraSessionService::class.java).create()
        val notifications = compose.activity.getSystemService(NotificationManager::class.java)
        fun extras() = shadowOf(notifications).allNotifications.singleOrNull()?.extras
        fun text() = extras()?.getCharSequence(Notification.EXTRA_TEXT)?.toString()
        waitFor("the camera's notification") { text() == "Files saved: 0" }
        val photo = SimulatedSonyCamera.fakeJpeg(400_000)
        val h = graph.transfers.open(IncomingFile("DSC09001.JPG", photo.size.toLong(), MediaKind.PHOTO, TransferOrigin.REMOTE_CAPTURE, CameraIdentity("Sony", "ILME-FX30", "1", "S1"), "ptp:9001"))
        photo.asList().chunked(20_000).forEach { h.output.write(it.toByteArray()); Thread.sleep(20); shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(20)) }
        h.complete(photo.size.toLong())
        assertEquals("the photo itself", TransferState.SAVED, graph.transfers.items.value.first { it.name == "DSC09001.JPG" }.let { assertEquals("", it.error.orEmpty()); it.state })
        waitFor("the saved photo in the notification") { text() == "Files saved: 1" }
        assertEquals("no progress bar is left", 0, extras()!!.getInt(Notification.EXTRA_PROGRESS_MAX))
        service.destroy()
    }
}

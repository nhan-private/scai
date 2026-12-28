package app.scai.core.transfer

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import app.scai.core.camera.CameraIdentity
import app.scai.core.camera.IncomingFile
import app.scai.core.camera.MediaKind
import app.scai.core.camera.TransferOrigin
import app.scai.settings.SettingsRepository
import app.scai.settings.StorageDestination
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Every transfer state change reaches the UI immediately (no throttled, lost final states). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class TransferStatePublishingTest {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    @After fun tearDown() = scope.cancel()

    @Test fun skippedFilesInQuickSuccessionAreAllPublished() {
        val ctx = ApplicationProvider.getApplicationContext<Application>()
        val settings = SettingsRepository(ctx).apply { updateTransfer { it.copy(autoTransfer = false, destination = StorageDestination.SCAI_PRIVATE) } }
        val tm = TransferManager(settings, TransferDatabase(ctx), MediaWriter(ctx), scope)
        val cam = CameraIdentity("Sony", "X", "", "S")
        Thread.sleep(300) // history load done
        repeat(20) { i ->
            val h = tm.open(IncomingFile("DSC%05d.JPG".format(i), 10, MediaKind.PHOTO, TransferOrigin.REMOTE_CAPTURE, cam, "p$i"))
            h.complete(0)
        }
        // Read right away: no later event is needed to publish the last state.
        assertEquals(20, tm.items.value.count { it.state == TransferState.SKIPPED && it.sourceId.startsWith("p") })
    }

    /** Phase 13 (Phase 08 option B): the monitor's "live view paused" note follows a camera photo download. */
    @Test fun cameraPhotoDownloadIsPublishedWhileReceiving() {
        val ctx = ApplicationProvider.getApplicationContext<Application>()
        val settings = SettingsRepository(ctx).apply { updateTransfer { it.copy(autoTransfer = true, destination = StorageDestination.SCAI_PRIVATE) } }
        val tm = TransferManager(settings, TransferDatabase(ctx), MediaWriter(ctx), scope)
        val cam = CameraIdentity("Sony", "X", "", "S")
        Thread.sleep(300)
        assertEquals(false, tm.summary.value.cameraPhotoDownloading)
        val h = tm.open(IncomingFile("DSC09001.JPG", 4096, MediaKind.PHOTO, TransferOrigin.REMOTE_CAPTURE, cam, "dl1"))
        assertEquals(true, tm.summary.value.cameraPhotoDownloading)
        h.fail("link lost")
        assertEquals(false, tm.summary.value.cameraPhotoDownloading)
    }
}

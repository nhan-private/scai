package app.scai.core.uvc

import android.app.Application
import android.graphics.ImageFormat
import android.graphics.SurfaceTexture
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraDevice
import android.hardware.camera2.CameraManager
import android.os.Looper
import android.util.Size
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowCameraCharacteristics
import org.robolectric.shadows.ShadowCameraManager
import org.robolectric.shadows.StreamConfigurationMapBuilder

/** A video device can be unplugged, and its page left, at any moment of its start. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class ExternalVideoSourceTest {
    private val context = ApplicationProvider.getApplicationContext<Application>()
    private val manager = context.getSystemService(CameraManager::class.java)
    private val source = ExternalVideoSource(context)

    private fun plugIn(id: String) {
        val c = ShadowCameraCharacteristics.newCameraCharacteristics()
        shadowOf(c).set(CameraCharacteristics.LENS_FACING, CameraCharacteristics.LENS_FACING_EXTERNAL)
        shadowOf(c).set(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP,
            StreamConfigurationMapBuilder.newBuilder().addOutputSize(Size(1920, 1080)).addOutputSize(ImageFormat.YUV_420_888, Size(640, 360)).build())
        shadowOf(manager).addCamera(id, c)
    }
    private fun settle() = shadowOf(Looper.getMainLooper()).idle()
    @Suppress("UNCHECKED_CAST")
    private fun devices() = ShadowCameraManager::class.java.getDeclaredField("createdCameras").apply { isAccessible = true }.get(null) as Set<CameraDevice>

    @Test fun aDeviceStartsAndStops() {
        plugIn("7"); source.refresh()
        assertEquals("USB video device 7", source.sources.value.single().label)
        source.open("7", SurfaceTexture(0), 640) {}
        settle()
        assertEquals("7", source.state.value.activeId); assertEquals(Size(640, 360), source.state.value.analysisSize); assertNull(source.state.value.error)
        source.close()
        assertNull(source.state.value.activeId)
    }

    @Test fun leavingBeforeTheDeviceIsReadyClosesIt() {
        plugIn("7")
        source.open("7", SurfaceTexture(0), 640) {}
        source.close(); settle()
        assertEquals(VideoSourceState(), source.state.value)
        val d = devices().single()
        assertThrows("the device is closed", IllegalStateException::class.java) { d.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW) }
    }

    @Test fun aDeviceThatIsGoneIsSaid() {
        source.open("7", SurfaceTexture(0), 640) {}
        settle()
        assertNotNull(source.state.value.error); assertNull(source.state.value.activeId)
    }

    @Test fun unpluggedWhileItRuns() {
        plugIn("7"); source.open("7", SurfaceTexture(0), 640) {}; settle()
        shadowOf(manager).triggerDisconnect(); settle()
        assertTrue(source.state.value.disconnected); assertEquals("The video device disconnected.", source.state.value.error)
    }
}

package app.scai.core.connection

import android.content.Intent
import android.hardware.usb.UsbConfiguration
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbEndpoint
import android.hardware.usb.UsbInterface
import android.hardware.usb.UsbManager
import android.os.Looper
import android.os.Parcelable
import androidx.test.core.app.ApplicationProvider
import app.scai.MainActivity
import app.scai.ScaiApplication
import app.scai.core.log.ScaiLog
import app.scai.core.ptp.UsbPtpTransport
import java.lang.reflect.Proxy
import java.time.Duration
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowSystemClock

/**
 * A camera on the USB cable, up to Android's question whether SCAI may use it. The devices are objects of Android's own classes
 * with nothing behind them. What follows is checked in UsbPtpTransportTest, and on an emulator with a virtual USB port.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class CableCameraTest {
    private val app: ScaiApplication = ApplicationProvider.getApplicationContext()
    private val conn = app.graph.connection
    private val usb = shadowOf(app.getSystemService(UsbManager::class.java))
    private val fx30 = device()

    @Before fun start() = ScaiLog.clear()

    /** The first time, with SCAI closed: Android shows only a quiet notification, and SCAI is opened by hand afterwards. */
    @Test fun aCameraAlreadyOnTheCableIsAskedForWhenScaiIsOpened() {
        usb.addOrUpdateUsbDevice(fx30, false)
        Robolectric.buildActivity(MainActivity::class.java, Intent(Intent.ACTION_MAIN)).setup().use {
            assertEquals(1, questions())
        }
    }

    @Test fun anAllowedCameraAlreadyOnTheCableIsConnected() {
        usb.addOrUpdateUsbDevice(fx30, true)
        conn.onOpened()
        val end = System.nanoTime() + 5_000_000_000
        while (conn.state.value == LinkState.Idle && System.nanoTime() < end) Thread.sleep(10)
        assertTrue("${conn.state.value}", conn.state.value is LinkState.Connecting || conn.state.value is LinkState.Failed)
        assertEquals("no question when the answer is known", 0, questions())
    }

    @Test fun scaiGoesOnByItselfOnlyOncePerRun() {
        usb.addOrUpdateUsbDevice(fx30, false)
        conn.onOpened()
        later()
        conn.onOpened()
        assertEquals(1, questions())
    }

    /** Two cameras, or one that is not set to remote shooting: that is for the user to choose. */
    @Test fun scaiDoesNotChooseBetweenCameras() {
        usb.addOrUpdateUsbDevice(fx30, false)
        usb.addOrUpdateUsbDevice(device("/dev/bus/usb/001/003", "ILCE-7M4"), false)
        conn.onOpened()
        assertEquals(0, questions())
        assertEquals(2, conn.usbCameras.value.size)
    }

    /** Opened by Android because of the cable. A page that is built anew, as in another language, must not connect once more. */
    @Test fun theCableThatOpenedScaiCountsOnce() {
        usb.addOrUpdateUsbDevice(fx30, false)
        val opened = Intent(UsbManager.ACTION_USB_DEVICE_ATTACHED).putExtra(UsbManager.EXTRA_DEVICE, fx30)
        Robolectric.buildActivity(MainActivity::class.java, opened).setup().use {
            assertEquals(1, questions())
            later()
            it.recreate()
            assertEquals(1, questions())
        }
    }

    /** Android also answers when its question is left with the Home button (seen on Android 12). Without an answer, *Allow* still works. */
    @Test fun oneQuestionAtATimeAndAnotherWheneverTheUserWantsIt() {
        usb.addOrUpdateUsbDevice(fx30, false)
        conn.onUsbAttached(fx30)
        conn.onUsbAttached(fx30)
        assertEquals("one plug-in, one question", 1, questions())
        later()
        conn.requestUsbPermission(fx30)
        assertEquals(2, questions())
    }

    @Test fun aRefusalIsExplainedAndCanBeTakenBackAtOnce() {
        usb.addOrUpdateUsbDevice(fx30, false)
        conn.onUsbAttached(fx30)
        answer(granted = false)
        assertEquals("USB access not allowed", (conn.state.value as LinkState.Failed).title)
        conn.requestUsbPermission(fx30)
        assertEquals(2, questions())
    }

    /** The question disappears with the cable, and Android then reports it as refused. */
    @Test fun aCableUnpluggedDuringTheQuestionIsNoRefusal() {
        usb.addOrUpdateUsbDevice(fx30, false)
        conn.onUsbAttached(fx30)
        usb.removeUsbDevice(fx30)
        answer(granted = false)
        assertEquals(LinkState.Idle, conn.state.value)
        assertTrue(conn.usbCameras.value.isEmpty())
    }

    private fun questions() = ScaiLog.entries.value.count { it.message.startsWith("Asking for access to ILME-FX30") }

    private fun later() = ShadowSystemClock.advanceBy(Duration.ofSeconds(5))

    private fun answer(granted: Boolean) {
        app.sendBroadcast(Intent("${app.packageName}.USB_PERMISSION").setPackage(app.packageName)
            .putExtra(UsbManager.EXTRA_DEVICE, fx30).putExtra(UsbManager.EXTRA_PERMISSION_GRANTED, granted))
        shadowOf(Looper.getMainLooper()).idle()
    }

    /** A camera as Android describes one in the USB mode Remote Shooting: a Still Image interface with its three endpoints. */
    private fun device(name: String = "/dev/bus/usb/001/002", model: String = "ILME-FX30"): UsbDevice {
        val ends = arrayOf<Parcelable>(make(UsbEndpoint::class.java, 0x81, 2, 512, 0), make(UsbEndpoint::class.java, 0x02, 2, 512, 0), make(UsbEndpoint::class.java, 0x83, 3, 8, 10))
        val image = make(UsbInterface::class.java, 0, 0, null, 6, 1, 1)
        UsbInterface::class.java.getMethod("setEndpoints", Array<Parcelable>::class.java).invoke(image, ends)
        val setup = make(UsbConfiguration::class.java, 1, null, 0xC0, 0)
        UsbConfiguration::class.java.getMethod("setInterfaces", Array<Parcelable>::class.java).invoke(setup, arrayOf<Parcelable>(image))
        val serial = Class.forName("android.hardware.usb.IUsbSerialReader")
        val reader = Proxy.newProxyInstance(serial.classLoader, arrayOf(serial)) { _, _, _ -> null }
        // 0x0FFF stands for a product number: the FX30's own is not known here, and SCAI does not look at it.
        return make(UsbDevice::class.java, name, UsbPtpTransport.SONY_VENDOR_ID, 0x0FFF, 0, 0, 0, "Sony", model, "1.00", arrayOf(setup), reader, false, false, false, false, false)
    }

    /** Android offers no public way to build these. */
    private fun <T> make(type: Class<T>, vararg values: Any?): T =
        type.cast(type.declaredConstructors.first { it.parameterCount == values.size }.apply { isAccessible = true }.newInstance(*values))!!
}

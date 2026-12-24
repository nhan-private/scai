package app.scai.core.connection

import app.scai.core.camera.ConnectionKind
import app.scai.core.camera.UnsupportedByCameraException
import app.scai.core.ptp.PtpException
import java.io.IOException
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.SocketTimeoutException

/** What a connection was made to (used for reconnection and duplicate detection). */
sealed interface ConnectionTarget {
    /** USB device path as reported by Android (e.g. /dev/bus/usb/001/002). */
    data class Usb(val deviceName: String) : ConnectionTarget
    data class Wifi(val host: String, val remoteApi: Boolean) : ConnectionTarget
}

/** How a Sony camera presents itself on USB, from its interface descriptors. */
enum class UsbCameraMode {
    /** Still-image (PTP) interface: "Remote Shooting" (PC Remote) or MTP; told apart after GetDeviceInfo. */
    PC_REMOTE_OR_MTP,
    /** UVC/UAC video class: "USB Streaming". */
    USB_STREAMING,
    /** Mass storage: "MassStorage(MSC)". */
    MASS_STORAGE,
    UNKNOWN,
}

/**
 * Connection rules as pure functions (no Android types), so they are unit-tested and reusable.
 * Camera menu names follow Sony's FX30 Help Guide (helpguide.sony.net/ilc/2220); older bodies
 * call "Remote Shooting" "PC Remote".
 */
object ConnectionPolicy {

    enum class Decision { CONNECT, ALREADY_CONNECTED, ALREADY_CONNECTING }

    /** Prevents duplicate connections to the same camera. Reconnect attempts are allowed. */
    fun onConnectRequest(state: LinkState, current: ConnectionTarget?, requested: ConnectionTarget): Decision = when {
        current != requested -> Decision.CONNECT
        state is LinkState.Connected -> Decision.ALREADY_CONNECTED
        state is LinkState.Connecting -> Decision.ALREADY_CONNECTING
        else -> Decision.CONNECT
    }

    /** Keeps the last 2 characters of a camera serial number for the diagnostics export ("••••42"). */
    fun redactSerial(serial: String?): String = serial?.trim()?.takeIf { it.isNotEmpty() }?.let { "••••" + it.takeLast(2) } ?: "?"

    const val MAX_RECONNECT_ATTEMPTS = 6

    /** Exponential backoff: 1, 2, 4, 8, 8, 8 s. */
    fun reconnectDelayMs(attempt: Int): Long = (1000L shl (attempt - 1).coerceIn(0, 3))

    /** Whether a lost session should be reconnected automatically. */
    fun shouldReconnect(userDisconnected: Boolean, target: ConnectionTarget?, usbDevicePresent: Boolean): Boolean = when {
        userDisconnected || target == null -> false
        target is ConnectionTarget.Usb -> usbDevicePresent // an unplugged cable is not retried; re-attach reconnects
        else -> true
    }

    fun modeLabel(mode: UsbCameraMode): String = when (mode) {
        UsbCameraMode.PC_REMOTE_OR_MTP -> "Remote Shooting (PC Remote) or MTP — detected on connect"
        UsbCameraMode.USB_STREAMING -> "USB Streaming (UVC) — use as a video source in Monitor"
        UsbCameraMode.MASS_STORAGE -> "MassStorage (MSC) — not usable by SCAI; choose Remote Shooting or MTP"
        UsbCameraMode.UNKNOWN -> "Unknown USB mode"
    }

    const val USB_MODE_HINT =
        "On the camera: MENU → Setup → USB → USB Connection Mode → \"Remote Shooting\" (called \"PC Remote\" on older bodies) " +
            "for control and direct transfer, or \"MTP\" to import from the card."

    const val WIFI_PTPIP_HINT =
        "On the camera: MENU → Network → Network Option → Access Authen. Settings → Access Authen. Off; " +
            "Cnct./Remote Sht. → Remote Shoot Function → Remote Shooting On, then Pairing (first time). " +
            "SCAI cannot use the authenticated (SSH) connection."

    data class Diagnosis(val title: String, val message: String)

    /** Turns a connection failure into a user-facing explanation with the camera setting to change. */
    fun diagnose(kind: ConnectionKind, t: Throwable): Diagnosis {
        val m = t.message.orEmpty()
        return when (kind) {
            ConnectionKind.USB_PTP_REMOTE, ConnectionKind.USB_MTP, ConnectionKind.USB_STREAMING -> when {
                m == USB_STREAMING_MARKER -> Diagnosis("Camera is in USB Streaming mode",
                    "Open Monitor and choose the external video source. For control, set USB Connection Mode to \"Remote Shooting\". " +
                        "(While streaming, the camera disables its network functions.)")
                m.contains("claim", true) -> Diagnosis("USB interface is busy",
                    "Another app (for example Files or a photo importer) is using the camera. Close it, unplug and reconnect the cable.")
                m.contains("permission", true) -> Diagnosis("USB access not allowed", "Tap \"Allow USB access\" and choose Allow.")
                m.contains("No PTP interface", true) -> Diagnosis("Camera is not in a supported USB mode", USB_MODE_HINT)
                t is UnsupportedByCameraException -> Diagnosis("Remote control not available", "${t.message} $USB_MODE_HINT")
                t is PtpException && m.contains("timed out", true) -> Diagnosis("Camera did not answer",
                    "Wake the camera (half-press its shutter), check the cable (data-capable USB-C, no hub), then try again.")
                else -> Diagnosis("Could not connect over USB", "${m.ifBlank { t.javaClass.simpleName }}. $USB_MODE_HINT")
            }
            ConnectionKind.WIFI_PTP_IP -> when {
                m.contains("rejected the PTP/IP", true) -> Diagnosis("Camera refused the connection", WIFI_PTPIP_HINT)
                t is ConnectException -> Diagnosis("Remote shooting is not active",
                    "Nothing is listening on the camera's remote port (15740). $WIFI_PTPIP_HINT")
                t is SocketTimeoutException || t is NoRouteToHostException -> Diagnosis("Camera not reachable",
                    "Make sure this phone is on the same Wi-Fi as the camera (its Wi-Fi Direct network or your access point).")
                t is IOException -> Diagnosis("Wi-Fi connection dropped", m.ifBlank { "The camera closed the connection." } + " $WIFI_PTPIP_HINT")
                else -> Diagnosis("Could not connect over Wi-Fi", "${m.ifBlank { t.javaClass.simpleName }}. $WIFI_PTPIP_HINT")
            }
            ConnectionKind.WIFI_REMOTE_API -> Diagnosis("Could not connect over Wi-Fi",
                "${m.ifBlank { t.javaClass.simpleName }}. The Camera Remote API is only offered by older bodies (about 2013–2018) in " +
                    "\"Ctrl w/ Smartphone\"; newer cameras such as the FX30 use Remote Shooting (PTP/IP).")
            ConnectionKind.BLUETOOTH -> Diagnosis("Bluetooth connection failed",
                "${m.ifBlank { t.javaClass.simpleName }}. On the camera: Network → Bluetooth → Bluetooth Function On, Bluetooth Rmt Ctrl On, then Pairing.")
        }
    }

    /** Marker used by the connection manager when a USB device only offers video (UVC). */
    const val USB_STREAMING_MARKER = "USB_STREAMING"
}

/** Runtime permissions each connection method needs, by Android API level. */
object ConnectionPermissions {
    const val FINE_LOCATION = "android.permission.ACCESS_FINE_LOCATION"
    const val COARSE_LOCATION = "android.permission.ACCESS_COARSE_LOCATION"
    const val NEARBY_WIFI = "android.permission.NEARBY_WIFI_DEVICES"
    const val BT_SCAN = "android.permission.BLUETOOTH_SCAN"
    const val BT_CONNECT = "android.permission.BLUETOOTH_CONNECT"

    /** USB needs no runtime permission (Android asks per device through UsbManager). */
    fun usb(sdk: Int): List<String> = emptyList()

    /**
     * Wi-Fi join/discovery and showing the network name. Android 13+ uses NEARBY_WIFI_DEVICES
     * (declared neverForLocation); Android 12 requires fine + coarse location together; 10–11 fine.
     */
    fun wifi(sdk: Int): List<String> = when {
        sdk >= 33 -> listOf(NEARBY_WIFI)
        sdk >= 31 -> listOf(FINE_LOCATION, COARSE_LOCATION)
        else -> listOf(FINE_LOCATION)
    }

    /** Bluetooth LE scanning and connecting. */
    fun bluetooth(sdk: Int): List<String> = when {
        sdk >= 31 -> listOf(BT_SCAN, BT_CONNECT)
        else -> listOf(FINE_LOCATION)
    }
}

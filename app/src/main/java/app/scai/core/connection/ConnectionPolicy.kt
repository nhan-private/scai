package app.scai.core.connection

import app.scai.core.camera.ConnectionKind
import app.scai.core.camera.UnsupportedByCameraException
import app.scai.core.ptp.PtpException
import java.io.EOFException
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

    /** After the attempts, the address of a lost Wi-Fi camera is tried this often and this many times (about ten minutes) while SCAI is on the screen. */
    const val LOOK_AGAIN_EVERY_MS = 10_000L
    const val LOOK_AGAIN_TIMES = 60

    /** Whether a lost session should be reconnected automatically. */
    fun shouldReconnect(userDisconnected: Boolean, target: ConnectionTarget?, usbDevicePresent: Boolean): Boolean = when {
        userDisconnected || target == null -> false
        target is ConnectionTarget.Usb -> usbDevicePresent // an unplugged cable is not retried; re-attach reconnects
        else -> true
    }

    fun modeLabel(mode: UsbCameraMode): String = when (mode) {
        UsbCameraMode.PC_REMOTE_OR_MTP -> "Remote Shooting (PC Remote) or MTP, known once connected"
        UsbCameraMode.USB_STREAMING -> "USB Streaming: open Live View and choose the video device"
        UsbCameraMode.MASS_STORAGE -> "Mass Storage: SCAI cannot use it. Choose Remote Shooting or MTP on the camera."
        UsbCameraMode.UNKNOWN -> "Unknown USB mode"
    }

    const val USB_MODE_HINT =
        "On the camera, open MENU → Setup → USB → USB Connection Mode. Choose Remote Shooting (PC Remote on older cameras) " +
            "to control it and save photos, or MTP to copy from the memory card."

    const val WIFI_PTPIP_HINT =
        "On the camera, open MENU → Network → Network Option → Access Authen. Settings and turn Access Authen. off. " +
            "Then open Cnct./Remote Sht. → Remote Shoot Function, turn on Remote Shooting and pair once."

    data class Diagnosis(val title: String, val message: String)

    /** Without Wi-Fi every address fails: the camera's settings are not to blame. */
    val NO_WIFI = Diagnosis("This phone is not on Wi-Fi",
        "Join the camera's own Wi-Fi (its name starts with DIRECT-), or put the phone and the camera on the same network.")

    /** By default a VPN takes every connection of every app (Android: VpnService.Builder.allowBypass), so also those meant for the camera. */
    val VPN = Diagnosis("The phone is using a VPN", "A VPN can keep SCAI from reaching the camera over Wi-Fi. Turn it off, then try again.")

    /** After the last attempt. As long as the phone is on no Wi-Fi network, that comes first, whatever the camera does. */
    fun lostOverWifi(reason: String, onWifi: Boolean): Diagnosis = if (!onWifi) NO_WIFI else Diagnosis("Connection lost",
        "$reason. SCAI tried to reconnect $MAX_RECONNECT_ATTEMPTS times and keeps looking for the camera while it is open. Check the camera, or press Try again.")

    /** The phone is on the camera's own network, but no camera answers there. */
    val NO_ANSWER = Diagnosis("The camera did not answer", WIFI_PTPIP_HINT)

    /**
     * A failed connection over Wi-Fi: the phone's side first. [vpn]: the connection had to go through a VPN, so that even
     * "refused" can come from there. Anything but an [IOException] means that a camera answered: then it is the camera's setting.
     */
    fun diagnoseWifi(kind: ConnectionKind, t: Throwable, onWifi: Boolean, vpn: Boolean): Diagnosis =
        if (t !is IOException) diagnose(kind, t) else if (!onWifi) NO_WIFI else if (vpn) VPN else diagnose(kind, t)

    /** Turns a connection failure into a user-facing explanation with the camera setting to change. */
    fun diagnose(kind: ConnectionKind, t: Throwable): Diagnosis {
        val m = t.message.orEmpty()
        return when (kind) {
            ConnectionKind.USB_PTP_REMOTE, ConnectionKind.USB_MTP, ConnectionKind.USB_STREAMING -> when {
                m == USB_STREAMING_MARKER -> Diagnosis("The camera is in USB Streaming mode",
                    "To see the picture, open Live View and choose the video device. " +
                        "To control the camera, set its USB Connection Mode to Remote Shooting.")
                m.contains("claim", true) -> Diagnosis("Another app is using the camera",
                    "Close that app, often Files or a photo app. Then unplug the cable and plug it in again.")
                m.contains("permission", true) -> Diagnosis("USB access not allowed", "Under “Cameras on USB-C”, choose Allow, then confirm when Android asks.")
                m.contains("No PTP interface", true) -> Diagnosis("The camera is in another USB mode", USB_MODE_HINT)
                t is UnsupportedByCameraException -> Diagnosis("The camera cannot be controlled yet", USB_MODE_HINT)
                t is PtpException && m.contains("timed out", true) -> Diagnosis("The camera did not answer",
                    "Half-press the shutter button to wake the camera. Use a cable that carries data, plugged straight into the phone, then try again.")
                else -> Diagnosis("Could not connect over USB", USB_MODE_HINT)
            }
            ConnectionKind.WIFI_PTP_IP -> when {
                // Hanging up before the first answer is a refusal too: the Wi-Fi itself has not failed.
                m.contains("rejected the PTP/IP", true) || t is EOFException || t is IOException && m.contains("reset", true) ->
                    Diagnosis("The camera refused the connection", WIFI_PTPIP_HINT)
                t is ConnectException -> Diagnosis("Remote shooting is off on the camera", WIFI_PTPIP_HINT)
                t is SocketTimeoutException || t is NoRouteToHostException -> Diagnosis("The camera cannot be reached",
                    "Check that the phone and the camera are on the same Wi-Fi network.")
                t is IOException -> Diagnosis("The Wi-Fi connection dropped", WIFI_PTPIP_HINT)
                else -> Diagnosis("Could not connect over Wi-Fi", WIFI_PTPIP_HINT)
            }
            ConnectionKind.WIFI_REMOTE_API -> Diagnosis("Could not connect over Wi-Fi",
                "This way of connecting only exists on older cameras (about 2013–2018), under Ctrl w/ Smartphone. " +
                    "Recent cameras such as the FX30 use Remote Shooting.")
            ConnectionKind.BLUETOOTH -> Diagnosis("Could not connect over Bluetooth",
                "On the camera, open MENU → Network → Bluetooth, turn on Bluetooth Function and Bluetooth Rmt Ctrl, then choose Pairing.")
        }
    }

    /** Marker used by the connection manager when a USB device only offers video (UVC). */
    const val USB_STREAMING_MARKER = "USB_STREAMING"
}

/** Runtime permissions each connection method needs, by Android API level. */
object ConnectionPermissions {
    const val FINE_LOCATION = "android.permission.ACCESS_FINE_LOCATION"
    const val NEARBY_WIFI = "android.permission.NEARBY_WIFI_DEVICES"
    const val BT_SCAN = "android.permission.BLUETOOTH_SCAN"
    const val BT_CONNECT = "android.permission.BLUETOOTH_CONNECT"

    /** USB needs no runtime permission (Android asks per device through UsbManager). */
    fun usb(sdk: Int): List<String> = emptyList()

    /**
     * Searching for a camera on the network and joining its Wi-Fi. None of Android's calls that SCAI makes for
     * this needs the location permission (it does not scan for access points itself), so Android 10 to 12 ask for
     * nothing; the name of the current network is then not shown. Android 13+ asks for "nearby devices"
     * (declared neverForLocation), the group that also guards access to the local network.
     */
    fun wifi(sdk: Int): List<String> = if (sdk >= 33) listOf(NEARBY_WIFI) else emptyList()

    /** Bluetooth LE scanning and connecting. Android 10 and 11 tie scanning to the location permission. */
    fun bluetooth(sdk: Int): List<String> = when {
        sdk >= 31 -> listOf(BT_SCAN, BT_CONNECT)
        else -> listOf(FINE_LOCATION)
    }
}

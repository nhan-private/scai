package app.scai.core.compat

import app.scai.core.camera.ConnectionKind
import app.scai.core.camera.LiveViewMethod
import app.scai.core.camera.ProtocolFamily

/**
 * Static description of each camera adapter (Phase 05, architecture §D): what it connects over,
 * which cameras it targets, the commands it actually sends, how it gets live view, what it cannot
 * do and how it reports errors.
 *
 * The command lists mirror the code; `AdapterDescriptorTest` checks them against the protocol
 * constants. Nothing here enables a feature: capabilities still come from the connected camera.
 */
data class AdapterCommand(val code: String, val name: String, val use: String)

data class AdapterDescriptor(
    val id: String,
    /** Implementation class (for diagnostics and the module status report). */
    val implementation: String,
    val family: ProtocolFamily,
    val connections: Set<ConnectionKind>,
    /** Model scope by registry generation; selection is by what the camera reports, not by this list. */
    val generations: Set<Generation>,
    val selection: String,
    val commands: List<AdapterCommand>,
    val liveView: LiveViewMethod,
    val unsupported: List<String>,
    val errorHandling: String,
)

object AdapterDescriptors {
    private fun op(code: Int, name: String, use: String) = AdapterCommand("0x%04X".format(code), name, use)

    val SONY_PTP = AdapterDescriptor(
        id = "sony-ptp",
        implementation = "app.scai.core.sony.SonyPtpCamera",
        family = ProtocolFamily.SONY_PTP_SDIO,
        connections = setOf(ConnectionKind.USB_PTP_REMOTE, ConnectionKind.WIFI_PTP_IP),
        generations = setOf(Generation.REMOTE_API, Generation.PC_REMOTE, Generation.CREATORS),
        selection = "PTP GetDeviceInfo lists SonySdioConnect (0x9201)",
        commands = listOf(
            op(0x1001, "GetDeviceInfo", "identity, supported operations"),
            op(0x1002, "OpenSession", "session start"),
            op(0x1003, "CloseSession", "session end"),
            op(0x9201, "SonySdioConnect", "SDIO handshake phases 1–3"),
            op(0x9202, "SonyGetSdioExtDeviceInfo", "camera protocol level, property and control codes"),
            op(0x9209, "SonyGetAllDevicePropData", "property table (values, writable/enabled flags)"),
            op(0x9205, "SonySetControlDeviceA", "set property values"),
            op(0x9207, "SonySetControlDeviceB", "buttons: shutter, half-press, record, AF, MF drive"),
            op(0x1008, "GetObjectInfo", "captured file in handle 0xFFFFC001"),
            op(0x1009, "GetObject", "captured original (0xFFFFC001) and live-view JPEG (0xFFFFC002)"),
        ),
        liveView = LiveViewMethod.PTP_PULL,
        unsupported = listOf(
            "Movie transfer (PC Remote only delivers captured stills; use MTP mode)",
            "Card browsing",
            "Wi-Fi with Access Authentication on (Sony SSH handshake not implemented, decision D5)",
            "Lens data (0x9223 layout unknown, decision D10)",
        ),
        errorHandling = "PTP response codes mapped by ErrorMapper; DeviceBusy retried in the live-view loop; transport loss ends the session and ConnectionManager reconnects",
    )

    val PTP_CARD = AdapterDescriptor(
        id = "ptp-card",
        implementation = "app.scai.core.sony.PtpCardSession",
        family = ProtocolFamily.PTP_MTP,
        connections = setOf(ConnectionKind.USB_MTP),
        generations = Generation.entries.toSet(),
        selection = "PTP device that does not list SonySdioConnect (camera in MTP USB mode, or a non-Sony PTP device)",
        commands = listOf(
            op(0x1001, "GetDeviceInfo", "identity"),
            op(0x1002, "OpenSession", "session start"),
            op(0x1003, "CloseSession", "session end"),
            op(0x1004, "GetStorageIDs", "cards"),
            op(0x1005, "GetStorageInfo", "free space"),
            op(0x1007, "GetObjectHandles", "file list"),
            op(0x1008, "GetObjectInfo", "file name, size, date"),
            op(0x1009, "GetObject", "file import"),
            op(0x100A, "GetThumb", "thumbnails"),
        ),
        liveView = LiveViewMethod.NONE,
        unsupported = listOf("Live view", "Shooting", "Camera settings"),
        errorHandling = "Transfer errors surface per file in TransferManager (verified size, failed state); session loss reported as a disconnect",
    )

    val REMOTE_API = AdapterDescriptor(
        id = "remote-api",
        implementation = "app.scai.core.remoteapi.RemoteApiCamera",
        family = ProtocolFamily.SONY_REMOTE_API,
        connections = setOf(ConnectionKind.WIFI_REMOTE_API),
        generations = setOf(Generation.REMOTE_API, Generation.PC_REMOTE),
        selection = "SSDP device description with a Sony ScalarWebAPI camera service",
        commands = listOf(
            AdapterCommand("camera", "getAvailableApiList", "capabilities"),
            AdapterCommand("camera", "startRecMode / stopRecMode", "shooting mode"),
            AdapterCommand("camera", "startLiveview / startLiveviewWithSize / stopLiveview", "live-view stream URL"),
            AdapterCommand("camera", "actTakePicture / awaitTakePicture", "capture + postview URL"),
            AdapterCommand("camera", "actHalfPressShutter / cancelHalfPressShutter", "half-press"),
            AdapterCommand("camera", "startMovieRec / stopMovieRec", "movie"),
            AdapterCommand("camera", "set*/getEvent", "settings and status"),
            AdapterCommand("camera", "setTouchAFPosition", "touch AF"),
            AdapterCommand("avContent", "getContentList / getSourceList", "card browsing"),
        ),
        liveView = LiveViewMethod.REMOTE_API_PUSH,
        unsupported = listOf("RAW transfer", "Movie transfer of XAVC S (often not offered)", "Absolute PC Remote properties"),
        errorHandling = "JSON-RPC errors raised as RemoteApiException (code + message) and mapped to ScaiError by ErrorMapper",
    )

    val UVC = AdapterDescriptor(
        id = "uvc",
        implementation = "app.scai.core.uvc.ExternalVideoSource",
        family = ProtocolFamily.UVC,
        connections = setOf(ConnectionKind.USB_STREAMING),
        generations = setOf(Generation.CREATORS),
        selection = "USB device exposes a video-class interface (camera in USB Streaming mode)",
        commands = emptyList(),
        liveView = LiveViewMethod.UVC_STREAM,
        unsupported = listOf(
            "Camera control during USB Streaming (Sony documents it as unavailable)",
            "Capture and file transfer",
            "Phones without Camera2 EXTERNAL support",
        ),
        errorHandling = "Camera2 open/configure errors shown as a message; not a CameraSession",
    )

    val BLE_REMOTE = AdapterDescriptor(
        id = "ble-remote",
        implementation = "app.scai.core.ble.SonyBleRemote",
        family = ProtocolFamily.SONY_BLE_REMOTE,
        connections = setOf(ConnectionKind.BLUETOOTH),
        generations = setOf(Generation.CREATORS, Generation.PC_REMOTE),
        selection = "BLE advertisement with Sony company id 0x012D",
        commands = listOf(
            AdapterCommand("FF01", "0x0106/0x0107", "half-press up/down"),
            AdapterCommand("FF01", "0x0108/0x0109", "shutter up/down"),
            AdapterCommand("FF01", "0x010E/0x010F", "record toggle"),
            AdapterCommand("FF01", "0x0114/0x0115", "AF-ON up/down"),
            AdapterCommand("FF01", "0x02 0x44–0x47", "focus drive"),
            AdapterCommand("FF01", "0x02 0x6A–0x6D", "zoom"),
        ),
        liveView = LiveViewMethod.NONE,
        unsupported = listOf("Live view", "Image transfer", "Camera settings"),
        errorHandling = "GATT write failures return false and are shown; codes are community-documented, not Sony-published [UNVERIFIED]",
    )

    val ALL: List<AdapterDescriptor> = listOf(SONY_PTP, PTP_CARD, REMOTE_API, UVC, BLE_REMOTE)

    fun forKind(kind: ConnectionKind): AdapterDescriptor = ALL.first { kind in it.connections }
}

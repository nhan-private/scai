package app.scai.core.camera

import app.scai.core.ptp.LinkSpeed

/**
 * Capability-based description of the connected camera (Phase 05, architecture M02).
 *
 * Everything here is derived from what the live session reports (operations, vendor codes,
 * property table, Remote API list). Nothing is granted from the model name. The registry
 * ([app.scai.core.compat.CompatibilityRegistry]) may only add *explanations* and verification
 * states on top; it never adds a capability.
 */

/** The four support states used everywhere (compatibility architecture §3). */
enum class Verification(val label: String) {
    /** Confirmed by a recorded hardware test on this model × connection × firmware. */
    FULL("Works"),
    /** Works with documented limits, confirmed on hardware or documented by Sony with limits. */
    PARTIAL("Partly works"),
    /** Documented by Sony as unavailable, or impossible with the protocol / Android. */
    UNSUPPORTED("Not supported"),
    /** Expected from documentation or protocol knowledge, never tested on hardware. */
    NOT_VERIFIED("Not tested yet"),
}

/** Protocol family of a session; one adapter per family, never per model. */
enum class ProtocolFamily(val label: String) {
    SONY_PTP_SDIO("Sony PTP (PC Remote / SDIO)"),
    PTP_MTP("PTP/MTP file access"),
    SONY_REMOTE_API("Sony Camera Remote API"),
    UVC("USB Video Class (USB Streaming)"),
    SONY_BLE_REMOTE("Sony Bluetooth LE remote");

    companion object {
        fun of(kind: ConnectionKind): ProtocolFamily = when (kind) {
            ConnectionKind.USB_PTP_REMOTE, ConnectionKind.WIFI_PTP_IP -> SONY_PTP_SDIO
            ConnectionKind.USB_MTP -> PTP_MTP
            ConnectionKind.WIFI_REMOTE_API -> SONY_REMOTE_API
            ConnectionKind.USB_STREAMING -> UVC
            ConnectionKind.BLUETOOTH -> SONY_BLE_REMOTE
        }
    }
}

/** How live-view frames reach SCAI for a protocol family. */
enum class LiveViewMethod(val label: String) {
    /** SCAI requests each JPEG (GetObject 0xFFFFC002). The camera decides the frame rate. */
    PTP_PULL("PTP request per frame"),
    /** The camera pushes a JPEG stream over HTTP (Remote API liveview URL). */
    REMOTE_API_PUSH("Remote API stream"),
    /** UVC video handled by the phone's camera stack (not a SCAI live-view source). */
    UVC_STREAM("USB video stream"),
    NONE("None");

    companion object {
        fun of(family: ProtocolFamily): LiveViewMethod = when (family) {
            ProtocolFamily.SONY_PTP_SDIO -> PTP_PULL
            ProtocolFamily.SONY_REMOTE_API -> REMOTE_API_PUSH
            ProtocolFamily.UVC -> UVC_STREAM
            ProtocolFamily.PTP_MTP, ProtocolFamily.SONY_BLE_REMOTE -> NONE
        }
    }
}

data class LiveViewCapabilities(
    /** The session reports [Capability.LIVE_VIEW]. This is an inference until frames arrive. */
    val reported: Boolean,
    val method: LiveViewMethod,
    /** Why the session reported (or did not report) live view. */
    val evidence: String?,
    /** The camera lists the live-view quality property (Sony 0xD26A) in its property table. */
    val qualityPropertyReported: Boolean,
    /** The camera lists the live-view status property (Sony 0xD221) in its property table. */
    val statusPropertyReported: Boolean,
) {
    /** Frame rate and size are never part of the profile: they are only known from measurement. */
    val rateKnown: Boolean get() = false
}

data class MediaCapabilities(
    val directTransferOriginal: Boolean,
    val directTransferPostviewOnly: Boolean,
    val movieTransfer: Boolean,
    val contentBrowse: Boolean,
    val contentTransfer: Boolean,
    val storageInfo: Boolean,
)

data class ControlCapabilities(
    val propertyControl: Boolean,
    /** Properties the camera reports as writable and currently enabled. */
    val writable: Set<PropId>,
    /** Properties the camera reports but does not allow SCAI to change (now). */
    val readOnly: Set<PropId>,
    val stillCapture: Boolean,
    val halfPress: Boolean,
    val continuousShooting: Boolean,
    val movieRecord: Boolean,
    val touchAf: Boolean,
    val manualFocusDrive: Boolean,
    val zoom: Boolean,
    val batteryInfo: Boolean,
)

/** Where lens data came from. */
enum class LensInfoSource { EXIF_OF_SAVED_FILE, CAMERA_PROPERTY }

/** Lens metadata, only ever filled from data the camera or a saved file actually reported. */
data class LensInfo(
    val name: String?,
    val focalLengthMm: Float?,
    val aperture: Float?,
    val source: LensInfoSource,
) {
    companion object {
        private const val PROP_LENS_NAME = "0xD07B"
        private const val PROP_FOCAL_LENGTH = "0xD214"

        /**
         * The lens on the camera as a body in Sony protocol 3.00 reports it: its name as text ("----" when there is none) and
         * the focal length in millionths of a millimetre (libgphoto2: camlibs/ptp2/cameras/sony-a7sm3.txt). Null in 2.00.
         */
        fun of(properties: List<CameraProp>, protocolLevel: Int?): LensInfo? {
            if ((protocolLevel ?: 0) < 300) return null
            val name = properties.firstOrNull { it.code == PROP_LENS_NAME }?.valueLabel?.trim()?.takeIf { n -> n.any { it.isLetterOrDigit() } } ?: return null
            val mm = properties.firstOrNull { it.code == PROP_FOCAL_LENGTH }?.currentKey?.toLongOrNull()?.takeIf { it in 1_000_000L..3_000_000_000L }?.let { it / 1_000_000f }
            return LensInfo(name, mm, null, LensInfoSource.CAMERA_PROPERTY)
        }
    }
}

data class CameraProfile(
    val identity: CameraIdentity,
    val connection: ConnectionKind,
    val family: ProtocolFamily,
    /** Protocol level the camera reported (Sony SDIO, e.g. 300); null when not reported. */
    val protocolLevel: Int?,
    val linkSpeed: LinkSpeed,
    val linkInfo: String?,
    val capabilities: Set<Capability>,
    val evidence: Map<Capability, String>,
    val controls: ControlCapabilities,
    val liveView: LiveViewCapabilities,
    val media: MediaCapabilities,
    /** Null: the session did not report a lens. */
    val lens: LensInfo?,
) {
    fun has(c: Capability) = c in capabilities

    /** Plain-text block for diagnostics exports. */
    fun describe(): String = buildString {
        appendLine("Camera: ${identity.manufacturer} ${identity.model}".trimEnd())
        if (identity.firmware.isNotBlank()) appendLine("Firmware: ${identity.firmware}")
        appendLine("Connection: ${connection.name} · ${family.label}" + (protocolLevel?.let { " · level ${it / 100.0}" } ?: ""))
        appendLine("Link: ${linkSpeed.label}" + (linkInfo?.takeIf { it.isNotBlank() && it != linkSpeed.label }?.let { " ($it)" } ?: ""))
        appendLine("Capabilities: " + capabilities.sortedBy { it.ordinal }.joinToString { it.name }.ifEmpty { "none reported" })
        appendLine("Live view: " + (if (liveView.reported) "reported via ${liveView.method.label}" else "not reported") +
            " · quality property " + (if (liveView.qualityPropertyReported) "listed" else "not listed") +
            " · status property " + (if (liveView.statusPropertyReported) "listed" else "not listed"))
        appendLine("Writable properties: ${controls.writable.size} · read-only: ${controls.readOnly.size}")
        appendLine("Lens: " + (lens?.let { listOfNotNull(it.name, it.focalLengthMm?.let { f -> "${f}mm" }, it.aperture?.let { a -> "f/$a" }).joinToString(" ") + " (${it.source})" } ?: "not reported"))
        append("Hardware verification: NOT VERIFIED")
    }
}

/** Pure builder: one place that turns a session's reports into a [CameraProfile]. */
object CameraProfiles {
    const val PROP_LIVE_VIEW_STATUS = "0xD221"
    const val PROP_LIVE_VIEW_QUALITY = "0xD26A"

    fun build(
        identity: CameraIdentity,
        connection: ConnectionKind,
        capabilities: Set<Capability>,
        evidence: Map<Capability, String>,
        properties: List<CameraProp>,
        linkSpeed: LinkSpeed,
        linkInfo: String?,
        protocolLevel: Int?,
    ): CameraProfile {
        val family = ProtocolFamily.of(connection)
        fun has(c: Capability) = c in capabilities
        val known = properties.filter { it.id != PropId.OTHER }
        val writable = known.filter { it.writable && it.enabled }.map { it.id }.toSet()
        val readOnly = known.map { it.id }.toSet() - writable
        val codes = properties.map { it.code.uppercase().replace("0X", "0x") }.toSet()
        return CameraProfile(
            identity = identity,
            connection = connection,
            family = family,
            protocolLevel = protocolLevel?.takeIf { it > 0 },
            linkSpeed = linkSpeed,
            linkInfo = linkInfo,
            capabilities = capabilities,
            evidence = evidence,
            controls = ControlCapabilities(
                propertyControl = has(Capability.PROPERTY_CONTROL),
                writable = writable,
                readOnly = readOnly,
                stillCapture = has(Capability.STILL_CAPTURE),
                halfPress = has(Capability.HALF_PRESS),
                continuousShooting = has(Capability.CONTINUOUS_SHOOTING),
                movieRecord = has(Capability.MOVIE_RECORD),
                touchAf = has(Capability.TOUCH_AF),
                manualFocusDrive = has(Capability.MANUAL_FOCUS_DRIVE),
                zoom = has(Capability.ZOOM),
                batteryInfo = has(Capability.BATTERY_INFO),
            ),
            liveView = LiveViewCapabilities(
                reported = has(Capability.LIVE_VIEW),
                method = if (has(Capability.LIVE_VIEW)) LiveViewMethod.of(family) else LiveViewMethod.NONE,
                evidence = evidence[Capability.LIVE_VIEW],
                qualityPropertyReported = PROP_LIVE_VIEW_QUALITY in codes,
                statusPropertyReported = PROP_LIVE_VIEW_STATUS in codes,
            ),
            media = MediaCapabilities(
                directTransferOriginal = has(Capability.DIRECT_TRANSFER_ORIGINAL),
                directTransferPostviewOnly = has(Capability.DIRECT_TRANSFER_POSTVIEW) && !has(Capability.DIRECT_TRANSFER_ORIGINAL),
                movieTransfer = has(Capability.MOVIE_TRANSFER),
                contentBrowse = has(Capability.CONTENT_BROWSE),
                contentTransfer = has(Capability.CONTENT_TRANSFER),
                storageInfo = has(Capability.STORAGE_INFO),
            ),
            lens = LensInfo.of(properties, protocolLevel),
        )
    }

    fun of(session: CameraSession, capabilities: Set<Capability>, properties: List<CameraProp>): CameraProfile = build(
        identity = session.identity,
        connection = session.kind,
        capabilities = capabilities,
        evidence = session.capabilityEvidence,
        properties = properties,
        linkSpeed = session.linkSpeed,
        linkInfo = session.linkInfo,
        protocolLevel = session.protocolLevel,
    )
}

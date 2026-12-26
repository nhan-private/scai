package app.scai.core.camera

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import java.io.OutputStream

enum class ConnectionKind {
    USB_PTP_REMOTE, USB_MTP, USB_STREAMING, WIFI_REMOTE_API, WIFI_PTP_IP, BLUETOOTH;

    val isUsb get() = this == USB_PTP_REMOTE || this == USB_MTP || this == USB_STREAMING
    val isWifi get() = this == WIFI_REMOTE_API || this == WIFI_PTP_IP
}

data class CameraIdentity(
    val manufacturer: String,
    val model: String,
    val firmware: String = "",
    val serial: String = "",
) {
    val displayName: String get() = model.ifBlank { "Sony camera" }
}

/** Functions a live session can actually perform (reported per session, never assumed). */
enum class Capability {
    LIVE_VIEW,
    STILL_CAPTURE,
    HALF_PRESS,
    /** Captured originals are delivered straight to the phone. */
    DIRECT_TRANSFER_ORIGINAL,
    /** Only a reduced postview is delivered (Remote API without "Original" postview). */
    DIRECT_TRANSFER_POSTVIEW,
    MOVIE_RECORD,
    /** Recorded movies can be pulled over this connection. */
    MOVIE_TRANSFER,
    PROPERTY_CONTROL,
    TOUCH_AF,
    MANUAL_FOCUS_DRIVE,
    CONTENT_BROWSE,
    CONTENT_TRANSFER,
    /** Files on the card can be deleted (the camera lists PTP DeleteObject on this connection). */
    CONTENT_DELETE,
    ZOOM,
    /**
     * The camera offers its focus magnifier: as keys (Sony 0xD2CB/0xD2CC), or as one value with ratio and position (0xD254,
     * bodies from 2020 on). The camera itself magnifies its live view; SCAI only asks it to.
     */
    FOCUS_MAGNIFY,
    /** The magnified area can be moved: with the remote arrow keys (0xD2CD–0xD2D0) or through the position in 0xD254. */
    FOCUS_MAGNIFY_MOVE,
    CONTINUOUS_SHOOTING,
    BATTERY_INFO,
    STORAGE_INFO,
}

/** Unified property identifiers so the UI can lay out common controls. */
enum class PropId {
    SHOOT_MODE, EXPOSURE_MODE, ISO, SHUTTER, APERTURE, EXPOSURE_COMP, EXPOSURE_INDEX, WHITE_BALANCE, COLOR_TEMP,
    WB_SHIFT_AB, WB_SHIFT_GM, METERING, FOCUS_MODE, FOCUS_AREA, AF_TRACKING, DRIVE_MODE, SELF_TIMER, IMAGE_QUALITY, IMAGE_SIZE,
    ASPECT_RATIO, MOVIE_FORMAT, MOVIE_QUALITY, PICTURE_PROFILE, CREATIVE_LOOK, SAVE_DESTINATION,
    POSTVIEW_SIZE, DRO, FLASH_MODE, ZOOM, CONTROL_PRIORITY, OTHER;

    val group: PropGroup
        get() = when (this) {
            EXPOSURE_MODE, ISO, SHUTTER, APERTURE, EXPOSURE_COMP, EXPOSURE_INDEX, METERING, DRO, FLASH_MODE -> PropGroup.EXPOSURE
            WHITE_BALANCE, COLOR_TEMP, WB_SHIFT_AB, WB_SHIFT_GM, PICTURE_PROFILE, CREATIVE_LOOK -> PropGroup.COLOR
            FOCUS_MODE, FOCUS_AREA, AF_TRACKING -> PropGroup.FOCUS
            SHOOT_MODE, DRIVE_MODE, SELF_TIMER -> PropGroup.SHOOTING
            IMAGE_QUALITY, IMAGE_SIZE, ASPECT_RATIO, MOVIE_FORMAT, MOVIE_QUALITY, SAVE_DESTINATION, POSTVIEW_SIZE -> PropGroup.FILE
            ZOOM, CONTROL_PRIORITY, OTHER -> PropGroup.ADVANCED
        }

    /** Whether the setting belongs to stills, movies, or both (exposure, colour, focus…). */
    val domain: ControlDomain
        get() = when (this) {
            IMAGE_QUALITY, IMAGE_SIZE, ASPECT_RATIO, DRIVE_MODE, SELF_TIMER, FLASH_MODE, DRO,
            SAVE_DESTINATION, POSTVIEW_SIZE -> ControlDomain.PHOTO
            MOVIE_FORMAT, MOVIE_QUALITY, PICTURE_PROFILE -> ControlDomain.VIDEO
            else -> ControlDomain.SHARED
        }
}

enum class ControlDomain { PHOTO, VIDEO, SHARED }

enum class PropGroup { EXPOSURE, COLOR, FOCUS, SHOOTING, FILE, ADVANCED }

/**
 * A value the camera offers. [tag] is a protocol-independent meaning set by the backend when the
 * value is known (e.g. [ValueTag.ISO_AUTO], [ValueTag.WB_COLOR_TEMP]); null when unknown. Tags
 * never add values: only what the camera reports is listed.
 */
data class PropOption(val key: String, val label: String, val tag: String? = null) {
    val isCode: Boolean get() = isCode(label)

    companion object {
        private val NUMBER = Regex("(Code )?0x[0-9A-F]+")
        /** The camera's own number, written that way because its name is not known. */
        fun isCode(label: String): Boolean = NUMBER.matches(label)
    }
}

/** Protocol-independent meanings of camera values (used for Auto toggles, Kelvin, groupings). */
object ValueTag {
    const val ISO_AUTO = "iso.auto"
    // Shooting modes: the kind (see [ModeKind]), then the exposure or the scene.
    const val EXPO_P = "expo.P"; const val EXPO_A = "expo.A"; const val EXPO_S = "expo.S"; const val EXPO_M = "expo.M"
    const val EXPO_AUTO = "expo.auto"
    const val EXPO_MOVIE_P = "expo.movie.P"; const val EXPO_MOVIE_A = "expo.movie.A"; const val EXPO_MOVIE_S = "expo.movie.S"
    const val EXPO_MOVIE_M = "expo.movie.M"
    const val EXPO_SQ_P = "expo.sq.P"; const val EXPO_SQ_A = "expo.sq.A"; const val EXPO_SQ_S = "expo.sq.S"
    const val EXPO_SQ_M = "expo.sq.M"
    fun isSqMode(tag: String?) = ModeKind.of(tag) == ModeKind.SQ
    /** P/A/S/M letter of a shooting mode, for photos or movies, or null. */
    fun exposureLetter(tag: String?): String? = tag?.substringAfterLast('.')?.takeIf { it in setOf("P", "A", "S", "M") }
    /** The camera chooses the whole exposure. */
    fun isAutoMode(tag: String?): Boolean = when (ModeKind.of(tag)) {
        ModeKind.AUTO, ModeKind.AUTO_PLUS, ModeKind.SCENE, ModeKind.PANORAMA -> true
        else -> ModeKind.detail(tag) == "auto"
    }
    const val FOCUS_MF = "focus.mf"; const val FOCUS_AFS = "focus.afs"; const val FOCUS_AFA = "focus.afa"
    const val FOCUS_AFC = "focus.afc"; const val FOCUS_DMF = "focus.dmf"
    const val WB_AUTO = "wb.auto"; const val WB_DAYLIGHT = "wb.daylight"; const val WB_SHADE = "wb.shade"
    const val WB_CLOUDY = "wb.cloudy"; const val WB_INCANDESCENT = "wb.incandescent"; const val WB_FLUORESCENT = "wb.fluorescent"
    const val WB_FLASH = "wb.flash"; const val WB_COLOR_TEMP = "wb.colortemp"; const val WB_CUSTOM = "wb.custom"
    const val WB_UNDERWATER = "wb.underwater"
    const val METER_MULTI = "meter.multi"; const val METER_CENTER = "meter.center"; const val METER_SPOT = "meter.spot"
    const val METER_ENTIRE = "meter.entire"; const val METER_HIGHLIGHT = "meter.highlight"; const val METER_AVERAGE = "meter.average"
    const val DRO_OFF = "dro.off"; const val DRO_AUTO = "dro.auto"; const val DRO_LEVEL = "dro.level" // + digit, e.g. dro.level3
    const val HDR = "dro.hdr"
    const val DRIVE_SINGLE = "drive.single"; const val DRIVE_CONTINUOUS = "drive.continuous"; const val DRIVE_SELF_TIMER = "drive.selftimer"
    const val DRIVE_BRACKET_EXPOSURE = "drive.bracket.exposure"; const val DRIVE_BRACKET_WB = "drive.bracket.wb"
    const val DRIVE_BRACKET_DRO = "drive.bracket.dro"
    /** Who decides the settings that have a dial or a switch on the camera. */
    const val PRIORITY_CAMERA = "priority.camera"; const val PRIORITY_PHONE = "priority.phone"
}

/**
 * A camera setting as reported by the camera. [key]s are opaque, session-specific values.
 * When [stepOnly] is true the camera only accepts relative +/- changes (older Sony bodies).
 */
data class CameraProp(
    val id: PropId,
    val code: String,
    val label: String,
    val valueLabel: String,
    val currentKey: String,
    val options: List<PropOption>,
    val writable: Boolean,
    val enabled: Boolean,
    val stepOnly: Boolean = false,
    val numericRange: IntRange? = null,
    /** Tag of the current value (see [ValueTag]); null when unknown. */
    val currentTag: String? = null,
    /** False for entries SCAI has no name for: shown with their number, and never changed. */
    val known: Boolean = true,
    /** Where "All settings" lists it. */
    val group: PropGroup = id.group,
    /** False when the camera takes a new value but does not say which, and [options] come from its help guide instead. */
    val listed: Boolean = true,
) {
    /** Says nothing to a person: it has no name, or it is a state whose number nobody has explained. */
    val unexplained: Boolean get() = !known || id == PropId.OTHER && !writable && options.isEmpty() && PropOption.isCode(valueLabel)
}

enum class FocusState { IDLE, FOCUSING, FOCUSED, FAILED }

data class CameraStatus(
    val batteryPercent: Int? = null,
    val remainingShots: Long? = null,
    val remainingRecordSeconds: Long? = null,
    val storageFreeBytes: Long? = null,
    val storageCapacityBytes: Long? = null,
    val recording: Boolean = false,
    /**
     * True only when [recording] was reported by the camera itself. False means SCAI inferred it
     * from a command it sent (the camera did not report its recording state over this protocol).
     */
    val recordingConfirmed: Boolean = false,
    val recordingSinceMillis: Long? = null,
    /** True when the camera reports a recording-state property on this connection. */
    val recordingStateReported: Boolean = false,
    /** Problem with the last recording command (e.g. not confirmed by the camera); null when fine. */
    val recordingIssue: String? = null,
    val focus: FocusState = FocusState.IDLE,
    val busy: Boolean = false,
    val cameraState: String? = null,
    /** Sony's remote protocols do not expose body temperature; kept for future protocols. */
    val temperatureLabel: String? = null,
    val liveViewWidth: Int = 0,
    val liveViewHeight: Int = 0,
    val liveViewFps: Float = 0f,
    val lastError: String? = null,
    /**
     * True when the latest attempt to read the camera's settings failed: the property values shown
     * are the last ones read and may no longer match the camera. Cleared by the next good read.
     */
    val propertiesStale: Boolean = false,
    /** Wall-clock time of the last successful settings read; null before the first one. */
    val propertiesReadAtMillis: Long? = null,
)

enum class MediaKind { PHOTO, RAW, VIDEO, OTHER;
    companion object {
        private val raw = setOf("arw", "srf", "sr2", "dng")
        private val photo = setOf("jpg", "jpeg", "hif", "heif", "heic", "png", "tif", "tiff")
        private val video = setOf("mp4", "mov", "mts", "m2ts", "avi", "mxf", "3gp")
        fun fromName(name: String): MediaKind {
            val ext = name.substringAfterLast('.', "").lowercase()
            return when (ext) {
                in raw -> RAW
                in photo -> PHOTO
                in video -> VIDEO
                else -> OTHER
            }
        }
    }
}

/** A file stored on the camera (or produced by it) that can be transferred. */
data class RemoteMediaItem(
    val id: String,
    val name: String,
    val size: Long,
    val dateMillis: Long?,
    val kind: MediaKind,
    val width: Int = 0,
    val height: Int = 0,
    val folder: String = "",
    val thumbnailAvailable: Boolean = true,
)

sealed interface SessionEvent {
    data class Disconnected(val reason: String) : SessionEvent
    data class Message(val text: String) : SessionEvent
    /** Shutter released; files (if any) will follow through the [CaptureReceiver]. */
    data object ShutterReleased : SessionEvent
    data class RecordingChanged(val recording: Boolean) : SessionEvent
    /** A new file appeared on the camera's card (MTP polling, Remote API content list). */
    data class NewRemoteMedia(val item: RemoteMediaItem) : SessionEvent
}

/** Origin of a captured/transferred file, recorded in transfer history. */
/** Focus-magnifier keys: [STEP] enters / steps the camera's magnification, [EXIT] leaves it, arrows move the area. */
enum class MagnifierAction { STEP, EXIT, UP, DOWN, LEFT, RIGHT }

enum class TransferOrigin { REMOTE_CAPTURE, CARD_IMPORT, AUTO_IMPORT, RECORDED_MOVIE }

/**
 * Destination for files produced by the camera. Implemented by the transfer manager, which
 * decides (by Auto Transfer settings) whether to keep the file and where to store it.
 */
interface CaptureReceiver {
    fun open(request: IncomingFile): IncomingHandle
}

data class IncomingFile(
    val name: String,
    val expectedSize: Long,
    val kind: MediaKind,
    val origin: TransferOrigin,
    val camera: CameraIdentity,
    val sourceId: String,
    /** True when the camera supplied a reduced postview instead of the original. */
    val reducedPostview: Boolean = false,
    /**
     * True when the camera keeps no copy of this file (e.g. Sony save destination "PC only").
     * Such a file must never be discarded by transfer filters: it would be lost.
     */
    val onlyCopy: Boolean = false,
    /** Link the file arrives over; Auto Transfer can be limited to USB or Wi-Fi. Null = unknown. */
    val connection: ConnectionKind? = null,
)

interface IncomingHandle {
    /** False when Auto Transfer filters this file out; data must still be drained from the camera. */
    val keep: Boolean
    val output: OutputStream
    fun progress(bytes: Long, total: Long)
    /** Called after the last byte; the manager verifies and publishes the file. */
    fun complete(bytesWritten: Long)
    fun fail(reason: String)
}

enum class FocusFrameKind { CONTRAST_AF, PHASE_AF, FACE, TRACKING, OTHER }

/** A focus/face/tracking frame reported by the camera, in normalised (0..1) frame coordinates. */
data class FocusFrame(
    val left: Float, val top: Float, val right: Float, val bottom: Float,
    val kind: FocusFrameKind,
    val focused: Boolean,
    val main: Boolean,
)

/**
 * One live view frame: JPEG bytes for PTP/Remote API backends, plus any focus frames the camera
 * reported with it (empty when the protocol provides none).
 */
class LiveFrame(
    val jpeg: ByteArray,
    val offset: Int,
    val length: Int,
    val timestampNanos: Long,
    val focusFrames: List<FocusFrame> = emptyList(),
    /**
     * Returns [jpeg] to its receive pool. Called once by the consumer after the bytes are decoded or
     * the frame is dropped; [jpeg] must not be read afterwards. Null for unpooled frames. A consumer
     * that never calls [release] is safe (the pool allocates a new buffer instead).
     */
    private val onRelease: (() -> Unit)? = null,
) {
    fun release() { onRelease?.invoke() }
}

interface CameraSession {
    val kind: ConnectionKind
    val identity: CameraIdentity
    val capabilities: StateFlow<Set<Capability>>
    /** Why each capability was granted or withheld (Diagnostics). Empty if the backend gives none. */
    val capabilityEvidence: Map<Capability, String> get() = emptyMap()
    val status: StateFlow<CameraStatus>
    val properties: StateFlow<List<CameraProp>>
    val events: SharedFlow<SessionEvent>

    /** Cold flow; collecting starts live view, cancelling stops it. */
    fun liveView(): Flow<LiveFrame>

    suspend fun setProperty(id: PropId, code: String, key: String)
    suspend fun stepProperty(id: PropId, code: String, delta: Int)
    suspend fun halfPress(pressed: Boolean)
    /** Releases the shutter. Files are delivered through the session's [CaptureReceiver]. */
    suspend fun capture()
    suspend fun startContinuous() {}
    suspend fun stopContinuous() {}
    suspend fun startRecording()
    suspend fun stopRecording()
    /** Touch AF at normalised coordinates (0..1) of the live view frame. */
    suspend fun touchFocus(x: Float, y: Float)
    /** Manual focus drive: negative = near, positive = far. Magnitude 1..7. */
    suspend fun driveFocus(step: Int)
    /** Presses one of the camera's focus-magnifier keys (only with [Capability.FOCUS_MAGNIFY]). */
    suspend fun focusMagnifier(action: MagnifierAction): Unit =
        throw UnsupportedByCameraException("The camera does not offer this on the current connection.")

    /** The user changed which files are saved, or where: the camera has to be told. Returns at once. */
    fun savingChanged() {}

    suspend fun listMedia(): List<RemoteMediaItem> = emptyList()
    suspend fun thumbnail(item: RemoteMediaItem): ByteArray? = null

    /**
     * Deletes [item] from the camera's card. Only for sessions reporting [Capability.CONTENT_DELETE];
     * returns normally only when the camera no longer lists the file.
     */
    suspend fun deleteMedia(item: RemoteMediaItem): Unit =
        throw UnsupportedByCameraException("The camera does not offer this on the current connection.")
    /** Streams a card file to [out]; returns bytes written. */
    suspend fun download(item: RemoteMediaItem, out: OutputStream, onProgress: (Long, Long) -> Unit): Long =
        throw UnsupportedOperationException("This connection cannot transfer files from the card")

    suspend fun close()

    /**
     * Protocol-level diagnostics for the support report (what the camera reported at connect,
     * link details, live-view measurements). Read-only; empty when the backend has none.
     */
    fun diagnostics(): String = ""

    /** Short link description (e.g. USB speed) for the Info card; null when unknown. */
    val linkInfo: String? get() = null

    /** Structured link class for the capability profile and diagnostics. */
    val linkSpeed: app.scai.core.ptp.LinkSpeed get() = when {
        kind == ConnectionKind.USB_STREAMING || kind.isUsb -> app.scai.core.ptp.LinkSpeed.USB_UNKNOWN
        kind.isWifi -> app.scai.core.ptp.LinkSpeed.WIFI
        kind == ConnectionKind.BLUETOOTH -> app.scai.core.ptp.LinkSpeed.BLUETOOTH
        else -> app.scai.core.ptp.LinkSpeed.UNKNOWN
    }

    /** Protocol level the camera reported at connect (Sony SDIO, e.g. 300); null when not reported. */
    val protocolLevel: Int? get() = null

    /** One-line live-view measurement summary for the Info card; null when not measured. */
    fun liveViewSummary(): String? = null

    /** Request-loop counters for telemetry; null when this backend does not measure its loop. */
    fun liveViewCounters(): app.scai.core.live.LiveViewCounters? = null
}

class UnsupportedByCameraException(message: String) : Exception(message)

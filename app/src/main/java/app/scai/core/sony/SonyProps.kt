package app.scai.core.sony

import app.scai.core.camera.PropId
import app.scai.core.camera.ValueTag
import app.scai.core.ptp.PtpPropDesc
import app.scai.core.ptp.PtpType
import app.scai.core.ptp.PtpValue
import java.util.Locale

/**
 * Sony PTP property codes. Sources: libgphoto2 (ptp.h / config.c) and Sony Camera Remote SDK
 * property names. Codes not listed here are still shown in the "All camera properties" list with
 * their raw values, so nothing the camera exposes is hidden, and nothing is invented.
 */
object SonyCode {
    const val CompressionSetting = 0x5004 // file format / JPEG quality
    const val WhiteBalance = 0x5005
    const val FNumber = 0x5007
    const val FocalLength = 0x5008
    const val FocusMode = 0x500A
    const val MeteringMode = 0x500B
    const val FlashMode = 0x500C
    const val ExposureProgram = 0x500E
    const val ExposureBias = 0x5010
    const val DriveMode = 0x5013

    const val DpcCompensation = 0xD200
    const val DRangeOptimize = 0xD201
    const val ImageSize = 0xD203
    const val ShutterSpeed = 0xD20D
    const val ColorTemp = 0xD20F
    const val CcFilter = 0xD210
    const val AspectRatio = 0xD211
    const val FocusFound = 0xD213
    const val ObjectInMemory = 0xD215
    const val ExposeIndex = 0xD216
    const val BatteryLevel = 0xD218
    const val PictureEffect = 0xD21B
    const val AbFilter = 0xD21C // WB shift amber–blue
    const val Iso = 0xD21E
    const val StillImageSaveDestination = 0xD222
    const val FocusArea = 0xD22C

    // Movie / status properties named in libgphoto2's ptp.h (value meanings are not documented).
    const val IrisModeSetting = 0xD001
    const val FocusModeSetting = 0xD007
    const val ImageStabilization = 0xD0D9
    const val ShutterType = 0xD0DF
    const val AeLockIndication = 0xD217
    const val MovieRecordingState = 0xD21D
    const val LiveViewStatus = 0xD221
    const val ExposureCompensation2 = 0xD224
    const val Iso2 = 0xD226
    const val ShutterSpeed2 = 0xD229
    const val FocusMagnifierStatus = 0xD22D
    const val PictureProfile = 0xD23F
    const val CreativeStyle = 0xD240
    const val FileFormatMovie = 0xD241
    const val RecordingSettingMovie = 0xD242
    const val MediaSlot1Status = 0xD248
    const val MediaSlot1RemainingShots = 0xD249
    const val MediaSlot1ShootingTime = 0xD24A
    const val DeviceOverheatStatus = 0xD251
    const val AfTrackingSensitivity = 0xD255
    const val MediaSlot2Status = 0xD256
    const val MediaSlot2RemainingShots = 0xD257
    const val MediaSlot2ShootingTime = 0xD258
    const val PriorityMode = 0xD25A
    const val RemoteControlRestrictionStatus = 0xD264
    const val LiveViewImageQuality = 0xD26A

    // Phase 17.5: properties whose value tables libgphoto2 documents (camlibs/ptp2/config.c,
    // tables sony_silent_mode, sony_sensorcrop, sony_liveviewsettingeffect, sony_shutter_lag_timing,
    // sony_300_jpegcompression, sony_300_compression, sony_pc_save_image_size/format, sony_focus_indication).
    const val SilentMode = 0xD0DB
    const val ShutterLagTiming = 0xD156
    const val SensorCrop = 0xD219
    const val LiveViewSettingEffect = 0xD231
    const val JpegQuality = 0xD252
    const val StillFileFormat = 0xD253
    const val PcSaveImageSize = 0xD268
    const val PcSaveImageFormat = 0xD269

    /** Properties whose values SCAI shows as raw codes: named by libgphoto2, values undocumented. */
    val rawValueCodes = setOf(FileFormatMovie, RecordingSettingMovie, PictureProfile, CreativeStyle, AfTrackingSensitivity,
        IrisModeSetting, FocusModeSetting, MediaSlot1Status, MediaSlot2Status,
        DeviceOverheatStatus, PriorityMode, RemoteControlRestrictionStatus, LiveViewImageQuality, LiveViewStatus)

    // Button-like controls (SetControlDeviceB). 1 = release, 2 = press.
    const val AutoFocusButton = 0xD2C1
    const val ShutterButton = 0xD2C2
    const val MovieButton = 0xD2C8
    const val FocusNearFar = 0xD2D1
    const val AfAreaPosition = 0xD2DC

    // Phase 13: further controls named in libgphoto2 (camlibs/ptp2/ptp.h, config.c, master, Dec 2026).
    // The magnifier controls are sent the way libgphoto2's _put_Sony_FocusMagnifyProp sends them
    // (SetControlDeviceB, u16, 2 = press, 1 = release). NOT VERIFIED on an FX30.
    const val FocusMagnifier = 0xD2CB
    const val FocusMagnifierCancel = 0xD2CC
    const val RemoteKeyUp = 0xD2CD
    const val RemoteKeyDown = 0xD2CE
    const val RemoteKeyLeft = 0xD2CF
    const val RemoteKeyRight = 0xD2D0
    /** Named only (used for diagnostics); SCAI does not send these. */
    const val AflButton = 0xD2C4
    const val FelButton = 0xD2C9
    const val FormatMedia = 0xD2CA
    const val AwblButton = 0xD2D9
    const val CustomWbCaptureStandby = 0xD2DF
    const val CustomWbCaptureStandbyCancel = 0xD2E0
    const val CustomWbCapture = 0xD2E1
    const val RemoteTouch = 0xD2E4
    const val RemoteTouchCancel = 0xD2E5
    // Read-only status properties named in libgphoto2 (shown in "All camera properties").
    const val CurrentFocusMagnifierRatio = 0xD22F
    const val FocusMagnifierPosition = 0xD230
    const val FocusMagnifierSetting = 0xD254
    const val FocalPosition = 0xD24C
    const val AwbLockIndication = 0xD24E
    const val FeLockIndication = 0xD21F

    val magnifierControls = setOf(FocusMagnifier, FocusMagnifierCancel, RemoteKeyUp, RemoteKeyDown, RemoteKeyLeft, RemoteKeyRight)

    val buttons = setOf(AutoFocusButton, ShutterButton, MovieButton, FocusNearFar, AfAreaPosition, 0xD2C3, 0xD2C7,
        FocusMagnifier, FocusMagnifierCancel, RemoteKeyUp, RemoteKeyDown, RemoteKeyLeft, RemoteKeyRight,
        AflButton, FelButton, FormatMedia, AwblButton, CustomWbCaptureStandby, CustomWbCaptureStandbyCancel, CustomWbCapture,
        RemoteTouch, RemoteTouchCancel)

    fun propId(code: Int): PropId = when (code) {
        ExposureProgram -> PropId.EXPOSURE_MODE
        Iso -> PropId.ISO
        ShutterSpeed -> PropId.SHUTTER
        FNumber -> PropId.APERTURE
        ExposureBias -> PropId.EXPOSURE_COMP
        WhiteBalance -> PropId.WHITE_BALANCE
        ColorTemp -> PropId.COLOR_TEMP
        MeteringMode -> PropId.METERING
        FocusMode -> PropId.FOCUS_MODE
        DriveMode -> PropId.DRIVE_MODE
        CompressionSetting -> PropId.IMAGE_QUALITY
        ImageSize -> PropId.IMAGE_SIZE
        AspectRatio -> PropId.ASPECT_RATIO
        StillImageSaveDestination -> PropId.SAVE_DESTINATION
        DRangeOptimize -> PropId.DRO
        FlashMode -> PropId.FLASH_MODE
        PictureEffect -> PropId.CREATIVE_LOOK
        ExposeIndex -> PropId.EXPOSURE_INDEX
        AbFilter -> PropId.WB_SHIFT_AB
        CcFilter -> PropId.WB_SHIFT_GM
        FocusArea -> PropId.FOCUS_AREA
        FileFormatMovie -> PropId.MOVIE_FORMAT
        RecordingSettingMovie -> PropId.MOVIE_QUALITY
        PictureProfile -> PropId.PICTURE_PROFILE
        AfTrackingSensitivity -> PropId.AF_TRACKING
        else -> PropId.OTHER
    }

    fun name(code: Int): String = when (code) {
        ExposureProgram -> "Exposure mode"
        Iso -> "ISO"
        ShutterSpeed -> "Shutter speed"
        FNumber -> "Aperture"
        ExposureBias -> "Exposure compensation"
        WhiteBalance -> "White balance"
        ColorTemp -> "Colour temperature"
        MeteringMode -> "Metering"
        FocusMode -> "Focus mode"
        DriveMode -> "Drive mode"
        CompressionSetting -> "File format / quality"
        ImageSize -> "Image size"
        AspectRatio -> "Aspect ratio"
        StillImageSaveDestination -> "Still image save destination"
        DRangeOptimize -> "DRO / Auto HDR"
        FlashMode -> "Flash mode"
        PictureEffect -> "Picture effect"
        DpcCompensation -> "Flash compensation"
        CcFilter -> "WB shift (G–M)"
        AbFilter -> "WB shift (A–B)"
        FocusArea -> "Focus area"
        FocusFound -> "Focus indication"
        ObjectInMemory -> "Images waiting for transfer"
        BatteryLevel -> "Battery"
        FocalLength -> "Focal length"
        ExposeIndex -> "Exposure index (EI)"
        IrisModeSetting -> "Iris mode"
        FocusModeSetting -> "Focus mode setting"
        ImageStabilization -> "Image stabilization"
        ShutterType -> "Shutter type"
        AeLockIndication -> "AE lock indication"
        MovieRecordingState -> "Movie recording state"
        LiveViewStatus -> "Live view status"
        ExposureCompensation2 -> "Exposure compensation (2)"
        Iso2 -> "ISO (2)"
        ShutterSpeed2 -> "Shutter speed (2)"
        FocusMagnifierStatus -> "Focus magnifier status"
        PictureProfile -> "Picture profile"
        CreativeStyle -> "Creative style"
        FileFormatMovie -> "Movie file format"
        RecordingSettingMovie -> "Movie recording setting"
        MediaSlot1Status -> "Slot 1 status"
        MediaSlot1RemainingShots -> "Slot 1 remaining shots"
        MediaSlot1ShootingTime -> "Slot 1 remaining recording time"
        DeviceOverheatStatus -> "Overheat status"
        AfTrackingSensitivity -> "AF tracking sensitivity"
        MediaSlot2Status -> "Slot 2 status"
        MediaSlot2RemainingShots -> "Slot 2 remaining shots"
        MediaSlot2ShootingTime -> "Slot 2 remaining recording time"
        PriorityMode -> "Priority (camera / application)"
        RemoteControlRestrictionStatus -> "Remote control restriction"
        LiveViewImageQuality -> "Live view image quality"
        SilentMode -> "Silent mode"
        ShutterLagTiming -> "Shutter lag timing"
        SensorCrop -> "APS-C / Super 35 crop"
        LiveViewSettingEffect -> "Live view setting effect"
        JpegQuality -> "JPEG quality"
        StillFileFormat -> "Still file format"
        PcSaveImageSize -> "PC save image size"
        PcSaveImageFormat -> "PC save image format"
        CurrentFocusMagnifierRatio -> "Focus magnifier ratio"
        FocusMagnifierPosition -> "Focus magnifier position"
        FocusMagnifierSetting -> "Focus magnifier setting"
        FocalPosition -> "Focus position"
        AwbLockIndication -> "AWB lock indication"
        FeLockIndication -> "FE lock indication"
        FocusMagnifier -> "Focus magnifier (control)"
        FocusMagnifierCancel -> "Focus magnifier exit (control)"
        RemoteKeyUp -> "Remote key up (control)"
        RemoteKeyDown -> "Remote key down (control)"
        RemoteKeyLeft -> "Remote key left (control)"
        RemoteKeyRight -> "Remote key right (control)"
        AflButton -> "AF lock (control)"
        FelButton -> "FE lock (control)"
        FormatMedia -> "Format media (control)"
        AwblButton -> "AWB lock (control)"
        CustomWbCaptureStandby -> "Custom WB capture standby (control)"
        CustomWbCaptureStandbyCancel -> "Custom WB capture cancel (control)"
        CustomWbCapture -> "Custom WB capture (control)"
        RemoteTouch -> "Remote touch (control)"
        RemoteTouchCancel -> "Remote touch cancel (control)"
        else -> "Property 0x%04X".format(code)
    }
}

object SonyFormat {
    // Value tables follow libgphoto2 (camlibs/ptp2/config.c, Sony rows); unknown values are shown as hex.
    private val wb = mapOf(
        0x0002L to "Auto", 0x0004L to "Daylight", 0x8011L to "Shade", 0x8010L to "Cloudy",
        0x0006L to "Incandescent", 0x8001L to "Fluor: warm white", 0x8002L to "Fluor: cool white",
        0x8003L to "Fluor: day white", 0x8004L to "Fluor: daylight", 0x0007L to "Flash",
        0x8030L to "Underwater auto", 0x8012L to "Colour temp / filter", 0x8020L to "Custom 1",
        0x8021L to "Custom 2", 0x8022L to "Custom 3", 0x8023L to "Custom",
    )
    private val focusModes = mapOf(
        0x0001L to "MF", 0x0002L to "AF-S", 0x8004L to "AF-C", 0x8005L to "AF-A", 0x8006L to "DMF",
        0x8007L to "MF (reverse)", 0x8008L to "AF-D", 0x8009L to "Preset focus",
    )
    private val metering = mapOf(
        0x8001L to "Multi", 0x8002L to "Center", 0x8003L to "Entire screen avg.",
        0x8004L to "Spot (standard)", 0x8005L to "Spot (large)", 0x8006L to "Highlight",
        0x0001L to "Average", 0x0002L to "Center-weighted", 0x0003L to "Multi-spot", 0x0004L to "Center spot",
    )
    /** 16-bit exposure program values; 32-bit bodies use (group << 16) | these low 16 bits. */
    private val programs = mapOf(
        0x0001L to "M", 0x0002L to "P", 0x0003L to "A", 0x0004L to "S",
        0x0005L to "Creative", 0x0006L to "Action", 0x0007L to "Portrait",
        0x8000L to "Intelligent Auto", 0x8001L to "Superior Auto", 0x8008L to "P (A)", 0x8009L to "P (S)",
        0x8011L to "Sports Action", 0x8012L to "Sunset", 0x8013L to "Night Scene", 0x8014L to "Landscape",
        0x8015L to "Macro", 0x8016L to "Hand-held Twilight", 0x8017L to "Night Portrait", 0x8018L to "Anti Motion Blur",
        0x8019L to "Pet", 0x801AL to "Gourmet", 0x801BL to "Fireworks", 0x801CL to "High Sensitivity",
        0x8020L to "Memory Recall", 0x8030L to "Continuous Priority AE", 0x8031L to "Tele-zoom Cont. Priority AE",
        0x8032L to "Tele-zoom Cont. Priority AE 10", 0x8033L to "Continuous Priority AE 12",
        0x8040L to "3D Sweep Panorama", 0x8041L to "Sweep Panorama",
        0x8050L to "Movie P", 0x8051L to "Movie A", 0x8052L to "Movie S", 0x8053L to "Movie M", 0x8054L to "Movie Scene",
        0x8059L to "S&Q P", 0x805AL to "S&Q A", 0x805BL to "S&Q S", 0x805CL to "S&Q M", 0x805DL to "S&Q Scene",
        0x8060L to "Intelligent Auto (flash off)", 0x8070L to "Picture Effect",
        0x8080L to "HFR P", 0x8081L to "HFR A", 0x8082L to "HFR S", 0x8083L to "HFR M",
        0x8084L to "S&Q P", 0x8085L to "S&Q A", 0x8086L to "S&Q S", 0x8087L to "S&Q M",
        0x8088L to "Movie", 0x8089L to "Still", 0x808AL to "F (Movie or S&Q)", 0x8090L to "Movie F mode", 0x8091L to "S&Q F mode",
        0x8092L to "Interval REC F mode", 0x8093L to "Interval REC P", 0x8094L to "Interval REC A",
        0x8095L to "Interval REC S", 0x8096L to "Interval REC M", 0x8097L to "Interval REC Auto",
    )
    private val drive: Map<Long, String> = mapOf(
        0x0001L to "Single", 0x0002L to "Continuous", 0x0003L to "Timelapse",
        0x8010L to "Continuous Hi+", 0x8012L to "Continuous Lo", 0x8013L to "Continuous",
        0x8014L to "Continuous Speed Priority", 0x8015L to "Continuous Mid",
        0x8005L to "Self-timer 2 s", 0x8003L to "Self-timer 5 s", 0x8004L to "Self-timer 10 s",
        0x8008L to "Self-timer 10 s ×3", 0x8009L to "Self-timer 10 s ×5", 0x800CL to "Self-timer 5 s ×3",
        0x800DL to "Self-timer 5 s ×5", 0x800EL to "Self-timer 2 s ×3", 0x800FL to "Self-timer 2 s ×5",
        0x8018L to "WB bracket Lo", 0x8028L to "WB bracket Hi", 0x8019L to "DRO bracket Lo", 0x8029L to "DRO bracket Hi",
    ) + exposureBrackets()

    /** Exposure brackets as tabulated by libgphoto2: 0x8 N S T, N = shots, S/T = step; T odd = continuous. */
    private fun exposureBrackets(): Map<Long, String> {
        val steps = mapOf(0x37 to "0.3", 0x57 to "0.5", 0x77 to "0.7", 0x11 to "1.0", 0x21 to "2.0", 0x31 to "3.0")
        val out = LinkedHashMap<Long, String>()
        for ((low, ev) in steps) for (shots in listOf(3, 5, 9)) {
            if ((ev == "2.0" || ev == "3.0") && shots == 9) continue
            val c = 0x8000L or (shots.toLong() shl 8) or low.toLong()
            out[c] = "Bracket C ${ev} EV ×$shots"      // continuous
            out[c - 1] = "Bracket S ${ev} EV ×$shots"  // single
        }
        return out
    }
    private val quality = mapOf(
        0x01L to "Light", 0x02L to "Standard", 0x03L to "Fine", 0x04L to "Extra fine",
        0x10L to "RAW", 0x11L to "RAW + JPEG (Light)", 0x12L to "RAW + JPEG (Std)",
        0x13L to "RAW + JPEG (Fine)", 0x14L to "RAW + JPEG (X.Fine)",
        0x31L to "HEIF (Light)", 0x32L to "HEIF (Std)", 0x33L to "HEIF (Fine)", 0x34L to "HEIF (X.Fine)",
        0x41L to "RAW + HEIF (Light)", 0x42L to "RAW + HEIF (Std)", 0x43L to "RAW + HEIF (Fine)", 0x44L to "RAW + HEIF (X.Fine)",
    )
    private val offOn = mapOf(0x01L to "Off", 0x02L to "On")
    private val shutterType = mapOf(0x01L to "Auto", 0x02L to "Mechanical", 0x03L to "Electronic")
    private val shutterLag = mapOf(0x01L to "Off", 0x02L to "Stable", 0x03L to "Fastest")
    private val jpegQuality = mapOf(0x00L to "n/a", 0x01L to "Extra fine", 0x02L to "Fine", 0x03L to "Standard", 0x04L to "Light")
    private val stillFileFormat = mapOf(0x01L to "RAW", 0x02L to "RAW + JPEG", 0x03L to "JPEG")
    private val pcSaveSize = mapOf(0x01L to "Original", 0x02L to "2M")
    private val pcSaveFormat = mapOf(0x00L to "Disabled", 0x01L to "RAW & JPEG", 0x02L to "JPEG only", 0x03L to "RAW only",
        0x04L to "RAW & HEIF", 0x05L to "HEIF only")
    private val focusIndication = mapOf(0x01L to "Unlocked", 0x02L to "Focus locked", 0x03L to "No focus (low contrast)",
        0x05L to "Tracking: acquiring", 0x06L to "Tracking: focused", 0x07L to "Tracking: no focus", 0x08L to "Unpaused", 0x09L to "Paused")
    private val imageSize = mapOf(0x01L to "L", 0x02L to "M", 0x03L to "S")
    private val dro = mapOf(
        0x01L to "Off", 0x02L to "DRO", 0x10L to "DRO+", 0x1FL to "DRO Auto",
        0x11L to "DRO Lv1", 0x12L to "DRO Lv2", 0x13L to "DRO Lv3", 0x14L to "DRO Lv4", 0x15L to "DRO Lv5",
        0x20L to "Auto HDR", 0x21L to "HDR 1.0 EV", 0x22L to "HDR 2.0 EV", 0x23L to "HDR 3.0 EV",
        0x24L to "HDR 4.0 EV", 0x25L to "HDR 5.0 EV", 0x26L to "HDR 6.0 EV",
    )
    private val focusArea = mapOf(
        0x0001L to "Wide", 0x0002L to "Zone", 0x0003L to "Center", 0x0101L to "Flexible Spot S",
        0x0102L to "Flexible Spot M", 0x0103L to "Flexible Spot L", 0x0104L to "Expand Flexible Spot",
        0x0201L to "Lock-on AF: Wide", 0x0202L to "Lock-on AF: Zone", 0x0203L to "Lock-on AF: Center",
        0x0204L to "Lock-on AF: Flexible Spot S", 0x0205L to "Lock-on AF: Flexible Spot M",
        0x0206L to "Lock-on AF: Flexible Spot L", 0x0207L to "Lock-on AF: Expand Flexible Spot",
    )
    private val aspect = mapOf(0x01L to "3:2", 0x02L to "16:9", 0x03L to "4:3", 0x04L to "1:1")
    private val saveDest = mapOf(0x0001L to "Phone only", 0x0010L to "Camera card only", 0x0011L to "Phone + camera card")

    fun format(code: Int, v: PtpValue): String {
        if (v is PtpValue.Str) return v.text
        if (v is PtpValue.Arr) return v.items.joinToString(",")
        val raw = v.asLong
        return when (code) {
            SonyCode.ShutterSpeed -> shutter(raw)
            SonyCode.FNumber -> fNumber(raw)
            SonyCode.Iso -> iso(raw)
            SonyCode.ExposureBias -> ev((raw.toInt().toShort()).toInt())
            SonyCode.WhiteBalance -> wb[raw] ?: hex(raw)
            SonyCode.ColorTemp -> "${raw}K"
            SonyCode.FocusMode -> focusModes[raw] ?: hex(raw)
            SonyCode.MeteringMode -> metering[raw] ?: hex(raw)
            SonyCode.ExposureProgram -> programs[raw and 0xFFFF] ?: hex(raw)
            SonyCode.DriveMode -> drive[raw] ?: hex(raw)
            SonyCode.CompressionSetting -> quality[raw] ?: hex(raw)
            SonyCode.ImageSize -> imageSize[raw] ?: hex(raw)
            SonyCode.AspectRatio -> aspect[raw] ?: hex(raw)
            SonyCode.StillImageSaveDestination -> saveDest[raw] ?: hex(raw)
            SonyCode.DRangeOptimize -> dro[raw] ?: hex(raw)
            SonyCode.FocusArea -> focusArea[raw] ?: hex(raw)
            SonyCode.CcFilter, SonyCode.AbFilter -> shift(raw)
            SonyCode.SilentMode, SonyCode.SensorCrop, SonyCode.ImageStabilization -> offOn[raw] ?: hex(raw)
            SonyCode.LiveViewSettingEffect -> when (raw) { 0x01L -> "On"; 0x02L -> "Off"; else -> hex(raw) } // inverted vs offOn
            SonyCode.ShutterType -> shutterType[raw] ?: hex(raw)
            SonyCode.ShutterLagTiming -> shutterLag[raw] ?: hex(raw)
            SonyCode.JpegQuality -> jpegQuality[raw] ?: hex(raw)
            SonyCode.StillFileFormat -> stillFileFormat[raw] ?: hex(raw)
            SonyCode.PcSaveImageSize -> pcSaveSize[raw] ?: hex(raw)
            SonyCode.PcSaveImageFormat -> pcSaveFormat[raw] ?: hex(raw)
            SonyCode.FocusFound -> focusIndication[raw] ?: hex(raw)
            SonyCode.PriorityMode -> when (raw) { 0L -> "Camera"; 1L -> "Application"; else -> hex(raw) } // libgphoto2
            in SonyCode.rawValueCodes -> "Code ${hex(raw)}"
            SonyCode.BatteryLevel -> if (raw.toInt().toByte() < 0) "—" else "$raw%"
            SonyCode.FocalLength -> "${raw / 100} mm"
            else -> raw.toString()
        }
    }

    fun hex(v: Long) = "0x%X".format(v)

    /** WB shift steps as signed values (camera-reported encoding; 0 = no shift). */
    private fun shift(raw: Long): String {
        val v = raw.toInt().toShort().toInt()
        return when { v == 0 -> "0"; v > 0 -> "+$v"; else -> "$v" }
    }

    /**
     * Meaning of a value, for values whose meaning is documented (libgphoto2's Sony tables).
     * Returns null for anything unknown: such values are still listed (they come from the camera),
     * just without a tag.
     */
    fun tag(code: Int, v: PtpValue): String? {
        if (v !is PtpValue.Num) return null
        val raw = v.raw
        return when (code) {
            SonyCode.Iso -> if ((raw and 0x00FFFFFF) == 0x00FFFFFFL) ValueTag.ISO_AUTO else null
            SonyCode.ExposureProgram -> when (raw and 0xFFFF) { // 32-bit bodies: low 16 bits
                0x0001L -> ValueTag.EXPO_M; 0x0002L -> ValueTag.EXPO_P; 0x0003L -> ValueTag.EXPO_A; 0x0004L -> ValueTag.EXPO_S
                0x8000L, 0x8001L -> ValueTag.EXPO_AUTO
                0x8050L -> ValueTag.EXPO_MOVIE_P; 0x8051L -> ValueTag.EXPO_MOVIE_A; 0x8052L -> ValueTag.EXPO_MOVIE_S; 0x8053L -> ValueTag.EXPO_MOVIE_M
                0x8054L, 0x8088L, 0x8090L -> ValueTag.EXPO_MOVIE_OTHER
                0x8059L, 0x8084L -> ValueTag.EXPO_SQ_P; 0x805AL, 0x8085L -> ValueTag.EXPO_SQ_A
                0x805BL, 0x8086L -> ValueTag.EXPO_SQ_S; 0x805CL, 0x8087L -> ValueTag.EXPO_SQ_M
                0x805DL, 0x8091L, 0x808AL -> ValueTag.EXPO_SQ_OTHER
                in 0x8080L..0x8083L -> ValueTag.EXPO_HFR
                else -> null
            }
            SonyCode.FocusMode -> when (raw) {
                0x0001L -> ValueTag.FOCUS_MF; 0x0002L -> ValueTag.FOCUS_AFS; 0x8004L -> ValueTag.FOCUS_AFC
                0x8005L -> ValueTag.FOCUS_AFA; 0x8006L -> ValueTag.FOCUS_DMF; else -> null
            }
            SonyCode.WhiteBalance -> when (raw) {
                0x0002L -> ValueTag.WB_AUTO; 0x0004L -> ValueTag.WB_DAYLIGHT; 0x8011L -> ValueTag.WB_SHADE; 0x8010L -> ValueTag.WB_CLOUDY
                0x0006L -> ValueTag.WB_INCANDESCENT; in 0x8001L..0x8004L -> ValueTag.WB_FLUORESCENT; 0x0007L -> ValueTag.WB_FLASH
                0x8012L -> ValueTag.WB_COLOR_TEMP; in 0x8020L..0x8023L -> ValueTag.WB_CUSTOM; 0x8030L -> ValueTag.WB_UNDERWATER
                else -> null
            }
            SonyCode.MeteringMode -> when (raw) {
                0x8001L -> ValueTag.METER_MULTI; 0x8002L -> ValueTag.METER_CENTER; 0x8003L -> ValueTag.METER_ENTIRE
                0x8004L, 0x8005L -> ValueTag.METER_SPOT; 0x8006L -> ValueTag.METER_HIGHLIGHT
                0x0001L -> ValueTag.METER_AVERAGE; 0x0002L -> ValueTag.METER_CENTER; 0x0003L -> ValueTag.METER_MULTI; 0x0004L -> ValueTag.METER_SPOT
                else -> null
            }
            SonyCode.DRangeOptimize -> when (raw) {
                0x01L -> ValueTag.DRO_OFF; 0x1FL -> ValueTag.DRO_AUTO
                in 0x11L..0x15L -> ValueTag.DRO_LEVEL + (raw - 0x10L)
                in 0x20L..0x26L -> ValueTag.HDR
                else -> null
            }
            SonyCode.DriveMode -> when {
                raw == 0x0001L -> ValueTag.DRIVE_SINGLE
                raw == 0x0002L || raw in 0x8010L..0x8015L && raw != 0x8011L -> ValueTag.DRIVE_CONTINUOUS
                raw in setOf(0x8003L, 0x8004L, 0x8005L, 0x8008L, 0x8009L, 0x800CL, 0x800DL, 0x800EL, 0x800FL) -> ValueTag.DRIVE_SELF_TIMER
                raw == 0x8018L || raw == 0x8028L -> ValueTag.DRIVE_BRACKET_WB
                raw == 0x8019L || raw == 0x8029L -> ValueTag.DRIVE_BRACKET_DRO
                drive[raw]?.startsWith("Bracket ") == true -> ValueTag.DRIVE_BRACKET_EXPOSURE
                else -> null
            }
            else -> null
        }
    }

    /** Sony shutter speed: numerator << 16 | denominator. 0 = Bulb. */
    fun shutter(raw: Long): String {
        if (raw == 0L) return "BULB"
        if (raw == 0xFFFFFFFFL) return "—"
        val num = (raw shr 16) and 0xFFFF
        val den = raw and 0xFFFF
        if (den == 0L) return hex(raw)
        return when {
            num == 1L && den != 1L -> "1/$den"
            den == 1L -> "${num}\""
            else -> {
                val s = num.toDouble() / den
                if (s >= 0.3) String.format(Locale.US, "%.1f\"", s) else "$num/$den"
            }
        }
    }

    fun fNumber(raw: Long): String = when (raw) {
        0xFFFDL, 0xFFFEL, 0xFFFFL, 0L -> "--"
        else -> {
            val f = raw / 100.0
            if (f >= 10 && raw % 100 == 0L) "F%.0f".format(Locale.US, f) else "F%.1f".format(Locale.US, f)
        }
    }

    fun iso(raw: Long): String {
        val base = raw and 0x00FFFFFF
        val prefix = when ((raw shr 24) and 0xFF) {
            0x01L -> "Multi Frame NR "
            0x02L -> "Multi Frame NR High "
            else -> ""
        }
        return prefix + if (base == 0x00FFFFFFL) "AUTO" else base.toString()
    }

    fun ev(milli: Int): String = when {
        milli == 0 -> "±0.0"
        milli > 0 -> "+%.1f".format(Locale.US, milli / 1000.0)
        else -> "%.1f".format(Locale.US, milli / 1000.0)
    }

    /** Encodes a value as an opaque option key. */
    fun key(v: PtpValue): String = when (v) {
        is PtpValue.Num -> v.raw.toString()
        is PtpValue.Str -> "s:" + v.text
        is PtpValue.Arr -> v.items.joinToString(",")
    }

    fun parseKey(key: String, type: Int): PtpValue = when {
        type == PtpType.STR -> PtpValue.Str(key.removePrefix("s:"))
        else -> PtpValue.Num(key.toLong(), type)
    }

    fun options(desc: PtpPropDesc): List<Pair<String, String>> =
        desc.choices.map { key(it) to format(desc.code, it) }

    fun optionsTagged(desc: PtpPropDesc): List<app.scai.core.camera.PropOption> =
        desc.choices.map { app.scai.core.camera.PropOption(key(it), format(desc.code, it), tag(desc.code, it)) }
}

package app.scai.core.sony

import app.scai.core.camera.ModeKind
import app.scai.core.camera.PropGroup
import app.scai.core.camera.PropId
import app.scai.core.camera.PropOption
import app.scai.core.camera.ValueTag
import app.scai.core.ptp.PtpPropDesc
import app.scai.core.ptp.PtpType
import app.scai.core.ptp.PtpValue
import app.scai.core.ptp.SonyAccess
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

    // Protocol 3.00 (bodies from 2020 on). The first ones are named in libgphoto2's ptp.c.
    const val FocusDistance = 0xD004
    const val BatteryLevelIndicator = 0xD20E
    /** The zoom position as a focal length, in millionths of a millimetre. */
    const val ZoomFocalLength = 0xD214
    const val DateTimeSet = 0xD223
    const val ManualFocusAdjustEnabled = 0xD235
    const val IntervalRecModel = 0xD24F
    const val IntervalRecStatus = 0xD250
    const val ZoomEnabled = 0xD25B
    const val ZoomSetting = 0xD25F
    const val WirelessFlash = 0xD262
    const val RedEyeReduction = 0xD263

    // Not named by libgphoto2. Read from recordings of real cameras that it contains, next to the menus in Sony's Help
    // Guides (docs/PROTOCOL_LEVELS.md, "Names worked out by comparison"). NOT VERIFIED on a camera of our own.
    /** The lens as text, "----" without one. */
    const val LensName = 0xD07B
    const val CreativeLook = 0xD0FA
    const val LookContrast = 0xD0FB
    const val LookHighlights = 0xD0FC
    const val LookShadows = 0xD0FD
    const val LookFade = 0xD0FE
    const val LookSaturation = 0xD0FF
    const val LookSharpness = 0xD100
    const val LookSharpnessRange = 0xD101
    const val LookClarity = 0xD102

    /** Properties named by libgphoto2 whose values are not documented anywhere: SCAI shows the camera's numbers. */
    val rawValueCodes = setOf(RecordingSettingMovie, CreativeStyle, AfTrackingSensitivity,
        IrisModeSetting, FocusModeSetting, MediaSlot1Status, MediaSlot2Status,
        DeviceOverheatStatus, RemoteControlRestrictionStatus, LiveViewImageQuality, LiveViewStatus,
        ManualFocusAdjustEnabled, IntervalRecModel, IntervalRecStatus, ZoomEnabled, ZoomSetting, WirelessFlash, RedEyeReduction,
        AeLockIndication, FeLockIndication, AwbLockIndication, BatteryLevelIndicator, PictureEffect)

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

    /**
     * Which of SCAI's settings a code carries. Some depend on the rest of the camera's [table]: the two protocol levels use
     * different codes for the file format, bodies of 2019 to 2021 add codes that can be set at once ([SonyDirect]), and the
     * code libgphoto2 calls "Expose Index" holds an exposure index on some bodies only.
     */
    fun propId(code: Int, table: Map<Int, PtpPropDesc> = emptyMap(), level: Int = SonyAccess.LEVEL_2): PropId = when (code) {
        StillFileFormat -> if (CompressionSetting in table) PropId.OTHER else PropId.IMAGE_QUALITY
        ExposeIndex -> if (table[ExposeIndex]?.let(::holdsExposureIndex) == false) PropId.OTHER else PropId.EXPOSURE_INDEX
        in SonyDirect.replaces -> if (SonyDirect.used(code, table, level)) propId(SonyDirect.replaces.getValue(code)) else PropId.OTHER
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
        CreativeLook -> PropId.CREATIVE_LOOK
        PriorityMode -> PropId.CONTROL_PRIORITY
        AbFilter -> PropId.WB_SHIFT_AB
        CcFilter -> PropId.WB_SHIFT_GM
        FocusArea -> PropId.FOCUS_AREA
        FileFormatMovie -> PropId.MOVIE_FORMAT
        RecordingSettingMovie -> PropId.MOVIE_QUALITY
        PictureProfile -> PropId.PICTURE_PROFILE
        AfTrackingSensitivity -> PropId.AF_TRACKING
        else -> PropId.OTHER
    }

    /** The part of "All settings" for codes that are none of SCAI's own settings. */
    fun group(code: Int, id: PropId): PropGroup = if (id != PropId.OTHER) id.group else when (code) {
        DpcCompensation, WirelessFlash, RedEyeReduction, AeLockIndication, FeLockIndication, IrisModeSetting -> PropGroup.EXPOSURE
        FocusDistance, FocalPosition, FocusModeSetting, ManualFocusAdjustEnabled -> PropGroup.FOCUS
        LookContrast, LookHighlights, LookShadows, LookFade, LookSaturation, LookSharpness, LookSharpnessRange, LookClarity,
        CreativeStyle, PictureEffect, AwbLockIndication -> PropGroup.COLOR
        ShutterType, SilentMode, ShutterLagTiming, ImageStabilization, SensorCrop, IntervalRecModel, IntervalRecStatus -> PropGroup.SHOOTING
        JpegQuality, StillFileFormat, PcSaveImageSize, PcSaveImageFormat, MediaSlot1Status, MediaSlot1RemainingShots, MediaSlot1ShootingTime,
        MediaSlot2Status, MediaSlot2RemainingShots, MediaSlot2ShootingTime -> PropGroup.FILE
        else -> PropGroup.ADVANCED
    }

    /** New bodies give 1 or 2 here, which is a switch and no exposure index. */
    private fun holdsExposureIndex(d: PtpPropDesc) = (d.choices + d.current).any { it.asLong >= LOWEST_EXPOSURE_INDEX }
    private const val LOWEST_EXPOSURE_INDEX = 50L

    /** True for codes SCAI has a name for. The rest is listed with its number and cannot be changed: nobody knows what it does. */
    fun known(code: Int): Boolean = !name(code).startsWith(UNKNOWN)
    private const val UNKNOWN = "Property 0x"
    /** The name of an entry nobody has a name for. */
    fun numberName(code: Int): String = UNKNOWN + "%04X".format(code)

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
        FocusDistance -> "Focus distance"
        BatteryLevelIndicator -> "Battery level indicator"
        ZoomFocalLength -> "Focal length"
        DateTimeSet -> "Date and time"
        ManualFocusAdjustEnabled -> "Manual focus adjustment"
        IntervalRecModel -> "Interval recording"
        IntervalRecStatus -> "Interval recording status"
        ZoomEnabled -> "Zoom available"
        ZoomSetting -> "Zoom setting"
        WirelessFlash -> "Wireless flash"
        RedEyeReduction -> "Red-eye reduction"
        LensName -> "Lens"
        CreativeLook -> "Creative Look"
        LookContrast -> "Creative Look: contrast"
        LookHighlights -> "Creative Look: highlights"
        LookShadows -> "Creative Look: shadows"
        LookFade -> "Creative Look: fade"
        LookSaturation -> "Creative Look: saturation"
        LookSharpness -> "Creative Look: sharpness"
        LookSharpnessRange -> "Creative Look: sharpness range"
        LookClarity -> "Creative Look: clarity"
        else -> numberName(code)
    }
}

/**
 * Codes with which bodies of 2019 to 2021 take ISO, shutter speed and exposure compensation at once in protocol 2.00, where
 * the usual codes only move in steps and list no values (libgphoto2: _put_Sony_ISO2, _put_Sony_ExpCompensation2,
 * _put_Sony_ShutterSpeedMode2). In 3.00 the usual codes can be set directly and 0xD229 is another setting.
 */
object SonyDirect {
    /** The direct code and the usual one it stands in for. */
    val replaces: Map<Int, Int> = mapOf(
        SonyCode.Iso2 to SonyCode.Iso, SonyCode.ShutterSpeed2 to SonyCode.ShutterSpeed, SonyCode.ExposureCompensation2 to SonyCode.ExposureBias)

    /** The camera lists values under the direct code and none under the usual one. */
    fun used(direct: Int, table: Map<Int, PtpPropDesc>, level: Int): Boolean = level < SonyAccess.LEVEL_3 &&
        !table[direct]?.enumValues.isNullOrEmpty() && table[replaces.getValue(direct)]?.enumValues.isNullOrEmpty()

    /** The usual codes that a direct one stands in for in this [table]; they would show the same setting twice. */
    fun replaced(table: Map<Int, PtpPropDesc>, level: Int): Set<Int> =
        replaces.filter { (direct, _) -> used(direct, table, level) }.values.toSet()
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
    private class Program(val name: String, val tag: String?)

    /**
     * The shooting modes (0x500E), by their 16-bit value; 3.00 sends (group << 16) | these 16 bits. libgphoto2 calls 0x8054
     * "Movie Scene", but next to P, A, S and M the guides of ZV-E10, ZV-1 and RX0 know only "Auto" for movies; the same goes
     * for S&Q and 0x805D.
     */
    private val programs: Map<Long, Program> = buildMap {
        fun mode(value: Int, name: String, kind: ModeKind? = null, detail: String? = null) =
            put(value.toLong(), Program(name, kind?.let { if (detail == null) it.tag else it.tag(detail) }))
        fun letters(first: Int, name: String, kind: ModeKind) = "PASM".forEachIndexed { i, c -> mode(first + i, "$name $c", kind, "$c") }
        fun scene(value: Int, name: String, id: String) = mode(value, name, ModeKind.SCENE, id)
        mode(0x0001, "M", ModeKind.M); mode(0x0002, "P", ModeKind.P); mode(0x0003, "A", ModeKind.A); mode(0x0004, "S", ModeKind.S)
        mode(0x0005, "Creative"); mode(0x0006, "Action"); scene(0x0007, "Portrait", "portrait")
        mode(0x8000, "Intelligent Auto", ModeKind.AUTO); mode(0x8001, "Superior Auto", ModeKind.AUTO_PLUS)
        mode(0x8008, "P (A)"); mode(0x8009, "P (S)")
        scene(0x8011, "Sports Action", "sports"); scene(0x8012, "Sunset", "sunset"); scene(0x8013, "Night Scene", "night")
        scene(0x8014, "Landscape", "landscape"); scene(0x8015, "Macro", "macro"); scene(0x8016, "Hand-held Twilight", "twilight")
        scene(0x8017, "Night Portrait", "nightportrait"); scene(0x8018, "Anti Motion Blur", "antiblur"); scene(0x8019, "Pet", "pet")
        scene(0x801A, "Gourmet", "gourmet"); scene(0x801B, "Fireworks", "fireworks"); scene(0x801C, "High Sensitivity", "highiso")
        mode(0x8020, "Memory Recall", ModeKind.RECALL)
        mode(0x8030, "Continuous Priority AE"); mode(0x8031, "Tele-zoom Cont. Priority AE")
        mode(0x8032, "Tele-zoom Cont. Priority AE 10"); mode(0x8033, "Continuous Priority AE 12")
        mode(0x8040, "3D Sweep Panorama", ModeKind.PANORAMA, "3d"); mode(0x8041, "Sweep Panorama", ModeKind.PANORAMA)
        letters(0x8050, "Movie", ModeKind.MOVIE); mode(0x8054, "Movie Auto", ModeKind.MOVIE, "auto")
        letters(0x8059, "S&Q", ModeKind.SQ); mode(0x805D, "S&Q Auto", ModeKind.SQ, "auto")
        mode(0x8060, "Intelligent Auto (flash off)", ModeKind.AUTO, "noflash"); mode(0x8070, "Picture Effect")
        letters(0x8080, "HFR", ModeKind.HFR); letters(0x8084, "S&Q", ModeKind.SQ)
        mode(0x8088, "Movie", ModeKind.MOVIE); mode(0x8089, "Still", ModeKind.STILL); mode(0x808A, "F (Movie or S&Q)", ModeKind.FLEXIBLE)
        mode(0x8090, "Movie F mode", ModeKind.MOVIE, "F"); mode(0x8091, "S&Q F mode", ModeKind.SQ, "F")
        mode(0x8092, "Interval REC F mode", ModeKind.INTERVAL, "F"); letters(0x8093, "Interval REC", ModeKind.INTERVAL)
        mode(0x8097, "Interval REC Auto", ModeKind.INTERVAL, "auto")
    }

    /**
     * The modes in [tags] as values for a camera that takes a new mode but does not say which (0x500E with 16 bits and an empty
     * list: every body from 2020 on while it is spoken to in 2.00).
     */
    fun modeOptions(tags: List<String>): List<PropOption> = tags.mapNotNull { tag ->
        programs.entries.firstOrNull { it.value.tag == tag }?.let { PropOption(key(PtpValue.Num(it.key, PtpType.UINT16)), it.value.name, tag) }
    }

    /** By [SonyDrive.code]. */
    private val drive: Map<Long, String> = mapOf(
        0x0001L to "Single", 0x0002L to "Continuous", 0x0003L to "Timelapse",
        0x8010L to "Continuous Hi+", 0x8011L to "Continuous Hi-Live", 0x8012L to "Continuous Lo", 0x8013L to "Continuous",
        0x8014L to "Continuous Speed Priority", 0x8015L to "Continuous Mid", 0x8016L to "Continuous Mid-Live", 0x8017L to "Continuous Lo-Live",
        0x8006L to "Self-portrait, 1 person", 0x8007L to "Self-portrait, 2 people",
        0x800AL to "Remote Commander", 0x800BL to "Mirror up", 0x801AL to "LPF bracket",
        0x8030L to "Spot burst Lo", 0x8031L to "Spot burst Mid", 0x8032L to "Spot burst Hi", 0x8040L to "Focus bracket",
        0x8005L to "Self-timer 2 s", 0x8003L to "Self-timer 5 s", 0x8004L to "Self-timer 10 s",
        0x8008L to "Self-timer 10 s ×3", 0x8009L to "Self-timer 10 s ×5", 0x800CL to "Self-timer 5 s ×3",
        0x800DL to "Self-timer 5 s ×5", 0x800EL to "Self-timer 2 s ×3", 0x800FL to "Self-timer 2 s ×5",
        0x8018L to "WB bracket Lo", 0x8028L to "WB bracket Hi", 0x8019L to "DRO bracket Lo", 0x8029L to "DRO bracket Hi",
    ) + exposureBrackets()

    /** Exposure brackets as tabulated by libgphoto2, with the sets of [SonyDrive]. */
    private fun exposureBrackets(): Map<Long, String> {
        val out = LinkedHashMap<Long, String>()
        for (b in SonyDrive.brackets) out[b.code] = "Bracket ${if (b.continuous) "C" else "S"} ${b.step} EV " +
            (if (b.oneSided == 0) "×${b.frames}" else if (b.oneSided > 0) "×2 (+)" else "×2 (−)")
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
    /**
     * Codes from libgphoto2; the names are the ones today's cameras show (FX30 Help Guide, "Focus Area"). Before about 2021
     * they were called Center, Flexible Spot and Lock-on AF. The sizes XS and XL and the custom areas come from comparing the
     * lists of a real α1 II and α7 V with the Help Guide of the α1 II.
     */
    private val focusArea: Map<Long, String> = mapOf(
        0x0001L to "Wide", 0x0002L to "Zone", 0x0003L to "Center Fix",
        0x0101L to "Spot S", 0x0102L to "Spot M", 0x0103L to "Spot L", 0x0104L to "Expand Spot", 0x0106L to "Spot XS", 0x0107L to "Spot XL",
        0x1101L to "Custom 1", 0x1102L to "Custom 2", 0x1103L to "Custom 3",
        0x0201L to "Tracking: Wide", 0x0202L to "Tracking: Zone", 0x0203L to "Tracking: Center Fix",
        0x0204L to "Tracking: Spot S", 0x0205L to "Tracking: Spot M", 0x0206L to "Tracking: Spot L", 0x0207L to "Tracking: Expand Spot",
        0x0209L to "Tracking: Spot XS", 0x020AL to "Tracking: Spot XL",
        0x1201L to "Tracking: Custom 1", 0x1202L to "Tracking: Custom 2", 0x1203L to "Tracking: Custom 3",
    )
    /** libgphoto2, config.c, table of flash modes. */
    private val flash = mapOf(
        0x0001L to "Auto", 0x0002L to "Off", 0x0003L to "Fill flash", 0x0004L to "Red-eye auto", 0x0005L to "Red-eye fill",
        0x0006L to "External sync", 0x8001L to "Slow sync", 0x8003L to "Rear sync", 0x8004L to "Wireless",
        0x8021L to "High-speed sync auto", 0x8022L to "High-speed sync fill", 0x8024L to "High-speed sync wireless",
        0x8031L to "Slow sync, red-eye on", 0x8032L to "Slow sync, red-eye off", 0x8041L to "Slow sync wireless", 0x8042L to "Rear sync wireless",
    )

    // Worked out by comparing recordings of real cameras with the menus in Sony's Help Guides; see docs/PROTOCOL_LEVELS.md.
    private val movieFormat = mapOf(
        8L to "XAVC S 4K", 9L to "XAVC S HD", 10L to "XAVC HS 8K", 11L to "XAVC HS 4K", 14L to "XAVC S-I 4K", 15L to "XAVC S-I HD")
    private val creativeLook: Map<Long, String> =
        listOf("ST", "PT", "NT", "VV", "VV2", "FL", "IN", "SH", "BW", "SE").mapIndexed { i, look -> i + 1L to look }.toMap() +
            (1L..6L).associate { 0x100L + it to "Custom Look $it" }
    private fun pictureProfile(raw: Long): String = when (raw) { 0L -> "Off"; in 1L..11L -> "PP$raw"; else -> "Code ${hex(raw)}" }
    private val aspect = mapOf(0x01L to "3:2", 0x02L to "16:9", 0x03L to "4:3", 0x04L to "1:1")
    private val saveDest = mapOf(0x0001L to "Phone only", 0x0010L to "Camera card only", 0x0011L to "Phone + camera card")

    /** [format] with what only the whole entry tells: the zero of the white balance shift, and what "Continuous" means here. */
    fun format(d: PtpPropDesc, v: PtpValue): String {
        val raw = (v as? PtpValue.Num)?.raw ?: return format(d.code, v)
        return when (d.code) {
            SonyCode.CcFilter, SonyCode.AbFilter -> signed(raw - shiftZero(d))
            // Bodies with several speeds call this one Hi.
            SonyCode.DriveMode -> if (SonyDrive.code(raw) == 2L && (raw != 2L || d.choices.any { SonyDrive.code(it.asLong) in 0x8010L..0x8017L })) "Continuous Hi"
                else format(d.code, v)
            else -> format(d.code, v)
        }
    }

    /** No shift sits in the middle of the range the camera states: 192 of 164–220 on new bodies, 128 of 121–135 on older ones. */
    private fun shiftZero(d: PtpPropDesc): Long {
        val all = listOfNotNull(d.rangeMin, d.rangeMax).ifEmpty { d.choices }.map { it.asLong }
        return if (all.size < 2) 0L else (all.min() + all.max()) / 2
    }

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
            SonyCode.ColorTemp -> if (raw == 0L) "—" else "${raw}K"
            SonyCode.FocusMode -> focusModes[raw] ?: hex(raw)
            SonyCode.MeteringMode -> metering[raw] ?: hex(raw)
            SonyCode.ExposureProgram -> programs[raw and 0xFFFF]?.name ?: hex(raw)
            SonyCode.DriveMode -> drive[SonyDrive.code(raw)] ?: hex(raw)
            SonyCode.CompressionSetting -> quality[raw] ?: hex(raw)
            SonyCode.ImageSize -> imageSize[raw] ?: hex(raw)
            SonyCode.AspectRatio -> aspect[raw] ?: hex(raw)
            SonyCode.StillImageSaveDestination -> saveDest[raw] ?: hex(raw)
            SonyCode.DRangeOptimize -> dro[raw] ?: hex(raw)
            SonyCode.FocusArea -> focusArea[raw] ?: hex(raw)
            SonyCode.CcFilter, SonyCode.AbFilter -> signed(raw.toInt().toShort().toLong())
            SonyCode.FlashMode -> flash[raw] ?: hex(raw)
            SonyCode.DpcCompensation, SonyCode.ExposureCompensation2 -> ev((raw.toInt().toShort()).toInt())
            SonyCode.Iso2 -> iso(raw)
            SonyCode.FileFormatMovie -> movieFormat[raw] ?: "Code ${hex(raw)}"
            SonyCode.PictureProfile -> pictureProfile(raw)
            SonyCode.CreativeLook -> creativeLook[raw] ?: "Code ${hex(raw)}"
            SonyCode.LookContrast, SonyCode.LookHighlights, SonyCode.LookShadows, SonyCode.LookSaturation -> signed(raw)
            SonyCode.ZoomFocalLength -> if (raw <= 0L) "—" else millimetres(raw / 1_000_000.0)
            SonyCode.FocusDistance -> if (raw == 0xFFFFFFFFL) "∞" else raw.toString()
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
            SonyCode.FocalLength -> millimetres(raw / 100.0)
            else -> raw.toString()
        }
    }

    fun hex(v: Long) = "0x%X".format(v)

    private fun signed(v: Long) = if (v > 0) "+$v" else "$v"

    private fun millimetres(mm: Double) = (if (mm == Math.rint(mm)) "%.0f" else "%.1f").format(Locale.US, mm) + " mm"

    /**
     * Meaning of a value, for values whose meaning is documented (libgphoto2's Sony tables).
     * Returns null for anything unknown: such values are still listed (they come from the camera),
     * just without a tag.
     */
    fun tag(code: Int, v: PtpValue): String? {
        if (v !is PtpValue.Num) return null
        val raw = v.raw
        return when (code) {
            SonyCode.Iso, SonyCode.Iso2 -> if ((raw and 0x00FFFFFF) == 0x00FFFFFFL) ValueTag.ISO_AUTO else null
            SonyCode.ExposureProgram -> programs[raw and 0xFFFF]?.tag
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
            SonyCode.DriveMode -> when (SonyDrive.plan(raw).kind) {
                DrivePlan.Kind.SINGLE -> ValueTag.DRIVE_SINGLE
                DrivePlan.Kind.CONTINUOUS -> ValueTag.DRIVE_CONTINUOUS
                DrivePlan.Kind.SELF_TIMER, DrivePlan.Kind.SELF_TIMER_MULTI -> ValueTag.DRIVE_SELF_TIMER
                DrivePlan.Kind.BRACKET_CONTINUOUS, DrivePlan.Kind.BRACKET_SINGLE -> ValueTag.DRIVE_BRACKET_EXPOSURE
                DrivePlan.Kind.BRACKET_WB -> ValueTag.DRIVE_BRACKET_WB
                DrivePlan.Kind.BRACKET_DRO -> ValueTag.DRIVE_BRACKET_DRO
                DrivePlan.Kind.UNKNOWN -> null
            }
            SonyCode.PriorityMode -> when (raw) { 0L -> ValueTag.PRIORITY_CAMERA; 1L -> ValueTag.PRIORITY_PHONE; else -> null }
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
            num == 1L && den > 2L -> "1/$den" // half a second is 0.5" on the cameras
            num % den == 0L -> "${num / den}\"" // new bodies send 30 s as 300/10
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

    /** A camera can send a value twice in one list; it is shown once. */
    fun optionsTagged(desc: PtpPropDesc, values: List<PtpValue> = desc.choices): List<PropOption> =
        values.distinct().map { PropOption(key(it), format(desc, it), tag(desc.code, it)) }
}

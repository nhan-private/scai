package app.scai.core.sony

import app.scai.core.camera.PropId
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
    const val Iso = 0xD21E
    const val StillImageSaveDestination = 0xD222

    // Button-like controls (SetControlDeviceB). 1 = release, 2 = press.
    const val AutoFocusButton = 0xD2C1
    const val ShutterButton = 0xD2C2
    const val MovieButton = 0xD2C8
    const val FocusNearFar = 0xD2D1
    const val AfAreaPosition = 0xD2DC

    val buttons = setOf(AutoFocusButton, ShutterButton, MovieButton, FocusNearFar, AfAreaPosition, 0xD2C3, 0xD2C7)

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
        CcFilter -> "WB colour shift (G–M)"
        FocusFound -> "Focus indication"
        ObjectInMemory -> "Images waiting for transfer"
        BatteryLevel -> "Battery"
        FocalLength -> "Focal length"
        ExposeIndex -> "Exposure index"
        else -> "Property 0x%04X".format(code)
    }
}

object SonyFormat {
    private val wb = mapOf(
        0x0002L to "Auto", 0x0004L to "Daylight", 0x8011L to "Shade", 0x8010L to "Cloudy",
        0x0006L to "Incandescent", 0x8001L to "Fluor: warm white", 0x8002L to "Fluor: cool white",
        0x8003L to "Fluor: day white", 0x8004L to "Fluor: daylight", 0x0007L to "Flash",
        0x8030L to "Underwater auto", 0x8012L to "Colour temp / filter", 0x8020L to "Custom 1",
        0x8021L to "Custom 2", 0x8022L to "Custom 3", 0x8023L to "Custom",
    )
    private val focusModes = mapOf(
        0x0001L to "MF", 0x0002L to "AF-S", 0x8004L to "AF-C", 0x8005L to "AF-A", 0x8006L to "DMF",
    )
    private val metering = mapOf(
        0x8001L to "Multi", 0x8002L to "Center", 0x8003L to "Entire screen avg.",
        0x8004L to "Spot (standard)", 0x8005L to "Spot (large)", 0x8006L to "Highlight",
        0x0001L to "Average", 0x0002L to "Center-weighted", 0x0003L to "Multi-spot", 0x0004L to "Spot",
    )
    private val programs = mapOf(
        0x0001L to "M", 0x0002L to "P", 0x0003L to "A", 0x0004L to "S",
        0x8000L to "Intelligent Auto", 0x8001L to "Superior Auto", 0x8015L to "Movie P",
        0x8016L to "Movie A", 0x8017L to "Movie S", 0x8018L to "Movie M",
        0x8050L to "Movie P", 0x8051L to "Movie A", 0x8052L to "Movie S", 0x8053L to "Movie M",
        0x8041L to "S&Q P", 0x8042L to "S&Q A", 0x8043L to "S&Q S", 0x8044L to "S&Q M",
    )
    private val drive = mapOf(
        0x0001L to "Single", 0x0002L to "Continuous Hi", 0x8012L to "Continuous Lo",
        0x8015L to "Continuous Mid", 0x8010L to "Continuous Hi+", 0x8003L to "Self-timer 10 s",
        0x8004L to "Self-timer 2 s", 0x8005L to "Self-timer 5 s", 0x8008L to "Self-timer cont. 10 s ×3",
        0x8009L to "Self-timer cont. 10 s ×5", 0x8337L to "Bracket single 0.3EV ×3",
        0x8537L to "Bracket single 0.3EV ×5", 0x8357L to "Bracket cont. 0.3EV ×3",
        0x8557L to "Bracket cont. 0.3EV ×5", 0x8018L to "WB bracket Lo", 0x8028L to "WB bracket Hi",
        0x8019L to "DRO bracket Lo", 0x8029L to "DRO bracket Hi",
    )
    private val quality = mapOf(
        0x01L to "Light", 0x02L to "Standard", 0x03L to "Fine", 0x04L to "Extra fine",
        0x10L to "RAW", 0x11L to "RAW + JPEG (Light)", 0x12L to "RAW + JPEG (Std)",
        0x13L to "RAW + JPEG (Fine)", 0x14L to "RAW + JPEG (X.Fine)",
    )
    private val imageSize = mapOf(0x01L to "L", 0x02L to "M", 0x03L to "S")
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
            SonyCode.ExposureProgram -> programs[raw] ?: hex(raw)
            SonyCode.DriveMode -> drive[raw] ?: hex(raw)
            SonyCode.CompressionSetting -> quality[raw] ?: hex(raw)
            SonyCode.ImageSize -> imageSize[raw] ?: hex(raw)
            SonyCode.AspectRatio -> aspect[raw] ?: hex(raw)
            SonyCode.StillImageSaveDestination -> saveDest[raw] ?: hex(raw)
            SonyCode.BatteryLevel -> if (raw.toInt().toByte() < 0) "—" else "$raw%"
            SonyCode.FocalLength -> "${raw / 100} mm"
            else -> raw.toString()
        }
    }

    fun hex(v: Long) = "0x%X".format(v)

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
}

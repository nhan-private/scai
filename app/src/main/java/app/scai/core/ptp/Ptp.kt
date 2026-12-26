package app.scai.core.ptp

import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** PTP (ISO 15740) / MTP constants used by SCAI. */
object PtpOp {
    const val GetDeviceInfo = 0x1001
    const val OpenSession = 0x1002
    const val CloseSession = 0x1003
    const val GetStorageIDs = 0x1004
    const val GetStorageInfo = 0x1005
    const val GetNumObjects = 0x1006
    const val GetObjectHandles = 0x1007
    const val GetObjectInfo = 0x1008
    const val GetObject = 0x1009
    const val GetThumb = 0x100A
    const val DeleteObject = 0x100B
    const val InitiateCapture = 0x100E
    const val GetDevicePropDesc = 0x1014
    const val GetDevicePropValue = 0x1015
    const val SetDevicePropValue = 0x1016
    const val GetPartialObject = 0x101B
    /** MTP: one property of an object, such as its size in 64 bits. */
    const val GetObjectPropValue = 0x9803

    // Sony SDIO extensions (documented by libgphoto2 and Sony Camera Remote SDK behaviour).
    const val SonySdioConnect = 0x9201
    const val SonyGetSdioExtDeviceInfo = 0x9202
    const val SonyGetDevicePropDesc = 0x9203
    const val SonyGetDevicePropValue = 0x9204
    const val SonySetControlDeviceA = 0x9205
    const val SonyGetControlDeviceDesc = 0x9206
    const val SonySetControlDeviceB = 0x9207
    const val SonyGetAllDevicePropData = 0x9209
}

object PtpRc {
    const val OK = 0x2001
    const val GeneralError = 0x2002
    const val SessionNotOpen = 0x2003
    const val OperationNotSupported = 0x2005
    const val ParameterNotSupported = 0x2006
    const val IncompleteTransfer = 0x2007
    const val InvalidObjectHandle = 0x2009
    const val AccessDenied = 0x200F
    const val StoreFull = 0x200C
    const val DeviceBusy = 0x2019
    const val SessionAlreadyOpen = 0x201E

    fun name(code: Int): String = when (code) {
        OK -> "OK"
        GeneralError -> "GeneralError"
        SessionNotOpen -> "SessionNotOpen"
        OperationNotSupported -> "OperationNotSupported"
        ParameterNotSupported -> "ParameterNotSupported"
        IncompleteTransfer -> "IncompleteTransfer"
        InvalidObjectHandle -> "InvalidObjectHandle"
        AccessDenied -> "AccessDenied"
        StoreFull -> "StoreFull"
        DeviceBusy -> "DeviceBusy"
        SessionAlreadyOpen -> "SessionAlreadyOpen"
        else -> "0x%04X".format(code)
    }
}

object PtpEvent {
    const val ObjectAdded = 0x4002
    const val DevicePropChanged = 0x4006
    const val StoreFull = 0x400A
    const val CaptureComplete = 0x400D
    const val SonyObjectAdded = 0xC201
    const val SonyObjectRemoved = 0xC202
    const val SonyPropertyChanged = 0xC203
}

object PtpFormat {
    const val Association = 0x3001
    const val Undefined = 0x3000
    const val ExifJpeg = 0x3801
    const val Tiff = 0x380D
    const val Mp4 = 0xB982 // MTP "MP4 container" (0x300B is MPEG)
    const val Avi = 0x300A
    const val Mpeg = 0x300B
    const val SonyRaw = 0xB101
    const val Heif = 0xB301
}

/** PTP data type codes. */
object PtpType {
    const val INT8 = 0x0001
    const val UINT8 = 0x0002
    const val INT16 = 0x0003
    const val UINT16 = 0x0004
    const val INT32 = 0x0005
    const val UINT32 = 0x0006
    const val INT64 = 0x0007
    const val UINT64 = 0x0008
    const val INT128 = 0x0009
    const val UINT128 = 0x000A
    const val ARRAY_FLAG = 0x4000
    const val STR = 0xFFFF

    fun scalarSize(type: Int): Int = when (type and 0x0FFF) {
        INT8, UINT8 -> 1
        INT16, UINT16 -> 2
        INT32, UINT32 -> 4
        INT64, UINT64 -> 8
        INT128, UINT128 -> 16
        else -> -1
    }
}

class PtpException(message: String, val responseCode: Int = 0) : Exception(message)

/** Little-endian reader over a PTP dataset. */
class PtpReader(val data: ByteArray, var pos: Int = 0, val end: Int = data.size) {
    val remaining: Int get() = end - pos

    private fun need(n: Int) {
        if (pos + n > end) throw PtpException("Dataset truncated at $pos (+$n of $end)")
    }

    fun u8(): Int { need(1); return data[pos++].toInt() and 0xFF }
    fun s8(): Int { need(1); return data[pos++].toInt() }
    fun u16(): Int { need(2); val v = (data[pos].toInt() and 0xFF) or ((data[pos + 1].toInt() and 0xFF) shl 8); pos += 2; return v }
    /** The next u16 without moving on. */
    fun peekU16(): Int { val at = pos; return u16().also { pos = at } }
    fun s16(): Int = u16().toShort().toInt()
    fun u32(): Long { need(4); val v = ByteBuffer.wrap(data, pos, 4).order(ByteOrder.LITTLE_ENDIAN).int.toLong() and 0xFFFFFFFFL; pos += 4; return v }
    fun s32(): Int { need(4); val v = ByteBuffer.wrap(data, pos, 4).order(ByteOrder.LITTLE_ENDIAN).int; pos += 4; return v }
    fun u64(): Long { need(8); val v = ByteBuffer.wrap(data, pos, 8).order(ByteOrder.LITTLE_ENDIAN).long; pos += 8; return v }
    fun skip(n: Int) { need(n); pos += n }

    /** PTP string: u8 char count (including NUL) followed by UTF-16LE code units. */
    fun string(): String {
        val count = u8()
        if (count == 0) return ""
        need(count * 2)
        val sb = StringBuilder(count)
        for (i in 0 until count) {
            val c = ((data[pos].toInt() and 0xFF) or ((data[pos + 1].toInt() and 0xFF) shl 8)).toChar()
            pos += 2
            if (c != '\u0000') sb.append(c)
        }
        return sb.toString()
    }

    fun u16Array(): IntArray {
        val n = u32()
        if (n < 0 || n > 65536) throw PtpException("Implausible array length $n")
        return IntArray(n.toInt()) { u16() }
    }

    fun u32Array(): LongArray {
        val n = u32()
        if (n < 0 || n > 1_000_000) throw PtpException("Implausible array length $n")
        return LongArray(n.toInt()) { u32() }
    }

    /** Reads a value of the given PTP type and returns it as a [PtpValue]. */
    fun value(type: Int): PtpValue = when {
        type == PtpType.STR -> PtpValue.Str(string())
        type and PtpType.ARRAY_FLAG != 0 -> {
            val elemType = type and 0x0FFF
            val n = u32().toInt()
            if (n < 0 || n > 65536) throw PtpException("Implausible array length $n")
            val items: List<PtpValue> = List(n) { value(elemType) }
            PtpValue.Arr(items)
        }
        else -> when (type) {
            PtpType.INT8 -> PtpValue.Num(s8().toLong(), type)
            PtpType.UINT8 -> PtpValue.Num(u8().toLong(), type)
            PtpType.INT16 -> PtpValue.Num(s16().toLong(), type)
            PtpType.UINT16 -> PtpValue.Num(u16().toLong(), type)
            PtpType.INT32 -> PtpValue.Num(s32().toLong(), type)
            PtpType.UINT32 -> PtpValue.Num(u32(), type)
            PtpType.INT64, PtpType.UINT64 -> PtpValue.Num(u64(), type)
            PtpType.INT128, PtpType.UINT128 -> { val lo = u64(); skip(8); PtpValue.Num(lo, type) }
            else -> throw PtpException("Unknown PTP data type 0x%04X".format(type))
        }
    }
}

/** Little-endian writer for PTP datasets. */
class PtpWriter {
    private val out = ByteArrayOutputStream()
    fun u8(v: Int) = apply { out.write(v and 0xFF) }
    fun u16(v: Int) = apply { out.write(v and 0xFF); out.write((v shr 8) and 0xFF) }
    fun u32(v: Long) = apply { for (i in 0 until 4) out.write(((v shr (8 * i)) and 0xFF).toInt()) }
    fun u64(v: Long) = apply { for (i in 0 until 8) out.write(((v shr (8 * i)) and 0xFF).toInt()) }
    fun bytes(b: ByteArray) = apply { out.write(b) }
    fun string(s: String) = apply {
        if (s.isEmpty()) { u8(0); return@apply }
        u8(s.length + 1)
        s.forEach { u16(it.code) }
        u16(0)
    }

    fun value(v: PtpValue, type: Int): PtpWriter = apply {
        when (v) {
            is PtpValue.Str -> string(v.text)
            is PtpValue.Arr -> { u32(v.items.size.toLong()); v.items.forEach { value(it, type and 0x0FFF) } }
            is PtpValue.Num -> when (PtpType.scalarSize(type)) {
                1 -> u8(v.raw.toInt())
                2 -> u16(v.raw.toInt())
                4 -> u32(v.raw)
                8 -> u64(v.raw)
                16 -> { u64(v.raw); u64(0) }
                else -> throw PtpException("Cannot encode type 0x%04X".format(type))
            }
        }
    }

    fun toByteArray(): ByteArray = out.toByteArray()
}

sealed class PtpValue {
    data class Num(val raw: Long, val type: Int) : PtpValue() {
        override fun toString() = raw.toString()
    }
    data class Str(val text: String) : PtpValue()
    data class Arr(val items: List<PtpValue>) : PtpValue()

    val asLong: Long get() = (this as? Num)?.raw ?: 0L
    val asInt: Int get() = asLong.toInt()
}

data class PtpDeviceInfo(
    val standardVersion: Int,
    val vendorExtensionId: Long,
    val vendorExtensionVersion: Int,
    val vendorExtensionDesc: String,
    val functionalMode: Int,
    val operations: Set<Int>,
    val events: Set<Int>,
    val properties: Set<Int>,
    val captureFormats: Set<Int>,
    val imageFormats: Set<Int>,
    val manufacturer: String,
    val model: String,
    val deviceVersion: String,
    val serialNumber: String,
) {
    fun supports(op: Int) = op in operations

    companion object {
        fun parse(data: ByteArray): PtpDeviceInfo {
            val r = PtpReader(data)
            return PtpDeviceInfo(
                standardVersion = r.u16(),
                vendorExtensionId = r.u32(),
                vendorExtensionVersion = r.u16(),
                vendorExtensionDesc = r.string(),
                functionalMode = r.u16(),
                operations = r.u16Array().toSet(),
                events = r.u16Array().toSet(),
                properties = r.u16Array().toSet(),
                captureFormats = r.u16Array().toSet(),
                imageFormats = r.u16Array().toSet(),
                manufacturer = r.string(),
                model = r.string(),
                deviceVersion = r.string(),
                serialNumber = if (r.remaining > 0) r.string() else "",
            )
        }
    }
}

data class PtpObjectInfo(
    val storageId: Long,
    val format: Int,
    val protection: Int,
    val compressedSize: Long,
    val thumbFormat: Int,
    val thumbSize: Long,
    val thumbWidth: Long,
    val thumbHeight: Long,
    val imageWidth: Long,
    val imageHeight: Long,
    val bitDepth: Long,
    val parent: Long,
    val associationType: Int,
    val associationDesc: Long,
    val sequence: Long,
    val filename: String,
    val captureDate: String,
    val modificationDate: String,
) {
    val isFolder: Boolean get() = format == PtpFormat.Association

    companion object {
        /** The size field has 32 bits; this value stands for "4 GB or more" (MTP) or "not known" (PTP). */
        const val SIZE_4GB_OR_MORE = 0xFFFFFFFFL
        /** MTP object property with the size in 64 bits. */
        const val PROP_OBJECT_SIZE = 0xDC04

        fun parse(data: ByteArray): PtpObjectInfo {
            val r = PtpReader(data)
            return PtpObjectInfo(
                storageId = r.u32(), format = r.u16(), protection = r.u16(),
                compressedSize = r.u32(), thumbFormat = r.u16(), thumbSize = r.u32(),
                thumbWidth = r.u32(), thumbHeight = r.u32(), imageWidth = r.u32(),
                imageHeight = r.u32(), bitDepth = r.u32(), parent = r.u32(),
                associationType = r.u16(), associationDesc = r.u32(), sequence = r.u32(),
                filename = r.string(),
                captureDate = if (r.remaining > 0) r.string() else "",
                modificationDate = if (r.remaining > 0) r.string() else "",
            )
        }
    }
}

data class PtpStorageInfo(
    val storageType: Int,
    val filesystemType: Int,
    val accessCapability: Int,
    val maxCapacity: Long,
    val freeSpaceBytes: Long,
    val freeSpaceImages: Long,
    val description: String,
    val volumeLabel: String,
) {
    companion object {
        fun parse(data: ByteArray): PtpStorageInfo {
            val r = PtpReader(data)
            return PtpStorageInfo(
                storageType = r.u16(), filesystemType = r.u16(), accessCapability = r.u16(),
                maxCapacity = r.u64(), freeSpaceBytes = r.u64(), freeSpaceImages = r.u32(),
                description = r.string(), volumeLabel = if (r.remaining > 0) r.string() else "",
            )
        }
    }
}

/** Property descriptor, either standard PTP or Sony's extended variant. */
data class PtpPropDesc(
    val code: Int,
    val dataType: Int,
    /** The camera accepts a new value right now. Sony: decided by [SonyAccess] from [getSet] and [enabled]. */
    val writable: Boolean,
    /** Sony-specific: 0 = disabled, 1 = enabled, 2 = display only. Always 1 for standard PTP. */
    val enabled: Int,
    val factoryDefault: PtpValue,
    val current: PtpValue,
    val formFlag: Int,
    val rangeMin: PtpValue? = null,
    val rangeMax: PtpValue? = null,
    val rangeStep: PtpValue? = null,
    /** The enumeration as sent. Sony 3.00 sends two lists: this is the first, the values that can be set right now. */
    val enumValues: List<PtpValue> = emptyList(),
    /** Sony 3.00 only: the second list, every value this camera knows for the setting. */
    val knownValues: List<PtpValue> = emptyList(),
    /** The access byte as the camera sent it (diagnostics). */
    val getSet: Int = if (writable) 1 else 0,
) {
    val isEnum: Boolean get() = formFlag == FORM_ENUM
    val isRange: Boolean get() = formFlag == FORM_RANGE

    /**
     * The values to show. While the setting can be changed these are the ones the camera takes now; a locked setting has
     * an empty first list, so its known values are shown for information.
     */
    val choices: List<PtpValue> get() = enumValues.ifEmpty { knownValues }

    companion object {
        const val FORM_NONE = 0
        const val FORM_RANGE = 1
        const val FORM_ENUM = 2

        /** Standard PTP DevicePropDesc dataset. */
        fun parseStandard(data: ByteArray): PtpPropDesc {
            val r = PtpReader(data)
            val code = r.u16()
            val type = r.u16()
            val getSet = r.u8()
            val def = r.value(type)
            val cur = r.value(type)
            return parseForm(r, PtpPropDesc(code, type, getSet == 1, 1, def, cur, FORM_NONE, getSet = getSet), secondList = false)
        }

        /** Sony extended descriptor: code, type, getset (u8), isEnabled (u8), default, current, form. */
        fun parseSony(r: PtpReader, level: Int): PtpPropDesc {
            val code = r.u16()
            val type = r.u16()
            val getSet = r.u8()
            val enabled = r.u8()
            val def = r.value(type)
            val cur = r.value(type)
            return parseForm(r, PtpPropDesc(code, type, SonyAccess.writable(code, getSet, enabled, level), enabled, def, cur, FORM_NONE, getSet = getSet), secondList = true)
        }

        private fun parseForm(r: PtpReader, d: PtpPropDesc, secondList: Boolean): PtpPropDesc {
            val type = d.dataType
            return when (val form = r.u8()) {
                FORM_RANGE -> d.copy(formFlag = form, rangeMin = r.value(type), rangeMax = r.value(type), rangeStep = r.value(type))
                FORM_ENUM -> {
                    val values = List(r.u16()) { r.value(type) }
                    // What follows is either the length of the second list or the code of the next property (0x5000 and up).
                    val known = if (secondList && r.remaining >= 2 && r.peekU16() < SECOND_LIST_MAX) List(r.u16()) { r.value(type) } else emptyList()
                    d.copy(formFlag = form, enumValues = values, knownValues = known)
                }
                else -> d
            }
        }

        /** libgphoto2 uses the same limit (ptp-pack.c, ptp_unpack_Sony_DPD). */
        private const val SECOND_LIST_MAX = 0x200
    }
}

/**
 * Whether a Sony setting can be changed now. The two protocol levels mark this differently; the rules follow libgphoto2
 * (ptp-pack.c, ptp_unpack_Sony_DPD). In 2.00 the access byte is 0 for many settings that can be set, ISO among them, so
 * there the enabled byte decides, and only for [SETTINGS]: a status value is "enabled" as well.
 */
object SonyAccess {
    const val LEVEL_2 = 200
    const val LEVEL_3 = 300

    fun writable(code: Int, getSet: Int, enabled: Int, level: Int): Boolean = when {
        level >= LEVEL_3 -> getSet == 1 && enabled == 1
        getSet and CONTROL != 0 -> true
        enabled == 1 -> getSet == 1 || code in SETTINGS
        // Marked "display only" in 2.00, and still settable.
        enabled == 2 -> code == FOCUS_MODE || code == METERING || code == FLASH_MODE
        else -> false
    }

    /** A button or lock that is pressed with SetControlDeviceB. */
    private const val CONTROL = 0x80
    private const val FOCUS_MODE = 0x500A
    private const val METERING = 0x500B
    private const val FLASH_MODE = 0x500C

    /** The codes that are settings, not states: those libgphoto2 changes on Sony cameras (config.c), and named ones of the same kind. */
    private val SETTINGS = setOf(
        0x5004, 0x5005, 0x5007, FOCUS_MODE, METERING, FLASH_MODE, 0x500E, 0x5010, 0x5013,
        0xD0D9, 0xD0DB, 0xD0DF, 0xD156,
        0xD200, 0xD201, 0xD203, 0xD20D, 0xD20F, 0xD210, 0xD211, 0xD219, 0xD21B, 0xD21C, 0xD21E, 0xD222, 0xD224, 0xD226, 0xD229,
        0xD22C, 0xD231, 0xD23F, 0xD240, 0xD241, 0xD242, 0xD252, 0xD253, 0xD254, 0xD255, 0xD25A, 0xD268, 0xD269, 0xD26A,
    )
}

/** What [SonyPropParser] made of one reply. [error] tells why entries are missing, when some are. */
class SonyPropTable(val entries: Map<Int, PtpPropDesc>, val announced: Int, val error: String? = null)

/**
 * Parses the response of Sony GetAllDevicePropData (0x9209).
 * Layout: u32 count, u32 reserved, then [count] Sony property descriptors.
 *
 * Checked against the reply of a real α7S III in level 3.00 (libgphoto2, camlibs/ptp2/cameras/sony-a7sm3.txt): 320 entries,
 * each enumeration with two lists, read to the last byte.
 */
object SonyPropParser {
    /** An entry of a kind SCAI cannot read ends the table there; the entries before it stay usable. */
    fun parse(data: ByteArray, level: Int): SonyPropTable {
        val r = PtpReader(data)
        val count = r.u32()
        r.u32()
        if (count > 4096) throw PtpException("Implausible property count $count")
        val out = LinkedHashMap<Int, PtpPropDesc>()
        for (i in 0 until count.toInt()) {
            try {
                val d = PtpPropDesc.parseSony(r, level)
                if (!plausibleCode(d.code)) throw PtpException("Desynchronised at property 0x%04X".format(d.code))
                out[d.code] = d
            } catch (e: Exception) {
                if (out.isEmpty()) throw PtpException("Unable to parse Sony property data (${data.size} bytes): ${e.message}")
                return SonyPropTable(out, count.toInt(), "stopped after $i of $count entries: ${e.message}")
            }
        }
        return SonyPropTable(out, count.toInt())
    }

    private fun plausibleCode(code: Int) = code in 0x5000..0x5FFF || code in 0xD000..0xEFFF
}

/** Utility: finds a JPEG (SOI..EOI) inside a buffer, used for Sony live view objects. */
object JpegLocator {
    fun locate(buf: ByteArray, length: Int = buf.size): IntRange? {
        // Sony live view object: u32 offset to JPEG, u32 JPEG size, then focus/frame info.
        if (length >= 8) {
            val off = ByteBuffer.wrap(buf, 0, 4).order(ByteOrder.LITTLE_ENDIAN).int
            val size = ByteBuffer.wrap(buf, 4, 4).order(ByteOrder.LITTLE_ENDIAN).int
            if (off in 8 until length - 2 && size > 2 && off + size <= length &&
                buf[off] == 0xFF.toByte() && buf[off + 1] == 0xD8.toByte()
            ) return off until off + size
        }
        var start = -1
        for (i in 0 until length - 1) {
            if (buf[i] == 0xFF.toByte() && buf[i + 1] == 0xD8.toByte()) { start = i; break }
        }
        if (start < 0) return null
        var endIdx = -1
        var i = length - 2
        while (i > start) {
            if (buf[i] == 0xFF.toByte() && buf[i + 1] == 0xD9.toByte()) { endIdx = i + 2; break }
            i--
        }
        return if (endIdx > start) start until endIdx else null
    }
}

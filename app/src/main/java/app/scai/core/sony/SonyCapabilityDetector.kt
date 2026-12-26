package app.scai.core.sony

import app.scai.core.camera.Capability
import app.scai.core.ptp.PtpOp
import app.scai.core.ptp.PtpReader
import app.scai.core.ptp.SonyAccess

/**
 * Codes reported by Sony GetSDIOExtDeviceInfo (0x9202): protocol version, supported property
 * codes and supported control (button) codes. Layout as documented by libgphoto2
 * (`ptp_sony_get_vendorpropcodes`): u16 version, u32 n + n×u16 properties,
 * optionally u32 m + m×u16 controls.
 */
data class SonyVendorInfo(val protocolVersion: Int, val propertyCodes: Set<Int>, val controlCodes: Set<Int>) {
    val allCodes: Set<Int> get() = propertyCodes + controlCodes

    companion object {
        val EMPTY = SonyVendorInfo(0, emptySet(), emptySet())

        fun parse(data: ByteArray): SonyVendorInfo {
            if (data.size < 2) return EMPTY
            val r = PtpReader(data)
            val version = r.u16()
            val props = runCatching { r.u16Array().toSet() }.getOrDefault(emptySet())
            val controls = if (r.remaining >= 4) runCatching { r.u16Array().toSet() }.getOrDefault(emptySet()) else emptySet()
            return SonyVendorInfo(version, props, controls)
        }
    }
}

/** Capabilities plus a human-readable reason for each decision (shown in Diagnostics). */
data class CapabilityReport(
    val capabilities: Set<Capability>,
    /** Why each capability is present or absent. */
    val evidence: Map<Capability, String>,
)

/**
 * Derives a Sony PC Remote session's capabilities from what the camera itself reports:
 * PTP DeviceInfo operations, the SDIO vendor code lists and the property table. Nothing is
 * granted by model name. A capability that depends on an operation or code the camera does not
 * report is left out.
 */
object SonyCapabilityDetector {

    fun detect(
        operations: Set<Int>,
        deviceInfoProperties: Set<Int>,
        vendor: SonyVendorInfo,
        propertyTable: Set<Int>,
    ): CapabilityReport {
        val codes = vendor.allCodes + deviceInfoProperties + propertyTable
        val caps = mutableSetOf<Capability>()
        val why = linkedMapOf<Capability, String>()
        fun decide(c: Capability, ok: Boolean, yes: String, no: String) {
            if (ok) caps += c
            why[c] = if (ok) yes else no
        }
        fun has(code: Int) = code in codes
        fun hex(code: Int) = "0x%04X".format(code)

        val buttons = PtpOp.SonySetControlDeviceB in operations
        val getObject = PtpOp.GetObject in operations
        val getInfo = PtpOp.GetObjectInfo in operations

        decide(Capability.PROPERTY_CONTROL, PtpOp.SonySetControlDeviceA in operations && propertyTable.isNotEmpty(),
            "SetControlDeviceA supported and the camera returned ${propertyTable.size} properties",
            "SetControlDeviceA missing or the property table is empty")
        decide(Capability.STILL_CAPTURE, buttons && has(SonyCode.ShutterButton),
            "Shutter control ${hex(SonyCode.ShutterButton)} reported",
            "Shutter control ${hex(SonyCode.ShutterButton)} or SetControlDeviceB not reported")
        decide(Capability.HALF_PRESS, buttons && has(SonyCode.AutoFocusButton),
            "AF control ${hex(SonyCode.AutoFocusButton)} reported",
            "AF control ${hex(SonyCode.AutoFocusButton)} not reported")
        decide(Capability.DIRECT_TRANSFER_ORIGINAL,
            Capability.STILL_CAPTURE in caps && getObject && getInfo && has(SonyCode.ObjectInMemory),
            "Capture buffer ${hex(SonyCode.ObjectInMemory)} + GetObject/GetObjectInfo reported",
            "Capture buffer property or GetObject/GetObjectInfo not reported")
        decide(Capability.CONTINUOUS_SHOOTING, Capability.STILL_CAPTURE in caps && has(SonyCode.DriveMode),
            "Drive mode ${hex(SonyCode.DriveMode)} reported (burst = shutter held in a continuous drive mode)",
            "Drive mode property not reported")
        // Sony serves live view as the virtual object 0xFFFFC002 via GetObject; the camera does not
        // advertise it separately, so this is protocol-inferred and confirmed when frames arrive.
        decide(Capability.LIVE_VIEW, getObject && PtpOp.SonySdioConnect in operations,
            "GetObject + SDIO remote mode (live view object 0xFFFFC002; confirmed by first frame)",
            "GetObject or SDIO remote operations not reported")
        decide(Capability.MOVIE_RECORD, buttons && has(SonyCode.MovieButton),
            "Movie control ${hex(SonyCode.MovieButton)} reported",
            "Movie control ${hex(SonyCode.MovieButton)} not reported")
        decide(Capability.TOUCH_AF, has(SonyCode.AfAreaPosition),
            "AF area position ${hex(SonyCode.AfAreaPosition)} reported",
            "AF area position ${hex(SonyCode.AfAreaPosition)} not reported")
        decide(Capability.MANUAL_FOCUS_DRIVE, buttons && has(SonyCode.FocusNearFar),
            "Focus near/far ${hex(SonyCode.FocusNearFar)} reported",
            "Focus near/far ${hex(SonyCode.FocusNearFar)} not reported")
        val keys = magnifierKeys(operations, codes)
        val value = magnifierValue(operations, vendor, propertyTable)
        decide(Capability.FOCUS_MAGNIFY, keys || value,
            if (keys) "Focus magnifier controls ${hex(SonyCode.FocusMagnifier)}/${hex(SonyCode.FocusMagnifierCancel)} reported (libgphoto2-documented; not verified on hardware)"
            else "Focus magnifier setting ${hex(SonyCode.FocusMagnifierSetting)} reported in protocol 3.00 (libgphoto2-documented; not verified on hardware)",
            "Neither the focus magnifier controls ${hex(SonyCode.FocusMagnifier)}/${hex(SonyCode.FocusMagnifierCancel)} nor the setting ${hex(SonyCode.FocusMagnifierSetting)} reported")
        val arrows = listOf(SonyCode.RemoteKeyUp, SonyCode.RemoteKeyDown, SonyCode.RemoteKeyLeft, SonyCode.RemoteKeyRight).all { has(it) }
        decide(Capability.FOCUS_MAGNIFY_MOVE, if (keys) arrows else value,
            if (keys) "Remote arrow keys ${hex(SonyCode.RemoteKeyUp)}–${hex(SonyCode.RemoteKeyRight)} reported"
            else "Position is part of the focus magnifier setting ${hex(SonyCode.FocusMagnifierSetting)}",
            "Remote arrow keys not reported (or no focus magnifier)")
        decide(Capability.BATTERY_INFO, SonyCode.BatteryLevel in propertyTable,
            "Battery level ${hex(SonyCode.BatteryLevel)} in property table",
            "Battery level not in property table")
        return CapabilityReport(caps, why)
    }

    /** The camera has magnifier keys. They come first where a camera should offer the value as well: a key does what the button on the body does. */
    fun magnifierKeys(operations: Set<Int>, codes: Set<Int>): Boolean =
        PtpOp.SonySetControlDeviceB in operations && SonyCode.FocusMagnifier in codes && SonyCode.FocusMagnifierCancel in codes

    /** The magnifier is a value that can be set ([SonyMagnifier]). In 2.00 the same code is a status on some bodies, so only in 3.00. */
    private fun magnifierValue(operations: Set<Int>, vendor: SonyVendorInfo, propertyTable: Set<Int>): Boolean =
        PtpOp.SonySetControlDeviceA in operations && vendor.protocolVersion >= SonyAccess.LEVEL_3 && SonyCode.FocusMagnifierSetting in propertyTable
}

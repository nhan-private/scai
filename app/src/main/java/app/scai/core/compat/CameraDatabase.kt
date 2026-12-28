package app.scai.core.compat

import app.scai.core.camera.Verification

/**
 * Sony camera compatibility knowledge base.
 *
 * Sources: Sony Help Guides (connection menus: "PC Remote", "USB Streaming", "Ctrl w/ Smartphone",
 * "Bluetooth Rmt Ctrl"), Sony's Camera Remote API supported-model list (legacy Wi-Fi API),
 * Sony Camera Remote SDK supported-model list, and libgphoto2's Sony PTP support.
 *
 * IMPORTANT: SCAI has not been verified on physical cameras. [Support] is therefore the
 * documented/expected support, and every row's [FeatureRow.verification] is
 * [Verification.NOT_VERIFIED] unless the row is documented as unsupported. Only a recorded hardware
 * result ([CompatibilityRegistry]) can raise a row to FULL or PARTIAL.
 */
enum class Family(val label: String) {
    ALPHA_FF("Alpha full-frame"), ALPHA_APSC("Alpha APS-C"), ALPHA_A_MOUNT("Alpha A-mount (SLT/DSLR)"),
    NEX("NEX (early E-mount)"), CINEMA("Cinema Line"), ZV("ZV vlog"), RX("Cyber-shot RX"),
    CYBERSHOT("Cyber-shot compact"), LENS_STYLE("Lens-style (QX)"), ACTION("Action Cam"), HANDYCAM("Handycam"),
    INDUSTRIAL("Industrial camera"),
}

enum class Generation(val label: String, val description: String) {
    LEGACY("Legacy", "Copies files over USB only. SCAI cannot control this camera."),
    REMOTE_API("Camera Remote API era (2013–2016)", "Control over Wi-Fi. Some models also work over USB, where settings change one step at a time."),
    PC_REMOTE("PC Remote era (2016–2020)", "Control, Live View and saving photos over USB. Wi-Fi works through the camera's Smart Remote or Imaging Edge function."),
    CREATORS("Creators' App era (2020+)", "Full control over USB, and video over USB Streaming. Wi-Fi works once Access Authen. is off on the camera."),
}

enum class Conn { USB_PC_REMOTE, USB_MTP, USB_STREAMING, WIFI_REMOTE_API, WIFI_PTP_IP, BLE_REMOTE, HDMI }

enum class Support(val label: String) {
    FULL("Supported"),
    PARTIAL("Partly supported"),
    CAMERA("Not on this camera"),
    PLATFORM("Not possible from a phone"),
}

/** Expected support from documentation ([support]) and the verified state ([verification]). */
data class FeatureRow(
    val feature: String,
    val support: Support,
    val via: String,
    val note: String = "",
    val verification: Verification = defaultVerification(support),
    /** Where [verification] comes from: documentation, or a hardware evidence file. */
    val source: String = if (verification == Verification.UNSUPPORTED) "Sony documentation / protocol" else "Sony documentation; no hardware test",
)

/** Documented support never counts as verified: only unsupported rows have a definite state. */
fun defaultVerification(support: Support): Verification =
    if (support == Support.CAMERA || support == Support.PLATFORM) Verification.UNSUPPORTED else Verification.NOT_VERIFIED

data class CameraModel(
    val code: String,
    val name: String,
    val family: Family,
    val year: Int,
    val generation: Generation,
    val connections: Set<Conn>,
    val helpGuide: String? = null,
    val notes: List<String> = emptyList(),
    /** Firmware needed for a listed connection, e.g. "USB Streaming: 2.00". */
    val firmware: List<String> = emptyList(),
) {
    fun matches(q: String): Boolean {
        val n = q.trim().lowercase().replace("α", "a").replace(" ", "")
        if (n.isEmpty()) return true
        return code.lowercase().replace(" ", "").contains(n) || name.lowercase().replace("α", "a").replace(" ", "").contains(n)
    }
}

object CameraDatabase {
    private val U = Conn.USB_PC_REMOTE; private val M = Conn.USB_MTP; private val S = Conn.USB_STREAMING
    private val W = Conn.WIFI_REMOTE_API; private val P = Conn.WIFI_PTP_IP; private val B = Conn.BLE_REMOTE; private val H = Conn.HDMI

    private fun m(code: String, name: String, f: Family, y: Int, g: Generation, vararg c: Conn, notes: List<String> = emptyList(), fw: List<String> = emptyList(), helpGuide: String? = null) =
        CameraModel(code, name, f, y, g, c.toSet(), helpGuide = helpGuide, notes = notes, firmware = fw)

    val models: List<CameraModel> = listOf(
        // ---------------- Creators' App era
        m("ILCE-7RM6", "α7R VI", Family.ALPHA_FF, 2026, Generation.CREATORS, U, M, S, P, B, H, notes = listOf("This model has two USB ports. In its menu, set the USB connection mode for the port you use."),
            helpGuide = "https://helpguide.sony.net/ilc/2620/v1/en/"),
        m("ILCE-1M2", "α1 II", Family.ALPHA_FF, 2024, Generation.CREATORS, U, M, S, P, B, H),
        m("ILCE-1", "α1", Family.ALPHA_FF, 2021, Generation.CREATORS, U, M, S, P, B, H, fw = listOf("USB Streaming: 2.00")),
        m("ILCE-9M3", "α9 III", Family.ALPHA_FF, 2023, Generation.CREATORS, U, M, S, P, B, H),
        m("ILCE-7RM5", "α7R V", Family.ALPHA_FF, 2022, Generation.CREATORS, U, M, S, P, B, H),
        m("ILCE-7M5", "α7 V", Family.ALPHA_FF, 2025, Generation.CREATORS, U, M, S, P, B, H,
            helpGuide = "https://helpguide.sony.net/ilc/2540/v1/en/"),
        m("ILCE-7M4", "α7 IV", Family.ALPHA_FF, 2021, Generation.CREATORS, U, M, S, P, B, H),
        m("ILCE-7SM3", "α7S III", Family.ALPHA_FF, 2020, Generation.CREATORS, U, M, S, P, B, H, fw = listOf("USB Streaming: 2.00")),
        m("ILCE-7CM2", "α7C II", Family.ALPHA_FF, 2023, Generation.CREATORS, U, M, S, P, B, H),
        m("ILCE-7CR", "α7CR", Family.ALPHA_FF, 2023, Generation.CREATORS, U, M, S, P, B, H),
        m("ILCE-7C", "α7C", Family.ALPHA_FF, 2020, Generation.PC_REMOTE, U, M, W, B, H, notes = listOf("This model has no USB Streaming, so it cannot send video to a phone.")),
        m("ILCE-6700", "α6700", Family.ALPHA_APSC, 2023, Generation.CREATORS, U, M, S, P, B, H),
        m("ILME-FX5", "FX5", Family.CINEMA, 2026, Generation.CREATORS, U, M, S, H, notes = listOf("On this model set [USB Cnct Mode] to [USB Remote]. Sony does not list it for remote control by other apps yet, so SCAI may not work with it."),
            helpGuide = "https://helpguide.sony.net/ilc/2630/v1/en/"),
        m("ILME-FX2", "FX2", Family.CINEMA, 2025, Generation.CREATORS, U, M, S, P, B, H),
        m("ILME-FX3A", "FX3A", Family.CINEMA, 2025, Generation.CREATORS, U, M, P, B, H, helpGuide = "https://helpguide.sony.net/ilc/2510/v1/en/"),
        m("ILME-FX3", "FX3", Family.CINEMA, 2021, Generation.CREATORS, U, M, S, P, B, H, fw = listOf("USB Streaming: 2.00")),
        m("ILME-FX30", "FX30", Family.CINEMA, 2022, Generation.CREATORS, U, M, S, P, B, H, notes = listOf("In MTP mode only card slot 1 can be read.", "USB Streaming turns off the camera's network functions and Picture Profile.")),
        m("ILME-FX6V", "FX6", Family.CINEMA, 2020, Generation.CREATORS, M, H, notes = listOf("This model is controlled over a network with Sony's own tools, which SCAI cannot use."), fw = emptyList()),
        m("ILME-FR7", "FR7 (PTZ)", Family.CINEMA, 2022, Generation.CREATORS, H, notes = listOf("This model is controlled over a network with Sony's own tools, which SCAI cannot use.")),
        m("ZV-E1", "ZV-E1", Family.ZV, 2023, Generation.CREATORS, U, M, S, P, B, H),
        m("ZV-E10M2", "ZV-E10 II", Family.ZV, 2024, Generation.CREATORS, U, M, S, P, B, H),
        m("ZV-E10", "ZV-E10", Family.ZV, 2021, Generation.PC_REMOTE, U, M, S, W, B, H),
        m("ZV-1M2", "ZV-1 II", Family.ZV, 2023, Generation.CREATORS, U, M, S, P, B, H),
        m("ZV-1F", "ZV-1F", Family.ZV, 2022, Generation.CREATORS, U, M, S, P, B, H, helpGuide = "https://helpguide.sony.net/dc/2210/v1/en/"),
        m("ZV-1A", "ZV-1A", Family.ZV, 2024, Generation.PC_REMOTE, U, M, S, B, H, helpGuide = "https://helpguide.sony.net/dc/2410/v1/en/"),
        m("ZV-1", "ZV-1", Family.ZV, 2020, Generation.PC_REMOTE, U, M, S, W, B, H, fw = listOf("USB Streaming: 2.00")),
        m("DSC-RX1RM3", "RX1R III", Family.RX, 2025, Generation.CREATORS, U, M, S, P, B, H),
        m("DSC-RX10M5", "RX10 V", Family.RX, 2026, Generation.CREATORS, U, M, S, P, B, H, helpGuide = "https://helpguide.sony.net/dsc/2610/v1/en/"),
        m("ILX-LR1", "ILX-LR1", Family.INDUSTRIAL, 2023, Generation.CREATORS, U, M, S, P, B, H, helpGuide = "https://helpguide.sony.net/ilc/2390/v1/en/"),
        // ---------------- PC Remote era
        m("ILCE-9M2", "α9 II", Family.ALPHA_FF, 2019, Generation.PC_REMOTE, U, M, W, B, H),
        m("ILCE-9", "α9", Family.ALPHA_FF, 2017, Generation.PC_REMOTE, U, M, W, B, H, fw = listOf("Bluetooth remote: 5.00")),
        m("ILCE-7RM4A", "α7R IVA", Family.ALPHA_FF, 2021, Generation.PC_REMOTE, U, M, W, B, H),
        m("ILCE-7RM4", "α7R IV", Family.ALPHA_FF, 2019, Generation.PC_REMOTE, U, M, W, B, H),
        m("ILCE-7RM3A", "α7R IIIA", Family.ALPHA_FF, 2021, Generation.PC_REMOTE, U, M, W, B, H),
        m("ILCE-7RM3", "α7R III", Family.ALPHA_FF, 2017, Generation.PC_REMOTE, U, M, W, B, H, fw = listOf("Bluetooth remote: 2.00")),
        m("ILCE-7M3", "α7 III", Family.ALPHA_FF, 2018, Generation.PC_REMOTE, U, M, W, B, H, fw = listOf("Bluetooth remote: 3.00")),
        m("ILCE-6600", "α6600", Family.ALPHA_APSC, 2019, Generation.PC_REMOTE, U, M, W, B, H),
        m("ILCE-6400", "α6400", Family.ALPHA_APSC, 2019, Generation.PC_REMOTE, U, M, W, B, H),
        m("ILCE-6100", "α6100", Family.ALPHA_APSC, 2019, Generation.PC_REMOTE, U, M, W, B, H),
        m("DSC-RX100M7", "RX100 VII", Family.RX, 2019, Generation.PC_REMOTE, U, M, W, B, H),
        m("DSC-RX100M6", "RX100 VI", Family.RX, 2018, Generation.PC_REMOTE, U, M, W, H),
        m("DSC-RX10M4", "RX10 IV", Family.RX, 2017, Generation.PC_REMOTE, U, M, W, H),
        m("DSC-RX0M2", "RX0 II", Family.RX, 2019, Generation.PC_REMOTE, U, M, W, B, H),
        m("DSC-RX0", "RX0", Family.RX, 2017, Generation.PC_REMOTE, U, M, W, H),
        m("ILCA-99M2", "α99 II", Family.ALPHA_A_MOUNT, 2016, Generation.PC_REMOTE, U, M, W, H),
        // ---------------- Camera Remote API era
        m("ILCE-6500", "α6500", Family.ALPHA_APSC, 2016, Generation.REMOTE_API, U, M, W, H),
        m("ILCE-6300", "α6300", Family.ALPHA_APSC, 2016, Generation.REMOTE_API, U, M, W, H),
        m("ILCE-6000", "α6000", Family.ALPHA_APSC, 2014, Generation.REMOTE_API, U, M, W, H, notes = listOf("To shoot over Wi-Fi, the camera needs its Smart Remote Control app, in the latest version.")),
        m("ILCE-5100", "α5100", Family.ALPHA_APSC, 2014, Generation.REMOTE_API, U, M, W, H),
        m("ILCE-5000", "α5000", Family.ALPHA_APSC, 2014, Generation.REMOTE_API, U, M, W, H),
        m("ILCE-7SM2", "α7S II", Family.ALPHA_FF, 2015, Generation.REMOTE_API, U, M, W, H),
        m("ILCE-7RM2", "α7R II", Family.ALPHA_FF, 2015, Generation.REMOTE_API, U, M, W, H),
        m("ILCE-7M2", "α7 II", Family.ALPHA_FF, 2014, Generation.REMOTE_API, U, M, W, H),
        m("ILCE-7S", "α7S", Family.ALPHA_FF, 2014, Generation.REMOTE_API, U, M, W, H),
        m("ILCE-7R", "α7R", Family.ALPHA_FF, 2013, Generation.REMOTE_API, U, M, W, H),
        m("ILCE-7", "α7", Family.ALPHA_FF, 2013, Generation.REMOTE_API, U, M, W, H),
        m("ILCE-QX1", "QX1", Family.LENS_STYLE, 2014, Generation.REMOTE_API, W),
        m("DSC-QX100", "QX100", Family.LENS_STYLE, 2013, Generation.REMOTE_API, W),
        m("DSC-QX30", "QX30", Family.LENS_STYLE, 2014, Generation.REMOTE_API, W),
        m("DSC-QX10", "QX10", Family.LENS_STYLE, 2013, Generation.REMOTE_API, W),
        m("DSC-RX100M5A", "RX100 VA", Family.RX, 2018, Generation.REMOTE_API, U, M, W, H),
        m("DSC-RX100M5", "RX100 V", Family.RX, 2016, Generation.REMOTE_API, U, M, W, H),
        m("DSC-RX100M4", "RX100 IV", Family.RX, 2015, Generation.REMOTE_API, U, M, W, H),
        m("DSC-RX100M3", "RX100 III", Family.RX, 2014, Generation.REMOTE_API, M, W, H),
        m("DSC-RX10M3", "RX10 III", Family.RX, 2016, Generation.REMOTE_API, U, M, W, H),
        m("DSC-RX10M2", "RX10 II", Family.RX, 2015, Generation.REMOTE_API, U, M, W, H),
        m("DSC-RX1RM2", "RX1R II", Family.RX, 2015, Generation.REMOTE_API, U, M, W, H),
        m("DSC-HX99", "HX99", Family.CYBERSHOT, 2018, Generation.REMOTE_API, M, W),
        m("DSC-HX95", "HX95", Family.CYBERSHOT, 2018, Generation.REMOTE_API, M, W),
        m("DSC-HX90V", "HX90V", Family.CYBERSHOT, 2015, Generation.REMOTE_API, M, W),
        m("DSC-HX80", "HX80", Family.CYBERSHOT, 2016, Generation.REMOTE_API, M, W),
        m("DSC-WX500", "WX500", Family.CYBERSHOT, 2015, Generation.REMOTE_API, M, W),
        m("DSC-WX800", "WX800", Family.CYBERSHOT, 2018, Generation.REMOTE_API, M, W),
        m("DSC-HX400V", "HX400V", Family.CYBERSHOT, 2014, Generation.REMOTE_API, M, W),
        m("FDR-X3000", "FDR-X3000", Family.ACTION, 2016, Generation.REMOTE_API, M, W),
        m("HDR-AS300", "HDR-AS300", Family.ACTION, 2016, Generation.REMOTE_API, M, W),
        m("HDR-AS50", "HDR-AS50", Family.ACTION, 2016, Generation.REMOTE_API, M, W),
        m("HDR-AS200V", "HDR-AS200V", Family.ACTION, 2014, Generation.REMOTE_API, M, W),
        m("FDR-AX43A", "FDR-AX43A", Family.HANDYCAM, 2022, Generation.REMOTE_API, M, H, notes = listOf("Handycams only copy files over USB. SCAI cannot control them.")),
        m("NEX-6", "NEX-6", Family.NEX, 2012, Generation.REMOTE_API, M, W, notes = listOf("To shoot over Wi-Fi, the camera needs the Smart Remote Control app from PlayMemories Camera Apps.")),
        m("NEX-5T", "NEX-5T", Family.NEX, 2013, Generation.REMOTE_API, M, W),
        m("NEX-5R", "NEX-5R", Family.NEX, 2012, Generation.REMOTE_API, M, W),
        m("ILCA-77M2", "α77 II", Family.ALPHA_A_MOUNT, 2014, Generation.REMOTE_API, U, M, W, H),
        m("ILCA-68", "α68", Family.ALPHA_A_MOUNT, 2015, Generation.REMOTE_API, U, M, H),
        // ---------------- Legacy
        m("NEX-7", "NEX-7", Family.NEX, 2011, Generation.LEGACY, M, H),
        m("SLT-A99V", "SLT-A99V", Family.ALPHA_A_MOUNT, 2012, Generation.LEGACY, U, M, H),
        m("SLT-A77V", "SLT-A77V", Family.ALPHA_A_MOUNT, 2011, Generation.LEGACY, U, M, H),
        m("SLT-A58", "SLT-A58", Family.ALPHA_A_MOUNT, 2013, Generation.LEGACY, M, H),
        m("DSLR-A850", "DSLR-A850", Family.ALPHA_A_MOUNT, 2009, Generation.LEGACY, M, H),
    )

    /** The same camera under a second code: one help guide covers both, or the last letter only names the market. */
    private val sameCamera = mapOf("ILME-FX2B" to "ILME-FX2", "ILME-FX5B" to "ILME-FX5", "DSC-QX30U" to "DSC-QX30")

    /** Model codes reported over USB/PTP may be the marketing name; normalise both. */
    fun find(model: String): CameraModel? {
        val said = model.trim().uppercase().replace("Α", "A").replace("α", "A")
        if (said.isEmpty()) return null
        val n = sameCamera[said] ?: said
        return models.firstOrNull { it.code.equals(n, true) }
            ?: models.filter { prefixMatches(n, it.code) }.maxByOrNull { it.code.length }
            ?: models.firstOrNull { it.name.uppercase().replace("Α", "A").replace(" ", "") == n.replace(" ", "") }
    }

    /**
     * [code] is a prefix of the reported string [n] followed by a separator ("ILCE-7M4 (2)", "ILCE-7M4_V2").
     * A code followed by a letter or digit is a different model: "ILCE-7M5" must not be read as "ILCE-7" (α7, 2013),
     * which is what the earlier first-prefix rule did (Phase 15 defect P15-D1).
     */
    private fun prefixMatches(n: String, code: String): Boolean =
        n.length > code.length && n.startsWith(code.uppercase()) && !n[code.length].isLetterOrDigit()

    /** Feature classification for a model (or a generic Sony camera when unknown). */
    fun features(m: CameraModel?): List<FeatureRow> {
        val c = m?.connections ?: setOf(Conn.USB_MTP)
        val gen = m?.generation
        fun has(x: Conn) = x in c
        val rows = mutableListOf<FeatureRow>()
        rows += when {
            has(Conn.USB_PC_REMOTE) -> FeatureRow("Remote shutter + direct original transfer", Support.FULL, "USB PC Remote",
                if (gen == Generation.REMOTE_API) "Older cameras change settings one step at a time." else "")
            has(Conn.WIFI_PTP_IP) -> FeatureRow("Remote shutter + direct original transfer", Support.PARTIAL, "Wi-Fi PC Remote",
                "Access Authen. must be off on the camera.")
            has(Conn.WIFI_REMOTE_API) -> FeatureRow("Remote shutter + direct transfer", Support.PARTIAL, "Wi-Fi Remote API",
                "JPEG only. Full size if the camera offers it, otherwise a 2 MP copy that is marked as such.")
            else -> FeatureRow("Remote shutter", Support.CAMERA, "—", "SCAI has no way to control this camera.")
        }
        rows += FeatureRow("RAW transfer after capture",
            if (has(Conn.USB_PC_REMOTE) || has(Conn.WIFI_PTP_IP)) Support.FULL else if (has(Conn.WIFI_REMOTE_API)) Support.PLATFORM else Support.CAMERA,
            if (has(Conn.USB_PC_REMOTE)) "USB PC Remote" else "—",
            if (!has(Conn.USB_PC_REMOTE) && has(Conn.WIFI_REMOTE_API)) "This kind of Wi-Fi connection never sends RAW files." else "")
        rows += FeatureRow("Live view",
            if (has(Conn.USB_PC_REMOTE) || has(Conn.WIFI_REMOTE_API) || has(Conn.WIFI_PTP_IP) || has(Conn.USB_STREAMING)) Support.FULL else Support.CAMERA,
            listOfNotNull("USB".takeIf { has(Conn.USB_PC_REMOTE) }, "Wi-Fi".takeIf { has(Conn.WIFI_REMOTE_API) || has(Conn.WIFI_PTP_IP) }, "USB Streaming".takeIf { has(Conn.USB_STREAMING) }).joinToString(", ").ifEmpty { "—" },
            "Size and frame rate depend on the camera and are only known once measured. USB Streaming sends video but cannot control the camera.")
        rows += FeatureRow("Monitoring scopes / peaking / zebra / false colour / LUT",
            if (has(Conn.USB_STREAMING) || has(Conn.HDMI)) Support.FULL else if (has(Conn.USB_PC_REMOTE) || has(Conn.WIFI_REMOTE_API)) Support.PARTIAL else Support.CAMERA,
            if (has(Conn.USB_STREAMING)) "USB Streaming / HDMI capture" else "Remote live view",
            "The tools measure a small 8-bit preview, so their precision is limited.")
        rows += FeatureRow("Exposure controls (ISO, shutter, aperture, EV, WB)",
            if (has(Conn.USB_PC_REMOTE) || has(Conn.WIFI_PTP_IP)) Support.FULL else if (has(Conn.WIFI_REMOTE_API)) Support.PARTIAL else Support.CAMERA,
            if (has(Conn.USB_PC_REMOTE)) "USB PC Remote" else if (has(Conn.WIFI_REMOTE_API)) "Wi-Fi Remote API" else "—",
            "SCAI shows only the settings the camera reports.")
        rows += FeatureRow("Picture Profile / Creative Look",
            if (gen == Generation.CREATORS && has(Conn.USB_PC_REMOTE)) Support.PARTIAL else Support.CAMERA, "USB PC Remote",
            "Shown when the camera reports it. Values SCAI cannot name appear as codes under All settings.")
        rows += FeatureRow("Touch AF", if (has(Conn.USB_PC_REMOTE) || has(Conn.WIFI_REMOTE_API)) Support.PARTIAL else Support.CAMERA,
            "USB / Wi-Fi", "Depends on the focus area set on the camera.")
        rows += FeatureRow("Movie record start/stop",
            if (has(Conn.USB_PC_REMOTE) || has(Conn.WIFI_REMOTE_API) || has(Conn.BLE_REMOTE)) Support.FULL else Support.CAMERA,
            listOfNotNull("USB".takeIf { has(Conn.USB_PC_REMOTE) }, "Wi-Fi".takeIf { has(Conn.WIFI_REMOTE_API) }, "Bluetooth".takeIf { has(Conn.BLE_REMOTE) }).joinToString(", ").ifEmpty { "—" })
        rows += FeatureRow("Movie transfer to phone",
            if (has(Conn.USB_MTP)) Support.PARTIAL else Support.CAMERA, "USB MTP (or Wi-Fi contents transfer)",
            "Not in PC Remote mode. In MTP mode SCAI copies and checks them. Over Wi-Fi many cameras do not offer XAVC S.")
        rows += FeatureRow("Card browsing & import", if (has(Conn.USB_MTP)) Support.FULL else if (has(Conn.WIFI_REMOTE_API)) Support.PARTIAL else Support.CAMERA,
            if (has(Conn.USB_MTP)) "USB MTP" else "Wi-Fi contents transfer")
        rows += FeatureRow("Audio meters", if (has(Conn.USB_STREAMING)) Support.FULL else Support.PLATFORM,
            if (has(Conn.USB_STREAMING)) "USB Streaming (UAC)" else "—", if (!has(Conn.USB_STREAMING)) "A control connection carries no sound." else "")
        rows += FeatureRow("Bluetooth remote (shutter / record / AF)", if (has(Conn.BLE_REMOTE)) Support.FULL else Support.CAMERA, "Bluetooth LE",
            "Bluetooth carries no picture and no photos.")
        rows += FeatureRow("Camera temperature", Support.PLATFORM, "—", "Sony has not documented a way to read it.")
        rows += FeatureRow("Wi-Fi with access authentication (Creators' App pairing)", if (gen == Generation.CREATORS) Support.PLATFORM else Support.CAMERA, "—",
            "Only software licensed by Sony can use it. Turn Access Authen. off, or use USB-C.")
        return rows
    }
}

package app.scai.core.frames

import app.scai.core.compat.CameraDatabase
import app.scai.core.compat.CameraModel
import app.scai.core.compat.Family
import kotlin.math.abs

/** The maker's line that a lens belongs to; it decides which mark a frame shows beside the lens. */
enum class LensLine { G_MASTER, G, ZEISS, SONY, OTHER }

/** The parts of a long row of cameras or lenses, in the order of the row. */
enum class GearGroup(val label: String) {
    ALPHA("Alpha"), FX("FX, FS"), CINE_ALTA("CineAlta"), ZV("ZV"), RX("RX"), CAMERAS("Others"),
    G_MASTER("G Master"), G("G"), ZEISS("ZEISS"), E_MOUNT("E, FE"), A_MOUNT("A-mount"),
}

/** Something that a frame can show a picture of: a camera or a lens. [code] is the maker's model code. */
sealed interface Gear { val code: String; val label: String; val group: GearGroup }

/** [mark]: the line that a cinema camera belongs to; Sony's name for all others. */
data class Body(override val code: String, override val label: String, val family: Family, val zeissLens: Boolean, val mark: Mark = Mark.SONY) : Gear {
    override val group: GearGroup get() = when {
        mark == Mark.CINE_ALTA -> GearGroup.CINE_ALTA
        family == Family.CINEMA -> GearGroup.FX
        family == Family.ALPHA_FF || family == Family.ALPHA_APSC -> GearGroup.ALPHA
        family == Family.ZV -> GearGroup.ZV
        family == Family.RX -> GearGroup.RX
        else -> GearGroup.CAMERAS
    }
    /** "ILME-FX30" is written "FX30" on the camera, "ILCE-7M4" is "α7 IV". */
    val alpha: Boolean get() = label.startsWith("α")
}

data class Lens(override val code: String, override val label: String, val line: LensLine) : Gear {
    override val group: GearGroup get() = when {
        code.startsWith("SAL") -> GearGroup.A_MOUNT
        line == LensLine.G_MASTER -> GearGroup.G_MASTER
        line == LensLine.G -> GearGroup.G
        line == LensLine.ZEISS -> GearGroup.ZEISS
        else -> GearGroup.E_MOUNT
    }
    private val numbers = LensName.numbers(label)
    val wide: Double get() = numbers.focal.start
    val tele: Double get() = numbers.focal.endInclusive
    val aperture: Double? get() = numbers.aperture
    val zoom: Boolean get() = tele > wide
    /** ZEISS's own families and the lenses that Sony and ZEISS made together. */
    val zeiss: Boolean get() = line == LensLine.ZEISS
    /** Cinema lenses are marked with T-stops. */
    val stop: String get() = if (T_STOP.containsMatchIn(label)) "T" else "f/"
    private companion object { val T_STOP = Regex("""\bT\d""") }
}

/** Focal length and f-number out of a lens name, however the maker writes it. */
internal object LensName {
    class Numbers(val focal: ClosedFloatingPointRange<Double>, val aperture: Double?)

    private val MILLIMETRES = Regex("""(\d+(?:\.\d+)?)(?:\s*-\s*(\d+(?:\.\d+)?))?\s*mm""", RegexOption.IGNORE_CASE)
    private val F_NUMBER = Regex("""(?:\bF/?|\bf/?|\bT)\s?(\d+(?:\.\d+)?)""")
    /** "ZEISS Batis 1.8/85", "Loxia 2/35": f-number first. */
    private val F_FIRST = Regex("""(\d+(?:\.\d+)?)\s*/\s*(\d+(?:\.\d+)?)""")

    fun numbers(name: String): Numbers {
        MILLIMETRES.find(name)?.let { m ->
            val a = m.groupValues[1].toDouble()
            return Numbers(a..(m.groupValues[2].toDoubleOrNull() ?: a).coerceAtLeast(a), F_NUMBER.find(name, m.range.last)?.groupValues?.get(1)?.toDoubleOrNull())
        }
        F_FIRST.find(name)?.let { m -> val f = m.groupValues[2].toDouble(); return Numbers(f..f, m.groupValues[1].toDoubleOrNull()) }
        return Numbers(0.0..0.0, null)
    }
}

/**
 * Sony's cameras and lenses, and the lenses of ZEISS for Sony cameras, as far as frames need them: the name to print, the mark
 * that goes with it. Names of lenses on sale are those of Sony's own product list (sony.jp, read 2026-12-26);
 * docs/PHOTO_FRAMES.md lists the sources.
 */
object GearDatabase {
    private fun body(m: CameraModel) = Body(m.code, m.name.substringBefore(" ("), m.family, m.code in ZEISS_CAMERAS, if (m.family == Family.CINEMA) Mark.CINEMA_LINE else Mark.SONY)

    /** Cameras with a built-in lens that carries the ZEISS name, on the camera itself in Sony's product picture or in Sony's data sheet. */
    private val ZEISS_CAMERAS = setOf("DSC-RX100M7", "DSC-RX100M6", "DSC-RX100M5A", "DSC-RX100M5", "DSC-RX100M4", "DSC-RX100M3", "DSC-RX10M4", "DSC-RX10M3", "DSC-RX10M2",
        "DSC-RX1RM2", "DSC-RX1RM3", "DSC-RX0", "DSC-RX0M2", "DSC-HX99", "DSC-HX90V", "DSC-HX400V", "DSC-WX500", "DSC-WX800", "DSC-QX100", "ZV-1", "ZV-1F")

    /**
     * Cinema cameras that SCAI cannot connect to. They stand here for the frames only, under the codes and names of Sony's own pages
     * (sony.jp/ls-camera, read 2026-12-27). CineAlta is written on the last five.
     */
    private val cinema = listOf(
        c("PXW-FX9", "FX9", Mark.CINEMA_LINE), c("PXW-FS7M2", "FS7 II"), c("PXW-FS7", "FS7"), c("PXW-FS5M2", "FS5 II"), c("PXW-FS5", "FS5"), c("NEX-FS700R", "FS700R"), c("NEX-FS100J", "FS100"), c("PMW-F3L", "F3"),
        c("MPC-3628", "VENICE 2", Mark.CINE_ALTA), c("MPC-3610", "VENICE", Mark.CINE_ALTA), c("MPC-2610", "BURANO", Mark.CINE_ALTA), c("PMW-F55", "F55", Mark.CINE_ALTA), c("PMW-F5", "F5", Mark.CINE_ALTA),
    )
    private fun c(code: String, name: String, mark: Mark = Mark.SONY) = Body(code, name, Family.CINEMA, false, mark)
    /** The same camera under another code: the VENICE 2 with the 6K sensor, sets with a lens, other markets. */
    private val sameCinema = mapOf("MPC-3626" to "MPC-3628", "ILME-FX9" to "PXW-FX9", "PXW-FX9K" to "PXW-FX9", "PXW-FX9V" to "PXW-FX9", "PXW-FX9VK" to "PXW-FX9", "PXW-FS7K" to "PXW-FS7", "PXW-FS7M2K" to "PXW-FS7M2",
        "PXW-FS5K" to "PXW-FS5", "PXW-FS5M2K" to "PXW-FS5M2", "NEX-FS700" to "NEX-FS700R", "NEX-FS700RH" to "NEX-FS700R", "NEX-FS100" to "NEX-FS100J", "PMW-F3" to "PMW-F3L", "PMW-F3K" to "PMW-F3L")

    /** The FX cameras stand in the order of their numbers, before the older ones. */
    private val FX = listOf("ILME-FX2", "ILME-FX3A", "ILME-FX3", "ILME-FX30", "ILME-FX5", "ILME-FX6V", "PXW-FX9", "ILME-FR7")

    val bodies: List<Body> = (CameraDatabase.models.map(::body) + cinema).sortedWith(compareBy({ it.group }, { b -> FX.indexOf(b.code).let { if (it < 0) FX.size else it } }))

    private fun l(code: String, name: String) = Lens(code, name, when {
        Regex("""\bGM\b""").containsMatchIn(name) -> LensLine.G_MASTER
        "T*" in name || "ZEISS" in name -> LensLine.ZEISS
        Regex("""\bG\b""").containsMatchIn(name) -> LensLine.G
        else -> LensLine.SONY
    })

    /** E-mount. */
    private val e = listOf(
        l("SEL1018", "E 10-18mm F4 OSS"), l("SELP1020G", "E PZ 10-20mm F4 G"), l("SEL1224GM", "FE 12-24mm F2.8 GM"), l("SEL1224G", "FE 12-24mm F4 G"), l("SEL1625G", "FE 16-25mm F2.8 G"),
        l("SEL1635GM", "FE 16-35mm F2.8 GM"), l("SEL1635GM2", "FE 16-35mm F2.8 GM II"), l("SELC1635G", "FE C 16-35mm T3.1 G"), l("SELP1635G", "FE PZ 16-35mm F4 G"),
        l("SEL1635Z", "Vario-Tessar T* FE 16-35mm F4 ZA OSS"), l("SELP1650", "E PZ 16-50mm F3.5-5.6 OSS"), l("SELP16502", "E PZ 16-50mm F3.5-5.6 OSS II"), l("SEL1655G", "E 16-55mm F2.8 G"),
        l("SEL1670Z", "Vario-Tessar T* E 16-70mm F4 ZA OSS"), l("SEL1855", "E 18-55mm F3.5-5.6 OSS"), l("SELP18105G", "E PZ 18-105mm F4 G OSS"), l("SELP18110G", "E PZ 18-110mm F4 G OSS"),
        l("SEL18135", "E 18-135mm F3.5-5.6 OSS"), l("SEL18200", "E 18-200mm F3.5-6.3 OSS"), l("SEL18200LE", "E 18-200mm F3.5-6.3 OSS LE"), l("SELP18200", "E PZ 18-200mm F3.5-6.3 OSS"),
        l("SEL2070G", "FE 20-70mm F4 G"), l("SEL2450G", "FE 24-50mm F2.8 G"), l("SEL2470GM", "FE 24-70mm F2.8 GM"), l("SEL2470GM2", "FE 24-70mm F2.8 GM II"),
        l("SEL2470Z", "Vario-Tessar T* FE 24-70mm F4 ZA OSS"), l("SEL24105G", "FE 24-105mm F4 G OSS"), l("SEL24240", "FE 24-240mm F3.5-6.3 OSS"), l("SEL2860", "FE 28-60mm F4-5.6"),
        l("SEL2870GM", "FE 28-70mm F2 GM"), l("SEL2870", "FE 28-70mm F3.5-5.6 OSS"), l("SEL28702", "FE 28-70mm F3.5-5.6 OSS II"), l("SELP28135G", "FE PZ 28-135mm F4 G OSS"),
        l("SEL50150GM", "FE 50-150mm F2 GM"), l("SEL55210", "E 55-210mm F4.5-6.3 OSS"), l("SEL70200GM", "FE 70-200mm F2.8 GM OSS"), l("SEL70200GM2", "FE 70-200mm F2.8 GM OSS II"),
        l("SEL70200G", "FE 70-200mm F4 G OSS"), l("SEL70200G2", "FE 70-200mm F4 Macro G OSS II"), l("SEL70300G", "FE 70-300mm F4.5-5.6 G OSS"), l("SEL70350G", "E 70-350mm F4.5-6.3 G OSS"),
        l("SEL100400GM", "FE 100-400mm F4.5-5.6 GM OSS"), l("SEL200600G", "FE 200-600mm F5.6-6.3 G OSS"), l("SEL400800G", "FE 400-800mm F6.3-8 G OSS"), l("SEL11F18", "E 11mm F1.8"),
        l("SEL14F18GM", "FE 14mm F1.8 GM"), l("SEL15F14G", "E 15mm F1.4 G"), l("SEL16F28", "E 16mm F2.8"), l("SEL16F18G", "FE 16mm F1.8 G"), l("SEL20F28", "E 20mm F2.8"),
        l("SEL20F18G", "FE 20mm F1.8 G"), l("SEL24F14GM", "FE 24mm F1.4 GM"), l("SEL24F28G", "FE 24mm F2.8 G"), l("SEL24F18Z", "Sonnar T* E 24mm F1.8 ZA"), l("SEL28F20", "FE 28mm F2"),
        l("SEL30M35", "E 30mm F3.5 Macro"), l("SEL35F14Z", "Distagon T* FE 35mm F1.4 ZA"), l("SEL35F18", "E 35mm F1.8 OSS"), l("SEL35F14GM", "FE 35mm F1.4 GM"),
        l("SEL35F18F", "FE 35mm F1.8"), l("SEL35F28Z", "Sonnar T* FE 35mm F2.8 ZA"), l("SEL40F25G", "FE 40mm F2.5 G"), l("SEL50F18", "E 50mm F1.8 OSS"), l("SEL50F12GM", "FE 50mm F1.2 GM"),
        l("SEL50F14GM", "FE 50mm F1.4 GM"), l("SEL50F18F", "FE 50mm F1.8"), l("SEL50F25G", "FE 50mm F2.5 G"), l("SEL50M28", "FE 50mm F2.8 Macro"),
        l("SEL50F14Z", "Planar T* FE 50mm F1.4 ZA"), l("SEL55F18Z", "Sonnar T* FE 55mm F1.8 ZA"), l("SEL85F14GM", "FE 85mm F1.4 GM"), l("SEL85F14GM2", "FE 85mm F1.4 GM II"),
        l("SEL85F18", "FE 85mm F1.8"), l("SEL90M28G", "FE 90mm F2.8 Macro G OSS"), l("SEL100M28GM", "FE 100mm F2.8 Macro GM OSS"), l("SEL100F28GM", "FE 100mm F2.8 STF GM OSS"),
        l("SEL135F18GM", "FE 135mm F1.8 GM"), l("SEL300F28GM", "FE 300mm F2.8 GM OSS"), l("SEL400F28GM", "FE 400mm F2.8 GM OSS"), l("SEL600F40GM", "FE 600mm F4 GM OSS"),
    )

    /** A-mount. */
    private val a = listOf(
        l("SAL1118", "DT 11-18mm F4.5-5.6"), l("SAL1635Z", "Vario-Sonnar T* 16-35mm F2.8 ZA SSM"), l("SAL1635Z2", "Vario-Sonnar T* 16-35mm F2.8 ZA SSM II"),
        l("SAL1650", "DT 16-50mm F2.8 SSM"), l("SAL1680Z", "Vario-Sonnar T* DT 16-80mm F3.5-4.5 ZA"), l("SAL16105", "DT 16-105mm F3.5-5.6"), l("SAL1855", "DT 18-55mm F3.5-5.6 SAM"),
        l("SAL18552", "DT 18-55mm F3.5-5.6 SAM II"), l("SAL18135", "DT 18-135mm F3.5-5.6 SAM"), l("SAL18200", "DT 18-200mm F3.5-6.3"), l("SAL18250", "DT 18-250mm F3.5-6.3"),
        l("SAL2470Z", "Vario-Sonnar T* 24-70mm F2.8 ZA SSM"), l("SAL2470Z2", "Vario-Sonnar T* 24-70mm F2.8 ZA SSM II"), l("SAL2875", "28-75mm F2.8 SAM"),
        l("SAL55200", "DT 55-200mm F4-5.6 SAM"), l("SAL55300", "DT 55-300mm F4.5-5.6 SAM"), l("SAL70200G", "70-200mm F2.8 G SSM"), l("SAL70200G2", "70-200mm F2.8 G SSM II"),
        l("SAL70300G", "70-300mm F4.5-5.6 G SSM"), l("SAL70300G2", "70-300mm F4.5-5.6 G SSM II"), l("SAL70400G", "70-400mm F4-5.6 G SSM"), l("SAL70400G2", "70-400mm F4-5.6 G SSM II"),
        l("SAL75300", "75-300mm F4.5-5.6"), l("SAL16F28", "16mm F2.8 Fisheye"), l("SAL20F28", "20mm F2.8"), l("SAL24F20Z", "Distagon T* 24mm F2 ZA SSM"), l("SAL28F28", "28mm F2.8"),
        l("SAL30M28", "DT 30mm F2.8 Macro SAM"), l("SAL35F14G", "35mm F1.4 G"), l("SAL35F18", "DT 35mm F1.8 SAM"), l("SAL50F14", "50mm F1.4"), l("SAL50M28", "50mm F2.8 Macro"),
        l("SAL50F18", "DT 50mm F1.8 SAM"), l("SAL50F14Z", "Planar T* 50mm F1.4 ZA SSM"), l("SAL85F28", "85mm F2.8 SAM"), l("SAL85F14Z", "Planar T* 85mm F1.4 ZA"),
        l("SAL100M28", "100mm F2.8 Macro"), l("SAL135F28", "135mm F2.8 [T4.5] STF"), l("SAL135F18Z", "Sonnar T* 135mm F1.8 ZA"), l("SAL300F28G", "300mm F2.8 G SSM"),
        l("SAL300F28G2", "300mm F2.8 G SSM II"), l("SAL500F40G", "500mm F4 G SSM"), l("SAL500F80", "500mm F8 Reflex"),
    )

    /** ZEISS's own lenses with autofocus or contacts for the E-mount. */
    private val zeiss = listOf(
        l("BATIS-18", "ZEISS Batis 18mm F2.8"), l("BATIS-25", "ZEISS Batis 25mm F2"), l("BATIS-40", "ZEISS Batis 40mm F2 CF"), l("BATIS-85", "ZEISS Batis 85mm F1.8"), l("BATIS-135", "ZEISS Batis 135mm F2.8"),
        l("LOXIA-21", "ZEISS Loxia 21mm F2.8"), l("LOXIA-25", "ZEISS Loxia 25mm F2.4"), l("LOXIA-35", "ZEISS Loxia 35mm F2"), l("LOXIA-50", "ZEISS Loxia 50mm F2"), l("LOXIA-85", "ZEISS Loxia 85mm F2.4"),
        l("TOUIT-12", "ZEISS Touit 12mm F2.8"), l("TOUIT-32", "ZEISS Touit 32mm F1.8"), l("TOUIT-50", "ZEISS Touit 50mm F2.8 Macro"),
    )

    val lenses: List<Lens> = (e + zeiss + a).sortedBy { it.group }

    /** The camera that wrote a photo, by the model in the file ("ILME-FX30") or by its name ("VENICE 2"); null for anything that is not a Sony camera SCAI knows. */
    fun body(exifModel: String?): Body? {
        val said = exifModel?.trim()?.uppercase() ?: return null; val code = sameCinema[said] ?: said
        return cinema.firstOrNull { it.code == code || it.label.uppercase() == code } ?: CameraDatabase.find(exifModel)?.let { m -> bodies.firstOrNull { it.code == m.code } }
    }

    fun lens(code: String?): Lens? = lenses.firstOrNull { it.code == code }

    /**
     * The lens named in a photo. The exact name is enough; otherwise the focal length, the f-number and the line must agree, because makers
     * shorten names ("ZEISS Batis 1.8/85", "E 16mm F2.8" or "E16mm F2.8"). Null when more than one lens fits equally well or none does.
     */
    fun lensNamed(exifLens: String?): Lens? {
        val said = exifLens?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val plain = plain(said)
        lenses.firstOrNull { plain(it.label) == plain }?.let { return it }
        lenses.firstOrNull { it.code.equals(said, true) }?.let { return it }
        // Another maker's lens with the same numbers is another lens.
        if (OTHER_MAKERS.any { said.contains(it, true) }) return null
        val n = LensName.numbers(said)
        if (n.focal.start <= 0.0) return null
        val words = words(said)
        // A word that stands in no name of the list ("DG DN", "Di III", "AF") belongs to another maker.
        if ((words - vocabulary).isNotEmpty()) return null
        val mount = words intersect MOUNTS
        val fit = lenses.filter { mount.isEmpty() || (words(it.label) intersect MOUNTS) == mount }.filter { abs(it.wide - n.focal.start) < .6 && abs(it.tele - n.focal.endInclusive) < .6 && (n.aperture == null || it.aperture == null || abs(it.aperture!! - n.aperture) < .06) }
        val best = fit.map { it to (words(it.label) intersect words).size * 2 - (words(it.label) - words).size - (words - words(it.label)).size }.sortedByDescending { it.second }
        if (best.isEmpty()) return null
        // "24-70mm F2.8" alone may be one of three lenses: better the name as it stands in the file than a wrong picture.
        if (best.size > 1 && (best[0].second == best[1].second || mount.isEmpty() && (words(best[0].first.label) intersect MOUNTS).isNotEmpty())) return null
        return best[0].first.takeIf { (words(it.label) - words - WEAK).isEmpty() }
    }

    private val vocabulary by lazy { lenses.flatMap { words(it.label) }.toSet() }
    private val MOUNTS = setOf("FE", "E", "DT")
    /** Parts of a name that some cameras leave out. */
    private val WEAK = setOf("FE", "E", "DT", "OSS", "SSM", "SAM", "ZA", "T*", "ZEISS", "MACRO", "VARIO-TESSAR", "VARIO-SONNAR", "SONNAR", "PLANAR", "DISTAGON", "CF")
    private val OTHER_MAKERS = listOf("SIGMA", "TAMRON", "SAMYANG", "ROKINON", "VILTROX", "VOIGTLANDER", "TOKINA", "LAOWA", "MEIKE", "TTARTISAN", "7ARTISANS", "YONGNUO", "SIRUI", "THYPOCH", "BROTHIN", "CANON", "NIKON", "LEICA")
    private fun plain(s: String) = s.uppercase().replace("F/", "F").filter { it.isLetterOrDigit() || it == '.' || it == '-' }
    private fun words(s: String) = s.uppercase().split(' ').filter { w -> w.isNotEmpty() && w.none(Char::isDigit) || w == "T*" }.toSet()
}

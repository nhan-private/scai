package app.scai.core.frames

import app.scai.core.compat.CameraDatabase
import app.scai.core.compat.CameraModel
import app.scai.core.compat.Family
import java.util.Optional
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.abs

/** Who made a camera or a lens; its picture comes from the maker's own [site]. */
enum class Maker(val label: String, val site: String) {
    SONY("Sony", "sony.jp"), ZEISS("ZEISS", "zeiss.com"), SIGMA("SIGMA", "sigma-global.com"), TAMRON("TAMRON", "tamron.com"), VILTROX("VILTROX", "viltrox.com"), ARRI("ARRI", "arri.com")
}

/** What a lens fits on. ARRI's LPL is wider than PL: such a lens needs a camera or an adapter with that mount. */
enum class Mount { E, A, PL, LPL }

/** The maker's line that a lens belongs to; it decides which mark a frame shows beside the lens. */
enum class LensLine { G_MASTER, G, ZEISS, SONY, SIGMA, TAMRON, VILTROX, ARRI }

/** The parts of a long row of cameras or lenses, in the order of the row. */
enum class GearGroup(val label: String) {
    ALPHA("Alpha"), FX("FX, FS"), CINE_ALTA("CineAlta"), ZV("ZV"), RX("RX"), CAMERAS("Others"),
    G_MASTER("G Master"), G("G"), ZEISS("ZEISS"), E_MOUNT("E, FE"), SIGMA("SIGMA"), TAMRON("TAMRON"), VILTROX("VILTROX"), ZEISS_CINE("ZEISS Cine"), ARRI("ARRI"), A_MOUNT("A-mount"),
}

/**
 * Something that a frame can show a picture of: a camera or a lens. [code] is the maker's model code and safe as the name of a file.
 * [pictured] is the code of what stands in the picture: another lens of the same line when the maker shows only that one.
 */
sealed interface Gear { val code: String; val label: String; val group: GearGroup; val maker: Maker; val pictured: String }

/** [mark]: the line that a cinema camera belongs to; Sony's name for all others. */
data class Body(override val code: String, override val label: String, val family: Family, val zeissLens: Boolean, val mark: Mark = Mark.SONY) : Gear {
    override val maker: Maker get() = Maker.SONY
    override val pictured: String get() = code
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
    /** Cinema cameras with a PL mount, of their own or on the adapter that comes with them. */
    val pl: Boolean get() = mark == Mark.CINE_ALTA || code == "PMW-F3L"
    /** The lens is built in: no other lens can stand beside this camera. */
    val fixed: Boolean get() = FIXED.containsMatchIn(code)
    /** α and SLT cameras with the A-mount. */
    val aMount: Boolean get() = code.startsWith("ILCA-") || code.startsWith("SLT-") || code.startsWith("DSLR-")

    private companion object { val FIXED = Regex("^(DSC|HDR|FDR|ZV-1)") }
}

/** [like]: code of the lens whose picture stands for this one, see [OtherLenses]. */
data class Lens(override val code: String, override val label: String, val line: LensLine, override val maker: Maker = Maker.SONY, val mount: Mount = Mount.E, val like: String? = null) : Gear {
    override val pictured: String get() = like ?: code
    override val group: GearGroup get() = when {
        mount == Mount.A -> GearGroup.A_MOUNT
        maker == Maker.SIGMA -> GearGroup.SIGMA
        maker == Maker.TAMRON -> GearGroup.TAMRON
        maker == Maker.VILTROX -> GearGroup.VILTROX
        maker == Maker.ARRI -> GearGroup.ARRI
        maker == Maker.ZEISS && stop == "T" -> GearGroup.ZEISS_CINE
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
    /** The name without its maker, for places where the maker's mark stands beside it: "35mm F1.4 DG II | Art", "Master Prime 35/T1.3". */
    val plain: String get() = if (maker == Maker.SONY) label else label.substringAfter(' ')
    /** Cinema lenses are marked with T-stops. */
    val stop: String get() = if (T_STOP.containsMatchIn(label)) "T" else "f/"
    private companion object { val T_STOP = Regex("""\bT\d""") }
}

/** Focal length and f-number out of a lens name, however the maker writes it. */
internal object LensName {
    class Numbers(val focal: ClosedFloatingPointRange<Double>, val aperture: Double?)

    private val MILLIMETRES = Regex("""(\d+(?:\.\d+)?)(?:\s*-\s*(\d+(?:\.\d+)?))?\s*mm""", RegexOption.IGNORE_CASE)
    private val F_NUMBER = Regex("""(?:\bF/?|\bf/?|\bT)\s?(\d+(?:\.\d+)?)""")
    /** "Signature Prime 35/T1.8", "Alura Zoom 18-80/T2.6", "Ultra Prime 8R/T2.8": ARRI's way. */
    private val T_LAST = Regex("""(\d+(?:\.\d+)?)(?:-(\d+(?:\.\d+)?))?R?/T(\d+(?:\.\d+)?)""")
    /** "ZEISS Batis 1.8/85", "Loxia 2/35": f-number first. */
    private val F_FIRST = Regex("""(\d+(?:\.\d+)?)\s*/\s*(\d+(?:\.\d+)?)""")

    fun numbers(name: String): Numbers {
        MILLIMETRES.find(name)?.let { m ->
            val a = m.groupValues[1].toDouble()
            return Numbers(a..(m.groupValues[2].toDoubleOrNull() ?: a).coerceAtLeast(a), F_NUMBER.find(name, m.range.last)?.groupValues?.get(1)?.toDoubleOrNull())
        }
        T_LAST.find(name)?.let { m -> val a = m.groupValues[1].toDouble(); return Numbers(a..(m.groupValues[2].toDoubleOrNull() ?: a), m.groupValues[3].toDouble()) }
        F_FIRST.find(name)?.let { m -> val f = m.groupValues[2].toDouble(); return Numbers(f..f, m.groupValues[1].toDoubleOrNull()) }
        return Numbers(0.0..0.0, null)
    }
}

/**
 * Sony's cameras and lenses and the lenses of other makers for them, as far as frames need them: the name to print, the mark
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
        "T*" in name -> LensLine.ZEISS
        Regex("""\bG\b""").containsMatchIn(name) -> LensLine.G
        else -> LensLine.SONY
    }, mount = if (code.startsWith("SAL")) Mount.A else Mount.E)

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

    /** Lenses that write their name into photos the way Sony does. */
    private val photo = e + OtherLenses.zeissPhoto + a
    val lenses: List<Lens> = (photo + OtherLenses.sigma + OtherLenses.tamron + OtherLenses.viltrox + OtherLenses.zeissCine + OtherLenses.arri).sortedBy { it.group }
    private val byCode = lenses.associateBy { it.code }

    /** All lenses, those that fit the camera first: a VENICE with its PL mount is shown with ARRI's and ZEISS's cinema lenses, an α99 II with A-mount lenses. */
    fun lensesFor(body: Body?): List<Lens> {
        val first = when { body?.pl == true -> listOf(GearGroup.ZEISS_CINE, GearGroup.ARRI); body?.aMount == true -> listOf(GearGroup.A_MOUNT); else -> return lenses }
        return lenses.sortedBy { l -> first.indexOf(l.group).let { if (it < 0) first.size else it } }
    }

    /** The camera that wrote a photo, by the model in the file ("ILME-FX30") or by its name ("VENICE 2"); null for anything that is not a Sony camera SCAI knows. */
    fun body(exifModel: String?): Body? {
        val said = exifModel?.trim()?.uppercase() ?: return null; val code = sameCinema[said] ?: said
        return cinema.firstOrNull { it.code == code || it.label.uppercase() == code } ?: CameraDatabase.find(exifModel)?.let { m -> bodies.firstOrNull { it.code == m.code } }
    }

    fun lens(code: String?): Lens? = byCode[code]

    /** Names are looked up again and again while a frame is drawn. */
    private val found = ConcurrentHashMap<String, Optional<Lens>>()

    /**
     * The lens named in a photo. The exact name is enough; otherwise the focal length, the f-number and the line must agree, because makers
     * shorten names ("ZEISS Batis 1.8/85", "E 16mm F2.8" or "E16mm F2.8"). Null when more than one lens fits equally well or none does.
     */
    fun lensNamed(exifLens: String?): Lens? {
        val said = exifLens?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        if (found.size > 400) found.clear()
        return found.getOrPut(said) { Optional.ofNullable(named(said)) }.orElse(null)
    }

    private fun named(said: String): Lens? {
        val plain = plain(said)
        lenses.firstOrNull { plain(it.label) == plain }?.let { return it }
        lenses.firstOrNull { it.code.equals(said, true) }?.let { return it }
        OLD_NAMES[said.uppercase().replace("F/", "F").removePrefix("TAMRON ")]?.let { return lens(it) }
        val n = LensName.numbers(said)
        if (n.focal.start <= 0.0) return null
        // Another maker's lens with the same numbers is another lens.
        when {
            said.contains("VILTROX", true) -> return viltrox(said, n)
            said.contains("TAMRON", true) || TAMRON_CODE.containsMatchIn(said) || said.contains("Di III", true) -> return tamron(said, n)
            said.contains("SIGMA", true) || SIGMA_LINE.containsMatchIn(said) || SIGMA_KIND.containsMatchIn(said) -> return sigma(said, n)
            OTHER_MAKERS.any { said.contains(it, true) } -> return null
        }
        val words = words(said)
        // A word that stands in no name of the list ("AF", "SP", "XR") belongs to another maker.
        if ((words - vocabulary).isNotEmpty()) return null
        val mount = words intersect MOUNTS
        val fit = photo.filter { (mount.isEmpty() || (words(it.label) intersect MOUNTS) == mount) && same(it, n) }
        val best = fit.map { it to (words(it.label) intersect words).size * 2 - (words(it.label) - words).size - (words - words(it.label)).size }.sortedByDescending { it.second }
        if (best.isEmpty()) return null
        // "24-70mm F2.8" alone may be one of three lenses: better the name as it stands in the file than a wrong picture.
        if (best.size > 1 && (best[0].second == best[1].second || mount.isEmpty() && (words(best[0].first.label) intersect MOUNTS).isNotEmpty())) return null
        return best[0].first.takeIf { (words(it.label) - words - WEAK).isEmpty() }
    }

    private fun same(l: Lens, n: LensName.Numbers) = abs(l.wide - n.focal.start) < .6 && abs(l.tele - n.focal.endInclusive) < .6 && (n.aperture == null || l.aperture == null || abs(l.aperture!! - n.aperture) < .06)

    /** "24-70mm F2.8 DG DN | Art 019": numbers, line and year; the letters tell the versions apart when the year is missing. */
    private fun sigma(said: String, n: LensName.Numbers): Lens? {
        val line = SIGMA_LINE.find(said); val kind = kind(said) - setOf("SIGMA", "ART", "CONTEMPORARY", "SPORT", "SPORTS", "E", "FE", "FOR", "SONY", "|")
        val fit = OtherLenses.sigma.filter { l -> same(l, n) && (line == null || l.code[6] == line.groupValues[1][0].lowercaseChar() && line.groupValues[2].let { it.isEmpty() || l.code.startsWith(it, 7) }) }
        fun kindOf(l: Lens) = kind(l.plain.substringBefore(" |"))
        return fit.singleOrNull { kindOf(it) == kind } ?: fit.singleOrNull()?.takeIf { (kind - kindOf(it)).isEmpty() }
    }

    /** "E 70-180mm F2.8 A056": the model number decides; without it the name must be complete. */
    private fun tamron(said: String, n: LensName.Numbers): Lens? {
        TAMRON_CODE.find(said)?.let { return lens("TAMRON-${it.groupValues[1].uppercase()}") }
        val kind = kind(said) - setOf("TAMRON", "E", "FE", "FOR", "SONY")
        return OtherLenses.tamron.filter { same(it, n) && kind(it.plain) == kind }.singleOrNull()
    }

    /** "Viltrox 35mm F1.8 II FE EVO", "Viltrox 25mm F1.7 E": a second version and the EVO line are always named, the others not always. */
    private fun viltrox(said: String, n: LensName.Numbers): Lens? {
        val kind = kind(said) intersect setOf("LAB", "PRO", "AIR", "EVO", "II")
        val fit = OtherLenses.viltrox.filter { l -> same(l, n) && l.stop == (if (T_STOP.containsMatchIn(said)) "T" else "f/") }.map { it to kind(it.plain) }.filter { (_, k) -> ("EVO" in k) == ("EVO" in kind) && ("II" !in k || "II" in kind) && (kind - k - "II").isEmpty() }
        return (fit.singleOrNull { (_, k) -> (k intersect setOf("LAB", "PRO", "AIR", "EVO", "II")) == kind } ?: fit.singleOrNull())?.first
    }

    /** Everything of a name but its numbers: "DG", "DN", "II", "G2". */
    private fun kind(s: String) = s.uppercase().split(' ', '|').filter { w -> w.isNotEmpty() && !w.first().isDigit() && !NUMBER_WORD.matches(w) }.toSet()
    private val NUMBER_WORD = Regex("""[FT]/?[\d.-]+|\d{3}""")
    private val T_STOP = Regex("""\bT\d""", RegexOption.IGNORE_CASE)
    private val TAMRON_CODE = Regex("""\b([ABF]0\d{2})[A-Z]?\b""", RegexOption.IGNORE_CASE)
    private val SIGMA_LINE = Regex("""\b(Art|Contemporary|Sports?)\b\s*(\d{3})?""", RegexOption.IGNORE_CASE)
    private val SIGMA_KIND = Regex("""\bD[GC]\b""")

    /** What cameras wrote before the makers updated them, as recorded by ExifTool and Lensfun. */
    private val OLD_NAMES = mapOf("E 28-75MM F2.8-2.8" to "TAMRON-A036", "E 17-28MM F2.8-2.8" to "TAMRON-A046", "E 24MM F2.8" to "TAMRON-F051",
        "E 25MM F2" to "BATIS-25", "E 85MM F1.8" to "BATIS-85", "E 21MM F2.8" to "LOXIA-21", "E 50MM F2" to "LOXIA-50", "E 12MM F2.8" to "TOUIT-12", "E 32MM F1.8" to "TOUIT-32")

    private val vocabulary by lazy { photo.flatMap { words(it.label) }.toSet() }
    private val MOUNTS = setOf("FE", "E", "DT")
    /** Parts of a name that some cameras leave out. */
    private val WEAK = setOf("FE", "E", "DT", "OSS", "SSM", "SAM", "ZA", "T*", "ZEISS", "MACRO", "VARIO-TESSAR", "VARIO-SONNAR", "SONNAR", "PLANAR", "DISTAGON", "CF")
    private val OTHER_MAKERS = listOf("SAMYANG", "ROKINON", "VOIGTLANDER", "TOKINA", "LAOWA", "MEIKE", "TTARTISAN", "7ARTISANS", "YONGNUO", "SIRUI", "THYPOCH", "BROTHIN", "CANON", "NIKON", "LEICA")
    private fun plain(s: String) = s.uppercase().replace("F/", "F").filter { it.isLetterOrDigit() || it == '.' || it == '-' }
    private fun words(s: String) = s.uppercase().split(' ').filter { w -> w.isNotEmpty() && w.none(Char::isDigit) || w == "T*" }.toSet()
}

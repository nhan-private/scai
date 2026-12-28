package app.scai.core.compat

import app.scai.core.camera.ModeKind

/** How the shooting mode is chosen on a camera that has no mode dial. */
enum class ModeSelector {
    /** A button that opens the mode screen, or that goes from photo to video and S&Q. */
    BUTTON,
    /** A switch for photo, video and S&Q; the exposure mode is in the menu. */
    SWITCH,
    MENU,
    /** The camera has no controls of its own for it. */
    APP,
}

/** The shooting modes of a camera without a mode dial, as its help guide lists them. */
class BodyModes(val selector: ModeSelector, val tags: List<String>, val guide: String)

/**
 * Cameras without a mode dial, from Sony's help guides (read 2026-12-26; docs/SHOOTING_MODES.md has the pages and what the
 * cameras themselves reported). SCAI shows its mode switch only for these. Which modes can be chosen is always decided by what
 * the connected camera lists; this table says which others it has, and stands in where a camera sends no list.
 */
object ShootingModes {
    private const val HG = "https://helpguide.sony.net/"
    private const val PASM = "P A S M"
    private const val AUTO_PASM = "auto P A S M"
    private const val PASMF = "P A S M F"
    private const val SCENES_7 = "portrait sports macro landscape sunset night nightportrait"
    private const val SCENES_9 = "portrait sports macro landscape sunset night twilight nightportrait antiblur"
    private const val SCENES_13 = "$SCENES_9 pet gourmet fireworks highiso"

    private fun of(vararg kinds: ModeKind) = kinds.map { it.tag }
    private infix fun ModeKind.each(details: String) = details.split(' ').map { tag(it) }
    private val still = of(ModeKind.AUTO, ModeKind.P, ModeKind.A, ModeKind.S, ModeKind.M)
    private val stillWithPlus = of(ModeKind.AUTO, ModeKind.AUTO_PLUS, ModeKind.P, ModeKind.A, ModeKind.S, ModeKind.M)
    private val recall = of(ModeKind.RECALL)
    private val panorama = of(ModeKind.PANORAMA)

    private val cinema = still + (ModeKind.MOVIE each PASMF) + (ModeKind.SQ each PASMF) + recall
    private val vlog = still + (ModeKind.SCENE each SCENES_7) + (ModeKind.MOVIE each AUTO_PASM) + (ModeKind.SQ each AUTO_PASM) + recall
    private val zv1 = still + panorama + (ModeKind.SCENE each SCENES_13) + (ModeKind.MOVIE each AUTO_PASM) + (ModeKind.HFR each PASM) + recall
    private val rx0 = of(ModeKind.AUTO, ModeKind.AUTO_PLUS, ModeKind.P, ModeKind.M) + (ModeKind.MOVIE each "auto P M") + (ModeKind.HFR each "P M") + recall
    private val small = stillWithPlus + panorama + (ModeKind.SCENE each SCENES_9)
    private val lensStyle = of(ModeKind.AUTO, ModeKind.AUTO_PLUS, ModeKind.P, ModeKind.A, ModeKind.S, ModeKind.MOVIE)
    private val action = of(ModeKind.STILL, ModeKind.MOVIE, ModeKind.TIMELAPSE, ModeKind.LOOP)

    private val byCode: Map<String, BodyModes> = mapOf(
        "ILME-FX30" to BodyModes(ModeSelector.BUTTON, cinema, HG + "ilc/2220/v1/en/contents/TP1000885379.html"),
        "ILME-FX3" to BodyModes(ModeSelector.BUTTON, cinema, HG + "ilc/2210/v1/en/contents/TP1000885379.html"),
        "ILME-FX3A" to BodyModes(ModeSelector.BUTTON, cinema, HG + "ilc/2510/v1/en/contents/201h_using_mode_dial.html"),
        "ILME-FX2" to BodyModes(ModeSelector.SWITCH, still + (ModeKind.MOVIE each PASMF) + recall, HG + "ilc/2530/v1/en/contents/221h_shootingmode.html"),
        "ZV-E1" to BodyModes(ModeSelector.SWITCH, vlog, HG + "ilc/2310/v1/en/contents/221h_shootingmode.html"),
        "ZV-E10M2" to BodyModes(ModeSelector.SWITCH, vlog, HG + "ilc/2430/v1/en/contents/221h_shootingmode.html"),
        "ZV-E10" to BodyModes(ModeSelector.BUTTON, stillWithPlus + panorama + (ModeKind.SCENE each SCENES_9) + (ModeKind.MOVIE each AUTO_PASM) + (ModeKind.SQ each PASM) + recall,
            HG + "ilc/2070/v1/en/contents/TP1000201559.html"),
        "ZV-1M2" to BodyModes(ModeSelector.BUTTON, vlog, HG + "dc/2310/v1/en/contents/221h_shootingmode.html"),
        "ZV-1F" to BodyModes(ModeSelector.BUTTON, still + (ModeKind.MOVIE each AUTO_PASM) + (ModeKind.SQ each AUTO_PASM), HG + "dc/2210/v1/en/contents/TP1000935818.html"),
        "ZV-1" to BodyModes(ModeSelector.BUTTON, zv1, HG + "dc/1910/v1/en/contents/TP0002869952.html"),
        "ZV-1A" to BodyModes(ModeSelector.BUTTON, zv1, HG + "dc/2410/v1/en/contents/0302Q_shooting_mode.html"),
        "ILX-LR1" to BodyModes(ModeSelector.SWITCH, vlog, HG + "ilc/2390/v1/en/contents/221h_shootingmode.html"),
        "DSC-RX0M2" to BodyModes(ModeSelector.MENU, rx0, HG + "dsc/1910/v1/en/contents/TP0002088211.html"),
        "DSC-RX0" to BodyModes(ModeSelector.MENU, rx0, HG + "dsc/1710/v1/en/contents/TP0001408564.html"),
        "ILCE-5100" to BodyModes(ModeSelector.MENU, small + (ModeKind.MOVIE each AUTO_PASM), HG + "ilc/1430/v1/en/print.html"),
        "ILCE-5000" to BodyModes(ModeSelector.MENU, small + (ModeKind.MOVIE each AUTO_PASM), HG + "mig/Z001905611/EN/index.html"),
        // Sony's manuals 4-469-371-11 and 4-437-511-12.
        "NEX-5T" to BodyModes(ModeSelector.MENU, small + of(ModeKind.MOVIE), "https://www.sony.com/electronics/support/res/manuals/4469/44693711M.pdf"),
        "NEX-5R" to BodyModes(ModeSelector.MENU, small + of(ModeKind.MOVIE), "https://www.sony.com/electronics/support/res/manuals/4437/44375111M.pdf"),
        "DSC-QX10" to BodyModes(ModeSelector.APP, of(ModeKind.AUTO, ModeKind.AUTO_PLUS, ModeKind.P, ModeKind.MOVIE), HG + "dsc/1310/v1/en/contents/TP0000226132.html"),
        "DSC-QX100" to BodyModes(ModeSelector.APP, lensStyle, HG + "dsc/1310/v1/en/contents/TP0000226132.html"),
        "DSC-QX30" to BodyModes(ModeSelector.APP, lensStyle, HG + "ilc/1440/v1/en/print.html"),
        "ILCE-QX1" to BodyModes(ModeSelector.APP, lensStyle, HG + "ilc/1440/v1/en/print.html"),
        "FDR-X3000" to BodyModes(ModeSelector.MENU, action, HG + "cam/1640/v1/en/index.html"),
        "HDR-AS300" to BodyModes(ModeSelector.MENU, action, HG + "cam/1640/v1/en/index.html"),
        "HDR-AS50" to BodyModes(ModeSelector.MENU, action, HG + "cam/1640/v1/en/index.html"),
        "HDR-AS200V" to BodyModes(ModeSelector.MENU, action, HG + "cam/1520/v1/en/print.html"),
    )

    /** Null for a camera with a mode dial, and for one that SCAI does not know. */
    fun of(model: String): BodyModes? = CameraDatabase.find(model)?.let { byCode[it.code] }

    /** For the tests and the document: every entry. */
    internal val all: Map<String, BodyModes> get() = byCode
}

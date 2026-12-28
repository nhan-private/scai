package app.scai.domain

import app.scai.core.camera.CameraProp
import app.scai.core.camera.ModeKind
import app.scai.core.camera.PropId
import app.scai.core.camera.PropOption
import app.scai.core.compat.BodyModes
import app.scai.core.compat.ModeSelector
import app.scai.core.compat.ShootingModes

/** One change on the way to a mode: [prop] gets the value with [key], or else the one that means [tag]. */
data class ModeStep(val prop: PropId, val key: String? = null, val tag: String? = null) {
    fun option(p: CameraProp): PropOption? = p.options.firstOrNull { if (key != null) it.key == key else it.tag == tag }
}

/** A mode to choose: [label] is the camera's own name, [detail] says how it exposes ("P", "F", "auto"). */
data class ModeChoice(val label: String, val tag: String?, val steps: List<ModeStep>) {
    val detail: String? get() = ModeKind.detail(tag)
}

/** One position of the dial. [kind] is null for the modes whose meaning SCAI does not know. */
data class ModePosition(
    val kind: ModeKind?,
    /** What the camera lets the phone choose here. Empty: it has the mode, but only on the camera itself. */
    val choices: List<ModeChoice>,
    val selected: Boolean = false,
    /** The one of [choices] the camera is in. */
    val current: ModeChoice? = null,
)

/**
 * The mode dial of a camera that has none: every shooting mode this camera has, in the order of Sony's dials. What can be
 * chosen comes from the camera itself; the modes it only offers on its own controls are there too, but cannot be chosen.
 */
data class ModeDial(
    val positions: List<ModePosition>,
    val selector: ModeSelector,
    /** The camera takes a new mode now, or does once it lets the phone decide ([DialPriority]). */
    val changeable: Boolean,
) {
    val current: ModePosition? get() = positions.firstOrNull { it.selected }

    /** The variant to go to when a position is tapped: the one used last, else what is closest to the mode of now. */
    fun pick(position: ModePosition, last: String? = null): ModeChoice? {
        val list = position.choices
        val now = current?.current?.tag
        val same = ModeKind.detail(now) ?: current?.kind?.label?.takeIf { it in LETTERS } ?: if (current?.kind == ModeKind.AUTO) "auto" else null
        return list.firstOrNull { it.tag != null && it.tag == last } ?: list.firstOrNull { it.detail != null && it.detail == same }
            ?: listOf("F", "auto", "P").firstNotNullOfOrNull { d -> list.firstOrNull { it.detail == d } } ?: list.firstOrNull()
    }

    companion object {
        private val LETTERS = setOf("P", "A", "S", "M")

        /** Null for a camera with a mode dial, for one SCAI does not know, and while the camera reports no mode. */
        fun of(model: String, props: List<CameraProp>): ModeDial? {
            val body = ShootingModes.of(model) ?: return null
            val exposure = props.firstOrNull { it.id == PropId.EXPOSURE_MODE }
            val shoot = props.firstOrNull { it.id == PropId.SHOOT_MODE }
            val lead = shoot ?: exposure ?: return null
            val handOver = DialPriority.of(props)?.let { !it.phoneDecides && PhotoSetting.EXPOSURE_MODE in it.locked } == true
            fun open(p: CameraProp?) = p != null && p.options.isNotEmpty() && (p.writable && !p.stepOnly || handOver)
            val offered = if (shoot != null) wifi(shoot, exposure, body, ::open) else if (open(exposure)) single(exposure!!) else emptyList()

            val now = ModeKind.current(props)
            val known = lead.currentTag != null || exposure?.currentTag != null
            val kinds = (offered.map { ModeKind.of(it.tag) } + body.tags.map { ModeKind.of(it) } + if (known) listOf(now) else listOf(null)).distinct()
                // Photo as a whole is no position of its own where its exposure modes are.
                .filter { it != ModeKind.STILL || now == ModeKind.STILL || body.tags.none { t -> ModeKind.of(t) == ModeKind.P } }
                .sortedBy { it?.ordinal ?: Int.MAX_VALUE }
            val positions = kinds.map { kind ->
                val choices = offered.filter { ModeKind.of(it.tag) == kind }
                val here = kind == if (known) now else null
                ModePosition(kind, choices, here, if (here) choices.firstOrNull { c -> isIn(c, props) } else null)
            }
            return ModeDial(positions, body.selector, offered.isNotEmpty())
        }

        /** Every step of the choice is where it leads. */
        private fun isIn(c: ModeChoice, props: List<CameraProp>) = c.steps.all { s ->
            props.firstOrNull { it.id == s.prop }?.let { p -> if (s.key != null) p.currentKey == s.key else p.currentTag == s.tag } == true
        }

        /** The camera has one setting for all modes. Two numbers with the same meaning are one choice. */
        private fun single(p: CameraProp): List<ModeChoice> = p.options.groupBy { it.tag ?: it.key }.values.map { same ->
            val o = same.firstOrNull { it.key == p.currentKey } ?: same.first()
            ModeChoice(o.label, o.tag, listOf(ModeStep(p.id, key = o.key)))
        }

        /** Older cameras over Wi-Fi: photo or movie is one setting, the exposure mode another whose list depends on the first. */
        private fun wifi(shoot: CameraProp, exposure: CameraProp?, body: BodyModes, open: (CameraProp?) -> Boolean): List<ModeChoice> {
            val now = ModeKind.of(shoot.currentTag)
            val here = if (open(exposure)) exposure!!.options else emptyList()
            return (if (open(shoot)) shoot.options else shoot.options.filter { it.key == shoot.currentKey }).flatMap { s ->
                val kind = ModeKind.of(s.tag)
                val go = ModeStep(PropId.SHOOT_MODE, key = s.key)
                when {
                    // The camera is there: it lists the exposure modes itself.
                    kind != null && kind == now && here.isNotEmpty() -> here.map { e ->
                        val d = ModeKind.of(e.tag)
                        val tag = if (kind == ModeKind.STILL || d == null) e.tag else kind.tag(if (d == ModeKind.AUTO) "auto" else if (d == ModeKind.AUTO_PLUS) "autoplus" else d.label)
                        ModeChoice(e.label, tag, listOf(ModeStep(PropId.EXPOSURE_MODE, key = e.key)))
                    }
                    // From movies straight to one of the exposure modes for photos.
                    kind == ModeKind.STILL && kind != now && exposure != null -> body.tags.mapNotNull { ModeKind.of(it) }.filter { it in EXPOSURES }
                        .map { ModeChoice(it.title, it.tag, listOf(go, ModeStep(PropId.EXPOSURE_MODE, tag = it.tag))) }.ifEmpty { listOf(ModeChoice(s.label, s.tag, listOf(go))) }
                    else -> listOf(ModeChoice(s.label, s.tag, listOf(go)))
                }
            }
        }

        private val EXPOSURES = setOf(ModeKind.AUTO, ModeKind.AUTO_PLUS, ModeKind.P, ModeKind.A, ModeKind.S, ModeKind.M)
    }
}

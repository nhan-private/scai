package app.scai.core.sony

import app.scai.core.camera.CameraProp
import app.scai.core.camera.PropGroup
import app.scai.core.camera.PropId
import app.scai.core.camera.PropOption
import app.scai.core.ptp.PtpPropDesc
import app.scai.core.ptp.PtpType
import app.scai.core.ptp.PtpValue
import app.scai.core.ptp.SonyAccess

/**
 * Turns the camera's property table into the settings SCAI shows. A new body sends more than 300 entries, up to three times a
 * second while live view runs, so everything that did not change since the last table is kept.
 */
internal class SonyPropList {
    private class Built(val desc: PtpPropDesc, val prop: CameraProp)
    private var built: Map<Int, Built> = emptyMap()

    /** [modes]: the shooting modes of a camera without a mode dial ([app.scai.core.compat.BodyModes.tags]). */
    fun build(table: Map<Int, PtpPropDesc>, level: Int, modes: List<String> = emptyList()): List<CameraProp> {
        val hidden = SonyDirect.replaced(table, level)
        val next = LinkedHashMap<Int, Built>(table.size * 2)
        for (d in table.values) {
            if (d.code in SonyCode.buttons || d.code in STATES || d.code in hidden) continue
            val id = SonyCode.propId(d.code, table, level)
            val old = built[d.code]?.takeIf { it.prop.id == id }
            next[d.code] = if (old != null && old.desc == d) old
                else Built(d, withModes(d, modes, prop(d, id, level, old?.takeIf { sameChoices(it.desc, d, level) }?.prop?.takeIf { it.listed }?.options)))
        }
        built = next
        return next.values.map { it.prop }.sortedWith(ORDER)
    }

    /**
     * In 2.00 a body from 2020 on takes a new shooting mode without saying which it has: its list is empty. Those with a dial need no help from the
     * phone; for the others SCAI offers what their help guide lists. The camera still decides: a change counts once it reports it.
     */
    private fun withModes(d: PtpPropDesc, modes: List<String>, p: CameraProp): CameraProp {
        if (d.code != SonyCode.ExposureProgram || d.dataType != PtpType.UINT16 || !d.writable || p.options.isNotEmpty()) return p
        val options = SonyFormat.modeOptions(modes)
        return if (options.isEmpty()) p else p.copy(options = options, writable = true, stepOnly = false, listed = false)
    }

    /** Only the current value is different, as after most changes. The usual values within a range include it, so those are listed anew. */
    private fun sameChoices(a: PtpPropDesc, b: PtpPropDesc, level: Int) =
        !(SonyNotches.applies(b.code, level) && b.isRange) && a.copy(current = b.current, factoryDefault = b.factoryDefault) == b

    private fun prop(d: PtpPropDesc, id: PropId, level: Int, kept: List<PropOption>?): CameraProp {
        // The name libgphoto2 gives 0xD216 does not fit bodies that have a switch there.
        val known = SonyCode.known(d.code) && !(d.code == SonyCode.ExposeIndex && id == PropId.OTHER)
        val turned = SonyNotches.applies(d.code, level)
        val options = kept ?: when {
            // Nobody knows what the values of an unnamed setting do; a state has nothing to choose.
            !known || !d.writable && id == PropId.OTHER -> emptyList()
            turned -> SonyFormat.optionsTagged(d, SonyNotches.scale(d))
            d.isRange -> SonyFormat.optionsTagged(d, range(d))
            else -> SonyFormat.optionsTagged(d)
        }
        // 2.00 knows settings without values, which can only be turned up and down.
        val stepOnly = d.writable && known && options.isEmpty() && level < SonyAccess.LEVEL_3 &&
            (turned || d.formFlag == PtpPropDesc.FORM_NONE && d.dataType != PtpType.STR)
        return CameraProp(
            id = id,
            code = "0x%04X".format(d.code),
            label = if (known) SonyCode.name(d.code) else SonyCode.numberName(d.code),
            valueLabel = SonyFormat.format(d, d.current),
            currentKey = if (turned) SonyFormat.key(PtpValue.Num(SonyNotches.plain(d.code, d.current.asLong), d.dataType)) else SonyFormat.key(d.current),
            options = options,
            writable = d.writable && known && (options.isNotEmpty() || stepOnly),
            enabled = d.enabled != 0,
            stepOnly = stepOnly,
            numericRange = if (d.isRange && d.rangeMin is PtpValue.Num && d.rangeMax is PtpValue.Num) d.rangeMin.asInt..d.rangeMax.asInt else null,
            currentTag = SonyFormat.tag(d.code, d.current),
            known = known,
            group = if (known) SonyCode.group(d.code, id) else PropGroup.ADVANCED,
        )
    }

    private fun range(d: PtpPropDesc): List<PtpValue> {
        val min = d.rangeMin!!.asLong; val max = d.rangeMax!!.asLong
        val step = d.rangeStep!!.asLong.coerceAtLeast(1L)
        return if (max < min || (max - min) / step > MAX_RANGE_VALUES) emptyList() else (min..max step step).map { PtpValue.Num(it, d.dataType) }
    }

    private companion object {
        /** Longer ranges are no choice of values any more. */
        const val MAX_RANGE_VALUES = 400
        /** Shown elsewhere: photos waiting, focus, the magnifier and the recording state. The clock is always empty. */
        val STATES = setOf(SonyCode.ObjectInMemory, SonyCode.FocusFound, SonyCode.MovieRecordingState, SonyCode.FocusMagnifierStatus,
            SonyCode.CurrentFocusMagnifierRatio, SonyCode.FocusMagnifierPosition, SonyCode.FocusMagnifierSetting, SonyCode.DateTimeSet)
        val ORDER = compareBy<CameraProp>({ it.group.ordinal }, { it.id.ordinal }, { it.code })
    }
}

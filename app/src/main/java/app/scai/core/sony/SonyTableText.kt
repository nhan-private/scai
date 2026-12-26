package app.scai.core.sony

import app.scai.core.ptp.PtpPropDesc
import app.scai.core.ptp.PtpValue

/** One line of the support report per property, in the camera's own numbers. */
internal object SonyTableText {
    private const val MAX_VALUES = 64

    fun line(d: PtpPropDesc): String = buildString {
        append("%04X %X %02X/%d ".format(d.code, d.dataType, d.getSet, d.enabled))
        append(value(d, d.current))
        if (d.isRange) append(" ${value(d, d.rangeMin)}..${value(d, d.rangeMax)}/${value(d, d.rangeStep)}")
        if (d.isEnum) append(" [${values(d, d.enumValues)}]")
        if (d.knownValues.isNotEmpty() && d.knownValues != d.enumValues) append(" {${values(d, d.knownValues)}}")
    }

    private fun values(d: PtpPropDesc, all: List<PtpValue>) =
        all.take(MAX_VALUES).joinToString(",") { value(d, it) } + if (all.size > MAX_VALUES) ",… ${all.size}" else ""

    /** Texts can hold a name the owner typed in, or a number of this one camera: only the lens is told, of the rest the length. */
    private fun value(d: PtpPropDesc, v: PtpValue?): String = when (v) {
        null -> "-"
        is PtpValue.Num -> v.raw.toString()
        is PtpValue.Str -> if (d.code == SonyCode.LensName) "\"${v.text}\"" else "text of ${v.text.length}"
        is PtpValue.Arr -> "list of ${v.items.size}"
    }
}

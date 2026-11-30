package app.scai.domain

import app.scai.core.camera.CameraProp
import app.scai.core.camera.PropId
import app.scai.core.camera.PropOption
import app.scai.core.camera.ValueTag
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PhotoControlsTest {
    private fun prop(id: PropId, cur: String, opts: List<PropOption>, writable: Boolean = true, enabled: Boolean = true, stepOnly: Boolean = false) =
        CameraProp(id, "0x" + id.ordinal, id.name, opts.firstOrNull { it.key == cur }?.label ?: cur, cur, opts, writable, enabled,
            stepOnly = stepOnly, currentTag = opts.firstOrNull { it.key == cur }?.tag)
    private fun o(k: String, tag: String? = null) = PropOption(k, k, tag)
    private val isoOpts = listOf(o("100"), o("200"), o("400"), o("800"), o("1600"), o("AUTO", ValueTag.ISO_AUTO))
    private fun expo(tag: String) = prop(PropId.EXPOSURE_MODE, tag, listOf(o(ValueTag.EXPO_P, ValueTag.EXPO_P), o(ValueTag.EXPO_A, ValueTag.EXPO_A),
        o(ValueTag.EXPO_S, ValueTag.EXPO_S), o(ValueTag.EXPO_M, ValueTag.EXPO_M)))
    private fun build(vararg p: CameraProp) = PhotoControls.build(p.toList())
    private fun List<PhotoControl>.of(s: PhotoSetting) = first { it.setting == s }

    @Test fun onlyReportedSettingsAppearInFixedOrder() {
        val c = build(prop(PropId.SHUTTER, "1", listOf(o("1"))), prop(PropId.ISO, "400", isoOpts), prop(PropId.OTHER, "x", emptyList()))
        assertEquals(listOf(PhotoSetting.ISO, PhotoSetting.SHUTTER), c.map { it.setting })
    }

    @Test fun isoAutoIsAToggleNotAScaleValue() {
        val manual = build(prop(PropId.ISO, "400", isoOpts)).of(PhotoSetting.ISO)
        assertEquals(5, manual.scale.size); assertEquals(2, manual.index)
        assertTrue(manual.canPrev && manual.canNext && manual.showSlider)
        assertEquals("AUTO", manual.autoOption!!.key); assertFalse(manual.isAuto)
        val auto = build(prop(PropId.ISO, "AUTO", isoOpts)).of(PhotoSetting.ISO)
        assertTrue(auto.isAuto); assertEquals(-1, auto.index)
        assertFalse("no stepping while Auto", auto.canPrev || auto.canNext)
        assertTrue(auto.note!!.contains("Auto"))
    }

    @Test fun prevNextStopAtTheEndsOfTheCameraList() {
        val low = build(prop(PropId.ISO, "100", isoOpts)).of(PhotoSetting.ISO)
        assertFalse(low.canPrev); assertTrue(low.canNext)
        val high = build(prop(PropId.ISO, "1600", isoOpts)).of(PhotoSetting.ISO)
        assertTrue(high.canPrev); assertFalse(high.canNext)
    }

    @Test fun sliderOnlyForScalesWithEnoughValues() {
        assertFalse(build(prop(PropId.APERTURE, "4", listOf(o("2.8"), o("4"), o("5.6")))).of(PhotoSetting.APERTURE).showSlider)
        assertFalse(build(prop(PropId.METERING, "a", (1..8).map { o("$it") } + o("a"))).of(PhotoSetting.METERING).showSlider)
    }

    @Test fun readOnlyExplainsTheExposureModeLock() {
        val c = build(expo(ValueTag.EXPO_S), prop(PropId.APERTURE, "4", listOf(o("2.8"), o("4")), writable = false))
        val ap = c.of(PhotoSetting.APERTURE)
        assertEquals(Availability.READ_ONLY, ap.availability)
        assertTrue(ap.note!!.contains("S mode"))
        assertFalse(ap.canPrev || ap.canNext)
        val sh = build(expo(ValueTag.EXPO_A), prop(PropId.SHUTTER, "1", listOf(o("1")), writable = false)).of(PhotoSetting.SHUTTER)
        assertTrue(sh.note!!.contains("A mode"))
    }

    @Test fun disabledByCameraIsInactive() {
        val c = build(prop(PropId.DRO, "x", listOf(o("x")), enabled = false)).of(PhotoSetting.DRO)
        assertEquals(Availability.INACTIVE, c.availability)
    }

    @Test fun kelvinOnlyWithColourTemperatureWhiteBalance() {
        val wbOpts = listOf(o("auto", ValueTag.WB_AUTO), o("ct", ValueTag.WB_COLOR_TEMP))
        val k = prop(PropId.COLOR_TEMP, "5500", (25..99).map { o("${it * 100}") })
        val inAuto = build(prop(PropId.WHITE_BALANCE, "auto", wbOpts), k).of(PhotoSetting.COLOR_TEMP)
        assertEquals(Availability.INACTIVE, inAuto.availability)
        val inCt = build(prop(PropId.WHITE_BALANCE, "ct", wbOpts), k).of(PhotoSetting.COLOR_TEMP)
        assertEquals(Availability.ADJUSTABLE, inCt.availability)
        assertTrue(inCt.showSlider); assertEquals(75, inCt.scale.size)
        // Unknown WB meaning: no guessing, the camera's own flags decide.
        val unknown = build(prop(PropId.WHITE_BALANCE, "x", listOf(o("x"))), k).of(PhotoSetting.COLOR_TEMP)
        assertEquals(Availability.ADJUSTABLE, unknown.availability)
    }

    @Test fun stepOnlyBodiesCanAlwaysStep() {
        val c = build(prop(PropId.ISO, "400", emptyList(), stepOnly = true)).of(PhotoSetting.ISO)
        assertTrue(c.canPrev && c.canNext); assertFalse(c.showSlider)
    }

    @Test fun driveModesAreGroupedAndUnknownOnesKept() {
        val opts = listOf(o("1", ValueTag.DRIVE_SINGLE), o("2", ValueTag.DRIVE_CONTINUOUS), o("3", ValueTag.DRIVE_CONTINUOUS),
            o("4", ValueTag.DRIVE_SELF_TIMER), o("5", ValueTag.DRIVE_BRACKET_EXPOSURE), o("6", ValueTag.DRIVE_BRACKET_WB),
            o("7", ValueTag.DRIVE_BRACKET_DRO), o("0x9999"))
        val g = build(prop(PropId.DRIVE_MODE, "1", opts)).of(PhotoSetting.DRIVE_MODE).groups
        assertEquals(listOf("Single shooting", "Continuous shooting", "Self-timer", "Exposure bracketing",
            "White balance bracketing", "DRO bracketing", "Other modes reported by the camera"), g.map { it.title })
        assertEquals(2, g[1].options.size)
        assertEquals(8, g.sumOf { it.options.size }) // nothing dropped, nothing added
    }

    @Test fun standardModesTheCameraDoesNotOfferAreListedNotSelectable() {
        val focus = build(prop(PropId.FOCUS_MODE, "s", listOf(o("s", ValueTag.FOCUS_AFS), o("c", ValueTag.FOCUS_AFC), o("m", ValueTag.FOCUS_MF))))
            .of(PhotoSetting.FOCUS_MODE)
        assertEquals(listOf("AF-A", "DMF"), focus.notOffered)
        assertEquals(3, focus.prop.options.size)
        // With no known meanings nothing can be claimed.
        assertTrue(build(prop(PropId.METERING, "1", listOf(o("1"), o("2")))).of(PhotoSetting.METERING).notOffered.isEmpty())
        val dro = build(prop(PropId.DRO, "off", listOf(o("off", ValueTag.DRO_OFF), o("a", ValueTag.DRO_AUTO)) +
            (1..5).map { o("l$it", ValueTag.DRO_LEVEL + it) })).of(PhotoSetting.DRO)
        assertTrue(dro.notOffered.isEmpty())
    }

    @Test fun choiceSettingsHaveNoAutoToggleExceptWhiteBalance() {
        val wb = build(prop(PropId.WHITE_BALANCE, "d", listOf(o("a", ValueTag.WB_AUTO), o("d", ValueTag.WB_DAYLIGHT)))).of(PhotoSetting.WHITE_BALANCE)
        assertEquals("a", wb.autoOption!!.key)
        assertNull(build(prop(PropId.METERING, "1", listOf(o("1")))).of(PhotoSetting.METERING).autoOption)
    }
}

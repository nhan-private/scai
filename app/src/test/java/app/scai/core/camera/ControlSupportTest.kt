package app.scai.core.camera

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Feature support is derived from what the session reports, never from a model name. */
class ControlSupportTest {
    private fun p(id: PropId, writable: Boolean = true, stepOnly: Boolean = false, options: List<PropOption> = listOf(PropOption("1", "1"))) =
        CameraProp(id, "0x" + id.ordinal, id.name, "1", "1", options, writable, enabled = writable, stepOnly = stepOnly)

    private fun level(f: ControlFeature, props: List<CameraProp>, caps: Set<Capability> = emptySet()) =
        ControlSupport.evaluate(f, props, caps).level

    @Test fun reportedAndWritableIsFull() = assertEquals(SupportLevel.FULL, level(ControlFeature.ISO, listOf(p(PropId.ISO))))

    @Test fun notReportedIsUnsupported() = assertEquals(SupportLevel.UNSUPPORTED, level(ControlFeature.APERTURE, listOf(p(PropId.ISO))))

    @Test fun readOnlyInThisModeIsPartial() {
        val s = ControlSupport.evaluate(ControlFeature.APERTURE, listOf(p(PropId.APERTURE, writable = false)), emptySet())
        assertEquals(SupportLevel.PARTIAL, s.level)
        assertTrue(s.reason, s.reason.contains("read-only"))
    }

    @Test fun stepOnlyIsPartial() = assertEquals(SupportLevel.PARTIAL, level(ControlFeature.ISO, listOf(p(PropId.ISO, stepOnly = true, options = emptyList()))))

    @Test fun halfOfAPairIsPartial() = assertEquals(SupportLevel.PARTIAL, level(ControlFeature.WB_SHIFT, listOf(p(PropId.WB_SHIFT_AB))))

    @Test fun operationsFollowCapabilities() {
        assertEquals(SupportLevel.FULL, level(ControlFeature.TOUCH_FOCUS, emptyList(), setOf(Capability.TOUCH_AF)))
        assertEquals(SupportLevel.UNSUPPORTED, level(ControlFeature.TOUCH_FOCUS, emptyList()))
    }

    @Test fun featuresWithoutAKnownCommandAreAlwaysUnsupported() {
        val everything = PropId.entries.map { p(it) }
        val allCaps = Capability.entries.toSet()
        for (f in listOf(ControlFeature.CUSTOM_WB_CAPTURE, ControlFeature.CINE_EI)) {
            assertEquals(f.name, SupportLevel.UNSUPPORTED, level(f, everything, allCaps))
        }
    }

    /** Phase 13: the magnifier is offered only when the camera lists its keys, and never as FULL. */
    @Test fun focusMagnifierIsPartialWhenTheCameraListsItsKeys() {
        assertEquals(SupportLevel.UNSUPPORTED, level(ControlFeature.FOCUS_MAGNIFIER, emptyList()))
        val s = ControlSupport.evaluate(ControlFeature.FOCUS_MAGNIFIER, emptyList(), setOf(Capability.FOCUS_MAGNIFY))
        assertEquals(SupportLevel.PARTIAL, s.level)
        assertTrue(s.reason, s.reason.contains("does not read back"))
    }

    @Test fun rawCodeValuesArePartial() {
        val raw = p(PropId.PICTURE_PROFILE, options = listOf(PropOption("1", "Code 0x01"), PropOption("2", "Code 0x02")))
        val s = ControlSupport.evaluate(ControlFeature.PICTURE_PROFILE, listOf(raw), emptySet())
        assertEquals(SupportLevel.PARTIAL, s.level)
        assertTrue(s.reason, s.reason.contains("raw camera codes"))
        val named = p(PropId.PICTURE_PROFILE, options = listOf(PropOption("1", "PP1"), PropOption("2", "PP2")))
        assertEquals(SupportLevel.FULL, level(ControlFeature.PICTURE_PROFILE, listOf(named)))
    }

    @Test fun nothingIsMarkedHardwareVerified() {
        val all = ControlSupport.evaluate(PropId.entries.map { p(it) }, Capability.entries.toSet())
        assertEquals(ControlFeature.entries.size, all.size)
        assertFalse(all.any { it.hardwareVerified })
        assertTrue(ControlSupport.report(emptyList(), emptySet()).contains("NOT VERIFIED"))
    }
}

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

/** When SCAI offers to take over the settings that have a dial, and what it says about them. */
class DialPriorityTest {
    private val camera = PropOption("0", "Camera", ValueTag.PRIORITY_CAMERA)
    private val phone = PropOption("1", "Application", ValueTag.PRIORITY_PHONE)
    private fun priority(now: PropOption = camera, options: List<PropOption> = listOf(camera, phone), writable: Boolean = true) =
        CameraProp(PropId.CONTROL_PRIORITY, "0xD25A", "Priority (camera / application)", now.label, now.key, options, writable = writable, enabled = true, currentTag = now.tag)
    private fun setting(id: PropId, code: String, writable: Boolean, enabled: Boolean = true) =
        CameraProp(id, code, id.name, "x", "1", listOf(PropOption("1", "x"), PropOption("2", "y")), writable = writable, enabled = enabled)

    @Test fun offeredWhenTheCameraLocksASettingWithADial() {
        val d = DialPriority.of(listOf(priority(), setting(PropId.EXPOSURE_MODE, "0x500E", false), setting(PropId.DRIVE_MODE, "0x5013", false),
            setting(PropId.ISO, "0xD21E", false), setting(PropId.FOCUS_MODE, "0x500A", true)))!!
        assertFalse(d.phoneDecides); assertEquals("1", d.target.key)
        assertEquals("ISO has no dial in this sense", listOf(PhotoSetting.EXPOSURE_MODE, PhotoSetting.DRIVE_MODE), d.locked)
    }

    @Test fun notOfferedWhenNothingIsLocked() {
        assertNull(DialPriority.of(listOf(priority(), setting(PropId.EXPOSURE_MODE, "0x500E", true))))
        assertNull("not in use now is not locked", DialPriority.of(listOf(priority(), setting(PropId.EXPOSURE_COMP, "0x5010", false, enabled = false))))
        assertNull("no such choice on this camera", DialPriority.of(listOf(setting(PropId.EXPOSURE_MODE, "0x500E", false))))
        assertNull(DialPriority.of(listOf(priority(writable = false), setting(PropId.EXPOSURE_MODE, "0x500E", false))))
        assertNull("only the camera can have it", DialPriority.of(listOf(priority(options = listOf(camera)), setting(PropId.EXPOSURE_MODE, "0x500E", false))))
    }

    @Test fun canAlwaysBeGivenBack() {
        val d = DialPriority.of(listOf(priority(now = phone), setting(PropId.EXPOSURE_MODE, "0x500E", true)))!!
        assertTrue(d.phoneDecides); assertEquals("0", d.target.key)
    }

    /** The note under a locked setting leads to the card, but only when the card is there. */
    @Test fun theNoteOfALockedSetting() {
        fun note(vararg p: CameraProp) = PhotoControls.build(p.toList()).first { it.setting == PhotoSetting.EXPOSURE_MODE }.note!!
        val mode = setting(PropId.EXPOSURE_MODE, "0x500E", false)
        assertTrue(note(priority(), mode).contains("“Change from the phone”"))
        assertEquals("Change it on the camera, with the mode dial or MENU", note(mode))
        assertFalse(note(priority(writable = false), mode).contains("Change from the phone"))
    }

    /** What the exposure mode decides is certain, so it is said even when the camera only marks the setting as not in use. */
    @Test fun theExposureModeExplainsApertureAndShutter() {
        val mode = CameraProp(PropId.EXPOSURE_MODE, "0x500E", "Exposure mode", "P", "2", listOf(PropOption("2", "P", ValueTag.EXPO_P)), writable = true, enabled = true, currentTag = ValueTag.EXPO_P)
        val c = PhotoControls.build(listOf(mode, setting(PropId.APERTURE, "0x5007", false, enabled = false), setting(PropId.SHUTTER, "0xD20D", false), setting(PropId.DRO, "0xD201", false, enabled = false)))
        fun of(s: PhotoSetting) = c.first { it.setting == s }
        assertEquals("Set by the camera in P mode", of(PhotoSetting.APERTURE).note); assertEquals(Availability.INACTIVE, of(PhotoSetting.APERTURE).availability)
        assertEquals("Set by the camera in P mode", of(PhotoSetting.SHUTTER).note)
        assertEquals("Not used in the camera's current mode", of(PhotoSetting.DRO).note)
    }
}

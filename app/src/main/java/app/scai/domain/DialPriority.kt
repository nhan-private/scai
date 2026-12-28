package app.scai.domain

import app.scai.core.camera.CameraProp
import app.scai.core.camera.PropId
import app.scai.core.camera.PropOption
import app.scai.core.camera.ValueTag

/**
 * Settings that also have a dial or a switch on the camera can only be decided by one side, and in protocol 3.00 the camera
 * says by which (Sony 0xD25A). While it is the camera, an α1 II locks the exposure mode, the focus mode, the drive mode and
 * the exposure compensation for the phone, an α7S III only the exposure mode. SCAI never takes this over by itself: the user
 * does, and the camera gets it back at the end.
 */
class DialPriority private constructor(val prop: CameraProp, val phoneDecides: Boolean, val target: PropOption, val locked: List<PhotoSetting>) {
    companion object {
        private val withDial = listOf(PhotoSetting.EXPOSURE_MODE, PhotoSetting.EXPOSURE_COMP, PhotoSetting.FOCUS_MODE, PhotoSetting.DRIVE_MODE)

        /** Null when there is nothing to hand over: the camera knows no such choice, allows no change of it, or locks nothing. */
        fun of(props: List<CameraProp>): DialPriority? {
            val p = props.firstOrNull { it.id == PropId.CONTROL_PRIORITY && it.writable && it.enabled } ?: return null
            val phone = when (p.currentTag) { ValueTag.PRIORITY_PHONE -> true; ValueTag.PRIORITY_CAMERA -> false; else -> return null }
            val target = p.options.firstOrNull { it.tag == if (phone) ValueTag.PRIORITY_CAMERA else ValueTag.PRIORITY_PHONE } ?: return null
            val locked = withDial.filter { s -> props.any { it.id == s.propId && it.enabled && !it.writable } }
            return if (!phone && locked.isEmpty()) null else DialPriority(p, phone, target, locked)
        }
    }
}

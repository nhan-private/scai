package app.scai.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Shader
import app.scai.core.camera.CameraProp
import app.scai.core.camera.CameraStatus
import app.scai.core.camera.Capability
import app.scai.core.camera.FocusFrame
import app.scai.core.camera.LiveFrame
import app.scai.core.camera.ModeKind
import app.scai.core.camera.PropId
import app.scai.core.compat.ShootingModes
import app.scai.core.ptp.PtpPropDesc
import app.scai.core.ptp.PtpType
import app.scai.core.ptp.PtpValue
import app.scai.core.sony.SonyCode
import app.scai.core.sony.SonyFormat
import app.scai.domain.TestCameraSession
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.flow
import java.io.ByteArrayOutputStream

/**
 * TEST FIXTURE ONLY: a scripted camera for rendering the real UI with camera data. Properties are
 * built from Sony property descriptors through the same conversion real camera data takes; the
 * live view is a synthetic test scene (never presented as camera output outside tests).
 */
object ScriptedCamera {
    private fun desc(code: Int, type: Int, cur: Long, values: List<Long>, writable: Boolean = true) = PtpPropDesc(
        code, type, writable, 1, PtpValue.Num(cur, type), PtpValue.Num(cur, type), PtpPropDesc.FORM_ENUM,
        enumValues = values.map { PtpValue.Num(it, type) })

    private fun prop(d: PtpPropDesc) = CameraProp(SonyCode.propId(d.code), "0x%04X".format(d.code), SonyCode.name(d.code),
        SonyFormat.format(d.code, d.current), SonyFormat.key(d.current), SonyFormat.optionsTagged(d), d.writable, true,
        currentTag = SonyFormat.tag(d.code, d.current))

    fun props(): List<CameraProp> = listOf(
        desc(SonyCode.ExposureProgram, PtpType.UINT16, 1, listOf(2, 3, 4, 1)),
        desc(SonyCode.Iso, PtpType.UINT32, 800, listOf(100, 200, 400, 800, 1600, 3200, 6400, 12800, 0x00FFFFFF)),
        desc(SonyCode.FNumber, PtpType.UINT16, 280, listOf(140, 180, 200, 280, 400, 560, 800, 1100, 1600)),
        desc(SonyCode.ShutterSpeed, PtpType.UINT32, (1L shl 16) or 50, listOf(25, 30, 50, 60, 100, 125, 250, 500, 1000).map { (1L shl 16) or it.toLong() }),
        desc(SonyCode.ExposureBias, PtpType.INT16, 0, listOf(-1000L and 0xFFFF, -700L and 0xFFFF, -300L and 0xFFFF, 0, 300, 700, 1000)),
        desc(SonyCode.FocusMode, PtpType.UINT16, 0x8004, listOf(0x0002, 0x8004, 0x8006, 0x0001)),
        desc(SonyCode.WhiteBalance, PtpType.UINT16, 0x8012, listOf(0x0002, 0x0004, 0x8011, 0x8010, 0x0006, 0x8001, 0x0007, 0x8012)),
        desc(SonyCode.ColorTemp, PtpType.UINT16, 5600, (25..99).map { it * 100L }),
        desc(SonyCode.MeteringMode, PtpType.UINT16, 0x8001, listOf(0x8001, 0x8002, 0x8003, 0x8004, 0x8006)),
        desc(SonyCode.DRangeOptimize, PtpType.UINT8, 0x01, listOf(0x01, 0x1F, 0x11, 0x12, 0x13, 0x14, 0x15)),
        desc(SonyCode.DriveMode, PtpType.UINT16, 0x0001, listOf(0x0001, 0x0002, 0x8015, 0x8004, 0x8003, 0x8337, 0x8018, 0x8019)),
    ).map { prop(it) }

    /** Synthetic scene: sky gradient, horizon, a subject with edges (for peaking/zebra/scopes). */
    fun sceneJpeg(w: Int = 1024, h: Int = 576): ByteArray {
        val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val c = Canvas(b)
        val p = Paint(Paint.ANTI_ALIAS_FLAG)
        p.shader = LinearGradient(0f, 0f, 0f, h * 0.62f, 0xFF2D5C8E.toInt(), 0xFFE9B98A.toInt(), Shader.TileMode.CLAMP)
        c.drawRect(0f, 0f, w.toFloat(), h * 0.62f, p)
        p.shader = LinearGradient(0f, h * 0.62f, 0f, h.toFloat(), 0xFF3B4A2E.toInt(), 0xFF141A10.toInt(), Shader.TileMode.CLAMP)
        c.drawRect(0f, h * 0.62f, w.toFloat(), h.toFloat(), p)
        p.shader = null
        p.color = 0xFFFFF4D6.toInt(); c.drawCircle(w * 0.72f, h * 0.36f, h * 0.07f, p)
        p.color = 0xFF1C1C1C.toInt(); c.drawRect(w * 0.30f, h * 0.30f, w * 0.44f, h * 0.80f, p)
        p.color = 0xFFC97B5A.toInt(); c.drawCircle(w * 0.37f, h * 0.25f, h * 0.07f, p)
        p.color = 0xFFEDEDED.toInt(); c.drawRect(w * 0.55f, h * 0.55f, w * 0.65f, h * 0.85f, p)
        return ByteArrayOutputStream().also { b.compress(Bitmap.CompressFormat.JPEG, 85, it) }.toByteArray()
    }

    /** Nothing but white, like an overexposed sky. */
    fun whiteJpeg(w: Int = 1024, h: Int = 576): ByteArray = ByteArrayOutputStream().also { out ->
        Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).apply { eraseColor(-1) }.compress(Bitmap.CompressFormat.JPEG, 90, out)
    }.toByteArray()

    /** A camera without a mode dial, in the mode with [tag]; it lists the modes of its help guide. */
    fun withoutDial(model: String, tag: String, more: List<CameraProp> = emptyList()): TestCameraSession {
        val options = SonyFormat.modeOptions(ShootingModes.of(model)!!.tags.filter { ModeKind.of(it) != ModeKind.RECALL }); val now = options.first { it.tag == tag }
        val mode = CameraProp(PropId.EXPOSURE_MODE, "0x500E", "Exposure mode", now.label, now.key, options, true, true, currentTag = tag)
        return session(model = model).apply { properties.value = listOf(mode) + props().filter { it.id != PropId.EXPOSURE_MODE } + more }
    }

    fun session(jpeg: ByteArray = sceneJpeg(), model: String = "TEST", focus: () -> List<FocusFrame> = { emptyList() }): TestCameraSession {
        return TestCameraSession(
            setOf(Capability.LIVE_VIEW, Capability.STILL_CAPTURE, Capability.MOVIE_RECORD, Capability.PROPERTY_CONTROL,
                Capability.TOUCH_AF, Capability.HALF_PRESS, Capability.CONTINUOUS_SHOOTING, Capability.BATTERY_INFO,
                Capability.STORAGE_INFO, Capability.DIRECT_TRANSFER_ORIGINAL),
            props(),
            liveFrames = { flow { while (true) { emit(LiveFrame(jpeg, 0, jpeg.size, System.nanoTime(), focus())); delay(66) } } }, model = model,
        ).apply { status.value = CameraStatus(batteryPercent = 82, remainingShots = 1450, remainingRecordSeconds = 7260) }
    }
}

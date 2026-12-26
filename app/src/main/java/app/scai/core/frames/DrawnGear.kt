package app.scai.core.frames

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import kotlin.math.max
import kotlin.math.min

/**
 * SCAI's own drawings of cameras and lenses, for when there is no product picture on the phone: plain shapes that show the kind of camera
 * and the length and mark of the lens, not a likeness of one product.
 */
internal object DrawnGear {
    private val METAL = intArrayOf(0xFF3B3E44.toInt(), 0xFF25272C.toInt(), 0xFF15161A.toInt())
    private const val EDGE = 0xFF54585F.toInt()

    private fun down(r: RectF, vararg c: Int) = LinearGradient(0f, r.top, 0f, r.bottom, c, null, Shader.TileMode.CLAMP)
    private fun across(r: RectF, vararg c: Int) = LinearGradient(r.left, 0f, r.right, 0f, c, null, Shader.TileMode.CLAMP)

    private fun Canvas.block(r: RectF, corner: Float, vararg c: Int = METAL) {
        drawRoundRect(r, corner, corner, paint(Color.BLACK) { shader = down(r, *c) })
        drawRoundRect(RectF(r.left + .6f, r.top + .6f, r.right - .6f, r.bottom - .6f), corner, corner, paint(EDGE) { style = Paint.Style.STROKE; strokeWidth = 1.2f; alpha = 150 })
    }

    /** The camera from the front, on a field 300 × 210 (action cameras and compacts use less of it). */
    fun body(b: Body?, h: Float, faces: Faces): Block {
        val shape = b?.shape ?: BodyShape.VIEWFINDER
        val (fw, fh) = when (shape) { BodyShape.ACTION -> 210f to 150f; BodyShape.LENS_STYLE -> 190f to 190f; BodyShape.CAMCORDER -> 300f to 170f; BodyShape.VIEWFINDER, BodyShape.BRIDGE -> 290f to 215f; else -> 290f to 180f }
        return Shape(h * fw / fh, h) { x, y ->
            save(); translate(x, y); scale(h / fh, h / fh)
            when (shape) {
                BodyShape.VIEWFINDER, BodyShape.BRIDGE -> {
                    drawPath(Path().apply { moveTo(104f, 46f); lineTo(120f, 8f); quadTo(124f, 2f, 132f, 2f); lineTo(166f, 2f); quadTo(174f, 2f, 178f, 8f); lineTo(196f, 46f); close() }, paint(Color.BLACK) { shader = down(RectF(0f, 0f, 1f, 50f), 0xFF484C53.toInt(), 0xFF24262B.toInt()) })
                    dial(218f, 26f, 40f, 16f); dial(38f, 24f, 34f, 14f)
                    block(RectF(6f, 40f, 284f, 210f), 20f); grip(RectF(4f, 44f, 78f, 212f))
                    word(149f, 27f, 12f)
                    if (shape == BodyShape.BRIDGE) lensFront(150f, 128f, 78f, b?.zeissLens == true, faces) else mount(152f, 126f, 68f, b)
                }
                BodyShape.FLAT, BodyShape.CINEMA -> {
                    if (shape == BodyShape.CINEMA) { dial(48f, 12f, 30f, 12f); block(RectF(6f, 18f, 284f, 176f), 14f, 0xFF4A4D53.toInt(), 0xFF34373C.toInt(), 0xFF222428.toInt()) } else { dial(226f, 8f, 40f, 16f); block(RectF(6f, 20f, 284f, 176f), 18f) }
                    grip(RectF(4f, 24f, 74f, 178f)); word(104f, 36f, 11f)
                    if (shape == BodyShape.CINEMA) drawCircle(262f, 152f, 7f, paint(0xFFD9342B.toInt()))
                    mount(158f, 102f, 62f, b)
                }
                BodyShape.COMPACT -> { dial(222f, 14f, 38f, 12f); block(RectF(8f, 24f, 282f, 172f), 16f); word(58f, 46f, 11f); lensFront(158f, 100f, 62f, b?.zeissLens == true, faces) }
                BodyShape.ACTION -> { block(RectF(6f, 14f, 204f, 146f), 18f); word(160f, 34f, 10f); lensFront(92f, 84f, 42f, b?.zeissLens == true, faces) }
                BodyShape.LENS_STYLE -> { block(RectF(14f, 14f, 176f, 176f), 81f); lensFront(95f, 95f, 74f, b?.zeissLens == true, faces) }
                BodyShape.CAMCORDER -> { block(RectF(40f, 30f, 294f, 150f), 46f); word(226f, 62f, 12f); lensFront(78f, 90f, 62f, b?.zeissLens == true, faces) }
            }
            restore()
        }
    }

    private fun Canvas.dial(x: Float, y: Float, w: Float, h: Float) {
        val r = RectF(x, y, x + w, y + h + 8); drawRoundRect(r, 3f, 3f, paint(Color.BLACK) { shader = across(r, 0xFF1A1B1F.toInt(), 0xFF5A5E66.toInt(), 0xFF2A2C31.toInt(), 0xFF17181B.toInt()) })
        val p = paint(0x40000000); var i = x + 3; while (i < x + w - 2) { drawRect(i, y + 2, i + 1.2f, y + h, p); i += 3.4f }
    }

    private fun Canvas.grip(r: RectF) {
        drawPath(Path().apply { addRoundRect(r, floatArrayOf(26f, 26f, 18f, 18f, 16f, 16f, 24f, 24f), Path.Direction.CW) }, paint(Color.BLACK) { shader = across(r, 0xFF101114.toInt(), 0xFF2B2D32.toInt(), 0xFF1B1C20.toInt()) })
        val p = paint(0x14FFFFFF); var gy = r.top + 12; while (gy < r.bottom - 12) { var gx = r.left + 10 + ((gy / 6).toInt() % 2) * 3; while (gx < r.right - 10) { drawCircle(gx, gy, 1.1f, p); gx += 6f }; gy += 6f }
    }

    /** A plain light bar stands where a camera has its name. */
    private fun Canvas.word(cx: Float, cy: Float, h: Float) {
        drawRoundRect(RectF(cx - h * 1.7f, cy - h * .16f, cx + h * 1.7f, cy + h * .16f), h * .16f, h * .16f, paint(0x66FFFFFF))
    }

    /** An open lens mount with the sensor behind it; full-frame cameras get the wider sensor and Sony's orange ring. */
    private fun Canvas.mount(cx: Float, cy: Float, r: Float, b: Body?) {
        val full = b == null || b.family == app.scai.core.compat.Family.ALPHA_FF || b.code in setOf("ILME-FX3", "ILME-FX3A", "ILME-FX2", "ILME-FX5", "ILME-FX6V", "ILME-FR7", "ZV-E1", "ILX-LR1", "ILCA-99M2", "SLT-A99V", "DSLR-A850")
        drawCircle(cx, cy, r + 5, paint(0xFF0C0D0F.toInt()))
        val ring = RectF(cx - r, cy - r, cx + r, cy + r)
        drawCircle(cx, cy, r, paint(Color.BLACK) { shader = LinearGradient(ring.left, ring.top, ring.right, ring.bottom, intArrayOf(0xFFF2F3F5.toInt(), 0xFF8D9299.toInt(), 0xFFDDE0E4.toInt(), 0xFF70757C.toInt()), null, Shader.TileMode.CLAMP) })
        if (full) drawCircle(cx, cy, r + 1.5f, paint(Kit.ALPHA_ORANGE) { style = Paint.Style.STROKE; strokeWidth = 3f })
        drawCircle(cx, cy, r * .82f, paint(0xFF101114.toInt()))
        for (a in listOf(20f, 95f, 160f, 215f, 275f, 340f)) { val t = Math.toRadians(a.toDouble()); drawCircle(cx + r * .91f * kotlin.math.cos(t).toFloat(), cy + r * .91f * kotlin.math.sin(t).toFloat(), 2.4f, paint(0xFF4A4E55.toInt())) }
        val sw = r * (if (full) 1.12f else .84f); val sh = sw / 1.5f; val s = RectF(cx - sw / 2, cy - sh / 2, cx + sw / 2, cy + sh / 2)
        drawRoundRect(RectF(s.left - 5, s.top - 5, s.right + 5, s.bottom + 5), 4f, 4f, paint(0xFF050506.toInt()))
        drawRoundRect(s, 2f, 2f, paint(Color.BLACK) { shader = LinearGradient(s.left, s.top, s.right, s.bottom, intArrayOf(0xFF5B4BC4.toInt(), 0xFF2C6FD8.toInt(), 0xFF1D8F8A.toInt()), null, Shader.TileMode.CLAMP) })
    }

    private fun Canvas.lensFront(cx: Float, cy: Float, r: Float, zeiss: Boolean, faces: Faces) {
        drawCircle(cx, cy, r + 5, paint(0xFF0A0B0C.toInt()))
        for ((f, c) in listOf(1f to 0xFF2D2F34.toInt(), .86f to 0xFF17181B.toInt(), .74f to 0xFF26282D.toInt(), .62f to 0xFF0C0D10.toInt())) drawCircle(cx, cy, r * f, paint(c))
        glass(cx, cy, r * .5f)
        if (zeiss) drawRoundRect(RectF(cx + r * .74f, cy + r * .74f, cx + r * 1.02f, cy + r * 1.02f), 2f, 2f, paint(Kit.ZEISS_BLUE))
    }

    private fun Canvas.glass(cx: Float, cy: Float, r: Float) {
        drawCircle(cx, cy, r, paint(Color.BLACK) { shader = RadialGradient(cx - r * .2f, cy - r * .3f, r * 1.4f, intArrayOf(0xFF39507E.toInt(), 0xFF1A2140.toInt(), 0xFF07080D.toInt()), floatArrayOf(0f, .5f, 1f), Shader.TileMode.CLAMP) })
        drawOval(RectF(cx - r * .62f, cy - r * .72f, cx + r * .1f, cy - r * .2f), paint(0x4DC9D8FF))
        drawOval(RectF(cx + r * .12f, cy + r * .3f, cx + r * .56f, cy + r * .6f), paint(0x33B98CFF))
    }

    /** The lens from the side, front to the left: longer for a longer focal length, white from 200 mm on as Sony builds its G lenses. */
    fun lens(l: Lens?, h: Float, faces: Faces): Block {
        val tele = (l?.tele ?: 50.0).toFloat(); val fast = l?.aperture?.let { it <= 1.8 } == true
        val length = when { tele >= 400 -> 300f; tele >= 200 -> 250f; tele >= 100 -> 190f; tele >= 60 || l?.zoom == true -> 160f; fast -> 135f; else -> 105f }
        val white = tele >= 200 && l?.line in setOf(LensLine.G, LensLine.G_MASTER)
        val fh = 130f
        return Shape(h * length / fh, h) { x, y ->
            save(); translate(x, y); scale(h / fh, h / fh)
            fun tube(x0: Float, x1: Float, half: Float, light: Boolean) {
                val r = RectF(x0, 65 - half, x1, 65 + half)
                drawRoundRect(r, 5f, 5f, paint(Color.BLACK) { shader = if (light) down(r, 0xFFD9DADC.toInt(), 0xFFFAFAFA.toInt(), 0xFFE4E5E7.toInt(), 0xFFA5A8AD.toInt()) else down(r, 0xFF1D1E22.toInt(), 0xFF565A62.toInt(), 0xFF2A2C31.toInt(), 0xFF0D0E10.toInt()) })
            }
            fun ribs(x0: Float, x1: Float, half: Float) { tube(x0, x1, half, false); val p = paint(0x59000000); var i = 65 - half + 4; while (i < 65 + half - 3) { drawRect(x0 + 2, i, x1 - 2, i + 1.6f, p); i += 4.2f } }
            val e = length
            tube(e - 14, e, 32f, true) // the metal of the mount
            tube(e * .62f, e - 10, 44f, white); ribs(e * .36f, e * .64f, 50f); tube(e * .12f, e * .38f, 53f, white); tube(4f, e * .15f, 58f, white && tele >= 400)
            drawOval(RectF(0f, 9f, 18f, 121f), paint(0xFF0B0C0E.toInt())); drawOval(RectF(2.5f, 17f, 15f, 113f), paint(Color.BLACK) { shader = LinearGradient(0f, 17f, 0f, 113f, intArrayOf(0xFF4C5F96.toInt(), 0xFF141830.toInt(), 0xFF3A2A55.toInt()), null, Shader.TileMode.CLAMP) })
            val bx = e * .25f - 8
            when (l?.line) {
                LensLine.G_MASTER -> { drawRoundRect(RectF(bx, 50f, bx + 17, 67f), 2f, 2f, paint(Kit.G_ORANGE)); Txt("G", 14f, Color.WHITE, faces.bold, line = 1f).let { it.draw(this, bx + 8.5f - it.w / 2, 51.5f) } }
                LensLine.G -> { drawRoundRect(RectF(bx, 50f, bx + 17, 67f), 2f, 2f, paint(0xFF17181B.toInt())); Txt("G", 14f, Color.WHITE, faces.bold, line = 1f).let { it.draw(this, bx + 8.5f - it.w / 2, 51.5f) } }
                LensLine.ZEISS -> { drawRoundRect(RectF(bx - 2, 48f, bx + 20, 70f), 2f, 2f, paint(Kit.ZEISS_BLUE)); Txt("ZEISS", 6.4f, Color.WHITE, faces.bold, line = 1f).let { it.draw(this, bx + 9 - it.w / 2, 55.5f) } }
                else -> {}
            }
            restore()
        }
    }

    /**
     * The camera from behind with [screen] on its display, 420 × 270. [screen] is drawn into the display as large as it fits.
     */
    fun back(h: Float, body: Body?, shot: (Canvas, RectF) -> Unit): Block = Shape(h * 420f / 290f, h) { x, y ->
        save(); translate(x, y); scale(h / 290f, h / 290f)
        val hump = body?.shape in setOf(null, BodyShape.VIEWFINDER, BodyShape.BRIDGE)
        if (hump) { block(RectF(132f, 4f, 244f, 74f), 16f, 0xFF43474E.toInt(), 0xFF1F2125.toInt()); drawRoundRect(RectF(146f, 14f, 230f, 58f), 10f, 10f, paint(0xFF08090A.toInt())); drawRoundRect(RectF(160f, 22f, 216f, 50f), 5f, 5f, paint(0xFF1C2233.toInt())) }
        dial(318f, 26f, 48f, 14f); dial(40f, 30f, 38f, 12f)
        block(RectF(4f, 44f, 416f, 286f), 26f)
        val d = RectF(24f, 74f, 306f, 268f)
        drawRoundRect(RectF(d.left - 6, d.top - 6, d.right + 6, d.bottom + 6), 10f, 10f, paint(0xFF060607.toInt()))
        shot(this, d)
        drawRoundRect(d, 2f, 2f, paint(Color.WHITE) { shader = LinearGradient(d.left, d.top, d.right, d.bottom, intArrayOf(0x2EFFFFFF, 0x00FFFFFF, 0x00FFFFFF), floatArrayOf(0f, .35f, 1f), Shader.TileMode.CLAMP) })
        val key = paint(0xFF0E0F11.toInt()); val rim = paint(0xFF4B4F56.toInt()) { style = Paint.Style.STROKE; strokeWidth = 1.4f }
        for ((cx, cy, r) in listOf(Triple(338f, 84f, 10f), Triple(384f, 84f, 12f), Triple(338f, 128f, 9f), Triple(388f, 240f, 9f), Triple(334f, 262f, 8f), Triple(382f, 268f, 8f))) { drawCircle(cx, cy, r, key); drawCircle(cx, cy, r, rim) }
        drawCircle(360f, 192f, 32f, key); drawCircle(360f, 192f, 32f, rim); drawCircle(360f, 192f, 21f, rim); drawCircle(360f, 192f, 11f, paint(0xFF25272C.toInt()))
        restore()
    }
}

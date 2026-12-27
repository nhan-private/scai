package app.scai.core.frames

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.fonts.Font
import android.graphics.fonts.FontFamily
import android.graphics.fonts.FontStyle
import app.scai.R
import java.util.Locale
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Draws frames. The same layout is used for a thumbnail, the picture in the editor and the file: only the scale differs. */
class FrameRenderer(context: Context, private val pictures: Pictures, private val locale: () -> Locale) {
    private val res = context.applicationContext.resources
    private val faces by lazy {
        // Inter is drawn differently for small and for large letters ("opsz"): open and wide, or fine and close.
        fun inter(weight: Int, large: Boolean): Typeface = runCatching {
            val font = Font.Builder(res, R.font.inter).setFontVariationSettings("'opsz' ${if (large) 32 else 14}, 'wght' $weight").setWeight(weight).build()
            Typeface.CustomFallbackBuilder(FontFamily.Builder(font).build()).setStyle(FontStyle(weight, FontStyle.FONT_SLANT_UPRIGHT)).setSystemFallback("sans-serif").build()
        }.getOrNull() ?: Typeface.create(Typeface.DEFAULT, weight, false)
        fun font(id: Int): Typeface = runCatching { res.getFont(id) }.getOrNull() ?: Typeface.DEFAULT
        Faces(font(R.font.frame_light), inter(400, false), inter(500, false), inter(600, true), inter(700, true),
            font(R.font.frame_serif), font(R.font.frame_serif_italic), font(R.font.frame_technical), font(R.font.frame_script), font(R.font.frame_mono), font(R.font.frame_narrow))
    }

    internal fun compose(photo: FramePhoto, style: FrameStyle, painter: PhotoPainter = small(photo)): Comp {
        val t = FrameTemplates[style.template]
        var now = small(photo)
        val kit = Kit(photo, photo.info, style, t, faces, pictures, { c, to, crop -> now.draw(c, to, crop) }, locale())
        return t.compose(kit).shaped(style.ratio.value, kit).also { c -> c.products = kit.lifted; c.before = { settle(c); now = painter; c.before = {} } }
    }

    /** Shows every product the ground that it stands on, in a small drawing of the frame without products. */
    private fun settle(c: Comp) {
        val products = c.products; if (products.isEmpty()) return
        val f = min(1f, 480f / max(c.w, c.h)); val b = Bitmap.createBitmap(max(1, (c.w * f).roundToInt()), max(1, (c.h * f).roundToInt()), Bitmap.Config.ARGB_8888)
        products.forEach { it.search = true }
        try { draw(Canvas(b), c, b.width, b.height) } finally { products.forEach { it.search = false } }
        val photo = c.photo?.let { RectF(it.left * f, it.top * f, it.right * f, it.bottom * f) }
        products.forEach { it.look(b, f, photo) }; b.recycle()
    }

    /** Adds ground on two sides until the picture has the wanted shape; nothing is cut off. */
    private fun Comp.shaped(ratio: Float?, kit: Kit): Comp {
        if (ratio == null || kotlin.math.abs(w / h - ratio) < .004f) return this
        val nw = if (w / h < ratio) h * ratio else w; val nh = if (w / h < ratio) h else w / ratio
        val dx = (nw - w) / 2; val dy = (nh - h) / 2
        return Comp(nw, nh, back ?: kit.back, items.map { Placed(it.block, it.x + dx, it.y + dy) }, photo?.let { RectF(it).apply { offset(dx, dy) } })
    }

    private fun small(photo: FramePhoto) = PhotoPainter { c, to, crop ->
        val b = photo.small
        val src = android.graphics.Rect((crop.left * b.width).roundToInt(), (crop.top * b.height).roundToInt(), (crop.right * b.width).roundToInt(), (crop.bottom * b.height).roundToInt())
        c.drawBitmap(b, src, to, Paint(Paint.FILTER_BITMAP_FLAG or Paint.DITHER_FLAG))
    }

    /** The framed photo for the screen, at most [maxW] × [maxH] pixels. */
    fun preview(photo: FramePhoto, style: FrameStyle, maxW: Int, maxH: Int = maxW * 3): Bitmap {
        val c = compose(photo, style)
        val f = min(maxW / c.w, maxH / c.h)
        val out = Bitmap.createBitmap(max(1, (c.w * f).roundToInt()), max(1, (c.h * f).roundToInt()), Bitmap.Config.ARGB_8888)
        paint(Canvas(out), c, out.width, out.height)
        return out
    }

    /** Width : height of the finished picture, to keep its place free before it is drawn. */
    fun shape(photo: FramePhoto, style: FrameStyle): Float = compose(photo, style).let { it.w / it.h }

    /** The maker's picture of a camera or lens, at most [side] pixels wide and high; null while there is none on the phone. */
    fun gearPicture(gear: Gear, side: Int): Bitmap? = pictures.of(gear)?.let { b ->
        val f = min(1f, side.toFloat() / max(b.width, b.height)); if (f >= 1f) b else Raster.sized(b, max(1, (b.width * f).roundToInt()), max(1, (b.height * f).roundToInt()))
    }

    /** One logo in dark colours, at most [side] pixels wide. */
    fun markPicture(photo: FramePhoto, mark: Mark, side: Int): Bitmap? {
        val t = FrameTemplates.all.first()
        val b = Kit(photo, photo.info, t.style(), t, faces, pictures, small(photo), locale()).brand(mark, side * .4f, 0xFF16181D.toInt())
        return if (b.w <= 0f || b.h <= 0f) null else bitmap(b, min(1f, side / b.w))
    }

    private fun bitmap(b: Block, f: Float = 1f): Bitmap {
        val out = Bitmap.createBitmap(max(1, (b.w * f).roundToInt()), max(1, (b.h * f).roundToInt()), Bitmap.Config.ARGB_8888)
        b.draw(Canvas(out).apply { scale(f, f) }, 0f, 0f)
        return out
    }

    internal fun paint(canvas: Canvas, c: Comp, w: Int, h: Int) { c.before(); draw(canvas, c, w, h) }

    private fun draw(canvas: Canvas, c: Comp, w: Int, h: Int) {
        canvas.drawColor(Color.WHITE)
        canvas.save(); canvas.scale(w / c.w, h / c.h)
        // A little more than the sheet: otherwise rounding can leave a thin light line at the edge.
        c.back?.invoke(canvas, RectF(-1f, -1f, c.w + 1f, c.h + 1f))
        c.products.forEach { it.shine(canvas) }
        c.items.forEach { it.block.draw(canvas, it.x, it.y) }
        canvas.restore()
    }
}

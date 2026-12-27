package app.scai.core.frames

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Picture as Recording
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Rect
import android.graphics.RectF

/**
 * A frame taken apart for a video. [still] holds everything that stands still and is open where the video shows through; [parts] say, from
 * the lowest to the highest, what moves behind it. [mask] tells where the sharp video is seen; it is needed only over a ground that moves too.
 */
internal class MovieSheet(val width: Int, val height: Int, val still: Bitmap, val mask: Bitmap?, val parts: List<Part>) {
    /** All places in pixels of the sheet, from its upper left corner. */
    sealed interface Part
    /** The video itself; [crop] is the part of it that fills [to], in parts of the picture. */
    class Window(val to: RectF, val crop: RectF) : Part
    /** The whole sheet shows the video strongly blurred; the picture itself reaches over [to]. */
    class Ground(val to: RectF) : Part
    /** A pane of thick glass at [at]; the video lies at [on] behind it. The outer [rim] bends the picture. */
    class Pane(val at: RectF, val corner: Float, val rim: Float, val on: RectF, /** 0 = soft, 1 = nearly sharp. */ val clear: Float = 0f) : Part

    val windows: List<Window> get() = parts.filterIsInstance<Window>()
    fun recycle() { still.recycle(); mask?.recycle() }
}

/** A photo that moves. Its places stay open in the drawing and are noted down, because the picture for them comes later, many times a second. */
internal interface Moving : PhotoPainter {
    fun ground(c: Canvas, to: RectF)
    fun glass(c: Canvas, at: RectF, corner: Float, rim: Float, on: RectF, clear: Float)
}

/** [still] draws on any other canvas, for example where a shade is worked out. */
internal class Openings(private val still: PhotoPainter) : Moving {
    override fun draw(c: Canvas, to: RectF, crop: RectF) = when (c) {
        is SheetCanvas -> { c.parts += MovieSheet.Window(c.pixels(to), RectF(crop)); c.drawRect(to, CLEAR) }
        is MaskCanvas -> c.window(to)
        else -> still.draw(c, to, crop)
    }
    override fun ground(c: Canvas, to: RectF) { if (c is SheetCanvas) { c.parts += MovieSheet.Ground(c.pixels(to)); c.drawRect(to, CLEAR) } }
    override fun glass(c: Canvas, at: RectF, corner: Float, rim: Float, on: RectF, clear: Float) {
        if (c !is SheetCanvas) return
        val f = c.pixels(RectF(0f, 0f, 1f, 1f)).width()
        c.parts += MovieSheet.Pane(c.pixels(at), corner * f, rim * f, c.pixels(on), clear)
        c.drawPath(Path().apply { addRoundRect(at, corner, corner, Path.Direction.CW) }, CLEAR)
    }
    private companion object { val CLEAR = Paint(Paint.ANTI_ALIAS_FLAG).apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR) } }
}

/** From the units of this canvas to its pixels. Android calls it unreliable, but that is only so on the canvas of a view. */
@Suppress("DEPRECATION") internal fun Canvas.matrix(to: Matrix) = getMatrix(to)

/** The canvas for everything that stands still. */
internal class SheetCanvas(b: Bitmap) : Canvas(b) {
    val parts = ArrayList<MovieSheet.Part>()
    fun pixels(r: RectF): RectF = RectF().also { Matrix().apply { matrix(this) }.mapRect(it, r) }
}

/** Keeps only the places of the video, with every clip and every turn of the drawing; all other parts are left out. */
internal class MaskCanvas(b: Bitmap) : Canvas(b) {
    private var open = false
    fun window(to: RectF) { open = true; try { super.drawRect(to, WHITE) } finally { open = false } }

    override fun drawColor(color: Int) {}
    override fun drawColor(color: Int, mode: PorterDuff.Mode) {}
    override fun drawPaint(paint: Paint) {}
    override fun drawRect(rect: RectF, paint: Paint) { if (open) super.drawRect(rect, paint) }
    override fun drawRect(r: Rect, paint: Paint) {}
    override fun drawRect(left: Float, top: Float, right: Float, bottom: Float, paint: Paint) { if (open) super.drawRect(left, top, right, bottom, paint) }
    override fun drawRoundRect(rect: RectF, rx: Float, ry: Float, paint: Paint) {}
    override fun drawRoundRect(left: Float, top: Float, right: Float, bottom: Float, rx: Float, ry: Float, paint: Paint) {}
    override fun drawDoubleRoundRect(outer: RectF, outerRx: Float, outerRy: Float, inner: RectF, innerRx: Float, innerRy: Float, paint: Paint) {}
    override fun drawPath(path: Path, paint: Paint) {}
    override fun drawCircle(cx: Float, cy: Float, radius: Float, paint: Paint) {}
    override fun drawOval(oval: RectF, paint: Paint) {}
    override fun drawOval(left: Float, top: Float, right: Float, bottom: Float, paint: Paint) {}
    override fun drawArc(oval: RectF, startAngle: Float, sweepAngle: Float, useCenter: Boolean, paint: Paint) {}
    override fun drawLine(startX: Float, startY: Float, stopX: Float, stopY: Float, paint: Paint) {}
    override fun drawLines(pts: FloatArray, paint: Paint) {}
    override fun drawPoint(x: Float, y: Float, paint: Paint) {}
    override fun drawBitmap(bitmap: Bitmap, left: Float, top: Float, paint: Paint?) {}
    override fun drawBitmap(bitmap: Bitmap, src: Rect?, dst: RectF, paint: Paint?) {}
    override fun drawBitmap(bitmap: Bitmap, src: Rect?, dst: Rect, paint: Paint?) {}
    override fun drawBitmap(bitmap: Bitmap, matrix: Matrix, paint: Paint?) {}
    override fun drawText(text: String, x: Float, y: Float, paint: Paint) {}
    override fun drawText(text: CharSequence, start: Int, end: Int, x: Float, y: Float, paint: Paint) {}
    override fun drawPicture(picture: Recording) {}
    private companion object { val WHITE = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = -1 } }
}

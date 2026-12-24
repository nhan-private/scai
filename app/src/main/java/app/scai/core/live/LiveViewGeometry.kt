package app.scai.core.live

import kotlin.math.max
import kotlin.math.min

/** Axis-aligned rectangle in view pixels (platform-independent). */
data class Box(val left: Float, val top: Float, val right: Float, val bottom: Float) {
    val width: Float get() = right - left
    val height: Float get() = bottom - top
    val centerX: Float get() = (left + right) / 2
    val centerY: Float get() = (top + bottom) / 2
    fun contains(x: Float, y: Float) = x >= left && x <= right && y >= top && y <= bottom
    fun inset(fraction: Float): Box {
        val w = width * fraction; val h = height * fraction
        return Box(centerX - w / 2, centerY - h / 2, centerX + w / 2, centerY + h / 2)
    }
}

/** How the frame is laid out in the view: letterboxed or cropped to fill. */
enum class PreviewFit { FIT, FILL }

/**
 * User transform of the live view, applied in this order around the view centre:
 * rotate by [quarterTurns] × 90° clockwise, scale by [zoom] (mirrored horizontally if [mirror]),
 * then translate by ([panX], [panY]).
 */
data class ViewTransform(
    val zoom: Float = 1f,
    val panX: Float = 0f,
    val panY: Float = 0f,
    val quarterTurns: Int = 0,
    val mirror: Boolean = false,
)

/**
 * Live-view geometry as pure functions (unit-tested): where the frame is drawn, how far it can be
 * panned, and the exact inverse mapping from a touch to normalised camera-frame coordinates, which
 * is what tap-to-focus must send (independent of zoom, pan, rotation, mirroring and desqueeze).
 */
object LiveViewGeometry {
    const val MAX_ZOOM = 8f

    /** Displayed aspect ratio of a frame after anamorphic desqueeze and rotation. */
    fun displayAspect(sourceWidth: Int, sourceHeight: Int, anamorphic: Float, quarterTurns: Int): Float {
        val w = sourceWidth.coerceAtLeast(1) * anamorphic.coerceAtLeast(1f)
        val h = sourceHeight.coerceAtLeast(1).toFloat()
        return if (Math.floorMod(quarterTurns, 2) == 1) h / w else w / h
    }

    /** Rectangle (after rotation) the frame occupies in a [viewW]×[viewH] view, centred. */
    fun imageRect(viewW: Float, viewH: Float, aspect: Float, fit: PreviewFit): Box {
        val viewAspect = viewW / viewH
        val widthLimited = if (fit == PreviewFit.FIT) viewAspect <= aspect else viewAspect > aspect
        val w: Float; val h: Float
        if (widthLimited) { w = viewW; h = viewW / aspect } else { h = viewH; w = viewH * aspect }
        val l = (viewW - w) / 2; val t = (viewH - h) / 2
        return Box(l, t, l + w, t + h)
    }

    /** Destination rectangle for drawing the unrotated bitmap so that, once rotated, it fills [rect]. */
    fun drawRect(rect: Box, quarterTurns: Int): Box =
        if (Math.floorMod(quarterTurns, 2) == 1) Box(rect.centerX - rect.height / 2, rect.centerY - rect.width / 2,
            rect.centerX + rect.height / 2, rect.centerY + rect.width / 2) else rect

    /** Clamps pan so a magnified frame never leaves empty space inside the view; centred otherwise. */
    fun clampPan(zoom: Float, panX: Float, panY: Float, rect: Box, viewW: Float, viewH: Float): Pair<Float, Float> {
        val cx = viewW / 2; val cy = viewH / 2
        val sl = cx + (rect.left - cx) * zoom; val sr = cx + (rect.right - cx) * zoom
        val st = cy + (rect.top - cy) * zoom; val sb = cy + (rect.bottom - cy) * zoom
        fun axis(p: Float, lo: Float, hi: Float, size: Float): Float =
            if (hi - lo <= size) 0f else p.coerceIn(size - hi, -lo)
        return axis(panX, sl, sr, viewW) to axis(panY, st, sb, viewH)
    }

    /**
     * Maps a touch at ([x], [y]) in view pixels to normalised (0..1) coordinates of the camera
     * frame, inverting [t]. Returns null when the touch is outside the frame.
     */
    fun viewToFrame(x: Float, y: Float, rect: Box, t: ViewTransform, viewW: Float, viewH: Float): Pair<Float, Float>? {
        val cx = viewW / 2; val cy = viewH / 2
        // undo translation and scale (mirror is a negative horizontal scale)
        val sx = t.zoom * (if (t.mirror) -1f else 1f)
        var px = cx + (x - t.panX - cx) / sx
        var py = cy + (y - t.panY - cy) / t.zoom
        // undo rotation (clockwise quarter turns in y-down coordinates)
        repeat(Math.floorMod(t.quarterTurns, 4)) {
            val dx = px - cx; val dy = py - cy
            px = cx + dy; py = cy - dx
        }
        val d = drawRect(rect, t.quarterTurns)
        val u = (px - d.left) / d.width
        val v = (py - d.top) / d.height
        if (u < -EPS || u > 1 + EPS || v < -EPS || v > 1 + EPS) return null
        return u.coerceIn(0f, 1f) to v.coerceIn(0f, 1f)
    }

    /** Forward mapping (frame → view), the inverse of [viewToFrame]; used to place focus indicators. */
    fun frameToView(u: Float, v: Float, rect: Box, t: ViewTransform, viewW: Float, viewH: Float): Pair<Float, Float> {
        val cx = viewW / 2; val cy = viewH / 2
        val d = drawRect(rect, t.quarterTurns)
        var px = d.left + u * d.width
        var py = d.top + v * d.height
        repeat(Math.floorMod(t.quarterTurns, 4)) {
            val dx = px - cx; val dy = py - cy
            px = cx - dy; py = cy + dx
        }
        val sx = t.zoom * (if (t.mirror) -1f else 1f)
        return (cx + (px - cx) * sx + t.panX) to (cy + (py - cy) * t.zoom + t.panY)
    }

    /** Box of a normalised frame rectangle in view pixels (corners mapped, then bounded). */
    fun frameBoxToView(l: Float, tp: Float, r: Float, b: Float, rect: Box, t: ViewTransform, viewW: Float, viewH: Float): Box {
        val a = frameToView(l, tp, rect, t, viewW, viewH); val c = frameToView(r, b, rect, t, viewW, viewH)
        return Box(min(a.first, c.first), min(a.second, c.second), max(a.first, c.first), max(a.second, c.second))
    }

    private const val EPS = 1e-4f
}

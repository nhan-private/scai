package app.scai.core.live

import app.scai.settings.GridType
import app.scai.settings.MonitorSettings
import app.scai.settings.SafeAreaPreset

/** A line segment in view pixels. */
data class Segment(val x1: Float, val y1: Float, val x2: Float, val y2: Float)

/** Everything the composition overlay draws, computed without any graphics API (unit-tested). */
data class Guides(
    /** Area outside the selected aspect ratio, darkened. */
    val masks: List<Box> = emptyList(),
    /** Edges of the aspect-ratio frame. */
    val aspectEdges: List<Segment> = emptyList(),
    /** Grid and diagonal lines. */
    val lines: List<Segment> = emptyList(),
    /** Safe-area frames with their relative strength (outer = stronger). */
    val safeAreas: List<Pair<Box, Float>> = emptyList(),
    /** Centre cross arms. */
    val centerMark: List<Segment> = emptyList(),
    /** Region the guides refer to (frame, or the aspect-ratio area inside it). */
    val area: Box,
)

/**
 * Composition guides: rule of thirds, quarters, crosshair, diagonals, square and custom grids,
 * aspect-ratio masks and safe areas. Grids and safe areas follow the active aspect-ratio area,
 * which is the part of the frame that will be delivered.
 */
object GuideGeometry {

    fun compute(frame: Box, m: MonitorSettings, centerMarkSize: Float = 14f): Guides {
        if (!m.overlaysVisible) return Guides(area = frame)
        val masks = mutableListOf<Box>()
        val edges = mutableListOf<Segment>()
        var area = frame
        m.aspect.ratio?.let { ratio ->
            val cur = frame.width / frame.height
            if (ratio > cur + 1e-3f) {
                val h = frame.width / ratio; val bar = (frame.height - h) / 2
                masks += Box(frame.left, frame.top, frame.right, frame.top + bar)
                masks += Box(frame.left, frame.bottom - bar, frame.right, frame.bottom)
                area = Box(frame.left, frame.top + bar, frame.right, frame.bottom - bar)
                edges += Segment(frame.left, area.top, frame.right, area.top)
                edges += Segment(frame.left, area.bottom, frame.right, area.bottom)
            } else if (ratio < cur - 1e-3f) {
                val w = frame.height * ratio; val bar = (frame.width - w) / 2
                masks += Box(frame.left, frame.top, frame.left + bar, frame.bottom)
                masks += Box(frame.right - bar, frame.top, frame.right, frame.bottom)
                area = Box(frame.left + bar, frame.top, frame.right - bar, frame.bottom)
                edges += Segment(area.left, frame.top, area.left, frame.bottom)
                edges += Segment(area.right, frame.top, area.right, frame.bottom)
            }
        }

        val lines = mutableListOf<Segment>()
        if (m.grid) when (m.gridType) {
            GridType.Thirds, GridType.Off -> lines += grid(area, 3, 3)
            GridType.Quarters -> lines += grid(area, 4, 4)
            GridType.Custom -> lines += grid(area, m.gridCols.coerceIn(2, 12), m.gridRows.coerceIn(2, 12))
            GridType.Crosshair -> {
                lines += Segment(area.centerX, area.top, area.centerX, area.bottom)
                lines += Segment(area.left, area.centerY, area.right, area.centerY)
            }
            GridType.Square -> lines += squareGrid(area, m.gridRows.coerceIn(2, 12))
        }
        if (m.diagonals) {
            lines += Segment(area.left, area.top, area.right, area.bottom)
            lines += Segment(area.right, area.top, area.left, area.bottom)
        }

        val safe = if (!m.safeAreas) emptyList() else when (m.safeAreaPreset) {
            SafeAreaPreset.Classic -> listOf(area.inset(0.9f) to 0.55f, area.inset(0.8f) to 0.35f)
            SafeAreaPreset.Modern -> listOf(area.inset(0.93f) to 0.55f, area.inset(0.9f) to 0.35f)
        }

        val center = if (!m.centerMark) emptyList() else listOf(
            Segment(area.centerX - centerMarkSize, area.centerY, area.centerX + centerMarkSize, area.centerY),
            Segment(area.centerX, area.centerY - centerMarkSize, area.centerX, area.centerY + centerMarkSize),
        )
        return Guides(masks, edges, lines, safe, center, area)
    }

    /** [cols]×[rows] equal cells: (cols−1) vertical and (rows−1) horizontal lines. */
    fun grid(a: Box, cols: Int, rows: Int): List<Segment> =
        (1 until cols).map { i -> val x = a.left + a.width * i / cols; Segment(x, a.top, x, a.bottom) } +
            (1 until rows).map { i -> val y = a.top + a.height * i / rows; Segment(a.left, y, a.right, y) }

    /** Square cells: [rows] rows; as many whole columns as fit, centred horizontally. */
    fun squareGrid(a: Box, rows: Int): List<Segment> {
        val cell = a.height / rows
        val cols = (a.width / cell).toInt().coerceAtLeast(1)
        val used = cols * cell
        val left = a.left + (a.width - used) / 2
        val v = (0..cols).map { i -> val x = left + cell * i; Segment(x, a.top, x, a.bottom) }
            .filter { it.x1 > a.left + 0.5f && it.x1 < a.right - 0.5f }
        val h = (1 until rows).map { i -> val y = a.top + cell * i; Segment(a.left, y, a.right, y) }
        return v + h
    }
}

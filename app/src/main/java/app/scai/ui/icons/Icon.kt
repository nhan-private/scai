package app.scai.ui.icons

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.scai.ui.glass.ShadowLayers
import app.scai.ui.glass.SoftShadow
import app.scai.ui.glass.angledGradient
import app.scai.ui.theme.LocalScaiPalette
import app.scai.ui.theme.ScaiColors
import app.scai.ui.theme.ScaiPalette
import app.scai.ui.theme.Tokens
import app.scai.ui.theme.Tone
import app.scai.ui.theme.ToneColors

private const val GRID = 24f

private class Part(val path: Path, val stroke: Stroke?)

/** Paths are parsed on first use and kept: the set is small and icons are drawn on the main thread only. */
private val parsed = arrayOfNulls<List<Part>>(Glyph.entries.size)

private fun Glyph.shapes(): List<Part> = parsed[ordinal] ?: parts.map { p ->
    val width = if (p.startsWith("w")) p.substring(1, p.indexOf(':')).toFloat() else Tokens.stroke
    val data = if (p.startsWith("f:") || p.startsWith("w")) p.substring(p.indexOf(':') + 1) else p
    Part(
        PathParser().parsePathString(data).toPath(),
        if (p.startsWith("f:")) null else Stroke(width, cap = StrokeCap.Round, join = StrokeJoin.Round),
    )
}.also { parsed[ordinal] = it }

/** Draws a glyph in a [side] × [side] square at [topLeft]. The brush works in the glyph's own 24 × 24 space. */
fun DrawScope.drawGlyph(glyph: Glyph, brush: Brush, side: Float, topLeft: Offset = Offset.Zero, alpha: Float = 1f, bold: Boolean = false) {
    withTransform({ translate(topLeft.x, topLeft.y); scale(side / GRID, side / GRID, Offset.Zero) }) {
        for (p in glyph.shapes()) {
            val s = p.stroke
            if (s == null) drawPath(p.path, brush, alpha)
            else drawPath(p.path, brush, alpha, if (bold) Stroke(s.width + 0.35f, cap = s.cap, join = s.join) else s)
        }
    }
}

private fun symbolBrush(hi: Color, lo: Color) = Brush.linearGradient(listOf(hi, lo), Offset(12f, 3f), Offset(12f, 21f))

/** Line icon, for buttons and rows that already have a label. With a [tone] the stroke runs from light to deep. */
@Composable
fun ScaiIcon(glyph: Glyph, contentDescription: String?, modifier: Modifier = Modifier, tint: Color = ScaiColors.TextPrimary, tone: Tone? = null) {
    val colors = tone?.of(LocalScaiPalette.current.tones)
    val described = if (contentDescription == null) Modifier else Modifier.semantics { this.contentDescription = contentDescription; role = Role.Image }
    Box(modifier.then(described).size(24.dp).drawBehind {
        val side = size.minDimension
        val brush = if (colors != null) symbolBrush(colors.hi, colors.lo) else SolidColor(tint)
        drawGlyph(glyph, brush, side, Offset((size.width - side) / 2, (size.height - side) / 2), bold = side < 16.dp.toPx())
    })
}

enum class IconShape { Tile, Round, Vivid }

/**
 * SCAI's glass icon: ambient shadow, outer shell, frosted body, refraction, symbol with its own depth, and
 * specular highlight, all lit from the top left. Small sizes drop the refraction and the small highlight,
 * where they would only blur the symbol. Decorative: the surrounding control carries the label.
 */
@Composable
fun GlassIcon(
    glyph: Glyph,
    modifier: Modifier = Modifier,
    tone: Tone = Tone.Blue,
    size: Dp = 40.dp,
    shape: IconShape = IconShape.Tile,
    active: Boolean = false,
) = Box(modifier.size(size).glassIcon(glyph, LocalScaiPalette.current, tone, shape) { if (active) 1f else 0f })

/**
 * The drawing behind [GlassIcon], also used by icon buttons. [on] is read while drawing: 0 = resting, 1 = active
 * (the body takes the tone's colour and lights up from inside). [onPicture] puts dark glass under the body: clear glass
 * with a light symbol disappears on a bright sky.
 */
internal fun Modifier.glassIcon(glyph: Glyph, palette: ScaiPalette, tone: Tone, shape: IconShape, restTone: Tone = tone, onPicture: Boolean = false, on: () -> Float): Modifier = drawWithCache {
    val s = size.minDimension
    val k = s / 40f
    val dense = s / density
    val small = dense < Tokens.plainBelow
    val vivid = shape == IconShape.Vivid
    val a = on()
    val g = palette.glass
    val from = restTone.of(palette.tones); val to = tone.of(palette.tones)
    val t = if (a == 0f) from else ToneColors(lerp(from.hi, to.hi, a), lerp(from.lo, to.lo, a), lerp(from.tint, to.tint, a), lerp(from.glow, to.glow, a))
    val area = Rect(0f, 0f, s, s)
    val r = if (shape == IconShape.Round) s / 2 else s * Tokens.corner
    val outline = Path().apply { addRoundRect(RoundRect(area, CornerRadius(r))) }

    // 1 · ambient shadow
    val u = k / density
    val shadow = ShadowLayers(area, r, listOf(
        SoftShadow((12 * u).dp, (22 * u).dp, (-12 * u).dp, g.shadow3),
        SoftShadow((3 * u).dp, (8 * u).dp, (-2 * u).dp, g.shadow2),
        SoftShadow(u.dp, (1.5f * u).dp, 0.dp, g.shadow1),
    ), this)

    // 2 · outer shell: bright towards the light, a trace of warm and cool where light leaves the glass
    val rimWidth = maxOf(1f, 0.75f * k)
    val rim = if (vivid) angledGradient(155f, area.size, 0f to Color.White.copy(alpha = .85f), .40f to Color.White.copy(alpha = .12f), .62f to Color.White.copy(alpha = .05f), 1f to Color(0xA68CD7FF))
    else angledGradient(155f, area.size, 0f to g.rim, .38f to g.rimLow, .60f to g.edge, .84f to g.cool, 1f to g.warm)

    // 3 · frosted body
    val body = if (vivid) angledGradient(165f, area.size, 0f to Color(0xFF3793FC), .82f to Color(0xFF0056DA), 1f to Color(0xFF0056DA))
    else angledGradient(162f, area.size, 0f to g.bodyHi, .62f to g.bodyLo, 1f to g.bodyLo)
    val pool = if (vivid) Color(0x8C8CC8FF) else lerp(t.tint, t.glow, a)

    // 4 · refraction, 6 · specular highlight
    val caustic = if (vivid) Color.White.copy(alpha = .38f) else t.glow
    val floor = if (vivid) Color.White.copy(alpha = .18f) else t.tint
    val refraction = if (vivid) .8f else .62f + .38f * a
    val shine = if (small) .6f else .82f + .18f * a

    // 5 · symbol
    val side = s * if (glyph == Glyph.Logo) Tokens.logo else Tokens.symbol
    val corner = Offset((s - side) / 2, (s - side) / 2)
    val brush = if (vivid) symbolBrush(Color.White, Color(0xFFEAF3FF)) else symbolBrush(t.hi, t.lo)
    val depthBrush = SolidColor(if (vivid) Color(0xBF003CA0) else g.depth)
    val drop = k.coerceIn(.75f * density, 1.6f * density) * if (vivid) 1.2f else 1f
    val line = Stroke(rimWidth)
    val rimRadius = CornerRadius(r - rimWidth / 2)

    onDrawBehind {
        drawIntoCanvas { shadow.draw(it.nativeCanvas) }
        clipPath(outline) {
            if (onPicture) drawRect(palette.picture, alpha = Tokens.overPlain)
            if (!vivid) drawRect(t.tint)
            drawRect(body)
            glowEllipse(.72f, 1.05f, .90f, .70f, pool, reach = .7f)
            if (!small) {
                glowEllipse(.66f, .86f, .46f, .30f, caustic, refraction)
                glowEllipse(.50f, 1f, .70f, .40f, floor, refraction)
            }
        }
        drawRoundRect(rim, Offset(rimWidth / 2, rimWidth / 2), Size(s - rimWidth, s - rimWidth), rimRadius, style = line)
        if (side > 13 * density) drawGlyph(glyph, depthBrush, side, corner + Offset(0f, drop))
        drawGlyph(glyph, brush, side, corner)
        clipPath(outline) {
            if (!small) glowEllipse(.28f, .19f, .16f, .10f, g.spec, shine)
            glowEllipse(.32f, -.12f, 1.2f, .62f, g.spec, shine * .5f, reach = .58f)
        }
    }
}

/** Soft elliptical light; positions and radii are fractions of the tile. */
private fun DrawScope.glowEllipse(cx: Float, cy: Float, rx: Float, ry: Float, color: Color, alpha: Float = 1f, reach: Float = 1f) {
    val s = size.minDimension
    val center = Offset(cx * s, cy * s)
    withTransform({ scale(1f, ry / rx, center) }) {
        val radius = rx * s * reach
        drawCircle(Brush.radialGradient(listOf(color, color.copy(alpha = 0f)), center, radius), radius, center, alpha)
    }
}

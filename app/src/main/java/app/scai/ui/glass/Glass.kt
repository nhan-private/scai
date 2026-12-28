package app.scai.ui.glass

import android.graphics.Paint
import android.graphics.RectF
import android.os.Build
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.offset
import app.scai.ui.theme.LocalScaiPalette
import app.scai.ui.theme.LocalScaiUi
import app.scai.ui.theme.Motion
import app.scai.ui.theme.ScaiPalette
import app.scai.ui.theme.ScaiUi
import app.scai.ui.theme.Tokens
import app.scai.ui.theme.focusRing
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

// ------------------------------------------------------------------------------------------------ light and shadow

/** One soft shadow: offset down, blur and spread as in the design (CSS box-shadow values). */
@Immutable
class SoftShadow(val y: Dp, val blur: Dp, val spread: Dp, val color: Color)

/** Shadows around a rounded rectangle. The shape itself is cut out, so glass stays clear instead of turning grey. */
internal class ShadowLayers(rect: Rect, private val radius: Float, layers: List<SoftShadow>, density: Density) {
    private val outline = android.graphics.Path().apply {
        addRoundRect(RectF(rect.left, rect.top, rect.right, rect.bottom), radius, radius, android.graphics.Path.Direction.CW)
    }
    private val items = with(density) {
        layers.filter { it.color.alpha > 0f }.map { l ->
            val grow = l.spread.toPx().coerceAtLeast(-minOf(rect.width, rect.height) / 2 + 1f)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                // Only the shadow counts. The shape that casts it is as good as clear: in black it showed as dark dots along round edges.
                color = android.graphics.Color.argb(1, 0, 0, 0)
                // CSS blur = 2 sigma; Android's radius relates to sigma by r = (sigma - 0.5) / 0.57735.
                setShadowLayer(((l.blur.toPx() / 2 - 0.5f) / 0.57735f).coerceAtLeast(0.1f), 0f, l.y.toPx(), l.color.toArgb())
            }
            Triple(RectF(rect.left - grow, rect.top - grow, rect.right + grow, rect.bottom + grow), (radius + grow).coerceAtLeast(0f), paint)
        }
    }

    fun draw(canvas: android.graphics.Canvas) {
        if (items.isEmpty()) return
        canvas.save()
        canvas.clipOutPath(outline)
        for ((r, corner, paint) in items) canvas.drawRoundRect(r, corner, corner, paint)
        canvas.restore()
    }
}

/** Linear gradient at a CSS angle (0 = up, 90 = right) covering [size] corner to corner. */
internal fun angledGradient(degrees: Float, size: Size, vararg stops: Pair<Float, Color>): Brush {
    val rad = Math.toRadians(degrees.toDouble())
    val dir = Offset(sin(rad).toFloat(), -cos(rad).toFloat())
    val half = (abs(size.width * dir.x) + abs(size.height * dir.y)) / 2
    val c = Offset(size.width / 2, size.height / 2)
    return Brush.linearGradient(*stops, start = c - dir * half, end = c + dir * half)
}

// ------------------------------------------------------------------------------------------------ backdrop

/**
 * Backdrop for floating glass. Content drawn by [GlassBackdropHost]'s backdrop is recorded into a
 * [GraphicsLayer]; bars above it sample and blur only the region behind themselves (RenderEffect blur,
 * API 31+). The recorded layer is referenced, not copied, so live view updates flow through without
 * re-recording the glass.
 */
@Stable
class GlassBackdrop {
    var layer: GraphicsLayer? = null
    var origin by mutableStateOf(Offset.Zero)
    /** Mean luminance (0..1) of the backdrop, used to make glass denser over bright footage. */
    var luminance by mutableFloatStateOf(0.25f)
}

val LocalGlassBackdrop = staticCompositionLocalOf<GlassBackdrop?> { null }

@Composable
fun GlassBackdropHost(
    modifier: Modifier = Modifier,
    luminance: Float = 0.25f,
    backdrop: @Composable BoxScope.() -> Unit,
    content: @Composable BoxScope.() -> Unit,
) {
    val layer = rememberGraphicsLayer()
    val bd = remember { GlassBackdrop() }
    bd.layer = layer
    bd.luminance = luminance
    Box(modifier.onGloballyPositioned { bd.origin = it.positionInRoot() }) {
        Box(
            Modifier.matchParentSize().drawWithContent {
                layer.record { this@drawWithContent.drawContent() }
                drawLayer(layer)
            },
            content = backdrop,
        )
        CompositionLocalProvider(LocalGlassBackdrop provides bd) {
            Box(Modifier.matchParentSize(), content = content)
        }
    }
}

// ------------------------------------------------------------------------------------------------ surfaces

/**
 * What a surface is made of. Only [Bar] and [Overlay] float over moving content and blur it; everything that
 * scrolls with the page is clear glass over a still wallpaper, which costs one gradient instead of a blur pass.
 */
enum class GlassKind {
    /** Content card. */ Card,
    /** Smaller tile inside a grid: lighter shadow. */ Tile,
    /** Tab bar and other floating bars. */ Bar,
    /** Read-outs and strips over live view: always dark. */ Overlay,
    /** Panels with text and controls over live view: denser, so they read over any picture. */ Panel,
    /** Dialogs and pickers: opaque, so text never competes with what is behind. */ Sheet,
}

/** Body gradient from top to bottom, outline, light on the upper edge, and the shadow below. */
@Immutable
class SurfaceLook(val fill: List<Color>, val edge: Color, val light: Color, val shadow: SoftShadow? = null) {
    companion object {
        fun primary(p: ScaiPalette) = SurfaceLook(listOf(p.accentHi, p.accentLo), Color.White.copy(alpha = .05f), Color.White.copy(alpha = .38f), SoftShadow(12.dp, 24.dp, (-10).dp, Color(0x990062E6)))
        val danger = SurfaceLook(listOf(Color(0xFFE5342A), Color(0xFFB3261E)), Color.White.copy(alpha = .05f), Color.White.copy(alpha = .35f), SoftShadow(12.dp, 24.dp, (-10).dp, Color(0x80B3261E)))
        fun soft(p: ScaiPalette) = SurfaceLook(listOf(p.fillStrong, p.fillStrong), outline(p), topLight(p))
        /** The chosen tab. */
        fun lens(p: ScaiPalette, clearer: Float = 0f) = if (p.dark) SurfaceLook(listOf(Color.White.copy(alpha = .24f), Color.White.copy(alpha = .10f - .05f * clearer), Color.White.copy(alpha = .04f - .02f * clearer)), // bright above, quiet where the name stands
            Color.White.copy(alpha = .06f), Color.White.copy(alpha = .17f), SoftShadow(5.dp, 13.dp, (-5).dp, p.shade))
        else SurfaceLook(listOf(p.solid, p.solid), Color.White, Color.White, SoftShadow(5.dp, 13.dp, (-5).dp, p.shade))
        /** The chosen part of a segmented control: quieter, because it lies on a card and its letters must stand out. */
        fun chosen(p: ScaiPalette) = if (!p.dark) lens(p) else SurfaceLook(listOf(Color.White.copy(alpha = Tokens.lensTop), Color.White.copy(alpha = Tokens.lensLow)), Color.White.copy(alpha = .06f), Color.White.copy(alpha = .17f), SoftShadow(5.dp, 13.dp, (-5).dp, p.shade))
        val island = SurfaceLook(listOf(Color(0xFF0B0D14), Color(0xFF0B0D14)), Color.White.copy(alpha = .10f), Color.White.copy(alpha = .06f), SoftShadow(18.dp, 40.dp, (-14).dp, Color.Black.copy(alpha = .75f)))

        internal fun outline(p: ScaiPalette) = Color.White.copy(alpha = if (p.dark) .10f else .90f)
        internal fun topLight(p: ScaiPalette) = Color.White.copy(alpha = if (p.dark) .17f else .95f)
    }
}

/** How far the person wants the glass clearer than designed, 0..1. */
internal val ScaiUi.clearer: Float get() = if (reduceTransparency) 0f else (glassIntensity - 1).coerceIn(0f, 1f)

/** Letters in the tab bar: a white photo can lie behind it, and the clearer the glass, the stronger they have to be. */
internal fun tabInk(p: ScaiPalette, ui: ScaiUi, chosen: Boolean): Color = if (!chosen) lerp(p.ink2, p.ink, ui.clearer) else if (p.dark) lerp(p.accentLit, Color.White, ui.clearer) else p.accentLit

internal fun surfaceLook(kind: GlassKind, p: ScaiPalette, ui: ScaiUi, blurred: Boolean, luminance: Float): SurfaceLook {
    val clear = if (ui.reduceTransparency) 0f else ui.glassIntensity.coerceIn(0f, 1f)
    // The clearest glass that still carries letters over the brightest and the darkest picture (GlassTransparencyTest).
    fun open(designed: Float, clearest: Float) = designed + (clearest - designed) * ui.clearer
    val edge = SurfaceLook.outline(p)
    val light = SurfaceLook.topLight(p)
    fun glass(c: Color) = lerp(p.solid, c, clear).let { it.copy(alpha = it.alpha * open(1f, .4f)) }
    return when (kind) {
        GlassKind.Card -> SurfaceLook(listOf(glass(p.fillTop), glass(p.fill)), edge, light, SoftShadow(20.dp, 40.dp, (-18).dp, p.shade))
        GlassKind.Tile -> SurfaceLook(listOf(glass(p.fillTop), glass(p.fill)), edge, light, SoftShadow(14.dp, 28.dp, (-16).dp, p.shade))
        GlassKind.Bar -> {
            // Without a blur behind it the bar must hide the page on its own.
            val c = when { clear == 0f -> p.solid; !blurred -> p.bar.copy(alpha = 1f); else -> p.bar.copy(alpha = open((p.bar.alpha + (1 - clear) * .25f).coerceAtMost(1f), .62f)) }
            SurfaceLook(listOf(c, c), if (p.dark) Color.White.copy(alpha = .13f) else Color.White.copy(alpha = .95f), light,
                SoftShadow(18.dp, 36.dp, (-14).dp, if (p.dark) Color.Black.copy(alpha = .75f) else p.shade.copy(alpha = .34f)))
        }
        GlassKind.Overlay, GlassKind.Panel -> {
            val panel = kind == GlassKind.Panel
            val designed = if (panel) Tokens.overPanel else Tokens.overStrip
            val base = when {
                clear == 0f -> .97f
                !blurred -> if (panel) open(Tokens.overPanelPlain, .84f) else open(Tokens.overPlain, .7f)
                else -> open(designed + (1 - clear) * (.95f - designed), if (panel) .64f else .54f)
            } + (luminance - .3f).coerceAtLeast(0f) * .35f
            val c = (if (panel) Color(0xFF10172C) else p.picture).copy(alpha = base.coerceAtMost(.97f))
            SurfaceLook(listOf(c, c), Color.White.copy(alpha = .13f), Color.White.copy(alpha = .14f), SoftShadow(10.dp, 24.dp, (-10).dp, Color.Black.copy(alpha = .55f)))
        }
        GlassKind.Sheet -> SurfaceLook(listOf(p.solid, p.solid), edge, light, SoftShadow(30.dp, 60.dp, (-20).dp, Color.Black.copy(alpha = if (p.dark) .8f else .35f)))
    }
}

/**
 * Glass surface: soft shadow, body, bright top edge. [blur] samples what is behind it; each blurring surface over
 * live view costs a GPU blur pass per frame, so only large bars and panels ask for it. Glass that floats keeps taps on
 * its empty parts: the page or the live picture behind must not react to them.
 */
@Composable
fun GlassSurface(
    modifier: Modifier = Modifier,
    radius: Dp = Tokens.radiusCard.dp,
    kind: GlassKind = GlassKind.Card,
    blur: Boolean = kind == GlassKind.Bar || kind == GlassKind.Overlay || kind == GlassKind.Panel,
    shadow: Boolean = true,
    /** Lies beside or over a live picture and changes rarely ([still]). Has no effect while it blurs what is behind it. */
    still: Boolean = false,
    content: @Composable BoxScope.() -> Unit,
) {
    val ui = LocalScaiUi.current
    val palette = LocalScaiPalette.current
    val bd = LocalGlassBackdrop.current
    val blurred = blur && Build.VERSION.SDK_INT >= 31 && bd?.layer != null && !ui.reduceTransparency && ui.glassIntensity > 0.05f
    val look = remember(kind, palette, ui, blurred, bd?.luminance) { surfaceLook(kind, palette, ui, blurred, bd?.luminance ?: .2f) }
    val sample = if (blurred) Modifier.sampleBackdrop(bd!!, (22 - 8 * ui.clearer).dp) else Modifier
    val keepTaps = if (kind == GlassKind.Card || kind == GlassKind.Tile) Modifier else Modifier.pointerInput(Unit) { detectTapGestures { } }
    Box(
        modifier.still(still && !blurred).softShadow(radius, if (shadow) look.shadow else null).clip(RoundedCornerShape(radius)).then(sample).face(radius, look).then(keepTaps),
        content = content,
    )
}

/**
 * For glass and buttons that stand still beside a live picture: drawn once, then kept as a picture of their own. With every camera
 * frame Android draws the whole window again (Compose does not tell it which part has changed), and without this it went over each
 * shadow, edge and letter of the page every time. [room] holds the shadows around, which would end at the edge otherwise.
 */
fun Modifier.still(on: Boolean = true, room: Dp = 40.dp): Modifier = if (!on) this else layout { part, c ->
    val r = room.roundToPx(); val p = part.measure(c.offset(2 * r, 2 * r))
    layout((p.width - 2 * r).coerceAtLeast(0), (p.height - 2 * r).coerceAtLeast(0)) { p.place(-r, -r) }
}.graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.padding(room)

/** Paints [look] behind the content without clipping it: buttons, selection pills, thumbs. */
fun Modifier.surface(radius: Dp, look: SurfaceLook): Modifier = softShadow(radius, look.shadow).face(radius, look)

fun Modifier.softShadow(radius: Dp, shadow: SoftShadow?): Modifier = if (shadow == null) this else drawWithCache {
    val s = ShadowLayers(Rect(Offset.Zero, size), radius.toPx().coerceAtMost(size.minDimension / 2), listOf(shadow), this)
    onDrawBehind { drawIntoCanvas { s.draw(it.nativeCanvas) } }
}

private fun Modifier.face(radius: Dp, look: SurfaceLook): Modifier = drawWithCache {
    val r = radius.toPx().coerceAtMost(size.minDimension / 2)
    val w = 1.dp.toPx()
    val fill = Brush.verticalGradient(look.fill)
    // The upper edge catches the light; the rest of the outline stays faint.
    val edge = Brush.verticalGradient(0f to look.light.copy(alpha = (look.light.alpha + look.edge.alpha).coerceAtMost(1f)), (r / size.height).coerceIn(.05f, .5f) to look.edge, 1f to look.edge)
    onDrawBehind {
        drawRoundRect(fill, cornerRadius = CornerRadius(r))
        drawRoundRect(edge, Offset(w / 2, w / 2), Size(size.width - w, size.height - w), CornerRadius(r - w / 2), style = Stroke(w))
    }
}

@Composable
private fun Modifier.sampleBackdrop(bd: GlassBackdrop, blur: Dp): Modifier {
    val layer = rememberGraphicsLayer()
    var pos by remember { mutableStateOf(Offset.Zero) }
    val px = with(LocalDensity.current) { blur.toPx() }
    // One effect object per radius, not one per draw.
    val effect = remember(px) { BlurEffect(px, px, TileMode.Clamp) }
    return onGloballyPositioned { pos = it.positionInRoot() }.drawBehind {
        val src = bd.layer ?: return@drawBehind
        if (size.width <= 0 || size.height <= 0) return@drawBehind
        layer.renderEffect = effect
        val offset = pos - bd.origin
        layer.record(size = IntSize(size.width.toInt(), size.height.toInt())) { translate(-offset.x, -offset.y) { drawLayer(src) } }
        drawLayer(layer)
    }
}

/** Surface sunk into a card: input fields, segment tracks, quiet chips. */
fun Modifier.well(radius: Dp, on: Boolean = false): Modifier = composed {
    val p = LocalScaiPalette.current
    val fill = if (on) p.accentSoft else p.well
    val edge = when {
        on -> if (p.dark) Color(0x8C5AAEFF) else Color(0x590062E6)
        p.dark -> Color.White.copy(alpha = .07f)
        else -> Color(0xFF0B1220).copy(alpha = .06f)
    }
    drawBehind {
        val r = radius.toPx().coerceAtMost(size.minDimension / 2); val w = 1.dp.toPx()
        drawRoundRect(fill, cornerRadius = CornerRadius(r))
        drawRoundRect(edge, Offset(w / 2, w / 2), Size(size.width - w, size.height - w), CornerRadius(r - w / 2), style = Stroke(w))
    }
}

// ------------------------------------------------------------------------------------------------ touch, pointer and keyboard

/**
 * Feedback shared by every control: shrinks at once when pressed and springs back, lifts under a mouse pointer,
 * and shows the focus ring when reached with a keyboard or D-pad. Reduced motion keeps the ring and dims instead.
 */
fun Modifier.touchFeedback(source: InteractionSource, pressed: Float = Tokens.pressButton, radius: Dp = Tokens.radiusPill.dp): Modifier = composed {
    val reduce = LocalScaiUi.current.reduceMotion
    val isPressed by source.collectIsPressedAsState()
    val isHovered by source.collectIsHoveredAsState()
    val target = if (reduce) 1f else if (isPressed) pressed else if (isHovered) 1.03f else 1f
    val scale by animateFloatAsState(target, if (isPressed) Motion.press() else Motion.bouncy(), label = "press")
    val dim by animateFloatAsState(if (reduce && isPressed) .72f else 1f, Motion.fade(), label = "dim")
    graphicsLayer { scaleX = scale; scaleY = scale; alpha = dim }.focusMark(source, radius)
}

/** Draws the focus ring over a control while it is reached with a keyboard or D-pad. */
fun Modifier.focusMark(source: InteractionSource, radius: Dp = Tokens.radiusPill.dp): Modifier = composed {
    val p = LocalScaiPalette.current
    val focused by source.collectIsFocusedAsState()
    val strength by animateFloatAsState(if (focused) 1f else 0f, Motion.fade(), label = "focus")
    drawWithContent { drawContent(); focusRing(p, radius.toPx(), strength) }
}

// ------------------------------------------------------------------------------------------------ wallpaper

/** The page background: a still gradient with three soft lights. Nothing in it moves. */
fun Modifier.wallpaper(p: ScaiPalette): Modifier = drawWithCache {
    val w = size.width; val h = size.height
    val base = angledGradient(165f, size, 0f to p.bgTop, .46f to p.bgMid, 1f to p.bgEnd)
    fun light(c: Color, x: Float, y: Float, r: Float) = Brush.radialGradient(listOf(c, c.copy(alpha = 0f)), Offset(w * x, h * y), r)
    val reach = maxOf(w, h)
    val blue = light(p.glowBlue, .27f, .15f, reach * .32f)
    val cyan = light(p.glowCyan, .90f, .47f, reach * .26f)
    val warm = light(p.glowWarm, .25f, .87f, reach * .27f)
    onDrawBehind { drawRect(base); drawRect(blue); drawRect(cyan); drawRect(warm) }
}

@Composable
fun Wallpaper(modifier: Modifier = Modifier) = Box(modifier.fillMaxSize().wallpaper(LocalScaiPalette.current))

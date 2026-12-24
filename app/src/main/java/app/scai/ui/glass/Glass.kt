package app.scai.ui.glass

import android.os.Build
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.scale
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import app.scai.ui.theme.LocalScaiUi
import app.scai.ui.theme.Motion
import app.scai.ui.theme.ScaiColors

/**
 * Backdrop for the Liquid Glass material. Content drawn by [GlassBackdropHost]'s backdrop is
 * recorded into a [GraphicsLayer]; glass surfaces above it sample and blur only the region
 * behind themselves (RenderEffect blur, API 31+). The recorded layer is referenced, not copied,
 * so live view updates flow through without re-recording the glass.
 */
@Stable
class GlassBackdrop {
    var layer: GraphicsLayer? = null
    var origin by mutableStateOf(Offset.Zero)
    /** Mean luminance (0..1) of the backdrop, used to adapt glass tint over bright footage. */
    var luminance by mutableStateOf(0.25f)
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

/** Glass emphasis levels. */
enum class GlassTone { Clear, Regular, Thick, Tinted }

/**
 * The Liquid Glass surface: sampled backdrop blur + adaptive tint + specular highlight + rim light
 * + soft shadow. Falls back to an opaque-enough material when transparency is reduced or the
 * platform lacks RenderEffect (Android 10–11).
 */
@Composable
fun GlassSurface(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(26.dp),
    tone: GlassTone = GlassTone.Regular,
    tint: Color? = null,
    blur: Dp = 22.dp,
    elevation: Dp = 18.dp,
    /**
     * Whether this surface blurs what is behind it. Each blurring surface over live view costs a
     * GPU blur pass per frame, so small controls (icon buttons) pass false and use a denser tint.
     */
    sampleBackdrop: Boolean = true,
    content: @Composable BoxScope.() -> Unit,
) {
    val ui = LocalScaiUi.current
    val bd = LocalGlassBackdrop.current
    val blurLayer = rememberGraphicsLayer()
    var pos by remember { mutableStateOf(Offset.Zero) }
    val canBlur = sampleBackdrop && Build.VERSION.SDK_INT >= 31 && bd?.layer != null && !ui.reduceTransparency && ui.glassIntensity > 0.05f
    val blurRadiusPx = with(androidx.compose.ui.platform.LocalDensity.current) { blur.toPx() } * ui.glassIntensity.coerceIn(0.3f, 1f)
    // One effect object per radius, not one per draw.
    val blurEffect = remember(blurRadiusPx) { BlurEffect(blurRadiusPx, blurRadiusPx, TileMode.Clamp) }
    // Adaptive transparency: darker glass over bright footage so white text stays readable.
    val lum = bd?.luminance ?: 0.2f
    val baseAlpha = when (tone) {
        GlassTone.Clear -> 0.18f; GlassTone.Regular -> 0.34f; GlassTone.Thick -> 0.52f; GlassTone.Tinted -> 0.42f
    } + (lum - 0.3f).coerceAtLeast(0f) * 0.45f
    val fillAlpha = when {
        ui.reduceTransparency -> 0.94f
        !canBlur -> (baseAlpha + 0.32f).coerceAtMost(0.9f)
        else -> (baseAlpha + (1f - ui.glassIntensity) * 0.4f).coerceIn(0.1f, 0.95f)
    }
    val fill = (tint ?: Color(0xFF16161B)).copy(alpha = fillAlpha)
    Box(
        modifier
            .onGloballyPositioned { pos = it.positionInRoot() }
            .graphicsLayer {
                this.shape = shape
                clip = true
                shadowElevation = if (ui.reduceTransparency) elevation.toPx() * 0.5f else elevation.toPx()
                ambientShadowColor = Color.Black
                spotShadowColor = Color.Black
            }
            .drawBehind {
                val src = bd?.layer
                if (canBlur && src != null && size.width > 0 && size.height > 0) {
                    blurLayer.renderEffect = blurEffect
                    val offset = pos - bd.origin
                    blurLayer.record(size = IntSize(size.width.toInt(), size.height.toInt())) {
                        translate(-offset.x, -offset.y) { drawLayer(src) }
                    }
                    drawLayer(blurLayer)
                }
                drawRect(fill)
                // Specular highlight: light from the top-left, fading through the body.
                drawRect(Brush.linearGradient(
                    0f to Color.White.copy(alpha = if (ui.reduceTransparency) 0.05f else 0.16f),
                    0.45f to Color.White.copy(alpha = 0.02f),
                    1f to Color.Transparent,
                    start = Offset.Zero, end = Offset(size.width * 0.6f, size.height),
                ))
                // Inner glow along the bottom edge suggests thickness.
                drawRect(Brush.verticalGradient(
                    0.75f to Color.Transparent, 1f to Color.White.copy(alpha = 0.05f),
                ))
            }
            .border(
                width = 0.8.dp,
                brush = Brush.linearGradient(
                    listOf(Color.White.copy(alpha = 0.42f), Color.White.copy(alpha = 0.06f), Color.White.copy(alpha = 0.16f)),
                ),
                shape = shape,
            ),
        content = content,
    )
}

/** Spring "press" feedback shared by glass controls. */
@Composable
fun Modifier.pressScale(source: MutableInteractionSource, pressed: Float = 0.94f): Modifier {
    val isPressed by source.collectIsPressedAsState()
    val s by animateFloatAsState(if (isPressed) pressed else 1f, Motion.bouncy(), label = "press")
    return this.scale(s)
}

/** Ambient backdrop for non-monitor screens: deep black with soft, slow colour fields. */
@Composable
fun AmbientBackground(modifier: Modifier = Modifier, accent: Color = Color(0xFF4A4A57)) {
    val a by animateColorAsState(accent.copy(alpha = 0.22f), Motion.gentle(), label = "ambient")
    Box(
        modifier
            .fillMaxSize()
            .background(ScaiColors.Black)
            .drawBehind {
                drawRect(Brush.radialGradient(listOf(a, Color.Transparent), center = Offset(size.width * 0.1f, size.height * 0.05f), radius = size.maxDimension * 0.7f))
                drawRect(Brush.radialGradient(listOf(Color(0x332A3B8F), Color.Transparent), center = Offset(size.width * 0.95f, size.height * 0.55f), radius = size.maxDimension * 0.6f))
                drawRect(Brush.radialGradient(listOf(Color(0x22FFFFFF), Color.Transparent), center = Offset(size.width * 0.5f, size.height * 1.05f), radius = size.maxDimension * 0.5f))
            },
    )
}

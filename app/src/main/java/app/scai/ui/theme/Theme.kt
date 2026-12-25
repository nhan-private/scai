@file:OptIn(ExperimentalTextApi::class)

package app.scai.ui.theme

import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.TweenSpec
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.IndicationNodeFactory
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.interaction.FocusInteraction
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.node.DelegatableNode
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import app.scai.R
import kotlinx.coroutines.launch

@Immutable
data class ScaiUi(
    val reduceMotion: Boolean = false,
    val reduceTransparency: Boolean = false,
    val glassIntensity: Float = 1f,
    val haptics: Boolean = true,
)

val LocalScaiUi = staticCompositionLocalOf { ScaiUi() }

/**
 * Motion: springs and short curves from the design (docs/design/MOTION.md). Everything collapses to a snap
 * when the user prefers reduced motion; only fades remain.
 */
object Motion {
    /**
     * Effective "reduce motion" (in-app option or the system's Remove animations), published by
     * [ScaiTheme] so specs created outside composition (transition lambdas, [plain]) respect it too.
     */
    @Volatile var reduced: Boolean = false
        internal set

    @Composable
    fun <T> spring(stiffness: Float = Tokens.springPanel.stiffness, damping: Float = Tokens.springPanel.damping): FiniteAnimationSpec<T> =
        if (LocalScaiUi.current.reduceMotion) snap() else androidx.compose.animation.core.spring(damping, stiffness)

    /** Released control: overshoots once and settles. */
    @Composable
    fun <T> bouncy(): FiniteAnimationSpec<T> = spring(Tokens.springRelease.stiffness, Tokens.springRelease.damping)

    /** Selection pill travelling between tabs and segments. */
    @Composable
    fun <T> lens(): FiniteAnimationSpec<T> = spring(Tokens.springLens.stiffness, Tokens.springLens.damping)

    @Composable
    fun <T> gentle(): FiniteAnimationSpec<T> = spring(Spring.StiffnessLow, 0.9f)

    fun <T> plain(): FiniteAnimationSpec<T> =
        if (reduced) snap() else androidx.compose.animation.core.spring(Tokens.springPanel.damping, Tokens.springPanel.stiffness)

    fun <T> value(): FiniteAnimationSpec<T> =
        if (reduced) snap() else androidx.compose.animation.core.spring(Tokens.springValue.damping, Tokens.springValue.stiffness)

    /** Fades keep running with reduced motion: they carry meaning without moving anything. */
    fun <T> fade(): TweenSpec<T> = Tokens.tweenCalm.spec()
    fun <T> press(): FiniteAnimationSpec<T> = if (reduced) snap() else Tokens.tweenPress.spec()
    fun <T> settle(): FiniteAnimationSpec<T> = if (reduced) snap() else Tokens.tweenSettle.spec()
    fun <T> rise(delay: Int = 0): FiniteAnimationSpec<T> = if (reduced) snap() else Tokens.tweenRise.spec(delay)
    fun <T> theme(): TweenSpec<T> = if (reduced) Tokens.tweenCalm.spec() else Tokens.tweenTheme.spec()

    private fun <T> TweenSpecToken.spec(delay: Int = 0): TweenSpec<T> = tween(millis, delay, CubicBezierEasing(x1, y1, x2, y2))
}

/** Inter (OFL-1.1, res/raw/inter_license.txt), subset with full Vietnamese; one variable file for every weight. */
private fun inter(opticalSize: Float) = FontFamily(listOf(400, 500, 600, 700).map { w ->
    Font(R.font.inter, FontWeight(w), variationSettings = FontVariation.Settings(FontVariation.weight(w), FontVariation.Setting("opsz", opticalSize)))
})

object ScaiType {
    private val text = inter(14f)
    private val large = inter(28f)

    private fun style(t: TypeToken, family: FontFamily = text, figures: Boolean = false) = TextStyle(
        fontFamily = family, fontWeight = FontWeight(t.weight), fontSize = t.size.sp, lineHeight = t.line.sp, letterSpacing = t.tracking.em,
        fontFeatureSettings = if (figures) "tnum" else null,
        platformStyle = PlatformTextStyle(includeFontPadding = false),
        lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None),
    )

    val hero = style(Tokens.typeHero, large)
    val display = style(Tokens.typeDisplay, large)
    val title = style(Tokens.typeTitle, large)
    val headline = style(Tokens.typeHeadline)
    val body = style(Tokens.typeBody)
    val caption = style(Tokens.typeCaption)
    val label = style(Tokens.typeLabel)
    /** Camera values: figures of equal width, so a changing value does not shift its neighbours. */
    val value = style(Tokens.typeValue, figures = true)
    val mono = style(Tokens.typeMono, figures = true)
    /** Log lines and technical dumps only. */
    val code = mono.copy(fontFamily = FontFamily.Monospace)
}

@Composable
fun ScaiTheme(ui: ScaiUi, dark: Boolean = true, content: @Composable () -> Unit) {
    val context = LocalContext.current
    // Respect the system "Remove animations" accessibility setting as well as the in-app option.
    val systemReduced = remember {
        runCatching { Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f }.getOrDefault(false)
    }
    val effective = ui.copy(reduceMotion = ui.reduceMotion || systemReduced)
    SideEffect { Motion.reduced = effective.reduceMotion }
    CompositionLocalProvider(LocalScaiUi provides effective) { Appearance(if (dark) DarkPalette else LightPalette, content) }
}

/** Applies one palette to everything inside. Live View uses it to stay dark in the light appearance. */
@Composable
fun Appearance(palette: ScaiPalette, content: @Composable () -> Unit) {
    val scheme = remember(palette) {
        val base = if (palette.dark) darkColorScheme() else lightColorScheme()
        base.copy(
            primary = palette.accent, onPrimary = if (palette.dark) palette.bgTop else palette.onAccent,
            secondary = palette.accent, tertiary = palette.info,
            background = palette.bgMid, onBackground = palette.ink, surface = palette.solid, onSurface = palette.ink,
            surfaceVariant = palette.solid, onSurfaceVariant = palette.ink2, error = palette.bad, outline = palette.hair,
        )
    }
    CompositionLocalProvider(LocalScaiPalette provides palette) {
        MaterialTheme(colorScheme = scheme) {
            CompositionLocalProvider(LocalTextStyle provides ScaiType.body, LocalIndication provides remember(palette) { SoftHighlight(palette) }, content = content)
        }
    }
}

/** Feedback of rows and plain clickable areas: a soft tint under the finger, the focus ring under a keyboard. */
private data class SoftHighlight(val palette: ScaiPalette) : IndicationNodeFactory {
    override fun create(interactionSource: InteractionSource): DelegatableNode = Node(interactionSource, palette)

    private class Node(private val source: InteractionSource, private val palette: ScaiPalette) : Modifier.Node(), DrawModifierNode {
        private val tint = Animatable(0f)
        private val ring = Animatable(0f)

        override fun onAttach() {
            coroutineScope.launch {
                var pressed = 0; var focused = false
                source.interactions.collect { i ->
                    when (i) {
                        is PressInteraction.Press -> pressed++
                        is PressInteraction.Release, is PressInteraction.Cancel -> pressed--
                        is FocusInteraction.Focus -> focused = true
                        is FocusInteraction.Unfocus -> focused = false
                    }
                    val down = pressed > 0; val at = focused
                    launch { tint.animateTo(if (down) 1f else 0f, if (down) Tokens.tweenPress.let { tween(it.millis) } else tween(Tokens.tweenSettle.millis)) }
                    launch { ring.animateTo(if (at) 1f else 0f, Motion.fade()) }
                }
            }
        }

        override fun ContentDrawScope.draw() {
            if (tint.value > 0f) drawRect(palette.ink, alpha = .075f * tint.value)
            drawContent()
            focusRing(palette, if (size.minDimension <= 48.dp.toPx()) size.minDimension / 2 else 14.dp.toPx(), ring.value)
        }
    }
}

/**
 * Ring of the control that a keyboard or D-pad has reached: a line in the accent colour between two in the page colour, so it
 * stands out on glass, on a blue button and on a photo alike. It lies inside the edge, where neither a card nor a scrolling row
 * cuts it off; the glow around it shows where there is room.
 */
internal fun DrawScope.focusRing(p: ScaiPalette, radius: Float, strength: Float) {
    if (strength <= 0f) return
    val r = radius.coerceAtMost(size.minDimension / 2)
    fun line(from: Dp, width: Dp, color: Color, alpha: Float = 1f) {
        val d = from.toPx()
        drawRoundRect(color, Offset(d, d), Size(size.width - 2 * d, size.height - 2 * d), CornerRadius((r - d).coerceAtLeast(0f)), Stroke(width.toPx()), alpha = alpha * strength)
    }
    line((-4).dp, 8.dp, p.tones.blue.glow, .7f); line(3.dp, 5.dp, p.bgMid); line(3.dp, 2.5.dp, p.accent)
}

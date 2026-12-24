package app.scai.ui.theme

import android.provider.Settings
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.snap
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

object ScaiColors {
    val Black = Color(0xFF050506)
    val Charcoal = Color(0xFF111114)
    val Graphite = Color(0xFF1B1B20)
    val Slate = Color(0xFF26262D)
    val Line = Color(0x1FFFFFFF)
    val TextPrimary = Color(0xFFF5F5F7)
    val TextSecondary = Color(0xB3EBEBF5)
    val TextTertiary = Color(0x66EBEBF5)
    val Rec = Color(0xFFFF3B30)
    val RecDeep = Color(0xFFB3261E)
    val Accent = Color(0xFFFFD60A)      // focus / highlight amber
    val Good = Color(0xFF30D158)
    val Warn = Color(0xFFFF9F0A)
    val Info = Color(0xFF64D2FF)
    val Tally = Color(0xFFFF453A)
}

@Immutable
data class ScaiUi(
    val reduceMotion: Boolean = false,
    val reduceTransparency: Boolean = false,
    val glassIntensity: Float = 1f,
    val haptics: Boolean = true,
)

val LocalScaiUi = staticCompositionLocalOf { ScaiUi() }

/** Motion: physically based springs; collapse to snaps when the user prefers reduced motion. */
object Motion {
    /**
     * Effective "reduce motion" (in-app option or the system's Remove animations), published by
     * [ScaiTheme] so specs created outside composition (transition lambdas, [plain]) respect it too.
     */
    @Volatile var reduced: Boolean = false
        internal set

    @Composable
    fun <T> spring(stiffness: Float = Spring.StiffnessMediumLow, damping: Float = 0.78f): FiniteAnimationSpec<T> =
        if (LocalScaiUi.current.reduceMotion) snap() else androidx.compose.animation.core.spring(damping, stiffness)

    @Composable
    fun <T> bouncy(): FiniteAnimationSpec<T> = spring(Spring.StiffnessMedium, 0.62f)

    @Composable
    fun <T> gentle(): FiniteAnimationSpec<T> = spring(Spring.StiffnessLow, 0.9f)

    fun <T> plain(): FiniteAnimationSpec<T> = if (reduced) snap() else androidx.compose.animation.core.spring(0.85f, Spring.StiffnessMediumLow)
}

object ScaiType {
    val display = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold, fontSize = 30.sp, letterSpacing = (-0.6).sp)
    val title = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold, fontSize = 20.sp, letterSpacing = (-0.3).sp)
    val headline = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, letterSpacing = (-0.1).sp)
    val body = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Normal, fontSize = 15.sp)
    val caption = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.Medium, fontSize = 12.sp, letterSpacing = 0.1.sp)
    val label = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold, fontSize = 11.sp, letterSpacing = 0.8.sp)
    val mono = TextStyle(fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Medium, fontSize = 13.sp)
    val value = TextStyle(fontFamily = FontFamily.SansSerif, fontWeight = FontWeight.SemiBold, fontSize = 17.sp, letterSpacing = (-0.2).sp)
}

@Composable
fun ScaiTheme(ui: ScaiUi, content: @Composable () -> Unit) {
    val context = LocalContext.current
    // Respect the system "Remove animations" accessibility setting as well as the in-app option.
    val systemReduced = remember {
        runCatching { Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f }.getOrDefault(false)
    }
    val effective = ui.copy(reduceMotion = ui.reduceMotion || systemReduced)
    val scheme = darkColorScheme(
        primary = ScaiColors.TextPrimary, onPrimary = ScaiColors.Black,
        secondary = ScaiColors.Accent, tertiary = ScaiColors.Rec,
        background = ScaiColors.Black, surface = ScaiColors.Charcoal, onSurface = ScaiColors.TextPrimary,
        surfaceVariant = ScaiColors.Graphite, onSurfaceVariant = ScaiColors.TextSecondary,
        error = ScaiColors.Rec, outline = ScaiColors.Line,
    )
    SideEffect { Motion.reduced = effective.reduceMotion }
    CompositionLocalProvider(LocalScaiUi provides effective) {
        MaterialTheme(colorScheme = scheme, content = content)
    }
}

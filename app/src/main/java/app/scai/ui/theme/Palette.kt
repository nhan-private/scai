package app.scai.ui.theme

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.Color

/** All colours of one appearance. Values are generated from tools/design/tokens.mjs (see DesignTokens.kt). */
@Immutable
data class ScaiPalette(
    val dark: Boolean,
    val bgTop: Color, val bgMid: Color, val bgEnd: Color,
    val glowBlue: Color, val glowCyan: Color, val glowWarm: Color,
    /** Text: main, secondary and hint. All three reach 4.5:1 on every surface. */
    val ink: Color, val ink2: Color, val ink3: Color,
    /** Accent for text and icons; [accentHi] → [accentLo] is the gradient of filled buttons; [accentLit] is for the letters of what is chosen, on the lens or on [accentSoft]. */
    val accent: Color, val accentHi: Color, val accentLo: Color, val onAccent: Color, val accentLit: Color, val accentSoft: Color,
    val headA: Color, val headB: Color,
    val good: Color, val warn: Color, val bad: Color, val info: Color,
    val rec: Color, val recDeep: Color, val tally: Color,
    /** Glass cards: [fillTop] → [fill]; [fillStrong] for glass buttons; [well] is a surface sunk into a card. */
    val fill: Color, val fillTop: Color, val fillStrong: Color, val well: Color,
    /** Floating bars (blurred) and solid sheets; [picture] is the dark glass that lies on a picture. */
    val bar: Color, val solid: Color, val picture: Color,
    val rim: Color, val rimLow: Color, val hair: Color, val shade: Color, val scrim: Color,
    val glass: GlassMaterial,
    val tones: ToneSet,
)

/** Material of the glass icon tiles, one light from the top left. */
@Immutable
data class GlassMaterial(
    val bodyHi: Color, val bodyLo: Color, val rim: Color, val rimLow: Color, val edge: Color,
    val warm: Color, val cool: Color, val shadow1: Color, val shadow2: Color, val shadow3: Color,
    val spec: Color, val caustic: Float, val depth: Color,
)

/** Symbol gradient ([hi] → [lo]), body tint and inner glow of one icon tone. */
@Immutable
data class ToneColors(val hi: Color, val lo: Color, val tint: Color, val glow: Color)

@Immutable
data class ToneSet(
    val blue: ToneColors, val teal: ToneColors, val green: ToneColors, val orange: ToneColors,
    val red: ToneColors, val violet: ToneColors, val neutral: ToneColors,
)

/** Icon tones; the same meaning always gets the same tone (docs/design/ICONS.md). */
enum class Tone {
    Blue, Teal, Green, Orange, Red, Violet, Neutral;

    fun of(set: ToneSet): ToneColors = when (this) {
        Blue -> set.blue; Teal -> set.teal; Green -> set.green; Orange -> set.orange
        Red -> set.red; Violet -> set.violet; Neutral -> set.neutral
    }
}

internal class SpringSpecToken(val damping: Float, val stiffness: Float)
internal class TweenSpecToken(val millis: Int, val x1: Float, val y1: Float, val x2: Float, val y2: Float)
internal class TypeToken(val size: Float, val weight: Int, val line: Float, val tracking: Float)

val LocalScaiPalette = compositionLocalOf { DarkPalette }

/** Short names for the colours of the current appearance. Read them in composition, then use them in draw code. */
object ScaiColors {
    val palette: ScaiPalette @Composable @ReadOnlyComposable get() = LocalScaiPalette.current
    val TextPrimary: Color @Composable @ReadOnlyComposable get() = LocalScaiPalette.current.ink
    val TextSecondary: Color @Composable @ReadOnlyComposable get() = LocalScaiPalette.current.ink2
    val TextTertiary: Color @Composable @ReadOnlyComposable get() = LocalScaiPalette.current.ink3
    val Accent: Color @Composable @ReadOnlyComposable get() = LocalScaiPalette.current.accent
    val Good: Color @Composable @ReadOnlyComposable get() = LocalScaiPalette.current.good
    val Warn: Color @Composable @ReadOnlyComposable get() = LocalScaiPalette.current.warn
    val Bad: Color @Composable @ReadOnlyComposable get() = LocalScaiPalette.current.bad
    val Info: Color @Composable @ReadOnlyComposable get() = LocalScaiPalette.current.info
    val Line: Color @Composable @ReadOnlyComposable get() = LocalScaiPalette.current.hair
    val Well: Color @Composable @ReadOnlyComposable get() = LocalScaiPalette.current.well

    /** Recording red and tally: the same in both appearances, readable over any picture. */
    val Rec: Color get() = DarkPalette.rec
}

package app.scai.ui

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.luminance
import app.scai.ui.glass.GlassKind
import app.scai.ui.glass.SurfaceLook
import app.scai.ui.glass.clearer
import app.scai.ui.glass.surfaceLook
import app.scai.ui.glass.tabInk
import app.scai.ui.theme.DarkPalette
import app.scai.ui.theme.LightPalette
import app.scai.ui.theme.ScaiUi
import app.scai.ui.theme.Tokens
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.max
import kotlin.math.min

/** The slider "Glass transparency": 50 % is the design, less is milkier, more is clearer, and letters can be read at every step. */
class GlassTransparencyTest {
    private val floating = listOf(GlassKind.Bar, GlassKind.Overlay, GlassKind.Panel)
    private val behind = listOf(Color.White, Color.Black, Color(0xFF808080), Color(0xFFFFD54A), Color(0xFF9CC4E8), Color(0xFFB3261E))
    private fun contrast(a: Color, b: Color): Float { val x = a.luminance(); val y = b.luminance(); return (max(x, y) + .05f) / (min(x, y) + .05f) }

    @Test fun `letters are readable on every bar and panel, whatever lies behind`() {
        val low = ArrayList<String>(); var least = 99f
        for (p in listOf(DarkPalette, LightPalette)) for (step in 0..20) for (kind in floating) for (blurred in listOf(true, false)) for (b in behind) {
            val look = surfaceLook(kind, p, ScaiUi(glassIntensity = step / 10f), blurred, b.luminance()); val ink = if (kind == GlassKind.Bar) p.ink else Color.White
            for (f in look.fill) contrast(ink, f.compositeOver(b)).let { c -> least = min(least, c); if (c < 4.5f) low += "$kind ${if (p.dark) "dark" else "light"} at ${step * 5} % on $b, blurred=$blurred: $c" }
        }
        assertEquals("", low.joinToString("\n")); println("lowest contrast on the app's glass: $least")
    }

    /** The letters of the tab bar are small, and white frames lie behind it in the gallery: the chosen tab had 4.2 to 1 there. */
    @Test fun `the names in the tab bar are readable, whatever lies behind`() {
        val low = ArrayList<String>(); var least = 99f
        fun at(fill: List<Color>, h: Float): Color { val x = (h * (fill.size - 1)).coerceAtMost(fill.size - 1.001f); return lerp(fill[x.toInt()], fill[x.toInt() + 1], x - x.toInt()) }
        for (p in listOf(DarkPalette, LightPalette)) for (step in 0..20) for (blurred in listOf(true, false)) for (b in behind) {
            val ui = ScaiUi(glassIntensity = step / 10f); val bar = surfaceLook(GlassKind.Bar, p, ui, blurred, .2f).fill.last().compositeOver(b)
            // The name stands between 62 and 86 % of the height of the lens.
            for (h in listOf(.62f, .7f, .78f, .86f)) for ((chosen, ground) in listOf(false to bar, true to at(SurfaceLook.lens(p, ui.clearer).fill, h).compositeOver(bar)))
                contrast(tabInk(p, ui, chosen).compositeOver(ground), ground).let { c -> least = min(least, c); if (c < 4.5f) low += "${if (p.dark) "dark" else "light"} at ${step * 5} % on $b, chosen=$chosen, blurred=$blurred: $c" }
        }
        assertEquals("", low.joinToString("\n")); println("lowest contrast in the tab bar: $least")
    }

    @Test fun `the middle is the design, and every step to the right lets more through`() {
        for (p in listOf(DarkPalette, LightPalette)) {
            fun solid(kind: GlassKind, v: Float) = surfaceLook(kind, p, ScaiUi(glassIntensity = v), true, .2f).fill.last().alpha
            assertEquals(p.bar.alpha, solid(GlassKind.Bar, 1f), .005f); assertEquals(Tokens.overStrip, solid(GlassKind.Overlay, 1f), .005f); assertEquals(Tokens.overPanel, solid(GlassKind.Panel, 1f), .005f); assertEquals(p.fill.alpha, solid(GlassKind.Card, 1f), .005f)
            for (kind in floating + GlassKind.Card + GlassKind.Tile) for (i in 2..20) assertTrue("$kind at ${i * 5} %", solid(kind, i / 10f) < solid(kind, (i - 1) / 10f) + .0001f)
            for (kind in floating + GlassKind.Card) assertTrue("$kind", solid(kind, 2f) < solid(kind, 1f) * .9f)
        }
    }

    @Test fun `without transparency nothing is seen through`() {
        for (p in listOf(DarkPalette, LightPalette)) for (kind in GlassKind.entries) for (v in listOf(0f, 1f, 2f)) assertTrue("$kind", surfaceLook(kind, p, ScaiUi(reduceTransparency = true, glassIntensity = v), true, .2f).fill.all { it.alpha >= .96f })
    }
}

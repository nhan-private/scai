package app.scai.ui

import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.text.TextLayoutResult
import app.scai.MainActivity
import app.scai.ScaiApplication
import app.scai.core.camera.CameraSession
import app.scai.core.frames.Shade
import app.scai.settings.ThemeMode
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Every line of text on every page and in the panels, dark and light, measured on the picture a person sees: the letters stand out from what lies
 * behind them. In 0.8.0, before it was handed over, the modes on the Capture page were dark letters on dark glass in the light appearance.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xhdpi")
class TextContrastTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private val graph get() = (compose.activity.application as ScaiApplication).graph
    private val density get() = compose.activity.resources.displayMetrics.density
    private fun settle(ms: Long = 500) { Thread.sleep(ms); compose.waitForIdle(); compose.mainClock.advanceTimeBy(900); compose.waitForIdle() }

    private val problems = LinkedHashMap<String, String>()
    private var lines = 0

    /** Where a page is whole: not under the bars and not where it fades out. */
    private fun look(where: String, top: Float, bottom: Float) {
        val nodes = compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text), useUnmergedTree = true).fetchSemanticsNodes()
        val picture = ScreenPicture.take()
        for (n in nodes) {
            val text = n.config[SemanticsProperties.Text].joinToString(" ") { it.text }.trim()
            val b = n.boundsInWindow; val at = n.positionOnScreen; val ofTabBar = inTabBar(n)
            if (text.isEmpty() || b.width < n.size.width - 1 || b.height < n.size.height - 1 || !ofTabBar && (at.y < top || at.y + n.size.height > bottom || dimmed(n) || inFade(n))) continue
            val c = measure(picture, Rect(at.x, at.y, at.x + n.size.width, at.y + n.size.height)) ?: continue
            lines++
            if (c.first < if (large(n)) LEAST_LARGE else LEAST) problems.getOrPut("$where \"${text.take(50)}\"") { "%.2f : 1 (#%06X on #%06X, %.0f sp high)".format(java.util.Locale.ROOT, c.first, c.second and 0xFFFFFF, c.third and 0xFFFFFF, n.size.height / density) }
        }
    }

    private fun inTabBar(n: SemanticsNode) = generateSequence(n) { it.parent }.any { it.config.getOrNull(SemanticsProperties.Role) == Role.Tab && it.config.getOrNull(SemanticsProperties.ContentDescription)?.singleOrNull() in TABS }

    /** Large letters need less: from 24 px on a screen of 1 px per dp, or bold from 18.7 (WCAG 1.4.3). */
    private fun large(n: SemanticsNode): Boolean {
        val laid = ArrayList<TextLayoutResult>(); n.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(laid)
        val style = laid.firstOrNull()?.layoutInput?.style ?: return false; return style.fontSize.value >= 24f || style.fontSize.value >= 18.7f && (style.fontWeight?.weight ?: 400) >= 700
    }

    /** What cannot be used now is dimmed on purpose, and says so. */
    private fun dimmed(n: SemanticsNode) = generateSequence(n) { it.parent }.any { it.config.contains(SemanticsProperties.Disabled) || it.config.contains(SemanticsProperties.StateDescription) }

    /** The ends of a row that can be pushed sideways fade out. */
    private fun inFade(n: SemanticsNode): Boolean {
        val row = generateSequence(n.parent) { it.parent }.firstOrNull { it.config.contains(SemanticsProperties.HorizontalScrollAxisRange) } ?: return false
        val a = n.boundsInWindow; val r = row.boundsInWindow; return a.left < r.left + 20 * density || a.right > r.right - 20 * density
    }

    /** The colour that lies behind most of the text against the one that differs most from it. Null where there is no single ground, as on a photo. */
    private fun measure(p: Bitmap, r: Rect): Triple<Float, Int, Int>? {
        val x0 = r.left.toInt().coerceIn(0, p.width - 1); val y0 = r.top.toInt().coerceIn(0, p.height - 1); val w = r.width.toInt().coerceAtMost(p.width - x0); val h = r.height.toInt().coerceAtMost(p.height - y0)
        if (w < 4 || h < 4) return null
        val px = IntArray(w * h).also { p.getPixels(it, 0, w, x0, y0, w, h) }
        val kinds = px.groupBy { (it shr 19 and 31 shl 10) or (it shr 11 and 31 shl 5) or (it shr 3 and 31) }.values.sortedByDescending { it.size }
        val ground = kinds[0].let { it[it.size / 2] }
        val shades = kinds.map { val c = it[it.size / 2]; Triple(Shade.contrast(c, ground), c, it.size) }.sortedByDescending { it.first }
        if (shades.filter { it.first < 1.25f }.sumOf { it.third } < px.size / 3) return null
        // One bright dot is no letter: the ink has to be there several times.
        var seen = 0; return shades.first { seen += it.third; seen >= 6 }.let { Triple(it.first, it.second, ground) }
    }

    private fun down(): Boolean {
        val list = compose.onAllNodes(hasScrollAction() and SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange)).fetchSemanticsNodes().maxByOrNull { it.size.height } ?: return false
        val range = list.config[SemanticsProperties.VerticalScrollAxisRange]; val before = range.value()
        compose.runOnUiThread { list.config.getOrNull(SemanticsActions.ScrollBy)?.action?.invoke(0f, list.size.height * .4f) }; settle(300)
        return range.value() > before + 1
    }

    private fun page(where: String, scrolls: Boolean = true) {
        val h = compose.activity.window.decorView.height.toFloat()
        look(where, 0f, if (scrolls) h * .82f else h)
        if (scrolls) { var n = 0; while (n++ < 14 && down()) look(where, h * .16f, h * .82f) }
    }

    private fun press(text: String) { compose.onAllNodes(hasText(text)).onLast().also { runCatching { it.performScrollTo() } }.performClick(); settle() }
    private fun open(description: String) { compose.onAllNodes(hasContentDescription(description)).onLast().also { runCatching { it.performScrollTo() } }.performClick(); settle() }

    private fun check(theme: ThemeMode, camera: CameraSession?) {
        graph.settings.updateUi { it.copy(theme = theme) }; settle()
        if (camera != null) { compose.runOnIdle { graph.connection.attachForTest(camera) }; settle(1500) }
        val who = "$theme${if (camera == null) ", no camera" else ""}"
        compose.tab("Monitor").performClick(); settle(); page("$who Monitor", scrolls = false)
        compose.tab("Control").performClick(); settle(); page("$who Control")
        if (camera != null) for (part in listOf("Video", "All settings")) { compose.tab("Capture").performClick(); settle(); compose.tab("Control").performClick(); settle(); press(part); page("$who Control, $part") }
        compose.tab("Capture").performClick(); settle(); page("$who Capture")
        compose.tab("Library").performClick(); settle(); for (part in listOf("Phone", "Camera", "Transfers", "Frames")) { press(part); settle(if (part == "Frames") 2500 else 300); page("$who Library, $part") }
        compose.tab("Connect").performClick(); settle(); for (part in listOf("USB-C", "Wi-Fi", "Bluetooth", "Details")) { press(part); page("$who Connect, $part"); compose.tab("Settings").performClick(); settle(300); compose.tab("Connect").performClick(); settle(300) }
        compose.tab("Settings").performClick(); settle(); page("$who Settings")
        println("$who: $lines lines of text looked at"); assertTrue(problems.entries.joinToString("\n", "hard to read:\n") { "${it.value}  ${it.key}" }, problems.isEmpty())
    }

    @Test fun darkWithACamera() = check(ThemeMode.DARK, ScriptedCamera.withoutDial("ILME-FX30", "expo.M"))
    @Test fun lightWithACamera() = check(ThemeMode.LIGHT, ScriptedCamera.withoutDial("ILME-FX30", "expo.M"))
    @Test fun darkWithoutACamera() = check(ThemeMode.DARK, null)
    @Test fun lightWithoutACamera() = check(ThemeMode.LIGHT, null)

    /** 4.5 and 3 to 1 as in WCAG, less what the smooth edges of thin letters take away. */
    private companion object { const val LEAST = 4.4f; const val LEAST_LARGE = 2.95f; val TABS = setOf("Monitor", "Control", "Capture", "Library", "Connect", "Settings") }
}

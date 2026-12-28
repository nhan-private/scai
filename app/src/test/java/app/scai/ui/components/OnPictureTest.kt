package app.scai.ui.components

import android.graphics.BitmapFactory
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import app.scai.ui.icons.Glyph
import app.scai.ui.theme.ScaiTheme
import app.scai.ui.theme.ScaiUi
import app.scai.ui.theme.Tone
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.pow

/**
 * Buttons that lie on a picture must show on a white sky as well: symbol against body at least 3 : 1 (WCAG 1.4.11), switched
 * off and on. Clear glass reached 1.3 : 1 there, found in a picture from the emulator with the simulated camera connected.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class OnPictureTest {
    @get:Rule val compose = createComposeRule()

    private fun light(c: Int): Double {
        fun part(v: Int) = (v / 255.0).let { if (it <= .04045) it / 12.92 else ((it + .055) / 1.055).pow(2.4) }
        return .2126 * part(c shr 16 and 255) + .7152 * part(c shr 8 and 255) + .0722 * part(c and 255)
    }

    @Test fun roundButtonsShowOnAWhiteSky() {
        val tones = listOf(Tone.Blue, Tone.Red, Tone.Violet, Tone.Green)
        compose.setContent {
            ScaiTheme(ScaiUi(), dark = true) {
                Row(Modifier.testTag("sky").background(Color.White).padding(10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    GlassIconButton(Glyph.Pause, "off", {}, size = 40.dp, active = false, onPicture = true)
                    for (tone in tones) GlassIconButton(Glyph.Pause, "on", {}, size = 40.dp, active = true, tone = tone, onPicture = true)
                    Box(Modifier) { GlassIconButton(Glyph.Pause, "clear glass, for comparison", {}, size = 40.dp, active = false) }
                }
            }
        }
        val file = "build/screenshots/on_picture.png"
        compose.onNodeWithTag("sky").captureRoboImage(file)
        val picture = BitmapFactory.decodeFile(file); val dp = 3
        val ratios = (0..tones.size + 1).map { i ->
            // The middle of the button: the two bars of the symbol and the body around them.
            val left = (10 + i * 50 + 10) * dp; val top = (10 + 10) * dp; val side = 20 * dp
            val points = (0 until side * side).map { light(picture.getPixel(left + it % side, top + it / side)) }.sorted()
            (points[points.size * 95 / 100] + .05) / (points[points.size * 30 / 100] + .05)
        }
        println("symbol against body on white: off, ${tones.joinToString()}, clear glass: ${ratios.joinToString { "%.2f".format(it) }}")
        for ((i, r) in ratios.dropLast(1).withIndex()) assertTrue("button $i: $r : 1", r >= 3.0)
        assertTrue("the comparison shows that this test can fail: ${ratios.last()}", ratios.last() < 3.0)
    }
}

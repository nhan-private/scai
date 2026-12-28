package app.scai.ui.components

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import app.scai.ui.theme.LocalScaiPalette
import app.scai.ui.theme.ScaiPalette
import app.scai.ui.theme.ScaiTheme
import app.scai.ui.theme.ScaiType
import app.scai.ui.theme.ScaiUi
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** The two-line heading of a page: both lines have the same size, and the second is coloured from left to right. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class HeadingTest {
    @get:Rule val compose = createComposeRule()
    private lateinit var palette: ScaiPalette

    private fun show(dark: Boolean) = compose.setContent {
        ScaiTheme(ScaiUi(), dark = dark) {
            palette = LocalScaiPalette.current
            Column(Modifier.padding(16.dp)) { HeroCard({}, "Kết nối máy Sony,", "xem hình ngay.", null) {} }
        }
    }

    private fun SemanticsNodeInteraction.layout(): TextLayoutResult = mutableListOf<TextLayoutResult>().also { found ->
        fetchSemanticsNode().config[SemanticsActions.GetTextLayoutResult].action!!(found)
    }.single()

    private fun line(text: String) = compose.onNodeWithText(text, useUnmergedTree = true)

    @Test fun bothLinesHaveTheSameSize() {
        show(dark = true)
        val (first, second) = listOf(line("Kết nối máy Sony,").layout(), line("xem hình ngay.").layout())
        assertEquals(ScaiType.hero.fontSize, second.layoutInput.style.fontSize)
        assertEquals(first.size.height, second.size.height)
        // A style with a brush lost its size on Android 10 now and then (see GradientText).
        assertNull(second.layoutInput.style.brush)
    }

    @Test fun theSecondLineIsColouredInTheDarkAppearance() = colours(dark = true)
    @Test fun theSecondLineIsColouredInTheLightAppearance() = colours(dark = false)

    private fun colours(dark: Boolean) {
        show(dark)
        val name = "build/screenshots/heading_${if (dark) "dark" else "light"}.png"
        line("xem hình ngay.").captureRoboImage(name)
        val picture = BitmapFactory.decodeFile(name)
        val textWidth = line("xem hình ngay.").layout().getLineRight(0).toInt()
        // The strongest colour of the first and of the last letter lies close to the ends of the gradient.
        assertNear("first letter", palette.headA, closest(picture, 0 until textWidth / 8, palette.headA))
        assertNear("last letter", palette.headB, closest(picture, textWidth * 7 / 8 until textWidth, palette.headB))
    }

    private fun closest(picture: Bitmap, columns: IntRange, wanted: Color): Int =
        columns.flatMap { x -> (0 until picture.height).map { y -> picture.getPixel(x, y) } }.minBy { distance(it, wanted.toArgb()) }

    private fun assertNear(what: String, wanted: Color, found: Int) =
        assertTrue("$what: #%08X instead of #%08X".format(found, wanted.toArgb()), distance(found, wanted.toArgb()) < 90)

    private fun distance(a: Int, b: Int) = listOf(16, 8, 0).sumOf { kotlin.math.abs((a shr it and 255) - (b shr it and 255)) }
}

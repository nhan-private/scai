package app.scai.ui.components

import android.graphics.BitmapFactory
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import app.scai.ui.icons.GlassIcon
import app.scai.ui.icons.Glyph
import app.scai.ui.icons.IconShape
import app.scai.ui.theme.ScaiTheme
import app.scai.ui.theme.ScaiUi
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.hypot

/** The rim of round glass is clean: the body that casts the shadow must not show through as dark dots (seen on Android 10). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class GlassEdgeTest {
    @get:Rule val compose = createComposeRule()

    @Test fun theRimOfARoundIconHasNoDarkDots() {
        compose.setContent {
            ScaiTheme(ScaiUi(), dark = false) {
                Box(Modifier.testTag("area").background(Color(0xFFE6EEFF)).padding(20.dp)) { GlassIcon(Glyph.Filter, size = 36.dp, shape = IconShape.Round) }
            }
        }
        val file = "build/screenshots/glass_edge.png"
        compose.onNodeWithTag("area").captureRoboImage(file)
        val picture = BitmapFactory.decodeFile(file)
        val centre = picture.width / 2f; val radius = 18 * 3f
        var darkest = 255; var mean = 0L; var count = 0
        for (y in 0 until picture.height) for (x in 0 until picture.width) {
            val d = hypot(x + .5f - centre, y + .5f - centre)
            if (d < radius - 1.5f || d > radius + 1.5f) continue
            val c = picture.getPixel(x, y); val light = ((c shr 16 and 255) * 299 + (c shr 8 and 255) * 587 + (c and 255) * 114) / 1000
            darkest = minOf(darkest, light); mean += light; count++
        }
        println("rim: darkest $darkest, mean ${mean / count}")
        assertTrue("darkest point of the rim: $darkest, mean ${mean / count}", darkest > 175)
    }
}

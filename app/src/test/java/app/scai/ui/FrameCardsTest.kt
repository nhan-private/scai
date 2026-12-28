package app.scai.ui

import android.app.Application
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.test.junit4.v2.createComposeRule
import app.scai.core.frames.GearDatabase
import app.scai.core.frames.GearPictures
import app.scai.ui.screens.gearLooks
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.IOException

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class FrameCardsTest {
    @get:Rule val compose = createComposeRule()

    /** Seen on a slow phone: a dozen pictures came one after the other, each began every card anew, and the first card stayed empty for minutes. */
    @Test fun `a card is drawn again only for its own camera and lens`() {
        val pictures = GearPictures(RuntimeEnvironment.getApplication(), { _, _ -> throw IOException("offline") }); var drawn = 0
        val fx30 = GearDatabase.body("ILME-FX30")!!; val fx3 = GearDatabase.body("ILME-FX3")!!; val lens = GearDatabase.lenses.first()
        compose.setContent { val looks = gearLooks(pictures, fx30, lens); LaunchedEffect(looks) { drawn++ } }
        compose.runOnIdle { assertEquals(1, drawn); pictures.choose(fx3, "0") }
        compose.runOnIdle { assertEquals("the picture of another camera", 1, drawn); pictures.choose(fx30, "0") }
        compose.runOnIdle { assertEquals("its own camera", 2, drawn); pictures.choose(lens, "0") }
        compose.runOnIdle { assertEquals("its own lens", 3, drawn) }
    }
}

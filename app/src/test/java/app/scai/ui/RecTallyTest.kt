package app.scai.ui

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import app.scai.domain.RecPhase
import app.scai.domain.RecordingState
import app.scai.ui.components.RecTally
import app.scai.ui.components.Timecode
import app.scai.ui.theme.ScaiTheme
import app.scai.ui.theme.ScaiUi
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The REC tally uses VideoController's recording state (original start; visible when the link is lost). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class RecTallyTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test fun recTallyKeepsTheOriginalStartAndStaysVisibleWhenTheLinkIsLost() {
        val start = System.currentTimeMillis() - 65_000
        compose.setContent {
            ScaiTheme(ScaiUi(reduceMotion = true)) {
                RecTally(RecordingState(RecPhase.CONNECTION_LOST, recording = true, startedAtMillis = start))
            }
        }
        compose.onAllNodes(hasContentDescription("Recording 00:01:0", substring = true)).onFirst().assertExists()
        compose.onAllNodes(hasContentDescription("link lost", substring = true)).onFirst().assertExists()
        assertEquals("01:02:03", Timecode.format((3600 + 120 + 3) * 1000L))
        assertEquals("00:00:00", Timecode.format(-5000))
    }
}

package app.scai.ui

import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import app.scai.MainActivity
import app.scai.ScaiApplication
import app.scai.core.remoteapi.DiscoveredCamera
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

private const val NOBODY = "127.0.0.3"

/** Connecting over Wi-Fi: what the page says about a camera that was found, and about an address where none answers. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class FoundCameraTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    private fun settle() { compose.waitForIdle(); compose.mainClock.advanceTimeBy(1500); compose.waitForIdle() }

    /**
     * The reason stays under the address until the address is changed. As a message at the top of the screen it was gone
     * after four seconds, and the page then looked as if nothing had been pressed.
     */
    @Test fun anAddressWithoutACameraSaysSoUntilItIsChanged() {
        (compose.activity.application as ScaiApplication).graph.settings.setLanguage("vi"); settle()
        compose.tab("Connect", "vi").performClick(); settle()
        compose.onAllNodes(hasText("Wi-Fi")).onFirst().performClick(); settle()
        val field = compose.onNode(hasSetTextAction() and hasText("192.168.122.1"))
        field.performScrollTo().performTextReplacement(NOBODY); settle()
        compose.onNode(hasSetTextAction() and hasText(NOBODY)).performImeAction()
        val reason = hasText("Không có máy ảnh nào trả lời ở $NOBODY", substring = true)
        compose.waitUntil(20_000) { compose.onAllNodes(reason).fetchSemanticsNodes().isNotEmpty() }
        compose.mainClock.advanceTimeBy(30_000); compose.waitForIdle()
        compose.onNode(reason).assertExists("the reason after half a minute")
        compose.onNode(hasSetTextAction() and hasText(NOBODY)).performTextReplacement("127.0.0.4"); settle()
        compose.onNode(reason).assertDoesNotExist()
    }

    /**
     * A camera that only answered on the network has no model name yet. SCAI's own name for it is a text like any other and
     * must be shown in the user's language. Found on the emulator: the list said "Sony camera (PC Remote)" on a Vietnamese page.
     */
    @Test fun aCameraWithoutAModelNameIsNamedInVietnamese() {
        val graph = (compose.activity.application as ScaiApplication).graph
        graph.settings.setLanguage("vi")
        @Suppress("UNCHECKED_CAST")
        val found = graph.connection.javaClass.getDeclaredField("_discovered").apply { isAccessible = true }.get(graph.connection) as MutableStateFlow<List<DiscoveredCamera>>
        found.value = listOf(DiscoveredCamera("10.0.2.2", "Sony camera (PC Remote)", "", null, true, "ptpip://10.0.2.2"))
        settle()
        compose.tab("Connect", "vi").performClick(); settle()
        compose.onAllNodes(hasText("Wi-Fi")).onFirst().performClick(); settle()
        compose.onAllNodes(hasText("Máy ảnh Sony (PC Remote)")).onFirst().assertExists("the found camera")
        assertEquals("English names left on the page", 0, compose.onAllNodes(hasText("Sony camera", substring = true)).fetchSemanticsNodes().size)
    }
}

package app.scai.ui

import android.net.ConnectivityManager
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import app.scai.MainActivity
import app.scai.ScaiApplication
import app.scai.core.connection.Hotspot
import app.scai.core.connection.LinkState
import app.scai.core.connection.WifiInfoSnapshot
import app.scai.core.remoteapi.DiscoveredCamera
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

private const val NOBODY = "127.0.0.3"

/** Connecting over Wi-Fi: what the page says about a camera that was found, and about an address where none answers. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class FoundCameraTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    private fun settle() { compose.waitForIdle(); compose.mainClock.advanceTimeBy(1500); compose.waitForIdle() }

    /** The emulated phone is on Wi-Fi unless told otherwise. The hotspot must not be the computer's own Wi-Fi. */
    private fun leaveWifi(hotspot: Hotspot.Link? = null) {
        shadowOf(compose.activity.getSystemService(ConnectivityManager::class.java)).clearAllNetworks()
        (compose.activity.application as ScaiApplication).graph.connection.findHotspot = { hotspot }
    }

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
     * Live View says why there is no camera and offers another try. It used to say "No camera connected", as if none had
     * ever been chosen. Without Wi-Fi the phone is named as the reason, not the camera's settings.
     */
    @Test fun liveViewSaysWhyTheConnectionFailed() {
        val graph = (compose.activity.application as ScaiApplication).graph
        graph.settings.setLanguage("vi"); leaveWifi(); settle()
        compose.tab("Monitor", "vi").performClick(); settle()
        runBlocking { graph.connection.connectWifi(DiscoveredCamera(NOBODY, "Sony camera (PC Remote)", "", null, true, "ptpip://$NOBODY")) }
        settle()
        compose.onNode(hasText("Điện thoại chưa vào Wi-Fi")).assertExists("the reason")
        compose.onNode(hasText("Đổi kết nối")).assertExists("the way to the connections")
        compose.onNode(hasText("Thử lại")).performClick()
        compose.waitUntil(10_000) { graph.connection.state.value is LinkState.Failed }; settle()
        compose.onNode(hasText("Điện thoại chưa vào Wi-Fi")).assertExists("the reason after another try")
    }

    /** A phone that shares its own Wi-Fi with the camera is not "not on Wi-Fi": that would send the person looking for the wrong fault. */
    @Test fun thePhonesOwnHotspotIsNamed() {
        val graph = (compose.activity.application as ScaiApplication).graph
        graph.settings.setLanguage("vi"); leaveWifi(Hotspot.Link("swlan0", "127.0.0.1")); settle()
        val wifi = graph.connection.javaClass.getDeclaredField("_wifi").apply { isAccessible = true }.get(graph.connection)
        @Suppress("UNCHECKED_CAST") (wifi as MutableStateFlow<WifiInfoSnapshot>).value = WifiInfoSnapshot(false, null, null, null, null, null, null)
        compose.tab("Connect", "vi").performClick(); settle()
        compose.onAllNodes(hasText("Wi-Fi")).onFirst().performClick(); settle()
        compose.waitUntil(5_000) { graph.connection.hotspotOn.value }; settle()
        compose.onNode(hasText("Điện thoại đang phát Wi-Fi")).assertExists("the hotspot")
        compose.onNode(hasText("Điện thoại chưa vào Wi-Fi")).assertDoesNotExist()
        val field = compose.onNode(hasSetTextAction() and hasText("192.168.122.1"))
        field.performScrollTo().performTextReplacement(NOBODY); settle()
        compose.onNode(hasSetTextAction() and hasText(NOBODY)).performImeAction()
        val reason = hasText("Không có máy ảnh nào trả lời ở $NOBODY", substring = true)
        compose.waitUntil(20_000) { compose.onAllNodes(reason).fetchSemanticsNodes().isNotEmpty() }
        compose.onNode(reason and hasText("Kiểm tra lại địa chỉ", substring = true)).assertExists("what to check: the camera, not the phone's Wi-Fi")
    }

    /** "Try again" with no camera to try again with goes to the search instead of doing nothing. */
    @Test fun tryAgainWithoutACameraGoesToTheSearch() {
        val graph = (compose.activity.application as ScaiApplication).graph
        graph.settings.setLanguage("vi"); leaveWifi()
        runBlocking { graph.connection.discoverWifi() }; settle()
        compose.tab("Connect", "vi").performClick(); settle()
        compose.onNode(hasText("Kết nối bằng địa chỉ IP")).assertDoesNotExist()
        compose.onNode(hasText("Thử lại")).performClick(); settle()
        compose.onNode(hasText("Kết nối bằng địa chỉ IP")).assertExists("the Wi-Fi page")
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

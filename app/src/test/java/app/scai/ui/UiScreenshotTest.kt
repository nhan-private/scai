package app.scai.ui

import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import app.scai.MainActivity
import app.scai.ScaiApplication
import app.scai.core.camera.ConnectionKind
import app.scai.core.connection.LinkState
import app.scai.settings.ThemeMode
import com.github.takahirom.roborazzi.captureRoboImage
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Renders the real app (MainActivity + ScaiApplication) on the JVM with Robolectric's native
 * graphics and captures each primary screen. This verifies layout/rendering without a device;
 * it is not a substitute for on-device testing (no GPU blur, no camera hardware).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class UiScreenshotTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()


    private fun shot(name: String) {
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(1500)
        compose.onRoot().captureRoboImage("build/screenshots/$name.png")
    }

    private val settings get() = (compose.activity.application as ScaiApplication).graph.settings

    /** Every primary screen in [language] and [theme]; file names start with [prefix]. */
    private fun allTabs(prefix: String, language: String = "en", theme: ThemeMode = ThemeMode.DARK) {
        settings.setLanguage(language)
        settings.updateUi { it.copy(theme = theme) }
        compose.mainClock.advanceTimeBy(1500)
        for ((i, tab) in Tab.entries.withIndex()) {
            compose.tab(tab.label, language).performClick()
            shot("${prefix}_${i + 1}_${tab.name.lowercase()}")
        }
    }

    @Test fun allScreensPhonePortrait() = allTabs("phone")

    @Test fun allScreensVietnameseDark() = allTabs("vi", "vi")

    @Test fun allScreensVietnameseLight() = allTabs("light", "vi", ThemeMode.LIGHT)

    /** Small phone with the largest usual font size: nothing may be cut off or overlap. */
    @Test @Config(qualifiers = "w360dp-h640dp-xhdpi", fontScale = 1.6f)
    fun smallPhoneLargeText() = allTabs("large", "vi")

    /** Upper half of a phone held upright, next to another app. */
    @Test @Config(qualifiers = "w411dp-h412dp-port-xxhdpi")
    fun splitScreen() = allTabs("split", "vi")

    @Test @Config(qualifiers = "w891dp-h411dp-land-xxhdpi")
    fun monitorAndCapturePhoneLandscape() {
        compose.tab("Monitor").performClick(); shot("land_monitor")
        compose.tab("Capture").performClick(); shot("land_capture")
        for (tab in listOf(Tab.CONTROL, Tab.LIBRARY, Tab.CONNECT, Tab.SETTINGS)) { compose.tab(tab.label).performClick(); shot("land_${tab.name.lowercase()}") }
    }

    /** The connection ended for good: Live View and Connect give the reason and the next step. */
    private fun lost(prefix: String) {
        settings.setLanguage("vi")
        val connection = (compose.activity.application as ScaiApplication).graph.connection
        @Suppress("UNCHECKED_CAST")
        val state = connection.javaClass.getDeclaredField("_state").apply { isAccessible = true }.get(connection) as MutableStateFlow<LinkState>
        state.value = LinkState.Failed(ConnectionKind.WIFI_PTP_IP, "Connection lost",
            "Lost contact with the camera. SCAI tried to reconnect 6 times and keeps looking for the camera while it is open. Check the camera, or press Try again.")
        compose.tab("Monitor", "vi").performClick(); shot("${prefix}_monitor")
        compose.tab("Connect", "vi").performClick(); shot("${prefix}_connect")
    }

    @Test fun connectionLost() = lost("lost")

    @Test @Config(qualifiers = "w891dp-h411dp-land-xxhdpi")
    fun connectionLostLandscape() = lost("lost_land")

    @Test @Config(qualifiers = "w360dp-h640dp-xhdpi", fontScale = 2f)
    fun connectionLostLargeText() = lost("lost_large")

    @Test @Config(qualifiers = "w1280dp-h800dp-land-xhdpi")
    fun tabletLandscapeControl() {
        compose.tab("Library").performClick(); shot("tablet_library")
        compose.tab("Settings").performClick(); shot("tablet_settings")
    }
}

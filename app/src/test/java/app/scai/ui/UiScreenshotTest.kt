package app.scai.ui

import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import app.scai.MainActivity
import com.github.takahirom.roborazzi.captureRoboImage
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

    private fun tab(label: String) = compose.onAllNodes(hasContentDescription(label) and SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab)).onFirst()

    private fun shot(name: String) {
        compose.waitForIdle()
        compose.mainClock.advanceTimeBy(1500)
        compose.onRoot().captureRoboImage("build/screenshots/$name.png")
    }

    @Test fun allScreensPhonePortrait() {
        for ((i, tab) in Tab.entries.withIndex()) {
            tab(tab.label).performClick()
            shot("phone_${i + 1}_${tab.name.lowercase()}")
        }
    }

    @Test @Config(qualifiers = "w891dp-h411dp-land-xxhdpi")
    fun monitorAndCapturePhoneLandscape() {
        tab("Monitor").performClick(); shot("land_monitor")
        tab("Capture").performClick(); shot("land_capture")
    }

    @Test @Config(qualifiers = "w1280dp-h800dp-land-xhdpi")
    fun tabletLandscapeControl() {
        tab("Library").performClick(); shot("tablet_library")
        tab("Settings").performClick(); shot("tablet_settings")
    }
}

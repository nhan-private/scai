package app.scai.ui

import android.content.pm.PackageManager
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onLast
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import app.scai.MainActivity
import app.scai.R
import app.scai.ScaiApplication
import app.scai.settings.ThemeMode
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** SCAI says whose it is: on the About page, among the licences and in the package itself. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class AboutUiTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    private val owner get() = compose.activity.getString(R.string.copyright)

    private fun about(lang: String, theme: ThemeMode, name: String) {
        val settings = (compose.activity.application as ScaiApplication).graph.settings
        settings.setLanguage(lang); settings.updateUi { it.copy(theme = theme) }
        compose.mainClock.advanceTimeBy(1500)
        compose.tab("Settings", lang).performClick()
        compose.reach(compose.onNodeWithText(tr(lang, "Copyright and licences")), lang)
        compose.onNodeWithText(owner, substring = true).assertExists()
        compose.mainClock.advanceTimeBy(1500)
        compose.onRoot().captureRoboImage("build/screenshots/about_$name.png")
        compose.onNodeWithText(tr(lang, "Copyright and licences")).performClick()
        compose.mainClock.advanceTimeBy(1500)
        compose.onNodeWithText(tr(lang, "Trần Đắc Nhân is the author and owner of the app, its interface and its icons.")).assertExists()
        compose.onAllNodes(isDialog()).onLast().captureRoboImage("build/screenshots/about_${name}_licences.png")
        // Every part of others opens its own licence.
        for ((part, words) in listOf("Media3" to "Apache License", "FFmpeg" to "GNU LESSER GENERAL PUBLIC LICENSE", tr(lang, "Inter typeface") to "SIL OPEN FONT LICENSE", tr(lang, "Typefaces of the frames") to "JetBrains Mono")) {
            val row = compose.onNode(hasClickAction() and hasText(part, substring = true)); compose.onAllNodes(hasText(words, substring = true) and !hasClickAction()).assertCountEquals(0)
            row.performScrollTo().performClick(); compose.mainClock.advanceTimeBy(600)
            compose.onNode(hasText(words, substring = true) and !hasClickAction()).assertExists(); if (part == "FFmpeg") compose.onAllNodes(isDialog()).onLast().captureRoboImage("build/screenshots/about_${name}_licence.png")
            row.performScrollTo().performClick(); compose.mainClock.advanceTimeBy(600)
        }
    }

    @Test fun ownerInVietnameseDark() = about("vi", ThemeMode.DARK, "vi")

    @Test fun ownerInEnglishLight() = about("en", ThemeMode.LIGHT, "en_light")

    @Test fun ownerInThePackage() {
        val app = compose.activity.packageManager.getApplicationInfo(compose.activity.packageName, PackageManager.GET_META_DATA)
        assertEquals(owner, app.metaData.getString("app.scai.copyright"))
        assertEquals("© 2026 Trần Đắc Nhân", owner)
    }
}

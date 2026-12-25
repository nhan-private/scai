package app.scai.ui

import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import app.scai.core.camera.CameraProp
import app.scai.core.camera.Capability
import app.scai.core.camera.PropId
import app.scai.core.camera.PropOption
import app.scai.core.camera.ValueTag
import app.scai.core.camera.Workflow
import app.scai.core.camera.WorkflowSupport
import app.scai.domain.ApplyItem
import app.scai.domain.ApplyStatus
import app.scai.domain.PresetKind
import app.scai.domain.PresetResult
import app.scai.domain.Presets
import app.scai.ui.components.ExposureStripSettings
import app.scai.ui.screens.ColourWorkflowContent
import app.scai.ui.screens.PresetDialogContent
import app.scai.ui.screens.StripLayoutContent
import app.scai.ui.screens.WorkflowCardContent
import app.scai.ui.screens.WorkflowSupportContent
import app.scai.ui.theme.ScaiTheme
import app.scai.ui.theme.ScaiUi
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Phase 11 workflow UI, rendered from in-memory values (no camera). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h2600dp-xxhdpi")
class WorkflowUiTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private fun opt(k: String, l: String, tag: String? = null) = PropOption(k, l, tag)
    private val mode = CameraProp(PropId.EXPOSURE_MODE, "0x500E", "Exposure mode", "M", "1",
        listOf(opt("1", "M", ValueTag.EXPO_M), opt("2", "P", ValueTag.EXPO_P), opt("3", "A", ValueTag.EXPO_A), opt("4", "S", ValueTag.EXPO_S),
            opt("32848", "Movie P", ValueTag.EXPO_MOVIE_P), opt("32851", "Movie M", ValueTag.EXPO_MOVIE_M), opt("32860", "S&Q M", ValueTag.EXPO_SQ_M)),
        writable = true, enabled = true, currentTag = ValueTag.EXPO_M)
    private val iso = CameraProp(PropId.ISO, "0xD21E", "ISO", "800", "800", listOf(opt("100", "100"), opt("800", "800")), writable = true, enabled = true)
    private val wb = CameraProp(PropId.WHITE_BALANCE, "0x5005", "White balance", "Daylight", "4", listOf(opt("2", "Auto"), opt("4", "Daylight")), writable = true, enabled = true)
    private val pp = CameraProp(PropId.PICTURE_PROFILE, "0xD23F", "Picture profile", "Code 0x08", "8", listOf(opt("0", "Code 0x00"), opt("8", "Code 0x08")), writable = true, enabled = true)
    private val props = listOf(mode, iso, wb, pp)

    private fun render(lang: String, name: String) {
        val report = WorkflowSupport.evaluate(props, setOf(Capability.PROPERTY_CONTROL, Capability.MOVIE_RECORD))
        val saved = Presets.capture("Interview", PresetKind.VIDEO, props, "ILME-FX30")
        val now = props.map { if (it.id == PropId.ISO) it.copy(currentKey = "100", valueLabel = "100") else it }
        val plan = Presets.plan(saved.copy(values = saved.values.map { if (it.propId == PropId.ISO) it.copy(key = "800", valueLabel = "800") else it }),
            now.filter { it.id != PropId.PICTURE_PROFILE }, "ILME-FX30", null)
        val result = PresetResult(saved, listOf(
            ApplyItem(saved.values[0], ApplyStatus.ALREADY, null), ApplyItem(saved.values[1], ApplyStatus.APPLIED, null),
            ApplyItem(saved.values[2], ApplyStatus.FAILED, "The camera kept Auto instead of Daylight."),
            ApplyItem(saved.values[3], ApplyStatus.SKIPPED, Presets.reasonOf(app.scai.domain.PlanStatus.NOT_REPORTED))))
        compose.setContent {
            CompositionLocalProvider(LocalLanguage provides lang) {
                ScaiTheme(ScaiUi()) {
                    Column(Modifier.fillMaxSize().background(Color.Black).padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        WorkflowCardContent(report, Workflow.VIDEO, mode, emptySet(), { _, _ -> }, {})
                        ColourWorkflowContent(props, "warm.cube", 0.8f)
                        PresetDialogContent(PresetKind.VIDEO, listOf(saved), "", {}, plan, null, null, {}, {}, {}, {}, {}, {}, {})
                        PresetDialogContent(PresetKind.VIDEO, listOf(saved), "", {}, null, null, result, {}, {}, {}, {}, {}, {}, {})
                        PresetDialogContent(PresetKind.PHOTO, emptyList(), "Studio", {}, null, null, null, {}, {}, {}, {}, {}, {}, {})
                        StripLayoutContent(ExposureStripSettings.take(5), {}, { _, _ -> }, {}, {})
                        WorkflowSupportContent(report) {}
                    }
                }
            }
        }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/screenshots/$name.png")
    }

    @Test fun workflowPanelsEnglish() {
        render("en", "phase11_workflow_en")
        compose.onNodeWithText("Partly applied: 1 of 4 settings changed").assertExists()
        compose.onNodeWithText("Send 1 setting to the camera").assertExists()
        compose.onNodeWithText("The camera is in a photo mode. Pick a movie mode below to use these settings for video.").assertExists()
    }

    @Test fun workflowPanelsVietnamese() {
        render("vi", "phase11_workflow_vi")
        compose.onNodeWithText(tr("vi", "Partly applied: %1\$d of %2\$d settings changed").format(1, 4)).assertExists()
        compose.onNodeWithText(tr("vi", "Send 1 setting to the camera")).assertExists()
    }

    @Test fun modeChipSendsOnlyWhenTapped() {
        val sent = mutableListOf<String>()
        val report = WorkflowSupport.evaluate(props, emptySet())
        compose.setContent {
            ScaiTheme(ScaiUi()) { WorkflowCardContent(report, Workflow.VIDEO, mode, emptySet(), { _, k -> sent += k }, {}) }
        }
        compose.waitForIdle()
        assertTrue("nothing sent on display", sent.isEmpty())
        compose.onNodeWithText("Movie M").performClick()
        compose.waitForIdle()
        assertEquals(listOf("32851"), sent)
    }
}

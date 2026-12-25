package app.scai.ui

import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import app.scai.core.ptp.PtpPropDesc
import app.scai.core.ptp.PtpType
import app.scai.core.ptp.PtpValue
import app.scai.core.camera.CameraProp
import app.scai.core.sony.SonyCode
import app.scai.core.sony.SonyFormat
import app.scai.domain.PhotoControl
import app.scai.domain.PhotoControls
import app.scai.domain.PhotoSetting
import app.scai.ui.glass.GlassBackdropHost
import app.scai.ui.screens.PhotoControlActions
import app.scai.ui.screens.VideoControlsContent
import app.scai.domain.ControlsMode
import app.scai.domain.RecPhase
import app.scai.domain.RecordingState
import app.scai.ui.theme.ScaiTheme
import app.scai.ui.theme.ScaiUi
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Renders the photography panel with control states built from Sony property descriptors (the
 * same path real camera data takes) and checks that buttons call the right actions.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h2600dp-xxhdpi")
class VideoControlsUiTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private fun desc(code: Int, type: Int, cur: Long, values: List<Long>, writable: Boolean = true) = PtpPropDesc(
        code, type, writable, 1, PtpValue.Num(cur, type), PtpValue.Num(cur, type), PtpPropDesc.FORM_ENUM,
        enumValues = values.map { PtpValue.Num(it, type) })

    private fun prop(d: PtpPropDesc) = CameraProp(SonyCode.propId(d.code), "0x%04X".format(d.code), SonyCode.name(d.code),
        SonyFormat.format(d.code, d.current), SonyFormat.key(d.current), SonyFormat.optionsTagged(d), d.writable, true,
        currentTag = SonyFormat.tag(d.code, d.current))

    private fun controls(): List<PhotoControl> = PhotoControls.build(listOf(
        desc(SonyCode.ExposureProgram, PtpType.UINT32, 0x00078053, listOf(0x00010002, 0x00020003, 0x00030004, 0x00000001,
            0x00078050, 0x00078051, 0x00078052, 0x00078053, 0x00098059, 0x0009805A, 0x0009805B, 0x0009805C)),
        desc(SonyCode.Iso, PtpType.UINT32, 800, listOf(100, 200, 400, 800, 1600, 3200, 6400, 0x00FFFFFF)),
        desc(SonyCode.FNumber, PtpType.UINT16, 280, listOf(140, 200, 280, 400, 560)),
        desc(SonyCode.ShutterSpeed, PtpType.UINT32, (1L shl 16) or 50, listOf(25, 50, 100, 200).map { (1L shl 16) or it.toLong() }),
        desc(SonyCode.FocusMode, PtpType.UINT16, 0x8004, listOf(0x8004, 0x0001)),
        desc(SonyCode.AfTrackingSensitivity, PtpType.UINT8, 3, listOf(1, 2, 3, 4, 5)),
        desc(SonyCode.FileFormatMovie, PtpType.UINT8, 1, listOf(0, 1, 2)),
        desc(SonyCode.RecordingSettingMovie, PtpType.UINT16, 0x0101, listOf(0x0101, 0x0102), writable = false),
        desc(SonyCode.PictureProfile, PtpType.UINT8, 7, listOf(0, 1, 7, 11)),
    ).map { prop(it) }, ControlsMode.VIDEO)

    @Test fun rendersRecordingAndVideoSettings() {
        var recPressed = 0
        compose.setContent {
            ScaiTheme(ScaiUi()) {
                GlassBackdropHost(Modifier.fillMaxSize().background(Color.Black), backdrop = {}) {
                    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(14.dp)) {
                        VideoControlsContent(controls(), emptySet(), emptyMap(),
                            RecordingState(RecPhase.RECORDING, recording = true, confirmed = true,
                                startedAtMillis = System.currentTimeMillis() - 83_000, stateReported = true),
                            PhotoControlActions({ _, _ -> }, { _, _ -> }, { _, _ -> }), onRecord = { recPressed++ },
                            peaking = true, onPeaking = {})
                    }
                }
            }
        }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/screenshots/step5_video_controls.png")
        compose.onNode(hasText("Confirmed by the camera")).assertExists()
        compose.onAllNodes(hasText("Movie M")).onFirst().assertExists() // current value + selected chip
        compose.onNode(hasText("S&Q (slow and quick)")).assertExists()
        compose.onAllNodes(hasText("These are the camera's own codes", substring = true)).onFirst().assertExists()
        compose.onNode(hasText("Use the menu on the camera.", substring = true)).assertExists()
        compose.onNode(hasContentDescription("Stop recording")).performClick()
        compose.waitForIdle()
        assertEquals(1, recPressed)
    }
}

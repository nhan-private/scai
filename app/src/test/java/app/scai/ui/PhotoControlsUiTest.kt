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
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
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
import app.scai.ui.screens.PhotoControlsContent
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
@Config(sdk = [35], qualifiers = "w411dp-h2400dp-xxhdpi")
class PhotoControlsUiTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private fun desc(code: Int, type: Int, cur: Long, values: List<Long>, writable: Boolean = true) = PtpPropDesc(
        code, type, writable, 1, PtpValue.Num(cur, type), PtpValue.Num(cur, type), PtpPropDesc.FORM_ENUM,
        enumValues = values.map { PtpValue.Num(it, type) })

    /** Same conversion as SonyPtpCamera.toCameraProp for enumerations. */
    private fun prop(d: PtpPropDesc) = CameraProp(SonyCode.propId(d.code), "0x%04X".format(d.code), SonyCode.name(d.code),
        SonyFormat.format(d.code, d.current), SonyFormat.key(d.current), SonyFormat.optionsTagged(d), d.writable, true,
        currentTag = SonyFormat.tag(d.code, d.current))

    private fun controls(): List<PhotoControl> = PhotoControls.build(listOf(
        desc(SonyCode.ExposureProgram, PtpType.UINT16, 4, listOf(2, 3, 4, 1)),
        desc(SonyCode.Iso, PtpType.UINT32, 0x00FFFFFF, listOf(100, 200, 400, 800, 1600, 3200, 0x00FFFFFF)),
        desc(SonyCode.FNumber, PtpType.UINT16, 400, listOf(280, 400, 560, 800), writable = false),
        desc(SonyCode.ShutterSpeed, PtpType.UINT32, (1L shl 16) or 125, listOf(60, 125, 250, 500, 1000).map { (1L shl 16) or it.toLong() }),
        desc(SonyCode.ExposureBias, PtpType.INT16, 0, listOf(-1000L and 0xFFFF, -700L and 0xFFFF, -300L and 0xFFFF, 0, 300, 700, 1000)),
        desc(SonyCode.FocusMode, PtpType.UINT16, 0x8004, listOf(0x0002, 0x8004, 0x8006, 0x0001)),
        desc(SonyCode.WhiteBalance, PtpType.UINT16, 0x0002, listOf(0x0002, 0x0004, 0x8011, 0x8010, 0x0006, 0x8001, 0x0007, 0x8012)),
        desc(SonyCode.ColorTemp, PtpType.UINT16, 5500, (25..99).map { it * 100L }),
        desc(SonyCode.MeteringMode, PtpType.UINT16, 0x8001, listOf(0x8001, 0x8002, 0x8003, 0x8004, 0x8006)),
        desc(SonyCode.DRangeOptimize, PtpType.UINT8, 0x1F, listOf(0x01, 0x1F, 0x11, 0x12, 0x13, 0x14, 0x15)),
        desc(SonyCode.DriveMode, PtpType.UINT16, 0x0001, listOf(0x0001, 0x0002, 0x8015, 0x8004, 0x8003, 0x8337, 0x8018, 0x8019)),
    ).map { prop(it) })

    private val calls = mutableListOf<String>()
    private val actions = PhotoControlActions(
        step = { c, d -> calls += "step ${c.setting} $d" },
        select = { c, k -> calls += "select ${c.setting} $k" },
        auto = { c, on -> calls += "auto ${c.setting} $on" },
    )

    private fun render(list: List<PhotoControl>, pending: Set<String> = emptySet(), feedback: Map<String, String> = emptyMap()) {
        compose.setContent {
            ScaiTheme(ScaiUi()) {
                GlassBackdropHost(Modifier.fillMaxSize().background(Color.Black), backdrop = {}) {
                    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(14.dp)) {
                        PhotoControlsContent(list, pending, feedback, actions)
                    }
                }
            }
        }
    }

    @Test fun rendersEveryPhotographySetting() {
        val list = controls()
        val metering = list.first { it.setting == PhotoSetting.METERING }
        render(list, pending = setOf(list.first { it.setting == PhotoSetting.SHUTTER }.code),
            feedback = mapOf(metering.code to "The camera kept Multi instead of Spot (standard)."))
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/screenshots/step4_photo_controls.png")
        // Values and states as the camera reported them.
        compose.onNode(hasText("ISO AUTO")).assertExists()
        compose.onNode(hasText("Set by the camera in S mode")).assertExists()
        compose.onNode(hasText("Set white balance to colour temperature to choose a Kelvin value")).assertExists()
        compose.onNode(hasText("Exposure bracketing")).assertExists()
        compose.onNode(hasText("The camera kept Multi instead of Spot (standard).")).assertExists()
        compose.onNode(hasText("Not offered by this camera: AF-A", substring = true)).assertExists()
    }

    @Test fun buttonsCallTheMatchingActions() {
        render(controls())
        compose.onAllNodes(hasContentDescription("Next value")).onFirst().performScrollTo().performClick() // first scale = ISO? (ISO is Auto: disabled)
        compose.onNode(hasText("DMF")).performScrollTo().performClick()
        compose.onAllNodes(hasText("Auto")).onFirst().performScrollTo().performClick()
        compose.waitForIdle()
        assertEquals(listOf("select FOCUS_MODE ${0x8006}", "auto ISO false"), calls.filter { !it.startsWith("step ISO") })
        // ISO is on Auto, so its Next button is disabled and nothing was stepped.
        assertEquals(0, calls.count { it.startsWith("step ISO") })
    }
}

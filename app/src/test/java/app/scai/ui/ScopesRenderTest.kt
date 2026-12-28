package app.scai.ui

import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import app.scai.core.analysis.FrameAnalyzer
import app.scai.core.analysis.TestPatterns
import app.scai.settings.MonitorSettings
import app.scai.settings.ScopeMode
import app.scai.settings.WaveformScale
import app.scai.ui.screens.ExposureMeter
import app.scai.ui.screens.FalseColorLegend
import app.scai.ui.screens.Histogram
import app.scai.ui.screens.HueSaturation
import app.scai.ui.screens.Vectorscope
import app.scai.ui.screens.Waveform
import app.scai.ui.theme.ScaiTheme
import app.scai.ui.theme.ScaiUi
import com.github.takahirom.roborazzi.captureRoboImage
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Renders each scope from real analyzer output on known test images (visual check). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h900dp-xxhdpi")
class ScopesRenderTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test fun scopesOfColourBarsAndRamp() {
        val bw = 70 * 7; val h = 120
        val bars = TestPatterns.bars(70, h)
        val ramp = TestPatterns.ramp(bw, h)
        val all = MonitorSettings(tools = 0, scopes = 7, rgbHistogram = true, exposureMeter = true)
        val barsData = FrameAnalyzer().analyze(bars, bw, h, all, null, null)!!
        val rampData = FrameAnalyzer().analyze(ramp, bw, h, all, null, null)!!
        val parade = FrameAnalyzer().analyze(bars, bw, h, all.copy(scopeMode = ScopeMode.RGB_PARADE), null, null)!!
        compose.setContent {
            ScaiTheme(ScaiUi()) {
                Column(Modifier.fillMaxSize().background(Color.Black).padding(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Panel("Histogram (bars)") { Histogram(barsData, rgb = false) }
                        Panel("RGB histogram (bars)") { Histogram(barsData, rgb = true) }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Panel("Waveform (ramp)") { Waveform(rampData) }
                        Panel("RGB parade (bars)") { Waveform(parade) }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Panel("Vectorscope (bars)") { Vectorscope(barsData) }
                        Panel("Exposure (ramp)") { ExposureMeter(rampData) }
                    }
                    Panel("False colour legend") { FalseColorLegend() }
                }
            }
        }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/screenshots/step6_scopes.png")
    }

    /** Phase 10 scopes: single-channel waveforms, 8-bit code graticule, vectorscope 2×, hue / saturation. */
    @Test fun phase10Scopes() {
        val bw = 70 * 7; val h = 120
        val bars = TestPatterns.bars(70, h); val ramp = TestPatterns.ramp(bw, h)
        val base = MonitorSettings(tools = 0, scopes = 7, hueSatPanel = true)
        fun a(px: IntArray, m: MonitorSettings) = FrameAnalyzer().analyze(px, bw, h, m, null, null)!!
        val red = a(bars, base.copy(scopeMode = ScopeMode.RED)); val green = a(bars, base.copy(scopeMode = ScopeMode.GREEN))
        val blue = a(bars, base.copy(scopeMode = ScopeMode.BLUE)); val luma = a(ramp, base)
        // Low-saturation bars (25 % chroma around mid grey) are where 2× zoom is useful; 75 % bars fall outside at 2×.
        val pale = TestPatterns.bars75.map { (_, c) -> Triple(96 + c.first / 6, 96 + c.second / 6, 96 + c.third / 6) }
        val palePx = IntArray(bw * h) { i -> val c = pale[(i % bw) / 70]; TestPatterns.rgb(c.first, c.second, c.third) }
        val zoomed = a(palePx, base.copy(vectorscopeZoom = 2))
        compose.setContent {
            ScaiTheme(ScaiUi()) {
                Column(Modifier.fillMaxSize().background(Color.Black).padding(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Panel("Red waveform (bars)") { Waveform(red) }
                        Panel("Green waveform (bars)") { Waveform(green) }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Panel("Blue waveform (bars)") { Waveform(blue) }
                        Panel("Luma, 8-bit codes (ramp)") { Waveform(luma, WaveformScale.CODE8) }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Panel("Vectorscope 2× (pale bars)") { Vectorscope(zoomed, zoom = 2) }
                        Panel("Hue / saturation (bars)") { HueSaturation(red) }
                    }
                }
            }
        }
        compose.waitForIdle()
        compose.onRoot().captureRoboImage("build/screenshots/phase10_scopes.png")
    }

    @Composable private fun Panel(title: String, content: @Composable () -> Unit) {
        Column(Modifier.background(Color(0xFF16161A)).padding(6.dp)) {
            Text(title, color = Color.White.copy(alpha = 0.7f))
            Box(Modifier.size(180.dp, 130.dp)) { content() }
        }
    }
}

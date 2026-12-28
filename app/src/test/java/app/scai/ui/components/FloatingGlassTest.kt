package app.scai.ui.components

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.key
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.dp
import app.scai.ui.glass.GlassKind
import app.scai.ui.glass.GlassSurface
import app.scai.ui.theme.ScaiTheme
import app.scai.ui.theme.ScaiUi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Bars, read-outs and panels float over a page or the live picture: a tap on them must not reach what lies behind. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class FloatingGlassTest {
    @get:Rule val compose = createComposeRule()

    @Test fun aTapOnFloatingGlassStaysThere() {
        var kind by mutableStateOf(GlassKind.Bar)
        var behind = 0; var button = 0
        compose.setContent {
            ScaiTheme(ScaiUi()) {
                Box(Modifier.size(300.dp)) {
                    Box(Modifier.fillMaxSize().testTag("page").clickable { behind++ })
                    key(kind) { GlassSurface(Modifier.size(200.dp, 66.dp).testTag("glass"), radius = 20.dp, kind = kind) { Box(Modifier.padding(5.dp).size(56.dp).testTag("button").clickable { button++ }) } }
                }
            }
        }
        for (k in listOf(GlassKind.Bar, GlassKind.Overlay, GlassKind.Panel, GlassKind.Sheet)) {
            compose.runOnIdle { kind = k; behind = 0; button = 0 }
            compose.onNodeWithTag("glass").performTouchInput { click(center); click(Offset(centerX, bottom - 4f)) }
            compose.runOnIdle { assertEquals("$k: taps that reached the page", 0, behind) }
            compose.onNodeWithTag("button").performTouchInput { click() }
            compose.onNodeWithTag("page").performTouchInput { click(Offset(centerX, bottom - 9f)) }
            compose.runOnIdle { assertEquals("$k: the button in the glass", 1, button); assertEquals("$k: the page beside the glass", 1, behind) }
        }
    }

    @Test fun aPageStillScrollsWhenTheFingerStartsOnSuchGlass() {
        val scroll = ScrollState(0)
        compose.setContent {
            ScaiTheme(ScaiUi()) {
                Column(Modifier.size(300.dp).verticalScroll(scroll)) {
                    GlassSurface(Modifier.size(300.dp, 200.dp).testTag("glass"), kind = GlassKind.Panel) {}
                    Box(Modifier.height(900.dp))
                }
            }
        }
        compose.onNodeWithTag("glass").performTouchInput { swipeUp() }
        compose.runOnIdle { assertTrue("scrolled to ${scroll.value}", scroll.value > 100) }
    }
}

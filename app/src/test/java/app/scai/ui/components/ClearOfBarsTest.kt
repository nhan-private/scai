package app.scai.ui.components

import androidx.compose.foundation.ExperimentalFoundationApi
import org.junit.Assert.assertEquals
import org.junit.Test

/** Keyboard focus stays visible: a page 1000 px high, 40 px of it under the status bar and 160 px under the tab bar. */
@OptIn(ExperimentalFoundationApi::class)
class ClearOfBarsTest {
    private val rule = ClearOfBars(top = 40f, bottom = 160f)
    private fun scroll(offset: Float, size: Float) = rule.calculateScrollDistance(offset, size, 1000f)

    @Test fun nothingMovesWhileTheControlIsClear() { assertEquals(0f, scroll(40f, 100f)); assertEquals(0f, scroll(740f, 100f)) }
    @Test fun aControlBehindTheTabBarIsScrolledAboveIt() { assertEquals(100f, scroll(840f, 100f)); assertEquals(260f, scroll(1000f, 100f)) }
    @Test fun aControlBehindTheStatusBarIsScrolledBelowIt() { assertEquals(-40f, scroll(0f, 100f)); assertEquals(-240f, scroll(-200f, 100f)) }
    @Test fun aBlockTallerThanTheFreeAreaStaysWhereItIs() = assertEquals(0f, scroll(-50f, 2000f))

    private fun assertEquals(expected: Float, actual: Float) = assertEquals(expected, actual, .01f)
}

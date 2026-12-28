package app.scai.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.withSaveLayer
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.scai.ui.theme.LocalScaiUi
import app.scai.ui.theme.Motion
import app.scai.ui.theme.Tokens
import kotlin.math.abs

val PAGE_WIDTH = 680.dp
val PAGE_MARGIN = 16.dp
val PAGE_GAP = 14.dp

/** Height of the status bar area at the top of a page, or of the camera hole where that reaches lower. */
@Composable
fun statusBarHeight(): Dp = WindowInsets.statusBars.union(WindowInsets.displayCutout).asPaddingValues().calculateTopPadding()

@Composable
@ReadOnlyComposable
fun PaddingValues.sides(): PaddingValues = LocalLayoutDirection.current.let { PaddingValues(start = calculateStartPadding(it), end = calculateEndPadding(it)) }

/** Scrolling page: text fades out under the status and navigation bars, and its end clears the floating tab bar ([bars]). */
@Composable
fun Page(bars: PaddingValues, modifier: Modifier = Modifier, state: ScrollState = rememberScrollState(), content: @Composable ColumnScope.() -> Unit) {
    val top = statusBarHeight()
    Box(modifier.fillMaxSize().padding(bars.sides()).imePadding().fadeUnderBars(top, bars)) {
        FocusClearOfBars(top, bars.calculateBottomPadding()) {
            Column(Modifier.fillMaxSize().verticalScroll(state).padding(top = top + 8.dp, bottom = bars.calculateBottomPadding() + 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Column(Modifier.widthIn(max = PAGE_WIDTH).fillMaxWidth().padding(horizontal = PAGE_MARGIN), verticalArrangement = Arrangement.spacedBy(PAGE_GAP), content = content)
            }
        }
    }
}

/** The on-screen keyboard is open; it covers the tab bar, so nothing has to keep clear of that. */
@Composable
private fun typing(): Boolean {
    val ime = WindowInsets.ime; val density = LocalDensity.current
    return remember(ime, density) { derivedStateOf { ime.getBottom(density) > 0 } }.value
}

/** With a keyboard, D-pad or switch access, the control in focus is scrolled above the floating tab bar, not behind it. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FocusClearOfBars(top: Dp, bottom: Dp, container: @Composable () -> Unit) {
    val density = LocalDensity.current; val typing = typing()
    val spec = remember(top, bottom, density, typing) { with(density) { ClearOfBars(top.toPx(), if (typing) 8.dp.toPx() else (bottom + 8.dp).toPx()) } }
    CompositionLocalProvider(LocalBringIntoViewSpec provides spec, content = container)
}

/** Scrolls as little as possible, like the standard rule, but counts the areas under the bars as hidden. */
@OptIn(ExperimentalFoundationApi::class)
internal class ClearOfBars(private val top: Float, private val bottom: Float) : BringIntoViewSpec {
    override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float {
        val above = offset - top
        val below = offset + size + bottom - containerSize
        return when {
            above >= 0f && below <= 0f -> 0f
            above < 0f && below > 0f -> 0f   // taller than the free area
            abs(above) < abs(below) -> above
            else -> below
        }
    }
}

/**
 * Scrolled content disappears softly behind the clock and battery, and again behind the lower half of the tab bar,
 * so it never runs into the phone's navigation buttons.
 */
@Composable
fun Modifier.fadeUnderBars(top: Dp, bars: PaddingValues): Modifier {
    val nav = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    val bar = bars.calculateBottomPadding() - nav
    val typing = typing()
    return graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
        drawContent()
        if (top > 0.dp) {
            val h = (top + 4.dp).toPx()
            drawRect(Brush.verticalGradient(0f to Color.Transparent, .45f to Color.Black.copy(alpha = .12f), 1f to Color.Black, startY = 0f, endY = h), size = Size(size.width, h), blendMode = BlendMode.DstIn)
        }
        if (!typing && bar > 0.dp) {
            // Upright the tab bar floats 12 dp above the navigation area; held sideways only that area is left.
            val from = size.height - (nav + bar / 2).toPx(); val to = size.height - (nav + if (bar > 40.dp) 14.dp else 0.dp).toPx()
            drawRect(Brush.verticalGradient(listOf(Color.Black, Color.Transparent), from, to), Offset(0f, from), Size(size.width, size.height - from), blendMode = BlendMode.DstIn)
        }
    }
}

/**
 * A row that scrolls sideways fades out where more of it is hidden, instead of being cut off. Drawn aside and put back in one go
 * ([androidx.compose.ui.graphics.Canvas.saveLayer]) only while something is hidden: a layer of its own for every row costs
 * memory, and one inside another was at times shown empty.
 */
fun Modifier.fadeEnds(state: ScrollState, width: Dp = 18.dp): Modifier = drawWithContent {
    val before = state.value > 0; val after = state.canScrollForward
    if (!before && !after) { drawContent(); return@drawWithContent }
    val w = width.toPx().coerceAtMost(size.width / 2)
    // Shadows reach a little above and below the row.
    val room = 24.dp.toPx(); val tall = size.height + 2 * room
    drawContext.canvas.withSaveLayer(Rect(0f, -room, size.width, size.height + room), Paint()) {
        drawContent()
        if (before) drawRect(Brush.horizontalGradient(listOf(Color.Transparent, Color.Black), 0f, w), Offset(0f, -room), Size(w, tall), blendMode = BlendMode.DstIn)
        if (after) drawRect(Brush.horizontalGradient(listOf(Color.Black, Color.Transparent), size.width - w, size.width), Offset(size.width - w, -room), Size(w, tall), blendMode = BlendMode.DstIn)
    }
}

/** First appearance of a page block: fades in and rises a little, each block slightly after the one above. */
fun Modifier.rise(index: Int): Modifier = composed {
    if (LocalScaiUi.current.reduceMotion) return@composed this
    val part = remember { Animatable(0f) }
    LaunchedEffect(Unit) { part.animateTo(1f, Motion.rise(index * Tokens.staggerMillis)) }
    graphicsLayer { alpha = part.value.coerceIn(0f, 1f); translationY = (1f - part.value) * Tokens.riseDp.dp.toPx() }
}

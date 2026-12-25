package app.scai.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.scai.ui.theme.LocalScaiUi
import app.scai.ui.theme.Motion
import app.scai.ui.theme.Tokens

val PAGE_WIDTH = 680.dp
val PAGE_MARGIN = 16.dp
val PAGE_GAP = 14.dp

/** Height of the status bar area at the top of a page. */
@Composable
fun statusBarHeight(): Dp = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()

@Composable
@ReadOnlyComposable
fun PaddingValues.sides(): PaddingValues = LocalLayoutDirection.current.let { PaddingValues(start = calculateStartPadding(it), end = calculateEndPadding(it)) }

/** Scrolling page: text fades out under the status bar, and its end clears the floating tab bar ([bars]). */
@Composable
fun Page(bars: PaddingValues, modifier: Modifier = Modifier, state: ScrollState = rememberScrollState(), content: @Composable ColumnScope.() -> Unit) {
    val top = statusBarHeight()
    Box(modifier.fillMaxSize().padding(bars.sides()).imePadding().fadeUnderStatusBar(top)) {
        Column(Modifier.fillMaxSize().verticalScroll(state).padding(top = top + 8.dp, bottom = bars.calculateBottomPadding() + 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Column(Modifier.widthIn(max = PAGE_WIDTH).fillMaxWidth().padding(horizontal = PAGE_MARGIN), verticalArrangement = Arrangement.spacedBy(PAGE_GAP), content = content)
        }
    }
}

/** Scrolled content disappears softly behind the clock and battery instead of running into them. */
fun Modifier.fadeUnderStatusBar(height: Dp): Modifier = if (height <= 0.dp) this else
    graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
        drawContent()
        val h = (height + 4.dp).toPx()
        drawRect(Brush.verticalGradient(0f to Color.Transparent, .45f to Color.Black.copy(alpha = .12f), 1f to Color.Black, startY = 0f, endY = h), size = Size(size.width, h), blendMode = BlendMode.DstIn)
    }

/** A row that scrolls sideways fades out where more of it is hidden, instead of being cut off. */
fun Modifier.fadeEnds(state: ScrollState, width: Dp = 18.dp): Modifier =
    graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
        drawContent()
        val w = width.toPx().coerceAtMost(size.width / 2)
        if (state.value > 0) drawRect(Brush.horizontalGradient(listOf(Color.Transparent, Color.Black), 0f, w), size = Size(w, size.height), blendMode = BlendMode.DstIn)
        if (state.canScrollForward) drawRect(Brush.horizontalGradient(listOf(Color.Black, Color.Transparent), size.width - w, size.width), Offset(size.width - w, 0f), Size(w, size.height), blendMode = BlendMode.DstIn)
    }

/** First appearance of a page block: fades in and rises a little, each block slightly after the one above. */
fun Modifier.rise(index: Int): Modifier = composed {
    if (LocalScaiUi.current.reduceMotion) return@composed this
    val part = remember { Animatable(0f) }
    LaunchedEffect(Unit) { part.animateTo(1f, Motion.rise(index * Tokens.staggerMillis)) }
    graphicsLayer { alpha = part.value.coerceIn(0f, 1f); translationY = (1f - part.value) * Tokens.riseDp.dp.toPx() }
}

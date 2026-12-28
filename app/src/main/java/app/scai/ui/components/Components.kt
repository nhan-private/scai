package app.scai.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.withSaveLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import app.scai.ui.FrozenWindowGuard
import app.scai.ui.glass.GlassKind
import app.scai.ui.glass.GlassSurface
import app.scai.ui.glass.SoftShadow
import app.scai.ui.glass.SurfaceLook
import app.scai.ui.glass.focusMark
import app.scai.ui.glass.surface
import app.scai.ui.glass.touchFeedback
import app.scai.ui.glass.well
import app.scai.ui.icons.GlassIcon
import app.scai.ui.icons.Glyph
import app.scai.ui.icons.IconShape
import app.scai.ui.icons.ScaiIcon
import app.scai.ui.icons.glassIcon
import app.scai.ui.t
import app.scai.ui.theme.LocalScaiPalette
import app.scai.ui.theme.LocalScaiUi
import app.scai.ui.theme.Motion
import app.scai.ui.theme.ScaiColors
import app.scai.ui.theme.ScaiType
import app.scai.ui.theme.Tokens
import app.scai.ui.theme.Tone
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.roundToInt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val Pill = CircleShape

@Composable
fun haptic(): () -> Unit {
    val h = LocalHapticFeedback.current
    val on = LocalScaiUi.current.haptics
    return { if (on) h.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
}

private const val DISABLED = 0.42f

// ------------------------------------------------------------------------------------------------ buttons

enum class ButtonKind {
    /** The one main action of a page or dialog. */ Primary,
    /** Everyday actions inside cards. */ Soft,
    /** Secondary action below a primary one. */ Plain,
    /** Deletes something. */ Danger,
}

/** Icons beside text grow with the phone's font size, up to 1.6 times. */
@Composable
@ReadOnlyComposable
private fun Dp.withText(): Dp = this * LocalDensity.current.fontScale.coerceIn(1f, 1.6f)

@Composable
fun GlassButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: Glyph? = null,
    kind: ButtonKind = ButtonKind.Soft,
    enabled: Boolean = true,
) {
    val p = LocalScaiPalette.current
    val src = remember { MutableInteractionSource() }
    val tap = haptic()
    val filled = kind == ButtonKind.Primary || kind == ButtonKind.Danger
    val ink = if (filled) p.onAccent else p.ink
    val look = remember(kind, p) { when (kind) { ButtonKind.Primary -> SurfaceLook.primary(p); ButtonKind.Danger -> SurfaceLook.danger; ButtonKind.Soft -> SurfaceLook.soft(p); ButtonKind.Plain -> null } }
    Row(
        modifier.touchFeedback(src, Tokens.pressButton)
            .graphicsLayer { alpha = if (enabled) 1f else DISABLED }
            .then(if (look != null) Modifier.surface(Tokens.radiusPill.dp, look) else Modifier)
            .clip(Pill)
            .clickable(src, null, enabled, role = Role.Button) { tap(); onClick() }
            .heightIn(min = if (filled) 50.dp else 44.dp)
            .padding(horizontal = if (kind == ButtonKind.Plain) 12.dp else 18.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(if (filled) 10.dp else 8.dp, Alignment.CenterHorizontally),
    ) {
        if (icon != null) ScaiIcon(icon, null, Modifier.size((if (filled) 21.dp else 19.dp).withText()), tint = ink)
        // Wrapped text claims the full width; here it is only as wide as its longest line, so the icon stays beside it.
        val lines = remember { arrayOfNulls<TextLayoutResult>(1) }
        Text(text, style = ScaiType.headline, fontSize = if (kind == ButtonKind.Soft) 14.5.sp else ScaiType.headline.fontSize, color = ink,
            maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center, onTextLayout = { lines[0] = it }, modifier = Modifier.layout { m, c ->
                val placeable = m.measure(c)
                val l = lines[0]
                val w = if (l == null || l.lineCount < 2) placeable.width else ceil((0 until l.lineCount).maxOf { l.getLineRight(it) - l.getLineLeft(it) }).toInt().coerceIn(1, placeable.width)
                layout(w, placeable.height) { placeable.place((w - placeable.width) / 2, 0) }
            })
    }
}

/**
 * Round glass button with only an icon; [contentDescription] says what it does. Pass [active] for buttons that
 * switch something on and off: the glass then lights up in [tone] and screen readers announce the state.
 * [onPicture] is for buttons directly over a photo, a video or the live view: dark glass, so they show on a white sky too.
 */
@Composable
fun GlassIconButton(
    icon: Glyph,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
    active: Boolean? = null,
    tone: Tone = Tone.Blue,
    enabled: Boolean = true,
    onPicture: Boolean = false,
) {
    val palette = LocalScaiPalette.current
    val src = remember { MutableInteractionSource() }
    val tap = haptic()
    val on by animateFloatAsState(if (active == true) 1f else 0f, Motion.fade(), label = "active")
    val state = when (active) { true -> t("On"); false -> t("Off"); null -> null }
    Box(
        modifier.size(size).touchFeedback(src, Tokens.pressTile)
            .graphicsLayer { alpha = if (enabled) 1f else DISABLED }
            .glassIcon(icon, palette, tone, IconShape.Round, restTone = Tone.Neutral, onPicture = onPicture) { on }
            .clip(Pill)
            .clickable(src, null, enabled, role = Role.Button) { tap(); onClick() }
            .semantics { this.contentDescription = contentDescription; if (state != null) stateDescription = state },
    )
}

/**
 * Keyboard and D-pad access for a control that handles its own touches: it can take the focus, and Enter or Space works like a
 * finger. [onKey] hears once that the key went down (true) and always that it is over (false), also when the control goes away
 * meanwhile; [onClick] hears only of a key that was pressed and let go here.
 */
@Composable
internal fun Modifier.keyAccess(source: MutableInteractionSource, enabled: Boolean = true, onClick: () -> Unit = {}, onKey: (Boolean) -> Unit = {}): Modifier {
    val keyboard = LocalInputModeManager.current.inputMode == InputMode.Keyboard
    var down by remember { mutableStateOf(false) }
    val act by rememberUpdatedState(onKey)
    val click by rememberUpdatedState(onClick)
    fun set(on: Boolean) { if (on != down) { down = on; act(on) } }
    DisposableEffect(Unit) { onDispose { set(false) } }
    return onFocusChanged { if (!it.isFocused) set(false) }.onKeyEvent { e ->
        if (e.key !in ACT_KEYS) return@onKeyEvent false
        if (e.type == KeyEventType.KeyDown) set(true) else if (e.type == KeyEventType.KeyUp && down) { set(false); click() }
        true
    }.focusProperties { canFocus = keyboard }.focusable(enabled, source)
}

private val ACT_KEYS = setOf(Key.Enter, Key.NumPadEnter, Key.DirectionCenter, Key.Spacebar)

/**
 * Round button that acts while it is held (autofocus). The release always reaches the camera, also when the button goes away
 * under the finger, for example because the phone is turned. A screen reader's double tap holds it for a second.
 */
@Composable
fun HoldButton(label: String, contentDescription: String, onDown: () -> Unit, onUp: () -> Unit, modifier: Modifier = Modifier, size: Dp = 64.dp, enabled: Boolean = true) {
    val p = LocalScaiPalette.current
    var held by remember { mutableStateOf(false) }
    val down by rememberUpdatedState(onDown)
    val up by rememberUpdatedState(onUp)
    val tap = haptic()
    val src = remember { MutableInteractionSource() }
    val scope = rememberCoroutineScope()
    fun hold(on: Boolean) { if (on == held) return; held = on; if (on) { tap(); down() } else up() }
    val fill by animateColorAsState(if (held) p.accent.copy(alpha = .34f) else p.fillStrong, Motion.press(), label = "hold")
    val scale by animateFloatAsState(if (held) Tokens.pressTile else 1f, if (held) Motion.press() else Motion.bouncy(), label = "holdScale")
    Box(
        modifier.size(size).graphicsLayer { scaleX = scale; scaleY = scale; alpha = if (enabled) 1f else DISABLED }
            .surface(size / 2, SurfaceLook(listOf(fill, fill), Color.White.copy(alpha = if (p.dark) .14f else .9f), Color.White.copy(alpha = if (p.dark) .2f else .95f)))
            .focusMark(src).keyAccess(src, enabled, onKey = ::hold)
            .semantics {
                this.contentDescription = contentDescription; role = Role.Button
                if (enabled) onClick { scope.launch { try { hold(true); delay(1000) } finally { hold(false) } }; true } else disabled()
            }
            .then(if (!enabled) Modifier else Modifier.pointerInput(Unit) { detectTapGestures(onPress = { try { hold(true); tryAwaitRelease() } finally { hold(false) } }) }),
        contentAlignment = Alignment.Center,
    ) { Text(label, style = ScaiType.headline, color = if (held) p.accentLit else p.ink) }
}

/** The position of a row that can be pushed sideways, for the choices in it; see [keptInView]. */
internal val LocalRowScroll = staticCompositionLocalOf<ScrollState?> { null }

/** The chosen item of a row stays on the screen, with a part of its neighbours. Only the row moves, never the page around it. */
@Composable
internal fun Modifier.keptInView(chosen: Boolean): Modifier {
    val row = LocalRowScroll.current ?: return this
    val more = with(LocalDensity.current) { 48.dp.roundToPx() }; val still = LocalScaiUi.current.reduceMotion
    var place by remember { mutableStateOf(IntRange.EMPTY) }
    LaunchedEffect(chosen, place) {
        if (!chosen || place.isEmpty()) return@LaunchedEffect
        val left = place.first - more; val right = place.last + more - row.viewportSize
        val to = if (row.value > left) left else if (row.value < right) right else return@LaunchedEffect
        if (still) row.scrollTo(to) else row.animateScrollTo(to)
    }
    return onPlaced { val x = it.positionInParent().x.roundToInt(); place = x..x + it.size.width }
}

@Composable
fun GlassChip(text: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, icon: Glyph? = null, enabled: Boolean = true) {
    val src = remember { MutableInteractionSource() }
    val tap = haptic()
    val ink by animateColorAsState(if (selected) LocalScaiPalette.current.accentLit else ScaiColors.TextPrimary, Motion.fade(), label = "chip")
    Row(
        modifier.keptInView(selected).touchFeedback(src, .95f).graphicsLayer { alpha = if (enabled) 1f else DISABLED }
            .well(Tokens.radiusPill.dp, on = selected).clip(Pill)
            .selectable(selected, src, null, enabled, Role.Button) { tap(); onClick() }
            .heightIn(min = 36.dp).padding(start = if (icon != null) 10.dp else 14.dp, end = 14.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        if (icon != null) ScaiIcon(icon, null, Modifier.size(16.dp.withText()), tint = ink)
        Text(text, style = ScaiType.caption, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium, color = ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Segmented control; the glass lens glides to the chosen segment. */
@Composable
fun GlassSegmented(options: List<String>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    val p = LocalScaiPalette.current
    val x by animateFloatAsState(selected.toFloat(), Motion.lens(), label = "segment")
    var width by remember { mutableIntStateOf(0) }
    val lens = remember(p) { SurfaceLook.chosen(p) }
    val tap = haptic()
    Box(modifier.fillMaxWidth().height(46.dp).well(Tokens.radiusPill.dp).padding(4.dp).onSizeChanged { width = it.width }) {
        if (width > 0 && options.isNotEmpty()) Box(
            Modifier.offset { IntOffset((x * width / options.size).roundToInt(), 0) }.fillMaxHeight().fillMaxWidth(1f / options.size)
                .surface(Tokens.radiusPill.dp, lens),
        )
        val fitted = sharedTextSize(options, ScaiType.headline.copy(fontSize = 14.sp), with(LocalDensity.current) { (width / options.size.coerceAtLeast(1)).toDp() } - 14.dp)
        Row(Modifier.fillMaxSize()) {
            options.forEachIndexed { i, label ->
                val ink by animateColorAsState(if (i == selected) p.accentLit else p.ink2, Motion.fade(), label = "segmentText")
                Box(
                    Modifier.weight(1f).fillMaxSize().clip(Pill).selectable(i == selected, role = Role.Tab) { if (i != selected) { tap(); onSelect(i) } }.padding(horizontal = 4.dp),
                    contentAlignment = Alignment.Center,
                ) { Text(label, style = ScaiType.headline, fontSize = fitted, fontWeight = if (i == selected) FontWeight.SemiBold else FontWeight.Medium, color = ink, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis) }
            }
        }
    }
}

/** One size for a row of labels: the largest, up to that of [style], at which every one fits on a line of [width]. */
@Composable
internal fun sharedTextSize(texts: List<String>, style: TextStyle, width: Dp, min: Float = 7.5f): TextUnit {
    val measurer = rememberTextMeasurer()
    val density = LocalDensity.current
    return remember(texts, style, width, density) {
        val room = with(density) { width.toPx() }
        var size = style.fontSize.value
        if (room > 0f) while (size > min && texts.any { measurer.measure(it, style.copy(fontSize = size.sp), softWrap = false, maxLines = 1).size.width > room }) size -= .5f
        size.sp
    }
}

// ------------------------------------------------------------------------------------------------ switch and slider

private val Knob = SurfaceLook(listOf(Color.White, Color(0xFFE9EEFA)), Color.White, Color.White, SoftShadow(2.dp, 7.dp, 0.dp, Color(0x66040C22)))

/** Switch drawing; inside a [ToggleRow] the row handles the touch, so [onChange] is null there. */
@Composable
fun LiquidSwitch(checked: Boolean, onChange: ((Boolean) -> Unit)?, enabled: Boolean = true) {
    val p = LocalScaiPalette.current
    val pos by animateFloatAsState(if (checked) 1f else 0f, Motion.lens(), label = "switch")
    val on by animateFloatAsState(if (checked) 1f else 0f, Motion.fade(), label = "switchFill")
    val tap = haptic()
    val touch = if (onChange == null) Modifier else Modifier.toggleable(checked, enabled = enabled, role = Role.Switch) { tap(); onChange(it) }
    Box(Modifier.size(50.dp, 30.dp).graphicsLayer { alpha = if (enabled) 1f else DISABLED }.clip(Pill).then(touch).drawBehind {
        val r = CornerRadius(size.height / 2)
        drawRoundRect(if (p.dark) Color.White.copy(alpha = .16f) else p.ink.copy(alpha = .14f), cornerRadius = r)
        if (on > 0f) drawRoundRect(Brush.verticalGradient(listOf(p.accentHi, p.accentLo)), cornerRadius = r, alpha = on)
    }) {
        // The knob stretches a little while it travels, like a drop of glass.
        val stretch = 1f - abs(pos.coerceIn(0f, 1f) - .5f) * 2f
        Box(Modifier.offset { IntOffset((2.dp.toPx() + pos * 20.dp.toPx() - stretch * 3.dp.toPx()).roundToInt(), 2.dp.roundToPx()) }
            .size(26.dp).graphicsLayer { scaleX = 1f + stretch * .16f }.surface(13.dp, Knob))
    }
}

/**
 * Slider with a glass knob. Works by touch, with the arrow keys and with a screen reader; a vertical swipe
 * over it still scrolls the page. [onFinished] is called once the finger lifts.
 */
@Composable
fun GlassSlider(
    value: Float, onChange: (Float) -> Unit, modifier: Modifier = Modifier, range: ClosedFloatingPointRange<Float> = 0f..1f, steps: Int = 0,
    enabled: Boolean = true, label: String? = null, valueText: String? = null, onFinished: () -> Unit = {},
) {
    val p = LocalScaiPalette.current
    val src = remember { MutableInteractionSource() }
    val focused by src.collectIsFocusedAsState()
    val change by rememberUpdatedState(onChange)
    val finish by rememberUpdatedState(onFinished)
    val span = (range.endInclusive - range.start).takeIf { it > 0f } ?: 1f
    fun snap(v: Float): Float = if (steps == 0) v.coerceIn(range) else { val n = steps + 1; (range.start + ((v - range.start) / span * n).roundToInt() * span / n).coerceIn(range) }
    val part = ((value - range.start) / span).coerceIn(0f, 1f)
    var width by remember { mutableIntStateOf(0) }
    Box(
        modifier.fillMaxWidth().height(36.dp).graphicsLayer { alpha = if (enabled) 1f else DISABLED }
            .semantics(mergeDescendants = true) {
                if (label != null) contentDescription = label
                if (valueText != null) stateDescription = valueText
                progressBarRangeInfo = ProgressBarRangeInfo(value.coerceIn(range), range, steps)
                if (!enabled) disabled() else setProgress { v -> change(snap(v)); finish(); true }
            }
            .onKeyEvent { e ->
                val dir = when (e.key) { Key.DirectionRight -> 1; Key.DirectionLeft -> -1; else -> 0 }
                if (!enabled || dir == 0 || e.type != KeyEventType.KeyDown) false
                else { change(snap(value + dir * span / (if (steps > 0) steps + 1 else 20))); finish(); true }
            }
            .focusable(enabled, src)
            .onSizeChanged { width = it.width }
            .then(if (!enabled) Modifier else Modifier.pointerInput(range, steps) {
                val inset = 14.dp.toPx()
                fun at(x: Float) = snap(range.start + ((x - inset) / (size.width - 2 * inset)).coerceIn(0f, 1f) * span)
                detectHorizontalDragGestures(onDragEnd = { finish() }, onDragCancel = { finish() }) { c, _ -> c.consume(); change(at(c.position.x)) }
            }.pointerInput(range, steps) {
                val inset = 14.dp.toPx()
                detectTapGestures { change(snap(range.start + ((it.x - inset) / (size.width - 2 * inset)).coerceIn(0f, 1f) * span)); finish() }
            })
            .drawBehind {
                val h = 6.dp.toPx(); val y = (size.height - h) / 2; val inset = 14.dp.toPx(); val r = CornerRadius(h / 2)
                drawRoundRect(if (p.dark) Color.White.copy(alpha = .14f) else p.ink.copy(alpha = .12f), Offset(0f, y), Size(size.width, h), r)
                val x = inset + (size.width - 2 * inset) * part
                drawRoundRect(Brush.horizontalGradient(listOf(p.accentLo, p.accentHi), 0f, x.coerceAtLeast(1f)), Offset(0f, y), Size(x, h), r)
                if (focused) { val at = Offset(x, size.height / 2); drawCircle(p.tones.blue.glow, 21.dp.toPx(), at); drawCircle(p.accent, 17.dp.toPx(), at, style = Stroke(2.5.dp.toPx())) }
            },
    ) {
        Box(Modifier.align(Alignment.CenterStart).offset { IntOffset(((width - 28.dp.roundToPx()) * part).roundToInt().coerceAtLeast(0), 0) }.size(28.dp).surface(14.dp, Knob))
    }
}

// ------------------------------------------------------------------------------------------------ page structure

/** Large page title with round buttons on the right. */
@Composable
fun ScreenTitle(text: String, modifier: Modifier = Modifier, trailing: @Composable RowScope.() -> Unit = {}) = Row(
    modifier.fillMaxWidth().padding(start = 2.dp, top = 2.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
) {
    Text(text, style = ScaiType.display, color = ScaiColors.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).semantics { heading() })
    trailing()
}

@Composable
fun SectionHeader(text: String, modifier: Modifier = Modifier, inset: Dp = 4.dp, trailing: @Composable RowScope.() -> Unit = {}) = Row(
    modifier.fillMaxWidth().padding(start = inset, end = 2.dp, top = 18.dp, bottom = 9.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
) {
    Text(text, style = ScaiType.headline, color = ScaiColors.TextPrimary, modifier = Modifier.weight(1f).semantics { heading() })
    trailing()
}

/** Glass card for a list of rows; [padding] applies to free-form content. */
@Composable
fun GlassCard(modifier: Modifier = Modifier, padding: PaddingValues = PaddingValues(vertical = 5.dp), gap: Dp = 0.dp, content: @Composable ColumnScope.() -> Unit) =
    GlassSurface(modifier.fillMaxWidth()) { Column(Modifier.fillMaxWidth().padding(padding), verticalArrangement = Arrangement.spacedBy(gap), content = content) }

/** The opening card of a page: status, a two-line heading whose second line carries the accent, and the main actions. */
@Composable
fun HeroCard(status: @Composable () -> Unit, line1: String, line2: String, body: String?, modifier: Modifier = Modifier, actions: @Composable ColumnScope.() -> Unit) {
    val p = LocalScaiPalette.current
    GlassSurface(modifier.fillMaxWidth(), radius = 30.dp) {
        Column(Modifier.fillMaxWidth().padding(22.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            status()
            Column(Modifier.semantics(mergeDescendants = true) { heading() }) {
                Text(line1, style = ScaiType.hero, color = p.ink)
                GradientText(line2, ScaiType.hero, p.headA, p.headB)
            }
            if (body != null) Text(body, style = ScaiType.body, color = p.ink2)
            Column(Modifier.fillMaxWidth().padding(top = 2.dp), verticalArrangement = Arrangement.spacedBy(4.dp), content = actions)
        }
    }
}

/**
 * [text] filled with a gradient, which is laid over the finished letters. A text style with a brush does the same with less
 * code, but on Android 10 such a line came out at half its size now and then: the font size got lost in code that Android had
 * compiled while the app was running. With the app compiled in advance it never happened.
 */
@Composable
private fun GradientText(text: String, style: TextStyle, from: Color, to: Color) = Text(text, Modifier.drawWithCache {
    val brush = Brush.linearGradient(listOf(from, to), Offset.Zero, Offset(size.width, size.height))
    val area = Rect(Offset.Zero, size).inflate(8.dp.toPx()) // accents may reach over the edge
    onDrawWithContent {
        drawContext.canvas.withSaveLayer(area, Paint()) {
            drawContent()
            drawRect(brush, area.topLeft, area.size, blendMode = BlendMode.SrcIn)
        }
    }
}, style = style)

/** One figure with its icon, two or more side by side. */
@Composable
fun StatCard(icon: Glyph, tone: Tone, value: String, label: String, modifier: Modifier = Modifier, valueColor: Color = ScaiColors.TextPrimary) =
    GlassSurface(modifier, radius = 22.dp, kind = GlassKind.Tile) {
        Column(Modifier.fillMaxWidth().padding(14.dp).semantics(mergeDescendants = true) {}, verticalArrangement = Arrangement.spacedBy(10.dp)) {
            GlassIcon(icon, tone = tone, size = 36.dp, shape = IconShape.Round)
            Column {
                Text(value, style = ScaiType.title, color = valueColor, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(label, style = ScaiType.caption, color = ScaiColors.TextTertiary, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
        }
    }

@Composable
fun Hairline(modifier: Modifier = Modifier) = Box(modifier.padding(horizontal = 16.dp).fillMaxWidth().height(1.dp).background(ScaiColors.Line))

// ------------------------------------------------------------------------------------------------ rows

@Composable
fun SettingRow(
    title: String,
    subtitle: String? = null,
    icon: Glyph? = null,
    tone: Tone = Tone.Blue,
    onClick: (() -> Unit)? = null,
    trailing: @Composable RowScope.() -> Unit = { if (onClick != null) Chevron() },
) = RowBody(title, subtitle, icon, tone, if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier, trailing)

@Composable
private fun RowBody(title: String, subtitle: String?, icon: Glyph?, tone: Tone, touch: Modifier, trailing: @Composable RowScope.() -> Unit) = Row(
    Modifier.fillMaxWidth().then(touch).padding(horizontal = 16.dp, vertical = 11.dp).defaultMinSize(minHeight = 40.dp),
    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(13.dp),
) {
    if (icon != null) GlassIcon(icon, tone = tone)
    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
        Text(title, style = ScaiType.headline, color = ScaiColors.TextPrimary)
        if (subtitle != null) Text(subtitle, style = ScaiType.caption, color = ScaiColors.TextSecondary)
    }
    trailing()
}

@Composable
fun Chevron() = ScaiIcon(Glyph.ChevronRight, null, Modifier.size(18.dp), tint = ScaiColors.TextTertiary)

@Composable
fun ToggleRow(title: String, checked: Boolean, onChange: (Boolean) -> Unit, subtitle: String? = null, icon: Glyph? = null, tone: Tone = Tone.Blue, enabled: Boolean = true) {
    val tap = haptic()
    RowBody(title, subtitle, icon, tone, Modifier.toggleable(checked, enabled = enabled, role = Role.Switch) { tap(); onChange(it) }) { LiquidSwitch(checked, null, enabled) }
}

@Composable
fun SliderRow(title: String, value: Float, range: ClosedFloatingPointRange<Float>, valueLabel: String, onChange: (Float) -> Unit, steps: Int = 0, enabled: Boolean = true, note: String? = null) =
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 9.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = ScaiType.headline, color = ScaiColors.TextPrimary, modifier = Modifier.weight(1f))
            Text(valueLabel, style = ScaiType.mono, color = ScaiColors.TextSecondary)
        }
        GlassSlider(value, onChange, range = range, steps = steps, enabled = enabled, label = title, valueText = valueLabel)
        if (note != null) Text(note, style = ScaiType.caption, color = ScaiColors.TextTertiary)
    }

/** Free-form part of a card of rows: a title, its control, and an explanation below. */
@Composable
fun SettingBlock(title: String?, note: String? = null, noteColor: Color = ScaiColors.TextTertiary, content: @Composable ColumnScope.() -> Unit) =
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 11.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
        if (title != null) Text(title, style = ScaiType.headline, color = ScaiColors.TextPrimary)
        content()
        if (note != null) Text(note, style = ScaiType.caption, color = noteColor)
    }

// ------------------------------------------------------------------------------------------------ status

/** Small state label. Over a picture ([onPicture]) it brings its own dark glass. */
@Composable
fun StatusPill(text: String, color: Color, modifier: Modifier = Modifier, icon: Glyph? = null, onPicture: Boolean = false) = Row(
    modifier.background(if (onPicture) LocalScaiPalette.current.picture.copy(alpha = Tokens.overPlain) else ScaiColors.Well, Pill)
        .heightIn(min = 26.dp).padding(start = 9.dp, end = 11.dp, top = 4.dp, bottom = 4.dp),
    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
) {
    if (icon != null) ScaiIcon(icon, null, Modifier.size(14.dp.withText()), tint = color) else Box(Modifier.size(7.dp.withText()).background(color, Pill))
    Text(text, style = ScaiType.label, fontSize = 12.sp, color = color, modifier = Modifier.weight(1f, fill = false))
}

@Composable
fun LiquidProgress(progress: Float, modifier: Modifier = Modifier, color: Color? = null) {
    val p = LocalScaiPalette.current
    val part by animateFloatAsState(progress.coerceIn(0f, 1f), Motion.gentle(), label = "progress")
    Box(modifier.fillMaxWidth().height(6.dp).semantics { progressBarRangeInfo = ProgressBarRangeInfo(progress.coerceIn(0f, 1f), 0f..1f) }.drawBehind {
        val r = CornerRadius(size.height / 2)
        drawRoundRect(if (p.dark) Color.White.copy(alpha = .14f) else p.ink.copy(alpha = .12f), cornerRadius = r)
        val fill = if (color != null) SolidColor(color) else Brush.horizontalGradient(listOf(p.accentLo, p.accentHi))
        if (part > 0f) drawRoundRect(fill, size = Size(size.width * part, size.height), cornerRadius = r)
    })
}

/** Small ring for work without a known length. It turns only while something is really running. */
@Composable
fun Spinner(modifier: Modifier = Modifier, size: Dp = 18.dp, color: Color = ScaiColors.Accent) {
    // An infinite transition stops by itself when Android's "Remove animations" is on.
    val turn = rememberInfiniteTransition(label = "spinner").animateFloat(0f, 360f, infiniteRepeatable(tween(900, easing = LinearEasing)), label = "turn")
    val track = color.copy(alpha = .22f)
    Box(modifier.size(size).drawBehind {
        val w = (this.size.minDimension * .13f).coerceAtLeast(1.5.dp.toPx())
        val stroke = androidx.compose.ui.graphics.drawscope.Stroke(w, cap = androidx.compose.ui.graphics.StrokeCap.Round)
        val box = Size(this.size.width - w, this.size.height - w); val at = Offset(w / 2, w / 2)
        drawArc(track, 0f, 360f, false, at, box, style = stroke)
        drawArc(color, turn.value - 90f, 96f, false, at, box, style = stroke)
    })
}

@Composable
fun EmptyState(icon: Glyph, title: String, body: String, modifier: Modifier = Modifier, tone: Tone = Tone.Blue, wide: Boolean = false, action: @Composable ColumnScope.() -> Unit = {}) = if (wide) Row(
    modifier.fillMaxWidth().padding(20.dp), horizontalArrangement = Arrangement.spacedBy(18.dp),
) {
    // Low windows (a phone held sideways): the icon beside the text.
    GlassIcon(icon, tone = tone, size = 56.dp)
    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Text(title, style = ScaiType.title, color = ScaiColors.TextPrimary, modifier = Modifier.semantics { heading() })
        Text(body, style = ScaiType.body, color = ScaiColors.TextSecondary)
        Spacer(Modifier.height(5.dp))
        action()
    }
} else Column(
    modifier.fillMaxWidth().padding(horizontal = 28.dp, vertical = 30.dp), horizontalAlignment = Alignment.CenterHorizontally,
) {
    GlassIcon(icon, tone = tone, size = 72.dp)
    Spacer(Modifier.height(18.dp))
    Text(title, style = ScaiType.title.copy(lineBreak = LineBreak.Heading), color = ScaiColors.TextPrimary, textAlign = TextAlign.Center, modifier = Modifier.semantics { heading() })
    Spacer(Modifier.height(6.dp))
    // Heading line breaks: lines of similar length instead of one word left on its own.
    Text(body, style = ScaiType.body.copy(lineBreak = LineBreak.Heading), color = ScaiColors.TextSecondary, textAlign = TextAlign.Center, modifier = Modifier.widthIn(max = 420.dp))
    Spacer(Modifier.height(18.dp))
    action()
}

/** Shows why a control is unavailable instead of pretending it works. */
@Composable
fun UnavailableNote(text: String, modifier: Modifier = Modifier, icon: Glyph = Glyph.Lock) = Row(
    modifier.fillMaxWidth().well(Tokens.radiusControl.dp).padding(horizontal = 14.dp, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp),
) {
    ScaiIcon(icon, null, Modifier.size(18.dp), tint = ScaiColors.TextTertiary)
    Text(text, style = ScaiType.caption, color = ScaiColors.TextSecondary)
}

// ------------------------------------------------------------------------------------------------ text input

@Composable
fun GlassTextField(
    value: String, onChange: (String) -> Unit, hint: String, modifier: Modifier = Modifier, icon: Glyph? = null, trailing: (@Composable () -> Unit)? = null,
    keyboard: KeyboardOptions = KeyboardOptions.Default, actions: KeyboardActions = KeyboardActions.Default, transformation: VisualTransformation = VisualTransformation.None, error: Boolean = false,
) {
    val src = remember { MutableInteractionSource() }
    val focused by src.collectIsFocusedAsState()
    val p = LocalScaiPalette.current
    BasicTextField(
        value, onChange, modifier.fillMaxWidth().semantics { contentDescription = hint }, singleLine = true, textStyle = ScaiType.body.copy(color = p.ink),
        cursorBrush = SolidColor(p.accent), keyboardOptions = keyboard, keyboardActions = actions, visualTransformation = transformation, interactionSource = src,
    ) { field ->
        Row(
            Modifier.fillMaxWidth().well(Tokens.radiusControl.dp, on = focused).then(if (error) Modifier.background(p.bad.copy(alpha = .10f), RoundedCornerShape(Tokens.radiusControl.dp)) else Modifier)
                .heightIn(min = 46.dp).padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (icon != null) ScaiIcon(icon, null, Modifier.size(19.dp), tint = p.ink3)
            Box(Modifier.weight(1f)) { if (value.isEmpty()) Text(hint, style = ScaiType.body, color = p.ink3, maxLines = 1, overflow = TextOverflow.Ellipsis); field() }
            trailing?.invoke()
        }
    }
}

// ------------------------------------------------------------------------------------------------ dialogs

/** Dialog window: dims the page and grows its content in. A tap outside closes it. */
@Composable
fun DialogFrame(onDismiss: () -> Unit, content: @Composable () -> Unit) =
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        val scrim = LocalScaiPalette.current.scrim
        val window = (LocalView.current.parent as? DialogWindowProvider)?.window
        LaunchedEffect(window, scrim) { window?.setDimAmount(scrim.alpha) }
        FrozenWindowGuard.InstallInDialog()
        val shown = remember { MutableTransitionState(false).apply { targetState = true } }; val close by rememberUpdatedState(onDismiss)
        Box(
            // Only for a finger beside the sheet. As a button around the sheet it would take in all its text, and a screen reader would read the whole dialog as "Close".
            Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures { close() } }.safeDrawingPadding().imePadding().padding(18.dp),
            contentAlignment = Alignment.Center,
        ) { AnimatedVisibility(shown, enter = fadeIn(Motion.fade()) + scaleIn(Motion.plain(), initialScale = .94f)) { content() } }
    }

/**
 * The glass sheet inside a dialog. It scrolls when it is taller than the screen, unless [scroll] is off because it holds a list. The [footer] with the buttons stays
 * in view while the rest scrolls; in a low window or with very large text it scrolls too, because it would cover too much.
 */
@Composable
fun GlassSheet(
    modifier: Modifier = Modifier, maxWidth: Dp = 460.dp, padding: Dp = 22.dp, gap: Dp = 14.dp, scroll: Boolean = true, footer: (@Composable ColumnScope.() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit,
) = GlassSurface(modifier.widthIn(max = maxWidth).fillMaxWidth(), radius = Tokens.radiusHero.dp, kind = GlassKind.Sheet) {
    val rolling = if (scroll) Modifier.verticalScroll(rememberScrollState()) else Modifier; val rows = Arrangement.spacedBy(gap); val buttons = Arrangement.spacedBy(4.dp)
    if (footer == null) Column(Modifier.fillMaxWidth().then(rolling).padding(padding), verticalArrangement = rows, content = content)
    else if (LocalConfiguration.current.let { it.screenHeightDp < 540 * it.fontScale }) Column(Modifier.fillMaxWidth().then(rolling).padding(padding), verticalArrangement = rows) {
        content(); Column(Modifier.fillMaxWidth(), verticalArrangement = buttons, content = footer)
    }
    else Column(Modifier.fillMaxWidth()) {
        Column(Modifier.weight(1f, fill = false).fillMaxWidth().then(rolling).padding(padding, padding, padding, gap), verticalArrangement = rows, content = content)
        Hairline(Modifier.padding(horizontal = padding))
        Column(Modifier.fillMaxWidth().padding(start = padding, end = padding, top = gap, bottom = padding), verticalArrangement = buttons, content = footer)
    }
}

@Composable
fun GlassDialog(onDismiss: () -> Unit, maxWidth: Dp = 460.dp, padding: Dp = 22.dp, gap: Dp = 14.dp, scroll: Boolean = true, footer: (@Composable ColumnScope.() -> Unit)? = null, content: @Composable ColumnScope.() -> Unit) =
    DialogFrame(onDismiss) { GlassSheet(Modifier, maxWidth, padding, gap, scroll, footer, content) }

/** First row of a sheet: back (inside a second level), title, further buttons, close. */
@Composable
fun SheetHeader(title: String, onClose: () -> Unit, modifier: Modifier = Modifier, onBack: (() -> Unit)? = null, extra: @Composable RowScope.() -> Unit = {}) = Row(
    modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
) {
    if (onBack != null) GlassIconButton(Glyph.ChevronLeft, t("Back"), onBack, size = 36.dp)
    DialogTitle(title, Modifier.weight(1f))
    extra()
    GlassIconButton(Glyph.Close, t("Close"), onClose, size = 36.dp)
}

@Composable
fun DialogTitle(text: String, modifier: Modifier = Modifier) = Text(text, style = ScaiType.title, color = ScaiColors.TextPrimary, modifier = modifier.semantics { heading() })

/** Question, consequence, and a button that names the action. */
@Composable
fun ConfirmDialog(icon: Glyph, title: String, body: String, confirm: String, onConfirm: () -> Unit, onDismiss: () -> Unit, danger: Boolean = true, dismiss: String = t("Keep")) = GlassDialog(onDismiss, maxWidth = 400.dp) {
    GlassIcon(icon, tone = if (danger) Tone.Red else Tone.Blue, size = 52.dp)
    DialogTitle(title)
    Text(body, style = ScaiType.body, color = ScaiColors.TextSecondary)
    Column(Modifier.padding(top = 2.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        GlassButton(confirm, onConfirm, Modifier.fillMaxWidth(), icon = icon, kind = if (danger) ButtonKind.Danger else ButtonKind.Primary)
        GlassButton(dismiss, onDismiss, Modifier.fillMaxWidth(), kind = ButtonKind.Plain)
    }
}

/** Asks for one name. The button works once there is a name and [check] has nothing against it. */
@Composable
fun NameDialog(
    title: String, initial: String, hint: String, max: Int, onDone: (String) -> Unit, onDismiss: () -> Unit, note: String? = null,
    confirm: String = t("Save"), check: (String) -> String? = { null }, extra: @Composable ColumnScope.() -> Unit = {},
) = GlassDialog(onDismiss, maxWidth = 420.dp) {
    var text by remember { mutableStateOf(initial) }
    val problem = if (text.isBlank()) null else check(text.trim())
    val ready = text.isNotBlank() && problem == null
    DialogTitle(title)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        GlassTextField(text, { if (it.length <= max) text = it }, hint, keyboard = KeyboardOptions(imeAction = ImeAction.Done), actions = KeyboardActions(onDone = { if (ready) onDone(text.trim()) }), error = problem != null)
        if (problem != null) Text(t(problem), style = ScaiType.caption, color = ScaiColors.Bad, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
    }
    extra()
    if (note != null) Text(note, style = ScaiType.caption, color = ScaiColors.TextTertiary)
    Column(Modifier.padding(top = 2.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        GlassButton(confirm, { onDone(text.trim()) }, Modifier.fillMaxWidth(), kind = ButtonKind.Primary, enabled = ready)
        GlassButton(t("Cancel"), onDismiss, Modifier.fillMaxWidth(), kind = ButtonKind.Plain)
    }
}

/** List of values to choose from; the current one is marked and scrolled into view. */
@Composable
fun OptionPicker(title: String, options: List<Pair<String, String>>, selectedKey: String?, onPick: (String) -> Unit, onDismiss: () -> Unit, note: String? = null) =
    GlassDialog(onDismiss, maxWidth = 420.dp, padding = 0.dp, gap = 0.dp, scroll = false) {
        SheetHeader(title, onDismiss, Modifier.padding(start = 22.dp, end = 12.dp, top = 14.dp, bottom = 6.dp))
        if (note != null) Text(note, style = ScaiType.caption, color = ScaiColors.TextSecondary, modifier = Modifier.padding(start = 22.dp, end = 22.dp, bottom = 10.dp))
        val state = rememberLazyListState((options.indexOfFirst { it.first == selectedKey } - 3).coerceAtLeast(0))
        LazyColumn(Modifier.weight(1f, fill = false).heightIn(max = 460.dp), state, contentPadding = PaddingValues(start = 10.dp, end = 10.dp, bottom = 12.dp)) {
            items(options, key = { it.first }) { (key, label) ->
                val on = key == selectedKey
                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).then(if (on) Modifier.background(LocalScaiPalette.current.accentSoft) else Modifier)
                        .selectable(on, role = Role.RadioButton) { onPick(key) }.heightIn(min = 48.dp).padding(horizontal = 14.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(label, style = if (on) ScaiType.headline else ScaiType.body, color = if (on) ScaiColors.Accent else ScaiColors.TextPrimary, modifier = Modifier.weight(1f))
                    if (on) ScaiIcon(Glyph.Check, null, Modifier.size(20.dp), tint = ScaiColors.Accent)
                }
            }
        }
    }

/** Pressable card or picture: shrinks a little under the finger. */
@Composable
fun PressableBox(onClick: () -> Unit, modifier: Modifier = Modifier, radius: Dp = Tokens.radiusCard.dp, onClickLabel: String? = null, content: @Composable BoxScope.() -> Unit) {
    val src = remember { MutableInteractionSource() }
    Box(modifier.touchFeedback(src, Tokens.pressCard, radius).clip(RoundedCornerShape(radius)).clickable(src, null, role = Role.Button, onClickLabel = onClickLabel, onClick = onClick), content = content)
}

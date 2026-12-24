package app.scai.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.scai.ui.glass.GlassSurface
import app.scai.ui.glass.GlassTone
import app.scai.ui.glass.pressScale
import app.scai.ui.t
import app.scai.ui.theme.LocalScaiUi
import app.scai.ui.theme.Motion
import app.scai.ui.theme.ScaiColors
import app.scai.ui.theme.ScaiType

@Composable
fun haptic(): () -> Unit {
    val h = LocalHapticFeedback.current
    val on = LocalScaiUi.current.haptics
    return { if (on) h.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
}

@Composable
fun GlassButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    icon: ImageVector? = null,
    tint: Color? = null,
    enabled: Boolean = true,
    prominent: Boolean = false,
) {
    val src = remember { MutableInteractionSource() }
    val tap = haptic()
    GlassSurface(
        modifier = modifier.pressScale(src).heightIn(min = 46.dp).graphicsLayer { alpha = if (enabled) 1f else 0.45f },
        shape = RoundedCornerShape(23.dp),
        tone = if (prominent) GlassTone.Tinted else GlassTone.Regular,
        tint = tint ?: if (prominent) Color(0xFF2C2C34) else null,
        elevation = 10.dp,
    ) {
        Row(
            Modifier
                .clickable(src, null, enabled = enabled, role = Role.Button) { tap(); onClick() }
                .padding(horizontal = 18.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center,
        ) {
            if (icon != null) { Icon(icon, null, Modifier.size(18.dp), tint = ScaiColors.TextPrimary); Spacer(Modifier.width(8.dp)) }
            Text(text, style = ScaiType.headline, color = ScaiColors.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
fun GlassIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    size: Dp = 44.dp,
    active: Boolean = false,
    activeColor: Color = ScaiColors.Accent,
    enabled: Boolean = true,
) {
    val src = remember { MutableInteractionSource() }
    val tap = haptic()
    val c by animateColorAsState(if (active) activeColor else ScaiColors.TextPrimary, Motion.plain(), label = "icon")
    GlassSurface(
        modifier = modifier.size(size).pressScale(src, 0.88f).graphicsLayer { alpha = if (enabled) 1f else 0.4f },
        shape = CircleShape, tone = if (active) GlassTone.Tinted else GlassTone.Regular, elevation = 8.dp,
        sampleBackdrop = false, // many of these sit over live view; see GlassSurface
    ) {
        Box(
            Modifier.fillMaxSizeCompat().clickable(src, null, enabled = enabled, role = Role.Button) { tap(); onClick() }
                .semantics { this.contentDescription = contentDescription; stateDescription = if (active) "On" else "Off" },
            contentAlignment = Alignment.Center,
        ) { Icon(icon, null, Modifier.size(size * 0.48f), tint = c) }
    }
}

private fun Modifier.fillMaxSizeCompat() = this.then(Modifier.fillMaxWidth().fillMaxHeight())

@Composable
fun GlassChip(text: String, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, icon: ImageVector? = null) {
    val src = remember { MutableInteractionSource() }
    val tap = haptic()
    val bg by animateColorAsState(if (selected) Color.White.copy(alpha = 0.92f) else Color.White.copy(alpha = 0.08f), Motion.plain(), label = "chip")
    val fg by animateColorAsState(if (selected) ScaiColors.Black else ScaiColors.TextPrimary, Motion.plain(), label = "chipfg")
    Row(
        modifier
            .pressScale(src)
            .clip(RoundedCornerShape(18.dp))
            .background(bg)
            .clickable(src, null, role = Role.Checkbox) { tap(); onClick() }
            .semantics { stateDescription = if (selected) "Selected" else "Not selected" }
            .padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) { Icon(icon, null, Modifier.size(16.dp), tint = fg); Spacer(Modifier.width(6.dp)) }
        Text(text, style = ScaiType.caption, color = fg, maxLines = 1)
    }
}

/** Segmented control whose selection pill morphs between segments with a spring. */
@Composable
fun GlassSegmented(options: List<String>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier = Modifier) {
    var widthPx by remember { mutableIntStateOf(0) }
    val density = LocalDensity.current
    val segW = if (options.isEmpty()) 0.dp else with(density) { (widthPx / options.size).toDp() }
    val x by animateDpAsState(segW * selected, Motion.spring(), label = "seg")
    val tap = haptic()
    GlassSurface(modifier.height(40.dp), shape = RoundedCornerShape(20.dp), tone = GlassTone.Regular, elevation = 6.dp) {
        Box(Modifier.fillMaxWidth().onSizeChanged { widthPx = it.width }) {
            Box(Modifier.offset(x = x).width(segW).fillMaxHeight().padding(3.dp).clip(RoundedCornerShape(17.dp)).background(Color.White.copy(alpha = 0.9f)))
            Row(Modifier.fillMaxWidth().fillMaxHeight()) {
                options.forEachIndexed { i, label ->
                    val fg by animateColorAsState(if (i == selected) ScaiColors.Black else ScaiColors.TextSecondary, Motion.plain(), label = "segfg")
                    Box(
                        Modifier.weight(1f).fillMaxHeight().clip(RoundedCornerShape(17.dp))
                            .clickable(role = Role.Tab) { if (i != selected) { tap(); onSelect(i) } }
                            .semantics { stateDescription = if (i == selected) "Selected" else "" },
                        contentAlignment = Alignment.Center,
                    ) { Text(label, style = ScaiType.caption, color = fg, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                }
            }
        }
    }
}

/** Liquid switch: the thumb stretches while travelling, like a drop of glass. */
@Composable
fun LiquidSwitch(checked: Boolean, onChange: (Boolean) -> Unit, enabled: Boolean = true, accent: Color = ScaiColors.Good) {
    val p by animateFloatAsState(if (checked) 1f else 0f, Motion.bouncy(), label = "sw")
    val track by animateColorAsState(if (checked) accent else Color.White.copy(alpha = 0.16f), Motion.plain(), label = "swt")
    val tap = haptic()
    Canvas(
        Modifier.size(52.dp, 32.dp).clip(RoundedCornerShape(16.dp))
            .clickable(enabled = enabled, role = Role.Switch) { tap(); onChange(!checked) }
            .semantics { stateDescription = if (checked) "On" else "Off" }
            .graphicsLayer { alpha = if (enabled) 1f else 0.4f },
    ) {
        drawRoundRect(track, cornerRadius = CornerRadius(size.height / 2))
        val stretch = 1f + 0.35f * (1f - kotlin.math.abs(p - 0.5f) * 2f)
        val r = size.height / 2 - 3.dp.toPx()
        val w = r * 2 * stretch
        val x = 3.dp.toPx() + (size.width - 6.dp.toPx() - w) * p
        drawRoundRect(Color.White, Offset(x, 3.dp.toPx()), Size(w, r * 2), CornerRadius(r))
    }
}

@Composable
fun SectionHeader(text: String, modifier: Modifier = Modifier, trailing: @Composable RowScope.() -> Unit = {}) {
    Row(modifier.fillMaxWidth().padding(start = 6.dp, end = 6.dp, top = 18.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text.uppercase(), style = ScaiType.label, color = ScaiColors.TextTertiary, modifier = Modifier.weight(1f))
        trailing()
    }
}

/** A grouped glass card containing rows separated by hairlines. */
@Composable
fun GlassCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    GlassSurface(modifier.fillMaxWidth(), shape = RoundedCornerShape(22.dp), tone = GlassTone.Regular, elevation = 6.dp) {
        Column(Modifier.padding(vertical = 4.dp), content = content)
    }
}

@Composable
fun Hairline() = Box(Modifier.fillMaxWidth().padding(start = 16.dp).height(0.5.dp).background(ScaiColors.Line))

@Composable
fun SettingRow(
    title: String,
    subtitle: String? = null,
    icon: ImageVector? = null,
    onClick: (() -> Unit)? = null,
    trailing: @Composable RowScope.() -> Unit = { if (onClick != null) Icon(Icons.Rounded.ChevronRight, null, tint = ScaiColors.TextTertiary) },
) {
    Row(
        Modifier.fillMaxWidth().then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Box(Modifier.size(30.dp).clip(RoundedCornerShape(9.dp)).background(Color.White.copy(alpha = 0.1f)), contentAlignment = Alignment.Center) {
                Icon(icon, null, Modifier.size(18.dp), tint = ScaiColors.TextPrimary)
            }
            Spacer(Modifier.width(12.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(title, style = ScaiType.body, color = ScaiColors.TextPrimary)
            if (subtitle != null) Text(subtitle, style = ScaiType.caption, color = ScaiColors.TextSecondary)
        }
        Spacer(Modifier.width(8.dp))
        trailing()
    }
}

@Composable
fun ToggleRow(title: String, checked: Boolean, onChange: (Boolean) -> Unit, subtitle: String? = null, icon: ImageVector? = null, enabled: Boolean = true) =
    SettingRow(title, subtitle, icon, onClick = if (enabled) ({ onChange(!checked) }) else null) { LiquidSwitch(checked, onChange, enabled) }

@Composable
fun SliderRow(title: String, value: Float, range: ClosedFloatingPointRange<Float>, valueLabel: String, onChange: (Float) -> Unit, steps: Int = 0) {
    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, style = ScaiType.body, color = ScaiColors.TextPrimary, modifier = Modifier.weight(1f))
            Text(valueLabel, style = ScaiType.mono, color = ScaiColors.TextSecondary)
        }
        Slider(value, onChange, valueRange = range, steps = steps,
            colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = Color.White.copy(alpha = 0.85f), inactiveTrackColor = Color.White.copy(alpha = 0.15f)))
    }
}

@Composable
fun StatusPill(text: String, color: Color, modifier: Modifier = Modifier, icon: ImageVector? = null) {
    Row(
        modifier.clip(RoundedCornerShape(12.dp)).background(color.copy(alpha = 0.18f)).padding(horizontal = 9.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) { Icon(icon, null, Modifier.size(12.dp), tint = color); Spacer(Modifier.width(4.dp)) }
        else { Box(Modifier.size(6.dp).clip(CircleShape).background(color)); Spacer(Modifier.width(6.dp)) }
        Text(text, style = ScaiType.caption, color = color, maxLines = 1)
    }
}

@Composable
fun LiquidProgress(progress: Float, modifier: Modifier = Modifier, color: Color = Color.White, indeterminate: Boolean = false) {
    val p by animateFloatAsState(progress.coerceIn(0f, 1f), Motion.gentle(), label = "progress")
    Canvas(modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp))) {
        drawRect(Color.White.copy(alpha = 0.12f))
        if (!indeterminate) {
            drawRoundRect(Brush.horizontalGradient(listOf(color.copy(alpha = 0.6f), color)), size = Size(size.width * p, size.height), cornerRadius = CornerRadius(size.height / 2))
        }
    }
}

@Composable
fun EmptyState(icon: ImageVector, title: String, body: String, modifier: Modifier = Modifier, action: @Composable () -> Unit = {}) {
    Column(modifier.fillMaxWidth().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(64.dp).clip(CircleShape).background(Color.White.copy(alpha = 0.07f)), contentAlignment = Alignment.Center) {
            Icon(icon, null, Modifier.size(30.dp), tint = ScaiColors.TextSecondary)
        }
        Spacer(Modifier.height(14.dp))
        Text(title, style = ScaiType.headline, color = ScaiColors.TextPrimary)
        Spacer(Modifier.height(6.dp))
        Text(body, style = ScaiType.body, color = ScaiColors.TextSecondary, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        Spacer(Modifier.height(16.dp))
        action()
    }
}

/** Shows why a control is unavailable instead of pretending it works. */
@Composable
fun UnavailableNote(text: String, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Color.White.copy(alpha = 0.05f)).padding(12.dp), verticalAlignment = Alignment.Top) {
        Icon(Icons.Rounded.Lock, null, Modifier.size(16.dp), tint = ScaiColors.TextTertiary)
        Spacer(Modifier.width(8.dp))
        Text(text, style = ScaiType.caption, color = ScaiColors.TextSecondary)
    }
}

/** Modal option picker presented as a floating glass sheet. */
@Composable
fun OptionPicker(
    title: String,
    options: List<Pair<String, String>>,
    selectedKey: String?,
    onPick: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        AnimatedVisibility(true, enter = fadeIn() + scaleIn(initialScale = 0.92f), exit = fadeOut() + scaleOut()) {
            GlassSurface(Modifier.widthIn(max = 420.dp).fillMaxWidth(0.9f).heightIn(max = 560.dp), shape = RoundedCornerShape(30.dp), tone = GlassTone.Thick) {
                Column(Modifier.padding(vertical = 14.dp)) {
                    Text(title, style = ScaiType.title, color = ScaiColors.TextPrimary, modifier = Modifier.padding(horizontal = 22.dp, vertical = 8.dp))
                    val state = rememberLazyListState(initialFirstVisibleItemIndex = options.indexOfFirst { it.first == selectedKey }.coerceAtLeast(0).let { (it - 3).coerceAtLeast(0) })
                    LazyColumn(state = state) {
                        items(options, key = { it.first }) { (key, label) ->
                            val sel = key == selectedKey
                            Row(
                                Modifier.fillMaxWidth().clickable { onPick(key) }.padding(horizontal = 22.dp, vertical = 13.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(label, style = if (sel) ScaiType.value else ScaiType.body, color = if (sel) ScaiColors.Accent else ScaiColors.TextPrimary, modifier = Modifier.weight(1f))
                                if (sel) Icon(Icons.Rounded.Check, null, tint = ScaiColors.Accent)
                            }
                        }
                    }
                    Text(t("Cancel"), style = ScaiType.headline, color = ScaiColors.TextSecondary,
                        modifier = Modifier.fillMaxWidth().clickable(onClick = onDismiss).padding(16.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                }
            }
        }
    }
}

fun Modifier.ifTrue(cond: Boolean, block: Modifier.() -> Modifier): Modifier = if (cond) block() else this

package app.scai.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.ui.text.TextStyle
import app.scai.ui.theme.LocalScaiUi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.scai.core.camera.FocusState
import app.scai.domain.Availability
import app.scai.domain.ControlKind
import app.scai.domain.PhotoControl
import app.scai.domain.PhotoSetting
import app.scai.ui.glass.GlassSurface
import app.scai.ui.glass.GlassTone
import app.scai.ui.screens.PhotoControlActions
import app.scai.ui.t
import app.scai.ui.theme.Motion
import app.scai.ui.theme.ScaiColors
import app.scai.ui.theme.ScaiType

/**
 * A camera value that rolls like a dial when it changes: up when the new value is later in the
 * camera's list ([order]), down when earlier. Animates only on change; a plain cross-fade when
 * motion is reduced.
 */
@Composable
fun RollingValue(text: String, order: Int, style: TextStyle, color: Color, modifier: Modifier = Modifier) {
    val reduce = LocalScaiUi.current.reduceMotion
    AnimatedContent(
        targetState = text to order,
        transitionSpec = {
            val up = targetState.second >= initialState.second
            if (reduce) fadeIn(snap()) togetherWith fadeOut(snap())
            else (slideInVertically(spring(0.8f, Spring.StiffnessMedium)) { h -> if (up) h * 3 / 4 else -h * 3 / 4 } + fadeIn(spring(stiffness = Spring.StiffnessMedium))) togetherWith
                (slideOutVertically(spring(0.8f, Spring.StiffnessMedium)) { h -> if (up) -h * 3 / 4 else h * 3 / 4 } + fadeOut(spring(stiffness = Spring.StiffnessMediumLow))) using
                SizeTransform(clip = true)
        },
        contentKey = { it.first },
        label = "rolling",
        modifier = modifier,
    ) { (t, _) -> Text(t, style = style, color = color, maxLines = 1, overflow = TextOverflow.Ellipsis) }
}

/** Position of the control's current value in the camera's own list (direction for [RollingValue]). */
fun valueOrder(c: PhotoControl): Int = c.prop.options.indexOfFirst { it.key == c.prop.currentKey }

/** Settings on the monitor's exposure strip, in the order a camera operator reads them. */
val ExposureStripSettings = listOf(
    PhotoSetting.EXPOSURE_MODE, PhotoSetting.SHUTTER, PhotoSetting.APERTURE, PhotoSetting.EXPOSURE_COMP, PhotoSetting.ISO,
    PhotoSetting.EXPOSURE_INDEX, PhotoSetting.WHITE_BALANCE, PhotoSetting.FOCUS_MODE, PhotoSetting.METERING, PhotoSetting.DRO,
    PhotoSetting.DRIVE_MODE,
)

/**
 * Phase 11 custom control layout: the strip settings from a saved list of [PhotoSetting] names.
 * Null (never customised) → [ExposureStripSettings]. Unknown names are ignored; an empty saved list
 * stays empty (the user removed every cell).
 */
fun stripLayoutOf(saved: List<String>?): List<PhotoSetting> =
    saved?.mapNotNull { n -> PhotoSetting.entries.firstOrNull { it.name == n } }?.distinct() ?: ExposureStripSettings

/** Short strip label (full titles are used in the adjustment panel). */
fun stripLabel(s: PhotoSetting): String = when (s) {
    PhotoSetting.EXPOSURE_MODE -> "MODE"
    PhotoSetting.SHUTTER -> "SHUTTER"
    PhotoSetting.APERTURE -> "APERTURE"
    PhotoSetting.EXPOSURE_COMP -> "EV"
    PhotoSetting.ISO -> "ISO"
    PhotoSetting.EXPOSURE_INDEX -> "EI"
    PhotoSetting.WHITE_BALANCE -> "WB"
    PhotoSetting.FOCUS_MODE -> "FOCUS"
    PhotoSetting.METERING -> "METERING"
    PhotoSetting.DRO -> "DRO"
    PhotoSetting.DRIVE_MODE -> "DRIVE"
    else -> s.title.uppercase()
}

/** Panel title: "Shooting mode" is Sony's name for the exposure mode (P/A/S/M). */
fun panelTitle(s: PhotoSetting): String = if (s == PhotoSetting.EXPOSURE_MODE) "Shooting mode" else s.title

/** Value as shown on the strip; ISO Auto and Kelvin white balance are made explicit. */
fun stripValue(c: PhotoControl, kelvin: PhotoControl?): String = when {
    c.setting == PhotoSetting.ISO && c.isAuto -> "AUTO"
    c.setting == PhotoSetting.WHITE_BALANCE && kelvin != null && kelvin.availability != Availability.INACTIVE -> kelvin.prop.valueLabel
    else -> c.prop.valueLabel
}

/**
 * The camera's exposure, colour and focus state at a glance. Every cell is the camera's reported
 * value; tapping one opens its adjustment panel. Read-only settings show a lock, settings not in
 * effect are dimmed, pending changes show a spinner, and the open setting is highlighted.
 */
@Composable
fun ExposureStrip(
    controls: List<PhotoControl>, pending: Set<String>, open: PhotoSetting?, focus: FocusState,
    onOpen: (PhotoSetting) -> Unit, modifier: Modifier = Modifier, layout: List<PhotoSetting> = ExposureStripSettings,
) {
    val cells = layout.mapNotNull { s -> controls.firstOrNull { it.setting == s } }
    if (cells.isEmpty()) return
    val kelvin = controls.firstOrNull { it.setting == PhotoSetting.COLOR_TEMP }
    // Thick: camera values must stay readable over bright parts of the picture.
    GlassSurface(modifier, shape = RoundedCornerShape(20.dp), tone = GlassTone.Thick, elevation = 8.dp) {
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 4.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            cells.forEachIndexed { i, c ->
                if (i > 0) Box(Modifier.width(1.dp).height(26.dp).background(ScaiColors.Line))
                StripCell(c, stripValue(c, kelvin), if (c.setting == PhotoSetting.WHITE_BALANCE && kelvin != null) valueOrder(kelvin) else valueOrder(c),
                    c.code in pending, open == c.setting,
                    focusDot = if (c.setting == PhotoSetting.FOCUS_MODE) focus else null) { onOpen(c.setting) }
            }
        }
    }
}

@Composable
private fun StripCell(c: PhotoControl, value: String, order: Int, busy: Boolean, selected: Boolean, focusDot: FocusState?, onClick: () -> Unit) {
    val bg by animateColorAsState(if (selected) Color.White.copy(alpha = 0.16f) else Color.Transparent, Motion.plain(), label = "cell")
    val dim = c.availability == Availability.INACTIVE
    Column(
        Modifier.clip(RoundedCornerShape(14.dp)).background(bg)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = "${c.setting.title}: $value"; this.selected = selected
                stateDescription = when (c.availability) { Availability.READ_ONLY -> "Read-only"; Availability.INACTIVE -> "Not in effect"; else -> "Adjustable" } }
            .graphicsLayer { alpha = if (dim) 0.45f else 1f }
            .padding(horizontal = 10.dp, vertical = 5.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(t(stripLabel(c.setting)), style = ScaiType.label, color = if (selected) ScaiColors.Accent else ScaiColors.TextTertiary, maxLines = 1)
            if (c.availability == Availability.READ_ONLY) { Spacer(Modifier.width(3.dp)); Icon(Icons.Rounded.Lock, null, Modifier.size(9.dp), tint = ScaiColors.TextTertiary) }
            if (busy) { Spacer(Modifier.width(4.dp)); CircularProgressIndicator(Modifier.size(9.dp), strokeWidth = 1.2.dp, color = ScaiColors.Accent) }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            focusDot?.let { f ->
                val col = when (f) { FocusState.FOCUSED -> ScaiColors.Good; FocusState.FOCUSING -> ScaiColors.Accent; FocusState.FAILED -> ScaiColors.Rec; FocusState.IDLE -> ScaiColors.TextTertiary }
                Box(Modifier.size(6.dp).clip(CircleShape).background(col)); Spacer(Modifier.width(4.dp))
            }
            RollingValue(value, order, ScaiType.value, ScaiColors.TextPrimary)
        }
    }
}

/**
 * Adjustment panel for one camera setting (ISO, aperture, shutter, EV, EI, white balance, focus
 * mode, metering, DRO, drive, shooting mode…). Scales show the camera's own values on a ruler
 * (tap a value, or step with ‹ ›); modes show the camera's own values as grouped choices. Changes
 * are confirmed by the camera before the value updates (busy spinner meanwhile).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AdjustmentPanel(
    c: PhotoControl, busy: Boolean, error: String?, actions: PhotoControlActions, onClose: () -> Unit,
    modifier: Modifier = Modifier, kelvin: PhotoControl? = null,
) {
    GlassSurface(modifier.widthIn(max = 620.dp).fillMaxWidth(), shape = RoundedCornerShape(26.dp), tone = GlassTone.Thick, elevation = 14.dp) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(t(panelTitle(c.setting)).uppercase(), style = ScaiType.label, color = ScaiColors.TextTertiary)
                        if (c.availability == Availability.READ_ONLY) { Spacer(Modifier.width(4.dp)); Icon(Icons.Rounded.Lock, t("Read-only"), Modifier.size(11.dp), tint = ScaiColors.TextTertiary) }
                        if (busy) { Spacer(Modifier.width(6.dp)); CircularProgressIndicator(Modifier.size(11.dp), strokeWidth = 1.5.dp, color = ScaiColors.Accent) }
                    }
                    RollingValue(if (c.setting == PhotoSetting.ISO && c.isAuto) "ISO AUTO" else c.prop.valueLabel, valueOrder(c), ScaiType.display,
                        if (c.adjustable) ScaiColors.TextPrimary else ScaiColors.TextTertiary)
                }
                if (c.autoOption != null && c.setting.kind == ControlKind.SCALE) { GlassChip(t("Auto"), c.isAuto, { actions.auto(c, !c.isAuto) }); Spacer(Modifier.width(8.dp)) }
                GlassIconButton(Icons.Rounded.Close, t("Close"), onClose, size = 36.dp)
            }
            Spacer(Modifier.height(8.dp))
            when {
                !c.adjustable -> {}
                c.setting.kind == ControlKind.SCALE && c.scale.isNotEmpty() -> ValueRuler(c, busy, actions)
                c.setting.kind == ControlKind.SCALE && c.prop.stepOnly -> StepRow(c, busy, actions)
                else -> Column(Modifier.heightIn(max = 260.dp).verticalScroll(rememberScrollState())) {
                    c.groups.forEach { g ->
                        if (g.title.isNotEmpty() && c.groups.size > 1) Text(t(g.title), style = ScaiType.caption, color = ScaiColors.TextTertiary, modifier = Modifier.padding(top = 6.dp, bottom = 4.dp))
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            g.options.forEach { o -> GlassChip(o.label, o.key == c.prop.currentKey, { if (!busy) actions.select(c, o.key) }) }
                        }
                    }
                }
            }
            // White balance: Kelvin is part of the same decision, so it is adjustable here too.
            if (c.setting == PhotoSetting.WHITE_BALANCE && kelvin != null && kelvin.adjustable && kelvin.scale.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                Text(t("Colour temperature") + " · " + kelvin.prop.valueLabel, style = ScaiType.caption, color = ScaiColors.TextSecondary)
                ValueRuler(kelvin, busy, actions)
            }
            c.note?.let { Text(t(it), style = ScaiType.caption, color = ScaiColors.TextSecondary, modifier = Modifier.padding(top = 8.dp)) }
            error?.let {
                Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.ErrorOutline, null, Modifier.size(14.dp), tint = ScaiColors.Rec); Spacer(Modifier.width(4.dp))
                    Text(it, style = ScaiType.caption, color = ScaiColors.Rec)
                }
            }
            if (c.notOffered.isNotEmpty()) Text(t("Not offered by this camera: %s", c.notOffered.map { n -> t(n) }.joinToString(", ")),
                style = ScaiType.caption, color = ScaiColors.TextTertiary, modifier = Modifier.padding(top = 6.dp))
        }
    }
}

/**
 * The camera's own values on a horizontal ruler. Scrolling only browses; a value is sent to the
 * camera only on a tap or a ‹ › step, so a fling never fires a burst of camera commands.
 */
@Composable
private fun ValueRuler(c: PhotoControl, busy: Boolean, actions: PhotoControlActions) {
    val state = rememberLazyListState()
    LaunchedEffect(c.code, c.index) { if (c.index >= 0) state.animateScrollToItem((c.index - 2).coerceAtLeast(0)) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        GlassIconButton(Icons.Rounded.ChevronLeft, t("Previous value"), { actions.step(c, -1) }, size = 38.dp, enabled = c.canPrev && !busy)
        LazyRow(Modifier.weight(1f).padding(horizontal = 6.dp), state = state) {
            itemsIndexed(c.scale, key = { _, o -> o.key }) { i, o ->
                val sel = i == c.index
                // The selection pill fades between values instead of jumping.
                val pill by animateColorAsState(if (sel) Color.White.copy(alpha = 0.92f) else Color.Transparent, Motion.plain(), label = "pill")
                Column(
                    Modifier.width(66.dp).clip(RoundedCornerShape(12.dp))
                        .background(pill)
                        .clickable(enabled = !busy && !sel, role = Role.Button) { actions.select(c, o.key) }
                        .semantics { selected = sel }
                        .padding(vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(Modifier.width(if (sel) 2.dp else 1.dp).height(if (sel) 10.dp else 6.dp).background(if (sel) ScaiColors.Black else ScaiColors.TextTertiary))
                    Spacer(Modifier.height(4.dp))
                    Text(o.label, style = ScaiType.caption.copy(fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium),
                        color = if (sel) ScaiColors.Black else ScaiColors.TextSecondary, maxLines = 1)
                }
            }
        }
        GlassIconButton(Icons.Rounded.ChevronRight, t("Next value"), { actions.step(c, 1) }, size = 38.dp, enabled = c.canNext && !busy)
    }
}

/** Older bodies only accept relative changes: no value list, just ‹ ›. */
@Composable
private fun StepRow(c: PhotoControl, busy: Boolean, actions: PhotoControlActions) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        GlassIconButton(Icons.Rounded.ChevronLeft, t("Previous value"), { actions.step(c, -1) }, size = 44.dp, enabled = c.canPrev && !busy)
        Text(t("The camera accepts only one step at a time"), style = ScaiType.caption, color = ScaiColors.TextSecondary, modifier = Modifier.weight(1f))
        GlassIconButton(Icons.Rounded.ChevronRight, t("Next value"), { actions.step(c, 1) }, size = 44.dp, enabled = c.canNext && !busy)
    }
}

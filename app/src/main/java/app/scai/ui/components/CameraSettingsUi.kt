package app.scai.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.SizeTransform
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.scai.core.camera.FocusState
import app.scai.domain.Availability
import app.scai.domain.ControlKind
import app.scai.domain.PhotoControl
import app.scai.domain.PhotoSetting
import app.scai.ui.glass.GlassKind
import app.scai.ui.glass.GlassSurface
import app.scai.ui.icons.Glyph
import app.scai.ui.icons.ScaiIcon
import app.scai.ui.screens.PhotoControlActions
import app.scai.ui.cameraValue
import app.scai.ui.t
import app.scai.ui.theme.LocalScaiPalette
import app.scai.ui.theme.LocalScaiUi
import app.scai.ui.theme.Motion
import app.scai.ui.theme.ScaiColors
import app.scai.ui.theme.ScaiType

/**
 * A camera value that rolls like a dial when it changes: up when the new value is later in the
 * camera's list ([order]), down when earlier. Animates only on change; no movement when motion is reduced.
 */
@Composable
fun RollingValue(text: String, order: Int, style: TextStyle, color: Color, modifier: Modifier = Modifier) {
    val reduce = LocalScaiUi.current.reduceMotion
    AnimatedContent(
        targetState = text to order,
        transitionSpec = {
            val up = targetState.second >= initialState.second
            if (reduce) fadeIn(snap()) togetherWith fadeOut(snap())
            else (slideInVertically(Motion.value()) { h -> if (up) h * 3 / 4 else -h * 3 / 4 } + fadeIn(Motion.fade())) togetherWith
                (slideOutVertically(Motion.value()) { h -> if (up) -h * 3 / 4 else h * 3 / 4 } + fadeOut(Motion.fade())) using
                SizeTransform(clip = true)
        },
        contentKey = { it.first },
        label = "rolling",
        modifier = modifier,
    ) { (t, _) ->
        // Figures of equal width also widen the hyphen: "AF-C" and other words are set normally.
        val words = t.none { it.isDigit() }
        Text(t, style = if (words) style.copy(fontFeatureSettings = null) else style, color = color, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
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
 * The strip settings from a saved list of [PhotoSetting] names. Null (never customised) → [ExposureStripSettings].
 * Unknown names are ignored; an empty saved list stays empty (the user removed every cell).
 */
fun stripLayoutOf(saved: List<String>?): List<PhotoSetting> =
    saved?.mapNotNull { n -> PhotoSetting.entries.firstOrNull { it.name == n } }?.distinct() ?: ExposureStripSettings

/** Short strip label (full titles are used in the adjustment panel). */
private fun stripLabel(s: PhotoSetting): String = when (s) {
    PhotoSetting.EXPOSURE_MODE -> "Mode"
    PhotoSetting.SHUTTER -> "Shutter"
    PhotoSetting.APERTURE -> "Aperture"
    PhotoSetting.EXPOSURE_COMP -> "EV"
    PhotoSetting.ISO -> "ISO"
    PhotoSetting.EXPOSURE_INDEX -> "EI"
    PhotoSetting.WHITE_BALANCE -> "WB"
    PhotoSetting.FOCUS_MODE -> "Focus"
    PhotoSetting.METERING -> "Metering"
    PhotoSetting.DRO -> "DRO"
    PhotoSetting.DRIVE_MODE -> "Drive"
    else -> s.title
}

/** Panel title: "Shooting mode" is Sony's name for the exposure mode (P/A/S/M). */
fun panelTitle(s: PhotoSetting): String = if (s == PhotoSetting.EXPOSURE_MODE) "Shooting mode" else s.title

/** Value as shown on the strip; ISO Auto and Kelvin white balance are made explicit. */
fun stripValue(c: PhotoControl, kelvin: PhotoControl?): String = when {
    c.setting == PhotoSetting.ISO && c.isAuto -> "AUTO"
    c.setting == PhotoSetting.WHITE_BALANCE && kelvin != null && kelvin.availability != Availability.INACTIVE -> kelvin.prop.valueLabel
    else -> c.prop.valueLabel
}

/** The value in full, as Sony cameras write it. */
fun displayValue(c: PhotoControl): String = if (c.setting == PhotoSetting.ISO && c.isAuto) "ISO AUTO" else c.prop.valueLabel

@Composable
fun availabilityText(a: Availability): String = when (a) { Availability.READ_ONLY -> t("Read-only"); Availability.INACTIVE -> t("Not in effect"); else -> t("Adjustable") }

/**
 * The camera's exposure, colour and focus state at a glance. Every cell is the camera's reported
 * value; tapping one opens its adjustment panel. Read-only settings show a lock, settings not in
 * effect are dimmed, pending changes show a spinner, and the open setting is highlighted.
 */
@Composable
fun ExposureStrip(
    controls: List<PhotoControl>, pending: Set<String>, open: PhotoSetting?, focus: FocusState,
    onOpen: (PhotoSetting) -> Unit, modifier: Modifier = Modifier, layout: List<PhotoSetting> = ExposureStripSettings, overPicture: Boolean = true,
) {
    val cells = layout.mapNotNull { s -> controls.firstOrNull { it.setting == s } }
    if (cells.isEmpty()) return
    val kelvin = controls.firstOrNull { it.setting == PhotoSetting.COLOR_TEMP }
    GlassSurface(modifier, radius = 22.dp, kind = GlassKind.Overlay, blur = overPicture, still = true) {
        val scroll = rememberScrollState()
        Row(Modifier.fadeEnds(scroll).horizontalScroll(scroll).padding(5.dp), verticalAlignment = Alignment.CenterVertically) {
            cells.forEach { c ->
                StripCell(c, cameraValue(stripValue(c, kelvin)), if (c.setting == PhotoSetting.WHITE_BALANCE && kelvin != null) valueOrder(kelvin) else valueOrder(c),
                    c.code in pending, open == c.setting,
                    focusDot = if (c.setting == PhotoSetting.FOCUS_MODE) focus else null) { onOpen(c.setting) }
            }
        }
    }
}

@Composable
private fun StripCell(c: PhotoControl, value: String, order: Int, busy: Boolean, selected: Boolean, focusDot: FocusState?, onClick: () -> Unit) {
    val p = LocalScaiPalette.current
    val fill by animateColorAsState(if (selected) p.accent.copy(alpha = .24f) else Color.Transparent, Motion.fade(), label = "cell")
    val dim = c.availability == Availability.INACTIVE
    val title = t(c.setting.title); val state = availabilityText(c.availability)
    Column(
        Modifier.clip(RoundedCornerShape(17.dp)).background(fill)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = "$title: $value"; this.selected = selected; stateDescription = state }
            .graphicsLayer { alpha = if (dim) 0.45f else 1f; compositingStrategy = CompositingStrategy.ModulateAlpha }
            .widthIn(min = 54.dp).heightIn(min = 50.dp).padding(horizontal = 10.dp, vertical = 3.dp),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(1.dp, Alignment.CenterVertically),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(t(stripLabel(c.setting)), style = ScaiType.label, fontSize = 10.5.sp, lineHeight = 13.sp, color = if (selected) p.accentLit else p.ink2, maxLines = 1)
            if (c.availability == Availability.READ_ONLY) ScaiIcon(Glyph.Lock, null, Modifier.size(10.dp), tint = p.ink3)
            if (busy) Spinner(size = 9.dp)
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
            focusDot?.let { Box(Modifier.size(6.dp).background(focusColor(it), CircleShape)) }
            RollingValue(value, order, ScaiType.value, p.ink)
        }
    }
}

@Composable
fun focusColor(f: FocusState): Color = when (f) {
    FocusState.FOCUSED -> ScaiColors.Good; FocusState.FOCUSING -> ScaiColors.Accent; FocusState.FAILED -> ScaiColors.Bad; FocusState.IDLE -> ScaiColors.TextTertiary
}

/** [AdjustmentContent] as a panel that floats over live view. */
@Composable
fun AdjustmentPanel(
    c: PhotoControl, busy: Boolean, error: String?, actions: PhotoControlActions, onClose: () -> Unit,
    modifier: Modifier = Modifier, kelvin: PhotoControl? = null,
) = GlassSurface(modifier.widthIn(max = 620.dp).fillMaxWidth(), radius = 26.dp, kind = GlassKind.Panel) {
    Column(Modifier.verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 14.dp, top = 12.dp, bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) { AdjustmentContent(c, busy, error, actions, onClose, kelvin) }
}

/**
 * Adjusts one camera setting (ISO, aperture, shutter, EV, white balance, focus mode, drive, shooting mode…). Scales
 * show the camera's own values in a row (tap a value, or step with ‹ ›); modes show the camera's own values as
 * grouped choices. The value updates only after the camera confirms it (spinner meanwhile).
 */
@Composable
fun ColumnScope.AdjustmentContent(c: PhotoControl, busy: Boolean, error: String?, actions: PhotoControlActions, onClose: () -> Unit, kelvin: PhotoControl? = null) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Column(Modifier.weight(1f)) {
            ControlTitle(t(panelTitle(c.setting)), c.availability == Availability.READ_ONLY, busy)
            RollingValue(cameraValue(displayValue(c)), valueOrder(c), ScaiType.display, if (c.adjustable) ScaiColors.TextPrimary else ScaiColors.TextTertiary)
        }
        if (c.autoOption != null && c.setting.kind == ControlKind.SCALE) GlassChip(t("Auto"), c.isAuto, { actions.auto(c, !c.isAuto) })
        GlassIconButton(Glyph.Close, t("Close"), onClose, size = 36.dp)
    }
    when {
        !c.adjustable -> {}
        c.setting.kind == ControlKind.SCALE && c.scale.isNotEmpty() -> ValueRuler(c, busy, actions)
        c.setting.kind == ControlKind.SCALE && c.prop.stepOnly -> StepRow(c, busy, actions)
        else -> Column(Modifier.heightIn(max = 260.dp).verticalScroll(rememberScrollState())) { ChoiceChips(c, busy, actions) }
    }
    // White balance: Kelvin is part of the same decision, so it is adjustable here too.
    if (c.setting == PhotoSetting.WHITE_BALANCE && kelvin != null && kelvin.adjustable && kelvin.scale.isNotEmpty()) {
        Text(t("Colour temperature") + " · " + cameraValue(kelvin.prop.valueLabel), style = ScaiType.caption, color = ScaiColors.TextSecondary)
        ValueRuler(kelvin, busy, actions)
    }
    ControlNotes(c, error)
}

/** Setting name with its lock and the "waiting for the camera" ring. */
@Composable
fun ControlTitle(text: String, readOnly: Boolean, busy: Boolean) = Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
    Text(text, style = ScaiType.caption, color = ScaiColors.TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
    if (readOnly) ScaiIcon(Glyph.Lock, t("Read-only"), Modifier.size(13.dp), tint = ScaiColors.TextTertiary)
    if (busy) Spinner(size = 12.dp)
}

/** The camera's own values as chips, in groups where the camera has them. */
@Composable
fun ChoiceChips(c: PhotoControl, busy: Boolean, actions: PhotoControlActions) = Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    c.groups.forEach { g ->
        if (g.title.isNotEmpty() && c.groups.size > 1) Text(t(g.title), style = ScaiType.caption, color = ScaiColors.TextTertiary)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(7.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            g.options.forEach { o -> GlassChip(cameraValue(o.label), o.key == c.prop.currentKey, { if (!busy) actions.select(c, o.key) }) }
        }
    }
}

/** Why a control behaves as it does, what went wrong, and what this camera does not offer. */
@Composable
fun ControlNotes(c: PhotoControl, error: String?) {
    c.note?.let { Text(t(it), style = ScaiType.caption, color = ScaiColors.TextSecondary) }
    error?.let {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            ScaiIcon(Glyph.Alert, null, Modifier.size(16.dp), tint = ScaiColors.Bad)
            Text(t(it), style = ScaiType.caption, color = ScaiColors.Bad)
        }
    }
    if (c.notOffered.isNotEmpty()) Text(t("Not offered by this camera: %s", c.notOffered.map { n -> cameraValue(n) }.joinToString(", ")), style = ScaiType.caption, color = ScaiColors.TextTertiary)
}

/**
 * The camera's own values side by side. Scrolling only browses; a value is sent to the
 * camera only on a tap or a ‹ › step, so a fling never fires a burst of camera commands.
 */
@Composable
private fun ValueRuler(c: PhotoControl, busy: Boolean, actions: PhotoControlActions) {
    val state = rememberLazyListState()
    val p = LocalScaiPalette.current
    LaunchedEffect(c.code, c.index) { if (c.index >= 0) state.animateScrollToItem((c.index - 1).coerceAtLeast(0)) }
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        GlassIconButton(Glyph.ChevronLeft, t("Previous value"), { actions.step(c, -1) }, size = 38.dp, enabled = c.canPrev && !busy)
        LazyRow(Modifier.weight(1f), state = state) {
            itemsIndexed(c.scale, key = { _, o -> o.key }) { i, o ->
                val sel = i == c.index
                // The selection fades between values instead of jumping.
                val on by animateFloatAsState(if (sel) 1f else 0f, Motion.fade(), label = "pill")
                Box(
                    Modifier.width(64.dp).height(42.dp).clip(RoundedCornerShape(14.dp))
                        .drawBehind { if (on > 0f) drawRoundRect(Brush.verticalGradient(listOf(p.accentHi, p.accentLo)), cornerRadius = CornerRadius(14.dp.toPx()), alpha = on) }
                        .clickable(enabled = !busy && !sel, role = Role.Button) { actions.select(c, o.key) }
                        .semantics { selected = sel },
                    contentAlignment = Alignment.Center,
                ) { Text(cameraValue(o.label), style = ScaiType.headline, fontSize = 14.5.sp, color = if (sel) p.onAccent else p.ink2, maxLines = 1) }
            }
        }
        GlassIconButton(Glyph.ChevronRight, t("Next value"), { actions.step(c, 1) }, size = 38.dp, enabled = c.canNext && !busy)
    }
}

/** Older bodies only accept relative changes: no value list, just ‹ ›. */
@Composable
private fun StepRow(c: PhotoControl, busy: Boolean, actions: PhotoControlActions) = Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
    GlassIconButton(Glyph.ChevronLeft, t("Previous value"), { actions.step(c, -1) }, size = 44.dp, enabled = c.canPrev && !busy)
    Text(t("This camera changes one step at a time"), style = ScaiType.caption, color = ScaiColors.TextSecondary, modifier = Modifier.weight(1f))
    GlassIconButton(Glyph.ChevronRight, t("Next value"), { actions.step(c, 1) }, size = 44.dp, enabled = c.canNext && !busy)
}

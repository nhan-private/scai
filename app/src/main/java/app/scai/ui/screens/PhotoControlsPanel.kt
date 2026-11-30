package app.scai.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.scai.domain.Availability
import app.scai.domain.ControlKind
import app.scai.domain.PhotoControl
import app.scai.domain.PhotoSection
import app.scai.domain.PhotoSetting
import app.scai.ui.AppViewModel
import app.scai.ui.components.GlassChip
import app.scai.ui.components.GlassIconButton
import app.scai.ui.components.OptionPicker
import app.scai.ui.components.SectionHeader
import app.scai.ui.components.UnavailableNote
import app.scai.ui.glass.GlassSurface
import app.scai.ui.glass.GlassTone
import app.scai.ui.t
import app.scai.ui.theme.ScaiColors
import app.scai.ui.theme.ScaiType
import kotlin.math.roundToInt

/**
 * Photography controls. Every control shows the camera's reported value; changes are confirmed by
 * the camera (read-back) before the value updates; failures are shown on the control itself.
 */
@Composable
fun PhotoControlsPanel(vm: AppViewModel, focusExtras: @Composable () -> Unit) {
    val controls by vm.photoControls.collectAsState()
    val pending by vm.controlPending.collectAsState()
    val feedback by vm.controlFeedback.collectAsState()
    PhotoControlsContent(controls, pending, feedback, PhotoControlActions(
        step = vm::stepControl, select = vm::selectControl, auto = vm::setControlAuto,
    ), focusExtras)
}

/** User actions of the photography panel. */
class PhotoControlActions(
    val step: (PhotoControl, Int) -> Unit,
    val select: (PhotoControl, String) -> Unit,
    val auto: (PhotoControl, Boolean) -> Unit,
)

/** Stateless photography panel (rendered in tests with real control states). */
@Composable
fun PhotoControlsContent(
    controls: List<PhotoControl>, pending: Set<String>, feedback: Map<String, String>,
    actions: PhotoControlActions, focusExtras: @Composable () -> Unit = {},
) {
    var picking by remember { mutableStateOf<PhotoControl?>(null) }

    if (controls.isEmpty()) {
        UnavailableNote(t("The camera has not reported any photography settings on this connection."))
        return
    }
    for (section in PhotoSection.entries) {
        val list = controls.filter { it.setting.section == section }
        if (list.isEmpty() && section != PhotoSection.FOCUS) continue
        SectionHeader(t(section.title))
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            list.forEach { c ->
                ControlCard(actions, c, c.code in pending, feedback[c.code], onPick = { picking = c })
            }
            if (section == PhotoSection.FOCUS) focusExtras()
        }
    }
    picking?.let { c ->
        val opts = c.groups.flatMap { g -> g.options.map { it.key to (if (g.title.isEmpty() || c.groups.size == 1) it.label else "${t(g.title)} · ${it.label}") } }
        OptionPicker(t(c.setting.title), opts, c.prop.currentKey, onPick = { k -> actions.select(c, k); picking = null }, onDismiss = { picking = null })
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ControlCard(a: PhotoControlActions, c: PhotoControl, busy: Boolean, error: String?, onPick: () -> Unit) {
    val dim = c.availability != Availability.ADJUSTABLE
    GlassSurface(Modifier.fillMaxWidth().semantics { contentDescription = "${c.setting.title}: ${c.prop.valueLabel}" },
        shape = RoundedCornerShape(22.dp), tone = GlassTone.Regular, elevation = 4.dp) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f).clickable(enabled = c.adjustable && c.setting.kind == ControlKind.CHOICE, onClick = onPick)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(t(c.setting.title).uppercase(), style = ScaiType.label, color = ScaiColors.TextTertiary, maxLines = 1)
                        if (c.availability == Availability.READ_ONLY) {
                            Spacer(Modifier.width(4.dp)); Icon(Icons.Rounded.Lock, t("Read-only"), Modifier.size(12.dp), tint = ScaiColors.TextTertiary)
                        }
                        if (busy) { Spacer(Modifier.width(6.dp)); CircularProgressIndicator(Modifier.size(12.dp), strokeWidth = 1.5.dp, color = ScaiColors.Accent) }
                    }
                    Spacer(Modifier.height(2.dp))
                    Text(displayValue(c), style = ScaiType.title, color = if (dim) ScaiColors.TextTertiary else ScaiColors.TextPrimary,
                        maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                // Mode-type settings (white balance) offer Auto as one of their chips; scales get a switch.
                if (c.autoOption != null && c.setting.kind == ControlKind.SCALE) {
                    GlassChip(t("Auto"), c.isAuto, { a.auto(c, !c.isAuto) })
                    Spacer(Modifier.width(6.dp))
                }
                if (c.setting.kind == ControlKind.SCALE || c.prop.stepOnly) {
                    GlassIconButton(Icons.Rounded.ChevronLeft, t("Previous value"), { a.step(c, -1) }, size = 38.dp, enabled = c.canPrev && !busy)
                    Spacer(Modifier.width(6.dp))
                    GlassIconButton(Icons.Rounded.ChevronRight, t("Next value"), { a.step(c, 1) }, size = 38.dp, enabled = c.canNext && !busy)
                }
            }
            if (c.showSlider && c.adjustable && c.index >= 0) ScaleSlider(c, busy) { key -> a.select(c, key) }
            if (c.setting.kind == ControlKind.CHOICE && c.adjustable && c.prop.options.size <= MAX_CHIPS) {
                Spacer(Modifier.height(8.dp))
                c.groups.forEach { g ->
                    if (g.title.isNotEmpty() && c.groups.size > 1) Text(t(g.title), style = ScaiType.caption, color = ScaiColors.TextTertiary, modifier = Modifier.padding(top = 4.dp, bottom = 2.dp))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        g.options.forEach { o -> GlassChip(o.label, o.key == c.prop.currentKey, { a.select(c, o.key) }) }
                    }
                }
            }
            c.note?.let { Text(t(it), style = ScaiType.caption, color = ScaiColors.TextSecondary, modifier = Modifier.padding(top = 6.dp)) }
            error?.let {
                Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.ErrorOutline, null, Modifier.size(14.dp), tint = ScaiColors.Rec)
                    Spacer(Modifier.width(4.dp))
                    Text(it, style = ScaiType.caption, color = ScaiColors.Rec)
                }
            }
            if (c.notOffered.isNotEmpty()) Text(t("Not offered by this camera: %s", c.notOffered.map { n -> t(n) }.joinToString(", ")),
                style = ScaiType.caption, color = ScaiColors.TextTertiary, modifier = Modifier.padding(top = 6.dp))
        }
    }
}

private const val MAX_CHIPS = 12

private fun displayValue(c: PhotoControl): String =
    if (c.setting == PhotoSetting.ISO && c.isAuto) "ISO AUTO" else c.prop.valueLabel

/** Slider over the camera's own values; the camera is only asked when the finger lifts. */
@Composable
private fun ScaleSlider(c: PhotoControl, busy: Boolean, onCommit: (String) -> Unit) {
    var drag by remember(c.code, c.index) { mutableStateOf(c.index.toFloat()) }
    val last = c.scale.lastIndex
    Column(Modifier.padding(top = 4.dp)) {
        Slider(
            value = drag, onValueChange = { drag = it }, valueRange = 0f..last.toFloat(), steps = (last - 1).coerceAtLeast(0),
            enabled = !busy,
            onValueChangeFinished = { c.scale.getOrNull(drag.roundToInt())?.let { onCommit(it.key) } },
            colors = SliderDefaults.colors(thumbColor = Color.White, activeTrackColor = Color.White.copy(alpha = 0.85f), inactiveTrackColor = Color.White.copy(alpha = 0.15f)),
        )
        Row {
            Text(c.scale.first().label, style = ScaiType.caption, color = ScaiColors.TextTertiary, modifier = Modifier.weight(1f))
            val preview = c.scale.getOrNull(drag.roundToInt())?.label ?: ""
            if (drag.roundToInt() != c.index) Text("→ $preview", style = ScaiType.mono, color = ScaiColors.Accent)
            Spacer(Modifier.weight(1f))
            Text(c.scale.last().label, style = ScaiType.caption, color = ScaiColors.TextTertiary)
        }
    }
}

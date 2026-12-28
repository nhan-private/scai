package app.scai.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import app.scai.domain.Availability
import app.scai.domain.ControlKind
import app.scai.domain.PhotoControl
import app.scai.domain.PhotoSection
import app.scai.ui.AppViewModel
import app.scai.ui.components.Chevron
import app.scai.ui.components.ChoiceChips
import app.scai.ui.components.ControlNotes
import app.scai.ui.components.ControlTitle
import app.scai.ui.components.GlassChip
import app.scai.ui.components.GlassIconButton
import app.scai.ui.components.GlassSlider
import app.scai.ui.components.OptionPicker
import app.scai.ui.components.RollingValue
import app.scai.ui.components.SectionHeader
import app.scai.ui.components.UnavailableNote
import app.scai.ui.components.displayValue
import app.scai.ui.components.valueOrder
import app.scai.ui.glass.GlassKind
import app.scai.ui.glass.GlassSurface
import app.scai.ui.icons.Glyph
import app.scai.ui.cameraValue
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
        UnavailableNote(t("The camera has not reported any settings on this connection."), icon = Glyph.Info)
        return
    }
    for (section in PhotoSection.entries) {
        val list = controls.filter { it.setting.section == section }
        if (list.isEmpty() && section != PhotoSection.FOCUS) continue
        SectionHeader(t(section.title))
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            list.forEach { c -> ControlCard(actions, c, c.code in pending, feedback[c.code], onPick = { picking = c }) }
            if (section == PhotoSection.FOCUS) focusExtras()
        }
    }
    picking?.let { c ->
        val opts = c.groups.flatMap { g -> g.options.map { it.key to (if (g.title.isEmpty() || c.groups.size == 1) cameraValue(it.label) else "${t(g.title)} · ${cameraValue(it.label)}") } }
        OptionPicker(t(c.setting.title), opts, c.prop.currentKey, onPick = { k -> actions.select(c, k); picking = null }, onDismiss = { picking = null })
    }
}

/** More choices than this open a list instead of filling the page with chips. */
private const val MAX_CHIPS = 12

@Composable
private fun ControlCard(a: PhotoControlActions, c: PhotoControl, busy: Boolean, error: String?, onPick: () -> Unit) {
    val choice = c.adjustable && c.setting.kind == ControlKind.CHOICE
    val list = choice && c.prop.options.size > MAX_CHIPS
    GlassSurface(Modifier.fillMaxWidth(), radius = 22.dp, kind = GlassKind.Tile) {
        Column(Modifier.fillMaxWidth().then(if (list) Modifier.clickable(role = Role.Button, onClick = onPick) else Modifier).padding(horizontal = 16.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Column(Modifier.weight(1f)) {
                    ControlTitle(t(c.setting.title), c.availability == Availability.READ_ONLY, busy)
                    RollingValue(cameraValue(displayValue(c)), valueOrder(c), ScaiType.title, if (c.availability == Availability.ADJUSTABLE) ScaiColors.TextPrimary else ScaiColors.TextTertiary)
                }
                // Mode-type settings (white balance) offer Auto as one of their chips; scales get a switch.
                if (c.autoOption != null && c.setting.kind == ControlKind.SCALE) GlassChip(t("Auto"), c.isAuto, { a.auto(c, !c.isAuto) })
                if (c.setting.kind == ControlKind.SCALE || c.prop.stepOnly) {
                    GlassIconButton(Glyph.ChevronLeft, t("Previous value"), { a.step(c, -1) }, size = 38.dp, enabled = c.canPrev && !busy)
                    GlassIconButton(Glyph.ChevronRight, t("Next value"), { a.step(c, 1) }, size = 38.dp, enabled = c.canNext && !busy)
                } else if (list) Chevron()
            }
            if (c.showSlider && c.adjustable && c.index >= 0) ScaleSlider(c, busy) { key -> a.select(c, key) }
            if (choice && !list) ChoiceChips(c, busy, a)
            ControlNotes(c, error)
        }
    }
}

/** Slider over the camera's own values; the camera is only asked when the finger lifts. */
@Composable
private fun ScaleSlider(c: PhotoControl, busy: Boolean, onCommit: (String) -> Unit) {
    var drag by remember(c.code, c.index) { mutableFloatStateOf(c.index.toFloat()) }
    val last = c.scale.lastIndex
    val aim = c.scale.getOrNull(drag.roundToInt())
    Column {
        GlassSlider(drag, { drag = it }, range = 0f..last.toFloat(), steps = (last - 1).coerceAtLeast(0), enabled = !busy, label = t(c.setting.title), valueText = aim?.let { cameraValue(it.label) },
            onFinished = { c.scale.getOrNull(drag.roundToInt())?.let { if (it.key != c.prop.currentKey) onCommit(it.key) } })
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(cameraValue(c.scale.first().label), style = ScaiType.caption, color = ScaiColors.TextTertiary, modifier = Modifier.weight(1f))
            if (aim != null && drag.roundToInt() != c.index) Text("→ ${cameraValue(aim.label)}", style = ScaiType.mono, color = ScaiColors.Accent)
            Text(cameraValue(c.scale.last().label), style = ScaiType.caption, color = ScaiColors.TextTertiary, textAlign = TextAlign.End, modifier = Modifier.weight(1f))
        }
    }
}

package app.scai.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.scai.core.camera.CameraProp
import app.scai.core.camera.PropId
import app.scai.core.camera.SupportLevel
import app.scai.core.camera.Workflow
import app.scai.core.camera.WorkflowReport
import app.scai.core.camera.WorkflowSupport
import app.scai.domain.ApplyStatus
import app.scai.domain.PhotoSetting
import app.scai.domain.PlanStatus
import app.scai.domain.PresetPlan
import app.scai.domain.PresetResult
import app.scai.domain.PresetKind
import app.scai.domain.Presets
import app.scai.domain.ShootingPreset
import app.scai.ui.AppViewModel
import app.scai.ui.FACTS
import app.scai.ui.components.ButtonKind
import app.scai.ui.components.ConfirmDialog
import app.scai.ui.components.DialogFrame
import app.scai.ui.components.ExposureStripSettings
import app.scai.ui.components.GlassButton
import app.scai.ui.components.GlassCard
import app.scai.ui.components.GlassChip
import app.scai.ui.components.GlassIconButton
import app.scai.ui.components.GlassSheet
import app.scai.ui.components.GlassTextField
import app.scai.ui.components.Hairline
import app.scai.ui.components.NameDialog
import app.scai.ui.components.SheetHeader
import app.scai.ui.components.Spinner
import app.scai.ui.components.StatusPill
import app.scai.ui.components.UnavailableNote
import app.scai.ui.components.stripLayoutOf
import app.scai.ui.icons.Glyph
import app.scai.ui.cameraValue
import app.scai.ui.t
import app.scai.ui.theme.ScaiColors
import app.scai.ui.theme.ScaiType
import app.scai.ui.theme.Tone

/**
 * Phase 11: top of the Photo / Video tab. Shows the camera's reported mode and which workflow it
 * belongs to, the modes the camera offers for this workflow (a tap sends that mode, nothing is sent
 * otherwise), and opens presets, the strip layout and the per-camera support list.
 */
@Composable
fun WorkflowCard(vm: AppViewModel, workflow: Workflow) {
    val props by vm.props.collectAsState()
    val caps by vm.caps.collectAsState()
    val pending by vm.controlPending.collectAsState()
    val report = remember(props, caps) { WorkflowSupport.evaluate(props, caps) }
    var dialog by remember { mutableStateOf<String?>(null) }
    WorkflowCardContent(report, workflow, props.firstOrNull { it.id == PropId.EXPOSURE_MODE }, pending,
        onMode = { p, k -> vm.setProperty(p, k) }, onOpen = { dialog = it })
    val kind = if (workflow == Workflow.VIDEO) PresetKind.VIDEO else PresetKind.PHOTO
    when (dialog) {
        "presets" -> PresetDialog(vm, kind) { dialog = null }
        "layout" -> StripLayoutDialog(vm) { dialog = null }
        "support" -> WorkflowSupportDialog(report) { dialog = null }
    }
}

@Composable
fun WorkflowCardContent(
    report: WorkflowReport, workflow: Workflow, modeProp: CameraProp?, pending: Set<String>,
    onMode: (CameraProp, String) -> Unit, onOpen: (String) -> Unit,
) {
    val movie = workflow == Workflow.VIDEO
    val modes = if (movie) report.videoModes else report.photoModes
    GlassCard(padding = PaddingValues(16.dp), gap = 12.dp) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(t(if (movie) "Movie mode" else "Photo mode"), style = ScaiType.headline, color = ScaiColors.TextPrimary, modifier = Modifier.weight(1f))
            report.currentMode?.let { m ->
                StatusPill(t("Camera: %s", cameraValue(m.label)), when (report.currentWorkflow) { workflow -> ScaiColors.Good; null -> ScaiColors.TextSecondary; else -> ScaiColors.Warn })
            }
        }
        if (report.currentWorkflow != null && report.currentWorkflow != workflow) Text(
            t(if (movie) "The camera is in a photo mode. Pick a movie mode below to use these settings for video." else "The camera is in a movie mode. Pick a photo mode below to use these settings for photos."),
            style = ScaiType.caption, color = ScaiColors.Warn)
        if (modes.isEmpty()) {
            Text(t(if (movie) "The camera reports no movie or S&Q mode here. Turn the mode dial or change the connection." else "The camera reports no photo mode here."), style = ScaiType.caption, color = ScaiColors.TextSecondary)
        } else {
            val locked = modeProp == null || !modeProp.writable
            val busy = modeProp?.code in pending
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                modes.forEach { m ->
                    GlassChip(cameraValue(m.label), m.key == report.currentMode?.key, { if (modeProp != null && !busy && m.key != modeProp.currentKey) onMode(modeProp, m.key) }, enabled = !locked)
                }
            }
            if (modeProp != null && !modeProp.writable) Text(t("The mode is set with the dial on the camera."), style = ScaiType.caption, color = ScaiColors.TextTertiary)
        }
        Hairline(Modifier.padding(vertical = 2.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            GlassChip(t("Presets"), false, { onOpen("presets") }, icon = Glyph.Star)
            GlassChip(t("Quick settings"), false, { onOpen("layout") }, icon = Glyph.Sliders)
            GlassChip(t("What this camera supports"), false, { onOpen("support") }, icon = Glyph.Info)
        }
    }
}

/**
 * Colour workflow: what the camera records (its white balance and picture profile, as it reports
 * them) kept apart from what only SCAI shows (the LUT preview, never sent to the camera).
 */
@Composable
fun ColourWorkflowCard(vm: AppViewModel) {
    val props by vm.props.collectAsState()
    val settings by vm.settings.collectAsState()
    val m = settings.monitor
    ColourWorkflowContent(props, if (m.lutEnabled) m.lutFile else null, m.lutIntensity)
}

@Composable
fun ColourWorkflowContent(props: List<CameraProp>, lut: String?, intensity: Float) {
    fun v(id: PropId) = props.firstOrNull { it.id == id }?.valueLabel
    val inCamera = listOfNotNull(
        v(PropId.WHITE_BALANCE)?.let { t("WB %s", cameraValue(it)) },
        v(PropId.COLOR_TEMP),
        v(PropId.PICTURE_PROFILE)?.let { t("Picture profile %s", cameraValue(it)) },
        v(PropId.CREATIVE_LOOK)?.let { t("Look %s", cameraValue(it)) },
    )
    GlassCard(padding = PaddingValues(16.dp), gap = 10.dp) {
        Text(t("Colour"), style = ScaiType.headline, color = ScaiColors.TextPrimary)
        Column {
            Text(t("On the camera (recorded)"), style = ScaiType.caption, color = ScaiColors.TextTertiary)
            Text(inCamera.joinToString(FACTS).ifEmpty { t("Not reported by the camera") }, style = ScaiType.body, color = ScaiColors.TextPrimary)
        }
        Column {
            Text(t("Shown in SCAI only (not recorded)"), style = ScaiType.caption, color = ScaiColors.TextTertiary)
            Text(if (lut != null) t("LUT %1\$s at %2\$d%%", lut, (intensity * 100).toInt()) else t("No LUT"), style = ScaiType.body, color = if (lut != null) ScaiColors.Accent else ScaiColors.TextPrimary)
        }
        Text(t("A LUT only changes the picture on this screen. It is never sent to the camera or written into your files."), style = ScaiType.caption, color = ScaiColors.TextSecondary)
    }
}

// ---------------------------------------------------------------------------- presets

@Composable
fun PresetDialog(vm: AppViewModel, kind: PresetKind, onDismiss: () -> Unit) {
    val presets = vm.graph.presets
    val all by presets.presets.collectAsState()
    val applying by presets.applying.collectAsState()
    val result by presets.lastResult.collectAsState()
    val props by vm.props.collectAsState()
    val status by vm.status.collectAsState()
    var planning by remember { mutableStateOf<ShootingPreset?>(null) }
    var renaming by remember { mutableStateOf<ShootingPreset?>(null) }
    var deleting by remember { mutableStateOf<ShootingPreset?>(null) }
    var name by remember { mutableStateOf("") }
    val shownResult = result?.takeIf { r -> r.preset.kind == kind }
    // Re-plan whenever the camera's report changes, so the preview never shows old values.
    val plan = remember(planning, props, status) { planning?.let { presets.plan(it) } }
    val close = { presets.clearResult(); onDismiss() }
    DialogFrame(close) {
        PresetDialogContent(
            kind, all.filter { it.kind == kind }, name, { name = it }, plan, applying, shownResult,
            onSave = { if (presets.saveCurrent(name, kind) != null) name = "" },
            onPlan = { presets.clearResult(); planning = it },
            onApply = { p -> presets.applyAsync(p); planning = null },
            onBack = { planning = null; presets.clearResult() },
            onRename = { renaming = it }, onDelete = { deleting = it }, onDismiss = close,
        )
    }
    renaming?.let { p -> NameDialog(t("Rename preset"), p.name, t("Preset name"), Presets.MAX_NAME, onDone = { n -> presets.rename(p.id, n); renaming = null }, onDismiss = { renaming = null }) }
    deleting?.let { p ->
        ConfirmDialog(Glyph.Trash, t("Delete “%s”?", p.name), t("The preset is removed from this phone. Nothing changes on the camera."), t("Delete preset"),
            onConfirm = { presets.delete(p.id); deleting = null }, onDismiss = { deleting = null })
    }
}

/** Stateless preset dialog body (rendered in tests). */
@Composable
fun PresetDialogContent(
    kind: PresetKind, presets: List<ShootingPreset>, name: String, onName: (String) -> Unit,
    plan: PresetPlan?, applying: String?, result: PresetResult?,
    onSave: () -> Unit, onPlan: (ShootingPreset) -> Unit, onApply: (ShootingPreset) -> Unit, onBack: () -> Unit,
    onRename: (ShootingPreset) -> Unit, onDelete: (ShootingPreset) -> Unit, onDismiss: () -> Unit,
) = GlassSheet(padding = 18.dp, gap = 12.dp, scroll = false) {
    val inside = plan != null || result != null
    SheetHeader(plan?.preset?.name ?: result?.preset?.name ?: t(if (kind == PresetKind.VIDEO) "Video presets" else "Photo presets"), onDismiss, onBack = if (inside && applying == null) onBack else null)
    Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        when {
            applying != null -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Spinner(size = 24.dp)
                Text(t("Sending the settings one by one. The camera confirms each before the next."), style = ScaiType.body, color = ScaiColors.TextPrimary)
            }
            result != null -> ResultView(result)
            plan != null -> PlanView(plan, onApply)
            else -> PresetList(presets, onPlan, onRename, onDelete)
        }
    }
    if (!inside && applying == null) {
        GlassTextField(name, { if (it.length <= Presets.MAX_NAME) onName(it) }, t("Name for the current settings"), icon = Glyph.Star)
        GlassButton(t("Save current settings"), onSave, Modifier.fillMaxWidth(), kind = ButtonKind.Primary, enabled = name.isNotBlank())
        Text(t("A preset keeps the values the camera reports now. When you apply it, values the camera does not offer at that moment are skipped and listed."), style = ScaiType.caption, color = ScaiColors.TextTertiary)
    }
}

@Composable
private fun PresetList(presets: List<ShootingPreset>, onPlan: (ShootingPreset) -> Unit, onRename: (ShootingPreset) -> Unit, onDelete: (ShootingPreset) -> Unit) {
    if (presets.isEmpty()) Text(t("No presets yet. Set up the camera, then save its settings below under a name."), style = ScaiType.body, color = ScaiColors.TextSecondary)
    presets.forEach { p ->
        Row(Modifier.fillMaxWidth().clickable(role = Role.Button, onClickLabel = t("Review and apply")) { onPlan(p) }.padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(Modifier.weight(1f)) {
                Text(p.name, style = ScaiType.headline, color = ScaiColors.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(listOfNotNull(if (p.values.size == 1) t("1 setting") else t("%d settings", p.values.size), p.cameraModel.ifBlank { null }).joinToString(FACTS), style = ScaiType.caption, color = ScaiColors.TextTertiary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            GlassIconButton(Glyph.Edit, t("Rename"), { onRename(p) }, size = 38.dp)
            GlassIconButton(Glyph.Trash, t("Delete"), { onDelete(p) }, size = 38.dp)
        }
    }
}

@Composable
private fun planColor(s: PlanStatus): Color = when (s) {
    PlanStatus.READY -> ScaiColors.Accent
    PlanStatus.ALREADY -> ScaiColors.Good
    else -> ScaiColors.TextTertiary
}

private fun planLabel(s: PlanStatus): String = when (s) {
    PlanStatus.READY -> "Will be sent"
    PlanStatus.ALREADY -> "Already set"
    PlanStatus.NOT_REPORTED -> "Not reported now"
    PlanStatus.READ_ONLY -> "Locked now"
    PlanStatus.NOT_OFFERED -> "Value not offered"
    PlanStatus.STEP_ONLY -> "Steps only"
}

/** One setting of a preset with what will happen to it, or what happened. */
@Composable
private fun PresetLine(title: String, detail: String?, state: String, color: Color) = Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    Column(Modifier.weight(1f)) {
        Text(title, style = ScaiType.headline, color = ScaiColors.TextPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis)
        if (detail != null) Text(detail, style = ScaiType.caption, color = ScaiColors.TextSecondary)
    }
    StatusPill(state, color)
}

@Composable
private fun ColumnScope.PlanView(plan: PresetPlan, onApply: (ShootingPreset) -> Unit) {
    if (!plan.modelMatches && plan.connectedModel != null) UnavailableNote(
        t("Saved from a %1\$s, but a %2\$s is connected. Only values this camera offers are sent.", plan.preset.cameraModel, plan.connectedModel), icon = Glyph.Info)
    plan.blockedReason?.let { UnavailableNote(t(it), icon = Glyph.Warning) }
    plan.items.forEach { i ->
        val value = cameraValue(i.value.valueLabel)
        val now = i.currentLabel?.takeIf { i.status != PlanStatus.ALREADY }?.let { cameraValue(it) }
        PresetLine(t(i.value.label), if (now == null) value else "$now → $value", t(planLabel(i.status)), planColor(i.status))
    }
    GlassButton(when (plan.toSend) { 0 -> t("Nothing to send"); 1 -> t("Send 1 setting to the camera"); else -> t("Send %d settings to the camera", plan.toSend) },
        { onApply(plan.preset) }, Modifier.fillMaxWidth().padding(top = 4.dp), kind = ButtonKind.Primary, enabled = plan.blockedReason == null && plan.toSend > 0)
    if (plan.skipped > 0) Text(if (plan.skipped == 1) t("1 saved setting will be skipped.") else t("%d saved settings will be skipped.", plan.skipped), style = ScaiType.caption, color = ScaiColors.TextSecondary)
}

@Composable
private fun ColumnScope.ResultView(r: PresetResult) {
    val title = when {
        r.blockedReason != null -> t("Not applied")
        r.complete -> t("Applied. The camera confirmed every setting.")
        r.applied > 0 -> t("Partly applied: %1\$d of %2\$d settings changed", r.applied, r.items.size)
        else -> t("No setting was changed")
    }
    Text(title, style = ScaiType.headline, color = if (r.complete) ScaiColors.Good else ScaiColors.Warn)
    r.blockedReason?.let { UnavailableNote(t(it), icon = Glyph.Warning) }
    r.items.forEach { i ->
        PresetLine("${t(i.value.label)} → ${cameraValue(i.value.valueLabel)}", i.detail?.let { t(it) },
            t(when (i.status) { ApplyStatus.APPLIED -> "Confirmed"; ApplyStatus.ALREADY -> "Already set"; ApplyStatus.SKIPPED -> "Skipped"; ApplyStatus.FAILED -> "Failed" }),
            when (i.status) { ApplyStatus.APPLIED, ApplyStatus.ALREADY -> ScaiColors.Good; ApplyStatus.SKIPPED -> ScaiColors.TextTertiary; ApplyStatus.FAILED -> ScaiColors.Bad })
    }
}

// ---------------------------------------------------------------------------- strip layout

/** Custom control layout for the Live View exposure strip (a SCAI display preference only). */
@Composable
fun StripLayoutDialog(vm: AppViewModel, onDismiss: () -> Unit) {
    val settings by vm.settings.collectAsState()
    val layout = stripLayoutOf(settings.ui.stripLayout)
    fun save(l: List<PhotoSetting>) = vm.graph.settings.updateUi { it.copy(stripLayout = l.map { s -> s.name }) }
    DialogFrame(onDismiss) {
        StripLayoutContent(layout,
            onToggle = { s -> save(if (s in layout) layout - s else layout + s) },
            onMove = { s, d ->
                val i = layout.indexOf(s); val j = i + d
                if (i >= 0 && j in layout.indices) save(layout.toMutableList().apply { add(j, removeAt(i)) })
            },
            onReset = { vm.graph.settings.updateUi { it.copy(stripLayout = null) } }, onDismiss = onDismiss)
    }
}

@Composable
fun StripLayoutContent(layout: List<PhotoSetting>, onToggle: (PhotoSetting) -> Unit, onMove: (PhotoSetting, Int) -> Unit, onReset: () -> Unit, onDismiss: () -> Unit) =
    GlassSheet(padding = 18.dp, gap = 10.dp, scroll = false) {
        SheetHeader(t("Quick settings on Live View"), onDismiss) {
            GlassIconButton(Glyph.Restore, t("Back to the default order"), onReset, size = 36.dp, enabled = layout != ExposureStripSettings)
        }
        Text(t("Choose which settings appear below the picture, and in which order. Settings the camera does not report stay hidden."), style = ScaiType.caption, color = ScaiColors.TextSecondary)
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            (layout + PhotoSetting.entries.filter { it !in layout }).forEach { s ->
                val on = s in layout
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GlassIconButton(if (on) Glyph.Check else Glyph.Plus, t(if (on) "Hide" else "Show") + ": " + t(s.title), { onToggle(s) }, size = 38.dp, active = on, tone = Tone.Green)
                    Text(t(s.title), style = ScaiType.headline, color = if (on) ScaiColors.TextPrimary else ScaiColors.TextTertiary, modifier = Modifier.weight(1f))
                    if (on) {
                        GlassIconButton(Glyph.ChevronUp, t("Move earlier"), { onMove(s, -1) }, size = 36.dp, enabled = layout.indexOf(s) > 0)
                        GlassIconButton(Glyph.ChevronDown, t("Move later"), { onMove(s, 1) }, size = 36.dp, enabled = layout.indexOf(s) < layout.lastIndex)
                    }
                }
            }
        }
    }

// ---------------------------------------------------------------------------- support

@Composable
private fun levelColor(l: SupportLevel): Color = when (l) {
    SupportLevel.FULL -> ScaiColors.Good
    SupportLevel.PARTIAL -> ScaiColors.Warn
    else -> ScaiColors.TextTertiary
}

@Composable
fun WorkflowSupportDialog(report: WorkflowReport, onDismiss: () -> Unit) = DialogFrame(onDismiss) { WorkflowSupportContent(report, onDismiss) }

@Composable
fun WorkflowSupportContent(report: WorkflowReport, onDismiss: () -> Unit) = GlassSheet(padding = 18.dp, gap = 10.dp, scroll = false) {
    SheetHeader(t("What this camera supports"), onDismiss)
    Text(t("Based on what the camera reports in this mode and on this connection. Not yet verified on a real camera."), style = ScaiType.caption, color = ScaiColors.TextSecondary)
    Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(t("Photo modes: %s", report.photoModes.map { cameraValue(it.label) }.joinToString().ifEmpty { t("none reported") }), style = ScaiType.body, color = ScaiColors.TextPrimary)
        Text(t("Movie modes: %s", report.videoModes.map { cameraValue(it.label) }.joinToString().ifEmpty { t("none reported") }), style = ScaiType.body, color = ScaiColors.TextPrimary)
        (report.cinema + report.extras).forEach { i ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Column(Modifier.weight(1f)) {
                    Text(t(i.name), style = ScaiType.headline, color = ScaiColors.TextPrimary)
                    Text(t(i.reason), style = ScaiType.caption, color = ScaiColors.TextSecondary)
                }
                StatusPill(t(when (i.level) { SupportLevel.FULL -> "Supported"; SupportLevel.PARTIAL -> "Partly"; else -> "Not supported" }), levelColor(i.level))
            }
        }
    }
}

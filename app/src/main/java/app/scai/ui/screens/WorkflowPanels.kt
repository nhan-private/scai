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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.Tune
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
import app.scai.domain.PresetKind
import app.scai.domain.PresetPlan
import app.scai.domain.PresetResult
import app.scai.domain.Presets
import app.scai.domain.ShootingPreset
import app.scai.ui.AppViewModel
import app.scai.ui.components.ExposureStripSettings
import app.scai.ui.components.GlassButton
import app.scai.ui.components.GlassChip
import app.scai.ui.components.GlassIconButton
import app.scai.ui.components.StatusPill
import app.scai.ui.components.UnavailableNote
import app.scai.ui.components.stripLayoutOf
import app.scai.ui.glass.GlassSurface
import app.scai.ui.glass.GlassTone
import app.scai.ui.t
import app.scai.ui.theme.ScaiColors
import app.scai.ui.theme.ScaiType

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

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WorkflowCardContent(
    report: WorkflowReport, workflow: Workflow, modeProp: CameraProp?, pending: Set<String>,
    onMode: (CameraProp, String) -> Unit, onOpen: (String) -> Unit,
) {
    val modes = if (workflow == Workflow.VIDEO) report.videoModes else report.photoModes
    GlassSurface(Modifier.fillMaxWidth().padding(top = 8.dp), shape = RoundedCornerShape(22.dp), tone = GlassTone.Regular, elevation = 4.dp) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(t(if (workflow == Workflow.VIDEO) "Video workflow" else "Photo workflow").uppercase(), style = ScaiType.label,
                    color = ScaiColors.TextTertiary, modifier = Modifier.weight(1f))
                report.currentMode?.let { m ->
                    StatusPill(t("Camera: %s", m.label), when (report.currentWorkflow) {
                        workflow -> ScaiColors.Good; null -> ScaiColors.TextSecondary; else -> ScaiColors.Warn
                    })
                }
            }
            if (report.currentWorkflow != null && report.currentWorkflow != workflow) {
                Text(t(if (workflow == Workflow.VIDEO) "The camera is in a photo mode. Pick a movie mode below to use these settings for video."
                    else "The camera is in a movie mode. Pick a photo mode below to use these settings for stills."),
                    style = ScaiType.caption, color = ScaiColors.Warn, modifier = Modifier.padding(top = 6.dp))
            }
            Spacer(Modifier.height(8.dp))
            if (modes.isEmpty()) {
                Text(t(if (workflow == Workflow.VIDEO) "The camera lists no movie or S&Q modes here (switch the camera's mode dial or connection)."
                    else "The camera lists no photo modes here."), style = ScaiType.caption, color = ScaiColors.TextSecondary)
            } else {
                val busy = modeProp?.code in pending
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    modes.forEach { m ->
                        GlassChip(m.label, m.key == report.currentMode?.key, {
                            if (modeProp != null && modeProp.writable && !busy && m.key != modeProp.currentKey) onMode(modeProp, m.key)
                        })
                    }
                }
                if (modeProp != null && !modeProp.writable) Text(t("Mode is set with the camera's dial; it cannot be changed from SCAI right now."),
                    style = ScaiType.caption, color = ScaiColors.TextTertiary, modifier = Modifier.padding(top = 6.dp))
            }
            Spacer(Modifier.height(10.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                GlassChip(t("Presets"), false, { onOpen("presets") }, icon = Icons.Rounded.Tune)
                GlassChip(t("Strip"), false, { onOpen("layout") }, icon = Icons.Rounded.Edit)
                GlassChip(t("Support"), false, { onOpen("support") }, icon = Icons.Rounded.Info)
            }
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
        v(PropId.WHITE_BALANCE)?.let { t("WB %s", it) },
        v(PropId.COLOR_TEMP)?.let { "$it" },
        v(PropId.PICTURE_PROFILE)?.let { t("Picture profile %s", it) },
        v(PropId.CREATIVE_LOOK)?.let { t("Look %s", it) },
    )
    GlassSurface(Modifier.fillMaxWidth().padding(top = 8.dp), shape = RoundedCornerShape(22.dp), tone = GlassTone.Regular, elevation = 4.dp) {
        Column(Modifier.padding(14.dp)) {
            Text(t("Colour").uppercase(), style = ScaiType.label, color = ScaiColors.TextTertiary)
            Spacer(Modifier.height(6.dp))
            Text(t("In the camera (recorded)"), style = ScaiType.caption, color = ScaiColors.TextTertiary)
            Text(inCamera.joinToString(" · ").ifEmpty { t("Not reported by the camera") }, style = ScaiType.body, color = ScaiColors.TextPrimary)
            Spacer(Modifier.height(6.dp))
            Text(t("SCAI view only (not recorded)"), style = ScaiType.caption, color = ScaiColors.TextTertiary)
            Text(if (lut != null) t("LUT %1\$s at %2\$d %%", lut, (intensity * 100).toInt()) else t("No LUT"), style = ScaiType.body,
                color = if (lut != null) ScaiColors.Accent else ScaiColors.TextSecondary)
            Text(t("A LUT changes only the picture shown in SCAI. It is never sent to the camera or written into its files, and SCAI changes the picture profile only when you pick one."),
                style = ScaiType.caption, color = ScaiColors.TextSecondary, modifier = Modifier.padding(top = 6.dp))
        }
    }
}

// ---------------------------------------------------------------------------- presets

@Composable
fun PresetDialog(vm: AppViewModel, kind: PresetKind, onDismiss: () -> Unit) {
    val all by vm.graph.presets.presets.collectAsState()
    val applying by vm.graph.presets.applying.collectAsState()
    val result by vm.graph.presets.lastResult.collectAsState()
    val props by vm.props.collectAsState()
    val status by vm.status.collectAsState()
    var planning by remember { mutableStateOf<ShootingPreset?>(null) }
    var renaming by remember { mutableStateOf<ShootingPreset?>(null) }
    var deleting by remember { mutableStateOf<ShootingPreset?>(null) }
    var name by remember { mutableStateOf("") }
    val shownResult = result?.takeIf { r -> r.preset.kind == kind }
    // Re-plan whenever the camera's report changes, so the preview never shows old values.
    val plan = remember(planning, props, status) { planning?.let { vm.graph.presets.plan(it) } }
    androidx.compose.ui.window.Dialog(onDismissRequest = { vm.graph.presets.clearResult(); onDismiss() }) {
        PresetDialogContent(
            kind, all.filter { it.kind == kind }, name, { name = it }, plan, applying, shownResult,
            onSave = { if (vm.graph.presets.saveCurrent(name, kind) != null) name = "" },
            onPlan = { vm.graph.presets.clearResult(); planning = it },
            onApply = { p -> vm.graph.presets.applyAsync(p); planning = null },
            onBack = { planning = null; vm.graph.presets.clearResult() },
            onRename = { renaming = it }, onDelete = { deleting = it },
            onDismiss = { vm.graph.presets.clearResult(); onDismiss() },
        )
    }
    renaming?.let { p ->
        NameEditDialog(t("Rename preset"), p.name, onDone = { n -> if (n.isNotBlank()) vm.graph.presets.rename(p.id, n); renaming = null })
    }
    deleting?.let { p ->
        androidx.compose.ui.window.Dialog(onDismissRequest = { deleting = null }) {
            GlassSurface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(28.dp), tone = GlassTone.Thick) {
                Column(Modifier.padding(20.dp)) {
                    Text(t("Delete preset \"%s\"?", p.name), style = ScaiType.title, color = ScaiColors.TextPrimary)
                    Text(t("Removes it from this phone only. Nothing is changed on the camera."), style = ScaiType.caption,
                        color = ScaiColors.TextSecondary, modifier = Modifier.padding(top = 6.dp))
                    Spacer(Modifier.height(14.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        GlassButton(t("Cancel"), { deleting = null }, Modifier.weight(1f))
                        GlassButton(t("Delete"), { vm.graph.presets.delete(p.id); deleting = null }, Modifier.weight(1f), prominent = true)
                    }
                }
            }
        }
    }
}

/** Stateless preset dialog body (rendered in tests). */
@Composable
fun PresetDialogContent(
    kind: PresetKind, presets: List<ShootingPreset>, name: String, onName: (String) -> Unit,
    plan: PresetPlan?, applying: String?, result: PresetResult?,
    onSave: () -> Unit, onPlan: (ShootingPreset) -> Unit, onApply: (ShootingPreset) -> Unit, onBack: () -> Unit,
    onRename: (ShootingPreset) -> Unit, onDelete: (ShootingPreset) -> Unit, onDismiss: () -> Unit,
) {
    GlassSurface(Modifier.widthIn(max = 460.dp).fillMaxWidth(), shape = RoundedCornerShape(28.dp), tone = GlassTone.Thick) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(t(if (kind == PresetKind.VIDEO) "Video presets" else "Photo presets"), style = ScaiType.title,
                    color = ScaiColors.TextPrimary, modifier = Modifier.weight(1f))
                if (plan != null || result != null) GlassIconButton(Icons.Rounded.ChevronLeft, t("Back"), onBack, size = 34.dp)
                Spacer(Modifier.width(6.dp))
                GlassIconButton(Icons.Rounded.Close, t("Close"), onDismiss, size = 34.dp)
            }
            Spacer(Modifier.height(8.dp))
            Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                when {
                    applying != null -> Text(t("Applying… each setting is confirmed by the camera before the next is sent."),
                        style = ScaiType.body, color = ScaiColors.Accent)
                    result != null -> ResultView(result)
                    plan != null -> PlanView(plan, onApply)
                    else -> PresetList(presets, onPlan, onRename, onDelete)
                }
            }
            if (plan == null && result == null && applying == null) {
                Spacer(Modifier.height(10.dp))
                Text(t("Save the camera's current settings"), style = ScaiType.caption, color = ScaiColors.TextTertiary)
                Spacer(Modifier.height(4.dp))
                TextInput(name, { if (it.length <= Presets.MAX_NAME) onName(it) }, t("Preset name"))
                Spacer(Modifier.height(8.dp))
                GlassButton(t("Save current settings"), onSave, Modifier.fillMaxWidth(), enabled = name.isNotBlank(), prominent = true)
                Text(t("A preset stores only values the camera reported. Applying sends only values the camera offers at that moment; the rest is listed as skipped."),
                    style = ScaiType.caption, color = ScaiColors.TextTertiary, modifier = Modifier.padding(top = 6.dp))
            }
        }
    }
}

@Composable
private fun PresetList(presets: List<ShootingPreset>, onPlan: (ShootingPreset) -> Unit, onRename: (ShootingPreset) -> Unit, onDelete: (ShootingPreset) -> Unit) {
    if (presets.isEmpty()) {
        Text(t("No presets saved yet. SCAI has no built-in presets, so nothing is changed on the camera until you save and apply one."),
            style = ScaiType.caption, color = ScaiColors.TextTertiary, modifier = Modifier.padding(vertical = 8.dp))
    }
    presets.forEach { p ->
        Row(Modifier.fillMaxWidth().clickable { onPlan(p) }.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(p.name, style = ScaiType.body, color = ScaiColors.TextPrimary, maxLines = 1)
                Text(listOfNotNull(if (p.values.size == 1) t("1 setting") else t("%d settings", p.values.size), p.cameraModel.ifBlank { null }).joinToString(" · "),
                    style = ScaiType.caption, color = ScaiColors.TextTertiary, maxLines = 1)
            }
            GlassIconButton(Icons.Rounded.ChevronRight, t("Review and apply"), { onPlan(p) }, size = 34.dp)
            GlassIconButton(Icons.Rounded.Edit, t("Rename"), { onRename(p) }, size = 34.dp)
            GlassIconButton(Icons.Rounded.Delete, t("Delete"), { onDelete(p) }, size = 34.dp)
        }
    }
}

private fun planColor(s: PlanStatus): Color = when (s) {
    PlanStatus.READY -> ScaiColors.Accent
    PlanStatus.ALREADY -> ScaiColors.Good
    else -> ScaiColors.TextTertiary
}

private fun planLabel(s: PlanStatus): String = when (s) {
    PlanStatus.READY -> "Will be sent"
    PlanStatus.ALREADY -> "Already set"
    PlanStatus.NOT_REPORTED -> "Not reported now"
    PlanStatus.READ_ONLY -> "Read-only now"
    PlanStatus.NOT_OFFERED -> "Value not offered"
    PlanStatus.STEP_ONLY -> "Steps only"
}

@Composable
private fun PlanView(plan: PresetPlan, onApply: (ShootingPreset) -> Unit) {
    Text(plan.preset.name, style = ScaiType.headline, color = ScaiColors.TextPrimary)
    if (!plan.modelMatches && plan.connectedModel != null) {
        UnavailableNote(t("Saved from %1\$s; connected camera is %2\$s. Values are camera-specific, so only those this camera offers are sent.",
            plan.preset.cameraModel, plan.connectedModel), Modifier.padding(top = 6.dp))
    }
    plan.blockedReason?.let { UnavailableNote(t(it), Modifier.padding(top = 6.dp)) }
    Spacer(Modifier.height(6.dp))
    plan.items.forEach { i ->
        Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(t(i.value.label), style = ScaiType.body, color = ScaiColors.TextPrimary, maxLines = 1)
                Text(listOfNotNull(i.currentLabel?.let { t("now %s", it) }, "→ ${i.value.valueLabel}").joinToString("  "),
                    style = ScaiType.caption, color = ScaiColors.TextTertiary, maxLines = 1)
            }
            StatusPill(t(planLabel(i.status)), planColor(i.status))
        }
    }
    Spacer(Modifier.height(10.dp))
    val canApply = plan.blockedReason == null && plan.toSend > 0
    GlassButton(when (plan.toSend) { 0 -> t("Nothing to send"); 1 -> t("Send 1 setting to the camera"); else -> t("Send %d settings to the camera", plan.toSend) },
        { onApply(plan.preset) }, Modifier.fillMaxWidth(), enabled = canApply, prominent = true)
    if (plan.skipped > 0) Text(if (plan.skipped == 1) t("1 saved setting will be skipped (see above).") else t("%d saved settings will be skipped (see above).", plan.skipped), style = ScaiType.caption,
        color = ScaiColors.TextSecondary, modifier = Modifier.padding(top = 6.dp))
}

@Composable
private fun ResultView(r: PresetResult) {
    val title = when {
        r.blockedReason != null -> t("Not applied")
        r.complete -> t("Applied: the camera confirmed every setting")
        r.applied > 0 -> t("Partly applied: %1\$d of %2\$d settings changed", r.applied, r.items.size)
        else -> t("No setting was changed")
    }
    Text(title, style = ScaiType.headline, color = if (r.complete) ScaiColors.Good else ScaiColors.Warn)
    r.blockedReason?.let { UnavailableNote(t(it), Modifier.padding(top = 6.dp)) }
    Spacer(Modifier.height(6.dp))
    r.items.forEach { i ->
        Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text("${t(i.value.label)} → ${i.value.valueLabel}", style = ScaiType.body, color = ScaiColors.TextPrimary, maxLines = 1)
                i.detail?.let { Text(t(it), style = ScaiType.caption, color = ScaiColors.TextTertiary) }
            }
            StatusPill(t(when (i.status) { ApplyStatus.APPLIED -> "Confirmed"; ApplyStatus.ALREADY -> "Already set"; ApplyStatus.SKIPPED -> "Skipped"; ApplyStatus.FAILED -> "Failed" }),
                when (i.status) { ApplyStatus.APPLIED, ApplyStatus.ALREADY -> ScaiColors.Good; ApplyStatus.SKIPPED -> ScaiColors.TextTertiary; ApplyStatus.FAILED -> ScaiColors.Rec })
        }
    }
}

@Composable
private fun NameEditDialog(title: String, initial: String, onDone: (String) -> Unit) {
    var text by remember { mutableStateOf(initial) }
    androidx.compose.ui.window.Dialog(onDismissRequest = { onDone("") }) {
        GlassSurface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(28.dp), tone = GlassTone.Thick) {
            Column(Modifier.padding(20.dp)) {
                Text(title, style = ScaiType.title, color = ScaiColors.TextPrimary)
                Spacer(Modifier.height(12.dp))
                TextInput(text, { if (it.length <= Presets.MAX_NAME) text = it }, t("Preset name"))
                Spacer(Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    GlassButton(t("Cancel"), { onDone("") }, Modifier.weight(1f))
                    GlassButton(t("Save"), { onDone(text) }, Modifier.weight(1f), prominent = true, enabled = text.isNotBlank())
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------- strip layout

/** Custom control layout for the monitor's exposure strip (a SCAI display preference only). */
@Composable
fun StripLayoutDialog(vm: AppViewModel, onDismiss: () -> Unit) {
    val settings by vm.settings.collectAsState()
    val layout = stripLayoutOf(settings.ui.stripLayout)
    fun save(l: List<PhotoSetting>) = vm.graph.settings.updateUi { it.copy(stripLayout = l.map { s -> s.name }) }
    androidx.compose.ui.window.Dialog(onDismissRequest = onDismiss) {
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
fun StripLayoutContent(layout: List<PhotoSetting>, onToggle: (PhotoSetting) -> Unit, onMove: (PhotoSetting, Int) -> Unit, onReset: () -> Unit, onDismiss: () -> Unit) {
    GlassSurface(Modifier.widthIn(max = 460.dp).fillMaxWidth(), shape = RoundedCornerShape(28.dp), tone = GlassTone.Thick) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(t("Exposure strip"), style = ScaiType.title, color = ScaiColors.TextPrimary, modifier = Modifier.weight(1f))
                GlassIconButton(Icons.Rounded.Restore, t("Reset layout"), onReset, size = 34.dp)
                Spacer(Modifier.width(6.dp))
                GlassIconButton(Icons.Rounded.Close, t("Close"), onDismiss, size = 34.dp)
            }
            Text(t("Choose and order the settings shown on the Monitor strip. Settings the camera does not report are hidden there anyway."),
                style = ScaiType.caption, color = ScaiColors.TextSecondary, modifier = Modifier.padding(vertical = 6.dp))
            Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                val others = PhotoSetting.entries.filter { it !in layout }
                (layout + others).forEach { s ->
                    val on = s in layout
                    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                        GlassIconButton(if (on) Icons.Rounded.Check else Icons.Rounded.Add, t(if (on) "Remove from strip" else "Add to strip"),
                            { onToggle(s) }, size = 34.dp, active = on)
                        Spacer(Modifier.width(8.dp))
                        Text(t(s.title), style = ScaiType.body, color = if (on) ScaiColors.TextPrimary else ScaiColors.TextTertiary, maxLines = 1,
                            modifier = Modifier.weight(1f))
                        if (on) {
                            GlassIconButton(Icons.Rounded.KeyboardArrowUp, t("Move earlier"), { onMove(s, -1) }, size = 34.dp, enabled = layout.indexOf(s) > 0)
                            GlassIconButton(Icons.Rounded.KeyboardArrowDown, t("Move later"), { onMove(s, 1) }, size = 34.dp, enabled = layout.indexOf(s) < layout.lastIndex)
                        }
                    }
                }
            }
            if (layout == ExposureStripSettings) Text(t("Default layout"), style = ScaiType.caption, color = ScaiColors.TextTertiary, modifier = Modifier.padding(top = 6.dp))
        }
    }
}

// ---------------------------------------------------------------------------- support

private fun levelColor(l: SupportLevel): Color = when (l) {
    SupportLevel.FULL -> ScaiColors.Good
    SupportLevel.PARTIAL -> ScaiColors.Warn
    else -> ScaiColors.TextTertiary
}

@Composable
fun WorkflowSupportDialog(report: WorkflowReport, onDismiss: () -> Unit) {
    androidx.compose.ui.window.Dialog(onDismissRequest = onDismiss) { WorkflowSupportContent(report, onDismiss) }
}

@Composable
fun WorkflowSupportContent(report: WorkflowReport, onDismiss: () -> Unit) {
    GlassSurface(Modifier.widthIn(max = 460.dp).fillMaxWidth(), shape = RoundedCornerShape(28.dp), tone = GlassTone.Thick) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(t("Workflow support"), style = ScaiType.title, color = ScaiColors.TextPrimary, modifier = Modifier.weight(1f))
                GlassIconButton(Icons.Rounded.Close, t("Close"), onDismiss, size = 34.dp)
            }
            Text(t("For this camera, connection and mode, from what the camera reports. Not yet verified on camera hardware."),
                style = ScaiType.caption, color = ScaiColors.TextSecondary, modifier = Modifier.padding(vertical = 6.dp))
            Column(Modifier.heightIn(max = 460.dp).verticalScroll(rememberScrollState())) {
                Text(t("Photo modes: %s", report.photoModes.joinToString { it.label }.ifEmpty { t("none reported") }), style = ScaiType.caption, color = ScaiColors.TextPrimary)
                Text(t("Video modes: %s", report.videoModes.joinToString { it.label }.ifEmpty { t("none reported") }), style = ScaiType.caption, color = ScaiColors.TextPrimary,
                    modifier = Modifier.padding(bottom = 6.dp))
                (report.cinema + report.extras).forEach { i ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                        Column(Modifier.weight(1f)) {
                            Text(t(i.name), style = ScaiType.body, color = ScaiColors.TextPrimary)
                            Text(t(i.reason), style = ScaiType.caption, color = ScaiColors.TextTertiary)
                        }
                        Spacer(Modifier.width(8.dp))
                        StatusPill(t(when (i.level) { SupportLevel.FULL -> "Supported"; SupportLevel.PARTIAL -> "Partial"; else -> "Unsupported" }), levelColor(i.level))
                    }
                }
            }
        }
    }
}

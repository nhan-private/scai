package app.scai.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.FlowRowScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import app.scai.core.live.MonitorFrame
import app.scai.settings.AspectGuide
import app.scai.settings.GridType
import app.scai.settings.HistogramChannels
import app.scai.settings.InputProfile
import app.scai.settings.MonitorSettings
import app.scai.settings.PreviewLayout
import app.scai.settings.SafeAreaPreset
import app.scai.settings.ScopeMode
import app.scai.settings.ScopePosition
import app.scai.settings.ScopeSize
import app.scai.settings.ScopesSource
import app.scai.settings.WaveformScale
import app.scai.ui.AppViewModel
import app.scai.ui.MonitorSourceKind
import app.scai.ui.ToastKind
import app.scai.ui.components.GlassChip
import app.scai.ui.components.GlassSegmented
import app.scai.ui.components.OptionPicker
import app.scai.ui.components.SheetHeader
import app.scai.ui.components.SliderRow
import app.scai.ui.glass.GlassKind
import app.scai.ui.glass.GlassSurface
import app.scai.ui.icons.Glyph
import app.scai.ui.t
import app.scai.ui.theme.ScaiColors
import app.scai.ui.theme.ScaiType
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.roundToInt

private fun percent(v: Float) = "${(v * 100).roundToInt()}%"
private inline fun <reified T : Enum<T>> next(v: T): T = enumValues<T>().let { it[(v.ordinal + 1) % it.size] }

/** Settings of the monitoring tools in four short pages, floating over the picture they change. */
@Composable
internal fun ToolsPanel(vm: AppViewModel, m: MonitorSettings, frameState: State<MonitorFrame?>, maxHeight: Dp, onClose: () -> Unit, modifier: Modifier = Modifier) {
    val luts by vm.graph.luts.luts.collectAsState()
    var page by rememberSaveable { mutableIntStateOf(0) }
    var picker by remember { mutableStateOf<String?>(null) }
    val set: ((MonitorSettings) -> MonitorSettings) -> Unit = { vm.graph.settings.updateMonitor(it) }
    GlassSurface(modifier.widthIn(max = 460.dp).fillMaxWidth(), radius = 26.dp, kind = GlassKind.Panel) {
        Column(Modifier.heightIn(max = maxHeight).padding(top = 12.dp)) {
            SheetHeader(t("Monitoring tools"), onClose, Modifier.padding(start = 18.dp, end = 12.dp))
            GlassSegmented(listOf(t("Exposure"), t("Scopes"), t("Guides"), t("Colour")), page, { page = it }, Modifier.padding(start = 14.dp, end = 14.dp, top = 10.dp, bottom = 4.dp))
            val scroll = rememberScrollState()
            LaunchedEffect(page) { scroll.scrollTo(0) }
            Column(Modifier.weight(1f, fill = false).verticalScroll(scroll).padding(top = 8.dp, bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                when (page) {
                    0 -> ExposureTools(m, set)
                    1 -> ScopeTools(vm, m, set)
                    2 -> GuideTools(m, set) { picker = it }
                    else -> ColourTools(vm, m, luts.map { it.fileName to it.title }, set) { picker = it }
                }
            }
        }
    }
    val done = { picker = null }
    when (picker) {
        "grid" -> OptionPicker(t("Grid"), listOf("Off" to t("Off")) + listOf(GridType.Thirds, GridType.Quarters, GridType.Crosshair, GridType.Square, GridType.Custom).map { it.name to t(gridLabel(it)) },
            if (m.grid) m.gridType.name else "Off", { k -> set { if (k == "Off") it.copy(grid = false) else it.copy(grid = true, gridType = GridType.valueOf(k)) }; done() }, done)
        "aspect" -> OptionPicker(t("Frame guide"), AspectGuide.entries.map { it.name to t(it.label) }, m.aspect.name, { k -> set { it.copy(aspect = AspectGuide.valueOf(k)) }; done() }, done)
        "anamorphic" -> OptionPicker(t("Anamorphic desqueeze"), listOf("1.0" to t("Off"), "1.33" to "1.33×", "1.5" to "1.5×", "1.6" to "1.6×", "1.8" to "1.8×", "2.0" to "2.0×"),
            String.format(Locale.US, "%.2f", m.anamorphic).trimEnd('0').trimEnd('.').let { if (it == "1") "1.0" else if (it == "2") "2.0" else it }, { k -> set { it.copy(anamorphic = k.toFloat()) }; done() }, done)
        "profile" -> OptionPicker(t("Picture profile on the camera"), listOf("Rec709" to "Rec.709", "SLog3" to "S-Log3 → Rec.709", "Hlg" to "HLG → Rec.709"), m.profile.name, { k -> set { it.copy(profile = InputProfile.valueOf(k)) }; done() }, done)
        "manage" -> LutLibrary(vm, luts, m.lutFile, frameState, onDismiss = done)
        "lut" -> OptionPicker("LUT", listOf("" to t("None")) + luts.map { it.fileName to "${it.title} · ${it.kind} ${it.size}" }, m.lutFile ?: "", { k -> set { it.copy(lutFile = k.ifEmpty { null }, lutEnabled = true) }; done() }, done)
    }
}

@Composable
private fun Chips(content: @Composable FlowRowScope.() -> Unit) =
    FlowRow(Modifier.fillMaxWidth().padding(horizontal = 14.dp), horizontalArrangement = Arrangement.spacedBy(7.dp), verticalArrangement = Arrangement.spacedBy(7.dp), content = content)

@Composable
private fun Note(text: String) = Text(text, style = ScaiType.caption, color = ScaiColors.TextTertiary, modifier = Modifier.padding(horizontal = 16.dp, vertical = 3.dp))

private val LineColors = listOf(0xFFFFFFFF to "White", 0xFFFFD60A to "Yellow", 0xFF64D2FF to "Light blue", 0xFF30D158 to "Green", 0xFFFF2D55 to "Red")

@Composable
private fun Swatches(title: String, selected: Int, onPick: (Int) -> Unit) = Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
    Text(title, style = ScaiType.headline, color = ScaiColors.TextPrimary, modifier = Modifier.weight(1f))
    LineColors.forEach { (argb, name) ->
        val on = selected == argb.toInt()
        val label = t(name)
        Box(Modifier.size(40.dp).clip(CircleShape).selectable(on, role = Role.RadioButton) { onPick(argb.toInt()) }.semantics { contentDescription = label }
            .drawBehind { if (on) drawCircle(Color.White, 16.dp.toPx(), style = Stroke(2.dp.toPx())) }, contentAlignment = Alignment.Center) {
            Box(Modifier.size(24.dp).background(Color(argb), CircleShape))
        }
    }
}

@Composable
private fun ExposureTools(m: MonitorSettings, set: ((MonitorSettings) -> MonitorSettings) -> Unit) {
    Chips {
        GlassChip(t("Focus Peaking"), m.peaking, { set { it.withTool(4, !it.peaking) } }, icon = Glyph.Peaking)
        GlassChip(t("Zebra"), m.zebra, { set { it.withTool(1, !it.zebra) } }, icon = Glyph.Zebra)
        GlassChip(t("False Color"), m.falseColor, { set { it.withTool(2, !it.falseColor) } }, icon = Glyph.FalseColor)
        GlassChip(t("Exposure meter"), m.exposureMeter, { set { it.copy(exposureMeter = !it.exposureMeter) } }, icon = Glyph.Ev)
        GlassChip(t("Clipping warning"), m.clipWarning, { set { it.copy(clipWarning = !it.clipWarning) } }, icon = Glyph.Alert)
    }
    if (m.peaking) {
        SliderRow(t("Peaking sensitivity"), m.peakingSensitivity, 0f..1f, percent(m.peakingSensitivity), { v -> set { it.copy(peakingSensitivity = v) } })
        Swatches(t("Peaking colour"), m.peakingColor) { c -> set { it.copy(peakingColor = c) } }
        Chips { GlassChip(t("Ignore noise"), m.peakingNoiseFilter, { set { it.copy(peakingNoiseFilter = !it.peakingNoiseFilter) } }) }
    }
    if (m.zebra) {
        SliderRow(t("Zebra on highlights"), m.zebraLevel.toFloat(), 70f..105f, "${m.zebraLevel}%", { v -> set { it.copy(zebraLevel = v.roundToInt()) } })
        SliderRow(t("Zebra on shadows"), m.zebraLowLevel.toFloat(), 0f..20f, if (m.zebraLowLevel == 0) t("Off") else "${m.zebraLowLevel}%", { v -> set { it.copy(zebraLowLevel = v.roundToInt()) } })
    }
    if (m.falseColor) SliderRow(t("False Color strength"), m.falseColorOpacity, 0.2f..1f, percent(m.falseColorOpacity), { v -> set { it.copy(falseColorOpacity = v) } })
    if (m.clipWarning) {
        SliderRow(t("Highlights turn red"), m.highlightWarnLevel.toFloat(), 80f..100f, "≥ ${m.highlightWarnLevel}%", { v -> set { it.copy(highlightWarnLevel = v.roundToInt()) } })
        SliderRow(t("Shadows turn blue"), m.shadowWarnLevel.toFloat(), 0f..20f, if (m.shadowWarnLevel == 0) t("Off") else "≤ ${m.shadowWarnLevel}%", { v -> set { it.copy(shadowWarnLevel = v.roundToInt()) } })
    }
    Note(t("The tools measure the picture on this screen, a compressed 8-bit preview. Use them as a guide; the recorded signal can differ."))
}

@Composable
private fun ScopeTools(vm: AppViewModel, m: MonitorSettings, set: ((MonitorSettings) -> MonitorSettings) -> Unit) {
    val context = LocalContext.current
    val microphone = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted -> if (granted) vm.graph.monitoring.retryAudio() }
    Chips {
        GlassChip(t("Histogram"), m.histogram, { set { it.withScope(1, !it.histogram) } }, icon = Glyph.Histogram)
        GlassChip(t("RGB Histogram"), m.rgbHistogram, { set { it.copy(rgbHistogram = !it.rgbHistogram) } }, icon = Glyph.Histogram)
        GlassChip(t("Waveform"), m.waveform, { set { it.withScope(2, !it.waveform) } }, icon = Glyph.Waveform)
        GlassChip(t("Vectorscope"), m.vectorscope, { set { it.withScope(4, !it.vectorscope) } }, icon = Glyph.Vectorscope)
        GlassChip(t("Hue and saturation"), m.hueSatPanel, { set { it.copy(hueSatPanel = !it.hueSatPanel) } })
        GlassChip(t("Audio level"), m.audioMeters, {
            // The camera's USB audio is a recording input: Android requires the microphone permission.
            if (!m.audioMeters && ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) microphone.launch(Manifest.permission.RECORD_AUDIO)
            set { it.copy(audioMeters = !it.audioMeters) }
        }, icon = Glyph.Audio)
    }
    // Each of these chips shows its current value; a tap moves on to the next one.
    Text(t("Display"), style = ScaiType.headline, color = ScaiColors.TextPrimary, modifier = Modifier.padding(start = 16.dp, top = 8.dp))
    Chips {
        if (m.rgbHistogram) GlassChip(t("Channels") + ": " + t(when (m.histogramChannels) { HistogramChannels.RGB -> "RGB"; HistogramChannels.RED -> "Red"; HistogramChannels.GREEN -> "Green"; HistogramChannels.BLUE -> "Blue" }), false,
            { set { it.copy(histogramChannels = next(it.histogramChannels)) } })
        GlassChip(t("Waveform") + ": " + t(waveformModeLabel(m.scopeMode)), false, { set { it.copy(scopeMode = next<ScopeMode>(it.scopeMode)) } })
        GlassChip(t("Waveform scale") + ": " + t(if (m.waveformScale == WaveformScale.PERCENT) "percent" else "8-bit"), false, { set { it.copy(waveformScale = next(it.waveformScale)) } })
        GlassChip(t("Vectorscope zoom") + ": ${m.vectorscopeZoom}×", false, { set { it.copy(vectorscopeZoom = if (it.vectorscopeZoom == 2) 1 else 2) } })
        GlassChip(t("Measure") + ": " + t(if (m.scopesSource == ScopesSource.Display) "picture on screen" else "camera signal"), false, { set { it.copy(scopesSource = next(it.scopesSource)) } })
        GlassChip(t("Position") + ": " + t(when (m.scopePosition) { ScopePosition.BottomStart -> "bottom left"; ScopePosition.BottomEnd -> "bottom right"; ScopePosition.TopStart -> "top left"; ScopePosition.TopEnd -> "top right" }), false,
            { set { it.copy(scopePosition = next(it.scopePosition)) } })
        GlassChip(t("Size") + ": " + t(when (m.scopeSize) { ScopeSize.Small -> "small"; ScopeSize.Medium -> "medium"; ScopeSize.Large -> "large" }), false, { set { it.copy(scopeSize = next(it.scopeSize)) } })
    }
    SliderRow(t("Scope opacity"), m.scopeOpacity, 0.3f..1f, percent(m.scopeOpacity), { v -> set { it.copy(scopeOpacity = v) } })
    if (m.vectorscope || m.hueSatPanel) Note(t("Vectorscope: BT.709 colour of the 8-bit preview. The boxes are the 75% colour bars, the line is a typical skin tone. Hue is the angle, saturation the distance from the centre."))
}

@Composable
private fun GuideTools(m: MonitorSettings, set: ((MonitorSettings) -> MonitorSettings) -> Unit, open: (String) -> Unit) {
    Chips {
        GlassChip(t("Show guides"), m.overlaysVisible, { set { it.copy(overlaysVisible = !it.overlaysVisible) } }, icon = if (m.overlaysVisible) Glyph.Layers else Glyph.LayersOff)
        GlassChip(t("Grid") + ": " + t(if (m.grid) gridLabel(m.gridType) else "Off"), m.grid, { open("grid") }, icon = Glyph.Grid)
        GlassChip(t("Frame") + ": " + (if (m.aspect == AspectGuide.Custom) String.format(Locale.US, "%.2f:1", m.customAspect) else t(m.aspect.label)), m.aspect != AspectGuide.None, { open("aspect") }, icon = Glyph.Aspect)
        GlassChip(t("Diagonals"), m.diagonals, { set { it.copy(diagonals = !it.diagonals) } })
        GlassChip(t("Centre mark"), m.centerMark, { set { it.copy(centerMark = !it.centerMark) } })
        GlassChip(t("Safe areas"), m.safeAreas, { set { it.copy(safeAreas = !it.safeAreas) } })
        if (m.safeAreas) GlassChip(t(if (m.safeAreaPreset == SafeAreaPreset.Classic) "Action 90% · Title 80%" else "Action 93% · Title 90%"), false, { set { it.copy(safeAreaPreset = next(it.safeAreaPreset)) } })
        GlassChip(t("Focus frames"), m.focusIndicators, { set { it.copy(focusIndicators = !it.focusIndicators) } }, icon = Glyph.Focus)
        GlassChip(t("Info bar"), m.showInfoBar, { set { it.copy(showInfoBar = !it.showInfoBar) } }, icon = Glyph.Info)
    }
    Text(t("Picture"), style = ScaiType.headline, color = ScaiColors.TextPrimary, modifier = Modifier.padding(start = 16.dp, top = 8.dp))
    Chips {
        GlassChip(t(if (m.previewLayout == PreviewLayout.Fit) "Whole picture" else "Fill the screen"), m.previewLayout == PreviewLayout.Fill, { set { it.copy(previewLayout = next(it.previewLayout)) } }, icon = Glyph.Fit)
        GlassChip(t("Rotate 90°"), m.extraRotation != 0, { set { it.copy(extraRotation = (it.extraRotation + 1) % 4) } }, icon = Glyph.Rotate)
        GlassChip(t("Mirror"), m.mirror, { set { it.copy(mirror = !it.mirror) } })
        GlassChip(t("Anamorphic") + ": " + if (m.anamorphic > 1.01f) String.format(Locale.US, "%.2f×", m.anamorphic) else t("Off"), m.anamorphic > 1.01f, { open("anamorphic") })
    }
    if (m.grid && m.gridType == GridType.Custom) SliderRow(t("Grid columns"), m.gridCols.toFloat(), 2f..12f, "${m.gridCols}", { v -> set { it.copy(gridCols = v.roundToInt()) } }, steps = 9)
    if (m.grid && (m.gridType == GridType.Custom || m.gridType == GridType.Square)) SliderRow(t("Grid rows"), m.gridRows.toFloat(), 2f..12f, "${m.gridRows}", { v -> set { it.copy(gridRows = v.roundToInt()) } }, steps = 9)
    if (m.aspect == AspectGuide.Custom) SliderRow(t("Frame width to height"), m.customAspect, MonitorSettings.MIN_CUSTOM_ASPECT..MonitorSettings.MAX_CUSTOM_ASPECT, String.format(Locale.US, "%.2f:1", m.customAspect),
        { v -> set { it.copy(customAspect = (v * 100).roundToInt() / 100f) } })
    Swatches(t("Line colour"), m.guideColor) { c -> set { it.copy(guideColor = c) } }
    SliderRow(t("Line opacity"), m.guideOpacity, 0.15f..1f, percent(m.guideOpacity), { v -> set { it.copy(guideOpacity = v) } })
    SliderRow(t("Sharpen the picture"), m.sharpen, 0f..1f, if (m.sharpen <= 0f) t("Off") else percent(m.sharpen), { v -> set { it.copy(sharpen = if (v < 0.05f) 0f else v) } })
    if (m.sharpen > 0f) Note(t("Sharpening only changes the picture on this screen, not the tools or your files. It also makes preview noise easier to see."))
}

@Composable
private fun ColourTools(vm: AppViewModel, m: MonitorSettings, luts: List<Pair<String, String>>, set: ((MonitorSettings) -> MonitorSettings) -> Unit, open: (String) -> Unit) {
    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let { vm.importLut(it) } }
    Chips {
        GlassChip(t("Picture profile") + ": " + profileName(m.profile), m.profile != InputProfile.Rec709, { open("profile") }, icon = Glyph.Camera)
        GlassChip("LUT: " + (luts.firstOrNull { it.first == m.lutFile }?.second ?: t("None")), m.lutFile != null && m.lutEnabled, { open("lut") }, icon = Glyph.Lut)
        if (m.lutFile != null) GlassChip(t("Show the LUT"), m.lutEnabled, { set { it.copy(lutEnabled = !it.lutEnabled) } })
        if (m.lutFile != null && m.lutEnabled) GlassChip(t("Before and after"), m.lutCompare, { set { it.copy(lutCompare = !it.lutCompare) } }, icon = Glyph.Compare)
        if (luts.size > 1) {
            GlassChip(t("Previous LUT"), false, { vm.stepLut(false) }, icon = Glyph.ChevronLeft)
            GlassChip(t("Next LUT"), false, { vm.stepLut(true) }, icon = Glyph.ChevronRight)
        }
        GlassChip(t("Import a LUT"), false, { importer.launch(arrayOf("*/*")) }, icon = Glyph.FolderAdd)
        if (luts.isNotEmpty()) GlassChip(t("LUT library"), false, { open("manage") }, icon = Glyph.Folder)
        GlassChip(t("Reset the view"), false, { vm.resetMonitorView() }, icon = Glyph.Restore)
    }
    if (m.lutFile != null) SliderRow(t("LUT strength"), m.lutIntensity, 0f..1f, percent(m.lutIntensity), { v -> set { it.copy(lutIntensity = v) } })
    if (m.lutFile != null && m.lutEnabled && m.profile != InputProfile.Rec709) Note(t("The LUT replaces SCAI's own S-Log3 or HLG conversion. The two are never used together."))
    if (m.profile != InputProfile.Rec709 && m.lutFile == null) Note(t("Without a LUT, SCAI only converts S-Log3 and HLG brightness, not the colour range. For true colours, import a LUT made for your camera."))
    Note(t("A LUT only changes the picture on this screen. It is never sent to the camera or written into your files."))
}

private fun gridLabel(g: GridType) = when (g) {
    GridType.Thirds, GridType.Off -> "Rule of thirds"
    GridType.Quarters -> "Quarters"
    GridType.Crosshair -> "Crosshair"
    GridType.Square -> "Square"
    GridType.Custom -> "Custom"
}

/** Camera picture, or a video device on the phone's USB port (USB Streaming, HDMI capture). */
@Composable
internal fun SourcePicker(vm: AppViewModel, onDismiss: () -> Unit) {
    val sources by vm.graph.videoSource.sources.collectAsState()
    val currentSource by vm.monitorSource.collectAsState()
    val appSettings by vm.settings.collectAsState()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var wanted by remember { mutableStateOf<String?>(null) }
    val permission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) wanted?.let { vm.graph.settings.setVideoSource(it); vm.setMonitorSource(MonitorSourceKind.VIDEO_DEVICE) }
        else vm.toast("Android only shows a USB video device to apps with camera access. Allow it for SCAI in Android settings, then choose the device again.", ToastKind.PROBLEM)
        onDismiss()
    }
    OptionPicker(
        t("Video source"), listOf("camera" to t("Camera, over USB or Wi-Fi")) + sources.map { it.id to t(it.label) },
        if (currentSource == MonitorSourceKind.CAMERA) "camera" else appSettings.videoSource,
        onPick = { key ->
            if (key == "camera") { vm.setMonitorSource(MonitorSourceKind.CAMERA); onDismiss() }
            else if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
                vm.graph.settings.setVideoSource(key); vm.setMonitorSource(MonitorSourceKind.VIDEO_DEVICE); onDismiss()
            } else { wanted = key; scope.launch { permission.launch(Manifest.permission.CAMERA) } }
        },
        onDismiss = onDismiss,
        note = if (vm.graph.videoSource.hasExternalSupport) null else t("This phone reports no support for USB video devices, so USB Streaming and HDMI capture may not work."),
    )
}

package app.scai.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.scai.core.camera.CameraProp
import app.scai.core.camera.Capability
import app.scai.core.camera.FocusState
import app.scai.core.camera.MagnifierAction
import app.scai.core.camera.PropGroup
import app.scai.core.camera.PropId
import app.scai.core.camera.Workflow
import app.scai.core.connection.LinkState
import app.scai.ui.AppViewModel
import app.scai.ui.HoldLiveView
import app.scai.ui.components.ButtonKind
import app.scai.ui.components.CameraPicture
import app.scai.ui.components.EmptyState
import app.scai.domain.DialPriority
import app.scai.ui.components.FocusClearOfBars
import app.scai.ui.components.GlassButton
import app.scai.ui.components.GlassCard
import app.scai.ui.components.GlassChip
import app.scai.ui.components.GlassIconButton
import app.scai.ui.components.GlassSegmented
import app.scai.ui.components.HoldButton
import app.scai.ui.components.OptionPicker
import app.scai.ui.components.PAGE_MARGIN
import app.scai.ui.components.Page
import app.scai.ui.components.RollingValue
import app.scai.ui.components.ScreenTitle
import app.scai.ui.components.SectionHeader
import app.scai.ui.components.StatusPill
import app.scai.ui.components.UnavailableNote
import app.scai.ui.components.fadeEnds
import app.scai.ui.components.fadeUnderBars
import app.scai.ui.components.focusColor
import app.scai.ui.components.haptic
import app.scai.ui.components.rise
import app.scai.ui.components.sides
import app.scai.ui.components.statusBarHeight
import app.scai.ui.glass.GlassKind
import app.scai.ui.glass.GlassSurface
import app.scai.ui.glass.touchFeedback
import app.scai.ui.icons.Glyph
import app.scai.ui.icons.ScaiIcon
import app.scai.ui.cameraValue
import app.scai.ui.t
import app.scai.ui.theme.Appearance
import app.scai.ui.theme.DarkPalette
import app.scai.ui.theme.Motion
import app.scai.ui.theme.ScaiColors
import app.scai.ui.theme.ScaiType
import app.scai.ui.theme.Tokens

private val groupOrder = listOf(PropGroup.EXPOSURE, PropGroup.FOCUS, PropGroup.COLOR, PropGroup.SHOOTING, PropGroup.FILE, PropGroup.ADVANCED)

private fun groupLabel(g: PropGroup): String = when (g) {
    PropGroup.EXPOSURE -> "Exposure"; PropGroup.FOCUS -> "Focus"; PropGroup.COLOR -> "Colour"
    PropGroup.SHOOTING -> "Shooting"; PropGroup.FILE -> "File"; PropGroup.ADVANCED -> "Other"
}

/** Groups offered as filters on the "All settings" view; files and shooting belong together. */
private val filters = listOf("All" to groupOrder, "Exposure" to listOf(PropGroup.EXPOSURE), "Focus" to listOf(PropGroup.FOCUS), "Colour" to listOf(PropGroup.COLOR), "File" to listOf(PropGroup.FILE, PropGroup.SHOOTING))

@Composable
fun ControlScreen(vm: AppViewModel, bars: PaddingValues, onConnect: () -> Unit) {
    HoldLiveView(vm)
    val props by vm.props.collectAsState()
    val caps by vm.caps.collectAsState()
    val link by vm.link.collectAsState()
    var picking by remember { mutableStateOf<CameraProp?>(null) }
    var view by rememberSaveable { mutableIntStateOf(0) }
    var filter by rememberSaveable { mutableIntStateOf(0) }
    var showUnexplained by rememberSaveable { mutableStateOf(false) }
    val dials = remember(props) { DialPriority.of(props) }
    val (settings, unexplained) = remember(props) { props.partition { !it.unexplained } }

    if (link !is LinkState.Connected || Capability.PROPERTY_CONTROL !in caps) {
        Page(bars) {
            ScreenTitle(t("Control"), Modifier.rise(0))
            GlassCard(Modifier.rise(1)) {
                val connected = link is LinkState.Connected
                EmptyState(Glyph.Sliders, t(if (connected) "Settings cannot be changed here" else "No camera connected"),
                    t(if (connected) "This connection only copies files. To change settings, use USB with PC Remote, or Wi-Fi."
                    else "Connect your camera to change shutter speed, aperture, ISO and more from this phone.")) {
                    GlassButton(t(if (connected) "Change connection" else "Connect a camera"), onConnect, Modifier.fillMaxWidth(), icon = Glyph.Connect, kind = ButtonKind.Primary)
                }
            }
        }
        return
    }
    val top = statusBarHeight()
    Box(Modifier.fillMaxSize().padding(bars.sides()).fadeUnderBars(top, bars), contentAlignment = Alignment.TopCenter) {
        FocusClearOfBars(top, bars.calculateBottomPadding()) {
            LazyVerticalGrid(
                GridCells.Adaptive(150.dp), Modifier.widthIn(max = 760.dp).fillMaxSize(),
                contentPadding = PaddingValues(start = PAGE_MARGIN, end = PAGE_MARGIN, top = top + 8.dp, bottom = bars.calculateBottomPadding() + 8.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                wide("head") {
                    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                        ScreenTitle(t("Control"))
                        ControlHeader(vm, caps)
                        StaleSettingsNote(vm)
                        GlassSegmented(listOf(t("Photo"), t("Video"), t("All settings")), view, { view = it })
                    }
                }
                dials?.let { d -> wide("dials") { DialPriorityCard(d) { vm.setProperty(d.prop, d.target.key) } } }
                if (view < 2) {
                    val workflow = if (view == 1) Workflow.VIDEO else Workflow.PHOTO
                    wide("workflow$view") { WorkflowCard(vm, workflow) }
                    wide("controls$view") {
                        Column {
                            if (view == 1) VideoControlsPanel(vm) { FocusPanel(vm, caps) } else PhotoControlsPanel(vm) { FocusPanel(vm, caps) }
                        }
                    }
                    wide("colour") { ColourWorkflowCard(vm) }
                } else {
                    wide("filter") {
                        val scroll = rememberScrollState()
                        Row(Modifier.fillMaxWidth().fadeEnds(scroll).horizontalScroll(scroll), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            filters.forEachIndexed { i, (name, _) -> GlassChip(t(name), filter == i, { filter = i }) }
                        }
                    }
                    for (g in filters[filter].second) {
                        val list = settings.filter { it.group == g }
                        if (list.isEmpty() && g != PropGroup.FOCUS) continue
                        wide("title$g") { SectionHeader(t(groupLabel(g)), Modifier.padding(top = 0.dp)) }
                        if (g == PropGroup.FOCUS) wide("focus") { FocusPanel(vm, caps) }
                        items(list, key = { it.code + it.id }) { p -> PropTile(p, onPick = { picking = p }, onStep = { d -> vm.stepProperty(p, d) }) }
                    }
                    if (filter == 0 && unexplained.isNotEmpty()) {
                        wide("unexplained") {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                SectionHeader(t("Unexplained values"), Modifier.padding(top = 0.dp))
                                Text(t("The camera also reports %d values whose meaning SCAI does not know. They are only shown here and never changed.", unexplained.size), style = ScaiType.body, color = ScaiColors.TextSecondary)
                                GlassButton(t(if (showUnexplained) "Hide them" else "Show them"), { showUnexplained = !showUnexplained }, icon = if (showUnexplained) Glyph.ChevronUp else Glyph.ChevronDown)
                            }
                        }
                        if (showUnexplained) items(unexplained, key = { it.code + it.id }) { p -> PropTile(p, onPick = {}, onStep = {}) }
                    }
                }
                wide("note") {
                    UnavailableNote(t("SCAI shows only the settings this camera reports. A lock marks what cannot be changed in the current mode, such as the aperture in S mode. A new value appears once the camera confirms it."),
                        Modifier.padding(top = 8.dp), icon = Glyph.Info)
                }
            }
        }
    }
    picking?.let { p ->
        OptionPicker(t(p.label), p.options.map { it.key to cameraValue(it.label) }, p.currentKey, onPick = { k -> vm.setProperty(p, k); picking = null }, onDismiss = { picking = null })
    }
}

/** Grid row across all columns. */
private fun LazyGridScope.wide(key: String, content: @Composable () -> Unit) = item(key = key, span = { GridItemSpan(maxLineSpan) }) { content() }

/** Lets the user move settings that have a dial on the camera to the phone, and back ([DialPriority]). */
@Composable
internal fun DialPriorityCard(d: DialPriority, onSwitch: () -> Unit) = GlassCard(padding = PaddingValues(16.dp), gap = 10.dp) {
    Text(t(if (d.phoneDecides) "SCAI decides the camera's settings" else "The camera decides some settings"), style = ScaiType.headline, color = ScaiColors.TextPrimary)
    Text(if (d.phoneDecides) t("Dials and switches on the camera may have no effect now. The camera gets this back when you disconnect.")
        else t("%s: these can only be changed on the camera now. SCAI can take over until you disconnect. Dials and switches on the camera may then have no effect.", d.locked.map { t(it.title) }.joinToString()),
        style = ScaiType.body, color = ScaiColors.TextSecondary)
    GlassButton(t(if (d.phoneDecides) "Give it back to the camera" else "Change from the phone"), onSwitch, icon = if (d.phoneDecides) Glyph.Camera else Glyph.Sliders)
}

/** Shown only while the camera's settings could not be read: the values are the last ones read. */
@Composable
private fun StaleSettingsNote(vm: AppViewModel) {
    val status by vm.status.collectAsState()
    if (status.propertiesStale) UnavailableNote(t("The camera's settings could not be read. The values below are the last ones and may have changed."), icon = Glyph.Warning)
}

@Composable
private fun ControlHeader(vm: AppViewModel, caps: Set<Capability>) {
    val status by vm.status.collectAsState()
    val session by vm.session.collectAsState()
    val touch = Capability.TOUCH_AF in caps
    GlassSurface(Modifier.fillMaxWidth()) {
        Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Appearance(DarkPalette) {
                CameraPicture(vm, Modifier.size(140.dp, 94.dp).clip(RoundedCornerShape(16.dp)), if (touch) ({ u, v -> vm.touchFocus(u, v) }) else null) {
                    ScaiIcon(Glyph.Video, null, Modifier.align(Alignment.Center), tint = ScaiColors.TextTertiary)
                }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                Text(session?.identity?.displayName?.let { t(it) } ?: "", style = ScaiType.title, color = ScaiColors.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    status.batteryPercent?.let { StatusPill("$it%", if (it < 15) ScaiColors.Bad else ScaiColors.Good, icon = Glyph.Battery) }
                    val f = status.focus
                    if (f != FocusState.IDLE) StatusPill(t(when (f) { FocusState.FOCUSED -> "In focus"; FocusState.FOCUSING -> "Focusing"; else -> "Not in focus" }), focusColor(f))
                }
                if (touch) Text(t("Tap the picture to focus there"), style = ScaiType.caption, color = ScaiColors.TextTertiary)
            }
        }
    }
}

@Composable
private fun PropTile(p: CameraProp, onPick: () -> Unit, onStep: (Int) -> Unit) {
    val src = remember { MutableInteractionSource() }
    val tap = haptic()
    val canPick = p.writable && p.options.isNotEmpty()
    val value = cameraValue(p.valueLabel)
    val name = "${t(p.label)}: $value"
    GlassSurface(Modifier.fillMaxWidth().touchFeedback(src, Tokens.pressCard, 22.dp), radius = 22.dp, kind = GlassKind.Tile) {
        Column(
            Modifier.fillMaxWidth().clickable(src, null, enabled = canPick, role = Role.Button) { tap(); onPick() }.semantics { contentDescription = name }.heightIn(min = 78.dp).padding(horizontal = 15.dp, vertical = 13.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                Text(t(p.label), style = ScaiType.caption, color = ScaiColors.TextSecondary, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (!p.writable) ScaiIcon(Glyph.Lock, t("Read-only"), Modifier.size(14.dp), tint = ScaiColors.TextTertiary)
            }
            RollingValue(value, p.options.indexOfFirst { it.key == p.currentKey }, ScaiType.title, if (p.enabled) ScaiColors.TextPrimary else ScaiColors.TextTertiary)
            if (p.stepOnly) Row(Modifier.padding(top = 5.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GlassIconButton(Glyph.Minus, t("Decrease"), { onStep(-1) }, size = 36.dp)
                GlassIconButton(Glyph.Plus, t("Increase"), { onStep(1) }, size = 36.dp)
            } else if (p.id == PropId.OTHER) Text(p.code, style = ScaiType.code, color = ScaiColors.TextTertiary)
        }
    }
}

@Composable
private fun FocusPanel(vm: AppViewModel, caps: Set<Capability>) {
    val status by vm.status.collectAsState()
    GlassCard(padding = PaddingValues(16.dp), gap = 12.dp) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(13.dp)) {
            FocusRing(status.focus)
            Column(Modifier.weight(1f)) {
                Text(t("Autofocus"), style = ScaiType.headline, color = ScaiColors.TextPrimary)
                Text(t(when {
                    Capability.HALF_PRESS in caps && Capability.TOUCH_AF in caps -> "Hold AF to focus, or tap the picture above."
                    Capability.HALF_PRESS in caps -> "Hold AF to focus."
                    Capability.TOUCH_AF in caps -> "Tap the picture above to focus."
                    else -> "This connection has no focus control. Focus on the camera."
                }), style = ScaiType.caption, color = ScaiColors.TextSecondary)
            }
            if (Capability.HALF_PRESS in caps) HoldButton(t("AF"), t("Hold to focus"), onDown = { vm.halfPress(true) }, onUp = { vm.halfPress(false) }, size = 58.dp)
        }
        if (Capability.HALF_PRESS in caps && Capability.TOUCH_AF !in caps) UnavailableNote(t("This camera does not report touch AF on this connection."))
        if (Capability.MANUAL_FOCUS_DRIVE in caps) {
            Text(t("Manual focus"), style = ScaiType.headline, color = ScaiColors.TextPrimary)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                GlassIconButton(Glyph.Back, t("Nearer, large step"), { vm.driveFocus(-7) })
                GlassIconButton(Glyph.ChevronLeft, t("Nearer, small step"), { vm.driveFocus(-1) })
                Text(t("Near · Far"), style = ScaiType.caption, color = ScaiColors.TextSecondary, modifier = Modifier.weight(1f), textAlign = TextAlign.Center)
                GlassIconButton(Glyph.ChevronRight, t("Farther, small step"), { vm.driveFocus(1) })
                GlassIconButton(Glyph.Forward, t("Farther, large step"), { vm.driveFocus(7) })
            }
            Text(t("Works in MF and DMF. The outer buttons move about 7 times as far."), style = ScaiType.caption, color = ScaiColors.TextTertiary)
        } else UnavailableNote(t("SCAI cannot turn the focus ring on this connection. Use the ring on the lens, or connect over USB with PC Remote."))
        if (Capability.FOCUS_MAGNIFY in caps) FocusMagnifierRow(vm, Capability.FOCUS_MAGNIFY_MOVE in caps)
    }
}

/**
 * Phase 13: the camera's own focus magnifier (shown only when the camera lists its magnifier
 * controls). SCAI presses the camera's keys; the camera magnifies its live view itself.
 */
@Composable
private fun FocusMagnifierRow(vm: AppViewModel, canMove: Boolean) {
    Text(t("Camera focus magnifier"), style = ScaiType.headline, color = ScaiColors.TextPrimary)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        GlassButton(t("Magnify"), { vm.focusMagnifier(MagnifierAction.STEP) }, icon = Glyph.ZoomIn)
        GlassButton(t("Exit"), { vm.focusMagnifier(MagnifierAction.EXIT) }, icon = Glyph.ZoomOut)
    }
    if (canMove) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        GlassIconButton(Glyph.ChevronLeft, t("Move magnified area left"), { vm.focusMagnifier(MagnifierAction.LEFT) })
        GlassIconButton(Glyph.ChevronUp, t("Move magnified area up"), { vm.focusMagnifier(MagnifierAction.UP) })
        GlassIconButton(Glyph.ChevronDown, t("Move magnified area down"), { vm.focusMagnifier(MagnifierAction.DOWN) })
        GlassIconButton(Glyph.ChevronRight, t("Move magnified area right"), { vm.focusMagnifier(MagnifierAction.RIGHT) })
    }
    Text(t("The camera enlarges its own picture; each press goes one step further. Not yet verified on a real camera."), style = ScaiType.caption, color = ScaiColors.TextTertiary)
}

@Composable
private fun FocusRing(f: FocusState) {
    val c by animateColorAsState(focusColor(f), Motion.fade(), label = "focusRing")
    Box(Modifier.size(44.dp).clip(CircleShape).drawBehind { drawCircle(c.copy(alpha = .14f)); drawCircle(c, size.minDimension / 2 - 1.dp.toPx(), style = Stroke(2.dp.toPx())) }, contentAlignment = Alignment.Center) {
        ScaiIcon(Glyph.Focus, null, Modifier.size(24.dp), tint = c)
    }
}

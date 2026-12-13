package app.scai.ui.screens

import app.scai.ui.HoldLiveView
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CenterFocusStrong
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.FilterCenterFocus
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.KeyboardDoubleArrowLeft
import androidx.compose.material.icons.rounded.KeyboardDoubleArrowRight
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.ZoomIn
import androidx.compose.material.icons.rounded.ZoomOut
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import app.scai.core.camera.CameraProp
import app.scai.core.camera.Capability
import app.scai.core.camera.FocusState
import app.scai.core.camera.MagnifierAction
import app.scai.core.camera.PropGroup
import app.scai.core.camera.PropId
import app.scai.core.connection.LinkState
import app.scai.ui.AppViewModel
import app.scai.ui.components.EmptyState
import app.scai.ui.components.GlassButton
import app.scai.ui.components.GlassIconButton
import app.scai.ui.components.GlassSegmented
import app.scai.ui.components.OptionPicker
import app.scai.ui.components.SectionHeader
import app.scai.ui.components.StatusPill
import app.scai.ui.components.UnavailableNote
import app.scai.ui.components.haptic
import app.scai.ui.glass.GlassSurface
import app.scai.ui.glass.GlassTone
import app.scai.ui.glass.pressScale
import app.scai.ui.t
import app.scai.ui.theme.ScaiColors
import app.scai.ui.theme.ScaiType

private val groupOrder = listOf(PropGroup.EXPOSURE, PropGroup.COLOR, PropGroup.FOCUS, PropGroup.SHOOTING, PropGroup.FILE, PropGroup.ADVANCED)
private fun groupLabel(g: PropGroup) = when (g) {
    PropGroup.EXPOSURE -> "Exposure"; PropGroup.COLOR -> "White balance & colour"; PropGroup.FOCUS -> "Focus"
    PropGroup.SHOOTING -> "Shooting"; PropGroup.FILE -> "Image & recording"; PropGroup.ADVANCED -> "All other camera properties"
}

@Composable
fun ControlScreen(vm: AppViewModel, contentPadding: Modifier) {
    HoldLiveView(vm)
    val props by vm.props.collectAsState()
    val caps by vm.caps.collectAsState()
    val link by vm.link.collectAsState()
    val session by vm.session.collectAsState()
    var picking by remember { mutableStateOf<CameraProp?>(null) }
    var filter by rememberSaveable { mutableStateOf(0) }

    Box(Modifier.fillMaxSize().then(contentPadding)) {
        if (link !is LinkState.Connected || Capability.PROPERTY_CONTROL !in caps) {
            Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars).padding(16.dp), verticalArrangement = Arrangement.Center) {
                GlassSurface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(28.dp)) {
                    EmptyState(Icons.Rounded.Tune, t("Remote control unavailable"),
                        if (link is LinkState.Connected) t("This connection (%s) does not allow camera settings to be changed. Use USB \"PC Remote\" or Wi-Fi remote shooting.", session?.kind?.name ?: "")
                        else t("Connect a camera in the Connect tab. Settings appear here exactly as the camera reports them."))
                }
            }
            return@Box
        }
        val tabs = listOf(t("Photo"), t("Video"), t("All"), t("Exposure"), t("Focus"), t("Colour"), t("File"))
        val visibleGroups = when (filter) {
            0, 1 -> emptyList()
            3 -> listOf(PropGroup.EXPOSURE); 4 -> listOf(PropGroup.FOCUS); 5 -> listOf(PropGroup.COLOR)
            6 -> listOf(PropGroup.FILE, PropGroup.SHOOTING); else -> groupOrder
        }
        LazyVerticalGrid(
            columns = GridCells.Adaptive(150.dp),
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 8.dp, bottom = 24.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Column(Modifier.windowInsetsPadding(WindowInsets.statusBars)) {
                    ControlHeader(vm)
                    StaleSettingsNote(vm)
                    Spacer(Modifier.height(10.dp))
                    GlassSegmented(tabs, filter, { filter = it }, Modifier.fillMaxWidth())
                }
            }
            if (filter == 0) item(span = { GridItemSpan(maxLineSpan) }) {
                Column {
                    WorkflowCard(vm, app.scai.core.camera.Workflow.PHOTO)
                    PhotoControlsPanel(vm) { FocusPanel(vm, caps) }
                    ColourWorkflowCard(vm)
                }
            }
            if (filter == 1) item(span = { GridItemSpan(maxLineSpan) }) {
                Column {
                    WorkflowCard(vm, app.scai.core.camera.Workflow.VIDEO)
                    VideoControlsPanel(vm) { FocusPanel(vm, caps) }
                    ColourWorkflowCard(vm)
                }
            }
            for (g in visibleGroups) {
                val list = props.filter { it.id.group == g }
                if (g == PropGroup.FOCUS) {
                    item(span = { GridItemSpan(maxLineSpan) }) { SectionHeader(t(groupLabel(g))) }
                    item(span = { GridItemSpan(maxLineSpan) }) { FocusPanel(vm, caps) }
                } else if (list.isNotEmpty()) item(span = { GridItemSpan(maxLineSpan) }) { SectionHeader(t(groupLabel(g))) }
                items(list, key = { it.code + it.id }) { p -> PropTile(p, onPick = { picking = p }, onStep = { d -> vm.stepProperty(p, d) }) }
            }
            item(span = { GridItemSpan(maxLineSpan) }) {
                UnavailableNote(t("Only settings reported by the connected camera are shown. Locked tiles are read-only in the camera's current mode (e.g. aperture in S mode). Changes are sent to the camera and the tile updates when the camera confirms."),
                    Modifier.padding(top = 8.dp))
            }
        }
    }
    picking?.let { p ->
        OptionPicker(t(p.label), p.options.map { it.key to it.label }, p.currentKey,
            onPick = { k -> vm.setProperty(p, k); picking = null }, onDismiss = { picking = null })
    }
}

/** Shown only while the camera's settings could not be read: the values are the last ones read. */
@Composable
private fun StaleSettingsNote(vm: AppViewModel) {
    val status by vm.status.collectAsState()
    if (!status.propertiesStale) return
    UnavailableNote(t("Could not read the camera's settings. The values shown are the last ones read and may be out of date."),
        Modifier.padding(top = 10.dp))
}

@Composable
private fun ControlHeader(vm: AppViewModel) {
    val frame by vm.frames.collectAsState()
    val status by vm.status.collectAsState()
    val session by vm.session.collectAsState()
    val caps by vm.caps.collectAsState()
    GlassSurface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(26.dp), tone = GlassTone.Regular) {
        Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width(150.dp).aspectRatio(3f / 2f).clip(RoundedCornerShape(16.dp)).background(Color.Black)
                .pointerInput(caps) {
                    detectTapGestures { p -> if (Capability.TOUCH_AF in caps) vm.touchFocus(p.x / size.width, p.y / size.height) }
                }) {
                frame?.image?.let { b ->
                    Canvas(Modifier.fillMaxSize()) {
                        drawImage(b.asImageBitmap(), dstOffset = IntOffset.Zero, dstSize = IntSize(size.width.toInt(), size.height.toInt()))
                    }
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(session?.identity?.displayName ?: "", style = ScaiType.title, color = ScaiColors.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    status.batteryPercent?.let { StatusPill("$it%", if (it < 15) ScaiColors.Rec else ScaiColors.Good) }
                    val f = status.focus
                    StatusPill(t(when (f) { FocusState.FOCUSED -> "Focused"; FocusState.FOCUSING -> "Focusing"; FocusState.FAILED -> "No focus"; else -> "AF idle" }),
                        when (f) { FocusState.FOCUSED -> ScaiColors.Good; FocusState.FAILED -> ScaiColors.Rec; else -> ScaiColors.TextSecondary })
                }
                Spacer(Modifier.height(4.dp))
                Text(t("Tap the preview to focus there"), style = ScaiType.caption, color = ScaiColors.TextTertiary)
            }
        }
    }
}

@Composable
private fun PropTile(p: CameraProp, onPick: () -> Unit, onStep: (Int) -> Unit) {
    val src = remember { MutableInteractionSource() }
    val tap = haptic()
    val canPick = p.writable && p.options.isNotEmpty()
    GlassSurface(
        Modifier.fillMaxWidth().heightIn(min = 96.dp).pressScale(src, 0.96f).semantics { contentDescription = "${p.label}: ${p.valueLabel}" },
        shape = RoundedCornerShape(22.dp), tone = GlassTone.Regular, elevation = 6.dp,
    ) {
        Column(
            Modifier.fillMaxWidth().clickable(src, null, enabled = canPick) { tap(); onPick() }.padding(14.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(t(p.label).uppercase(), style = ScaiType.label, color = ScaiColors.TextTertiary, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (!p.writable) Icon(Icons.Rounded.Lock, t("Read-only"), Modifier.size(13.dp), tint = ScaiColors.TextTertiary)
            }
            Spacer(Modifier.height(6.dp))
            AnimatedContent(p.valueLabel, transitionSpec = {
                (slideInVertically(spring(0.8f, Spring.StiffnessMedium)) { it / 2 } + fadeIn()) togetherWith (slideOutVertically { -it / 2 } + fadeOut())
            }, label = "value") { v ->
                Text(v, style = ScaiType.title, color = if (p.enabled) ScaiColors.TextPrimary else ScaiColors.TextTertiary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (p.stepOnly) {
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GlassIconButton(Icons.Rounded.Remove, t("Decrease"), { onStep(-1) }, size = 34.dp)
                    GlassIconButton(Icons.Rounded.Add, t("Increase"), { onStep(1) }, size = 34.dp)
                }
            } else if (p.id == PropId.OTHER) {
                Text(p.code, style = ScaiType.caption, color = ScaiColors.TextTertiary)
            }
        }
    }
}

@Composable
private fun FocusPanel(vm: AppViewModel, caps: Set<Capability>) {
    val status by vm.status.collectAsState()
    GlassSurface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(24.dp), tone = GlassTone.Regular) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                FocusRing(status.focus)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(t("Autofocus"), style = ScaiType.headline, color = ScaiColors.TextPrimary)
                    Text(t("Hold to focus (half-press). Tap the preview for touch AF."), style = ScaiType.caption, color = ScaiColors.TextSecondary)
                }
                if (Capability.HALF_PRESS in caps) HoldButton(t("AF"), onDown = { vm.halfPress(true) }, onUp = { vm.halfPress(false) })
            }
            Spacer(Modifier.height(12.dp))
            if (Capability.MANUAL_FOCUS_DRIVE in caps) {
                Text(t("Manual focus drive").uppercase(), style = ScaiType.label, color = ScaiColors.TextTertiary)
                Spacer(Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    GlassIconButton(Icons.Rounded.KeyboardDoubleArrowLeft, t("Near, large step"), { vm.driveFocus(-7) })
                    GlassIconButton(Icons.Rounded.ChevronLeft, t("Near, fine step"), { vm.driveFocus(-1) })
                    Text(t("Near · Far"), style = ScaiType.caption, color = ScaiColors.TextSecondary, modifier = Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                    GlassIconButton(Icons.Rounded.ChevronRight, t("Far, fine step"), { vm.driveFocus(1) })
                    GlassIconButton(Icons.Rounded.KeyboardDoubleArrowRight, t("Far, large step"), { vm.driveFocus(7) })
                }
                Text(t("Works when the camera is in MF or DMF. Large steps move ~7× faster."), style = ScaiType.caption, color = ScaiColors.TextTertiary, modifier = Modifier.padding(top = 6.dp))
            } else {
                UnavailableNote(t("Manual focus drive is not available on this connection. Use the focus ring on the lens, or connect over USB PC Remote."))
            }
            if (Capability.TOUCH_AF !in caps) {
                Spacer(Modifier.height(8.dp))
                UnavailableNote(t("Touch AF is not reported for this camera/connection."))
            }
            if (Capability.FOCUS_MAGNIFY in caps) FocusMagnifierRow(vm, Capability.FOCUS_MAGNIFY_MOVE in caps)
        }
    }
}

/**
 * Phase 13: the camera's own focus magnifier (shown only when the camera lists its magnifier
 * controls). SCAI presses the camera's keys; the camera magnifies its live view itself.
 */
@Composable
private fun FocusMagnifierRow(vm: AppViewModel, canMove: Boolean) {
    Column(Modifier.padding(top = 14.dp)) {
        Text(t("Camera focus magnifier").uppercase(), style = ScaiType.label, color = ScaiColors.TextTertiary)
        Spacer(Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            GlassButton(t("Magnify"), { vm.focusMagnifier(MagnifierAction.STEP) }, icon = Icons.Rounded.ZoomIn)
            GlassButton(t("Exit"), { vm.focusMagnifier(MagnifierAction.EXIT) }, icon = Icons.Rounded.ZoomOut)
        }
        if (canMove) {
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                GlassIconButton(Icons.Rounded.ChevronLeft, t("Move magnified area left"), { vm.focusMagnifier(MagnifierAction.LEFT) }, size = 36.dp)
                GlassIconButton(Icons.Rounded.KeyboardArrowUp, t("Move magnified area up"), { vm.focusMagnifier(MagnifierAction.UP) }, size = 36.dp)
                GlassIconButton(Icons.Rounded.KeyboardArrowDown, t("Move magnified area down"), { vm.focusMagnifier(MagnifierAction.DOWN) }, size = 36.dp)
                GlassIconButton(Icons.Rounded.ChevronRight, t("Move magnified area right"), { vm.focusMagnifier(MagnifierAction.RIGHT) }, size = 36.dp)
            }
        }
        Text(t("The camera magnifies its own live view; each press steps its magnification. Not yet verified on a real camera."),
            style = ScaiType.caption, color = ScaiColors.TextTertiary, modifier = Modifier.padding(top = 6.dp))
    }
}

@Composable
private fun FocusRing(f: FocusState) {
    val c = when (f) { FocusState.FOCUSED -> ScaiColors.Good; FocusState.FAILED -> ScaiColors.Rec; FocusState.FOCUSING -> ScaiColors.Accent; else -> ScaiColors.TextTertiary }
    Box(Modifier.size(44.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) { drawCircle(c, style = Stroke(2.dp.toPx())) }
        Icon(if (f == FocusState.FOCUSED) Icons.Rounded.CenterFocusStrong else Icons.Rounded.FilterCenterFocus, null, tint = c)
    }
}

/** Press-and-hold glass button (e.g. AF half-press, burst). */
@Composable
fun HoldButton(label: String, onDown: () -> Unit, onUp: () -> Unit, color: Color = Color.White) {
    var pressed by remember { mutableStateOf(false) }
    val tap = haptic()
    GlassSurface(Modifier.size(64.dp), shape = RoundedCornerShape(32.dp), tone = if (pressed) GlassTone.Tinted else GlassTone.Regular,
        tint = if (pressed) color.copy(alpha = 0.5f) else null) {
        Box(Modifier.fillMaxSize().pointerInput(Unit) {
            detectTapGestures(onPress = {
                pressed = true; tap(); onDown()
                tryAwaitRelease()
                pressed = false; onUp()
            })
        }, contentAlignment = Alignment.Center) {
            Text(label, style = ScaiType.headline, color = ScaiColors.TextPrimary)
        }
    }
}

@Suppress("unused") private val unusedSize = Size.Zero
@Suppress("unused") private val unusedOffset = Offset.Zero

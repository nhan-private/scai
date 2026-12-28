package app.scai.ui.screens

import android.Manifest
import android.app.Activity
import android.content.ContextWrapper
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.SurfaceTexture
import android.view.TextureView
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.LifecycleStartEffect
import app.scai.core.camera.CameraStatus
import app.scai.core.camera.Capability
import app.scai.core.camera.ConnectionKind
import app.scai.core.camera.FocusFrame
import app.scai.core.camera.FocusFrameKind
import app.scai.core.camera.FocusState
import app.scai.core.camera.ModeKind
import app.scai.core.connection.LinkState
import app.scai.core.live.Box as FrameBox
import app.scai.core.live.GuideGeometry
import app.scai.core.live.Guides
import app.scai.core.live.LiveViewGeometry
import app.scai.core.live.MonitorFrame
import app.scai.core.live.PreviewFit
import app.scai.core.live.Segment
import app.scai.core.live.ViewTransform
import app.scai.core.transfer.TransferState
import app.scai.domain.ControlKind
import app.scai.domain.LiveViewController
import app.scai.domain.LiveViewHealth
import app.scai.domain.LiveViewPhase
import app.scai.domain.LiveViewStatus
import app.scai.domain.PhotoSetting
import app.scai.settings.MonitorSettings
import app.scai.settings.PreviewLayout
import app.scai.settings.ScopePosition
import app.scai.ui.AppViewModel
import app.scai.ui.HoldLiveView
import app.scai.ui.MonitorSourceKind
import app.scai.ui.components.AdjustmentPanel
import app.scai.ui.components.ButtonKind
import app.scai.ui.components.EmptyState
import app.scai.ui.components.ExposureStrip
import app.scai.ui.components.GlassButton
import app.scai.ui.components.GlassIconButton
import app.scai.ui.components.LivePicture
import app.scai.ui.components.ModeButton
import app.scai.ui.components.ModePanel
import app.scai.ui.components.ModeStrip
import app.scai.ui.components.ModeVariants
import app.scai.ui.components.RecTally
import app.scai.ui.components.StatusPill
import app.scai.ui.components.fadeEnds
import app.scai.ui.components.keyAccess
import app.scai.ui.components.rememberLivePicture
import app.scai.ui.components.stripLayoutOf
import app.scai.ui.decimal
import app.scai.ui.glass.GlassBackdropHost
import app.scai.ui.glass.GlassKind
import app.scai.ui.glass.GlassSurface
import app.scai.ui.glass.focusMark
import app.scai.ui.glass.still
import app.scai.ui.icons.Glyph
import app.scai.ui.icons.ScaiIcon
import app.scai.ui.t
import app.scai.ui.theme.LocalScaiUi
import app.scai.ui.theme.Motion
import app.scai.ui.theme.ScaiColors
import app.scai.ui.theme.ScaiType
import app.scai.ui.theme.Tone
import kotlinx.coroutines.delay
import kotlin.math.hypot
import kotlin.math.roundToInt

/** Room for the shutter column beside the picture in landscape. */
private val CAPTURE_COLUMN = 84.dp
private val FULLSCREEN_KEY = 44.dp
/** Upright: between the info bar and the picture, and between the picture and the controls. */
private val PICTURE_GAP = 8.dp

/**
 * The buttons beside the picture in landscape: one below the other in the middle of the height, but never higher than [above], where
 * the full-screen button ends, nor lower than [below]. In a low window the gaps between them shrink.
 */
@Composable
private fun SideKeys(above: Dp, below: Dp, modifier: Modifier, keys: @Composable () -> Unit) = Layout(keys, modifier.fillMaxHeight()) { list, c ->
    val parts = list.map { it.measure(Constraints(maxWidth = c.maxWidth)) }
    val top = above.roundToPx(); val room = c.maxHeight - top - below.roundToPx(); val keysHeight = parts.sumOf { it.height }; val gaps = (parts.size - 1).coerceAtLeast(1)
    val gap = ((room - keysHeight) / gaps).coerceIn(5.dp.roundToPx(), 16.dp.roundToPx()); val all = keysHeight + gap * (parts.size - 1)
    layout(c.maxWidth, c.maxHeight) {
        var y = ((c.maxHeight - all) / 2).coerceAtMost(top + room - all).coerceAtLeast(top)
        parts.forEach { it.placeRelative((c.maxWidth - it.width) / 2, y); y += it.height + gap }
    }
}

/**
 * The live picture and everything that floats over it. The layout follows the room it is given. The window size that Compose
 * reports is no substitute: on Android 10 it is always one turn of the phone behind, which shrank the picture to a stamp.
 */
@Composable
fun MonitorScreen(vm: AppViewModel, immersive: Boolean, onImmersive: (Boolean) -> Unit, bars: PaddingValues, onOpenLibrary: () -> Unit = {}, onConnect: () -> Unit) =
    BoxWithConstraints(Modifier.fillMaxSize()) { Monitor(vm, IntSize(constraints.maxWidth, constraints.maxHeight), immersive, onImmersive, bars, onOpenLibrary, onConnect) }

@Composable
private fun Monitor(vm: AppViewModel, window: IntSize, immersive: Boolean, onImmersive: (Boolean) -> Unit, bars: PaddingValues, onOpenLibrary: () -> Unit, onConnect: () -> Unit) {
    HoldLiveView(vm)
    // What changes all the time is read only where it is drawn or written, so that it does not build the page anew: the pictures, the
    // numbers of the live view (twice a second) and the values that the camera reports (up to three times a second).
    val frameState = rememberLivePicture(vm)
    val live = vm.liveViewStatus.collectAsState()
    val phase by remember { derivedStateOf { live.value.phase } }
    val old by remember { derivedStateOf { live.value.frameAgeMillis > LiveViewHealth.STALL_MS } }
    val props = vm.props.collectAsState()
    // Modes that record get the video control set (no stills-only settings such as drive).
    val rolls by remember { derivedStateOf { ModeKind.current(props.value)?.rolls == true } }
    val settings by vm.settings.collectAsState()
    val m = settings.monitor
    val session by vm.session.collectAsState()
    val status by vm.status.collectAsState()
    val caps by vm.caps.collectAsState()
    val link by vm.link.collectAsState()
    val source by vm.monitorSource.collectAsState()
    val videoState by vm.graph.videoSource.state.collectAsState()
    var toolsOpen by remember { mutableStateOf(false) }
    var adjusting by remember { mutableStateOf<PhotoSetting?>(null) }
    var modesOpen by remember { mutableStateOf(false) }
    val photoControls by vm.photoControls.collectAsState()
    val videoControls by vm.videoControls.collectAsState()
    val pending by vm.controlPending.collectAsState()
    val feedback by vm.controlFeedback.collectAsState()
    val capturing by vm.capturing.collectAsState()
    val controls = if (rolls) videoControls else photoControls
    val fromCamera = source == MonitorSourceKind.CAMERA
    /** Only for cameras without a mode dial. */
    val dial = vm.modeDial.collectAsState().value.takeIf { fromCamera && link is LinkState.Connected }
    val modePending by vm.modePending.collectAsState()
    val cameraControls = fromCamera && link is LinkState.Connected && controls.isNotEmpty()
    val hasCapture = fromCamera && (Capability.STILL_CAPTURE in caps || Capability.MOVIE_RECORD in caps)
    val portrait = window.height > window.width

    // Area kept clear of the tab bar, cut-outs and system bars.
    val safe = WindowInsets.safeDrawing.asPaddingValues()
    val dir = LocalLayoutDirection.current
    val top = safe.calculateTopPadding() + 8.dp
    val start = maxOf(bars.calculateStartPadding(dir), safe.calculateStartPadding(dir) + 12.dp)
    val end = safe.calculateEndPadding(dir) + 12.dp
    val bottom = maxOf(bars.calculateBottomPadding(), safe.calculateBottomPadding() + 10.dp)

    // Portrait: the picture sits between the info bar and the controls instead of under them.
    var hostTop by remember { mutableFloatStateOf(0f) }
    var hostBottom by remember { mutableFloatStateOf(0f) }
    var hostWidth by remember { mutableFloatStateOf(0f) }
    var topBarBottom by remember { mutableFloatStateOf(0f) }
    var controlsTop by remember { mutableFloatStateOf(0f) }
    val frameAspect by remember(m.anamorphic, m.extraRotation) { derivedStateOf { frameState.value?.let { LiveViewGeometry.displayAspect(it.sourceWidth, it.sourceHeight, m.anamorphic, m.extraRotation) } } }
    val density = LocalDensity.current
    val windowHeight = with(density) { window.height.toDp() }
    /** Upright but low, such as half a phone in split screen: the scopes lie over the picture, as they do sideways, instead of squeezing it. */
    val squat = portrait && windowHeight < 480.dp
    /** Room for the tab bar when it stands at the side of an upright window. */
    val side = if (portrait && bars.calculateStartPadding(dir) > 0.dp) start - 6.dp else 0.dp
    val viewport = when {
        // Landscape: beside the tab rail and the shutter, so neither covers the picture. Full screen uses everything.
        !portrait -> if (immersive || m.previewLayout == PreviewLayout.Fill) PaddingValues(0.dp) else PaddingValues(start = start - 6.dp, end = if (hasCapture) end + CAPTURE_COLUMN - 12.dp else 0.dp)
        hostBottom <= 0f || controlsTop <= 0f -> PaddingValues(0.dp)
        else -> with(density) {
            val gap = PICTURE_GAP.toPx()
            val above = (topBarBottom - hostTop).coerceAtLeast(0f) + gap
            var below = (hostBottom - controlsTop).coerceAtLeast(0f) + gap
            // Fit: anchor the picture under the info bar; spare height goes below it (the viewport is
            // the picture itself, so zoom, pan and tap-to-focus stay centred on it).
            val aspect = frameAspect
            if (aspect != null && m.previewLayout == PreviewLayout.Fit && hostWidth > 0f) {
                val room = hostBottom - hostTop - above - below
                val imageH = (hostWidth - side.toPx()) / aspect
                if (imageH < room) below += room - imageH
            }
            PaddingValues(start = side, top = above.toDp(), bottom = below.toDp())
        }
    }
    // Low windows have no room for a panel and every control at once: what the open panel does not need makes way.
    val low = windowHeight < (if (portrait) 680.dp else 480.dp) * density.fontScale.coerceAtLeast(1f)
    /** Tallest tools panel: upright it leaves the top half of the picture in view, because the tools change what is seen there. */
    val toolsRoom = if (!portrait || controlsTop <= 0f) 440.dp else with(density) {
        val picture = frameAspect?.takeIf { m.previewLayout == PreviewLayout.Fit }?.let { (hostWidth - side.toPx()) / it } ?: 0f
        (controlsTop - topBarBottom - 16.dp.toPx() - picture / 2).toDp().coerceIn(240.dp * density.fontScale.coerceIn(1f, 1.4f), 440.dp)
    }
    /** The mode dial lies above the shutter where there is room for it; elsewhere a button opens it. */
    val stripRoom = dial != null && !low && !squat
    fun closePanels(): Boolean { val any = toolsOpen || adjusting != null || modesOpen; toolsOpen = false; adjusting = null; modesOpen = false; return any }
    var sourceOpen by remember { mutableStateOf(false) }
    /** Screen lock (Phase 09): blocks every touch on the monitor until a long press. Not saved. */
    var locked by remember { mutableStateOf(false) }
    BackHandler(enabled = toolsOpen || adjusting != null || modesOpen) { closePanels() }
    BackHandler(enabled = locked) { }
    var zoom by remember { mutableFloatStateOf(1f) }
    var pan by remember { mutableStateOf(Offset.Zero) }
    /** Touch-AF target in normalised frame coordinates (stays on the subject while zooming). */
    var afTarget by remember { mutableStateOf<Pair<Float, Float>?>(null) }
    val hasImage by remember { derivedStateOf { frameState.value?.image != null } }
    val lum by remember { derivedStateOf { ((((frameState.value?.scopes?.meanLuma ?: 60.0) / 255.0) * 20).roundToInt() / 20f) } }
    val stale = fromCamera && phase in setOf(LiveViewPhase.STALLED, LiveViewPhase.RECOVERING, LiveViewPhase.FAILED)
    // A photo that arrives over the same link holds up the picture: one line says so, and there is nothing to start again.
    val paused = fromCamera && phase == LiveViewPhase.PAUSED
    val set: ((MonitorSettings) -> MonitorSettings) -> Unit = { vm.graph.settings.updateMonitor(it) }

    val capture = rememberCaptureKeys(vm, caps, capturing, rolls, onOpenLibrary)

    ImmersiveSystemBars(immersive)
    LaunchedEffect(m.extraRotation, m.previewLayout, m.anamorphic, source) { zoom = 1f; pan = Offset.Zero }

    GlassBackdropHost(
        Modifier.fillMaxSize().background(Color.Black).onGloballyPositioned { val b = it.boundsInRoot(); hostTop = b.top; hostBottom = b.bottom; hostWidth = b.width },
        luminance = lum,
        backdrop = {
            LiveViewLayer(vm, frameState, m, source, zoom, pan, afTarget, status.focus, stale || paused && old,
                onTap = { u, v ->
                    // A tap first dismisses an open panel (no accidental AF while adjusting).
                    if (!closePanels() && Capability.TOUCH_AF in caps && fromCamera && hasImage) { afTarget = u to v; vm.touchFocus(u, v) }
                },
                onDoubleTap = { if (zoom > 1.05f) { zoom = 1f; pan = Offset.Zero } else zoom = 3f },
                onZoomPan = { z, p -> zoom = z; pan = p },
                viewport = viewport,
            )
        },
    ) {
        if (fromCamera && !hasImage) {
            // Between the info bar and the controls, wherever those end up (large text, small windows).
            val below = with(density) { (hostBottom - controlsTop).coerceAtLeast(0f).toDp() }
            Box(Modifier.fillMaxSize().padding(start = start, end = end, top = top + 52.dp, bottom = maxOf(bottom, below) + 10.dp), contentAlignment = Alignment.Center) {
                MonitorEmpty(vm, link, live, session?.kind, wide = !portrait, onConnect) { sourceOpen = true }
            }
        }
        Column(Modifier.fillMaxSize().padding(start = start, end = end, top = top, bottom = bottom)) {
            // ---- top info bar
            // Upright its shadow ends with the gap below it. It darkened the upper edge of the picture, where exposure is judged, by up to 13 %.
            Row(Modifier.fillMaxWidth().onGloballyPositioned { topBarBottom = it.boundsInRoot().bottom }.still(portrait, room = PICTURE_GAP), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.weight(1f)) {
                    if (m.showInfoBar) InfoBar(vm, frameState, live, status, session?.identity?.displayName?.let { t(it) }, session?.kind, source, videoState.fps, overPicture = !portrait, wide = with(density) { window.width.toDp() } >= 600.dp, if (portrait) Modifier.fillMaxWidth() else Modifier)
                }
                GlassIconButton(if (immersive) Glyph.FullscreenExit else Glyph.Fullscreen, t(if (immersive) "Leave full screen" else "Full screen"), { onImmersive(!immersive) },
                    // Sideways it stands on the axis of the shutter column.
                    if (!portrait && hasCapture) Modifier.padding(end = (CAPTURE_COLUMN - FULLSCREEN_KEY) / 2 - 12.dp) else Modifier, size = FULLSCREEN_KEY, onPicture = true)
            }
            if (stale && hasImage) LiveViewBanner(live, Modifier.padding(top = 8.dp), onRetry = { vm.retryLiveView() })
            // Phase 07 P7-K4: the quick setting chips show the last values read when a read fails.
            val staleSettings = cameraControls && status.propertiesStale
            // Short notes, each on its own line under the bar and the banner: none may cover another.
            if (!locked && (zoom > 1.05f || paused || staleSettings)) Column(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (zoom > 1.05f) StatusPill(t("Enlarged %s times on screen", decimal(zoom)), ScaiColors.Accent, icon = Glyph.ZoomIn, onPicture = true)
                if (paused) StatusPill(t("The picture pauses while a photo is downloaded"), ScaiColors.Info, icon = Glyph.Download, onPicture = true)
                if (staleSettings) StatusPill(t("Settings could not be read and may have changed"), ScaiColors.Warn, icon = Glyph.Warning, onPicture = true)
            }
            val adjust = adjusting?.let { a -> controls.firstOrNull { it.setting == a } }
            val scopesFit = !low || !(toolsOpen || adjust != null || modesOpen)
            // The room between the bar and the controls. Scopes up here take a part of it, never of the controls.
            Box(Modifier.weight(1f).padding(top = 8.dp)) {
                if (scopesFit && (m.scopePosition == ScopePosition.TopStart || m.scopePosition == ScopePosition.TopEnd)) Box(Modifier.inTheRoomLeft()) { ScopesDock(frameState, m, vm) }
            }
            val scopesBelow = (m.scopePosition == ScopePosition.BottomStart || m.scopePosition == ScopePosition.BottomEnd) &&
                (scopesFit || (!portrait && !toolsOpen && adjust?.setting?.kind == ControlKind.SCALE && density.fontScale < 1.2f))
            Column(Modifier.padding(end = if (!portrait && hasCapture) CAPTURE_COLUMN - 12.dp else 0.dp)) {
                // ---- panels (float over the picture; they never resize the live view). The controls below are
                // measured first, so a tall panel gets shorter instead of pushing them off the screen.
                Box(Modifier.weight(1f, fill = false), contentAlignment = Alignment.BottomStart) {
                    if (scopesBelow && squat) Box(Modifier.padding(bottom = 14.dp).inTheRoomLeft()) { ScopesDock(frameState, m, vm, scale = .62f) }
                    Panel(adjust != null, TransformOrigin(0.5f, 1f)) {
                        // Keeps the last setting while the panel folds away.
                        val shown = remember { mutableStateOf(adjust) }.also { s -> adjust?.let { s.value = it } }.value
                        shown?.let { c ->
                            AdjustmentPanel(c, c.code in pending, feedback[c.code],
                                PhotoControlActions(step = vm::stepControl, select = vm::selectControl, auto = vm::setControlAuto),
                                onClose = { adjusting = null }, modifier = Modifier.padding(bottom = 8.dp),
                                kelvin = controls.firstOrNull { it.setting == PhotoSetting.COLOR_TEMP })
                        }
                    }
                    Panel(modesOpen && dial != null, TransformOrigin(if (portrait) .5f else 1f, 1f)) {
                        val shown = remember { mutableStateOf(dial) }.also { s -> dial?.let { s.value = it } }.value
                        shown?.let { ModePanel(it, modePending, vm::chooseMode, vm::chooseMode, onClose = { modesOpen = false }, modifier = Modifier.padding(bottom = 8.dp)) }
                    }
                    Panel(toolsOpen, TransformOrigin(0f, 1f)) {
                        Row(Modifier.padding(bottom = 8.dp), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ToolsPanel(vm, m, frameState, maxHeight = toolsRoom, onClose = { toolsOpen = false }, Modifier.weight(3f, fill = false))
                            // Held sideways the scopes move beside the panel, so a change to them is seen at once.
                            if (low && !portrait) Box(Modifier.weight(2f)) { ScopesDock(frameState, m, vm) }
                        }
                    }
                }
                Column(Modifier.onGloballyPositioned { controlsTop = it.boundsInRoot().top }, verticalArrangement = Arrangement.spacedBy(9.dp)) {
                    if (scopesBelow && !squat) Box(Modifier.weight(1f, fill = false).inTheRoomLeft()) { ScopesDock(frameState, m, vm) }
                    // ---- camera exposure / colour / focus strip
                    if (cameraControls && !(low && toolsOpen)) ExposureStrip(controls, pending, adjusting, status.focus, onOpen = { st ->
                        val open = adjusting == st
                        closePanels()
                        if (!open) adjusting = st
                    }, overPicture = !portrait, layout = stripLayoutOf(settings.ui.stripLayout).filter { dial == null || it != PhotoSetting.EXPOSURE_MODE }) // the mode has a place of its own then
                    // ---- tool strip
                    if (portrait || !low || (adjust == null && !modesOpen)) Row(Modifier.still(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        val scroll = rememberScrollState()
                        if (portrait && dial != null && !stripRoom) ModeButton(dial, modePending != null, modesOpen, { val open = modesOpen; closePanels(); modesOpen = !open }, blur = false)
                        // Sideways the row ends with its last button: beside it a tap reaches the picture and sets the focus.
                        Row(Modifier.weight(1f, fill = portrait).wholeShadows().fadeEnds(scroll).horizontalScroll(scroll).padding(horizontal = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            val size = if (portrait) 42.dp else 40.dp
                            @Composable fun Tool(icon: Glyph, name: String, on: Boolean? = null, tone: Tone = Tone.Blue, act: () -> Unit) = GlassIconButton(icon, t(name), act, size = size, active = on, tone = tone, onPicture = true)
                            Tool(Glyph.Sliders, "Monitoring tools", toolsOpen) { val open = toolsOpen; closePanels(); toolsOpen = !open }
                            Tool(Glyph.Lock, "Lock the screen") { closePanels(); locked = true }
                            Tool(if (m.overlaysVisible) Glyph.Layers else Glyph.LayersOff, "Show guides", m.overlaysVisible) { set { it.copy(overlaysVisible = !it.overlaysVisible) } }
                            Tool(Glyph.Peaking, "Focus Peaking", m.peaking) { set { it.withTool(4, !it.peaking) } }
                            Tool(Glyph.Zebra, "Zebra", m.zebra) { set { it.withTool(1, !it.zebra) } }
                            Tool(Glyph.FalseColor, "False Color", m.falseColor) { set { it.withTool(2, !it.falseColor) } }
                            Tool(Glyph.Histogram, "Histogram", m.histogram) { set { it.withScope(1, !it.histogram) } }
                            Tool(Glyph.Waveform, "Waveform", m.waveform) { set { it.withScope(2, !it.waveform) } }
                            if (m.lutFile != null) {
                                Tool(Glyph.Lut, "Show the LUT", m.lutEnabled) { set { it.copy(lutEnabled = !it.lutEnabled) } }
                                if (m.lutEnabled) Tool(Glyph.Compare, "Before and after", m.lutCompare) { set { it.copy(lutCompare = !it.lutCompare) } }
                            }
                            Tool(Glyph.Grid, "Grid", m.grid) { set { it.copy(grid = !it.grid) } }
                            Tool(Glyph.Fit, "Fill the screen", m.previewLayout == PreviewLayout.Fill) { set { it.copy(previewLayout = if (it.previewLayout == PreviewLayout.Fit) PreviewLayout.Fill else PreviewLayout.Fit) } }
                            Tool(Glyph.ZoomIn, "Enlarge to check focus", zoom > 1.05f) { if (zoom > 1.05f) { zoom = 1f; pan = Offset.Zero } else zoom = 4f }
                            if (Capability.ZOOM in caps) {
                                Tool(Glyph.Minus, "Zoom the lens out") { vm.zoom(false) }
                                Tool(Glyph.Plus, "Zoom the lens in") { vm.zoom(true) }
                            }
                            Tool(Glyph.Source, "Video source", source == MonitorSourceKind.VIDEO_DEVICE) { sourceOpen = true }
                        }
                        if (squat && hasCapture) capture.Second(48.dp)
                        if (squat && hasCapture) capture.Main(56.dp)
                    }
                    if (stripRoom) (if (portrait) Alignment.CenterHorizontally else Alignment.Start).let { side ->
                        ModeVariants(dial, modePending, vm::chooseMode, Modifier.align(side), blur = !portrait)
                        ModeStrip(dial, modePending, vm::chooseMode, Modifier.align(side), blur = !portrait)
                    }
                    // ---- upright: the last photo, the button of this mode, the other button
                    if (portrait && !squat && hasCapture) Row(Modifier.fillMaxWidth().still(), verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { capture.Last(if (low) 44.dp else 50.dp) }
                        capture.Main(if (low) 62.dp else 74.dp)
                        Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { capture.Second(if (low) 46.dp else 52.dp) }
                    }
                }
            }
        }
        if (!portrait && hasCapture) {
            val above = top + FULLSCREEN_KEY + 8.dp; val below = safe.calculateBottomPadding() + 8.dp
            val modes = dial != null && !stripRoom
            val behindKeys = immersive || m.previewLayout == PreviewLayout.Fill // the picture takes the whole width then
            // The last photo makes way where the others need the height.
            val needed = 50.dp + 68.dp + 46.dp + 18.dp + if (modes) 44.dp + 6.dp else 0.dp
            // In the middle of the strip beside the picture, which is as wide as the column and the margin.
            SideKeys(above, below, Modifier.align(Alignment.CenterEnd).padding(end = end - 6.dp).width(CAPTURE_COLUMN - 12.dp).still(!behindKeys)) {
                // The strip has a fixed width: the name of the mode grows only a little here, and in full in the panel it opens.
                if (dial != null && modes) CompositionLocalProvider(LocalDensity provides Density(density.density, density.fontScale.coerceAtMost(1.2f))) {
                    ModeButton(dial, modePending != null, modesOpen, { val open = modesOpen; closePanels(); modesOpen = !open }, blur = behindKeys)
                }
                capture.Second(50.dp)
                capture.Main(68.dp)
                if (windowHeight - above - below >= needed) capture.Last(46.dp)
            }
        }
        if (locked) {
            // Topmost layer: takes every touch (taps, pinch, capture buttons) until a long press.
            val unlock = t("Unlock")
            val src = remember { MutableInteractionSource() }
            Box(Modifier.fillMaxSize().focusMark(src, 28.dp).keyAccess(src, onClick = { locked = false })
                .pointerInput(Unit) { detectTapGestures(onLongPress = { locked = false }) }.semantics { onClick(unlock) { locked = false; true } }) {
                StatusPill(t("Screen locked. Touch and hold to unlock."), ScaiColors.TextPrimary, Modifier.align(Alignment.BottomCenter).padding(start = start, end = end, bottom = bottom), icon = Glyph.Lock, onPicture = true)
            }
        }
    }
    if (sourceOpen) SourcePicker(vm, onDismiss = { sourceOpen = false })
    LaunchedEffect(afTarget) { if (afTarget != null) { delay(2500); afTarget = null } }
}

/**
 * For the scopes: they get the height the controls leave, less a gap. Where that is less than they like to have the whole row gets
 * smaller, and below half its size it makes way. The buttons under it keep their size: in a low window they were pressed flat before.
 */
private fun Modifier.inTheRoomLeft() = layout { row, c ->
    val like = row.maxIntrinsicHeight(c.maxWidth); val room = c.maxHeight - 8.dp.roundToPx()
    val k = if (like == 0 || !c.hasBoundedHeight) 1f else (room / like.toFloat()).coerceAtMost(1f)
    if (k < .5f) layout(c.minWidth, c.minHeight) {} else {
        val p = row.measure(Constraints(maxWidth = (c.maxWidth / k).roundToInt()))
        layout((p.width * k).roundToInt(), (p.height * k).roundToInt()) {
            if (k == 1f) p.place(0, 0) else p.placeWithLayer(0, 0) { scaleX = k; scaleY = k; transformOrigin = TransformOrigin(0f, 0f) }
        }
    }
}

/** Draws a little further out on both sides than it stands: a row that scrolls cuts off the shadows of its first and last button at its ends. */
private fun Modifier.wholeShadows(by: Dp = 8.dp) = layout { row, c ->
    val e = by.roundToPx(); val p = row.measure(c.copy(minWidth = if (c.minWidth > 0) c.minWidth + 2 * e else 0, maxWidth = c.maxWidth + 2 * e))
    layout((p.width - 2 * e).coerceAtLeast(0), p.height) { p.place(-e, 0) }
}

/** Panel above the controls: grows out of the button that opened it. */
@Composable
private fun Panel(visible: Boolean, origin: TransformOrigin, content: @Composable () -> Unit) {
    val still = LocalScaiUi.current.reduceMotion
    AnimatedVisibility(visible,
        enter = fadeIn(Motion.fade()) + if (still) EnterTransition.None else scaleIn(Motion.plain(), .93f, origin),
        exit = fadeOut(Motion.press()) + if (still) ExitTransition.None else scaleOut(Motion.plain(), .95f, origin)) { content() }
}

/** Hides the status and navigation bars while full-screen monitoring (swipe shows them briefly). */
@Composable
private fun ImmersiveSystemBars(on: Boolean) {
    val view = LocalView.current
    DisposableEffect(on) {
        var ctx = view.context
        while (ctx is ContextWrapper && ctx !is Activity) ctx = ctx.baseContext
        val window = (ctx as? Activity)?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, view) }
        if (controller != null) {
            if (on) {
                controller.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                controller.hide(WindowInsetsCompat.Type.systemBars())
            } else controller.show(WindowInsetsCompat.Type.systemBars())
        }
        onDispose { controller?.show(WindowInsetsCompat.Type.systemBars()) }
    }
}

/** The picture on screen is no longer live: says why, and offers a restart where one can help. */
@Composable
private fun LiveViewBanner(state: State<LiveViewStatus>, modifier: Modifier, onRetry: () -> Unit) {
    val live = state.value
    // A screen reader says it when it comes up or means something new, not again with every second that passes.
    val news by produceState(true, live.phase, live.recoveryAttempt) { value = true; delay(900); value = false }
    GlassSurface(modifier.widthIn(max = 520.dp).fillMaxWidth(), radius = 20.dp, kind = GlassKind.Panel) {
        Row(Modifier.padding(start = 14.dp, end = 10.dp, top = 8.dp, bottom = 8.dp).semantics { if (news) liveRegion = LiveRegionMode.Polite }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            ScaiIcon(Glyph.VideoOff, null, Modifier.size(20.dp), tint = ScaiColors.Warn)
            Text(when (live.phase) {
                LiveViewPhase.RECOVERING -> t("This picture is old. Starting Live View again, try %d of %d.", live.recoveryAttempt, LiveViewController.MAX_ATTEMPTS)
                LiveViewPhase.FAILED -> t("Live View stopped. %s", live.message?.let { t(it) } ?: "").trim()
                else -> t("This picture is old. Nothing new from the camera for %d s.", live.frameAgeMillis / 1000)
            }, style = ScaiType.caption, color = ScaiColors.TextPrimary, modifier = Modifier.weight(1f))
            if (live.phase == LiveViewPhase.FAILED || live.phase == LiveViewPhase.STALLED) GlassButton(t("Start again"), onRetry)
        }
    }
}

// ---------------------------------------------------------------------------------- live view

@Composable
private fun LiveViewLayer(
    vm: AppViewModel, frameState: LivePicture, m: MonitorSettings, source: MonitorSourceKind, zoom: Float, pan: Offset,
    afTarget: Pair<Float, Float>?, focus: FocusState, stale: Boolean,
    onTap: (Float, Float) -> Unit, onDoubleTap: () -> Unit, onZoomPan: (Float, Offset) -> Unit,
    /** Area left free by the controls (portrait: between info bar and bottom controls). */
    viewport: PaddingValues = PaddingValues(0.dp),
) {
    val settingsState = vm.settings.collectAsState()
    val selectedVideo by remember { derivedStateOf { settingsState.value.videoSource } }
    // Only the frame size triggers layout; pixels are read in the draw phase.
    val frameSize by remember { derivedStateOf { frameState.value?.let { it.sourceWidth to it.sourceHeight } ?: (16 to 9) } }
    BoxWithConstraints(Modifier.fillMaxSize().background(Color.Black).padding(viewport)) {
        val viewW = constraints.maxWidth.toFloat(); val viewH = constraints.maxHeight.toFloat()
        val aspect = LiveViewGeometry.displayAspect(frameSize.first, frameSize.second, m.anamorphic, m.extraRotation)
        val fit = if (m.previewLayout == PreviewLayout.Fill) PreviewFit.FILL else PreviewFit.FIT
        val box = LiveViewGeometry.imageRect(viewW, viewH, aspect, fit)
        val imageRect = Rect(box.left, box.top, box.right, box.bottom)
        val transform = ViewTransform(zoom, pan.x, pan.y, m.extraRotation, m.mirror)
        val currentTransform by rememberUpdatedState(transform)
        val currentBox by rememberUpdatedState(box)

        val gestures = Modifier
            .pointerInput(viewW, viewH) {
                detectTapGestures(
                    onTap = { p ->
                        LiveViewGeometry.viewToFrame(p.x, p.y, currentBox, currentTransform, viewW, viewH)?.let { (u, v) -> onTap(u, v) }
                    },
                    onDoubleTap = { onDoubleTap() },
                )
            }
            .pointerInput(viewW, viewH) {
                detectTransformGestures { _, p, z, _ ->
                    val t = currentTransform
                    val nz = (t.zoom * z).coerceIn(1f, LiveViewGeometry.MAX_ZOOM)
                    val (px, py) = LiveViewGeometry.clampPan(nz, t.panX + p.x, t.panY + p.y, currentBox, viewW, viewH)
                    onZoomPan(nz, Offset(px, py))
                }
            }

        if (source == MonitorSourceKind.VIDEO_DEVICE && selectedVideo != null) {
            val density = LocalDensity.current
            UvcTexture(vm, selectedVideo!!, Modifier.offset { IntOffset(imageRect.left.toInt(), imageRect.top.toInt()) }
                .size(with(density) { imageRect.width.toDp() }, with(density) { imageRect.height.toDp() })
                .graphicsLayer {
                    scaleX = zoom * (if (m.mirror) -1f else 1f); scaleY = zoom
                    translationX = pan.x; translationY = pan.y
                    rotationZ = m.extraRotation * 90f
                })
        }

        val guideColor = Color(m.guideColor).copy(alpha = m.guideOpacity)
        val compareMeasurer = rememberTextMeasurer()
        val compareBefore = t("Before"); val compareAfter = t("After") + " · LUT"
        val compareStyle = ScaiType.caption.copy(color = Color.White, shadow = Shadow(Color.Black, blurRadius = 4f))
        val inFocus = ScaiColors.Good; val desqueezed = ScaiColors.Info.copy(alpha = 0.5f)
        // The first picture after connecting/switching source fades in (one-shot; static afterwards).
        val hasPicture by remember { derivedStateOf { frameState.value?.image != null } }
        val focusFrames by remember { derivedStateOf { frameState.value?.focusFrames } }
        val pictureAlpha by animateFloatAsState(if (hasPicture) 1f else 0f, Motion.fade(), label = "lvIn")
        // Three layers, each drawn again only for what is in it: the picture, the lines that lie still on it, the focus marks.
        Canvas(Modifier.fillMaxSize().then(gestures).graphicsLayer()) {
            val frame = frameState.draw() // draw-phase read: a new frame only redraws this canvas
            withTransform({
                translate(pan.x, pan.y)
                scale(zoom * (if (m.mirror) -1f else 1f), zoom, center)
                rotate(m.extraRotation * 90f, center)
            }) {
                val d = LiveViewGeometry.drawRect(box, m.extraRotation)
                val dst = Rect(d.left, d.top, d.right, d.bottom)
                val original = if (m.lutCompare && m.lutEnabled) frame?.original else null
                if (original != null && frame?.image != null) {
                    // Before / after: left half the camera picture, right half with the LUT (same frame).
                    val mid = (dst.left + dst.right) / 2
                    clipRect(dst.left, dst.top, mid, dst.bottom) { drawBitmapInto(original, dst, pictureAlpha) }
                    clipRect(mid, dst.top, dst.right, dst.bottom) { drawBitmapInto(frame.image, dst, pictureAlpha) }
                } else frame?.image?.let { drawBitmapInto(it, dst, pictureAlpha) }
                frame?.falseColor?.let { drawBitmapInto(it, dst, m.falseColorOpacity) }
                frame?.overlay?.let { drawBitmapInto(it, dst) }
            }
            if (stale && frame?.image != null) drawRect(Color.Black.copy(alpha = 0.45f), imageRect.topLeft, imageRect.size)
            if (m.lutCompare && m.lutEnabled && frame?.original != null && m.extraRotation == 0 && zoom <= 1.05f && !m.mirror) {
                val x = (imageRect.left + imageRect.right) / 2
                drawLine(Color.White.copy(alpha = 0.8f), Offset(x, imageRect.top), Offset(x, imageRect.bottom), 1.5.dp.toPx())
                drawText(compareMeasurer, compareBefore, Offset(imageRect.left + 8.dp.toPx(), imageRect.top + 8.dp.toPx()), compareStyle)
                drawText(compareMeasurer, compareAfter, Offset(x + 8.dp.toPx(), imageRect.top + 8.dp.toPx()), compareStyle)
            }
        }
        Canvas(Modifier.fillMaxSize().graphicsLayer()) {
            drawGuides(GuideGeometry.compute(box, m, 14.dp.toPx()), guideColor, if (m.anamorphic > 1.01f) desqueezed else null, imageRect)
        }
        if (m.focusIndicators) Canvas(Modifier.fillMaxSize().graphicsLayer()) {
            if (m.overlaysVisible && !stale) {
                focusFrames?.forEach { ff ->
                    val b = LiveViewGeometry.frameBoxToView(ff.left, ff.top, ff.right, ff.bottom, box, transform, viewW, viewH)
                    drawFocusFrame(Rect(b.left, b.top, b.right, b.bottom), ff, inFocus)
                }
            }
            afTarget?.let { (u, v) ->
                val (x, y) = LiveViewGeometry.frameToView(u, v, box, transform, viewW, viewH)
                drawAfMarker(Offset(x, y), when (focus) { FocusState.FOCUSED -> inFocus; FocusState.FAILED -> ScaiColors.Rec; else -> Color.White })
            }
        }
    }
}

private fun DrawScope.drawBitmapInto(b: Bitmap, dst: Rect, alpha: Float = 1f) {
    drawImage(
        b.asImageBitmap(), srcOffset = IntOffset.Zero, srcSize = IntSize(b.width, b.height),
        dstOffset = IntOffset(dst.left.toInt(), dst.top.toInt()), dstSize = IntSize(dst.width.toInt(), dst.height.toInt()),
        alpha = alpha, filterQuality = FilterQuality.Low,
    )
}

@Composable
private fun UvcTexture(vm: AppViewModel, id: String, modifier: Modifier) {
    val context = LocalContext.current
    val hasPerm = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
    if (!hasPerm) return
    // The device is open only while the surface exists AND the app is in the foreground: Android
    // takes the camera away from background apps, and nothing reopened it on return.
    var surface by remember(id) { mutableStateOf<SurfaceTexture?>(null) }
    var started by remember { mutableStateOf(false) }
    LifecycleStartEffect(id) { started = true; onStopOrDispose { started = false; vm.closeVideoDevice() } }
    LaunchedEffect(surface, started) { val st = surface; if (st != null && started) vm.openVideoDevice(id, st) }
    AndroidView(
        factory = { ctx ->
            TextureView(ctx).apply {
                surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                    override fun onSurfaceTextureAvailable(st: SurfaceTexture, w: Int, h: Int) { surface = st }
                    override fun onSurfaceTextureSizeChanged(st: SurfaceTexture, w: Int, h: Int) {}
                    override fun onSurfaceTextureDestroyed(st: SurfaceTexture): Boolean { surface = null; vm.closeVideoDevice(); return true }
                    override fun onSurfaceTextureUpdated(st: SurfaceTexture) {}
                }
            }
        },
        modifier = modifier,
    )
}

private fun Segment.draw(scope: DrawScope, color: Color, width: Float, effect: PathEffect? = null) =
    scope.drawLine(color, Offset(x1, y1), Offset(x2, y2), width, pathEffect = effect)

/** Beside every light line on the picture runs a dark one, because the light one alone disappears in a bright sky. */
private fun edge(line: Color) = Color.Black.copy(alpha = line.alpha * .8f)
private val EdgeWidth = .75.dp

/** The dark lines on both sides of this one. They lie beside it, not below, so that a half-transparent line stays as bright as it is. */
private fun Segment.edges(scope: DrawScope, line: Color, width: Float, effect: PathEffect? = null) {
    val w = with(scope) { EdgeWidth.toPx() }
    val across = (width + w) / 2 / hypot(x2 - x1, y2 - y1).coerceAtLeast(1f)
    val d = Offset((y1 - y2) * across, (x2 - x1) * across)
    for (side in intArrayOf(1, -1)) scope.drawLine(edge(line), Offset(x1, y1) + d * side.toFloat(), Offset(x2, y2) + d * side.toFloat(), w, pathEffect = effect)
}

private inline fun FrameBox.sides(each: (Segment) -> Unit) {
    each(Segment(left, top, right, top)); each(Segment(right, top, right, bottom)); each(Segment(left, bottom, right, bottom)); each(Segment(left, top, left, bottom))
}

private fun DrawScope.drawGuides(g: Guides, line: Color, desqueezed: Color?, frame: Rect) {
    val sw = 1.dp.toPx(); val mark = 1.5.dp.toPx()
    val mask = Color.Black.copy(alpha = 0.55f)
    g.masks.forEach { drawRect(mask, Offset(it.left, it.top), Size(it.width, it.height)) }
    val dash = PathEffect.dashPathEffect(floatArrayOf(10f, 8f))
    // First the edges of all lines, then the lines, so that no edge cuts through a line it crosses.
    g.aspectEdges.forEach { it.edges(this, line, sw) }
    g.lines.forEach { it.edges(this, line, sw) }
    g.safeAreas.forEach { (b, a) -> b.sides { it.edges(this, Color.White.copy(alpha = a), sw, dash) } }
    g.centerMark.forEach { it.edges(this, Color.White, mark) }
    g.aspectEdges.forEach { it.draw(this, line, sw) }
    g.lines.forEach { it.draw(this, line, sw) }
    g.safeAreas.forEach { (b, a) -> b.sides { it.draw(this, Color.White.copy(alpha = a), sw, dash) } }
    g.centerMark.forEach { it.draw(this, Color.White, mark) }
    if (desqueezed != null) drawRect(desqueezed, frame.topLeft, frame.size, style = Stroke(1.5.dp.toPx()))
}

/** Camera-reported focus / face / tracking frame. */
private fun DrawScope.drawFocusFrame(r: Rect, f: FocusFrame, inFocus: Color) {
    val c = when {
        f.focused -> inFocus
        f.kind == FocusFrameKind.FACE || f.kind == FocusFrameKind.TRACKING -> Color.White
        else -> Color.White.copy(alpha = 0.7f)
    }
    val sw = (if (f.main) 2f else 1f).dp.toPx()
    val w = EdgeWidth.toPx()
    for (d in floatArrayOf(-(sw + w) / 2, (sw + w) / 2)) if (r.width > 2 * d && r.height > 2 * d) drawRect(edge(c), r.topLeft + Offset(d, d), Size(r.width - 2 * d, r.height - 2 * d), style = Stroke(w))
    drawRect(c, r.topLeft, r.size, style = Stroke(sw))
}

/** Corner brackets where the camera was asked to focus; they turn green once it is in focus. */
private fun DrawScope.drawAfMarker(p: Offset, c: Color) {
    val s = 32.dp.toPx(); val r = 7.dp.toPx(); val len = 12.dp.toPx()
    val path = Path().apply {
        for ((sx, sy) in listOf(-1f to -1f, 1f to -1f, 1f to 1f, -1f to 1f)) {
            val x = p.x + sx * s; val y = p.y + sy * s
            moveTo(x, y - sy * len); lineTo(x, y - sy * r); quadraticTo(x, y, x - sx * r, y); lineTo(x - sx * len, y)
        }
    }
    drawPath(path, Color.Black.copy(alpha = .35f), style = Stroke(4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
    drawPath(path, c, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
}

// ---------------------------------------------------------------------------------- capture

/**
 * One large button for what the camera's mode is for: photos in photo modes, recording in modes that record. The other one stands
 * beside it, smaller, because most cameras record in photo modes too. Only what the camera reports it can do is there.
 */
private class CaptureKeys(private val vm: AppViewModel, private val caps: Set<Capability>, private val capturing: Boolean, private val video: Boolean, private val onOpenLibrary: () -> Unit) {
    private val both = Capability.MOVIE_RECORD in caps && Capability.STILL_CAPTURE in caps

    @Composable fun Main(size: Dp) = Key(if (both) video else Capability.MOVIE_RECORD in caps, size)
    @Composable fun Second(size: Dp) { if (both) Key(!video, size) }

    @Composable fun Last(size: Dp) {
        val items by vm.transfers.collectAsState()
        val last = items.firstOrNull { it.state == TransferState.SAVED }
        LastCaptureThumb(vm, last?.destUri, last?.kind, onOpenLibrary, size, ground = Color(0xB3060A14)) // it can stand on a bright picture
    }

    @Composable private fun Key(record: Boolean, size: Dp) {
        val rec by vm.recording.collectAsState()
        if (record) ShutterButton(video = true, recording = rec.recording, busy = false, enabled = true, onTap = { vm.toggleRecording() }, buttonSize = size)
        else ShutterButton(video = false, recording = false, busy = capturing, enabled = true,
            onTap = { vm.capture(0) }, onHold = if (Capability.CONTINUOUS_SHOOTING in caps) vm::continuous else null, buttonSize = size)
    }
}

/** While the camera records, both buttons stay where they are, even if its mode changes: the next tap has to stop the recording. */
@Composable
private fun rememberCaptureKeys(vm: AppViewModel, caps: Set<Capability>, capturing: Boolean, rolls: Boolean, onOpenLibrary: () -> Unit): CaptureKeys {
    val rec by vm.recording.collectAsState()
    var video by remember { mutableStateOf(rolls) }
    if (!rec.recording && !capturing) SideEffect { video = rolls }
    return CaptureKeys(vm, caps, capturing, video, onOpenLibrary)
}

// ---------------------------------------------------------------------------------- info bar

@Composable
private fun InfoBar(
    vm: AppViewModel, frameState: State<MonitorFrame?>, live: State<LiveViewStatus>, status: CameraStatus, model: String?, kind: ConnectionKind?,
    source: MonitorSourceKind, deviceFps: Float, overPicture: Boolean, wide: Boolean, modifier: Modifier,
) {
    val rec by vm.recording.collectAsState()
    val settings by vm.settings.collectAsState()
    val device = source == MonitorSourceKind.VIDEO_DEVICE
    val scroll = rememberScrollState()
    GlassSurface(modifier, radius = 22.dp, kind = GlassKind.Overlay, blur = overPicture) {
        Row(Modifier.heightIn(min = 44.dp).padding(horizontal = 14.dp).fadeEnds(scroll).horizontalScroll(scroll), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            RecTally(rec)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                ScaiIcon(when { device || kind?.isUsb == true -> Glyph.Usb; kind?.isWifi == true -> Glyph.Wifi; else -> Glyph.LinkOff }, null, Modifier.size(18.dp), tint = ScaiColors.TextTertiary, tone = if (device || kind != null) Tone.Teal else null)
                Text(if (device) t("Video device") else model ?: t("No camera"), style = ScaiType.headline, fontSize = 14.5.sp, color = ScaiColors.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (device) {
                if (deviceFps > 0) Text("${deviceFps.roundToInt()} fps", style = ScaiType.mono, color = ScaiColors.TextSecondary)
            } else FrameRate(live, wide)
            status.batteryPercent?.let { Reading(Glyph.Battery, "$it%", t("Camera battery"), if (it < 15) ScaiColors.Bad else ScaiColors.Good) }
            cardLeft(status)?.let { (n, unit) -> Reading(Glyph.Card, t(unit, n), t("Left on the memory card"), ScaiColors.TextSecondary) }
            if (settings.monitor.exposureMeter) EvReadout(frameState)
            status.temperatureLabel?.let { Reading(Glyph.Temperature, t(it), t("Camera temperature"), ScaiColors.Warn) }
        }
    }
}

/** By itself, because it changes twice a second. Phones upright: the rate only, so battery and card stay visible; the size is in the connection details. */
@Composable
private fun FrameRate(state: State<LiveViewStatus>, wide: Boolean) {
    val live = state.value
    if (live.frameWidth > 0) Text((if (wide) "${live.frameWidth} × ${live.frameHeight} · " else "") + "${live.fps.roundToInt()} fps", style = ScaiType.mono, color = if (live.phase == LiveViewPhase.LIVE) ScaiColors.TextSecondary else ScaiColors.Warn)
}

@Composable
private fun Reading(icon: Glyph, value: String, name: String, tint: Color) = Row(Modifier.semantics(mergeDescendants = true) { contentDescription = "$name: $value" }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
    ScaiIcon(icon, null, Modifier.size(17.dp), tint = tint)
    Text(value, style = ScaiType.mono, color = ScaiColors.TextPrimary, maxLines = 1)
}

// ---------------------------------------------------------------------------------- empty

/** No picture: says why, and offers what helps. */
@Composable
private fun MonitorEmpty(vm: AppViewModel, link: LinkState, state: State<LiveViewStatus>, kind: ConnectionKind?, wide: Boolean, onConnect: () -> Unit, onSource: () -> Unit) {
    val live = state.value
    val connected = link is LinkState.Connected
    val restart: @Composable () -> Unit = { GlassButton(t("Start again"), { vm.retryLiveView() }, icon = Glyph.Refresh, kind = ButtonKind.Primary) }
    val scroll = rememberScrollState()
    GlassSurface(Modifier.widthIn(max = if (wide) 560.dp else 460.dp)) {
        Column(Modifier.verticalScroll(scroll)) {
            when {
                link.recovering -> EmptyState(Glyph.Refresh, t("Reconnecting…"), t("Live View returns once the camera answers."), wide = wide)
                connected && kind == ConnectionKind.USB_MTP -> EmptyState(Glyph.VideoOff, t("Live View needs another USB mode"),
                    t("On the camera, set the USB connection mode to PC Remote (Remote Shooting) or USB Streaming. In MTP mode you can still copy photos and movies in Library."), tone = Tone.Orange, wide = wide)
                connected && live.phase == LiveViewPhase.FAILED -> EmptyState(Glyph.VideoOff, t("Live View stopped"), live.message?.let { t(it) } ?: t("Start it again, or reconnect the camera."), tone = Tone.Red, wide = wide) { restart() }
                connected && live.phase == LiveViewPhase.RECOVERING -> EmptyState(Glyph.Refresh, t("Live View was interrupted"), t("Starting again, try %d of %d…", live.recoveryAttempt, LiveViewController.MAX_ATTEMPTS), wide = wide)
                connected && live.phase == LiveViewPhase.STALLED -> EmptyState(Glyph.VideoOff, t("No picture from the camera"), t("Close any menu or playback on the camera, then start Live View again."), tone = Tone.Orange, wide = wide) { restart() }
                connected && live.phase != LiveViewPhase.UNSUPPORTED -> EmptyState(Glyph.Video, t("Waiting for the picture…"), t("The camera is starting Live View."), wide = wide)
                connected -> EmptyState(Glyph.VideoOff, t("No Live View on this connection"), t("Connect over USB with PC Remote, or over Wi-Fi, to see the picture here."), tone = Tone.Orange, wide = wide) {
                    GlassButton(t("Change connection"), onConnect, icon = Glyph.Connect)
                }
                link is LinkState.Connecting -> EmptyState(Glyph.Refresh, t("Connecting…"), t(link.step), wide = wide)
                link is LinkState.Failed -> EmptyState(Glyph.LinkOff, t(link.title), t(link.message), tone = Tone.Red, wide = wide) {
                    GlassButton(t("Try again"), { if (!vm.graph.connection.retry(link)) onConnect() }, Modifier.fillMaxWidth(), icon = Glyph.Refresh, kind = ButtonKind.Primary)
                    GlassButton(t("Change connection"), onConnect, Modifier.fillMaxWidth(), icon = Glyph.Connect, kind = ButtonKind.Plain)
                }
                else -> EmptyState(Glyph.Monitor, t("No camera connected"), t("Connect your camera over USB-C or Wi-Fi to see its picture here. USB Streaming and HDMI capture devices work too."), wide = wide) {
                    GlassButton(t("Connect a camera"), onConnect, Modifier.fillMaxWidth(), icon = Glyph.Connect, kind = ButtonKind.Primary)
                    GlassButton(t("Choose a video device"), onSource, Modifier.fillMaxWidth(), icon = Glyph.Source, kind = ButtonKind.Plain)
                }
            }
        }
    }
}

package app.scai.ui.screens

import app.scai.ui.HoldLiveView
import app.scai.ui.components.ExposureStrip
import app.scai.ui.components.AdjustmentPanel
import app.scai.ui.components.RecTally
import app.scai.core.camera.ValueTag
import app.scai.domain.PhotoSetting
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.foundation.layout.PaddingValues
import android.Manifest
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.SurfaceTexture
import android.view.TextureView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AspectRatio
import androidx.compose.material.icons.rounded.BatteryFull
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Contrast
import androidx.compose.material.icons.rounded.CropFree
import androidx.compose.material.icons.rounded.Fullscreen
import androidx.compose.material.icons.rounded.FullscreenExit
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.GridOn
import androidx.compose.material.icons.automirrored.rounded.Input
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.SdCard
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.material.icons.rounded.VideocamOff
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material.icons.rounded.ZoomIn
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.text.drawText
import app.scai.core.analysis.WaveformGraticule
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import app.scai.core.analysis.FrameAnalyzer
import app.scai.core.analysis.ScopeData
import app.scai.core.camera.Capability
import app.scai.core.camera.ConnectionKind
import app.scai.core.camera.FocusState
import app.scai.core.connection.LinkState
import app.scai.core.live.MonitorFrame
import app.scai.core.camera.FocusFrame
import app.scai.core.camera.FocusFrameKind
import app.scai.core.live.GuideGeometry
import app.scai.core.live.Guides
import app.scai.core.live.LiveViewGeometry
import app.scai.core.live.PreviewFit
import app.scai.core.live.Segment
import app.scai.core.live.ViewTransform
import app.scai.domain.LiveViewController
import app.scai.domain.LiveViewPhase
import app.scai.domain.LiveViewStatus
import app.scai.settings.PreviewLayout
import app.scai.settings.SafeAreaPreset
import app.scai.settings.ScopesSource
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.material.icons.rounded.FitScreen
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.LayersClear
import androidx.compose.material.icons.rounded.ZoomOut
import androidx.compose.material.icons.rounded.Refresh
import kotlin.math.roundToInt
import app.scai.settings.AspectGuide
import app.scai.settings.GridType
import app.scai.settings.InputProfile
import app.scai.settings.MonitorSettings
import app.scai.settings.ScopeMode
import app.scai.settings.HistogramChannels
import app.scai.settings.ScopePosition
import app.scai.settings.ScopeSize
import app.scai.settings.WaveformScale
import androidx.compose.material.icons.rounded.Compare
import androidx.compose.material.icons.rounded.Gradient
import androidx.compose.material.icons.rounded.Lock
import app.scai.ui.AppViewModel
import app.scai.ui.MonitorSourceKind
import app.scai.ui.components.EmptyState
import app.scai.ui.components.GlassButton
import app.scai.ui.components.GlassChip
import app.scai.ui.components.GlassIconButton
import app.scai.ui.components.OptionPicker
import app.scai.ui.components.SliderRow
import app.scai.ui.components.StatusPill
import app.scai.ui.glass.GlassBackdropHost
import app.scai.ui.glass.GlassSurface
import app.scai.ui.glass.GlassTone
import app.scai.ui.t
import app.scai.ui.theme.Motion
import app.scai.ui.theme.ScaiColors
import app.scai.ui.theme.ScaiType
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.Locale

@Composable
fun MonitorScreen(vm: AppViewModel, immersive: Boolean, onImmersive: (Boolean) -> Unit, contentPadding: Modifier) {
    HoldLiveView(vm)
    // Frames are read only where they are drawn (draw phase / scopes), so a new frame does not
    // recompose the whole screen.
    val frameState = vm.frames.collectAsState()
    val settings by vm.settings.collectAsState()
    val m = settings.monitor
    val session by vm.session.collectAsState()
    val status by vm.status.collectAsState()
    val caps by vm.caps.collectAsState()
    val link by vm.link.collectAsState()
    val source by vm.monitorSource.collectAsState()
    val live by vm.liveViewStatus.collectAsState()
    val videoState by vm.graph.videoSource.state.collectAsState()
    var toolsOpen by remember { mutableStateOf(false) }
    var adjusting by remember { mutableStateOf<PhotoSetting?>(null) }
    val photoControls by vm.photoControls.collectAsState()
    val videoControls by vm.videoControls.collectAsState()
    val pending by vm.controlPending.collectAsState()
    val feedback by vm.controlFeedback.collectAsState()
    val capturing by vm.capturing.collectAsState()
    // Movie exposure modes get the video control set (no stills-only settings such as drive).
    val movieMode = ValueTag.isMovieMode(photoControls.firstOrNull { it.setting == PhotoSetting.EXPOSURE_MODE }?.prop?.currentTag)
    val controls = if (movieMode) videoControls else photoControls
    val cameraControls = source == MonitorSourceKind.CAMERA && link is LinkState.Connected && controls.isNotEmpty()
    // Window size (not the screen's): correct in split-screen and freeform windows.
    val portrait = LocalWindowInfo.current.containerSize.let { it.height > it.width }
    // Portrait: live view sits between the info bar and the bottom controls instead of under them.
    var hostTop by remember { mutableFloatStateOf(0f) }
    var hostBottom by remember { mutableFloatStateOf(0f) }
    var hostWidth by remember { mutableFloatStateOf(0f) }
    val frameAspect by remember(m.anamorphic, m.extraRotation) { derivedStateOf { frameState.value?.let { LiveViewGeometry.displayAspect(it.sourceWidth, it.sourceHeight, m.anamorphic, m.extraRotation) } } }
    var topBarBottom by remember { mutableFloatStateOf(0f) }
    var controlsTop by remember { mutableFloatStateOf(0f) }
    val density = LocalDensity.current
    val viewport = if (!portrait || hostBottom <= 0f || controlsTop <= 0f) PaddingValues(0.dp) else with(density) {
        val gap = 6.dp.toPx()
        val top = (topBarBottom - hostTop).coerceAtLeast(0f) + gap
        var bottom = (hostBottom - controlsTop).coerceAtLeast(0f) + gap
        // Fit: anchor the picture under the info bar; spare height goes below it (the viewport is
        // the picture itself, so zoom, pan and tap-to-focus stay centred on it).
        val aspect = frameAspect
        if (aspect != null && m.previewLayout == PreviewLayout.Fit && hostWidth > 0f) {
            val avail = hostBottom - hostTop - top - bottom
            val imageH = hostWidth / aspect
            if (imageH < avail) bottom += avail - imageH
        }
        PaddingValues(top = top.toDp(), bottom = bottom.toDp())
    }
    fun closePanels(): Boolean { val any = toolsOpen || adjusting != null; toolsOpen = false; adjusting = null; return any }
    var sourceOpen by remember { mutableStateOf(false) }
    /** Screen lock (Phase 09): blocks every touch on the monitor until a long press. Not saved. */
    var locked by remember { mutableStateOf(false) }
    androidx.activity.compose.BackHandler(enabled = locked) { }
    var zoom by remember { mutableFloatStateOf(1f) }
    var pan by remember { mutableStateOf(Offset.Zero) }
    /** Touch-AF target in normalised frame coordinates (stays on the subject while zooming). */
    var afTarget by remember { mutableStateOf<Pair<Float, Float>?>(null) }
    val hasImage by remember { derivedStateOf { frameState.value?.image != null } }
    val lum by remember { derivedStateOf { ((((frameState.value?.scopes?.meanLuma ?: 60.0) / 255.0) * 20).roundToInt() / 20f) } }
    val stale = source == MonitorSourceKind.CAMERA && live.phase in setOf(LiveViewPhase.STALLED, LiveViewPhase.RECOVERING, LiveViewPhase.FAILED)

    ImmersiveSystemBars(immersive)
    LaunchedEffect(m.extraRotation, m.previewLayout, m.anamorphic, source) { zoom = 1f; pan = Offset.Zero }

    GlassBackdropHost(
        Modifier.fillMaxSize().background(Color.Black).onGloballyPositioned { val b = it.boundsInRoot(); hostTop = b.top; hostBottom = b.bottom; hostWidth = b.width },
        luminance = lum,
        backdrop = {
            LiveViewLayer(vm, frameState, m, source, zoom, pan, afTarget, status.focus, stale,
                onTap = { u, v ->
                    // A tap first dismisses an open panel (no accidental AF while adjusting).
                    if (!closePanels() && Capability.TOUCH_AF in caps && source == MonitorSourceKind.CAMERA) { afTarget = u to v; vm.touchFocus(u, v) }
                },
                onDoubleTap = { if (zoom > 1.05f) { zoom = 1f; pan = Offset.Zero } else zoom = 3f },
                onZoomPan = { z, p -> zoom = z; pan = p },
                viewport = viewport,
            )
        },
    ) {
        if (source == MonitorSourceKind.CAMERA && !hasImage) {
            Box(Modifier.fillMaxSize().then(contentPadding), contentAlignment = Alignment.Center) {
                MonitorEmpty(vm, link, live, session?.kind) { sourceOpen = true }
            }
        }
        Column(Modifier.fillMaxSize().then(contentPadding).windowInsetsPadding(WindowInsets.safeDrawing).padding(10.dp)) {
            // ---- top info bar
            Row(Modifier.onGloballyPositioned { topBarBottom = it.boundsInRoot().bottom }, verticalAlignment = Alignment.CenterVertically) {
                if (m.showInfoBar) InfoBar(vm, frameState, live, status, session?.identity?.displayName, session?.kind, source, videoState.fps, Modifier.weight(1f))
                else Spacer(Modifier.weight(1f))
                Spacer(Modifier.width(8.dp))
                GlassIconButton(if (immersive) Icons.Rounded.FullscreenExit else Icons.Rounded.Fullscreen, t("Full screen"), { onImmersive(!immersive) })
            }
            if (stale && hasImage) {
                Spacer(Modifier.height(8.dp))
                LiveViewBanner(live, onRetry = { vm.retryLiveView() })
            }
            if (m.scopePosition == ScopePosition.TopStart || m.scopePosition == ScopePosition.TopEnd) {
                Spacer(Modifier.height(8.dp))
                ScopesDock(frameState, m, vm)
            }
            Spacer(Modifier.weight(1f))
            val hasCapture = source == MonitorSourceKind.CAMERA && (Capability.STILL_CAPTURE in caps || Capability.MOVIE_RECORD in caps)
            Column(Modifier.padding(end = if (!portrait && hasCapture) 84.dp else 0.dp)) {
                // ---- panels (float over the picture; they never resize the live view)
                val adjust = adjusting?.let { a -> controls.firstOrNull { it.setting == a } }
                AnimatedVisibility(adjust != null, enter = fadeIn() + scaleIn(Motion.plain(), initialScale = 0.96f, transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 1f)),
                    exit = fadeOut() + scaleOut(Motion.plain(), targetScale = 0.96f, transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 1f))) {
                    adjust?.let { c ->
                        AdjustmentPanel(c, c.code in pending, feedback[c.code],
                            PhotoControlActions(step = vm::stepControl, select = vm::selectControl, auto = vm::setControlAuto),
                            onClose = { adjusting = null }, modifier = Modifier.padding(bottom = 8.dp),
                            kelvin = controls.firstOrNull { it.setting == PhotoSetting.COLOR_TEMP })
                    }
                }
                AnimatedVisibility(toolsOpen, enter = fadeIn() + scaleIn(Motion.plain(), initialScale = 0.9f, transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 1f)),
                    exit = fadeOut() + scaleOut(Motion.plain(), targetScale = 0.9f, transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 1f))) {
                    Box(Modifier.padding(bottom = 8.dp)) { ToolsPanel(vm, m, frameState, onClose = { toolsOpen = false }) }
                }
                Column(Modifier.onGloballyPositioned { controlsTop = it.boundsInRoot().top }) {
                    // ---- scopes dock (bottom positions)
                    if (m.scopePosition == ScopePosition.BottomStart || m.scopePosition == ScopePosition.BottomEnd) {
                        ScopesDock(frameState, m, vm)
                        Spacer(Modifier.height(8.dp))
                    }
                    // ---- camera exposure / colour / focus strip
                    if (cameraControls) {
                        ExposureStrip(controls, pending, adjusting, status.focus, onOpen = { st -> toolsOpen = false; adjusting = if (adjusting == st) null else st },
                            layout = app.scai.ui.components.stripLayoutOf(settings.ui.stripLayout))
                        Spacer(Modifier.height(8.dp))
                    }
                    // ---- tool strip (+ capture controls in portrait)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            GlassIconButton(Icons.Rounded.Tune, t("Monitoring tools"), { adjusting = null; toolsOpen = !toolsOpen }, active = toolsOpen)
                            GlassIconButton(Icons.Rounded.Lock, t("Lock screen"), { closePanels(); locked = true })
                            GlassIconButton(if (m.overlaysVisible) Icons.Rounded.Layers else Icons.Rounded.LayersClear, t("Show overlays"),
                                { vm.graph.settings.updateMonitor { it.copy(overlaysVisible = !it.overlaysVisible) } }, active = m.overlaysVisible)
                            GlassIconButton(Icons.Rounded.CropFree, t("Focus Peaking"), { vm.graph.settings.updateMonitor { it.withTool(4, !it.peaking) } }, active = m.peaking, activeColor = Color(m.peakingColor))
                            GlassIconButton(Icons.Rounded.Contrast, t("Zebra"), { vm.graph.settings.updateMonitor { it.withTool(1, !it.zebra) } }, active = m.zebra)
                            GlassIconButton(Icons.Rounded.Palette, t("False Color"), { vm.graph.settings.updateMonitor { it.withTool(2, !it.falseColor) } }, active = m.falseColor)
                            GlassIconButton(Icons.Rounded.GraphicEq, t("Waveform"), { vm.graph.settings.updateMonitor { it.withScope(2, !it.waveform) } }, active = m.waveform)
                            if (m.lutFile != null) {
                                GlassIconButton(Icons.Rounded.Gradient, t("LUT preview"), { vm.graph.settings.updateMonitor { it.copy(lutEnabled = !it.lutEnabled) } }, active = m.lutEnabled)
                                if (m.lutEnabled) GlassIconButton(Icons.Rounded.Compare, t("Before / after"), { vm.graph.settings.updateMonitor { it.copy(lutCompare = !it.lutCompare) } }, active = m.lutCompare)
                            }
                            GlassIconButton(Icons.Rounded.GridOn, t("Grid"), { vm.graph.settings.updateMonitor { it.copy(grid = !it.grid) } }, active = m.grid)
                            GlassIconButton(Icons.Rounded.FitScreen, t(if (m.previewLayout == PreviewLayout.Fit) "Fill screen" else "Fit whole frame"),
                                { vm.graph.settings.updateMonitor { it.copy(previewLayout = if (it.previewLayout == PreviewLayout.Fit) PreviewLayout.Fill else PreviewLayout.Fit) } },
                                active = m.previewLayout == PreviewLayout.Fill)
                            GlassIconButton(Icons.Rounded.ZoomIn, t("Focus assist"), { if (zoom > 1.05f) { zoom = 1f; pan = Offset.Zero } else zoom = 4f }, active = zoom > 1.05f)
                            if (Capability.ZOOM in caps) {
                                GlassIconButton(Icons.Rounded.ZoomOut, t("Lens zoom out"), { vm.zoom(false) })
                                GlassIconButton(Icons.Rounded.ZoomIn, t("Lens zoom in"), { vm.zoom(true) })
                            }
                            GlassIconButton(Icons.AutoMirrored.Rounded.Input, t("Video source"), { sourceOpen = true }, active = source == MonitorSourceKind.VIDEO_DEVICE)
                        }
                        if (portrait && hasCapture) { Spacer(Modifier.width(10.dp)); CaptureCluster(vm, caps, status, capturing, vertical = false) }
                    }
                }
            }
        }
        if (!portrait && source == MonitorSourceKind.CAMERA && (Capability.STILL_CAPTURE in caps || Capability.MOVIE_RECORD in caps)) {
            Box(Modifier.align(Alignment.CenterEnd).then(contentPadding).windowInsetsPadding(WindowInsets.safeDrawing).padding(end = 12.dp)) {
                CaptureCluster(vm, caps, status, capturing, vertical = true)
            }
        }
        // Status pills, stacked under the info bar.
        // Phase 08 option B: on PTP links a photo download holds the link, so live view pauses.
        val transferSum by vm.transferSummary.collectAsState()
        val sharedLink = session?.kind == ConnectionKind.USB_PTP_REMOTE || session?.kind == ConnectionKind.WIFI_PTP_IP
        val downloadPause = source == MonitorSourceKind.CAMERA && sharedLink && transferSum.cameraPhotoDownloading
        // Phase 07 P7-K4: the quick setting chips show the last values read when a read fails.
        val staleSettings = cameraControls && status.propertiesStale
        if (!locked && (zoom > 1.05f || downloadPause || staleSettings)) {
            Column(Modifier.align(Alignment.TopCenter).windowInsetsPadding(WindowInsets.safeDrawing).padding(top = 70.dp, start = 16.dp, end = 16.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (zoom > 1.05f) StatusPill(t("Digital magnification %s×", String.format(Locale.US, "%.1f", zoom)) + " · " + t("live view resolution limits detail"), ScaiColors.Accent)
                if (downloadPause) StatusPill(t("Live view paused while the photo downloads from the camera"), ScaiColors.Info)
                if (staleSettings) StatusPill(t("Camera settings could not be read · values may be out of date"), ScaiColors.Warn)
            }
        }
        if (locked) {
            // Topmost layer: takes every touch (taps, pinch, capture buttons) until a long press.
            Box(Modifier.fillMaxSize().pointerInput(Unit) { detectTapGestures(onLongPress = { locked = false }) }) {
                Box(Modifier.align(Alignment.BottomCenter).windowInsetsPadding(WindowInsets.safeDrawing).padding(bottom = 24.dp)) {
                    StatusPill(t("Screen locked · touch and hold to unlock"), ScaiColors.Accent)
                }
            }
        }
    }
    if (sourceOpen) SourcePicker(vm, onDismiss = { sourceOpen = false })
    LaunchedEffect(afTarget) { if (afTarget != null) { delay(2500); afTarget = null } }
}

/** Hides the status and navigation bars while full-screen monitoring (swipe shows them briefly). */
@Composable
private fun ImmersiveSystemBars(on: Boolean) {
    val view = androidx.compose.ui.platform.LocalView.current
    DisposableEffect(on) {
        var ctx = view.context
        while (ctx is android.content.ContextWrapper && ctx !is android.app.Activity) ctx = ctx.baseContext
        val window = (ctx as? android.app.Activity)?.window
        val controller = window?.let { androidx.core.view.WindowCompat.getInsetsController(it, view) }
        if (controller != null) {
            if (on) {
                controller.systemBarsBehavior = androidx.core.view.WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
                controller.hide(androidx.core.view.WindowInsetsCompat.Type.systemBars())
            } else controller.show(androidx.core.view.WindowInsetsCompat.Type.systemBars())
        }
        onDispose { controller?.show(androidx.core.view.WindowInsetsCompat.Type.systemBars()) }
    }
}

@Composable
private fun LiveViewBanner(live: LiveViewStatus, onRetry: () -> Unit) {
    GlassSurface(Modifier.fillMaxWidth().widthIn(max = 520.dp), shape = RoundedCornerShape(18.dp), tone = GlassTone.Regular, elevation = 8.dp) {
        Row(Modifier.padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.VideocamOff, null, Modifier.size(18.dp), tint = ScaiColors.Warn)
            Spacer(Modifier.width(10.dp))
            Text(when (live.phase) {
                LiveViewPhase.RECOVERING -> t("Live view interrupted — restarting (attempt %d of %d). The image shown is not live.", live.recoveryAttempt, LiveViewController.MAX_ATTEMPTS)
                LiveViewPhase.FAILED -> t("Live view stopped: %s", live.message ?: "")
                else -> t("Live view paused — no new frame for %s s. The image shown is not live.", String.format(Locale.US, "%.1f", live.frameAgeMillis / 1000f))
            }, style = ScaiType.caption, color = ScaiColors.TextPrimary, modifier = Modifier.weight(1f))
            if (live.phase == LiveViewPhase.FAILED || live.phase == LiveViewPhase.STALLED) {
                Spacer(Modifier.width(8.dp))
                GlassButton(t("Restart"), onRetry)
            }
        }
    }
}

// ---------------------------------------------------------------------------------- live view

@Composable
private fun LiveViewLayer(
    vm: AppViewModel, frameState: State<MonitorFrame?>, m: MonitorSettings, source: MonitorSourceKind, zoom: Float, pan: Offset,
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
            val density = androidx.compose.ui.platform.LocalDensity.current
            UvcTexture(vm, selectedVideo!!, Modifier.offset { IntOffset(imageRect.left.toInt(), imageRect.top.toInt()) }
                .size(with(density) { imageRect.width.toDp() }, with(density) { imageRect.height.toDp() })
                .graphicsLayer {
                    scaleX = zoom * (if (m.mirror) -1f else 1f); scaleY = zoom
                    translationX = pan.x; translationY = pan.y
                    rotationZ = m.extraRotation * 90f
                })
        }

        val guideColor = Color(m.guideColor).copy(alpha = m.guideOpacity)
        val compareMeasurer = androidx.compose.ui.text.rememberTextMeasurer()
        val compareBefore = t("Before"); val compareAfter = t("After") + " · LUT"
        val compareStyle = ScaiType.caption.copy(color = Color.White, shadow = androidx.compose.ui.graphics.Shadow(Color.Black, blurRadius = 4f))
        // The first picture after connecting/switching source fades in (one-shot; static afterwards).
        val hasPicture by remember { derivedStateOf { frameState.value?.image != null } }
        val pictureAlpha by animateFloatAsState(if (hasPicture) 1f else 0f, Motion.plain(), label = "lvIn")
        Canvas(Modifier.fillMaxSize().then(gestures)) {
            val frame = frameState.value // draw-phase read: a new frame only redraws this canvas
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
            drawGuides(GuideGeometry.compute(box, m, 14.dp.toPx()), guideColor, m.anamorphic > 1.01f, imageRect)
            if (m.focusIndicators && m.overlaysVisible && !stale) {
                frame?.focusFrames?.forEach { ff ->
                    val b = LiveViewGeometry.frameBoxToView(ff.left, ff.top, ff.right, ff.bottom, box, transform, viewW, viewH)
                    drawFocusFrame(Rect(b.left, b.top, b.right, b.bottom), ff)
                }
            }
            if (m.focusIndicators) afTarget?.let { (u, v) ->
                val (x, y) = LiveViewGeometry.frameToView(u, v, box, transform, viewW, viewH)
                drawAfMarker(Offset(x, y), focus)
            }
        }
    }
}

private fun DrawScope.drawBitmapInto(b: Bitmap, dst: Rect, alpha: Float = 1f) {
    drawImage(
        b.asImageBitmap(), srcOffset = IntOffset.Zero, srcSize = IntSize(b.width, b.height),
        dstOffset = IntOffset(dst.left.toInt(), dst.top.toInt()), dstSize = IntSize(dst.width.toInt(), dst.height.toInt()),
        alpha = alpha, filterQuality = androidx.compose.ui.graphics.FilterQuality.Low,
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
    androidx.lifecycle.compose.LifecycleStartEffect(id) { started = true; onStopOrDispose { started = false; vm.closeVideoDevice() } }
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

private fun DrawScope.drawGuides(g: Guides, line: Color, anamorphic: Boolean, frame: Rect) {
    val sw = 1.dp.toPx()
    val mask = Color.Black.copy(alpha = 0.55f)
    g.masks.forEach { drawRect(mask, Offset(it.left, it.top), Size(it.width, it.height)) }
    g.aspectEdges.forEach { it.draw(this, line, sw) }
    g.lines.forEach { it.draw(this, line, sw) }
    val dash = PathEffect.dashPathEffect(floatArrayOf(10f, 8f))
    g.safeAreas.forEach { (b, a) ->
        drawRect(Color.White.copy(alpha = a), Offset(b.left, b.top), Size(b.width, b.height), style = Stroke(sw, pathEffect = dash))
    }
    g.centerMark.forEach { it.draw(this, Color.White, 1.5.dp.toPx()) }
    if (anamorphic) drawRect(ScaiColors.Info.copy(alpha = 0.5f), frame.topLeft, frame.size, style = Stroke(1.5.dp.toPx()))
}

/** Camera-reported focus / face / tracking frame. */
private fun DrawScope.drawFocusFrame(r: Rect, f: FocusFrame) {
    val c = when {
        f.focused -> ScaiColors.Good
        f.kind == FocusFrameKind.FACE || f.kind == FocusFrameKind.TRACKING -> Color.White
        else -> Color.White.copy(alpha = 0.7f)
    }
    drawRect(c, r.topLeft, r.size, style = Stroke((if (f.main) 2f else 1f).dp.toPx()))
}

private fun DrawScope.drawAfMarker(p: Offset, focus: FocusState) {
    val c = when (focus) { FocusState.FOCUSED -> ScaiColors.Good; FocusState.FAILED -> ScaiColors.Rec; else -> Color.White }
    val s = 36.dp.toPx()
    val len = 10.dp.toPx(); val w = 2.dp.toPx()
    val l = p.x - s; val t = p.y - s; val rr = p.x + s; val b = p.y + s
    for ((a, d) in listOf(Offset(l, t) to Offset(1f, 1f), Offset(rr, t) to Offset(-1f, 1f), Offset(l, b) to Offset(1f, -1f), Offset(rr, b) to Offset(-1f, -1f))) {
        drawLine(c, a, Offset(a.x + len * d.x, a.y), w); drawLine(c, a, Offset(a.x, a.y + len * d.y), w)
    }
}

// ---------------------------------------------------------------------------------- capture

/** Record and shutter buttons, shown only for what the camera reports it can do. */
@Composable
private fun CaptureCluster(vm: AppViewModel, caps: Set<Capability>, @Suppress("UNUSED_PARAMETER") status: app.scai.core.camera.CameraStatus, capturing: Boolean, vertical: Boolean) {
    val canVideo = Capability.MOVIE_RECORD in caps
    val canPhoto = Capability.STILL_CAPTURE in caps
    val rec by vm.recording.collectAsState()
    val buttons: @Composable () -> Unit = {
        if (canVideo) ShutterButton(video = true, recording = rec.recording, busy = false, enabled = true,
            onTap = { vm.toggleRecording() }, onHold = {}, buttonSize = 56.dp)
        if (canPhoto) ShutterButton(video = false, recording = false, busy = capturing, enabled = true,
            onTap = { vm.capture(0) }, onHold = { down -> if (Capability.CONTINUOUS_SHOOTING in caps) vm.continuous(down) }, buttonSize = 64.dp)
    }
    if (vertical) Column(verticalArrangement = Arrangement.spacedBy(14.dp), horizontalAlignment = Alignment.CenterHorizontally) { buttons() }
    else Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) { buttons() }
}

// ---------------------------------------------------------------------------------- info bar

@Composable
private fun InfoBar(
    vm: AppViewModel, frameState: State<MonitorFrame?>, live: LiveViewStatus, status: app.scai.core.camera.CameraStatus, model: String?, kind: ConnectionKind?,
    source: MonitorSourceKind, uvcFps: Float, modifier: Modifier,
) {
    val rec by vm.recording.collectAsState()
    GlassSurface(modifier.heightIn(min = 44.dp), shape = RoundedCornerShape(22.dp), tone = GlassTone.Regular, elevation = 10.dp) {
        Row(Modifier.padding(horizontal = 12.dp, vertical = 8.dp).horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            RecTally(rec)
            val icon = when { source == MonitorSourceKind.VIDEO_DEVICE || kind?.isUsb == true -> Icons.Rounded.Usb; kind?.isWifi == true -> Icons.Rounded.Wifi; else -> Icons.Rounded.Link }
            Icon(icon, null, Modifier.size(16.dp), tint = ScaiColors.TextSecondary)
            Text(if (source == MonitorSourceKind.VIDEO_DEVICE) t("Video device") else model ?: t("No camera"), style = ScaiType.caption, color = ScaiColors.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (source == MonitorSourceKind.VIDEO_DEVICE) {
                if (uvcFps > 0) Text("${"%.0f".format(uvcFps)} fps", style = ScaiType.mono, color = ScaiColors.TextSecondary)
            } else if (live.frameWidth > 0) {
                val color = when (live.phase) { LiveViewPhase.LIVE -> ScaiColors.TextSecondary; else -> ScaiColors.Warn }
                // Phones: frame rate only, so battery and card stay visible; resolution is in Diagnostics.
                val wide = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.width.toDp() } >= 600.dp
                Text((if (wide) "${live.frameWidth}×${live.frameHeight} · " else "") + "${"%.0f".format(live.fps)} fps", style = ScaiType.mono, color = color)
            }
            status.batteryPercent?.let {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.BatteryFull, null, Modifier.size(16.dp), tint = if (it < 15) ScaiColors.Rec else ScaiColors.TextSecondary)
                    Text("$it%", style = ScaiType.mono, color = ScaiColors.TextSecondary)
                }
            }
            if (status.remainingShots != null || status.remainingRecordSeconds != null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Rounded.SdCard, null, Modifier.size(15.dp), tint = ScaiColors.TextSecondary)
                    Text(listOfNotNull(status.remainingShots?.toString(), status.remainingRecordSeconds?.let { "${it / 60}m" }).joinToString(" · "), style = ScaiType.mono, color = ScaiColors.TextSecondary)
                }
            }
            if (vm.settings.collectAsState().value.monitor.exposureMeter) EvReadout(frameState)
            status.temperatureLabel?.let { Text(it, style = ScaiType.mono, color = ScaiColors.Warn) }
        }
    }
}

// ---------------------------------------------------------------------------------- scopes

@Composable
private fun EvReadout(frameState: State<MonitorFrame?>) {
    // Recompose only when the shown value (0.1 EV steps) changes, not on every frame.
    val ev by remember { derivedStateOf { frameState.value?.scopes?.evOffset?.let { kotlin.math.round(it * 10) / 10 } } }
    val e = ev ?: return
    Text("%+.1f EV".format(e), style = ScaiType.mono, color = if (kotlin.math.abs(e) < 0.7) ScaiColors.Good else ScaiColors.Warn)
}

@Composable
private fun ScopesDock(frameState: State<MonitorFrame?>, m: MonitorSettings, vm: AppViewModel) {
    val audio by vm.graph.audio.levels.collectAsState()
    val any = m.histogram || m.waveform || m.vectorscope || m.exposureMeter || m.audioMeters
    if (!any) return
    // Recompose when a new scope analysis arrives, not on every frame (frames reuse the newest scopes).
    val scopesState = remember { derivedStateOf { frameState.value?.scopes } }
    val scopes = scopesState.value
    val end = m.scopePosition == ScopePosition.BottomEnd || m.scopePosition == ScopePosition.TopEnd
    val k = m.scopeSize.factor
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).graphicsLayer { alpha = m.scopeOpacity },
        horizontalArrangement = Arrangement.spacedBy(8.dp, if (end) Alignment.End else Alignment.Start),
        verticalAlignment = if (m.scopePosition == ScopePosition.TopStart || m.scopePosition == ScopePosition.TopEnd) Alignment.Top else Alignment.Bottom) {
        if (m.histogram && scopes?.hasLumaHistogram == true) ScopePanel(t("Histogram"), scale = k) { Histogram(scopes, rgb = false) }
        if (m.rgbHistogram && scopes?.hasRgbHistogram == true) ScopePanel(t(histogramTitle(m.histogramChannels)), scale = k) { Histogram(scopes, rgb = true, channels = m.histogramChannels) }
        if (m.falseColor) ScopePanel(t("False Color"), width = 150) { FalseColorLegend(app.scai.core.analysis.ExposureTool.curveFor(m.scopesSource, m.profile)) }
        if (m.waveform && scopes?.waveform != null) ScopePanel(t(waveformTitle(m.scopeMode)), scale = k) { Waveform(scopes, m.waveformScale) }
        if (m.vectorscope && scopes?.vectorscope != null) ScopePanel(t("Vectorscope") + if (m.vectorscopeZoom == 2) " 2×" else "", square = true, scale = k) { Vectorscope(scopes, m.vectorscopeZoom) }
        if (m.hueSatPanel && scopes?.hueHist != null) ScopePanel(t("Hue / saturation"), scale = k) { HueSaturation(scopes) }
        if (m.exposureMeter && scopes != null) ScopePanel(t("Exposure"), width = 120) { ExposureMeter(scopes) }
        if (m.audioMeters) ScopePanel(t("Audio"), width = 90) {
            if (audio.available) AudioMeter(audio) else Text(t(audio.message ?: "No USB audio input"), style = ScaiType.caption, color = ScaiColors.TextSecondary, modifier = Modifier.padding(6.dp))
        }
    }
}

@Composable
private fun ScopePanel(title: String, square: Boolean = false, width: Int = 200, scale: Float = 1f, content: @Composable () -> Unit) {
    GlassSurface(Modifier.width(((if (square) 150 else width) * scale).dp), shape = RoundedCornerShape(18.dp), tone = GlassTone.Thick, elevation = 8.dp) {
        Column(Modifier.padding(8.dp)) {
            Text(title.uppercase(), style = ScaiType.label, color = ScaiColors.TextTertiary)
            Spacer(Modifier.height(4.dp))
            Box(Modifier.fillMaxWidth().height(((if (square) 134 else 96) * scale).dp)) { content() }
        }
    }
}

@Composable
internal fun Histogram(s: ScopeData, rgb: Boolean, channels: HistogramChannels = HistogramChannels.RGB) {
    Canvas(Modifier.fillMaxSize()) {
        // Height = sqrt(count / max) so small populations stay visible. RGB channels share one scale
        // and add up (Plus blend): where R, G and B coincide the curve is white, as on a reference scope.
        fun curve(h: IntArray, c: Color, max: Float, blend: BlendMode = BlendMode.SrcOver) {
            val path = Path().apply {
                moveTo(0f, size.height)
                for (i in 0 until 256) lineTo(i / 255f * size.width, size.height - (kotlin.math.sqrt(h[i] / max)) * size.height)
                lineTo(size.width, size.height); close()
            }
            drawPath(path, c, blendMode = blend)
        }
        fun peak(vararg hs: IntArray) = hs.maxOf { it.max() }.coerceAtLeast(1).toFloat()
        if (rgb) when (channels) {
            HistogramChannels.RGB -> {
                val m = peak(s.rHist, s.gHist, s.bHist)
                curve(s.rHist, Color(0xFFD03030), m, BlendMode.Plus); curve(s.gHist, Color(0xFF30D030), m, BlendMode.Plus); curve(s.bHist, Color(0xFF3030D0), m, BlendMode.Plus)
            }
            // One channel on its own scale (its own peak), so a weak channel is still readable.
            HistogramChannels.RED -> curve(s.rHist, Color(0xFFE04848), peak(s.rHist))
            HistogramChannels.GREEN -> curve(s.gHist, Color(0xFF48D060), peak(s.gHist))
            HistogramChannels.BLUE -> curve(s.bHist, Color(0xFF5A8CFF), peak(s.bHist))
        } else curve(s.lumaHist, Color.White.copy(alpha = 0.8f), peak(s.lumaHist))
        for (f in listOf(0.25f, 0.5f, 0.75f)) drawLine(Color.White.copy(alpha = 0.12f), Offset(size.width * f, 0f), Offset(size.width * f, size.height), 1f)
        if (s.clippedPercent > 0.5) drawRect(ScaiColors.Rec, Offset(size.width - 3.dp.toPx(), 0f), Size(3.dp.toPx(), size.height))
        if (s.crushedPercent > 0.5) drawRect(ScaiColors.Info, Offset.Zero, Size(3.dp.toPx(), size.height))
    }
}

@Composable
internal fun Waveform(s: ScopeData, scale: WaveformScale = WaveformScale.PERCENT) {
    val img = rememberScopeBitmap(s.waveform, s.waveW, 256, s.sequence)
    val measurer = androidx.compose.ui.text.rememberTextMeasurer()
    val labelStyle = ScaiType.caption.copy(color = Color.White.copy(alpha = 0.45f), fontSize = androidx.compose.ui.unit.TextUnit(8f, androidx.compose.ui.unit.TextUnitType.Sp))
    Canvas(Modifier.fillMaxSize()) {
        // Graticule: the same five levels labelled in percent of full scale or in 8-bit codes (WaveformGraticule).
        for ((fraction, label) in WaveformGraticule.lines(scale)) {
            val y = size.height * (1f - fraction)
            drawLine(Color.White.copy(alpha = if (fraction == 0f || fraction == 1f) 0.3f else 0.12f), Offset(0f, y), Offset(size.width, y), 1f)
            // Label just above its line, kept inside the panel (the 0 line's label sits above the bottom edge).
            val layout = measurer.measure(label, labelStyle)
            val th = layout.size.height.toFloat()
            drawText(layout, topLeft = Offset(2f, (y - th).coerceIn(0f, (size.height - th).coerceAtLeast(0f))))
        }
        img?.let { drawImage(it, dstSize = IntSize(size.width.toInt(), size.height.toInt())) }
    }
}

/** Hue (10° bins, coloured by hue) and saturation (5 % bins of the vectorscope radius) distributions. */
@Composable
internal fun HueSaturation(s: ScopeData) {
    val hue = s.hueHist ?: return; val sat = s.satHist ?: return
    Canvas(Modifier.fillMaxSize()) {
        val half = size.height / 2 - 4f
        val hMax = hue.max().coerceAtLeast(1).toFloat(); val sMax = sat.max().coerceAtLeast(1).toFloat()
        val bw = size.width / hue.size
        hue.forEachIndexed { i, n ->
            // Colour of the hue at this vectorscope angle (centre of the bin), shown at mid brightness.
            val a = Math.toRadians(i * 10.0 + 5.0)
            val cb = (kotlin.math.cos(a) * 0.35).toFloat(); val cr = (kotlin.math.sin(a) * 0.35).toFloat()
            val c = Color((0.6f + 1.5748f * cr).coerceIn(0f, 1f), (0.6f - 0.1873f * cb - 0.4681f * cr).coerceIn(0f, 1f), (0.6f + 1.8556f * cb).coerceIn(0f, 1f))
            val hgt = kotlin.math.sqrt(n / hMax) * half
            drawRect(c, Offset(i * bw, half - hgt), Size(bw - 1f, hgt))
        }
        val sw = size.width / sat.size
        sat.forEachIndexed { i, n ->
            val hgt = kotlin.math.sqrt(n / sMax) * half
            drawRect(Color.White.copy(alpha = 0.7f), Offset(i * sw, size.height - hgt), Size(sw - 1f, hgt))
        }
        drawLine(Color.White.copy(alpha = 0.15f), Offset(0f, half + 4f), Offset(size.width, half + 4f), 1f)
    }
}

private fun waveformTitle(m: ScopeMode) = when (m) {
    ScopeMode.LUMA -> "Waveform"; ScopeMode.RGB_OVERLAY -> "RGB Waveform"; ScopeMode.RGB_PARADE -> "RGB Parade"
    ScopeMode.RED -> "Red waveform"; ScopeMode.GREEN -> "Green waveform"; ScopeMode.BLUE -> "Blue waveform"
}

private fun waveformModeLabel(m: ScopeMode) = when (m) {
    ScopeMode.LUMA -> "Luma"; ScopeMode.RGB_OVERLAY -> "RGB"; ScopeMode.RGB_PARADE -> "RGB Parade"
    ScopeMode.RED -> "Red"; ScopeMode.GREEN -> "Green"; ScopeMode.BLUE -> "Blue"
}

@Composable
internal fun Vectorscope(s: ScopeData, zoom: Int = 1) {
    val img = rememberScopeBitmap(s.vectorscope, 256, 256, s.sequence)
    val targets = remember { FrameAnalyzer.vectorTargets() }
    Canvas(Modifier.fillMaxSize()) {
        val side = minOf(size.width, size.height)
        val o = Offset((size.width - side) / 2, (size.height - side) / 2)
        drawCircle(Color.White.copy(alpha = 0.18f), side / 2, o + Offset(side / 2, side / 2), style = Stroke(1f))
        drawLine(Color.White.copy(alpha = 0.1f), o + Offset(side / 2, 0f), o + Offset(side / 2, side), 1f)
        drawLine(Color.White.copy(alpha = 0.1f), o + Offset(0f, side / 2), o + Offset(side, side / 2), 1f)
        // Skin-tone line through a typical skin colour.
        val (sr, sg, sb) = Triple(224, 172, 138)
        val cb = (-29 * sr - 99 * sg + 128 * sb) shr 8; val cr = (128 * sr - 116 * sg - 12 * sb) shr 8
        val dir = Offset(cb.toFloat(), -cr.toFloat()).let { it / it.getDistance() }
        drawLine(Color(0x66FFC9A8), o + Offset(side / 2, side / 2), o + Offset(side / 2, side / 2) + dir * (side / 2), 1f)
        img?.let { drawImage(it, dstOffset = IntOffset(o.x.toInt(), o.y.toInt()), dstSize = IntSize(side.toInt(), side.toInt())) }
        // Targets move outwards with the zoom (same scale as the trace); ones beyond the edge are not drawn.
        for ((_, x, y) in targets) {
            val zx = 128f + (x - 128f) * zoom; val zy = 128f + (y - 128f) * zoom
            if (zx !in 0f..255f || zy !in 0f..255f) continue
            val p = o + Offset(zx / 255f * side, zy / 255f * side)
            drawRect(Color.White.copy(alpha = 0.55f), p - Offset(4f, 4f), Size(8f, 8f), style = Stroke(1f))
        }
    }
}

/** Reuses one Bitmap per scope (pixels replaced each frame) instead of allocating a new one per frame. */
@Composable
private fun rememberScopeBitmap(pixels: IntArray?, w: Int, h: Int, seq: Long): ImageBitmap? {
    val holder = remember { arrayOfNulls<Bitmap>(1) }
    return remember(seq, pixels, w, h) {
        if (pixels == null || pixels.size < w * h) return@remember null
        val b = holder[0]?.takeIf { it.width == w && it.height == h } ?: Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888).also { holder[0] = it }
        b.setPixels(pixels, 0, w, 0, 0, w, h)
        b.asImageBitmap()
    }
}

private fun histogramTitle(c: HistogramChannels) = when (c) {
    HistogramChannels.RGB -> "RGB Histogram"; HistogramChannels.RED -> "Red channel"
    HistogramChannels.GREEN -> "Green channel"; HistogramChannels.BLUE -> "Blue channel"
}

@Composable
internal fun FalseColorLegend(curve: app.scai.settings.InputProfile = app.scai.settings.InputProfile.Rec709) {
    Column(Modifier.fillMaxSize().padding(6.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        app.scai.core.analysis.FalseColorTool.bandsFor(curve).asReversed().forEach { b ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(10.dp).background(Color(b.color)))
                Spacer(Modifier.width(6.dp))
                Text("${b.fromPercent}–${b.toPercent}% ${t(b.label)}", style = ScaiType.caption, color = ScaiColors.TextSecondary, maxLines = 1)
            }
        }
    }
}

@Composable
internal fun ExposureMeter(s: ScopeData) {
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.SpaceBetween) {
        Text("%+.1f".format(s.evOffset), style = ScaiType.display, color = if (kotlin.math.abs(s.evOffset) < 0.7) ScaiColors.Good else ScaiColors.Warn)
        Text(t("vs 18%% grey (%s, average of linear light)", s.exposureCurve), style = ScaiType.caption, color = ScaiColors.TextTertiary)
        Text("${t("Avg")} ${(s.meanLuma / 2.55).toInt()} IRE", style = ScaiType.mono, color = ScaiColors.TextSecondary)
        Text("${t("Clip")} %.1f%% · ${t("Crush")} %.1f%%".format(s.clippedPercent, s.crushedPercent), style = ScaiType.caption, color = ScaiColors.TextSecondary)
    }
}

@Composable
private fun AudioMeter(a: app.scai.core.uvc.AudioLevels) {
    // Why the meters are empty (no USB audio, no permission, device busy) is shown, never hidden.
    a.message?.let { msg ->
        if (!a.available) { Text(t(msg), style = ScaiType.caption, color = ScaiColors.Warn); return }
    }
    Canvas(Modifier.fillMaxSize()) {
        val bw = size.width / 2 - 6.dp.toPx()
        for (c in 0..1) {
            val x = c * (bw + 12.dp.toPx())
            drawRect(Color.White.copy(alpha = 0.08f), Offset(x, 0f), Size(bw, size.height))
            fun y(db: Float) = size.height * (1f - ((db + 60f) / 60f).coerceIn(0f, 1f))
            val top = y(a.peakDb[c])
            drawRect(androidx.compose.ui.graphics.Brush.verticalGradient(listOf(ScaiColors.Rec, ScaiColors.Accent, ScaiColors.Good), 0f, size.height),
                Offset(x, top), Size(bw, size.height - top))
            drawLine(Color.White, Offset(x, y(a.holdDb[c])), Offset(x + bw, y(a.holdDb[c])), 2f)
        }
        for (db in listOf(-6f, -12f, -20f, -40f)) {
            val yy = size.height * (1f - (db + 60f) / 60f)
            drawLine(Color.White.copy(alpha = 0.2f), Offset(0f, yy), Offset(size.width, yy), 1f)
        }
    }
}

// ---------------------------------------------------------------------------------- tools panel

@Composable
private fun ToolsPanel(vm: AppViewModel, m: MonitorSettings, frameState: State<MonitorFrame?>, onClose: () -> Unit) {
    val s = vm.graph.settings
    val luts by vm.graph.luts.luts.collectAsState()
    var picker by remember { mutableStateOf<String?>(null) }
    val lutLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let { vm.importLut(it) } }
    val context = LocalContext.current
    val micPerm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted -> if (granted) vm.graph.monitoring.retryAudio() }
    GlassSurface(Modifier.widthIn(max = 460.dp).fillMaxWidth().animateContentSize(Motion.plain()), shape = RoundedCornerShape(26.dp), tone = GlassTone.Thick) {
        Column(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()).padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(t("Monitoring tools"), style = ScaiType.title, color = ScaiColors.TextPrimary, modifier = Modifier.weight(1f))
                GlassIconButton(Icons.Rounded.Close, t("Close"), onClose, size = 34.dp)
            }
            Spacer(Modifier.height(10.dp))
            Text(t("Exposure & focus").uppercase(), style = ScaiType.label, color = ScaiColors.TextTertiary)
            Spacer(Modifier.height(6.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                GlassChip(t("Focus Peaking"), m.peaking, { s.updateMonitor { it.withTool(4, !it.peaking) } })
                GlassChip(t("Zebra"), m.zebra, { s.updateMonitor { it.withTool(1, !it.zebra) } })
                GlassChip(t("False Color"), m.falseColor, { s.updateMonitor { it.withTool(2, !it.falseColor) } })
                GlassChip(t("Exposure meter"), m.exposureMeter, { s.updateMonitor { it.copy(exposureMeter = !it.exposureMeter) } })
                GlassChip(t("Highlight & shadow warning"), m.clipWarning, { s.updateMonitor { it.copy(clipWarning = !it.clipWarning) } })
            }
            if (m.clipWarning) {
                SliderRow(t("Highlight warning"), m.highlightWarnLevel.toFloat(), 80f..100f, "≥ ${m.highlightWarnLevel}%", { v -> s.updateMonitor { it.copy(highlightWarnLevel = v.roundToInt()) } })
                SliderRow(t("Shadow warning"), m.shadowWarnLevel.toFloat(), 0f..20f, if (m.shadowWarnLevel == 0) t("Off") else "≤ ${m.shadowWarnLevel}%", { v -> s.updateMonitor { it.copy(shadowWarnLevel = v.roundToInt()) } })
                Text(t("Solid red: at or above the highlight level. Solid blue: at or below the shadow level. Levels are percent of the live view's 8-bit luma, not of the camera's recorded signal."),
                    style = ScaiType.caption, color = ScaiColors.TextTertiary, modifier = Modifier.padding(start = 16.dp, bottom = 6.dp))
            }
            if (m.zebra) SliderRow(t("Zebra level"), m.zebraLevel.toFloat(), 70f..105f, "${m.zebraLevel}%", { v -> s.updateMonitor { it.copy(zebraLevel = v.toInt()) } })
            if (m.zebra) SliderRow(t("Low zebra (shadows)"), m.zebraLowLevel.toFloat(), 0f..20f, if (m.zebraLowLevel == 0) t("Off") else "${m.zebraLowLevel}%", { v -> s.updateMonitor { it.copy(zebraLowLevel = v.toInt()) } })
            if (m.peaking) {
                GlassChip(t("Peaking noise filter"), m.peakingNoiseFilter, { s.updateMonitor { it.copy(peakingNoiseFilter = !it.peakingNoiseFilter) } }, modifier = Modifier.padding(start = 16.dp, top = 4.dp))
                SliderRow(t("Peaking sensitivity"), m.peakingSensitivity, 0f..1f, "${(m.peakingSensitivity * 100).toInt()}%", { v -> s.updateMonitor { it.copy(peakingSensitivity = v) } })
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.padding(start = 16.dp, bottom = 6.dp)) {
                    listOf(0xFFFF2D55, 0xFFFFD60A, 0xFF64D2FF, 0xFF30D158, 0xFFFFFFFF).forEach { c ->
                        Box(Modifier.size(26.dp).clip(CircleShape).background(Color(c)).clickable { s.updateMonitor { it.copy(peakingColor = c.toInt()) } }
                            .then(if (m.peakingColor == c.toInt()) Modifier.padding(3.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.4f)) else Modifier))
                    }
                }
            }
            if (m.falseColor) SliderRow(t("False colour opacity"), m.falseColorOpacity, 0.2f..1f, "${(m.falseColorOpacity * 100).toInt()}%", { v -> s.updateMonitor { it.copy(falseColorOpacity = v) } })
            Spacer(Modifier.height(8.dp))
            Text(t("Scopes").uppercase(), style = ScaiType.label, color = ScaiColors.TextTertiary)
            Spacer(Modifier.height(6.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                GlassChip(t("Histogram"), m.histogram, { s.updateMonitor { it.withScope(1, !it.histogram) } })
                GlassChip(t("RGB Histogram"), m.rgbHistogram, { s.updateMonitor { it.copy(rgbHistogram = !it.rgbHistogram) } })
                if (m.rgbHistogram) GlassChip(t("Channels") + ": " + t(when (m.histogramChannels) { HistogramChannels.RGB -> "RGB"; HistogramChannels.RED -> "Red"; HistogramChannels.GREEN -> "Green"; HistogramChannels.BLUE -> "Blue" }), true,
                    { s.updateMonitor { it.copy(histogramChannels = HistogramChannels.entries[(it.histogramChannels.ordinal + 1) % HistogramChannels.entries.size]) } })
                GlassChip(t("Waveform"), m.waveform, { s.updateMonitor { it.withScope(2, !it.waveform) } })
                GlassChip(t("Vectorscope"), m.vectorscope, { s.updateMonitor { it.withScope(4, !it.vectorscope) } })
                GlassChip(t("Audio meters"), m.audioMeters, {
                    // The camera's USB audio is a recording input: Android requires the microphone permission.
                    if (!m.audioMeters && ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED)
                        micPerm.launch(Manifest.permission.RECORD_AUDIO)
                    s.updateMonitor { it.copy(audioMeters = !it.audioMeters) }
                })
                GlassChip(t("Scopes measure") + ": " + t(if (m.scopesSource == ScopesSource.Display) "displayed image" else "camera signal"),
                    m.scopesSource == ScopesSource.Signal,
                    { s.updateMonitor { it.copy(scopesSource = if (it.scopesSource == ScopesSource.Display) ScopesSource.Signal else ScopesSource.Display) } })
                GlassChip(t("Waveform") + ": " + t(waveformModeLabel(m.scopeMode)), true,
                    { s.updateMonitor { it.copy(scopeMode = ScopeMode.entries[(it.scopeMode.ordinal + 1) % ScopeMode.entries.size]) } })
                GlassChip(t("Waveform scale") + ": " + t(if (m.waveformScale == WaveformScale.PERCENT) "percent" else "8-bit codes"), true,
                    { s.updateMonitor { it.copy(waveformScale = if (it.waveformScale == WaveformScale.PERCENT) WaveformScale.CODE8 else WaveformScale.PERCENT) } })
                GlassChip(t("Vectorscope zoom") + ": " + "${m.vectorscopeZoom}×", m.vectorscopeZoom == 2, { s.updateMonitor { it.copy(vectorscopeZoom = if (it.vectorscopeZoom == 2) 1 else 2) } })
                GlassChip(t("Hue / saturation"), m.hueSatPanel, { s.updateMonitor { it.copy(hueSatPanel = !it.hueSatPanel) } })
                GlassChip(t("Scope position") + ": " + t(when (m.scopePosition) { ScopePosition.BottomStart -> "bottom left"; ScopePosition.BottomEnd -> "bottom right"; ScopePosition.TopStart -> "top left"; ScopePosition.TopEnd -> "top right" }), true,
                    { s.updateMonitor { it.copy(scopePosition = ScopePosition.entries[(it.scopePosition.ordinal + 1) % ScopePosition.entries.size]) } })
                GlassChip(t("Scope size") + ": " + t(when (m.scopeSize) { ScopeSize.Small -> "small"; ScopeSize.Medium -> "medium"; ScopeSize.Large -> "large" }), true,
                    { s.updateMonitor { it.copy(scopeSize = ScopeSize.entries[(it.scopeSize.ordinal + 1) % ScopeSize.entries.size]) } })
            }
            SliderRow(t("Scope opacity"), m.scopeOpacity, 0.3f..1f, "${(m.scopeOpacity * 100).roundToInt()}%", { v -> s.updateMonitor { it.copy(scopeOpacity = v) } })
            if (m.vectorscope || m.hueSatPanel) Text(t("Vectorscope: BT.709 Cb/Cr of the live view's 8-bit R'G'B'. Targets are the colour bars at 75 %. Hue is the angle on the scope (0° = 3 o'clock, counter-clockwise); saturation is the distance from the centre (100 % = scope edge)."),
                style = ScaiType.caption, color = ScaiColors.TextTertiary, modifier = Modifier.padding(start = 16.dp, bottom = 6.dp))
            Spacer(Modifier.height(10.dp))
            Text(t("Guides").uppercase(), style = ScaiType.label, color = ScaiColors.TextTertiary)
            Spacer(Modifier.height(6.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                GlassChip(t("Overlays"), m.overlaysVisible, { s.updateMonitor { it.copy(overlaysVisible = !it.overlaysVisible) } })
                GlassChip(t("Grid") + ": " + t(if (m.grid) gridLabel(m.gridType) else "Off"), m.grid, { picker = "grid" }, icon = Icons.Rounded.GridOn)
                GlassChip(t("Diagonals"), m.diagonals, { s.updateMonitor { it.copy(diagonals = !it.diagonals) } })
                GlassChip(t("Center mark"), m.centerMark, { s.updateMonitor { it.copy(centerMark = !it.centerMark) } })
                GlassChip(t("Safe areas"), m.safeAreas, { s.updateMonitor { it.copy(safeAreas = !it.safeAreas) } })
                if (m.safeAreas) GlassChip(t(if (m.safeAreaPreset == SafeAreaPreset.Classic) "Action 90 % · Title 80 %" else "Action 93 % · Title 90 %"), true,
                    { s.updateMonitor { it.copy(safeAreaPreset = if (it.safeAreaPreset == SafeAreaPreset.Classic) SafeAreaPreset.Modern else SafeAreaPreset.Classic) } })
                GlassChip(t("Focus indicators"), m.focusIndicators, { s.updateMonitor { it.copy(focusIndicators = !it.focusIndicators) } })
                GlassChip(t("Layout") + ": " + t(if (m.previewLayout == PreviewLayout.Fit) "Fit" else "Fill"), m.previewLayout == PreviewLayout.Fill,
                    { s.updateMonitor { it.copy(previewLayout = if (it.previewLayout == PreviewLayout.Fit) PreviewLayout.Fill else PreviewLayout.Fit) } })
                GlassChip(t("Aspect") + ": " + (if (m.aspect == AspectGuide.Custom) "%.2f:1".format(Locale.US, m.customAspect) else t(m.aspect.label)), m.aspect != AspectGuide.None, { picker = "aspect" }, icon = Icons.Rounded.AspectRatio)
                GlassChip(t("Anamorphic") + ": " + if (m.anamorphic > 1.01f) "%.2f×".format(m.anamorphic) else t("Off"), m.anamorphic > 1.01f, { picker = "anamorphic" })
                GlassChip(t("Mirror"), m.mirror, { s.updateMonitor { it.copy(mirror = !it.mirror) } })
                GlassChip(t("Rotate 90°"), m.extraRotation != 0, { s.updateMonitor { it.copy(extraRotation = (it.extraRotation + 1) % 4) } })
                GlassChip(t("Info bar"), m.showInfoBar, { s.updateMonitor { it.copy(showInfoBar = !it.showInfoBar) } })
            }
            if (m.grid && m.gridType == GridType.Custom) {
                SliderRow(t("Grid columns"), m.gridCols.toFloat(), 2f..12f, "${m.gridCols}", { v -> s.updateMonitor { it.copy(gridCols = v.roundToInt()) } })
                SliderRow(t("Grid rows"), m.gridRows.toFloat(), 2f..12f, "${m.gridRows}", { v -> s.updateMonitor { it.copy(gridRows = v.roundToInt()) } })
            }
            if (m.grid && m.gridType == GridType.Square)
                SliderRow(t("Square grid rows"), m.gridRows.toFloat(), 2f..12f, "${m.gridRows}", { v -> s.updateMonitor { it.copy(gridRows = v.roundToInt()) } })
            if (m.aspect == AspectGuide.Custom)
                SliderRow(t("Custom frame (width : height)"), m.customAspect, MonitorSettings.MIN_CUSTOM_ASPECT..MonitorSettings.MAX_CUSTOM_ASPECT, "%.2f:1".format(Locale.US, m.customAspect),
                    { v -> s.updateMonitor { it.copy(customAspect = (v * 100).roundToInt() / 100f) } })
            SliderRow(t("Guide opacity"), m.guideOpacity, 0.15f..1f, "${(m.guideOpacity * 100).roundToInt()}%", { v -> s.updateMonitor { it.copy(guideOpacity = v) } })
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(start = 16.dp, bottom = 6.dp)) {
                Text(t("Guide colour"), style = ScaiType.caption, color = ScaiColors.TextSecondary)
                listOf(0xFFFFFFFF, 0xFFFFD60A, 0xFF64D2FF, 0xFF30D158, 0xFFFF2D55).forEach { c ->
                    Box(Modifier.size(26.dp).clip(CircleShape).background(Color(c)).clickable { s.updateMonitor { it.copy(guideColor = c.toInt()) } }
                        .then(if (m.guideColor == c.toInt()) Modifier.padding(3.dp).clip(CircleShape).background(Color.Black.copy(alpha = 0.4f)) else Modifier))
                }
            }
            SliderRow(t("Display sharpening"), m.sharpen, 0f..1f, if (m.sharpen <= 0f) t("Off") else "${(m.sharpen * 100).roundToInt()}%",
                { v -> s.updateMonitor { it.copy(sharpen = if (v < 0.05f) 0f else v) } })
            if (m.sharpen > 0f) Text(t("Sharpening changes only the picture on this screen. Tools and recorded files are not affected. It also makes live view compression noise more visible."),
                style = ScaiType.caption, color = ScaiColors.TextTertiary, modifier = Modifier.padding(start = 16.dp, bottom = 6.dp))
            Spacer(Modifier.height(10.dp))
            Text(t("Colour").uppercase(), style = ScaiType.label, color = ScaiColors.TextTertiary)
            Spacer(Modifier.height(6.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                GlassChip(t("Input") + ": " + when (m.profile) { InputProfile.Rec709 -> "Rec.709"; InputProfile.SLog3 -> "S-Log3"; InputProfile.Hlg -> "HLG" }, m.profile != InputProfile.Rec709, { picker = "profile" })
                GlassChip(t("LUT") + ": " + (luts.firstOrNull { it.fileName == m.lutFile }?.title ?: t("None")), m.lutFile != null && m.lutEnabled, { picker = "lut" })
                GlassChip(t("Import LUT"), false, { lutLauncher.launch(arrayOf("*/*")) })
                if (luts.isNotEmpty()) GlassChip(t("LUT library"), false, { picker = "manage" })
                if (luts.size > 1) {
                    GlassChip(t("Previous LUT"), false, { vm.stepLut(false) })
                    GlassChip(t("Next LUT"), false, { vm.stepLut(true) })
                }
                if (m.lutFile != null) GlassChip(t("LUT preview"), m.lutEnabled, { s.updateMonitor { it.copy(lutEnabled = !it.lutEnabled) } })
                if (m.lutFile != null && m.lutEnabled) GlassChip(t("Before / after"), m.lutCompare, { s.updateMonitor { it.copy(lutCompare = !it.lutCompare) } })
                GlassChip(t("Reset view"), false, { vm.resetMonitorView() })
            }
            if (m.lutFile != null && m.lutEnabled && m.profile != InputProfile.Rec709)
                Text(t("The LUT replaces SCAI's S-Log3/HLG to Rec.709 conversion; the two are never applied together."),
                    style = ScaiType.caption, color = ScaiColors.TextTertiary, modifier = Modifier.padding(top = 6.dp))
            if (m.lutFile != null) SliderRow(t("LUT intensity"), m.lutIntensity, 0f..1f, "${(m.lutIntensity * 100).toInt()}%", { v -> s.updateMonitor { it.copy(lutIntensity = v) } })
            if (m.profile != InputProfile.Rec709 && m.lutFile == null)
                Text(t("For S-Log3/HLG, SCAI converts only the tone curve to Rec.709, not the colour gamut. Use a LUT for accurate colour conversion."), style = ScaiType.caption, color = ScaiColors.TextTertiary, modifier = Modifier.padding(top = 6.dp))
            Spacer(Modifier.height(8.dp))
            Text(t("Scopes and overlays are computed from the actual live view pixels at the processing resolution (Settings → Monitoring). Remote live view is a compressed 8-bit preview, so treat readings as a guide; USB Streaming/HDMI gives the most accurate signal."),
                style = ScaiType.caption, color = ScaiColors.TextTertiary)
        }
    }
    when (picker) {
        "grid" -> OptionPicker(t("Grid"), listOf("Off" to t("Off")) + listOf(GridType.Thirds, GridType.Quarters, GridType.Crosshair, GridType.Square, GridType.Custom).map { it.name to t(gridLabel(it)) },
            if (m.grid) m.gridType.name else "Off",
            { k -> s.updateMonitor { if (k == "Off") it.copy(grid = false) else it.copy(grid = true, gridType = GridType.valueOf(k)) }; picker = null }, { picker = null })
        "aspect" -> OptionPicker(t("Aspect guide"), AspectGuide.entries.map { it.name to t(it.label) }, m.aspect.name,
            { k -> s.updateMonitor { it.copy(aspect = AspectGuide.valueOf(k)) }; picker = null }, { picker = null })
        "anamorphic" -> OptionPicker(t("Anamorphic desqueeze"), listOf("1.0" to t("Off"), "1.33" to "1.33×", "1.5" to "1.5×", "1.6" to "1.6×", "1.8" to "1.8×", "2.0" to "2.0×"),
            "%.2f".format(Locale.US, m.anamorphic).trimEnd('0').trimEnd('.').let { if (it == "1") "1.0" else it },
            { k -> s.updateMonitor { it.copy(anamorphic = k.toFloat()) }; picker = null }, { picker = null })
        "profile" -> OptionPicker(t("Input profile"), listOf("Rec709" to "Rec.709", "SLog3" to "S-Log3 → Rec.709", "Hlg" to "HLG → Rec.709"), m.profile.name,
            { k -> s.updateMonitor { it.copy(profile = InputProfile.valueOf(k)) }; picker = null }, { picker = null })
        "manage" -> LutLibrary(vm, luts, m.lutFile, frameState, onDismiss = { picker = null })
        "lut" -> OptionPicker(t("LUT"), listOf("" to t("None")) + luts.map { it.fileName to "${it.title} · ${it.kind} ${it.size}" }, m.lutFile ?: "",
            { k -> s.updateMonitor { it.copy(lutFile = k.ifEmpty { null }, lutEnabled = true) }; picker = null }, { picker = null })
    }
}

private fun gridLabel(g: GridType) = when (g) {
    GridType.Thirds, GridType.Off -> "Rule of thirds"
    GridType.Quarters -> "Quarters"
    GridType.Crosshair -> "Crosshair"
    GridType.Square -> "Square"
    GridType.Custom -> "Custom"
}

// ---------------------------------------------------------------------------------- source / empty

@Composable
private fun SourcePicker(vm: AppViewModel, onDismiss: () -> Unit) {
    val sources by vm.graph.videoSource.sources.collectAsState()
    val currentSource by vm.monitorSource.collectAsState()
    val appSettings by vm.settings.collectAsState()
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var pendingId by remember { mutableStateOf<String?>(null) }
    val camPerm = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        if (ok) pendingId?.let { vm.graph.settings.setVideoSource(it); vm.setMonitorSource(MonitorSourceKind.VIDEO_DEVICE) }
        else vm.toast("SCAI needs camera access to receive video from an external video device. Video is processed only on this phone.")
        onDismiss()
    }
    val options = buildList {
        add("camera" to t("Camera live view (USB / Wi-Fi remote)"))
        sources.forEach { add(it.id to t(it.label)) }
    }
    val external = vm.graph.videoSource.hasExternalSupport
    OptionPicker(
        if (external) t("Video source") else t("Video source") + " — " + t("this phone does not report external camera (UVC) support"),
        options,
        if (currentSource == MonitorSourceKind.CAMERA) "camera" else appSettings.videoSource,
        onPick = { key ->
            if (key == "camera") { vm.setMonitorSource(MonitorSourceKind.CAMERA); onDismiss() }
            else if (ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED) {
                vm.graph.settings.setVideoSource(key); vm.setMonitorSource(MonitorSourceKind.VIDEO_DEVICE); onDismiss()
            } else { pendingId = key; scope.launch { camPerm.launch(Manifest.permission.CAMERA) } }
        },
        onDismiss = onDismiss,
    )
}

@Composable
private fun MonitorEmpty(vm: AppViewModel, link: LinkState, live: LiveViewStatus, kind: ConnectionKind?, onSource: () -> Unit) {
    GlassSurface(Modifier.padding(24.dp).widthIn(max = 440.dp), shape = RoundedCornerShape(28.dp), tone = GlassTone.Regular) {
        when {
            link is LinkState.Reconnecting -> EmptyState(Icons.Rounded.VideocamOff, t("Reconnecting…"), t("Live view resumes when the camera is back."))
            link is LinkState.Connected && kind == ConnectionKind.USB_MTP -> EmptyState(Icons.Rounded.VideocamOff, t("Camera is in MTP mode"),
                t("Live view needs \"Remote Shooting\" (PC Remote) or \"USB Streaming\" as the camera's USB Connection Mode. You can still import photos and videos in Library."))
            link is LinkState.Connected && live.phase == LiveViewPhase.FAILED -> EmptyState(Icons.Rounded.VideocamOff, t("Live view stopped"), live.message ?: "") {
                GlassButton(t("Restart"), { vm.retryLiveView() }, icon = Icons.Rounded.Refresh)
            }
            link is LinkState.Connected && live.phase == LiveViewPhase.RECOVERING -> EmptyState(Icons.Rounded.VideocamOff, t("Live view interrupted"),
                t("Restarting (attempt %d of %d)…", live.recoveryAttempt, LiveViewController.MAX_ATTEMPTS))
            link is LinkState.Connected && live.phase == LiveViewPhase.STALLED -> EmptyState(Icons.Rounded.VideocamOff, t("No video from the camera"),
                t("The camera is not sending live view. Close any camera menu or playback screen, then restart.")) {
                GlassButton(t("Restart"), { vm.retryLiveView() }, icon = Icons.Rounded.Refresh)
            }
            link is LinkState.Connected && live.phase != LiveViewPhase.UNSUPPORTED -> EmptyState(Icons.Rounded.VideocamOff, t("Waiting for video…"), t("Starting the camera's live view."))
            link is LinkState.Connected -> EmptyState(Icons.Rounded.VideocamOff, t("No live view on this connection"), t("This camera/connection does not provide live view."))
            else -> EmptyState(Icons.Rounded.VideocamOff, t("No video source"),
                t("Connect a camera (USB PC Remote or Wi-Fi) in Connect, or plug in a camera in USB Streaming mode / an HDMI capture card and choose it as the video source.")) {
                GlassButton(t("Choose video source"), onSource, icon = Icons.AutoMirrored.Rounded.Input)
            }
        }
    }
}

@Suppress("unused") private fun unused(b: ImageBitmap) = b
@Suppress("unused") private fun unusedClip(d: DrawScope) = d.clipRect { }

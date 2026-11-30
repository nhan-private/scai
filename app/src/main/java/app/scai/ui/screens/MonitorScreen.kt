package app.scai.ui.screens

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
import androidx.compose.material.icons.rounded.Input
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.withTransform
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
import app.scai.settings.AspectGuide
import app.scai.settings.GridType
import app.scai.settings.InputProfile
import app.scai.settings.MonitorSettings
import app.scai.settings.ScopeMode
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
    DisposableEffect(Unit) { vm.acquireLiveView(); onDispose { vm.releaseLiveView() } }
    val frame by vm.frames.collectAsState()
    val settings by vm.settings.collectAsState()
    val m = settings.monitor
    val session by vm.session.collectAsState()
    val status by vm.status.collectAsState()
    val caps by vm.caps.collectAsState()
    val link by vm.link.collectAsState()
    val source by vm.monitorSource.collectAsState()
    val videoState by vm.graph.videoSource.state.collectAsState()
    var toolsOpen by remember { mutableStateOf(false) }
    var sourceOpen by remember { mutableStateOf(false) }
    var zoom by remember { mutableFloatStateOf(1f) }
    var pan by remember { mutableStateOf(Offset.Zero) }
    var afPoint by remember { mutableStateOf<Offset?>(null) }
    val lum = ((frame?.scopes?.meanLuma ?: 60.0) / 255.0).toFloat()

    GlassBackdropHost(
        Modifier.fillMaxSize().background(Color.Black),
        luminance = lum,
        backdrop = {
            LiveViewLayer(vm, frame, m, source, zoom, pan, afPoint, status.focus,
                onTap = { nx, ny, local ->
                    if (Capability.TOUCH_AF in caps && source == MonitorSourceKind.CAMERA) { afPoint = local; vm.touchFocus(nx, ny) }
                    else toolsOpen = false
                },
                onDoubleTap = { if (zoom > 1.05f) { zoom = 1f; pan = Offset.Zero } else zoom = 3f },
                onTransform = { z, p -> zoom = (zoom * z).coerceIn(1f, 8f); pan = if (zoom <= 1f) Offset.Zero else pan + p },
            )
        },
    ) {
        val showEmpty = source == MonitorSourceKind.CAMERA && (frame == null || frame?.image == null)
        if (showEmpty) {
            Box(Modifier.fillMaxSize().then(contentPadding), contentAlignment = Alignment.Center) {
                MonitorEmpty(vm, link, caps.contains(Capability.LIVE_VIEW), session?.kind) { sourceOpen = true }
            }
        }
        Column(Modifier.fillMaxSize().then(contentPadding).windowInsetsPadding(WindowInsets.safeDrawing).padding(10.dp)) {
            // ---- top info bar
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (m.showInfoBar) InfoBar(vm, frame, status, session?.identity?.displayName, session?.kind, source, videoState.fps, Modifier.weight(1f))
                else Spacer(Modifier.weight(1f))
                Spacer(Modifier.width(8.dp))
                GlassIconButton(if (immersive) Icons.Rounded.FullscreenExit else Icons.Rounded.Fullscreen, t("Full screen"), { onImmersive(!immersive) })
            }
            Spacer(Modifier.weight(1f))
            // ---- scopes dock
            ScopesDock(frame?.scopes, m, vm)
            Spacer(Modifier.height(8.dp))
            // ---- tool strip
            Row(verticalAlignment = Alignment.Bottom) {
                Column(Modifier.weight(1f)) {
                    AnimatedVisibility(toolsOpen, enter = fadeIn() + scaleIn(Motion.plain(), initialScale = 0.9f, transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 1f)),
                        exit = fadeOut() + scaleOut(Motion.plain(), targetScale = 0.9f, transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, 1f))) {
                        ToolsPanel(vm, m, onClose = { toolsOpen = false })
                    }
                    Spacer(Modifier.height(8.dp))
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        GlassIconButton(Icons.Rounded.Tune, t("Monitoring tools"), { toolsOpen = !toolsOpen }, active = toolsOpen)
                        GlassIconButton(Icons.Rounded.CropFree, t("Focus Peaking"), { vm.graph.settings.updateMonitor { it.withTool(4, !it.peaking) } }, active = m.peaking, activeColor = Color(m.peakingColor))
                        GlassIconButton(Icons.Rounded.Contrast, t("Zebra"), { vm.graph.settings.updateMonitor { it.withTool(1, !it.zebra) } }, active = m.zebra)
                        GlassIconButton(Icons.Rounded.Palette, t("False Color"), { vm.graph.settings.updateMonitor { it.withTool(2, !it.falseColor) } }, active = m.falseColor)
                        GlassIconButton(Icons.Rounded.GraphicEq, t("Waveform"), { vm.graph.settings.updateMonitor { it.withScope(2, !it.waveform) } }, active = m.waveform)
                        GlassIconButton(Icons.Rounded.GridOn, t("Grid"), { vm.graph.settings.updateMonitor { it.copy(grid = !it.grid) } }, active = m.grid)
                        GlassIconButton(Icons.Rounded.ZoomIn, t("Focus assist"), { if (zoom > 1.05f) { zoom = 1f; pan = Offset.Zero } else zoom = 4f }, active = zoom > 1.05f)
                        GlassIconButton(Icons.Rounded.Input, t("Video source"), { sourceOpen = true }, active = source == MonitorSourceKind.VIDEO_DEVICE)
                    }
                }
            }
        }
        if (zoom > 1.05f) {
            Box(Modifier.align(Alignment.TopCenter).windowInsetsPadding(WindowInsets.safeDrawing).padding(top = 70.dp)) {
                StatusPill(t("Magnified %s×", String.format(Locale.US, "%.1f", zoom)) + " · " + t("live view resolution limits detail"), ScaiColors.Accent)
            }
        }
    }
    if (sourceOpen) SourcePicker(vm, onDismiss = { sourceOpen = false })
    LaunchedEffect(afPoint) { if (afPoint != null) { delay(2500); afPoint = null } }
}

// ---------------------------------------------------------------------------------- live view

@Composable
private fun LiveViewLayer(
    vm: AppViewModel, frame: MonitorFrame?, m: MonitorSettings, source: MonitorSourceKind, zoom: Float, pan: Offset,
    afPoint: Offset?, focus: FocusState,
    onTap: (Float, Float, Offset) -> Unit, onDoubleTap: () -> Unit, onTransform: (Float, Offset) -> Unit,
) {
    val selectedVideo = vm.settings.collectAsState().value.videoSource
    BoxWithConstraints(Modifier.fillMaxSize().background(Color.Black)) {
        val boxW = constraints.maxWidth.toFloat(); val boxH = constraints.maxHeight.toFloat()
        val srcW = (frame?.sourceWidth ?: 16).toFloat() * m.anamorphic
        val srcH = (frame?.sourceHeight ?: 9).toFloat()
        val rotated = m.extraRotation % 2 == 1
        val aspect = if (rotated) srcH / srcW else srcW / srcH
        val fitW: Float; val fitH: Float
        if (boxW / boxH > aspect) { fitH = boxH; fitW = boxH * aspect } else { fitW = boxW; fitH = boxW / aspect }
        val left = (boxW - fitW) / 2; val top = (boxH - fitH) / 2
        val imageRect = Rect(left, top, left + fitW, top + fitH)

        val gestures = Modifier
            .pointerInput(imageRect) {
                detectTapGestures(
                    onTap = { p ->
                        if (imageRect.contains(p)) onTap(((p.x - imageRect.left) / imageRect.width), ((p.y - imageRect.top) / imageRect.height), p)
                    },
                    onDoubleTap = { onDoubleTap() },
                )
            }
            .pointerInput(Unit) { detectTransformGestures { _, p, z, _ -> onTransform(z, p) } }

        val transform = Modifier.graphicsLayer {
            scaleX = zoom * (if (m.mirror) -1f else 1f); scaleY = zoom
            translationX = pan.x; translationY = pan.y
        }

        if (source == MonitorSourceKind.VIDEO_DEVICE && selectedVideo != null) {
            UvcTexture(vm, selectedVideo, Modifier.offset { IntOffset(imageRect.left.toInt(), imageRect.top.toInt()) }
                .size(with(androidx.compose.ui.platform.LocalDensity.current) { imageRect.width.toDp() }, with(androidx.compose.ui.platform.LocalDensity.current) { imageRect.height.toDp() })
                .then(transform).graphicsLayer { rotationZ = m.extraRotation * 90f })
        }

        Canvas(Modifier.fillMaxSize().then(gestures)) {
            withTransform({
                translate(pan.x, pan.y)
                scale(zoom * (if (m.mirror) -1f else 1f), zoom, center)
                rotate(m.extraRotation * 90f, center)
            }) {
                val dst = if (rotated) Rect(center.x - imageRect.height / 2, center.y - imageRect.width / 2, center.x + imageRect.height / 2, center.y + imageRect.width / 2) else imageRect
                frame?.image?.let { drawBitmapInto(it, dst) }
                frame?.falseColor?.let { drawBitmapInto(it, dst, m.falseColorOpacity) }
                frame?.overlay?.let { drawBitmapInto(it, dst) }
            }
            drawGuides(imageRect, m)
            afPoint?.let { drawAfMarker(it, focus) }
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
    DisposableEffect(id) { onDispose { vm.closeVideoDevice() } }
    AndroidView(
        factory = { ctx ->
            TextureView(ctx).apply {
                surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                    override fun onSurfaceTextureAvailable(st: SurfaceTexture, w: Int, h: Int) = vm.openVideoDevice(id, st)
                    override fun onSurfaceTextureSizeChanged(st: SurfaceTexture, w: Int, h: Int) {}
                    override fun onSurfaceTextureDestroyed(st: SurfaceTexture): Boolean { vm.closeVideoDevice(); return true }
                    override fun onSurfaceTextureUpdated(st: SurfaceTexture) {}
                }
            }
        },
        modifier = modifier,
    )
}

private fun DrawScope.drawGuides(r: Rect, m: MonitorSettings) {
    val line = Color.White.copy(alpha = 0.45f)
    val sw = 1.dp.toPx()
    // Aspect ratio mask
    m.aspect.ratio?.let { ratio ->
        val cur = r.width / r.height
        val mask = Color.Black.copy(alpha = 0.55f)
        if (ratio > cur) {
            val h = r.width / ratio; val bar = (r.height - h) / 2
            drawRect(mask, Offset(r.left, r.top), Size(r.width, bar)); drawRect(mask, Offset(r.left, r.bottom - bar), Size(r.width, bar))
            drawLine(line, Offset(r.left, r.top + bar), Offset(r.right, r.top + bar), sw); drawLine(line, Offset(r.left, r.bottom - bar), Offset(r.right, r.bottom - bar), sw)
        } else if (ratio < cur) {
            val w = r.height * ratio; val bar = (r.width - w) / 2
            drawRect(mask, Offset(r.left, r.top), Size(bar, r.height)); drawRect(mask, Offset(r.right - bar, r.top), Size(bar, r.height))
            drawLine(line, Offset(r.left + bar, r.top), Offset(r.left + bar, r.bottom), sw); drawLine(line, Offset(r.right - bar, r.top), Offset(r.right - bar, r.bottom), sw)
        }
    }
    if (m.grid) {
        when (m.gridType) {
            GridType.Thirds, GridType.Off -> for (i in 1..2) {
                drawLine(line, Offset(r.left + r.width * i / 3, r.top), Offset(r.left + r.width * i / 3, r.bottom), sw)
                drawLine(line, Offset(r.left, r.top + r.height * i / 3), Offset(r.right, r.top + r.height * i / 3), sw)
            }
            GridType.Quarters -> for (i in 1..3) {
                drawLine(line, Offset(r.left + r.width * i / 4, r.top), Offset(r.left + r.width * i / 4, r.bottom), sw)
                drawLine(line, Offset(r.left, r.top + r.height * i / 4), Offset(r.right, r.top + r.height * i / 4), sw)
            }
            GridType.Crosshair -> {
                drawLine(line, Offset(r.center.x, r.top), Offset(r.center.x, r.bottom), sw)
                drawLine(line, Offset(r.left, r.center.y), Offset(r.right, r.center.y), sw)
            }
        }
    }
    if (m.safeAreas) {
        val dash = PathEffect.dashPathEffect(floatArrayOf(10f, 8f))
        for ((f, a) in listOf(0.9f to 0.55f, 0.8f to 0.35f)) {
            val w = r.width * f; val h = r.height * f
            drawRect(Color.White.copy(alpha = a), Offset(r.center.x - w / 2, r.center.y - h / 2), Size(w, h), style = Stroke(sw, pathEffect = dash))
        }
    }
    if (m.centerMark) {
        val s = 14.dp.toPx()
        drawLine(Color.White, Offset(r.center.x - s, r.center.y), Offset(r.center.x + s, r.center.y), 1.5.dp.toPx())
        drawLine(Color.White, Offset(r.center.x, r.center.y - s), Offset(r.center.x, r.center.y + s), 1.5.dp.toPx())
    }
    if (m.anamorphic > 1.01f) {
        // Desqueeze reminder frame
        drawRect(ScaiColors.Info.copy(alpha = 0.5f), r.topLeft, r.size, style = Stroke(1.5.dp.toPx()))
    }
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

// ---------------------------------------------------------------------------------- info bar

@Composable
private fun InfoBar(
    vm: AppViewModel, frame: MonitorFrame?, status: app.scai.core.camera.CameraStatus, model: String?, kind: ConnectionKind?,
    source: MonitorSourceKind, uvcFps: Float, modifier: Modifier,
) {
    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(status.recording) { while (status.recording) { now = System.currentTimeMillis(); delay(250) } }
    GlassSurface(modifier.heightIn(min = 44.dp), shape = RoundedCornerShape(22.dp), tone = GlassTone.Regular, elevation = 10.dp) {
        Row(Modifier.padding(horizontal = 12.dp, vertical = 8.dp).horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (status.recording) {
                val pulse = remember { Animatable(1f) }
                LaunchedEffect(Unit) { while (true) { pulse.animateTo(0.3f, tween(600)); pulse.animateTo(1f, tween(600)) } }
                Box(Modifier.size(10.dp).graphicsLayer { alpha = pulse.value }.clip(CircleShape).background(ScaiColors.Rec))
                val secs = ((now - (status.recordingSinceMillis ?: now)) / 1000).coerceAtLeast(0)
                Text("REC %02d:%02d:%02d".format(secs / 3600, (secs / 60) % 60, secs % 60), style = ScaiType.mono, color = ScaiColors.Rec)
            }
            val icon = when { source == MonitorSourceKind.VIDEO_DEVICE || kind?.isUsb == true -> Icons.Rounded.Usb; kind?.isWifi == true -> Icons.Rounded.Wifi; else -> Icons.Rounded.Link }
            Icon(icon, null, Modifier.size(16.dp), tint = ScaiColors.TextSecondary)
            Text(if (source == MonitorSourceKind.VIDEO_DEVICE) t("Video device") else model ?: t("No camera"), style = ScaiType.caption, color = ScaiColors.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            frame?.let { f ->
                val fps = if (source == MonitorSourceKind.VIDEO_DEVICE) uvcFps else status.liveViewFps
                Text("${f.sourceWidth}×${f.sourceHeight} · ${"%.0f".format(fps)} fps", style = ScaiType.mono, color = ScaiColors.TextSecondary)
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
            frame?.scopes?.let { s ->
                if (vm.settings.collectAsState().value.monitor.exposureMeter) {
                    Text("%+.1f EV".format(s.evOffset), style = ScaiType.mono, color = if (kotlin.math.abs(s.evOffset) < 0.7) ScaiColors.Good else ScaiColors.Warn)
                }
            }
            status.temperatureLabel?.let { Text(it, style = ScaiType.mono, color = ScaiColors.Warn) }
        }
    }
}

// ---------------------------------------------------------------------------------- scopes

@Composable
private fun ScopesDock(scopes: ScopeData?, m: MonitorSettings, vm: AppViewModel) {
    val audio by vm.graph.audio.levels.collectAsState()
    val any = m.histogram || m.waveform || m.vectorscope || m.exposureMeter || m.audioMeters
    if (!any) return
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.Bottom) {
        if (m.histogram && scopes != null) ScopePanel(t("Histogram")) { Histogram(scopes, m.scopeMode != ScopeMode.LUMA) }
        if (m.waveform && scopes?.waveform != null) ScopePanel(t(if (m.scopeMode == ScopeMode.RGB_PARADE) "RGB Parade" else "Waveform")) { Waveform(scopes) }
        if (m.vectorscope && scopes?.vectorscope != null) ScopePanel(t("Vectorscope"), square = true) { Vectorscope(scopes) }
        if (m.exposureMeter && scopes != null) ScopePanel(t("Exposure"), width = 120) { ExposureMeter(scopes) }
        if (m.audioMeters) ScopePanel(t("Audio"), width = 90) {
            if (audio.available) AudioMeter(audio) else Text(t(audio.message ?: "No USB audio input"), style = ScaiType.caption, color = ScaiColors.TextSecondary, modifier = Modifier.padding(6.dp))
        }
    }
}

@Composable
private fun ScopePanel(title: String, square: Boolean = false, width: Int = 200, content: @Composable () -> Unit) {
    GlassSurface(Modifier.width(if (square) 150.dp else width.dp), shape = RoundedCornerShape(18.dp), tone = GlassTone.Thick, elevation = 8.dp) {
        Column(Modifier.padding(8.dp)) {
            Text(title.uppercase(), style = ScaiType.label, color = ScaiColors.TextTertiary)
            Spacer(Modifier.height(4.dp))
            Box(Modifier.fillMaxWidth().height(if (square) 134.dp else 96.dp)) { content() }
        }
    }
}

@Composable
private fun Histogram(s: ScopeData, rgb: Boolean) {
    Canvas(Modifier.fillMaxSize()) {
        fun curve(h: IntArray, c: Color) {
            val max = (h.maxOrNull() ?: 1).coerceAtLeast(1).toFloat()
            val path = Path().apply {
                moveTo(0f, size.height)
                for (i in 0 until 256) lineTo(i / 255f * size.width, size.height - (kotlin.math.sqrt(h[i] / max)) * size.height)
                lineTo(size.width, size.height); close()
            }
            drawPath(path, c)
        }
        if (rgb) { curve(s.rHist, Color(0x99FF4D4D)); curve(s.gHist, Color(0x994DFF6A)); curve(s.bHist, Color(0x995A8CFF)) }
        else curve(s.lumaHist, Color.White.copy(alpha = 0.8f))
        for (f in listOf(0.25f, 0.5f, 0.75f)) drawLine(Color.White.copy(alpha = 0.12f), Offset(size.width * f, 0f), Offset(size.width * f, size.height), 1f)
        if (s.clippedPercent > 0.5) drawRect(ScaiColors.Rec, Offset(size.width - 3.dp.toPx(), 0f), Size(3.dp.toPx(), size.height))
        if (s.crushedPercent > 0.5) drawRect(ScaiColors.Info, Offset.Zero, Size(3.dp.toPx(), size.height))
    }
}

@Composable
private fun Waveform(s: ScopeData) {
    val img = remember(s) { s.waveform?.let { Bitmap.createBitmap(it, s.waveW, 256, Bitmap.Config.ARGB_8888).asImageBitmap() } }
    Canvas(Modifier.fillMaxSize()) {
        for (ire in listOf(0, 25, 50, 75, 100)) {
            val y = size.height * (1f - ire / 100f)
            drawLine(Color.White.copy(alpha = if (ire == 100 || ire == 0) 0.3f else 0.12f), Offset(0f, y), Offset(size.width, y), 1f)
        }
        img?.let { drawImage(it, dstSize = IntSize(size.width.toInt(), size.height.toInt())) }
    }
}

@Composable
private fun Vectorscope(s: ScopeData) {
    val img = remember(s) { s.vectorscope?.let { Bitmap.createBitmap(it, 256, 256, Bitmap.Config.ARGB_8888).asImageBitmap() } }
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
        for ((_, x, y) in targets) {
            val p = o + Offset(x / 255f * side, y / 255f * side)
            drawRect(Color.White.copy(alpha = 0.55f), p - Offset(4f, 4f), Size(8f, 8f), style = Stroke(1f))
        }
    }
}

@Composable
private fun ExposureMeter(s: ScopeData) {
    Column(Modifier.fillMaxSize(), verticalArrangement = Arrangement.SpaceBetween) {
        Text("%+.1f".format(s.evOffset), style = ScaiType.display, color = if (kotlin.math.abs(s.evOffset) < 0.7) ScaiColors.Good else ScaiColors.Warn)
        Text(t("vs 18% grey (Rec.709)"), style = ScaiType.caption, color = ScaiColors.TextTertiary)
        Text("${t("Avg")} ${(s.meanLuma / 2.55).toInt()} IRE", style = ScaiType.mono, color = ScaiColors.TextSecondary)
        Text("${t("Clip")} %.1f%% · ${t("Crush")} %.1f%%".format(s.clippedPercent, s.crushedPercent), style = ScaiType.caption, color = ScaiColors.TextSecondary)
    }
}

@Composable
private fun AudioMeter(a: app.scai.core.uvc.AudioLevels) {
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
private fun ToolsPanel(vm: AppViewModel, m: MonitorSettings, onClose: () -> Unit) {
    val s = vm.graph.settings
    val luts by vm.graph.luts.luts.collectAsState()
    var picker by remember { mutableStateOf<String?>(null) }
    val lutLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let { vm.importLut(it) } }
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
            }
            if (m.zebra) SliderRow(t("Zebra level"), m.zebraLevel.toFloat(), 70f..105f, "${m.zebraLevel}%", { v -> s.updateMonitor { it.copy(zebraLevel = v.toInt()) } })
            if (m.zebra) SliderRow(t("Low zebra (shadows)"), m.zebraLowLevel.toFloat(), 0f..20f, if (m.zebraLowLevel == 0) t("Off") else "${m.zebraLowLevel}%", { v -> s.updateMonitor { it.copy(zebraLowLevel = v.toInt()) } })
            if (m.peaking) {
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
                GlassChip(t("Waveform"), m.waveform, { s.updateMonitor { it.withScope(2, !it.waveform) } })
                GlassChip(t("Vectorscope"), m.vectorscope, { s.updateMonitor { it.withScope(4, !it.vectorscope) } })
                GlassChip(t("Audio meters"), m.audioMeters, { s.updateMonitor { it.copy(audioMeters = !it.audioMeters) } })
                GlassChip(when (m.scopeMode) { ScopeMode.LUMA -> t("Luma"); ScopeMode.RGB_OVERLAY -> t("RGB"); ScopeMode.RGB_PARADE -> t("RGB Parade") }, true,
                    { s.updateMonitor { it.copy(scopeMode = ScopeMode.entries[(it.scopeMode.ordinal + 1) % ScopeMode.entries.size]) } })
            }
            Spacer(Modifier.height(10.dp))
            Text(t("Guides").uppercase(), style = ScaiType.label, color = ScaiColors.TextTertiary)
            Spacer(Modifier.height(6.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                GlassChip(t("Grid") + if (m.grid) " · ${t(m.gridType.name)}" else "", m.grid, {
                    s.updateMonitor { if (!it.grid) it.copy(grid = true) else if (it.gridType == GridType.Crosshair) it.copy(grid = false, gridType = GridType.Thirds)
                        else it.copy(gridType = GridType.entries[(it.gridType.ordinal + 1).coerceAtMost(GridType.entries.lastIndex)].let { g -> if (g == GridType.Off) GridType.Thirds else g }) }
                })
                GlassChip(t("Safe areas"), m.safeAreas, { s.updateMonitor { it.copy(safeAreas = !it.safeAreas) } })
                GlassChip(t("Center mark"), m.centerMark, { s.updateMonitor { it.copy(centerMark = !it.centerMark) } })
                GlassChip(t("Aspect") + ": " + t(m.aspect.label), m.aspect != AspectGuide.None, { picker = "aspect" }, icon = Icons.Rounded.AspectRatio)
                GlassChip(t("Anamorphic") + ": " + if (m.anamorphic > 1.01f) "%.2f×".format(m.anamorphic) else t("Off"), m.anamorphic > 1.01f, { picker = "anamorphic" })
                GlassChip(t("Mirror"), m.mirror, { s.updateMonitor { it.copy(mirror = !it.mirror) } })
                GlassChip(t("Rotate 90°"), m.extraRotation != 0, { s.updateMonitor { it.copy(extraRotation = (it.extraRotation + 1) % 4) } })
                GlassChip(t("Info bar"), m.showInfoBar, { s.updateMonitor { it.copy(showInfoBar = !it.showInfoBar) } })
            }
            Spacer(Modifier.height(10.dp))
            Text(t("Colour").uppercase(), style = ScaiType.label, color = ScaiColors.TextTertiary)
            Spacer(Modifier.height(6.dp))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                GlassChip(t("Input") + ": " + when (m.profile) { InputProfile.Rec709 -> "Rec.709"; InputProfile.SLog3 -> "S-Log3"; InputProfile.Hlg -> "HLG" }, m.profile != InputProfile.Rec709, { picker = "profile" })
                GlassChip(t("LUT") + ": " + (luts.firstOrNull { it.fileName == m.lutFile }?.title ?: t("None")), m.lutFile != null && m.lutEnabled, { picker = "lut" })
                GlassChip(t("Import LUT"), false, { lutLauncher.launch(arrayOf("*/*")) })
            }
            if (m.lutFile != null) SliderRow(t("LUT intensity"), m.lutIntensity, 0f..1f, "${(m.lutIntensity * 100).toInt()}%", { v -> s.updateMonitor { it.copy(lutIntensity = v) } })
            if (m.profile != InputProfile.Rec709 && m.lutFile == null)
                Text(t("For S-Log3/HLG, SCAI converts only the tone curve to Rec.709, not the colour gamut. Use a LUT for accurate colour conversion."), style = ScaiType.caption, color = ScaiColors.TextTertiary, modifier = Modifier.padding(top = 6.dp))
            Spacer(Modifier.height(8.dp))
            Text(t("Scopes and overlays are computed from the actual live view pixels at the processing resolution (Settings → Monitoring). Remote live view is a compressed 8-bit preview, so treat readings as a guide; USB Streaming/HDMI gives the most accurate signal."),
                style = ScaiType.caption, color = ScaiColors.TextTertiary)
        }
    }
    when (picker) {
        "aspect" -> OptionPicker(t("Aspect guide"), AspectGuide.entries.map { it.name to t(it.label) }, m.aspect.name,
            { k -> s.updateMonitor { it.copy(aspect = AspectGuide.valueOf(k)) }; picker = null }, { picker = null })
        "anamorphic" -> OptionPicker(t("Anamorphic desqueeze"), listOf("1.0" to t("Off"), "1.33" to "1.33×", "1.5" to "1.5×", "1.6" to "1.6×", "1.8" to "1.8×", "2.0" to "2.0×"),
            "%.2f".format(Locale.US, m.anamorphic).trimEnd('0').trimEnd('.').let { if (it == "1") "1.0" else it },
            { k -> s.updateMonitor { it.copy(anamorphic = k.toFloat()) }; picker = null }, { picker = null })
        "profile" -> OptionPicker(t("Input profile"), listOf("Rec709" to "Rec.709", "SLog3" to "S-Log3 → Rec.709", "Hlg" to "HLG → Rec.709"), m.profile.name,
            { k -> s.updateMonitor { it.copy(profile = InputProfile.valueOf(k)) }; picker = null }, { picker = null })
        "lut" -> OptionPicker(t("LUT"), listOf("" to t("None")) + luts.map { it.fileName to "${it.title} · ${it.kind} ${it.size}" }, m.lutFile ?: "",
            { k -> s.updateMonitor { it.copy(lutFile = k.ifEmpty { null }, lutEnabled = true) }; picker = null }, { picker = null })
    }
}

// ---------------------------------------------------------------------------------- source / empty

@Composable
private fun SourcePicker(vm: AppViewModel, onDismiss: () -> Unit) {
    val sources by vm.graph.videoSource.sources.collectAsState()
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
        if (vm.monitorSource.value == MonitorSourceKind.CAMERA) "camera" else vm.settings.value.videoSource,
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
private fun MonitorEmpty(vm: AppViewModel, link: LinkState, hasLive: Boolean, kind: ConnectionKind?, onSource: () -> Unit) {
    GlassSurface(Modifier.padding(24.dp).widthIn(max = 440.dp), shape = RoundedCornerShape(28.dp), tone = GlassTone.Regular) {
        when {
            link is LinkState.Connected && kind == ConnectionKind.USB_MTP -> EmptyState(Icons.Rounded.VideocamOff, t("Camera is in MTP mode"),
                t("Live view needs \"PC Remote\" (control) or \"USB Streaming\" (video) as the camera's USB connection mode. You can still import photos and videos in Library."))
            link is LinkState.Connected && hasLive -> EmptyState(Icons.Rounded.VideocamOff, t("Waiting for video…"), t("Starting the camera's live view."))
            link is LinkState.Connected -> EmptyState(Icons.Rounded.VideocamOff, t("No live view on this connection"), t("This camera/connection does not provide live view."))
            else -> EmptyState(Icons.Rounded.VideocamOff, t("No video source"),
                t("Connect a camera (USB PC Remote or Wi-Fi) in Connect, or plug in a camera in USB Streaming mode / an HDMI capture card and choose it as the video source.")) {
                GlassButton(t("Choose video source"), onSource, icon = Icons.Rounded.Input)
            }
        }
    }
}

@Suppress("unused") private fun unused(b: ImageBitmap) = b
@Suppress("unused") private fun unusedClip(d: DrawScope) = d.clipRect { }

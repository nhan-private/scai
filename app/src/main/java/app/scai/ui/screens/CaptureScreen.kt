package app.scai.ui.screens

import app.scai.ui.HoldLiveView
import android.content.res.Configuration
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import app.scai.core.ble.BleState
import app.scai.core.camera.Capability
import app.scai.core.camera.ConnectionKind
import app.scai.core.camera.MediaKind
import app.scai.core.camera.PropId
import app.scai.core.camera.ValueTag
import app.scai.core.connection.LinkState
import app.scai.core.media.LocalMediaRepository
import app.scai.core.transfer.TransferState
import app.scai.ui.AppViewModel
import app.scai.ui.components.GlassChip
import app.scai.ui.components.GlassIconButton
import app.scai.ui.components.GlassSegmented
import app.scai.ui.components.LiquidProgress
import app.scai.ui.components.OptionPicker
import app.scai.ui.components.StatusPill
import app.scai.ui.components.UnavailableNote
import app.scai.ui.components.haptic
import app.scai.ui.glass.GlassSurface
import app.scai.ui.glass.GlassTone
import app.scai.ui.t
import app.scai.ui.theme.LocalScaiUi
import app.scai.ui.theme.Motion
import app.scai.ui.theme.ScaiColors
import app.scai.ui.theme.ScaiType
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun CaptureScreen(vm: AppViewModel, contentPadding: Modifier, onOpenLibrary: () -> Unit) {
    HoldLiveView(vm)
    val landscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
    var video by rememberSaveable { mutableStateOf(false) }
    var timer by rememberSaveable { mutableStateOf(0) }
    val flash = remember { Animatable(0f) }
    val session by vm.session.collectAsState()
    LaunchedEffect(session) {
        session?.events?.collect { if (it is app.scai.core.camera.SessionEvent.ShutterReleased) { flash.snapTo(0.85f); flash.animateTo(0f, tween(260)) } }
    }

    Box(Modifier.fillMaxSize().then(contentPadding).windowInsetsPadding(WindowInsets.statusBars)) {
        if (landscape) {
            Row(Modifier.fillMaxSize().padding(12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Preview(vm, Modifier.weight(1.4f).fillMaxHeight(), flash.value)
                Column(Modifier.weight(1f).fillMaxHeight().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Controls(vm, video, { video = it }, timer, { timer = it }, onOpenLibrary)
                    TransferStatusCard(vm)
                    CaptureNotes(vm)
                }
            }
        } else {
            Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(12.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Preview(vm, Modifier.fillMaxWidth().aspectRatio(3f / 2f), flash.value)
                Controls(vm, video, { video = it }, timer, { timer = it }, onOpenLibrary)
                TransferStatusCard(vm)
                CaptureNotes(vm)
            }
        }
        val countdown by vm.countdown.collectAsState()
        AnimatedContent(countdown, Modifier.align(Alignment.Center), transitionSpec = { (scaleIn(initialScale = 1.6f) + fadeIn()) togetherWith (scaleOut(targetScale = 0.6f) + fadeOut()) }, label = "cd") { n ->
            if (n > 0) Text("$n", style = ScaiType.display.copy(fontSize = androidx.compose.ui.unit.TextUnit(120f, androidx.compose.ui.unit.TextUnitType.Sp)), color = Color.White)
        }
    }
}

@Composable
private fun Preview(vm: AppViewModel, modifier: Modifier, flash: Float) {
    val frame by vm.frames.collectAsState()
    val status by vm.status.collectAsState()
    val caps by vm.caps.collectAsState()
    Box(modifier.clip(RoundedCornerShape(26.dp)).background(Color.Black).border(0.8.dp, Color.White.copy(alpha = 0.12f), RoundedCornerShape(26.dp))
        .pointerInput(caps) { detectTapGestures { p -> if (Capability.TOUCH_AF in caps) vm.touchFocus(p.x / size.width, p.y / size.height) } }) {
        frame?.image?.let { b ->
            Canvas(Modifier.fillMaxSize()) {
                val ar = b.width.toFloat() / b.height
                val (w, h) = if (size.width / size.height > ar) size.height * ar to size.height else size.width to size.width / ar
                drawImage(b.asImageBitmap(), dstOffset = IntOffset(((size.width - w) / 2).toInt(), ((size.height - h) / 2).toInt()), dstSize = IntSize(w.toInt(), h.toInt()))
            }
        } ?: Text(t("Live view appears here when a camera is connected"), style = ScaiType.caption, color = ScaiColors.TextTertiary, modifier = Modifier.align(Alignment.Center).padding(24.dp))
        val rec by vm.recording.collectAsState()
        if (rec.recording) {
            app.scai.ui.glass.GlassSurface(Modifier.align(Alignment.TopCenter).padding(10.dp), shape = androidx.compose.foundation.shape.RoundedCornerShape(16.dp)) {
                app.scai.ui.components.RecTally(rec, Modifier.padding(horizontal = 12.dp, vertical = 6.dp))
            }
        }
        if (flash > 0f) Box(Modifier.fillMaxSize().background(Color.White.copy(alpha = flash)))
    }
}

@Composable
private fun Controls(vm: AppViewModel, video: Boolean, setVideo: (Boolean) -> Unit, timer: Int, setTimer: (Int) -> Unit, onOpenLibrary: () -> Unit) {
    val caps by vm.caps.collectAsState()
    val status by vm.status.collectAsState()
    val link by vm.link.collectAsState()
    val ble by vm.graph.connection.ble.status.collectAsState()
    val capturing by vm.capturing.collectAsState()
    val props by vm.props.collectAsState()
    val items by vm.transfers.collectAsState()
    val scope = rememberCoroutineScope()
    val bleOnly = link !is LinkState.Connected && ble.state == BleState.READY
    val canPhoto = Capability.STILL_CAPTURE in caps || bleOnly
    val canVideo = Capability.MOVIE_RECORD in caps || bleOnly
    var picker by remember { mutableStateOf<PropId?>(null) }

    GlassSurface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(30.dp), tone = GlassTone.Regular) {
        Column(Modifier.padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            GlassSegmented(listOf(t("Photo"), t("Video")), if (video) 1 else 0, { setVideo(it == 1) }, Modifier.widthIn(max = 260.dp).fillMaxWidth())
            Spacer(Modifier.height(18.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                // last capture
                val last = items.firstOrNull { it.state == TransferState.SAVED }
                LastCaptureThumb(vm, last?.destUri, last?.kind, Modifier.weight(1f), onOpenLibrary)
                ShutterButton(
                    video = video, recording = vm.recording.collectAsState().value.recording, busy = capturing,
                    enabled = if (video) canVideo else canPhoto,
                    onTap = {
                        when {
                            bleOnly && video -> scope.launch { vm.graph.connection.ble.toggleRecord() }
                            bleOnly -> scope.launch { vm.graph.connection.ble.shutter() }
                            video -> vm.toggleRecording()
                            else -> vm.capture(timer)
                        }
                    },
                    onHold = { down -> if (!video && Capability.CONTINUOUS_SHOOTING in caps) vm.continuous(down) },
                )
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                    if (!video) GlassIconButton(Icons.Rounded.Timer, t("Self-timer"), { setTimer(when (timer) { 0 -> 2; 2 -> 5; 5 -> 10; else -> 0 }) }, active = timer > 0)
                }
            }
            if (!video && timer > 0) Text(t("Self-timer %d s", timer), style = ScaiType.caption, color = ScaiColors.Accent, modifier = Modifier.padding(top = 6.dp))
            val bursting by vm.bursting.collectAsState()
            if (!video && bursting) Text(t("Burst: shutter held — release to stop"), style = ScaiType.caption, color = ScaiColors.Rec, modifier = Modifier.padding(top = 6.dp))
            else if (!video && Capability.CONTINUOUS_SHOOTING in caps) Text(t("Hold the shutter for burst shooting"), style = ScaiType.caption, color = ScaiColors.TextTertiary, modifier = Modifier.padding(top = 6.dp))
            // Bracketing follows the camera's own drive mode (set it in the Drive mode chip below).
            val driveTag = props.firstOrNull { it.id == PropId.DRIVE_MODE }?.currentTag
            val driveLabel = props.firstOrNull { it.id == PropId.DRIVE_MODE }?.valueLabel.orEmpty()
            val bracketHint = when {
                video -> null
                driveTag == ValueTag.DRIVE_BRACKET_EXPOSURE && driveLabel.startsWith("Bracket C") -> "Continuous bracket: SCAI holds the shutter until the camera has taken the whole set"
                driveTag == ValueTag.DRIVE_BRACKET_EXPOSURE -> "Single bracket: the camera takes one frame of the set per shutter press"
                driveTag == ValueTag.DRIVE_BRACKET_WB || driveTag == ValueTag.DRIVE_BRACKET_DRO -> "Bracket: one press records three images"
                else -> null
            }
            bracketHint?.let { Text(t(it), style = ScaiType.caption, color = ScaiColors.Info, modifier = Modifier.padding(top = 6.dp)) }
            Spacer(Modifier.height(14.dp))
            // Quick capture settings from the camera itself
            val quick = listOf(PropId.DRIVE_MODE, PropId.IMAGE_QUALITY, PropId.SHOOT_MODE, PropId.SAVE_DESTINATION, PropId.POSTVIEW_SIZE, PropId.MOVIE_FORMAT, PropId.MOVIE_QUALITY)
                .mapNotNull { id -> props.firstOrNull { it.id == id } }
            if (quick.isNotEmpty()) {
                androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    quick.forEach { p -> GlassChip("${t(p.label)}: ${p.valueLabel}", false, { if (p.writable && p.options.isNotEmpty()) picker = p.id }) }
                }
            }
            if (bleOnly) {
                Spacer(Modifier.height(10.dp))
                StatusPill(t("Bluetooth remote: shutter only — no image transfer over Bluetooth"), ScaiColors.Info, icon = Icons.Rounded.Bluetooth)
            }
        }
    }
    val controls by vm.photoControls.collectAsState()
    val pending by vm.controlPending.collectAsState()
    val feedback by vm.controlFeedback.collectAsState()
    picker?.let { id ->
        // Settings with a photography control (drive mode…) use the shared adjustment panel, so
        // read-only states, camera confirmation and grouping behave as on the Monitor.
        val c = controls.firstOrNull { it.setting.propId == id }
        if (c != null) {
            androidx.compose.ui.window.Dialog(onDismissRequest = { picker = null }) {
                app.scai.ui.components.AdjustmentPanel(c, c.code in pending, feedback[c.code],
                    PhotoControlActions(step = vm::stepControl, select = vm::selectControl, auto = vm::setControlAuto),
                    onClose = { picker = null })
            }
        } else props.firstOrNull { it.id == id }?.let { p ->
            OptionPicker(t(p.label), p.options.map { it.key to it.label }, p.currentKey, { k -> vm.setProperty(p, k); picker = null }, { picker = null })
        }
    }
}

/** Shutter that morphs between photo disc, video disc and recording square. */
@Composable
internal fun ShutterButton(video: Boolean, recording: Boolean, busy: Boolean, enabled: Boolean, onTap: () -> Unit, onHold: (Boolean) -> Unit,
    buttonSize: androidx.compose.ui.unit.Dp = 84.dp) {
    val tap = haptic()
    var pressed by remember { mutableStateOf(false) }
    var holding by remember { mutableStateOf(false) }
    val inner by animateColorAsState(if (video) ScaiColors.Rec else Color.White, Motion.plain(), label = "inner")
    val corner by animateFloatAsState(if (recording) 0.22f else 0.5f, Motion.bouncy(), label = "corner")
    val innerScale by animateFloatAsState(when { recording -> 0.5f; pressed -> 0.84f; busy -> 0.9f; else -> 1f }, Motion.bouncy(), label = "scale")
    val ring by animateDpAsState(if (pressed) 4.dp else 3.dp, Motion.plain(), label = "ring")
    val reduce = LocalScaiUi.current.reduceMotion
    // One-shot ripple ring on each press (confirmation the press was taken), not a looping effect.
    val ripple = remember { androidx.compose.animation.core.Animatable(1f) }
    val scope = rememberCoroutineScope()
    fun pulse() { if (!reduce) scope.launch { ripple.snapTo(0f); ripple.animateTo(1f, androidx.compose.animation.core.tween(420)) } }
    Box(
        Modifier.size(buttonSize).graphicsLayer { alpha = if (enabled) 1f else 0.35f }
            .semantics { contentDescription = if (video) (if (recording) "Stop recording" else "Start recording") else "Shutter" }
            .pointerInput(enabled, video) {
                if (!enabled) return@pointerInput
                detectTapGestures(
                    onPress = {
                        pressed = true
                        tryAwaitRelease()
                        pressed = false
                        // Releasing after a long-press ends the burst.
                        if (holding) { holding = false; onHold(false) }
                    },
                    onTap = { tap(); pulse(); onTap() },
                    onLongPress = { if (!video) { tap(); pulse(); holding = true; onHold(true) } },
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val p = ripple.value
            if (p < 1f) drawCircle((if (video) ScaiColors.Rec else Color.White).copy(alpha = (1f - p) * 0.55f),
                radius = size.minDimension / 2 * (1f + 0.32f * p), style = Stroke((2.dp.toPx() * (1f - p)).coerceAtLeast(0.5f)))
            drawCircle(Color.White, radius = size.minDimension / 2 - ring.toPx() / 2, style = Stroke(ring.toPx()))
            val s = (size.minDimension - 16.dp.toPx()) * innerScale
            val tl = Offset((size.width - s) / 2, (size.height - s) / 2)
            drawRoundRect(inner, tl, Size(s, s), CornerRadius(s * corner))
            if (busy && !reduce) drawArc(ScaiColors.Accent, -90f, 270f, false, Offset(2f, 2f), Size(size.width - 4f, size.height - 4f), style = Stroke(2.dp.toPx()))
        }
    }
}

@Composable
private fun LastCaptureThumb(vm: AppViewModel, uri: String?, kind: MediaKind?, modifier: Modifier, onOpen: () -> Unit) {
    var bmp by remember(uri) { mutableStateOf<android.graphics.Bitmap?>(null) }
    // Same thumbnail path as the library: RAW-only captures use the embedded preview.
    LaunchedEffect(uri) { bmp = uri?.let { u -> vm.thumbnail(android.net.Uri.parse(u), kind) } }
    Box(modifier, contentAlignment = Alignment.Center) {
        Box(Modifier.size(54.dp).clip(RoundedCornerShape(14.dp)).background(Color.White.copy(alpha = 0.08f))
            .border(1.dp, Color.White.copy(alpha = 0.25f), RoundedCornerShape(14.dp)).clickable(onClick = onOpen),
            contentAlignment = Alignment.Center) {
            AnimatedContent(bmp, transitionSpec = { (scaleIn(Motion.plain(), 0.6f) + fadeIn()) togetherWith fadeOut() }, label = "thumb") { b ->
                if (b != null) Image(b.asImageBitmap(), t("Last capture"), Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
                else Icon(Icons.Rounded.PhotoLibrary, t("Library"), tint = ScaiColors.TextSecondary)
            }
        }
    }
}

@Composable
fun TransferStatusCard(vm: AppViewModel) {
    val sum by vm.transferSummary.collectAsState()
    val settings by vm.settings.collectAsState()
    val ts = settings.transfer
    GlassSurface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(26.dp), tone = GlassTone.Regular) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.CloudSync, null, tint = if (ts.autoTransfer) ScaiColors.Good else ScaiColors.TextTertiary)
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(t("Auto Transfer") + " · " + t(if (ts.autoTransfer) "On" else "Off"), style = ScaiType.headline, color = ScaiColors.TextPrimary)
                    Text(destinationLabel(ts), style = ScaiType.caption, color = ScaiColors.TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                GlassIconButton(if (ts.paused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause, t(if (ts.paused) "Resume transfers" else "Pause transfers"),
                    { vm.graph.transfers.setPaused(!ts.paused) }, size = 38.dp, active = ts.paused, activeColor = ScaiColors.Warn)
            }
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                Stat(t("Saved"), sum.savedThisSession.toString(), ScaiColors.Good)
                Stat(t("Active"), sum.active.toString(), ScaiColors.Info)
                Stat(t("Remaining"), (sum.active + sum.queued).toString(), ScaiColors.TextPrimary)
                Stat(t("Failed"), sum.failed.toString(), if (sum.failed > 0) ScaiColors.Rec else ScaiColors.TextTertiary)
            }
            AnimatedVisibility(sum.currentName != null) {
                Column(Modifier.padding(top = 12.dp)) {
                    Row {
                        Text(sum.currentName ?: "", style = ScaiType.caption, color = ScaiColors.TextSecondary, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("${LocalMediaRepository.formatBytes(sum.bytesPerSecond)}/s", style = ScaiType.mono, color = ScaiColors.TextSecondary)
                    }
                    Spacer(Modifier.height(6.dp))
                    LiquidProgress(sum.currentProgress, color = ScaiColors.Info)
                }
            }
            if (ts.paused) Text(t("Paused: card imports wait. Photos captured remotely are still received so the camera buffer never blocks."), style = ScaiType.caption, color = ScaiColors.Warn, modifier = Modifier.padding(top = 8.dp))
        }
    }
}

@Composable
fun destinationLabel(ts: app.scai.settings.TransferSettings): String = when (ts.destination) {
    app.scai.settings.StorageDestination.GALLERY -> t("Gallery") + " · Pictures/${ts.albumName}"
    app.scai.settings.StorageDestination.SCAI_PRIVATE -> t("SCAI library (private)")
    app.scai.settings.StorageDestination.FOLDER -> t("Folder") + " · " + (ts.folderLabel ?: t("not chosen"))
} + " · " + t(when (ts.formatFilter) { app.scai.settings.FormatFilter.ALL -> "RAW + JPEG"; app.scai.settings.FormatFilter.JPEG_ONLY -> "JPEG only"; app.scai.settings.FormatFilter.RAW_ONLY -> "RAW only" }) +
    if (ts.size == app.scai.settings.TransferSize.OPTIMIZED_PREVIEW) " · " + t("Optimized preview") else " · " + t("Originals")

@Composable
private fun Stat(label: String, value: String, color: Color) {
    Column {
        AnimatedContent(value, transitionSpec = { (scaleIn(initialScale = 0.7f) + fadeIn()) togetherWith fadeOut() }, label = "stat") { v ->
            Text(v, style = ScaiType.title, color = color)
        }
        Text(label, style = ScaiType.caption, color = ScaiColors.TextTertiary)
    }
}

@Composable
private fun CaptureNotes(vm: AppViewModel) {
    val session by vm.session.collectAsState()
    val caps by vm.caps.collectAsState()
    val notes = buildList {
        when (session?.kind) {
            ConnectionKind.USB_PTP_REMOTE, ConnectionKind.WIFI_PTP_IP -> {
                add(t("Each capture is pulled from the camera as the original file (JPEG, HEIF, RAW or RAW+JPEG as set on the camera) and saved only after size and format verification."))
                add(t("Photos taken with the camera's own shutter button are also transferred while connected."))
                add(t("Movies cannot be transferred in PC Remote mode; they stay on the card. Switch the camera to MTP to import them with verification."))
            }
            ConnectionKind.WIFI_REMOTE_API -> {
                if (Capability.DIRECT_TRANSFER_ORIGINAL in caps) add(t("This camera sends the original-size JPEG after each shot."))
                else add(t("This camera only offers a reduced 2 MP postview over Wi-Fi; it is saved and clearly labelled. The original stays on the card."))
                add(t("RAW files cannot be transferred over the Wi-Fi Remote API (Sony limitation)."))
            }
            ConnectionKind.USB_MTP -> add(t("MTP mode: remote shutter is unavailable. New files written to the card while connected are imported automatically if Auto Transfer is on."))
            else -> {}
        }
    }
    if (session == null) {
        UnavailableNote(t("No camera connected. Connect over USB (PC Remote) for full-quality direct saving, or over Wi-Fi."))
    } else notes.forEach { UnavailableNote(it) }
}

@Suppress("unused") private val unusedArr = Arrangement.Center

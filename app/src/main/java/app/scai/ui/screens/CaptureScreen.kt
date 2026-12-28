package app.scai.ui.screens

import android.content.res.Configuration
import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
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
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.scai.core.ble.BleState
import app.scai.core.camera.Capability
import app.scai.core.camera.ConnectionKind
import app.scai.core.camera.MediaKind
import app.scai.core.camera.ModeKind
import app.scai.core.camera.PropId
import app.scai.core.camera.SessionEvent
import app.scai.core.camera.ValueTag
import app.scai.core.connection.LinkState
import app.scai.core.transfer.TransferState
import app.scai.settings.FormatFilter
import app.scai.settings.StorageDestination
import app.scai.settings.TransferSettings
import app.scai.settings.TransferSize
import app.scai.ui.AppViewModel
import app.scai.ui.FACTS
import app.scai.ui.HoldLiveView
import app.scai.ui.components.AdjustmentContent
import app.scai.ui.components.ButtonKind
import app.scai.ui.components.CameraPicture
import app.scai.ui.components.EmptyState
import app.scai.ui.components.GlassButton
import app.scai.ui.components.GlassCard
import app.scai.ui.components.GlassChip
import app.scai.ui.components.GlassDialog
import app.scai.ui.components.GlassIconButton
import app.scai.ui.components.GlassSegmented
import app.scai.ui.components.LiquidProgress
import app.scai.ui.components.ModeStrip
import app.scai.ui.components.ModeVariants
import app.scai.ui.components.OptionPicker
import app.scai.ui.components.PAGE_GAP
import app.scai.ui.components.PAGE_MARGIN
import app.scai.ui.components.Page
import app.scai.ui.components.PressableBox
import app.scai.ui.components.RecTally
import app.scai.ui.components.ScreenTitle
import app.scai.ui.components.StatusPill
import app.scai.ui.components.fadeUnderBars
import app.scai.ui.components.haptic
import app.scai.ui.components.keyAccess
import app.scai.ui.components.rise
import app.scai.ui.components.sides
import app.scai.ui.components.statusBarHeight
import app.scai.ui.glass.GlassKind
import app.scai.ui.glass.GlassSurface
import app.scai.ui.glass.focusMark
import app.scai.ui.glass.well
import app.scai.ui.icons.GlassIcon
import app.scai.ui.icons.Glyph
import app.scai.ui.icons.ScaiIcon
import app.scai.ui.fileSize
import app.scai.ui.cameraValue
import app.scai.ui.t
import app.scai.ui.theme.Appearance
import app.scai.ui.theme.DarkPalette
import app.scai.ui.theme.LocalScaiPalette
import app.scai.ui.theme.LocalScaiUi
import app.scai.ui.theme.Motion
import app.scai.ui.theme.ScaiColors
import app.scai.ui.theme.ScaiType
import app.scai.ui.theme.Tone
import kotlinx.coroutines.launch

@Composable
fun CaptureScreen(vm: AppViewModel, bars: PaddingValues, onOpenLibrary: () -> Unit, onConnect: () -> Unit) {
    HoldLiveView(vm)
    val link by vm.link.collectAsState()
    val ble by vm.graph.connection.ble.status.collectAsState()
    var video by rememberSaveable { mutableStateOf(false) }
    var timer by rememberSaveable { mutableIntStateOf(0) }
    val flash = remember { Animatable(0f) }
    val session by vm.session.collectAsState()
    LaunchedEffect(session) {
        session?.events?.collect { if (it is SessionEvent.ShutterReleased) { flash.snapTo(0.85f); flash.animateTo(0f, tween(260)) } }
    }
    if (link !is LinkState.Connected && ble.state != BleState.READY) {
        Page(bars) {
            ScreenTitle(t("Capture"), Modifier.rise(0))
            GlassCard(Modifier.rise(1)) {
                EmptyState(Glyph.Camera, t("No camera connected"), t("Connect your camera to take photos and record video from this phone.")) {
                    GlassButton(t("Connect a camera"), onConnect, Modifier.fillMaxWidth(), icon = Glyph.Connect, kind = ButtonKind.Primary)
                }
            }
            TransferStatusCard(vm)
        }
        return
    }
    val controls: @Composable ColumnScope.() -> Unit = {
        CaptureCard(vm, video, { video = it }, timer, { timer = it }, onOpenLibrary)
        TransferStatusCard(vm)
        CaptureNotes(vm)
    }
    if (LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE) {
        Row(
            Modifier.fillMaxSize().padding(bars.sides()).padding(start = 4.dp, end = PAGE_MARGIN, top = statusBarHeight() + 10.dp),
            horizontalArrangement = Arrangement.spacedBy(PAGE_GAP),
        ) {
            Preview(vm, Modifier.weight(1.4f).fillMaxHeight().padding(bottom = bars.calculateBottomPadding())) { flash.value }
            Column(Modifier.weight(1f).fillMaxHeight().fadeUnderBars(0.dp, bars).verticalScroll(rememberScrollState()).padding(bottom = bars.calculateBottomPadding()), verticalArrangement = Arrangement.spacedBy(PAGE_GAP), content = controls)
        }
    } else Page(bars) {
        ScreenTitle(t("Capture"))
        Preview(vm, Modifier.fillMaxWidth().aspectRatio(3f / 2f)) { flash.value }
        controls()
    }
}

/** Live picture with recording state, countdown and the shutter flash. Tap to focus. */
@Composable
private fun Preview(vm: AppViewModel, modifier: Modifier, flash: () -> Float) {
    val caps by vm.caps.collectAsState()
    val rec by vm.recording.collectAsState()
    val countdown by vm.countdown.collectAsState()
    Box(modifier.clip(RoundedCornerShape(26.dp))) {
        Appearance(DarkPalette) {
            CameraPicture(vm, Modifier.fillMaxSize(), if (Capability.TOUCH_AF in caps) ({ u, v -> vm.touchFocus(u, v) }) else null) {
                Text(t("The live picture appears here"), style = ScaiType.caption, color = ScaiColors.TextSecondary, textAlign = TextAlign.Center, modifier = Modifier.align(Alignment.Center).padding(24.dp))
            }
            if (rec.recording) GlassSurface(Modifier.align(Alignment.TopCenter).padding(10.dp), radius = 17.dp, kind = GlassKind.Overlay) { RecTally(rec, Modifier.padding(horizontal = 13.dp, vertical = 7.dp)) }
            val soft = Motion.gentle<Float>()
            AnimatedContent(countdown, Modifier.align(Alignment.Center), transitionSpec = { (scaleIn(soft, 1.5f) + fadeIn(Motion.fade())) togetherWith (scaleOut(soft, 0.7f) + fadeOut(Motion.fade())) }, label = "countdown") { n ->
                if (n > 0) Text("$n", style = ScaiType.hero.copy(fontSize = 112.sp, lineHeight = 120.sp, shadow = Shadow(Color.Black.copy(alpha = .6f), blurRadius = 24f)), color = Color.White,
                    modifier = Modifier.semantics { liveRegion = LiveRegionMode.Assertive })
            }
        }
        Canvas(Modifier.fillMaxSize()) { flash().let { if (it > 0f) drawRect(Color.White, alpha = it) } }
    }
}

@Composable
private fun CaptureCard(vm: AppViewModel, video: Boolean, setVideo: (Boolean) -> Unit, timer: Int, setTimer: (Int) -> Unit, onOpenLibrary: () -> Unit) {
    val caps by vm.caps.collectAsState()
    val link by vm.link.collectAsState()
    val ble by vm.graph.connection.ble.status.collectAsState()
    val capturing by vm.capturing.collectAsState()
    val bursting by vm.bursting.collectAsState()
    val rec by vm.recording.collectAsState()
    val props by vm.props.collectAsState()
    val items by vm.transfers.collectAsState()
    val scope = rememberCoroutineScope()
    val remote = vm.graph.connection.ble
    val bleOnly = link !is LinkState.Connected && ble.state == BleState.READY
    var picker by remember { mutableStateOf<PropId?>(null) }
    // Cameras without a mode dial choose their mode here. For the others the choice follows the dial, and can still be changed.
    val dial = vm.modeDial.collectAsState().value?.takeIf { it.changeable && link is LinkState.Connected }
    val modePending by vm.modePending.collectAsState()
    val rolls = ModeKind.current(props)?.rolls
    LaunchedEffect(rolls) { if (rolls != null && !rec.recording) setVideo(rolls) }

    GlassCard(padding = PaddingValues(16.dp), gap = 14.dp) {
        if (dial != null) ModeStrip(dial, modePending, vm::chooseMode, Modifier.align(Alignment.CenterHorizontally), onPicture = false)
        else GlassSegmented(listOf(t("Photo"), t("Video")), if (video) 1 else 0, { setVideo(it == 1) }, Modifier.widthIn(max = 250.dp).align(Alignment.CenterHorizontally))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            val last = items.firstOrNull { it.state == TransferState.SAVED }
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { LastCaptureThumb(vm, last?.destUri, last?.kind, onOpenLibrary) }
            ShutterButton(
                video = video, recording = rec.recording, busy = capturing,
                enabled = bleOnly || (if (video) Capability.MOVIE_RECORD else Capability.STILL_CAPTURE) in caps,
                onTap = {
                    when {
                        bleOnly && video -> scope.launch { remote.toggleRecord() }
                        bleOnly -> scope.launch { remote.shutter() }
                        video -> vm.toggleRecording()
                        else -> vm.capture(timer)
                    }
                },
                onHold = if (!video && Capability.CONTINUOUS_SHOOTING in caps) vm::continuous else null,
            )
            Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                if (!video && !bleOnly) GlassIconButton(Glyph.Timer, if (timer > 0) t("Self-timer: %d s", timer) else t("Self-timer"),
                    { setTimer(when (timer) { 0 -> 2; 2 -> 5; 5 -> 10; else -> 0 }) }, size = 48.dp, active = timer > 0, tone = Tone.Orange)
            }
        }
        if (dial != null) ModeVariants(dial, modePending, vm::chooseMode, Modifier.align(Alignment.CenterHorizontally), onPicture = false)
        val hints = buildList {
            if (video) return@buildList
            if (timer > 0) add(t("Self-timer: %d s", timer) to ScaiColors.Accent)
            if (bursting) add(t("Shooting continuously. Release to stop.") to ScaiColors.Bad)
            else if (Capability.CONTINUOUS_SHOOTING in caps) add(t("Hold the shutter to shoot continuously") to ScaiColors.TextTertiary)
            // Bracketing follows the camera's own drive mode, set with the chip below.
            props.firstOrNull { it.id == PropId.DRIVE_MODE }?.let { drive ->
                when (drive.currentTag) {
                    ValueTag.DRIVE_BRACKET_EXPOSURE -> if (drive.valueLabel.startsWith("Bracket C")) "Bracketing: one press takes the whole set" else "Bracketing: each press takes one frame of the set"
                    ValueTag.DRIVE_BRACKET_WB, ValueTag.DRIVE_BRACKET_DRO -> "Bracketing: one press saves three images"
                    else -> null
                }?.let { add(t(it) to ScaiColors.Info) }
            }
        }
        if (hints.isNotEmpty()) Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) {
            hints.forEach { (text, color) -> Text(text, style = ScaiType.caption, color = color, textAlign = TextAlign.Center) }
        }
        // Capture settings the camera itself reports; a lock marks what it does not let SCAI change now.
        val quick = QUICK_SETTINGS.mapNotNull { (id, icon) -> props.firstOrNull { it.id == id }?.let { it to icon } }
        if (quick.isNotEmpty()) FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            quick.forEach { (p, icon) ->
                val text = "${t(p.label)}: ${cameraValue(p.valueLabel)}"
                if (p.writable && p.options.isNotEmpty()) GlassChip(text, false, { picker = p.id }, icon = icon) else StatusPill(text, ScaiColors.TextSecondary, icon = Glyph.Lock)
            }
        }
        if (bleOnly) StatusPill(t("Bluetooth remote: shutter and record only, no picture or files"), ScaiColors.Info, Modifier.align(Alignment.CenterHorizontally), icon = Glyph.Bluetooth)
    }

    val controls by vm.photoControls.collectAsState()
    val pending by vm.controlPending.collectAsState()
    val feedback by vm.controlFeedback.collectAsState()
    picker?.let { id ->
        // Settings with a photography control (drive mode…) use the same content as the Live View panel, so
        // read-only states, the camera's confirmation and the grouping behave alike.
        val c = controls.firstOrNull { it.setting.propId == id }
        if (c != null) GlassDialog({ picker = null }, padding = 18.dp, gap = 12.dp, scroll = false) {
            AdjustmentContent(c, c.code in pending, feedback[c.code], PhotoControlActions(step = vm::stepControl, select = vm::selectControl, auto = vm::setControlAuto), onClose = { picker = null })
        } else props.firstOrNull { it.id == id }?.let { p ->
            OptionPicker(t(p.label), p.options.map { it.key to cameraValue(it.label) }, p.currentKey, { k -> vm.setProperty(p, k); picker = null }, { picker = null })
        }
    }
}

private val QUICK_SETTINGS = listOf(
    PropId.DRIVE_MODE to Glyph.Burst, PropId.IMAGE_QUALITY to Glyph.Raw, PropId.SHOOT_MODE to Glyph.Camera, PropId.SAVE_DESTINATION to Glyph.Phone,
    PropId.POSTVIEW_SIZE to Glyph.Image, PropId.MOVIE_FORMAT to Glyph.Video, PropId.MOVIE_QUALITY to Glyph.Video,
)

private val PhotoCore = listOf(Color.White, Color(0xFFF1F4FD), Color(0xFFCBD3E6))
private val VideoCore = listOf(Color(0xFFFF8A80), Color(0xFFFF453A), Color(0xFFC9281E))

/**
 * Shutter and record button. The core turns from the photo disc into the record disc and, while recording, into a square.
 * [onHold] shoots while the finger stays down; without it a long touch is a normal one. The release always reaches the camera,
 * also when the button goes away under the finger, for example because the phone is turned.
 */
@Composable
internal fun ShutterButton(video: Boolean, recording: Boolean, busy: Boolean, enabled: Boolean, onTap: () -> Unit, onHold: ((Boolean) -> Unit)? = null, buttonSize: Dp = 84.dp) {
    val tap = haptic()
    var pressed by remember { mutableStateOf(false) }
    // Ends the running burst. Kept from the press on: the camera may stop offering bursts while one runs.
    var release by remember { mutableStateOf<(() -> Unit)?>(null) }
    val doTap by rememberUpdatedState(onTap)
    val doHold by rememberUpdatedState(onHold)
    val red by animateFloatAsState(if (video) 1f else 0f, Motion.fade(), label = "red")
    val corner by animateFloatAsState(if (recording) .24f else .5f, Motion.bouncy(), label = "corner")
    val core by animateFloatAsState(when { recording -> .5f; pressed -> .86f; busy -> .92f; else -> 1f }, if (pressed) Motion.press() else Motion.bouncy(), label = "core")
    val reduce = LocalScaiUi.current.reduceMotion
    val p = LocalScaiPalette.current
    val ringColor = if (p.dark) Color.White.copy(alpha = .92f) else p.ink.copy(alpha = .82f)
    // One ring runs outwards per press: the press was taken. Nothing loops here.
    val ripple = remember { Animatable(1f) }
    val turn = remember { Animatable(0f) }
    LaunchedEffect(busy, reduce) { if (busy && !reduce) while (true) { turn.snapTo(0f); turn.animateTo(360f, tween(900, easing = androidx.compose.animation.core.LinearEasing)) } }
    val scope = rememberCoroutineScope()
    fun pulse() { if (!reduce) scope.launch { ripple.snapTo(0f); ripple.animateTo(1f, tween(420)) } }
    val label = t(if (!video) "Shutter button" else if (recording) "Stop recording" else "Start recording")
    val src = remember { MutableInteractionSource() }
    val canHold = onHold != null || release != null
    Box(
        Modifier.size(buttonSize).graphicsLayer { alpha = if (enabled) 1f else .38f }
            .focusMark(src).keyAccess(src, enabled, onClick = { tap(); pulse(); doTap() }) { pressed = it }
            .semantics(mergeDescendants = true) { contentDescription = label; role = Role.Button; if (enabled) onClick { doTap(); true } else disabled() }
            .pointerInput(enabled, canHold) {
                if (!enabled) return@pointerInput
                detectTapGestures(
                    onPress = {
                        try { pressed = true; tryAwaitRelease() } finally {
                            pressed = false
                            release?.let { release = null; it() }
                        }
                    },
                    onTap = { tap(); pulse(); doTap() },
                    onLongPress = if (canHold) { { doHold?.let { hold -> tap(); pulse(); release = { hold(false) }; hold(true) } } } else null,
                )
            },
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val r = size.minDimension / 2; val w = (buttonSize.toPx() * .036f).coerceAtLeast(2.5.dp.toPx())
            val run = ripple.value
            if (run < 1f) drawCircle((if (video) VideoCore[1] else ringColor).copy(alpha = (1f - run) * .55f), r * (1f + .32f * run), style = Stroke((2.dp.toPx() * (1f - run)).coerceAtLeast(.5f)))
            drawCircle(if (p.dark) Color.White.copy(alpha = .10f) else Color.White, r - w)
            drawCircle(ringColor, r - w / 2, style = Stroke(w))
            val s = (size.minDimension - w * 2 - buttonSize.toPx() * .10f) * core
            val at = Offset((size.width - s) / 2, (size.height - s) / 2)
            fun fill(c: List<Color>) = Brush.radialGradient(0f to c[0], .52f to c[1], 1f to c[2], center = at + Offset(s * .36f, s * .26f), radius = s * .78f)
            if (red < 1f) drawRoundRect(fill(PhotoCore), at, Size(s, s), CornerRadius(s * corner))
            if (red > 0f) drawRoundRect(fill(VideoCore), at, Size(s, s), CornerRadius(s * corner), alpha = red)
            if (busy) drawArc(p.accent, turn.value - 90f, if (reduce) 360f else 110f, false, Offset(w / 2, w / 2), Size(size.width - w, size.height - w), style = Stroke(w))
        }
    }
}

@Composable
internal fun LastCaptureThumb(vm: AppViewModel, uri: String?, kind: MediaKind?, onOpen: () -> Unit, size: Dp = 56.dp, ground: Color = Color.Transparent) {
    var bmp by remember(uri) { mutableStateOf<Bitmap?>(null) }
    // Same thumbnails as the library: a RAW file shows its embedded preview.
    LaunchedEffect(uri) { bmp = uri?.let { u -> vm.thumbnail(Uri.parse(u), kind) } }
    val name = if (uri != null) t("Last photo. Open the library.") else t("Open the library")
    PressableBox(onOpen, Modifier.size(size).semantics { contentDescription = name }, radius = 16.dp) {
        AnimatedContent(bmp, Modifier.fillMaxSize().background(ground, RoundedCornerShape(16.dp)).well(16.dp), transitionSpec = { (scaleIn(Motion.plain(), .7f) + fadeIn(Motion.fade())) togetherWith fadeOut(Motion.fade()) }, contentAlignment = Alignment.Center, label = "thumb") { b ->
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                if (b != null) Image(b.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) else ScaiIcon(Glyph.Library, null, tint = ScaiColors.TextSecondary)
            }
        }
    }
}

/** What SCAI is saving right now: destination, counters and the file in progress. */
@Composable
fun TransferStatusCard(vm: AppViewModel) {
    val sum by vm.transferSummary.collectAsState()
    val settings by vm.settings.collectAsState()
    val ts = settings.transfer
    GlassCard(padding = PaddingValues(16.dp), gap = 14.dp) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            GlassIcon(Glyph.Sync, tone = if (ts.autoTransfer) Tone.Green else Tone.Neutral)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(t(if (ts.autoTransfer) "Saves to this phone automatically" else "Automatic saving is off"), style = ScaiType.headline, color = ScaiColors.TextPrimary)
                Text(destinationLabel(ts), style = ScaiType.caption, color = ScaiColors.TextSecondary, maxLines = 4, overflow = TextOverflow.Ellipsis)
            }
            GlassIconButton(if (ts.paused) Glyph.Play else Glyph.Pause, t(if (ts.paused) "Resume saving" else "Pause saving"), { vm.graph.transfers.setPaused(!ts.paused) }, active = ts.paused, tone = Tone.Orange)
        }
        // Two rows with large text, so that no name is cut short.
        val inRow = if (LocalDensity.current.fontScale < 1.35f) 4 else 2
        listOf(
            Triple("Saved", sum.savedThisSession, ScaiColors.Good), Triple("Copying", sum.active, ScaiColors.Info),
            Triple("Waiting", sum.queued, ScaiColors.TextPrimary), Triple("Failed", sum.failed, if (sum.failed > 0) ScaiColors.Bad else ScaiColors.TextTertiary),
        ).chunked(inRow).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { row.forEach { (name, count, color) -> Counter(t(name), count, color, Modifier.weight(1f)) } }
        }
        AnimatedVisibility(sum.currentName != null) {
            // Keeps the last name while the row folds away.
            val name = remember { mutableStateOf("") }.also { s -> sum.currentName?.let { s.value = it } }.value
            Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(name, style = ScaiType.caption, color = ScaiColors.TextSecondary, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text("${fileSize(sum.bytesPerSecond)}/s", style = ScaiType.mono, color = ScaiColors.TextSecondary)
                }
                LiquidProgress(sum.currentProgress)
            }
        }
        if (ts.paused) Text(t("Paused. Files from the card wait; photos you take with SCAI are still saved."), style = ScaiType.caption, color = ScaiColors.Warn)
    }
}

@Composable
private fun Counter(label: String, value: Int, color: Color, modifier: Modifier) = Column(modifier.semantics(mergeDescendants = true) {}) {
    AnimatedContent(value, transitionSpec = { (scaleIn(Motion.plain(), .8f) + fadeIn(Motion.fade())) togetherWith fadeOut(Motion.press()) }, label = "counter") { v -> Text("$v", style = ScaiType.title, color = color) }
    Text(label, style = ScaiType.caption, color = ScaiColors.TextTertiary, maxLines = 1, overflow = TextOverflow.Ellipsis)
}

@Composable
fun destinationLabel(ts: TransferSettings): String = listOf(
    when (ts.destination) {
        StorageDestination.GALLERY -> t("Gallery") + " (Pictures/${ts.albumName})"
        StorageDestination.SCAI_PRIVATE -> t("Only in SCAI")
        StorageDestination.FOLDER -> ts.folderLabel ?: t("No folder chosen")
    },
    t(when (ts.formatFilter) { FormatFilter.ALL -> "RAW + JPEG"; FormatFilter.JPEG_ONLY -> "JPEG only"; FormatFilter.RAW_ONLY -> "RAW only" }),
    t(if (ts.size == TransferSize.OPTIMIZED_PREVIEW) "Small copy" else "Original file"),
).joinToString(FACTS)

/** What this connection can and cannot do with new photos. */
@Composable
private fun CaptureNotes(vm: AppViewModel) {
    val session by vm.session.collectAsState()
    val caps by vm.caps.collectAsState()
    val notes = when (session?.kind) {
        ConnectionKind.USB_PTP_REMOTE, ConnectionKind.WIFI_PTP_IP -> listOf(
            "Photos arrive as original files (JPEG, HEIF, RAW or RAW + JPEG, as set on the camera). SCAI keeps a file only after checking its size and format.",
            "Photos you take with the camera's own button are saved too while it is connected.",
            "Movies stay on the memory card in this mode. To copy them, set the camera's USB mode to MTP and open Library.",
        )
        ConnectionKind.WIFI_REMOTE_API -> listOf(
            if (Capability.DIRECT_TRANSFER_ORIGINAL in caps) "This camera sends the full-size JPEG after each photo." else "Over Wi-Fi this camera only sends a small 2 MP copy, marked as such. The original stays on the memory card.",
            "RAW files cannot be sent over this Wi-Fi connection. This is a limit of the camera.",
        )
        ConnectionKind.USB_MTP -> listOf("In MTP mode SCAI cannot release the shutter. New files on the memory card are copied to this phone if automatic saving is on.")
        else -> emptyList()
    }
    if (notes.isEmpty()) return
    GlassCard(padding = PaddingValues(16.dp), gap = 10.dp) {
        notes.forEach { n ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ScaiIcon(Glyph.Info, null, Modifier.size(18.dp), tint = ScaiColors.TextTertiary)
                Text(t(n), style = ScaiType.caption, color = ScaiColors.TextSecondary)
            }
        }
    }
}

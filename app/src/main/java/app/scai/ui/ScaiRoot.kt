package app.scai.ui

import android.Manifest
import android.content.res.Configuration
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import app.scai.AppGraph
import app.scai.core.camera.MediaKind
import app.scai.core.connection.LinkState
import app.scai.core.transfer.TransferRecord
import app.scai.ui.components.haptic
import app.scai.ui.glass.AmbientBackground
import app.scai.ui.glass.GlassBackdropHost
import app.scai.ui.glass.GlassSurface
import app.scai.ui.glass.GlassTone
import app.scai.ui.glass.LocalGlassBackdrop
import app.scai.ui.screens.CaptureScreen
import app.scai.ui.screens.ConnectScreen
import app.scai.ui.screens.ControlScreen
import app.scai.ui.screens.LibraryScreen
import app.scai.ui.screens.MonitorScreen
import app.scai.ui.screens.SettingsScreen
import app.scai.ui.theme.LocalScaiUi
import app.scai.ui.theme.Motion
import app.scai.ui.theme.ScaiColors
import app.scai.ui.theme.ScaiTheme
import app.scai.ui.theme.ScaiType
import app.scai.ui.theme.ScaiUi
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

enum class Tab(val label: String, val icon: ImageVector) {
    MONITOR("Monitor", Icons.Rounded.Videocam),
    CONTROL("Control", Icons.Rounded.Tune),
    CAPTURE("Capture", Icons.Rounded.CameraAlt),
    LIBRARY("Library", Icons.Rounded.PhotoLibrary),
    CONNECT("Connect", Icons.Rounded.Link),
    SETTINGS("Settings", Icons.Rounded.Settings),
}

@Composable
fun ScaiRoot(graph: AppGraph, onLanguageChanged: () -> Unit) {
    // Explicit factory bound to this Application: the default AndroidViewModelFactory is a
    // process-wide singleton that keeps the first Application it saw.
    val app = LocalContext.current.applicationContext as android.app.Application
    val vm: AppViewModel = viewModel(factory = androidx.lifecycle.viewmodel.viewModelFactory {
        addInitializer(AppViewModel::class) { AppViewModel(app) }
    })
    val settings by vm.settings.collectAsState()
    val ui = ScaiUi(settings.ui.reduceMotion, settings.ui.reduceTransparency, settings.ui.glassIntensity, settings.ui.haptics)
    val lang = I18n.resolve(settings.language)

    CompositionLocalProvider(LocalLanguage provides lang) {
        ScaiTheme(ui) {
            val link by vm.link.collectAsState()
            var tab by rememberSaveable { mutableStateOf(Tab.CONNECT) }
            var immersive by rememberSaveable { mutableStateOf(false) }
            // Open on Monitor once a camera is connected; stay on Connect otherwise.
            LaunchedEffect(link is LinkState.Connected) { if (link is LinkState.Connected && tab == Tab.CONNECT) tab = Tab.MONITOR }
            if (immersive && tab != Tab.MONITOR) immersive = false

            val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
            LaunchedEffect(Unit) { if (Build.VERSION.SDK_INT >= 33) notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) }

            val landscape = LocalConfiguration.current.orientation == Configuration.ORIENTATION_LANDSCAPE
            val accent = when {
                vm.status.collectAsState().value.recording -> ScaiColors.Rec
                link is LinkState.Connected -> Color(0xFF2F6BFF)
                // Neutral when idle: red is reserved for the recording tally.
                else -> Color(0xFF4A4A57)
            }

            Box(Modifier.fillMaxSize().background(ScaiColors.Black)) {
                GlassBackdropHost(
                    Modifier.fillMaxSize(),
                    backdrop = {
                        AmbientBackground(accent = accent)
                        // Screens draw glass relative to their own backdrops, never the root one.
                        CompositionLocalProvider(LocalGlassBackdrop provides null) {
                            AnimatedContent(
                                targetState = tab,
                                transitionSpec = {
                                    // Shared-axis motion: the new screen comes from the side of the tab
                                    // that was chosen (tab bar order), so navigation has a direction.
                                    val forward = targetState.ordinal > initialState.ordinal
                                    val dir = if (forward) 1 else -1
                                    if (ui.reduceMotion) fadeIn(spring()) togetherWith fadeOut(spring())
                                    else if (landscape) (fadeIn(spring(stiffness = Spring.StiffnessMediumLow)) +
                                        slideInVertically(spring(0.86f, Spring.StiffnessMediumLow)) { h -> dir * h / 14 }) togetherWith
                                        (fadeOut(spring(stiffness = Spring.StiffnessMedium)) + slideOutVertically(spring(stiffness = Spring.StiffnessMedium)) { h -> -dir * h / 20 })
                                    else (fadeIn(spring(stiffness = Spring.StiffnessMediumLow)) +
                                        slideInHorizontally(spring(0.86f, Spring.StiffnessMediumLow)) { w -> dir * w / 10 } +
                                        scaleIn(spring(0.85f, Spring.StiffnessMediumLow), initialScale = 0.985f)) togetherWith
                                        (fadeOut(spring(stiffness = Spring.StiffnessMedium)) + slideOutHorizontally(spring(stiffness = Spring.StiffnessMedium)) { w -> -dir * w / 16 })
                                },
                                label = "tabs",
                                modifier = Modifier.fillMaxSize(),
                            ) { current ->
                                val contentPad = if (immersive) Modifier else if (landscape) Modifier.padding(start = 92.dp) else Modifier.padding(bottom = 96.dp)
                                Box(Modifier.fillMaxSize()) {
                                    when (current) {
                                        Tab.MONITOR -> MonitorScreen(vm, immersive, onImmersive = { immersive = it }, contentPadding = contentPad)
                                        Tab.CONTROL -> ControlScreen(vm, contentPad)
                                        Tab.CAPTURE -> CaptureScreen(vm, contentPad, onOpenLibrary = { tab = Tab.LIBRARY })
                                        Tab.LIBRARY -> LibraryScreen(vm, contentPad)
                                        Tab.CONNECT -> ConnectScreen(vm, contentPad)
                                        Tab.SETTINGS -> SettingsScreen(vm, contentPad, onLanguageChanged)
                                    }
                                }
                            }
                        }
                    },
                ) {
                    AnimatedVisibility(
                        visible = !immersive,
                        enter = if (landscape) slideInHorizontally(Motion.plain()) { -it } + fadeIn() else slideInVertically(Motion.plain()) { it } + fadeIn(),
                        exit = if (landscape) slideOutHorizontally(Motion.plain()) { -it } + fadeOut() else slideOutVertically(Motion.plain()) { it } + fadeOut(),
                        modifier = Modifier.align(if (landscape) Alignment.CenterStart else Alignment.BottomCenter),
                    ) {
                        TabBar(tab, link, vertical = landscape) { tab = it }
                    }
                    ToastHost(vm, Modifier.align(Alignment.TopCenter))
                    CaptureConfirmation(vm, Modifier.align(if (landscape) Alignment.TopEnd else Alignment.TopCenter))
                }
            }
        }
    }
}

/** Floating glass tab bar; the selection droplet stretches with its velocity as it travels. */
@Composable
private fun TabBar(selected: Tab, link: LinkState, vertical: Boolean, onSelect: (Tab) -> Unit) {
    val tabs = Tab.entries
    val idx = tabs.indexOf(selected)
    val pos = remember { Animatable(idx.toFloat()) }
    val reduce = LocalScaiUi.current.reduceMotion
    LaunchedEffect(idx) {
        if (reduce) pos.snapTo(idx.toFloat()) else pos.animateTo(idx.toFloat(), spring(0.72f, 420f))
    }
    val stretch = (1f + kotlin.math.abs(pos.velocity) * 0.06f).coerceAtMost(1.6f)
    val item = 54.dp
    val tap = haptic()
    val inset = if (vertical) Modifier.windowInsetsPadding(WindowInsets.safeDrawing).padding(start = 10.dp)
    else Modifier.windowInsetsPadding(WindowInsets.navigationBars).padding(bottom = 12.dp)
    GlassSurface(
        inset.then(if (vertical) Modifier.width(item + 12.dp) else Modifier.height(item + 12.dp)),
        shape = RoundedCornerShape(33.dp), tone = GlassTone.Regular, elevation = 24.dp,
    ) {
        Box(Modifier.padding(6.dp)) {
            // Droplet indicator
            Box(
                Modifier
                    .then(if (vertical) Modifier.offset(y = item * pos.value) else Modifier.offset(x = item * pos.value))
                    .size(item)
                    .graphicsLayer {
                        // Liquid droplet: stretch along the travel axis, squash across it (volume-preserving feel).
                        val across = 1f / kotlin.math.sqrt(stretch)
                        if (vertical) { scaleY = stretch; scaleX = across } else { scaleX = stretch; scaleY = across }
                    }
                    .clip(RoundedCornerShape(27.dp))
                    .background(Color.White.copy(alpha = 0.16f)),
            )
            val content: @Composable (Tab, Int) -> Unit = { t, i ->
                val sel = i == idx
                val dot = t == Tab.CONNECT && (link is LinkState.Connected || link is LinkState.Reconnecting)
                Box(
                    Modifier.size(item).clip(RoundedCornerShape(27.dp))
                        .clickable(remember { MutableInteractionSource() }, null, role = Role.Tab) { if (!sel) { tap(); onSelect(t) } }
                        .semantics { this.selected = sel; contentDescription = t.label },
                    contentAlignment = Alignment.Center,
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(t.icon, null, Modifier.size(22.dp), tint = if (sel) Color.White else ScaiColors.TextSecondary)
                        Text(t(t.label), style = ScaiType.label.copy(letterSpacing = 0.sp()), color = if (sel) Color.White else ScaiColors.TextTertiary, maxLines = 1, overflow = TextOverflow.Clip)
                    }
                    if (dot) Box(Modifier.align(Alignment.TopEnd).padding(10.dp).size(7.dp).clip(CircleShape)
                        .background(if (link is LinkState.Connected) ScaiColors.Good else ScaiColors.Warn))
                }
            }
            if (vertical) Column { tabs.forEachIndexed { i, t -> content(t, i) } }
            else Row { tabs.forEachIndexed { i, t -> content(t, i) } }
        }
    }
}

private fun Int.sp() = androidx.compose.ui.unit.TextUnit(this.toFloat(), androidx.compose.ui.unit.TextUnitType.Sp)

@Composable
private fun ToastHost(vm: AppViewModel, modifier: Modifier) {
    var msg by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) {
        vm.toasts.collect { m -> msg = m; delay(3200); if (msg == m) msg = null }
    }
    AnimatedVisibility(msg != null, modifier.windowInsetsPadding(WindowInsets.statusBars).padding(top = 8.dp, start = 16.dp, end = 16.dp),
        enter = slideInVertically(Motion.plain()) { -it } + fadeIn(), exit = slideOutVertically(Motion.plain()) { -it } + fadeOut()) {
        GlassSurface(Modifier.widthIn(max = 520.dp).clickable { msg = null }, shape = RoundedCornerShape(22.dp), tone = GlassTone.Thick) {
            Text(t(msg ?: ""), style = ScaiType.body, color = ScaiColors.TextPrimary, modifier = Modifier.padding(horizontal = 18.dp, vertical = 12.dp))
        }
    }
}

/** Confirms a verified save with a thumbnail; appears only after the file is published. */
@Composable
private fun CaptureConfirmation(vm: AppViewModel, modifier: Modifier) {
    var rec by remember { mutableStateOf<TransferRecord?>(null) }
    var thumb by remember { mutableStateOf<android.graphics.Bitmap?>(null) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) {
        vm.captured.collect { fb ->
            val r = fb.record ?: return@collect
            rec = r; thumb = null
            scope.launch {
                thumb = r.destUri?.let { vm.thumbnail(android.net.Uri.parse(it), r.kind) }
            }
            delay(3500)
            if (rec?.id == r.id) rec = null
        }
    }
    AnimatedVisibility(rec != null, modifier.windowInsetsPadding(WindowInsets.statusBars).padding(top = 64.dp, start = 16.dp, end = 16.dp),
        enter = slideInVertically(Motion.bouncy()) { -it / 2 } + fadeIn() + scaleIn(initialScale = 0.9f),
        exit = fadeOut() + scaleOut(targetScale = 0.95f)) {
        val r = rec
        GlassSurface(Modifier.widthIn(max = 420.dp), shape = RoundedCornerShape(24.dp), tone = GlassTone.Thick) {
            Row(Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(52.dp).clip(RoundedCornerShape(14.dp)).background(Color.White.copy(alpha = 0.08f)), contentAlignment = Alignment.Center) {
                    thumb?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
                        ?: Icon(if (r?.kind == MediaKind.VIDEO) Icons.Rounded.Videocam else Icons.Rounded.CameraAlt, null, tint = ScaiColors.TextSecondary)
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f, fill = false)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.CheckCircle, null, Modifier.size(16.dp), tint = ScaiColors.Good)
                        Spacer(Modifier.width(6.dp))
                        Text(t("Saved & verified"), style = ScaiType.headline, color = ScaiColors.TextPrimary)
                    }
                    Text("${r?.savedName ?: r?.name} · ${app.scai.core.media.LocalMediaRepository.formatBytes(r?.bytes ?: 0)}", style = ScaiType.caption, color = ScaiColors.TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(r?.destLabel ?: "", style = ScaiType.caption, color = ScaiColors.TextTertiary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (r?.reducedPostview == true) Text(t("Reduced postview — original stays on the card"), style = ScaiType.caption, color = ScaiColors.Warn)
                }
                Spacer(Modifier.width(6.dp))
            }
        }
    }
}

@Suppress("unused") private val unusedArrangement = Arrangement.Center
@Suppress("unused") private fun unusedFill() = Modifier.fillMaxWidth()

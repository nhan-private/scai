package app.scai.ui

import android.Manifest
import android.content.res.Configuration
import android.graphics.Bitmap
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import androidx.activity.compose.BackHandler
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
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
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import app.scai.AppGraph
import app.scai.core.camera.MediaKind
import app.scai.core.connection.LinkState
import app.scai.core.transfer.CameraSessionService
import app.scai.core.transfer.TransferRecord
import app.scai.domain.FrameSaving
import app.scai.settings.ThemeMode
import app.scai.ui.components.haptic
import app.scai.ui.components.sharedTextSize
import app.scai.ui.glass.GlassBackdropHost
import app.scai.ui.glass.GlassKind
import app.scai.ui.glass.GlassSurface
import app.scai.ui.glass.LocalGlassBackdrop
import app.scai.ui.glass.SurfaceLook
import app.scai.ui.glass.Wallpaper
import app.scai.ui.glass.clearer
import app.scai.ui.glass.focusMark
import app.scai.ui.glass.surface
import app.scai.ui.glass.tabInk
import app.scai.ui.icons.GlassIcon
import app.scai.ui.icons.Glyph
import app.scai.ui.icons.IconShape
import app.scai.ui.icons.ScaiIcon
import app.scai.ui.screens.CaptureScreen
import app.scai.ui.screens.ConnectScreen
import app.scai.ui.screens.ControlScreen
import app.scai.ui.screens.FrameEditorHost
import app.scai.ui.screens.LibraryScreen
import app.scai.ui.screens.MonitorScreen
import app.scai.ui.screens.SettingsScreen
import app.scai.ui.theme.Appearance
import app.scai.ui.theme.DarkPalette
import app.scai.ui.theme.LocalScaiPalette
import app.scai.ui.theme.LocalScaiUi
import app.scai.ui.theme.Motion
import app.scai.ui.theme.ScaiTheme
import app.scai.ui.theme.ScaiType
import app.scai.ui.theme.ScaiUi
import app.scai.ui.theme.Tokens
import app.scai.ui.theme.Tone
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume
import kotlin.math.abs
import kotlin.math.sqrt

enum class Tab(val label: String, val icon: Glyph) {
    MONITOR("Monitor", Glyph.Monitor),
    CONTROL("Control", Glyph.Sliders),
    CAPTURE("Capture", Glyph.Camera),
    LIBRARY("Library", Glyph.Library),
    CONNECT("Connect", Glyph.Connect),
    SETTINGS("Settings", Glyph.Settings),
}

private val BAR_HEIGHT = 66.dp
private val RAIL_WIDTH = 60.dp
private val BAR_MARGIN = 12.dp
/** Windows lower than this (dp) get the tab bar at the side. Phones held upright are at least 480 dp high. */
private const val LOW_WINDOW = 480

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
    val dark = when (settings.ui.theme) { ThemeMode.SYSTEM -> isSystemInDarkTheme(); ThemeMode.DARK -> true; ThemeMode.LIGHT -> false }

    CompositionLocalProvider(LocalLanguage provides I18n.resolve(settings.language)) {
        AppearanceFade(dark) { shownDark -> ScaiTheme(ui, shownDark) { ScaiContent(vm, shownDark, onLanguageChanged) } }
    }
}

@Composable
private fun ScaiContent(vm: AppViewModel, dark: Boolean, onLanguageChanged: () -> Unit) {
    val link by vm.link.collectAsState()
    var tab by rememberSaveable { mutableStateOf(Tab.CONNECT) }
    var immersive by rememberSaveable { mutableStateOf(false) }
    // Open on Monitor once a camera is connected; stay on Connect otherwise.
    LaunchedEffect(link is LinkState.Connected) { if (link is LinkState.Connected && tab == Tab.CONNECT) tab = Tab.MONITOR }
    if (immersive && tab != Tab.MONITOR) immersive = false
    // Back first leaves full screen, then returns to the main page, and only from there leaves the app: a stray swipe
    // from the edge must not end the monitoring. Screens put their own steps before these, such as closing a panel.
    val main = if (link is LinkState.Connected || link.recovering) Tab.MONITOR else Tab.CONNECT
    BackHandler(enabled = immersive || tab != main) { if (immersive) immersive = false else tab = main }

    // Asked when there is something to tell for the first time: a camera is connected, whose files are saved in the background, or a framed video is being written.
    var notifAsked by rememberSaveable { mutableStateOf(false) }
    val notifLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { if (it) CameraSessionService.showAgain() }
    LaunchedEffect(Unit) {
        if (notifAsked || Build.VERSION.SDK_INT < 33) return@LaunchedEffect
        combine(vm.link, vm.graph.frames.saving) { link, saving -> link is LinkState.Connected || (saving as? FrameSaving.Working)?.part != null }.first { it }
        notifAsked = true; notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    // Live view stays on black in both appearances: a bright surround changes how exposure and colour are judged.
    val darkPage = dark || tab == Tab.MONITOR
    SystemBarIcons(light = darkPage)
    val palette = if (darkPage) DarkPalette else LocalScaiPalette.current

    // Also in low windows such as split screen, where a bar at the bottom would cover what little there is.
    val rail = LocalConfiguration.current.let { it.orientation == Configuration.ORIENTATION_LANDSCAPE || it.screenHeightDp < LOW_WINDOW }
    val nav = WindowInsets.navigationBars.asPaddingValues()
    val safe = WindowInsets.safeDrawing.asPaddingValues(); val direction = LocalLayoutDirection.current
    val bars = when {
        immersive -> PaddingValues()
        rail -> PaddingValues(start = safe.calculateStartPadding(direction) + RAIL_WIDTH + 20.dp, end = safe.calculateEndPadding(direction), bottom = nav.calculateBottomPadding() + 12.dp)
        else -> PaddingValues(bottom = nav.calculateBottomPadding() + BAR_HEIGHT + BAR_MARGIN + 12.dp)
    }

    GlassBackdropHost(
        Modifier.fillMaxSize(),
        luminance = if (darkPage) .2f else .9f,
        backdrop = {
            if (tab == Tab.MONITOR) Box(Modifier.fillMaxSize().background(Color.Black)) else Wallpaper()
            // Screens draw glass relative to their own backdrops, never the root one.
            CompositionLocalProvider(LocalGlassBackdrop provides null) {
                AnimatedContent(tab, Modifier.fillMaxSize(), transitionSpec = { fadeIn(Motion.fade()) togetherWith fadeOut(Motion.press()) }, label = "tabs") { current ->
                    Box(Modifier.fillMaxSize()) {
                        when (current) {
                            Tab.MONITOR -> Appearance(DarkPalette) { MonitorScreen(vm, immersive, onImmersive = { immersive = it }, bars = bars, onOpenLibrary = { tab = Tab.LIBRARY }, onConnect = { tab = Tab.CONNECT }) }
                            Tab.CONTROL -> ControlScreen(vm, bars, onConnect = { tab = Tab.CONNECT })
                            Tab.CAPTURE -> CaptureScreen(vm, bars, onOpenLibrary = { tab = Tab.LIBRARY }, onConnect = { tab = Tab.CONNECT })
                            Tab.LIBRARY -> LibraryScreen(vm, bars, onConnect = { tab = Tab.CONNECT })
                            Tab.CONNECT -> ConnectScreen(vm, bars, onOpenMonitor = { tab = Tab.MONITOR }, onOpenLibrary = { tab = Tab.LIBRARY })
                            Tab.SETTINGS -> SettingsScreen(vm, bars, onLanguageChanged)
                        }
                    }
                }
            }
        },
    ) {
        AnimatedVisibility(
            visible = !immersive,
            enter = (if (rail) slideInHorizontally(Motion.plain()) { -it } else slideInVertically(Motion.plain()) { it }) + fadeIn(Motion.fade()),
            exit = (if (rail) slideOutHorizontally(Motion.plain()) { -it } else slideOutVertically(Motion.plain()) { it }) + fadeOut(Motion.fade()),
            modifier = Modifier.align(if (rail) Alignment.CenterStart else Alignment.BottomCenter),
        ) { Appearance(palette) { TabBar(tab, link, vertical = rail, blur = tab != Tab.MONITOR) { tab = it } } }
        Column(Modifier.align(Alignment.TopCenter).windowInsetsPadding(WindowInsets.statusBars.union(WindowInsets.displayCutout)).padding(top = 6.dp, start = 16.dp, end = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            // The island is black glass in both appearances, like the camera cut-out it sits under.
            Appearance(DarkPalette) { ToastHost(vm); CaptureConfirmation(vm) }
        }
    }
    FrameEditorHost(vm)
}

// ------------------------------------------------------------------------------------------------ appearance

/** Status and navigation bar icons that stay readable on the current page. */
@Composable
private fun SystemBarIcons(light: Boolean) {
    val window = LocalActivity.current?.window ?: return
    SideEffect {
        WindowCompat.getInsetsController(window, window.decorView).run { isAppearanceLightStatusBars = !light; isAppearanceLightNavigationBars = !light }
    }
}

/**
 * Changes the appearance in one cross-fade: a picture of the old window fades out over the new one. Animating
 * every colour instead would recompose the whole app for each frame. Without the picture the change is immediate.
 */
@Composable
private fun AppearanceFade(dark: Boolean, content: @Composable (Boolean) -> Unit) {
    val activity = LocalActivity.current
    var shown by remember { mutableStateOf(dark) }
    var before by remember { mutableStateOf<ImageBitmap?>(null) }
    val alpha = remember { Animatable(0f) }
    LaunchedEffect(dark) {
        if (dark == shown) return@LaunchedEffect
        before = activity?.let { a -> withTimeoutOrNull(250) { a.picture() } }
        alpha.snapTo(1f)
        shown = dark
        if (before != null) {
            withFrameNanos { }; withFrameNanos { }
            alpha.animateTo(0f, Motion.theme())
            before = null
        }
    }
    Box(Modifier.fillMaxSize()) {
        content(shown)
        before?.let { Image(it, null, Modifier.fillMaxSize().graphicsLayer { this.alpha = alpha.value }, contentScale = ContentScale.FillBounds) }
    }
}

private suspend fun android.app.Activity.picture(): ImageBitmap? = suspendCancellableCoroutine { c ->
    runCatching {
        val v = window.decorView
        val bmp = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
        PixelCopy.request(window, bmp, { r -> if (c.isActive) c.resume(if (r == PixelCopy.SUCCESS) bmp.asImageBitmap() else null) }, Handler(Looper.getMainLooper()))
    }.onFailure { if (c.isActive) c.resume(null) }
}

// ------------------------------------------------------------------------------------------------ navigation

/**
 * Floating glass bar (a rail at the side in landscape and in low windows). The lens glides to the chosen tab and stretches with its speed.
 * Over live view there is no [blur]: it would cost a GPU pass for every camera frame.
 */
@Composable
private fun TabBar(selected: Tab, link: LinkState, vertical: Boolean, blur: Boolean, onSelect: (Tab) -> Unit) {
    val tabs = Tab.entries
    val index = tabs.indexOf(selected)
    val pos = remember { Animatable(index.toFloat()) }
    val reduce = LocalScaiUi.current.reduceMotion
    val p = LocalScaiPalette.current
    LaunchedEffect(index) {
        if (reduce) pos.snapTo(index.toFloat()) else pos.animateTo(index.toFloat(), spring(Tokens.springLens.damping, Tokens.springLens.stiffness))
    }
    val clearer = LocalScaiUi.current.clearer; val lens = remember(p, clearer) { SurfaceLook.lens(p, clearer) }
    // The keyboard may cover the rail; it must not squeeze it.
    val place = if (vertical) Modifier.windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.displayCutout)).padding(start = 8.dp, top = 8.dp, bottom = 8.dp).width(RAIL_WIDTH).heightIn(max = 420.dp).fillMaxHeight()
    else Modifier.windowInsetsPadding(WindowInsets.navigationBars).padding(horizontal = BAR_MARGIN).padding(bottom = BAR_MARGIN).widthIn(max = 560.dp).fillMaxWidth().height(BAR_HEIGHT)
    GlassSurface(place, radius = if (vertical) 30.dp else 33.dp, kind = GlassKind.Bar, blur = blur, still = !blur) {
        BoxWithConstraints(Modifier.fillMaxSize().padding(5.dp)) {
            val cell = (if (vertical) maxHeight else maxWidth) / tabs.size
            Box(
                Modifier
                    .offset { val d = (cell.toPx() * pos.value).toInt(); androidx.compose.ui.unit.IntOffset(if (vertical) 0 else d, if (vertical) d else 0) }
                    .then(if (vertical) Modifier.fillMaxWidth().height(cell) else Modifier.fillMaxHeight().width(cell))
                    .graphicsLayer {
                        // A drop of glass keeps its volume: longer along the way, thinner across.
                        val stretch = (1f + abs(pos.velocity) * .035f).coerceAtMost(1.35f)
                        if (vertical) { scaleY = stretch; scaleX = 1f / sqrt(stretch) } else { scaleX = stretch; scaleY = 1f / sqrt(stretch) }
                    }
                    .surface(if (vertical) 25.dp else 28.dp, lens),
            )
            val labels = tabs.map { t(it.label) }
            // Large font sizes would push the labels out of the bar: they grow a little and stay on one line; the icon carries the meaning.
            val grow = LocalDensity.current.fontScale.let { if (it > 1.15f) 1.15f / it else 1f }
            val size = sharedTextSize(labels, ScaiType.label.copy(fontSize = (if (vertical) 9.sp else 10.5.sp) * grow, fontWeight = FontWeight.SemiBold), if (vertical) maxWidth - 3.dp else cell - 4.dp, min = 5f)
            if (vertical) Column { tabs.forEachIndexed { i, t -> TabCell(t, i == index, link, true, size, Modifier.weight(1f).fillMaxWidth(), onSelect) } }
            else Row { tabs.forEachIndexed { i, t -> TabCell(t, i == index, link, false, size, Modifier.weight(1f).fillMaxHeight(), onSelect) } }
        }
    }
}

@Composable
private fun TabCell(tab: Tab, selected: Boolean, link: LinkState, small: Boolean, textSize: TextUnit, modifier: Modifier, onSelect: (Tab) -> Unit) {
    val p = LocalScaiPalette.current
    val tap = haptic()
    val label = t(tab.label)
    val linked = tab == Tab.CONNECT && (link is LinkState.Connected || link.recovering)
    val state = if (!linked) null else if (link is LinkState.Connected) t("Connected") else t("Reconnecting…")
    val src = remember { MutableInteractionSource() }
    Box(
        modifier
            .focusMark(src, 28.dp).selectable(selected, src, null, role = Role.Tab) { if (!selected) { tap(); onSelect(tab) } }
            .semantics { contentDescription = label; if (state != null) stateDescription = state },
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(if (small) 2.dp else 3.dp)) {
            Box {
                ScaiIcon(tab.icon, null, Modifier.size(if (small) 21.dp else 23.dp), tint = p.ink2, tone = if (selected) Tone.Blue else null)
                if (linked) Dot(if (link is LinkState.Connected) p.good else p.warn, Modifier.align(Alignment.TopEnd).offset(x = 6.dp, y = (-1).dp))
            }
            Text(label, style = ScaiType.label, fontSize = textSize, lineHeight = textSize * 1.24f,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium, color = tabInk(p, LocalScaiUi.current, selected), maxLines = 1, softWrap = false, overflow = TextOverflow.Visible)
        }
    }
}

/** Connection dot with a soft glow. */
@Composable
private fun Dot(color: Color, modifier: Modifier, size: Dp = 8.dp) = Canvas(modifier.size(size)) {
    val glow = this.size.minDimension
    drawCircle(Brush.radialGradient(listOf(color.copy(alpha = .55f), color.copy(alpha = 0f)), center, glow), glow)
    drawCircle(color)
}

// ------------------------------------------------------------------------------------------------ messages

/** Short messages in a black island at the top; a tap dismisses them. */
@Composable
internal fun ToastHost(vm: AppViewModel) {
    var toast by remember { mutableStateOf<Toast?>(null) }
    LaunchedEffect(Unit) {
        // Long messages stay longer, so there is time to read them.
        vm.toasts.collect { m -> toast = m; delay(2600L + m.text.length * 35L); if (toast === m) toast = null }
    }
    AnimatedVisibility(toast != null, enter = slideInVertically(Motion.plain()) { -it } + fadeIn(Motion.fade()) + scaleIn(Motion.plain(), .86f), exit = slideOutVertically(Motion.plain()) { -it } + fadeOut(Motion.fade())) {
        // Keeps the text while the island leaves.
        val shown = remember { mutableStateOf(toast) }.also { s -> toast?.let { s.value = it } }.value ?: return@AnimatedVisibility
        val (icon, tone) = when (shown.kind) { ToastKind.DONE -> Glyph.Check to Tone.Green; ToastKind.PROBLEM -> Glyph.Alert to Tone.Orange; ToastKind.INFO -> Glyph.Info to Tone.Blue }
        Row(
            Modifier.widthIn(max = 520.dp).surface(26.dp, SurfaceLook.island).clip(RoundedCornerShape(26.dp)).clickable(onClickLabel = t("Close")) { toast = null }
                .semantics { liveRegion = LiveRegionMode.Polite }.heightIn(min = 52.dp).padding(start = 8.dp, end = 18.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            GlassIcon(icon, tone = tone, size = 36.dp, shape = IconShape.Round)
            Text(t(shown.text), style = ScaiType.headline, fontSize = 14.sp, lineHeight = 19.sp, color = Color.White, modifier = Modifier.weight(1f, fill = false))
        }
    }
}

/** Confirms a verified save with a thumbnail; appears only after the file is published. */
@Composable
private fun CaptureConfirmation(vm: AppViewModel) {
    var record by remember { mutableStateOf<TransferRecord?>(null) }
    var thumb by remember { mutableStateOf<Bitmap?>(null) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) {
        vm.captured.collect { fb ->
            val r = fb.record ?: return@collect
            record = r; thumb = null
            scope.launch { thumb = r.destUri?.let { vm.thumbnail(android.net.Uri.parse(it), r.kind) } }
            delay(3500)
            if (record?.id == r.id) record = null
        }
    }
    AnimatedVisibility(record != null, enter = slideInVertically(Motion.plain()) { -it / 2 } + fadeIn(Motion.fade()) + scaleIn(Motion.plain(), .9f), exit = fadeOut(Motion.fade())) {
        val r = remember { mutableStateOf(record) }.also { s -> record?.let { s.value = it } }.value ?: return@AnimatedVisibility
        val p = LocalScaiPalette.current
        Row(
            Modifier.widthIn(max = 420.dp).surface(26.dp, SurfaceLook.island).padding(10.dp).semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(Modifier.size(54.dp).clip(RoundedCornerShape(16.dp)).background(Color.White.copy(alpha = .08f)), contentAlignment = Alignment.Center) {
                thumb?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
                    ?: ScaiIcon(if (r.kind == MediaKind.VIDEO) Glyph.Video else Glyph.Image, null, tint = p.ink3)
            }
            Column(Modifier.weight(1f, fill = false).padding(end = 6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    ScaiIcon(Glyph.CheckCircle, null, Modifier.size(17.dp), tint = p.good)
                    Text(t("Saved and checked"), style = ScaiType.headline, color = Color.White)
                }
                Text("${r.savedName ?: r.name} · ${fileSize(r.bytes)}", style = ScaiType.caption, color = p.ink2, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(t(r.destLabel.orEmpty()), style = ScaiType.caption, color = p.ink3, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (r.reducedPostview) Text(t("Small preview copy. The original is on the memory card."), style = ScaiType.caption, color = p.warn)
            }
        }
    }
}

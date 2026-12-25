package app.scai.ui.screens

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.SurfaceTexture
import android.media.MediaPlayer
import android.util.Size
import android.view.Surface
import android.view.TextureView
import android.widget.MediaController
import android.widget.VideoView
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.graphics.scale
import androidx.core.view.WindowCompat
import app.scai.core.camera.MediaKind
import app.scai.core.media.ArwDecoder
import app.scai.core.media.LocalMedia
import app.scai.core.media.LocalMediaRepository
import app.scai.core.media.M2tsDataSource
import app.scai.core.media.MediaDetails
import app.scai.core.media.MediaFormat
import app.scai.core.media.MediaLocation
import app.scai.core.media.MetaSource
import app.scai.ui.AppViewModel
import app.scai.ui.I18n
import app.scai.ui.LocalLanguage
import app.scai.ui.ToastHost
import app.scai.ui.components.GlassIconButton
import app.scai.ui.components.SheetHeader
import app.scai.ui.components.Spinner
import app.scai.ui.components.StatusPill
import app.scai.ui.components.fadeEnds
import app.scai.ui.dateTime
import app.scai.ui.fileSize
import app.scai.ui.glass.GlassKind
import app.scai.ui.glass.GlassSurface
import app.scai.ui.icons.Glyph
import app.scai.ui.cameraValue
import app.scai.ui.t
import app.scai.ui.theme.Appearance
import app.scai.ui.theme.DarkPalette
import app.scai.ui.theme.Motion
import app.scai.ui.theme.ScaiColors
import app.scai.ui.theme.ScaiType
import app.scai.ui.theme.Tone
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.FileInputStream
import kotlin.math.abs

/**
 * Full-screen viewer, black in both appearances so that a bright frame does not change how a photo looks.
 * Swipe for the next file, pinch or double-tap to enlarge, tap once to hide the buttons.
 */
@Composable
internal fun Viewer(vm: AppViewModel, items: List<LocalMedia>, start: Int, favorites: Set<String>, onClose: () -> Unit, onDelete: (LocalMedia) -> Unit, onSaved: () -> Unit) {
    if (items.isEmpty()) { LaunchedEffect(Unit) { onClose() }; return }
    val pager = rememberPagerState(initialPage = start.coerceIn(0, items.lastIndex)) { items.size }
    val cur = items[pager.currentPage.coerceIn(0, items.lastIndex)]
    var info by remember { mutableStateOf(false) }
    var chrome by remember { mutableStateOf(true) }
    // View-only adjustments: turning and the LUT preview never change the file. A turn belongs to one photo.
    var turns by remember(cur.key) { mutableIntStateOf(0) }
    var lutOn by remember { mutableStateOf(false) }
    // Phase 17.5: opt-in decoding of the RAW sensor data (basic, uncalibrated); off = embedded preview.
    var rawDecode by remember { mutableStateOf(false) }
    val settings by vm.settings.collectAsState()
    val lutFile = settings.monitor.lutFile
    val context = LocalContext.current
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        val view = LocalView.current
        SideEffect { (view.parent as? DialogWindowProvider)?.window?.let { w -> WindowCompat.getInsetsController(w, view).run { isAppearanceLightStatusBars = false; isAppearanceLightNavigationBars = false } } }
        Appearance(DarkPalette) {
            Box(Modifier.fillMaxSize().background(Color.Black)) {
                HorizontalPager(pager, Modifier.fillMaxSize(), key = { items[it].key }, beyondViewportPageCount = 1) { page ->
                    val m = items[page]
                    val here = m.key == cur.key
                    if (m.kind == MediaKind.VIDEO) VideoPage(m, here)
                    else ZoomableImage(vm, m, if (here) turns else 0, if (lutOn && here) lutFile else null, settings.monitor.lutIntensity, rawDecode && here, chrome) { chrome = !chrome }
                }
                AnimatedVisibility(chrome, Modifier.align(Alignment.TopCenter), enter = fadeIn(Motion.fade()), exit = fadeOut(Motion.fade())) {
                    Column(Modifier.safeDrawingPadding().padding(horizontal = 14.dp, vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            GlassIconButton(Glyph.Close, t("Close"), onClose, size = 44.dp)
                            GlassSurface(Modifier.weight(1f, fill = false), radius = 22.dp, kind = GlassKind.Overlay, blur = false) {
                                Column(Modifier.padding(horizontal = 16.dp, vertical = 6.dp)) {
                                    Text(cur.name, style = ScaiType.headline, color = ScaiColors.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text("${dateTime(cur.dateMillis)} · ${fileSize(cur.size)}", style = ScaiType.caption, color = ScaiColors.TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                        if (lutOn && lutFile != null && cur.kind != MediaKind.VIDEO) StatusPill(t("Preview with the LUT %s. The file stays as it is.", lutFile.substringBeforeLast('.')), ScaiColors.Info, icon = Glyph.Lut, onPicture = true)
                    }
                }
                AnimatedVisibility(chrome, Modifier.align(Alignment.BottomCenter), enter = fadeIn(Motion.fade()), exit = fadeOut(Motion.fade())) {
                    val scroll = rememberScrollState()
                    val fav = cur.key in favorites
                    GlassSurface(Modifier.safeDrawingPadding().padding(12.dp), radius = 30.dp, kind = GlassKind.Overlay, blur = false) {
                        Row(Modifier.padding(8.dp).fadeEnds(scroll).horizontalScroll(scroll), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                            GlassIconButton(Glyph.Share, t("Share"), { share(context, listOf(cur)) }, size = 44.dp)
                            GlassIconButton(if (fav) Glyph.HeartFill else Glyph.Heart, t("Favourite"), { vm.graph.media.setFavorite(listOf(cur), !fav) }, size = 44.dp, active = fav, tone = Tone.Red)
                            GlassIconButton(Glyph.Info, t("File details"), { info = !info }, size = 44.dp, active = info)
                            if (cur.kind != MediaKind.VIDEO) {
                                GlassIconButton(Glyph.Rotate, t("Turn the view"), { turns++ }, size = 44.dp)
                                if (cur.kind == MediaKind.RAW) GlassIconButton(Glyph.Raw, t("Show the RAW data"), { rawDecode = !rawDecode }, size = 44.dp, active = rawDecode, tone = Tone.Violet)
                                if (lutFile != null) GlassIconButton(Glyph.Compare, t("Preview with the LUT"), { lutOn = !lutOn }, size = 44.dp, active = lutOn, tone = Tone.Violet)
                            }
                            if (cur.location != MediaLocation.GALLERY) GlassIconButton(Glyph.ImageAdd, t("Save to Gallery"), { vm.saveToGallery(listOf(cur), onSaved) }, size = 44.dp)
                            GlassIconButton(Glyph.Trash, t("Delete"), { onDelete(cur); onClose() }, size = 44.dp)
                        }
                    }
                }
                AnimatedVisibility(chrome && info, Modifier.align(Alignment.BottomCenter).safeDrawingPadding().padding(start = 12.dp, end = 12.dp, bottom = 84.dp),
                    enter = slideInVertically(Motion.plain()) { it / 3 } + fadeIn(Motion.fade()), exit = slideOutVertically(Motion.plain()) { it / 3 } + fadeOut(Motion.fade())) { DetailsPanel(vm, cur) { info = false } }
                // Messages of the app are behind this window; show them here too.
                Box(Modifier.align(Alignment.TopCenter).safeDrawingPadding().padding(top = 6.dp, start = 16.dp, end = 16.dp)) { ToastHost(vm) }
            }
        }
    }
}

@Composable
private fun DetailsPanel(vm: AppViewModel, m: LocalMedia, onClose: () -> Unit) {
    val lang = LocalLanguage.current
    val details by produceState<MediaDetails?>(null, m.key, lang) { value = vm.graph.media.details(m, I18n.locale(lang)) }
    GlassSurface(Modifier.widthIn(max = 520.dp).fillMaxWidth(), radius = 26.dp, kind = GlassKind.Panel, blur = false) {
        Column(Modifier.heightIn(max = 420.dp).padding(start = 18.dp, end = 12.dp, top = 12.dp, bottom = 6.dp)) {
            SheetHeader(t("File details"), onClose)
            LazyColumn(Modifier.weight(1f, fill = false).animateContentSize(Motion.plain()).padding(end = 6.dp, bottom = 8.dp)) {
                val groups = details?.rows.orEmpty().groupBy { it.source }
                listOf(MetaSource.FILE, MetaSource.ANDROID, MetaSource.TRANSFER).forEach { src ->
                    val rows = groups[src].orEmpty()
                    if (rows.isEmpty()) return@forEach
                    item(key = "h_$src") {
                        Text(t(when (src) { MetaSource.FILE -> "Read from the file"; MetaSource.ANDROID -> "From Android"; MetaSource.TRANSFER -> "From the transfer" }), style = ScaiType.label, color = ScaiColors.Accent, modifier = Modifier.padding(top = 10.dp, bottom = 3.dp))
                    }
                    items(rows) { row ->
                        Row(Modifier.padding(vertical = 3.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(t(row.label), style = ScaiType.caption, color = ScaiColors.TextTertiary, modifier = Modifier.width(126.dp))
                            Text(cameraValue(row.value), style = ScaiType.caption, color = ScaiColors.TextPrimary, modifier = Modifier.weight(1f))
                        }
                    }
                }
                if (details != null && groups[MetaSource.FILE].isNullOrEmpty()) item(key = "nofile") {
                    Text(t("The file holds no shooting details that SCAI can read."), style = ScaiType.caption, color = ScaiColors.TextTertiary, modifier = Modifier.padding(top = 8.dp))
                }
            }
        }
    }
}

@Composable
private fun ZoomableImage(vm: AppViewModel, m: LocalMedia, turns: Int, lutFile: String?, lutIntensity: Float, rawDecode: Boolean, chrome: Boolean, onTap: () -> Unit) {
    val context = LocalContext.current
    var unreadable by remember(m.key) { mutableStateOf(false) }
    val preview by produceState<Bitmap?>(null, m.key) {
        value = withContext(Dispatchers.IO) { decodePreview(context, m) }
        unreadable = value == null
    }
    // Phase 17.5: RAW sensor data decoded on request; failures keep the preview and say why.
    var rawNote by remember(m.key) { mutableStateOf<String?>(null) }
    val lang = LocalLanguage.current
    val rawBmp by produceState<Bitmap?>(null, m.key, rawDecode) {
        value = null
        if (!rawDecode || m.kind != MediaKind.RAW) { rawNote = null; return@produceState }
        rawNote = I18n.translate(lang, "Reading the RAW data…")
        value = withContext(Dispatchers.Default) {
            runCatching {
                context.contentResolver.openFileDescriptor(m.uri, "r")!!.use { pfd ->
                    FileInputStream(pfd.fileDescriptor).channel.use { ch ->
                        val img = ArwDecoder.decode(ch)
                        LocalMediaRepository.orient(Bitmap.createBitmap(img.argb, img.width, img.height, Bitmap.Config.ARGB_8888), img.orientation) to img.info
                    }
                }
            }
        }.fold({ (b, facts) -> rawNote = I18n.translate(lang, "Simple RAW view (%s). Colours are not calibrated. The file stays as it is.").format(I18n.translate(lang, facts)); b },
            { e -> rawNote = I18n.translate(lang, "SCAI cannot read this RAW data (%s). You see the preview stored in the file.").format(I18n.translate(lang, (e as? ArwDecoder.Unsupported)?.message ?: "the file is damaged")); null })
    }
    val bmp = rawBmp ?: preview
    // LUT preview on a copy limited to 2048 px (display-only; the file is not changed).
    val lutBmp by produceState<Bitmap?>(null, m.key, lutFile, lutIntensity, bmp) {
        val src = bmp
        value = if (lutFile == null || src == null) null else withContext(Dispatchers.Default) {
            val f = minOf(1f, 2048f / maxOf(src.width, src.height))
            val b = if (f < 1f) src.scale((src.width * f).toInt(), (src.height * f).toInt()) else src
            val px = IntArray(b.width * b.height).also { b.getPixels(it, 0, b.width, 0, 0, b.width, b.height) }
            vm.graph.luts.preview(lutFile, px, b.width, b.height, lutIntensity)?.let { Bitmap.createBitmap(it, b.width, b.height, Bitmap.Config.ARGB_8888) }
        }
    }
    var zoom by remember { mutableFloatStateOf(1f) }
    var pan by remember { mutableStateOf(Offset.Zero) }
    val angle by animateFloatAsState(turns * 90f, Motion.plain(), label = "turn")
    val tap by rememberUpdatedState(onTap)
    BoxWithConstraints(Modifier.fillMaxSize()
        .pointerInput(Unit) { detectTapGestures(onTap = { tap() }, onDoubleTap = { if (zoom > 1.05f) { zoom = 1f; pan = Offset.Zero } else zoom = 2.5f }) }
        .pointerInput(Unit) {
            detectZoomAndPan({ zoom > 1.01f }) { move, factor ->
                zoom = (zoom * factor).coerceIn(1f, 8f)
                // The picture cannot be dragged off the screen.
                val x = size.width * (zoom - 1f) / 2f; val y = size.height * (zoom - 1f) / 2f
                pan = if (zoom <= 1f) Offset.Zero else Offset((pan.x + move.x).coerceIn(-x, x), (pan.y + move.y).coerceIn(-y, y))
            }
        }, contentAlignment = Alignment.Center) {
        val shown = lutBmp ?: bmp
        if (shown != null) {
            // A turned picture is fitted to the screen again.
            val fit = minOf(constraints.maxWidth / shown.width.toFloat(), constraints.maxHeight / shown.height.toFloat())
            val fitTurned = minOf(constraints.maxWidth / shown.height.toFloat(), constraints.maxHeight / shown.width.toFloat())
            val turned by animateFloatAsState(if (turns % 2 == 0) 1f else fitTurned / fit, Motion.plain(), label = "fit")
            Image(shown.asImageBitmap(), m.name, Modifier.fillMaxSize().graphicsLayer { scaleX = zoom * turned; scaleY = zoom * turned; translationX = pan.x; translationY = pan.y; rotationZ = angle }, contentScale = ContentScale.Fit)
        } else if (unreadable) Text(t("This phone cannot open the file. It stays as it is; you can still share or copy it."), style = ScaiType.body, color = Color.White, textAlign = TextAlign.Center, modifier = Modifier.padding(32.dp))
        else Spinner(size = 28.dp)
        if (m.kind == MediaKind.RAW && chrome) Box(Modifier.align(Alignment.TopCenter).safeDrawingPadding().padding(top = 104.dp, start = 16.dp, end = 16.dp)) {
            StatusPill(rawNote ?: t("Preview stored in the RAW file"), ScaiColors.Info, icon = Glyph.Raw, onPicture = true)
        }
    }
}

/**
 * Two fingers zoom and move; one finger moves only an enlarged picture. At normal size a one-finger drag is left
 * alone, so that it turns to the next file.
 */
private suspend fun PointerInputScope.detectZoomAndPan(enlarged: () -> Boolean, onChange: (Offset, Float) -> Unit) = awaitEachGesture {
    awaitFirstDown(requireUnconsumed = false)
    var moving = false
    var travelled = Offset.Zero
    do {
        val event = awaitPointerEvent()
        val fingers = event.changes.count { it.pressed }
        if (fingers > 1 || (fingers == 1 && enlarged())) {
            val move = event.calculatePan(); val factor = event.calculateZoom()
            travelled += move
            // A finger never rests perfectly still: small movements still count as a tap.
            if (fingers > 1 && abs(factor - 1f) > .005f || travelled.getDistance() > viewConfiguration.touchSlop) moving = true
            if (moving) { onChange(move, factor); event.changes.forEach { if (it.positionChanged()) it.consume() } }
        }
    } while (event.changes.any { it.pressed })
}

/** Decodes up to 4096 px on the long edge (full resolution for most phone-viewable output). */
private fun decodePreview(context: Context, m: LocalMedia): Bitmap? = runCatching {
    if (m.kind == MediaKind.RAW) {
        LocalMediaRepository.rawPreview(context.contentResolver, m.uri) ?: context.contentResolver.loadThumbnail(m.uri, Size(2048, 2048), null)
    } else {
        val src = ImageDecoder.createSource(context.contentResolver, m.uri)
        ImageDecoder.decodeBitmap(src) { d, info, _ ->
            val longEdge = maxOf(info.size.width, info.size.height)
            if (longEdge > 4096) { val f = 4096f / longEdge; d.setTargetSize((info.size.width * f).toInt(), (info.size.height * f).toInt()) }
            d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        }
    }
}.getOrElse { runCatching { context.contentResolver.openInputStream(m.uri)?.use { BitmapFactory.decodeStream(it) } }.getOrNull() }

// ---------------------------------------------------------------------------- video

@Composable
private fun VideoPage(m: LocalMedia, active: Boolean) {
    var play by remember(m.key) { mutableStateOf(false) }
    var error by remember(m.key) { mutableStateOf<String?>(null) }
    val format = remember(m.key) { MediaFormat.of(m.name, m.mime) }
    LaunchedEffect(active) { if (!active) play = false }
    Box(Modifier.fillMaxSize().padding(bottom = 76.dp), contentAlignment = Alignment.Center) {
        // Phase 17.5: MXF (XAVC Intra on cinema bodies) has no Android extractor; say so instead of a system error.
        val problem = error ?: if (format == MediaFormat.MXF) MXF_NOT_PLAYABLE else null
        when {
            problem != null -> Text(t(problem), style = ScaiType.body, color = Color.White, textAlign = TextAlign.Center, modifier = Modifier.padding(32.dp))
            play && active && format == MediaFormat.MTS -> AvchdPlayer(m) { error = it }
            play && active -> AndroidView(factory = { ctx ->
                VideoView(ctx).apply {
                    setVideoURI(m.uri)
                    setMediaController(MediaController(ctx).also { it.setAnchorView(this) })
                    setOnPreparedListener { start() }
                    // Phase 17.5: an in-app message instead of the system "Can't play this video" dialog.
                    setOnErrorListener { _, _, _ -> error = VIDEO_NOT_PLAYABLE; true }
                }
            }, modifier = Modifier.fillMaxSize())
            else -> GlassIconButton(Glyph.Play, t("Play"), { play = true }, size = 84.dp)
        }
    }
}

private const val VIDEO_NOT_PLAYABLE = "This phone cannot play the video because it lacks a decoder for it. The file is fine; you can still share or copy it."
private const val MXF_NOT_PLAYABLE = "Android cannot play MXF files. You can still share or copy the file."

/**
 * Phase 17.5: AVCHD (.MTS/.M2TS, 192-byte packets) through Android's own MPEG-TS extractor, via
 * [M2tsDataSource] (no copy). Tap pauses/resumes.
 */
@Composable
private fun AvchdPlayer(m: LocalMedia, onError: (String) -> Unit) {
    val context = LocalContext.current
    val player = remember(m.key) { MediaPlayer() }
    val pfd = remember(m.key) { runCatching { context.contentResolver.openFileDescriptor(m.uri, "r") }.getOrNull() }
    DisposableEffect(m.key) { onDispose { runCatching { player.release() }; runCatching { pfd?.close() } } }
    AndroidView(factory = { ctx ->
        TextureView(ctx).apply {
            surfaceTextureListener = object : TextureView.SurfaceTextureListener {
                override fun onSurfaceTextureAvailable(st: SurfaceTexture, w: Int, h: Int) {
                    val source = pfd?.let { runCatching { M2tsDataSource.open(FileInputStream(it.fileDescriptor).channel) }.getOrNull() }
                    if (source == null) { onError("This is not a valid AVCHD file, so it cannot be played."); return }
                    runCatching {
                        player.setDataSource(source)
                        player.setSurface(Surface(st))
                        player.setOnPreparedListener { it.start() }
                        player.setOnErrorListener { _, _, _ -> onError(VIDEO_NOT_PLAYABLE); true }
                        player.prepareAsync()
                    }.onFailure { onError(VIDEO_NOT_PLAYABLE) }
                }
                override fun onSurfaceTextureSizeChanged(st: SurfaceTexture, w: Int, h: Int) {}
                override fun onSurfaceTextureDestroyed(st: SurfaceTexture): Boolean { runCatching { player.pause() }; return true }
                override fun onSurfaceTextureUpdated(st: SurfaceTexture) {}
            }
            setOnClickListener { runCatching { if (player.isPlaying) player.pause() else player.start() } }
        }
    }, modifier = Modifier.fillMaxSize())
}

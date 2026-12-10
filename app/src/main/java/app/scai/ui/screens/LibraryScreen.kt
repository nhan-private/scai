package app.scai.ui.screens

import android.Manifest
import android.content.ClipData
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.net.Uri
import android.os.Build
import android.widget.MediaController
import android.widget.VideoView
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CreateNewFolder
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SdCard
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Sort
import androidx.compose.material.icons.rounded.SyncAlt
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.documentfile.provider.DocumentFile
import app.scai.core.camera.Capability
import app.scai.core.camera.MediaKind
import app.scai.core.camera.RemoteMediaItem
import app.scai.core.media.LocalMedia
import app.scai.core.media.LocalMediaRepository
import app.scai.core.media.MediaDetails
import app.scai.core.media.MediaLocation
import app.scai.core.transfer.TransferRecord
import app.scai.core.transfer.TransferState
import app.scai.ui.AppViewModel
import app.scai.ui.components.EmptyState
import app.scai.ui.components.GlassButton
import app.scai.ui.components.GlassChip
import app.scai.ui.components.GlassIconButton
import app.scai.ui.components.GlassSegmented
import app.scai.ui.components.LiquidProgress
import app.scai.ui.components.OptionPicker
import app.scai.ui.components.SectionHeader
import app.scai.ui.components.StatusPill
import app.scai.ui.glass.GlassSurface
import app.scai.ui.glass.GlassTone
import app.scai.ui.t
import app.scai.ui.theme.Motion
import app.scai.ui.theme.ScaiColors
import app.scai.ui.theme.ScaiType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.DateFormat
import java.util.Date

private enum class LibFilter { ALL, PHOTOS, RAW, VIDEOS, FAVORITES }
private enum class LibSort { NEWEST, OLDEST, NAME, SIZE }

@Composable
fun LibraryScreen(vm: AppViewModel, contentPadding: Modifier) {
    var section by rememberSaveable { mutableStateOf(0) }
    Column(Modifier.fillMaxSize().then(contentPadding).windowInsetsPadding(WindowInsets.statusBars)) {
        Row(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(t("Library"), style = ScaiType.display, color = ScaiColors.TextPrimary, modifier = Modifier.weight(1f))
        }
        GlassSegmented(listOf(t("On phone"), t("On camera"), t("Transfers")), section, { section = it }, Modifier.padding(horizontal = 16.dp).fillMaxWidth())
        Spacer(Modifier.height(8.dp))
        AnimatedContent(section, transitionSpec = { fadeIn(Motion.plain()) togetherWith fadeOut(Motion.plain()) }, label = "lib") { s ->
            when (s) {
                0 -> PhoneLibrary(vm)
                1 -> CameraCard(vm)
                else -> TransferCenter(vm)
            }
        }
    }
}

// ================================================================================ phone

@Composable
private fun PhoneLibrary(vm: AppViewModel) {
    val context = LocalContext.current
    val items by vm.graph.media.items.collectAsState()
    val favorites by vm.graph.media.favorites.collectAsState()
    val albums by vm.graph.media.albums.collectAsState()
    val loading by vm.graph.media.loading.collectAsState()
    var all by rememberSaveable { mutableStateOf(false) }
    var filter by rememberSaveable { mutableStateOf(LibFilter.ALL) }
    var sort by rememberSaveable { mutableStateOf(LibSort.NEWEST) }
    var album by rememberSaveable { mutableStateOf<Long?>(null) }
    var query by rememberSaveable { mutableStateOf("") }
    val selected = remember { mutableStateListOf<String>() }
    var viewerIndex by remember { mutableStateOf<Int?>(null) }
    var sortPicker by remember { mutableStateOf(false) }
    var albumPicker by remember { mutableStateOf(false) }
    var newAlbum by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val savedCount by vm.transferSummary.collectAsState()

    LaunchedEffect(all, savedCount.savedThisSession) { vm.refreshLibrary(all) }

    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { r ->
        if (r.values.any { it }) all = true else vm.toast("Permission is needed to show photos and videos that SCAI did not save.")
    }
    val deleteLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { vm.refreshLibrary(all) }
    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { tree ->
        if (tree != null) {
            val chosen = items.filter { it.key in selected }
            scope.launch {
                val n = withContext(Dispatchers.IO) { exportTo(context, tree, chosen) }
                vm.toast("Exported $n of ${chosen.size} file(s)")
            }
        }
    }

    val visible by remember(items, filter, sort, query, favorites, album, albums) {
        derivedStateOf {
            val albumUris = album?.let { id -> albums.firstOrNull { it.id == id }?.uris }
            items.asSequence()
                .filter { m -> when (filter) {
                    LibFilter.ALL -> true; LibFilter.PHOTOS -> m.kind == MediaKind.PHOTO; LibFilter.RAW -> m.kind == MediaKind.RAW
                    LibFilter.VIDEOS -> m.kind == MediaKind.VIDEO; LibFilter.FAVORITES -> m.key in favorites } }
                .filter { albumUris == null || it.key in albumUris }
                .filter { query.isBlank() || it.name.contains(query.trim(), ignoreCase = true) }
                .let { s -> when (sort) {
                    LibSort.NEWEST -> s.sortedByDescending { it.dateMillis }; LibSort.OLDEST -> s.sortedBy { it.dateMillis }
                    LibSort.NAME -> s.sortedBy { it.name.lowercase() }; LibSort.SIZE -> s.sortedByDescending { it.size } } }
                .toList()
        }
    }
    val selecting = selected.isNotEmpty()

    Box(Modifier.fillMaxSize()) {
        LazyVerticalGrid(
            GridCells.Adaptive(108.dp), Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 120.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Column(Modifier.padding(bottom = 8.dp, top = 4.dp)) {
                    SearchField(query) { query = it }
                    Spacer(Modifier.height(8.dp))
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        GlassChip(t("SCAI"), !all, { all = false })
                        GlassChip(t("All on device"), all, {
                            val perms = if (Build.VERSION.SDK_INT >= 33) arrayOf(Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VIDEO)
                            else arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
                            if (perms.all { ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED }) all = true else permLauncher.launch(perms)
                        })
                        Box(Modifier.width(1.dp).height(30.dp).background(ScaiColors.Line))
                        LibFilter.entries.forEach { f ->
                            GlassChip(t(when (f) { LibFilter.ALL -> "All"; LibFilter.PHOTOS -> "Photos"; LibFilter.RAW -> "RAW"; LibFilter.VIDEOS -> "Videos"; LibFilter.FAVORITES -> "Favourites" }),
                                filter == f, { filter = f })
                        }
                        GlassChip(t("Sort"), false, { sortPicker = true }, icon = Icons.Rounded.Sort)
                    }
                    if (albums.isNotEmpty()) {
                        Spacer(Modifier.height(6.dp))
                        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            GlassChip(t("All albums"), album == null, { album = null }, icon = Icons.Rounded.PhotoLibrary)
                            albums.forEach { a -> GlassChip("${a.name} · ${a.uris.size}", album == a.id, { album = if (album == a.id) null else a.id }) }
                        }
                    }
                    val stats = remember(items) { vm.graph.media.storageStats() }
                    Text(t("%d items · %s · %s free on device", visible.size, LocalMediaRepository.formatBytes(visible.sumOf { it.size }), LocalMediaRepository.formatBytes(stats.freeBytes)),
                        style = ScaiType.caption, color = ScaiColors.TextTertiary, modifier = Modifier.padding(top = 8.dp, start = 4.dp))
                }
            }
            if (visible.isEmpty() && !loading) item(span = { GridItemSpan(maxLineSpan) }) {
                EmptyState(Icons.Rounded.PhotoLibrary, t("No photos or videos yet"),
                    t("Photos captured or imported with SCAI appear here after they are saved and verified."))
            }
            items(visible, key = { it.key }) { m ->
                val idx = visible.indexOf(m)
                // New captures slide/fade into place; deleted ones fade out (only when the list changes).
                Box(Modifier.animateItem(fadeInSpec = Motion.plain(), placementSpec = Motion.plain(), fadeOutSpec = Motion.plain())) {
                    Thumb(vm, m, m.key in favorites, m.key in selected, selecting,
                        onClick = { if (selecting) { if (m.key in selected) selected.remove(m.key) else selected.add(m.key) } else viewerIndex = idx },
                        onLongClick = { if (m.key !in selected) selected.add(m.key) })
                }
            }
        }
        // ---- selection action bar
        AnimatedVisibility(selecting, Modifier.align(Alignment.BottomCenter).padding(12.dp),
            enter = slideInVertically(Motion.plain()) { it } + fadeIn(), exit = slideOutVertically(Motion.plain()) { it } + fadeOut()) {
            val chosen = items.filter { it.key in selected }
            GlassSurface(Modifier.widthIn(max = 560.dp), shape = RoundedCornerShape(28.dp), tone = GlassTone.Thick) {
                Row(Modifier.padding(8.dp).horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    GlassIconButton(Icons.Rounded.Close, t("Cancel selection"), { selected.clear() }, size = 40.dp)
                    Text("${selected.size}", style = ScaiType.headline, color = ScaiColors.TextPrimary, modifier = Modifier.padding(horizontal = 6.dp))
                    GlassIconButton(Icons.Rounded.SelectAll, t("Select all"), { selected.clear(); selected.addAll(visible.map { it.key }) }, size = 40.dp)
                    GlassIconButton(Icons.Rounded.Favorite, t("Favourite"), { vm.graph.media.setFavorite(chosen, !chosen.all { it.key in favorites }) }, size = 40.dp)
                    GlassIconButton(Icons.Rounded.CreateNewFolder, t("Add to album"), { albumPicker = true }, size = 40.dp)
                    GlassIconButton(Icons.Rounded.Share, t("Share"), { share(context, chosen) }, size = 40.dp)
                    GlassIconButton(Icons.Rounded.Download, t("Export to folder"), { exportLauncher.launch(null) }, size = 40.dp)
                    if (chosen.any { it.location != MediaLocation.GALLERY }) GlassIconButton(Icons.Rounded.AddPhotoAlternate, t("Save to Gallery"), {
                        vm.saveToGallery(chosen) { vm.refreshLibrary(all) }; selected.clear()
                    }, size = 40.dp)
                    GlassIconButton(Icons.Rounded.Delete, t("Delete"), {
                        vm.deleteMedia(chosen) { pi -> deleteLauncher.launch(IntentSenderRequest.Builder(pi.intentSender).build()) }
                        selected.clear()
                    }, size = 40.dp, active = true, activeColor = ScaiColors.Rec)
                }
            }
        }
    }
    if (sortPicker) OptionPicker(t("Sort by"), LibSort.entries.map { it.name to t(when (it) { LibSort.NEWEST -> "Newest first"; LibSort.OLDEST -> "Oldest first"; LibSort.NAME -> "Name"; LibSort.SIZE -> "Largest first" }) },
        sort.name, { sort = LibSort.valueOf(it); sortPicker = false }, { sortPicker = false })
    if (albumPicker) OptionPicker(t("Add to album"), listOf("__new" to t("New album…")) + albums.map { it.id.toString() to it.name }, null, { k ->
        albumPicker = false
        if (k == "__new") newAlbum = true else { vm.graph.media.addToAlbum(k.toLong(), items.filter { it.key in selected }); selected.clear() }
    }, { albumPicker = false })
    if (newAlbum) NameDialog(t("New album"), onDone = { name ->
        newAlbum = false
        if (name.isNotBlank()) { vm.graph.media.createAlbum(name, items.filter { it.key in selected }); selected.clear() }
    })
    viewerIndex?.let { start -> Viewer(vm, visible, start, favorites, onClose = { viewerIndex = null }, onDelete = { m ->
        vm.deleteMedia(listOf(m)) { pi -> deleteLauncher.launch(IntentSenderRequest.Builder(pi.intentSender).build()) }
    }) }
}

@Composable
private fun SearchField(value: String, onChange: (String) -> Unit) {
    GlassSurface(Modifier.fillMaxWidth().height(44.dp), shape = RoundedCornerShape(22.dp), tone = GlassTone.Regular, elevation = 4.dp) {
        Row(Modifier.fillMaxSize().padding(horizontal = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Rounded.Search, null, Modifier.size(18.dp), tint = ScaiColors.TextTertiary)
            Spacer(Modifier.width(8.dp))
            Box(Modifier.weight(1f)) {
                if (value.isEmpty()) Text(t("Search file names"), style = ScaiType.body, color = ScaiColors.TextTertiary)
                BasicTextField(value, onChange, singleLine = true, textStyle = ScaiType.body.copy(color = ScaiColors.TextPrimary), cursorBrush = SolidColor(Color.White), modifier = Modifier.fillMaxWidth())
            }
            if (value.isNotEmpty()) Icon(Icons.Rounded.Close, t("Clear"), Modifier.size(18.dp).clickable { onChange("") }, tint = ScaiColors.TextSecondary)
        }
    }
}

@Composable
private fun Thumb(vm: AppViewModel, m: LocalMedia, fav: Boolean, sel: Boolean, selecting: Boolean, onClick: () -> Unit, onLongClick: () -> Unit) {
    val bmp by produceState(vm.graph.media.cachedThumb(m.key), m.key) { if (value == null) value = vm.graph.media.thumbnail(m) }
    val scale by animateFloatAsState(if (sel) 0.88f else 1f, Motion.bouncy(), label = "sel")
    Box(Modifier.aspectRatio(1f).graphicsLayer { scaleX = scale; scaleY = scale }.clip(RoundedCornerShape(10.dp)).background(Color.White.copy(alpha = 0.05f))
        .combinedClickable(onClick = onClick, onLongClick = onLongClick)) {
        bmp?.let { Image(it.asImageBitmap(), m.name, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
        Row(Modifier.align(Alignment.BottomStart).padding(5.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            if (m.kind == MediaKind.RAW) Badge("RAW")
            if (m.kind == MediaKind.VIDEO) Badge(if (m.durationMs > 0) LocalMediaRepository.formatDuration(m.durationMs) else t("Video"))
            if (m.location == MediaLocation.PRIVATE) Badge(t("Private"))
        }
        if (fav) Icon(Icons.Rounded.Favorite, null, Modifier.align(Alignment.TopEnd).padding(5.dp).size(14.dp), tint = Color.White)
        if (selecting) Box(Modifier.align(Alignment.TopStart).padding(6.dp).size(20.dp).clip(CircleShape)
            .background(if (sel) ScaiColors.Info else Color.Black.copy(alpha = 0.35f)).border(1.5.dp, Color.White, CircleShape)) {
            if (sel) Icon(Icons.Rounded.CheckCircle, null, Modifier.fillMaxSize(), tint = Color.White)
        }
    }
}

@Composable
private fun Badge(text: String) {
    Text(text, style = ScaiType.label, color = Color.White, modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(Color.Black.copy(alpha = 0.55f)).padding(horizontal = 5.dp, vertical = 2.dp))
}

private fun share(context: android.content.Context, items: List<LocalMedia>) {
    if (items.isEmpty()) return
    val uris = ArrayList(items.map { it.uri })
    val intent = if (uris.size == 1) Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, uris[0])
    else Intent(Intent.ACTION_SEND_MULTIPLE).putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
    intent.type = if (items.all { it.kind == MediaKind.VIDEO }) "video/*" else if (items.none { it.kind == MediaKind.VIDEO }) "image/*" else "*/*"
    intent.clipData = ClipData.newRawUri("", uris[0]).apply { uris.drop(1).forEach { addItem(ClipData.Item(it)) } }
    intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    context.startActivity(Intent.createChooser(intent, null))
}

/** Copies originals byte-for-byte to a user-chosen folder, verifying the copied length. */
private fun exportTo(context: android.content.Context, tree: Uri, items: List<LocalMedia>): Int {
    val dir = DocumentFile.fromTreeUri(context, tree) ?: return 0
    var ok = 0
    for (m in items) {
        val doc = runCatching { dir.createFile(m.mime.ifBlank { "application/octet-stream" }, m.name) }.getOrNull() ?: continue
        val copied = runCatching {
            val input = context.contentResolver.openInputStream(m.uri) ?: throw java.io.IOException("Cannot read ${m.name}")
            input.use { i ->
                val out = context.contentResolver.openOutputStream(doc.uri) ?: throw java.io.IOException("Cannot write ${m.name}")
                out.use { o -> i.copyTo(o, 256 * 1024) }
            }
        }.getOrNull()
        // A failed or short copy must not leave a partial file in the user's folder.
        if (copied != null && (m.size <= 0 || copied == m.size)) ok++ else runCatching { doc.delete() }
    }
    return ok
}

@Composable
private fun NameDialog(title: String, onDone: (String) -> Unit) {
    var text by remember { mutableStateOf("") }
    Dialog(onDismissRequest = { onDone("") }) {
        GlassSurface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(28.dp), tone = GlassTone.Thick) {
            Column(Modifier.padding(20.dp)) {
                Text(title, style = ScaiType.title, color = ScaiColors.TextPrimary)
                Spacer(Modifier.height(12.dp))
                GlassSurface(Modifier.fillMaxWidth().height(46.dp), shape = RoundedCornerShape(14.dp), tone = GlassTone.Regular, elevation = 0.dp) {
                    BasicTextField(text, { text = it }, singleLine = true, textStyle = ScaiType.body.copy(color = ScaiColors.TextPrimary),
                        cursorBrush = SolidColor(Color.White), modifier = Modifier.fillMaxWidth().padding(14.dp))
                }
                Spacer(Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    GlassButton(t("Cancel"), { onDone("") }, Modifier.weight(1f))
                    GlassButton(t("Create"), { onDone(text) }, Modifier.weight(1f), prominent = true)
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------- viewer

@Composable
private fun Viewer(vm: AppViewModel, items: List<LocalMedia>, start: Int, favorites: Set<String>, onClose: () -> Unit, onDelete: (LocalMedia) -> Unit) {
    if (items.isEmpty()) { onClose(); return }
    val pager = rememberPagerState(initialPage = start.coerceIn(0, items.lastIndex)) { items.size }
    var info by remember { mutableStateOf(false) }
    val context = LocalContext.current
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            HorizontalPager(pager, Modifier.fillMaxSize(), beyondViewportPageCount = 1) { page ->
                val m = items[page]
                if (m.kind == MediaKind.VIDEO) VideoPage(m, page == pager.currentPage) else ZoomableImage(m)
            }
            val cur = items[pager.currentPage.coerceIn(0, items.lastIndex)]
            Row(Modifier.align(Alignment.TopCenter).windowInsetsPadding(WindowInsets.safeDrawing).padding(12.dp).fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                GlassIconButton(Icons.Rounded.Close, t("Close"), onClose)
                Spacer(Modifier.width(10.dp))
                GlassSurface(Modifier.weight(1f), shape = RoundedCornerShape(20.dp), tone = GlassTone.Regular, elevation = 6.dp) {
                    Column(Modifier.padding(horizontal = 14.dp, vertical = 7.dp)) {
                        Text(cur.name, style = ScaiType.headline, color = ScaiColors.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(cur.dateMillis)) + " · " + LocalMediaRepository.formatBytes(cur.size),
                            style = ScaiType.caption, color = ScaiColors.TextSecondary)
                    }
                }
            }
            Row(Modifier.align(Alignment.BottomCenter).windowInsetsPadding(WindowInsets.safeDrawing).padding(16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                val fav = cur.key in favorites
                GlassIconButton(if (fav) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder, t("Favourite"), { vm.graph.media.setFavorite(listOf(cur), !fav) }, active = fav, activeColor = ScaiColors.Rec)
                GlassIconButton(Icons.Rounded.Info, t("Info"), { info = !info }, active = info)
                GlassIconButton(Icons.Rounded.Share, t("Share"), { share(context, listOf(cur)) })
                if (cur.location != MediaLocation.GALLERY) GlassIconButton(Icons.Rounded.AddPhotoAlternate, t("Save to Gallery"), { vm.saveToGallery(listOf(cur)) { vm.refreshLibrary(false) } })
                GlassIconButton(Icons.Rounded.Delete, t("Delete"), { onDelete(cur); onClose() })
            }
            AnimatedVisibility(info, Modifier.align(Alignment.BottomCenter).windowInsetsPadding(WindowInsets.safeDrawing).padding(start = 12.dp, end = 12.dp, bottom = 80.dp),
                enter = slideInVertically(Motion.plain()) { it } + fadeIn(), exit = slideOutVertically(Motion.plain()) { it } + fadeOut()) {
                val details by produceState<MediaDetails?>(null, cur.key) { value = vm.graph.media.details(cur) }
                GlassSurface(Modifier.widthIn(max = 520.dp).fillMaxWidth().heightIn(max = 380.dp), shape = RoundedCornerShape(26.dp), tone = GlassTone.Thick) {
                    LazyColumn(Modifier.padding(16.dp).animateContentSize()) {
                        items(details?.rows.orEmpty()) { (k, v) ->
                            Row(Modifier.padding(vertical = 4.dp)) {
                                Text(t(k), style = ScaiType.caption, color = ScaiColors.TextTertiary, modifier = Modifier.width(130.dp))
                                Text(v, style = ScaiType.caption, color = ScaiColors.TextPrimary)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ZoomableImage(m: LocalMedia) {
    val context = LocalContext.current
    val bmp by produceState<Bitmap?>(null, m.key) {
        value = withContext(Dispatchers.IO) { decodePreview(context, m) }
    }
    var scale by remember { mutableStateOf(1f) }
    var offset by remember { mutableStateOf(androidx.compose.ui.geometry.Offset.Zero) }
    Box(Modifier.fillMaxSize()
        .pointerInput(Unit) { detectTapGestures(onDoubleTap = { if (scale > 1.05f) { scale = 1f; offset = androidx.compose.ui.geometry.Offset.Zero } else scale = 2.5f }) }
        .pointerInput(Unit) { detectTransformGestures { _, pan, zoom, _ -> scale = (scale * zoom).coerceIn(1f, 8f); offset = if (scale <= 1f) androidx.compose.ui.geometry.Offset.Zero else offset + pan } },
        contentAlignment = Alignment.Center) {
        bmp?.let {
            Image(it.asImageBitmap(), m.name, Modifier.fillMaxSize().graphicsLayer { scaleX = scale; scaleY = scale; translationX = offset.x; translationY = offset.y }, contentScale = ContentScale.Fit)
        } ?: Text(t("Loading…"), color = ScaiColors.TextTertiary)
        if (m.kind == MediaKind.RAW) Box(Modifier.align(Alignment.TopCenter).padding(top = 110.dp)) { StatusPill(t("Embedded RAW preview — the original RAW file is unchanged"), ScaiColors.Info) }
    }
}

/** Decodes up to 4096 px on the long edge (full resolution for most phone-viewable output). */
private fun decodePreview(context: android.content.Context, m: LocalMedia): Bitmap? = runCatching {
    if (m.kind == MediaKind.RAW) {
        context.contentResolver.openInputStream(m.uri)?.use { androidx.exifinterface.media.ExifInterface(it).thumbnailBitmap }
            ?: context.contentResolver.loadThumbnail(m.uri, android.util.Size(2048, 2048), null)
    } else {
        val src = ImageDecoder.createSource(context.contentResolver, m.uri)
        ImageDecoder.decodeBitmap(src) { d, info, _ ->
            val longEdge = maxOf(info.size.width, info.size.height)
            if (longEdge > 4096) { val f = 4096f / longEdge; d.setTargetSize((info.size.width * f).toInt(), (info.size.height * f).toInt()) }
            d.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
        }
    }
}.getOrElse { runCatching { context.contentResolver.openInputStream(m.uri)?.use { BitmapFactory.decodeStream(it) } }.getOrNull() }

@Composable
private fun VideoPage(m: LocalMedia, active: Boolean) {
    var play by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        if (play && active) {
            AndroidView(factory = { ctx ->
                VideoView(ctx).apply {
                    setVideoURI(m.uri)
                    setMediaController(MediaController(ctx).also { it.setAnchorView(this) })
                    setOnPreparedListener { start() }
                }
            }, modifier = Modifier.fillMaxSize())
        } else {
            Icon(Icons.Rounded.PlayCircle, t("Play"), Modifier.size(84.dp).clickable { play = true }, tint = Color.White)
        }
    }
}

// ================================================================================ camera card

@Composable
private fun CameraCard(vm: AppViewModel) {
    val caps by vm.caps.collectAsState()
    val items by vm.cardItems.collectAsState()
    val loading by vm.cardLoading.collectAsState()
    val selected = remember { mutableStateListOf<String>() }
    var preview by remember { mutableStateOf<RemoteMediaItem?>(null) }
    var confirmDelete by remember { mutableStateOf<List<RemoteMediaItem>?>(null) }
    if (Capability.CONTENT_BROWSE !in caps) {
        GlassSurface(Modifier.padding(16.dp).fillMaxWidth(), shape = RoundedCornerShape(26.dp)) {
            EmptyState(Icons.Rounded.SdCard, t("Card browsing unavailable"),
                t("Connect the camera over USB with the USB connection mode set to MTP (file transfer), or use a Wi-Fi camera that supports contents transfer. In PC Remote mode only new captures are transferred."))
        }
        return
    }
    LaunchedEffect(Unit) { if (items.isEmpty()) vm.loadCard() }
    Box(Modifier.fillMaxSize()) {
        LazyVerticalGrid(GridCells.Adaptive(108.dp), Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 120.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Row(Modifier.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(if (loading) t("Reading the memory card…") else t("%d files on the card", items.size), style = ScaiType.caption, color = ScaiColors.TextSecondary, modifier = Modifier.weight(1f))
                    GlassIconButton(Icons.Rounded.Refresh, t("Refresh"), { vm.loadCard() }, size = 38.dp)
                    GlassButton(t("Import all"), { vm.importFromCard(items) }, icon = Icons.Rounded.Download)
                }
            }
            items(items, key = { it.id }) { item ->
                fun toggle() { if (item.id in selected) selected.remove(item.id) else selected.add(item.id) }
                Box(Modifier.animateItem(fadeInSpec = Motion.plain(), placementSpec = Motion.plain(), fadeOutSpec = Motion.plain())) {
                    CardThumb(vm, item, item.id in selected, onClick = { if (selected.isNotEmpty()) toggle() else preview = item }, onLongClick = { toggle() })
                }
            }
        }
        AnimatedVisibility(selected.isNotEmpty(), Modifier.align(Alignment.BottomCenter).padding(12.dp), enter = slideInVertically { it } + fadeIn(), exit = slideOutVertically { it } + fadeOut()) {
            GlassSurface(shape = RoundedCornerShape(26.dp), tone = GlassTone.Thick) {
                Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GlassIconButton(Icons.Rounded.Close, t("Cancel selection"), { selected.clear() }, size = 40.dp)
                    Text(t("%d selected", selected.size), style = ScaiType.headline, color = ScaiColors.TextPrimary)
                    if (Capability.CONTENT_DELETE in caps) {
                        GlassIconButton(Icons.Rounded.Delete, t("Delete from camera"), { confirmDelete = items.filter { it.id in selected } }, size = 40.dp)
                    }
                    GlassButton(t("Import"), { vm.importFromCard(items.filter { it.id in selected }); selected.clear() }, icon = Icons.Rounded.Download, prominent = true)
                }
            }
        }
    }
    confirmDelete?.let { list ->
        DeleteFromCameraDialog(vm, list, onConfirm = { vm.deleteFromCard(list); selected.clear(); confirmDelete = null }, onDismiss = { confirmDelete = null })
    }
    preview?.let { p -> CardPreview(vm, p, onImport = { vm.importFromCard(listOf(p)); preview = null }, onDismiss = { preview = null }) }
}

/**
 * Explicit confirmation before deleting originals on the camera card. States how many of the
 * files are not saved on this phone, and that the deletion cannot be undone.
 */
@Composable
private fun DeleteFromCameraDialog(vm: AppViewModel, items: List<RemoteMediaItem>, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    val notSaved by produceState<Int?>(null, items) { value = vm.countNotSaved(items) }
    Dialog(onDismissRequest = onDismiss) {
        GlassSurface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(28.dp), tone = GlassTone.Thick) {
            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(t("Delete %d file(s) from the camera's card?", items.size), style = ScaiType.headline, color = ScaiColors.TextPrimary)
                Text(t("The files are removed from the memory card in the camera. This cannot be undone. Copies already saved on this phone are kept."),
                    style = ScaiType.body, color = ScaiColors.TextSecondary)
                when (val n = notSaved) {
                    null -> Text(t("Checking which files are saved on this phone…"), style = ScaiType.caption, color = ScaiColors.TextTertiary)
                    0 -> StatusPill(t("All of them are saved on this phone"), ScaiColors.Good, icon = Icons.Rounded.CheckCircle)
                    else -> StatusPill(t("%d of them are NOT saved on this phone", n), ScaiColors.Warn, icon = Icons.Rounded.Warning)
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GlassButton(t("Cancel"), onDismiss)
                    GlassButton(t("Delete from camera"), onConfirm, icon = Icons.Rounded.Delete, enabled = notSaved != null)
                }
            }
        }
    }
}

/**
 * Preview of a file on the camera card. Only the camera's own embedded thumbnail is available
 * without transferring the file, so it is labelled as such; import shows the full image.
 */
@Composable
private fun CardPreview(vm: AppViewModel, item: RemoteMediaItem, onImport: () -> Unit, onDismiss: () -> Unit) {
    val bmp by produceState<Bitmap?>(null, item.id) {
        value = vm.cardThumb(item)?.let { b -> withContext(Dispatchers.Default) { BitmapFactory.decodeByteArray(b, 0, b.size) } }
    }
    val saved by produceState<Boolean?>(null, item.id) { value = vm.cardItemSaved(item) }
    Dialog(onDismissRequest = onDismiss) {
        GlassSurface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(28.dp), tone = GlassTone.Thick) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.fillMaxWidth().aspectRatio(1.5f).clip(RoundedCornerShape(16.dp)).background(Color.Black), contentAlignment = Alignment.Center) {
                    bmp?.let { Image(it.asImageBitmap(), item.name, Modifier.fillMaxSize(), contentScale = ContentScale.Fit) }
                        ?: Icon(if (item.kind == MediaKind.VIDEO) Icons.Rounded.Videocam else Icons.Rounded.Image, null, tint = ScaiColors.TextTertiary, modifier = Modifier.size(40.dp))
                }
                Text(item.name, style = ScaiType.headline, color = ScaiColors.TextPrimary)
                val facts = listOfNotNull(
                    item.kind.name.lowercase().replaceFirstChar { it.uppercase() },
                    item.size.takeIf { it > 0 }?.let { LocalMediaRepository.formatBytes(it) },
                    item.dateMillis?.let { DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(it)) },
                    if (item.width > 0) "${item.width} × ${item.height}" else null,
                )
                Text(facts.joinToString(" · "), style = ScaiType.caption, color = ScaiColors.TextSecondary)
                Text(t(if (bmp != null) "Camera thumbnail (low resolution). Import the file to see it in full." else "The camera provides no thumbnail for this file."),
                    style = ScaiType.caption, color = ScaiColors.TextTertiary)
                if (saved == true) StatusPill(t("Already saved on this phone"), ScaiColors.Good, icon = Icons.Rounded.CheckCircle)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GlassButton(t("Close"), onDismiss)
                    GlassButton(t("Import"), onImport, icon = Icons.Rounded.Download, prominent = true, enabled = saved != true)
                }
            }
        }
    }
}

@Composable
private fun CardThumb(vm: AppViewModel, item: RemoteMediaItem, selected: Boolean, onClick: () -> Unit, onLongClick: () -> Unit) {
    val bmp by produceState<Bitmap?>(null, item.id) {
        if (item.thumbnailAvailable) value = vm.cardThumb(item)?.let { b -> withContext(Dispatchers.Default) { BitmapFactory.decodeByteArray(b, 0, b.size) } }
    }
    val saved by produceState<Boolean?>(null, item.id) { value = vm.cardItemSaved(item) }
    val scale by animateFloatAsState(if (selected) 0.88f else 1f, Motion.bouncy(), label = "csel")
    Box(Modifier.aspectRatio(1f).graphicsLayer { scaleX = scale; scaleY = scale }.clip(RoundedCornerShape(10.dp)).background(Color.White.copy(alpha = 0.05f)).combinedClickable(onClick = onClick, onLongClick = onLongClick)) {
        bmp?.let { Image(it.asImageBitmap(), item.name, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
            ?: Text(item.name, style = ScaiType.caption, color = ScaiColors.TextTertiary, modifier = Modifier.align(Alignment.Center).padding(6.dp))
        Row(Modifier.align(Alignment.BottomStart).padding(5.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Badge(item.name.substringAfterLast('.').uppercase())
            if (item.size > 0) Badge(LocalMediaRepository.formatBytes(item.size))
        }
        if (selected) Icon(Icons.Rounded.CheckCircle, null, Modifier.align(Alignment.TopStart).padding(6.dp).size(22.dp), tint = ScaiColors.Info)
        // Distinguishes card files that already have a verified copy on this phone.
        if (saved == true) Icon(Icons.Rounded.PhoneAndroid, t("Already saved on this phone"), Modifier.align(Alignment.TopEnd).padding(6.dp).size(18.dp), tint = ScaiColors.Good)
    }
}

// ================================================================================ transfer center

@Composable
private fun TransferCenter(vm: AppViewModel) {
    val items by vm.transfers.collectAsState()
    val sum by vm.transferSummary.collectAsState()
    val settings by vm.settings.collectAsState()
    val active = items.filter { it.state == TransferState.RECEIVING || it.state == TransferState.VERIFYING }
    val pending = items.filter { it.state == TransferState.QUEUED }
    val failed = items.filter { it.state == TransferState.FAILED }
    val done = items.filter { it.state == TransferState.SAVED || it.state == TransferState.DUPLICATE || it.state == TransferState.SKIPPED || it.state == TransferState.CANCELLED }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 14.dp, end = 14.dp, bottom = 120.dp)) {
        item {
            TransferStatusCard(vm)
            Row(Modifier.padding(top = 10.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GlassButton(t(if (settings.transfer.paused) "Resume" else "Pause"), { vm.graph.transfers.setPaused(!settings.transfer.paused) },
                    icon = if (settings.transfer.paused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause, modifier = Modifier.weight(1f))
                GlassButton(t("Retry failed"), { vm.graph.transfers.retryAllFailed() }, icon = Icons.Rounded.Replay, enabled = sum.failed > 0, modifier = Modifier.weight(1f))
                GlassButton(t("Clear"), { vm.graph.transfers.clearFinished() }, enabled = done.isNotEmpty(), modifier = Modifier.weight(0.8f))
            }
        }
        if (items.isEmpty()) item { EmptyState(Icons.Rounded.SyncAlt, t("No transfers yet"), t("Captures and imports appear here with their verification result.")) }
        section("Active", active, vm)
        section("Pending", pending, vm)
        section("Failed", failed, vm)
        section("Completed & history", done.take(200), vm)
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.section(title: String, list: List<TransferRecord>, vm: AppViewModel) {
    if (list.isEmpty()) return
    item(key = "h_$title") { SectionHeader("${t(title)} · ${list.size}") }
    items(list, key = { it.id }) { r ->
        // Transfers move between sections (active → saved) with motion instead of jumping.
        Box(Modifier.animateItem(fadeInSpec = Motion.plain(), placementSpec = Motion.plain(), fadeOutSpec = Motion.plain())) { TransferRow(r, vm) }
    }
}

@Composable
private fun TransferRow(r: TransferRecord, vm: AppViewModel) {
    val color = when (r.state) {
        TransferState.SAVED -> ScaiColors.Good; TransferState.FAILED -> ScaiColors.Rec; TransferState.RECEIVING, TransferState.VERIFYING -> ScaiColors.Info
        TransferState.DUPLICATE, TransferState.SKIPPED -> ScaiColors.TextSecondary; TransferState.QUEUED -> ScaiColors.Warn; TransferState.CANCELLED -> ScaiColors.TextTertiary
    }
    GlassSurface(Modifier.fillMaxWidth().padding(vertical = 4.dp).animateContentSize(Motion.plain()), shape = RoundedCornerShape(20.dp), tone = GlassTone.Regular, elevation = 4.dp) {
        Column(Modifier.padding(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(r.savedName ?: r.name, style = ScaiType.headline, color = ScaiColors.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(listOfNotNull(r.cameraModel.takeIf { it.isNotBlank() }, t(r.origin.name.lowercase().replace('_', ' ').replaceFirstChar { it.uppercase() }),
                        if (r.expectedSize > 0) LocalMediaRepository.formatBytes(r.expectedSize) else null, r.destLabel).joinToString(" · "),
                        style = ScaiType.caption, color = ScaiColors.TextSecondary, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                StatusPill(t(when (r.state) {
                    TransferState.SAVED -> "Saved"; TransferState.FAILED -> "Failed"; TransferState.RECEIVING -> "Receiving"; TransferState.VERIFYING -> "Verifying"
                    TransferState.QUEUED -> "Pending"; TransferState.DUPLICATE -> "Duplicate"; TransferState.SKIPPED -> "Skipped"; TransferState.CANCELLED -> "Cancelled"
                }), color)
            }
            if (r.state == TransferState.RECEIVING || r.state == TransferState.VERIFYING) {
                Spacer(Modifier.height(8.dp))
                LiquidProgress(r.progress, color = ScaiColors.Info)
                Text("${LocalMediaRepository.formatBytes(r.bytes)} / ${LocalMediaRepository.formatBytes(r.expectedSize)} · ${LocalMediaRepository.formatBytes(r.speed)}/s",
                    style = ScaiType.mono, color = ScaiColors.TextTertiary, modifier = Modifier.padding(top = 4.dp))
            }
            r.error?.takeIf { it.isNotBlank() }?.let { Text(t(it), style = ScaiType.caption, color = if (r.state == TransferState.FAILED) ScaiColors.Rec else ScaiColors.TextTertiary, modifier = Modifier.padding(top = 6.dp)) }
            if (r.state == TransferState.SAVED && r.sha256 != null) Text("SHA-256 ${r.sha256.take(12)}… · ${t("verified")}", style = ScaiType.mono, color = ScaiColors.TextTertiary, modifier = Modifier.padding(top = 4.dp))
            if (r.state == TransferState.FAILED || r.state == TransferState.QUEUED || r.state == TransferState.RECEIVING) {
                Row(Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (r.state == TransferState.FAILED && r.retryable) GlassButton(t("Retry"), { vm.graph.transfers.retry(r.id) }, icon = Icons.Rounded.Replay)
                    if (r.state != TransferState.FAILED) GlassButton(t("Cancel"), { vm.graph.transfers.cancel(r.id) })
                    if (r.state == TransferState.FAILED) GlassButton(t("Remove"), { vm.graph.transfers.remove(r.id) })
                }
            }
        }
    }
}

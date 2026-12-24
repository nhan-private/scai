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
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Compare
import androidx.compose.material.icons.rounded.RawOn
import androidx.compose.material.icons.automirrored.rounded.RotateRight
import androidx.compose.material.icons.automirrored.rounded.ViewList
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
import androidx.compose.material.icons.automirrored.rounded.Sort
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.core.content.ContextCompat
import androidx.core.graphics.scale
import androidx.documentfile.provider.DocumentFile
import app.scai.core.camera.Capability
import app.scai.core.camera.MediaKind
import app.scai.core.camera.RemoteMediaItem
import app.scai.core.media.LocalMedia
import app.scai.core.media.LocalMediaRepository
import app.scai.core.media.ArwDecoder
import app.scai.core.media.DateRange
import app.scai.core.media.MediaCollection
import app.scai.core.media.MediaDetails
import app.scai.core.media.MediaFilter
import app.scai.core.media.MediaFormat
import app.scai.core.media.MediaGrouping
import app.scai.core.media.MediaLocation
import app.scai.core.media.MediaQuery
import app.scai.core.media.MediaSort
import app.scai.core.media.MetaSource
import app.scai.core.media.RenameResult
import app.scai.core.media.StorageReport
import app.scai.core.media.ResolutionBucket
import app.scai.core.media.SizeBucket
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
import app.scai.ui.I18n
import app.scai.ui.LocalLanguage
import app.scai.ui.theme.Motion
import app.scai.ui.theme.ScaiColors
import app.scai.ui.theme.ScaiType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.DateFormat
import java.util.Date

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

/** Date presets for the library filter; ranges are computed against the phone's clock and time zone. */
internal enum class DatePreset(val label: String) { ANY("Any date"), TODAY("Today"), WEEK("Last 7 days"), MONTH("Last 30 days"), YEAR("This year");
    fun range(now: Long = System.currentTimeMillis()): DateRange {
        val c = java.util.Calendar.getInstance().apply { timeInMillis = now; set(java.util.Calendar.HOUR_OF_DAY, 0); set(java.util.Calendar.MINUTE, 0); set(java.util.Calendar.SECOND, 0); set(java.util.Calendar.MILLISECOND, 0) }
        return when (this) {
            ANY -> DateRange()
            TODAY -> DateRange(c.timeInMillis, null)
            WEEK -> DateRange(now - 7 * 86_400_000L, null)
            MONTH -> DateRange(now - 30 * 86_400_000L, null)
            YEAR -> DateRange(c.apply { set(java.util.Calendar.DAY_OF_YEAR, 1) }.timeInMillis, null)
        }
    }
}

internal fun collectionLabel(c: MediaCollection) = when (c) {
    MediaCollection.ALL -> "All"; MediaCollection.PHOTOS -> "Photos"; MediaCollection.VIDEOS -> "Videos"; MediaCollection.RAW -> "RAW"
    MediaCollection.JPEG -> "JPEG"; MediaCollection.HEIF -> "HEIF"; MediaCollection.RECENT -> "Recently added"
    MediaCollection.FAVORITES -> "Favourites"; MediaCollection.DOWNLOADS -> "From camera"
}

internal fun sortLabel(s: MediaSort) = when (s) {
    MediaSort.NEWEST -> "Newest first"; MediaSort.OLDEST -> "Oldest first"; MediaSort.NAME -> "Name"; MediaSort.SIZE -> "Largest first"; MediaSort.TYPE -> "File type"
}

@Composable
private fun PhoneLibrary(vm: AppViewModel) {
    val context = LocalContext.current
    val items by vm.graph.media.items.collectAsState()
    val favorites by vm.graph.media.favorites.collectAsState()
    val albums by vm.graph.media.albums.collectAsState()
    val loading by vm.graph.media.loading.collectAsState()
    var all by rememberSaveable { mutableStateOf(false) }
    var collection by rememberSaveable { mutableStateOf(MediaCollection.ALL) }
    var sort by rememberSaveable { mutableStateOf(MediaSort.NEWEST) }
    var grouping by rememberSaveable { mutableStateOf(MediaGrouping.NONE) }
    var listView by rememberSaveable { mutableStateOf(false) }
    var datePreset by rememberSaveable { mutableStateOf(DatePreset.ANY) }
    var models by remember { mutableStateOf(emptySet<String>()) }
    var resolutions by remember { mutableStateOf(emptySet<ResolutionBucket>()) }
    var sizes by remember { mutableStateOf(emptySet<SizeBucket>()) }
    var album by rememberSaveable { mutableStateOf<Long?>(null) }
    var query by rememberSaveable { mutableStateOf("") }
    val selected = remember { mutableStateListOf<String>() }
    var viewerIndex by remember { mutableStateOf<Int?>(null) }
    var sortPicker by remember { mutableStateOf(false) }
    var filterSheet by remember { mutableStateOf(false) }
    var storagePanel by remember { mutableStateOf(false) }
    var albumPicker by remember { mutableStateOf(false) }
    var newAlbum by remember { mutableStateOf(false) }
    var renaming by remember { mutableStateOf<LocalMedia?>(null) }
    var pendingRename by remember { mutableStateOf<Pair<LocalMedia, String>?>(null) }
    var confirmDelete by remember { mutableStateOf<List<LocalMedia>?>(null) }
    val scope = rememberCoroutineScope()
    val savedCount by vm.transferSummary.collectAsState()

    LaunchedEffect(all, savedCount.savedThisSession) { vm.refreshLibrary(all) }

    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { r ->
        if (r.values.any { it }) all = true else vm.toast("Permission is needed to show photos and videos that SCAI did not save.")
    }
    val deleteLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { vm.refreshLibrary(all) }
    fun handleRename(r: RenameResult, retry: (() -> Unit)?) = when (r) {
        is RenameResult.Done -> { pendingRename = null; vm.toast("Renamed to ${r.media.name}") }
        is RenameResult.Invalid -> { pendingRename = null; vm.toast(r.reason) }
        is RenameResult.Failed -> { pendingRename = null; vm.toast(r.reason) }
        is RenameResult.NeedsPermission -> retry?.invoke() ?: run { pendingRename = null; vm.toast("Android did not allow SCAI to rename this file") }
    }
    val writeLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { res ->
        val p = pendingRename
        if (p != null && res.resultCode == android.app.Activity.RESULT_OK) vm.renameMedia(p.first, p.second) { handleRename(it, null) }
        else pendingRename = null
    }
    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { tree ->
        if (tree != null) {
            val chosen = items.filter { it.key in selected }
            scope.launch {
                val n = withContext(Dispatchers.IO) { exportTo(context, tree, chosen) }
                vm.toast("Exported $n of ${chosen.size} file(s)")
            }
        }
    }

    // The date range is fixed when the preset is picked, so the query does not re-run on every recomposition.
    val range = remember(datePreset) { datePreset.range() }
    val filter = MediaFilter(collection, query, range, models, resolutions, sizes)
    // Section dates follow SCAI's language setting, not only the phone's locale.
    val lang = app.scai.ui.LocalLanguage.current
    val dayFormat = remember(lang) { DateFormat.getDateInstance(DateFormat.FULL, if (lang == "vi") java.util.Locale("vi", "VN") else java.util.Locale.getDefault()) }
    // Filtering, sorting and grouping work on the metadata list only (no file is opened) and run
    // off the main thread; the previous result stays on screen until the new one is ready.
    var sections by remember { mutableStateOf(emptyList<app.scai.core.media.MediaSection<LocalMedia>>()) }
    var computed by remember { mutableStateOf(false) }
    LaunchedEffect(items, filter, sort, grouping, favorites, album, albums, dayFormat) {
        val albumUris = album?.let { id -> albums.firstOrNull { it.id == id }?.uris?.toSet() }
        sections = withContext(Dispatchers.Default) {
            val list = MediaQuery.run(items, filter, sort, favorites).let { l -> if (albumUris == null) l else l.filter { it.key in albumUris } }
            MediaQuery.group(list, grouping) { dayFormat.format(Date(it)) }
        }
        computed = true
    }
    val ordered = remember(sections) { sections.flatMap { it.items } }
    val indexOf = remember(ordered) { ordered.withIndex().associate { (i, m) -> m.key to i } }
    val availableModels = remember(items) { MediaQuery.models(items) }
    val selecting = selected.isNotEmpty()
    val refinedCount = (if (datePreset != DatePreset.ANY) 1 else 0) + models.size + resolutions.size + sizes.size

    Box(Modifier.fillMaxSize()) {
        LazyVerticalGrid(
            if (listView) GridCells.Fixed(1) else GridCells.Adaptive(108.dp), Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 120.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            item(span = { GridItemSpan(maxLineSpan) }, key = "header") {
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
                        GlassChip(if (refinedCount > 0) t("Filters · %d", refinedCount) else t("Filters"), refinedCount > 0, { filterSheet = true }, icon = Icons.Rounded.FilterList)
                        GlassChip(t(sortLabel(sort)), false, { sortPicker = true }, icon = Icons.AutoMirrored.Rounded.Sort)
                        GlassChip(t(if (listView) "List" else "Grid"), false, { listView = !listView },
                            icon = if (listView) Icons.AutoMirrored.Rounded.ViewList else Icons.Rounded.GridView)
                        GlassChip(t("Storage"), false, { storagePanel = true }, icon = Icons.Rounded.Storage)
                    }
                    Spacer(Modifier.height(6.dp))
                    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        MediaCollection.entries.forEach { c -> GlassChip(t(collectionLabel(c)), collection == c, { collection = c }) }
                    }
                    if (albums.isNotEmpty()) {
                        Spacer(Modifier.height(6.dp))
                        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            GlassChip(t("All albums"), album == null, { album = null }, icon = Icons.Rounded.PhotoLibrary)
                            albums.forEach { a -> GlassChip("${a.name} · ${a.uris.size}", album == a.id, { album = if (album == a.id) null else a.id }) }
                        }
                    }
                    val stats = remember(items) { vm.graph.media.storageStats() }
                    Text(if (stats.totalBytes > 0) t("%d items · %s · %s free on device", ordered.size, LocalMediaRepository.formatBytes(ordered.sumOf { it.size }), LocalMediaRepository.formatBytes(stats.freeBytes))
                        else t("%d items · %s", ordered.size, LocalMediaRepository.formatBytes(ordered.sumOf { it.size })),
                        style = ScaiType.caption, color = ScaiColors.TextTertiary, modifier = Modifier.padding(top = 8.dp, start = 4.dp))
                    if (stats.totalBytes > 0 && stats.freeBytes in 0 until StorageReport.LOW_SPACE_BYTES) {
                        Spacer(Modifier.height(6.dp))
                        StatusPill(t("Phone storage is low — large transfers may fail"), ScaiColors.Warn, icon = Icons.Rounded.Warning)
                    }
                    Row(Modifier.padding(top = 6.dp).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        MediaGrouping.entries.forEach { g ->
                            GlassChip(t(when (g) { MediaGrouping.NONE -> "No grouping"; MediaGrouping.DATE -> "By date"; MediaGrouping.TYPE -> "By file type" }), grouping == g, { grouping = g })
                        }
                    }
                }
            }
            if (loading && items.isEmpty()) item(span = { GridItemSpan(maxLineSpan) }, key = "loading") {
                Text(t("Loading the library…"), style = ScaiType.body, color = ScaiColors.TextTertiary, modifier = Modifier.padding(24.dp))
            }
            if (ordered.isEmpty() && !loading && computed) item(span = { GridItemSpan(maxLineSpan) }, key = "empty") {
                if (items.isEmpty()) EmptyState(Icons.Rounded.PhotoLibrary, t("No photos or videos yet"),
                    t("Photos captured or imported with SCAI appear here after they are saved and verified."))
                else EmptyState(Icons.Rounded.Search, t("Nothing matches"), t("No file matches the search and filters. Change or reset the filters."))
            }
            sections.forEach { sec ->
                if (sec.title.isNotEmpty()) item(span = { GridItemSpan(maxLineSpan) }, key = "sec_${sec.title}") {
                    Text("${sec.title} · ${sec.items.size}", style = ScaiType.label, color = ScaiColors.TextSecondary, modifier = Modifier.padding(top = 10.dp, bottom = 2.dp, start = 4.dp))
                }
                items(sec.items, key = { it.key }) { m ->
                    val onClick: () -> Unit = { if (selecting) { if (m.key in selected) selected.remove(m.key) else selected.add(m.key) } else viewerIndex = indexOf[m.key] ?: 0 }
                    val onLong: () -> Unit = { if (m.key !in selected) selected.add(m.key) }
                    Box(Modifier.animateItem(fadeInSpec = Motion.plain(), placementSpec = Motion.plain(), fadeOutSpec = Motion.plain())) {
                        if (listView) ListRow(vm, m, m.key in favorites, m.key in selected, selecting, onClick, onLong)
                        else Thumb(vm, m, m.key in favorites, m.key in selected, selecting, onClick = onClick, onLongClick = onLong)
                    }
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
                    GlassIconButton(Icons.Rounded.SelectAll, t("Select all"), { selected.clear(); selected.addAll(ordered.map { it.key }) }, size = 40.dp)
                    GlassIconButton(Icons.Rounded.Favorite, t("Favourite"), { vm.graph.media.setFavorite(chosen, !chosen.all { it.key in favorites }) }, size = 40.dp)
                    if (chosen.size == 1) GlassIconButton(Icons.Rounded.Edit, t("Rename"), { renaming = chosen.first() }, size = 40.dp)
                    GlassIconButton(Icons.Rounded.CreateNewFolder, t("Add to album"), { albumPicker = true }, size = 40.dp)
                    GlassIconButton(Icons.Rounded.Share, t("Share"), { share(context, chosen) }, size = 40.dp)
                    GlassIconButton(Icons.Rounded.Download, t("Export to folder"), { exportLauncher.launch(null) }, size = 40.dp)
                    if (chosen.any { it.location != MediaLocation.GALLERY }) GlassIconButton(Icons.Rounded.AddPhotoAlternate, t("Save to Gallery"), {
                        vm.saveToGallery(chosen) { vm.refreshLibrary(all) }; selected.clear()
                    }, size = 40.dp)
                    GlassIconButton(Icons.Rounded.Delete, t("Delete"), { confirmDelete = chosen }, size = 40.dp, active = true, activeColor = ScaiColors.Rec)
                }
            }
        }
    }
    if (sortPicker) OptionPicker(t("Sort by"), MediaSort.entries.map { it.name to t(sortLabel(it)) },
        sort.name, { sort = MediaSort.valueOf(it); sortPicker = false }, { sortPicker = false })
    if (filterSheet) FilterSheet(datePreset, { datePreset = it }, availableModels, models, { models = it }, resolutions, { resolutions = it }, sizes, { sizes = it },
        onReset = { datePreset = DatePreset.ANY; models = emptySet(); resolutions = emptySet(); sizes = emptySet() }, onDismiss = { filterSheet = false })
    if (storagePanel) StoragePanel(vm, onDismiss = { storagePanel = false })
    if (albumPicker) OptionPicker(t("Add to album"), listOf("__new" to t("New album…")) + albums.map { it.id.toString() to it.name }, null, { k ->
        albumPicker = false
        if (k == "__new") newAlbum = true else { vm.graph.media.addToAlbum(k.toLong(), items.filter { it.key in selected }); selected.clear() }
    }, { albumPicker = false })
    if (newAlbum) NameDialog(t("New album"), onDone = { name ->
        newAlbum = false
        if (name.isNotBlank()) { vm.graph.media.createAlbum(name, items.filter { it.key in selected }); selected.clear() }
    })
    renaming?.let { m ->
        NameDialog(t("Rename"), initial = m.name.substringBeforeLast('.'), confirm = t("Rename"),
            note = t("The extension (.%s) and the file's contents and metadata are kept.", m.name.substringAfterLast('.', "")),
            validate = { LocalMediaRepository.validateName(it.trim()) }) { name ->
            renaming = null
            if (name.isNotBlank()) {
                selected.clear()
                vm.renameMedia(m, name) { r ->
                    handleRename(r) {
                        pendingRename = m to name
                        writeLauncher.launch(IntentSenderRequest.Builder((r as RenameResult.NeedsPermission).intent.intentSender).build())
                    }
                }
            }
        }
    }
    confirmDelete?.let { list ->
        DeleteFromPhoneDialog(list, onConfirm = {
            confirmDelete = null; selected.clear()
            vm.deleteMedia(list) { pi -> deleteLauncher.launch(IntentSenderRequest.Builder(pi.intentSender).build()) }
        }, onDismiss = { confirmDelete = null })
    }
    viewerIndex?.let { start -> Viewer(vm, ordered, start, favorites, onClose = { viewerIndex = null }, onDelete = { m -> confirmDelete = listOf(m) }) }
}

/**
 * Confirmation before deleting from the phone. Says where the files are and that the camera's
 * card is not touched; Android may ask again for Gallery files SCAI did not create.
 */
@Composable
private fun DeleteFromPhoneDialog(items: List<LocalMedia>, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    Dialog(onDismissRequest = onDismiss) {
        GlassSurface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(28.dp), tone = GlassTone.Thick) {
            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(if (items.size == 1) t("Delete %s from this phone?", items.first().name) else t("Delete %d files from this phone?", items.size),
                    style = ScaiType.headline, color = ScaiColors.TextPrimary)
                Text(t("The files are removed from this phone. Files on the camera's memory card are not affected."), style = ScaiType.body, color = ScaiColors.TextSecondary)
                if (items.any { it.location == MediaLocation.GALLERY })
                    Text(t("For Gallery files, Android may ask you to confirm again."), style = ScaiType.caption, color = ScaiColors.TextTertiary)
                Text(LocalMediaRepository.formatBytes(items.sumOf { it.size }), style = ScaiType.mono, color = ScaiColors.TextTertiary)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GlassButton(t("Cancel"), onDismiss)
                    GlassButton(t("Delete"), onConfirm, icon = Icons.Rounded.Delete)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FilterSheet(
    date: DatePreset, onDate: (DatePreset) -> Unit,
    models: List<String>, chosenModels: Set<String>, onModels: (Set<String>) -> Unit,
    res: Set<ResolutionBucket>, onRes: (Set<ResolutionBucket>) -> Unit,
    sizes: Set<SizeBucket>, onSizes: (Set<SizeBucket>) -> Unit,
    onReset: () -> Unit, onDismiss: () -> Unit,
) {
    fun <T> Set<T>.toggle(v: T) = if (v in this) this - v else this + v
    Dialog(onDismissRequest = onDismiss) {
        GlassSurface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(28.dp), tone = GlassTone.Thick) {
            Column(Modifier.padding(18.dp).heightIn(max = 600.dp)) {
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(t("Filters"), style = ScaiType.title, color = ScaiColors.TextPrimary)
                Text(t("All filters apply together. Within a group, any selected value matches."), style = ScaiType.caption, color = ScaiColors.TextTertiary)
                SectionHeader(t("Date"))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    DatePreset.entries.forEach { d -> GlassChip(t(d.label), date == d, { onDate(d) }) }
                }
                SectionHeader(t("Camera"))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    models.forEach { m -> GlassChip(t(m), m in chosenModels, { onModels(chosenModels.toggle(m)) }) }
                }
                Text(t("The camera is known only for files SCAI received from a camera. Others count as \"Unknown camera\"."), style = ScaiType.caption, color = ScaiColors.TextTertiary)
                SectionHeader(t("Resolution"))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    ResolutionBucket.entries.forEach { r -> GlassChip(t(r.label), r in res, { onRes(res.toggle(r)) }) }
                }
                Text(t("Resolution comes from Android's media index; files in SCAI's private library and in a chosen folder count as \"Unknown\"."), style = ScaiType.caption, color = ScaiColors.TextTertiary)
                SectionHeader(t("File size"))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    SizeBucket.entries.forEach { s -> GlassChip(t(s.label), s in sizes, { onSizes(sizes.toggle(s)) }) }
                }
            }
                Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GlassButton(t("Reset"), onReset)
                    GlassButton(t("Done"), onDismiss, prominent = true)
                }
            }
        }
    }
}

/** Storage overview and a cache clear that cannot remove media, LUTs, presets or running transfers. */
@Composable
private fun StoragePanel(vm: AppViewModel, onDismiss: () -> Unit) {
    var tick by remember { mutableStateOf(0) }
    val r by produceState<StorageReport?>(null, tick) { value = withContext(Dispatchers.IO) { vm.storageReport() } }
    val fmt = LocalMediaRepository::formatBytes
    Dialog(onDismissRequest = onDismiss) {
        GlassSurface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(28.dp), tone = GlassTone.Thick) {
            Column(Modifier.padding(18.dp).heightIn(max = 640.dp)) {
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(t("Storage"), style = ScaiType.title, color = ScaiColors.TextPrimary)
                val rep = r
                if (rep == null) { Text(t("Loading…"), style = ScaiType.body, color = ScaiColors.TextTertiary) } else {
                if (rep.deviceTotalBytes > 0) {
                    Text(t("%s free of %s on this phone", fmt(rep.deviceFreeBytes), fmt(rep.deviceTotalBytes)), style = ScaiType.body, color = ScaiColors.TextPrimary)
                    LiquidProgress(1f - rep.deviceFreeBytes.toFloat() / rep.deviceTotalBytes, color = if (rep.lowSpace) ScaiColors.Warn else ScaiColors.Info)
                } else Text(t("Android did not report the free space."), style = ScaiType.body, color = ScaiColors.TextTertiary)
                if (rep.lowSpace) StatusPill(t("Phone storage is low — large transfers may fail"), ScaiColors.Warn, icon = Icons.Rounded.Warning)
                SectionHeader(t("Library · %d files · %s", rep.libraryCount, fmt(rep.libraryBytes)))
                rep.byFormat.forEach { (k, n, b) -> KeyValueLine(t(k), "$n · ${fmt(b)}") }
                if (rep.byLocation.isNotEmpty()) SectionHeader(t("Where the files are"))
                rep.byLocation.forEach { (k, n, b) ->
                    KeyValueLine(t(when (k) { "GALLERY" -> "Gallery"; "PRIVATE" -> "SCAI private library"; "FOLDER" -> "Chosen folder"; else -> k }), "$n · ${fmt(b)}")
                }
                SectionHeader(t("Cache"))
                KeyValueLine(t("Thumbnails in memory"), "${fmt(rep.thumbnailMemoryBytes)} / ${fmt(rep.thumbnailMemoryMaxBytes)}")
                KeyValueLine(t("Camera thumbnails in memory"), fmt(rep.cardThumbBytes))
                KeyValueLine(t("Cache files"), fmt(rep.cacheBytes))
                KeyValueLine(t("Transfer files in progress (kept)"), fmt(rep.transferTempBytes))
                }
                Text(t("Clearing the cache removes thumbnails and temporary files only. Photos, videos, LUTs, presets and transfers in progress are kept."),
                    style = ScaiType.caption, color = ScaiColors.TextTertiary)
            }
                Row(Modifier.padding(top = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GlassButton(t("Close"), onDismiss)
                    GlassButton(t("Clear cache"), { vm.clearCaches { tick++ } }, enabled = r != null, icon = Icons.Rounded.CleaningServices, prominent = true)
                }
            }
        }
    }
}

@Composable
private fun KeyValueLine(k: String, v: String) {
    Row(Modifier.fillMaxWidth()) {
        Text(k, style = ScaiType.caption, color = ScaiColors.TextSecondary, modifier = Modifier.weight(1f))
        Text(v, style = ScaiType.mono, color = ScaiColors.TextPrimary)
    }
}

@Composable
private fun ListRow(vm: AppViewModel, m: LocalMedia, fav: Boolean, sel: Boolean, selecting: Boolean, onClick: () -> Unit, onLongClick: () -> Unit) {
    val bmp by produceState(vm.graph.media.cachedThumb(m.key), m.key) { if (value == null) value = vm.graph.media.thumbnail(m) }
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(if (sel) ScaiColors.Info.copy(alpha = 0.18f) else Color.White.copy(alpha = 0.04f))
        .combinedClickable(onClick = onClick, onLongClick = onLongClick).padding(6.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(56.dp).clip(RoundedCornerShape(8.dp)).background(Color.White.copy(alpha = 0.05f))) {
            bmp?.let { Image(it.asImageBitmap(), m.name, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
        }
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(m.name, style = ScaiType.body, color = ScaiColors.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(listOfNotNull(MediaFormat.of(m.name, m.mime).label, LocalMediaRepository.formatBytes(m.size),
                if (m.width > 0) "${m.width}×${m.height}" else null,
                if (m.kind == MediaKind.VIDEO && m.durationMs > 0) LocalMediaRepository.formatDuration(m.durationMs) else null,
                DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(m.dateMillis))).joinToString(" · "),
                style = ScaiType.caption, color = ScaiColors.TextTertiary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            m.cameraModel?.let { Text(t("From %s", t(it)), style = ScaiType.caption, color = ScaiColors.TextTertiary, maxLines = 1) }
        }
        if (m.location == MediaLocation.PRIVATE) Badge(t("Private"))
        if (fav) Icon(Icons.Rounded.Favorite, null, Modifier.padding(start = 6.dp).size(16.dp), tint = Color.White)
        if (selecting) Icon(if (sel) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked, null, Modifier.padding(start = 6.dp).size(20.dp), tint = if (sel) ScaiColors.Info else ScaiColors.TextTertiary)
    }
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
        .combinedClickable(onClick = onClick, onLongClick = onLongClick).semantics { contentDescription = m.name }) {
        bmp?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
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
private fun NameDialog(title: String, initial: String = "", confirm: String? = null, note: String? = null, validate: (String) -> String? = { null }, onDone: (String) -> Unit) {
    var text by remember { mutableStateOf(initial) }
    val error = if (text.isBlank()) null else validate(text)
    Dialog(onDismissRequest = { onDone("") }) {
        GlassSurface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(28.dp), tone = GlassTone.Thick) {
            Column(Modifier.padding(20.dp)) {
                Text(title, style = ScaiType.title, color = ScaiColors.TextPrimary)
                Spacer(Modifier.height(12.dp))
                GlassSurface(Modifier.fillMaxWidth().height(46.dp), shape = RoundedCornerShape(14.dp), tone = GlassTone.Regular, elevation = 0.dp) {
                    BasicTextField(text, { text = it }, singleLine = true, textStyle = ScaiType.body.copy(color = ScaiColors.TextPrimary),
                        cursorBrush = SolidColor(Color.White), modifier = Modifier.fillMaxWidth().padding(14.dp))
                }
                note?.let { Text(it, style = ScaiType.caption, color = ScaiColors.TextTertiary, modifier = Modifier.padding(top = 8.dp)) }
                error?.let { Text(t(it), style = ScaiType.caption, color = ScaiColors.Rec, modifier = Modifier.padding(top = 6.dp)) }
                Spacer(Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    GlassButton(t("Cancel"), { onDone("") }, Modifier.weight(1f))
                    GlassButton(confirm ?: t("Create"), { onDone(text) }, Modifier.weight(1f), prominent = true, enabled = text.isNotBlank() && error == null)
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
    // View-only adjustments: rotation and LUT preview never change the file.
    var rotation by remember { mutableStateOf(0) }
    var lutOn by remember { mutableStateOf(false) }
    // Phase 17.5: opt-in decoding of the RAW sensor data (basic, uncalibrated); off = embedded preview.
    var rawDecode by remember { mutableStateOf(false) }
    val settings by vm.settings.collectAsState()
    val lutFile = settings.monitor.lutFile
    val context = LocalContext.current
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            HorizontalPager(pager, Modifier.fillMaxSize(), beyondViewportPageCount = 1) { page ->
                val m = items[page]
                if (m.kind == MediaKind.VIDEO) VideoPage(m, page == pager.currentPage)
                else ZoomableImage(vm, m, if (page == pager.currentPage) rotation else 0, if (lutOn && page == pager.currentPage) lutFile else null, settings.monitor.lutIntensity,
                    rawDecode = rawDecode && page == pager.currentPage)
            }
            val cur = items[pager.currentPage.coerceIn(0, items.lastIndex)]
            LaunchedEffect(cur.key) { rotation = 0 }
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
            if (lutOn && lutFile != null && cur.kind != MediaKind.VIDEO) Box(Modifier.align(Alignment.TopCenter).windowInsetsPadding(WindowInsets.safeDrawing).padding(top = 76.dp)) {
                StatusPill(t("LUT preview (view only) · %s", lutFile.substringBeforeLast('.')), ScaiColors.Info)
            }
            Row(Modifier.align(Alignment.BottomCenter).windowInsetsPadding(WindowInsets.safeDrawing).padding(16.dp).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                val fav = cur.key in favorites
                GlassIconButton(if (fav) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder, t("Favourite"), { vm.graph.media.setFavorite(listOf(cur), !fav) }, active = fav, activeColor = ScaiColors.Rec)
                GlassIconButton(Icons.Rounded.Info, t("Info"), { info = !info }, active = info)
                if (cur.kind != MediaKind.VIDEO) {
                    GlassIconButton(Icons.AutoMirrored.Rounded.RotateRight, t("Rotate view"), { rotation = (rotation + 90) % 360 })
                    if (cur.kind == MediaKind.RAW) GlassIconButton(Icons.Rounded.RawOn, t("Decode RAW data"), { rawDecode = !rawDecode }, active = rawDecode)
                    if (lutFile != null) GlassIconButton(Icons.Rounded.Compare, t("LUT before / after"), { lutOn = !lutOn }, active = lutOn)
                }
                GlassIconButton(Icons.Rounded.Share, t("Share"), { share(context, listOf(cur)) })
                if (cur.location != MediaLocation.GALLERY) GlassIconButton(Icons.Rounded.AddPhotoAlternate, t("Save to Gallery"), { vm.saveToGallery(listOf(cur)) { vm.refreshLibrary(false) } })
                GlassIconButton(Icons.Rounded.Delete, t("Delete"), { onDelete(cur); onClose() })
            }
            AnimatedVisibility(info, Modifier.align(Alignment.BottomCenter).windowInsetsPadding(WindowInsets.safeDrawing).padding(start = 12.dp, end = 12.dp, bottom = 80.dp),
                enter = slideInVertically(Motion.plain()) { it } + fadeIn(), exit = slideOutVertically(Motion.plain()) { it } + fadeOut()) {
                val details by produceState<MediaDetails?>(null, cur.key) { value = vm.graph.media.details(cur) }
                GlassSurface(Modifier.widthIn(max = 520.dp).fillMaxWidth().heightIn(max = 400.dp), shape = RoundedCornerShape(26.dp), tone = GlassTone.Thick) {
                    LazyColumn(Modifier.padding(16.dp).animateContentSize()) {
                        val groups = details?.rows.orEmpty().groupBy { it.source }
                        listOf(MetaSource.FILE, MetaSource.ANDROID, MetaSource.TRANSFER).forEach { src ->
                            val rows = groups[src].orEmpty()
                            if (rows.isEmpty()) return@forEach
                            item(key = "h_$src") {
                                Text(t(when (src) { MetaSource.FILE -> "Read from the file"; MetaSource.ANDROID -> "From Android"; MetaSource.TRANSFER -> "From SCAI's transfer record" }),
                                    style = ScaiType.label, color = ScaiColors.Info, modifier = Modifier.padding(top = 6.dp, bottom = 2.dp))
                            }
                            items(rows) { row ->
                                Row(Modifier.padding(vertical = 3.dp)) {
                                    Text(t(row.label), style = ScaiType.caption, color = ScaiColors.TextTertiary, modifier = Modifier.width(130.dp))
                                    Text(t(row.value), style = ScaiType.caption, color = ScaiColors.TextPrimary)
                                }
                            }
                        }
                        if (details != null && groups[MetaSource.FILE].isNullOrEmpty()) item(key = "nofile") {
                            Text(t("No metadata could be read from the file."), style = ScaiType.caption, color = ScaiColors.TextTertiary, modifier = Modifier.padding(top = 6.dp))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ZoomableImage(vm: AppViewModel, m: LocalMedia, rotation: Int, lutFile: String?, lutIntensity: Float, rawDecode: Boolean = false) {
    val context = LocalContext.current
    val preview by produceState<Bitmap?>(null, m.key) {
        value = withContext(Dispatchers.IO) { decodePreview(context, m) }
    }
    // Phase 17.5: RAW sensor data decoded on request; failures keep the preview and say why.
    var rawNote by remember(m.key) { mutableStateOf<String?>(null) }
    val lang = LocalLanguage.current
    val rawBmp by produceState<Bitmap?>(null, m.key, rawDecode) {
        value = null
        if (!rawDecode || m.kind != MediaKind.RAW) { rawNote = null; return@produceState }
        rawNote = I18n.translate(lang, "Decoding RAW data…")
        value = withContext(Dispatchers.Default) {
            runCatching {
                context.contentResolver.openFileDescriptor(m.uri, "r")!!.use { pfd ->
                    java.io.FileInputStream(pfd.fileDescriptor).channel.use { ch ->
                        val img = ArwDecoder.decode(ch)
                        LocalMediaRepository.orient(Bitmap.createBitmap(img.argb, img.width, img.height, Bitmap.Config.ARGB_8888), img.orientation) to img.info
                    }
                }
            }
        }.fold({ (b, info) -> rawNote = I18n.translate(lang, "Basic RAW decode (uncalibrated colour) · %s — the file is unchanged").format(info); b },
            { e -> rawNote = I18n.translate(lang, "RAW data could not be decoded: %s. Showing the embedded preview.").format((e as? ArwDecoder.Unsupported)?.message ?: e.javaClass.simpleName); null })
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
    var scale by remember { mutableStateOf(1f) }
    var offset by remember { mutableStateOf(androidx.compose.ui.geometry.Offset.Zero) }
    val rot by animateFloatAsState(rotation.toFloat(), Motion.plain(), label = "rot")
    Box(Modifier.fillMaxSize()
        .pointerInput(Unit) { detectTapGestures(onDoubleTap = { if (scale > 1.05f) { scale = 1f; offset = androidx.compose.ui.geometry.Offset.Zero } else scale = 2.5f }) }
        .pointerInput(Unit) { detectTransformGestures { _, pan, zoom, _ -> scale = (scale * zoom).coerceIn(1f, 8f); offset = if (scale <= 1f) androidx.compose.ui.geometry.Offset.Zero else offset + pan } },
        contentAlignment = Alignment.Center) {
        (lutBmp ?: bmp)?.let {
            Image(it.asImageBitmap(), m.name, Modifier.fillMaxSize().graphicsLayer { scaleX = scale; scaleY = scale; translationX = offset.x; translationY = offset.y; rotationZ = rot }, contentScale = ContentScale.Fit)
        } ?: Text(t("Loading…"), color = ScaiColors.TextTertiary)
        if (m.kind == MediaKind.RAW) Box(Modifier.align(Alignment.TopCenter).padding(top = 110.dp, start = 16.dp, end = 16.dp)) {
            StatusPill(rawNote ?: t("Embedded RAW preview — the original RAW file is unchanged"), ScaiColors.Info)
        }
    }
}

/** Decodes up to 4096 px on the long edge (full resolution for most phone-viewable output). */
private fun decodePreview(context: android.content.Context, m: LocalMedia): Bitmap? = runCatching {
    if (m.kind == MediaKind.RAW) {
        LocalMediaRepository.rawPreview(context.contentResolver, m.uri)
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
    var error by remember(m.key) { mutableStateOf<String?>(null) }
    val format = remember(m.key) { MediaFormat.of(m.name, m.mime) }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        when {
            error != null -> Text(t(error!!), color = Color.White, modifier = Modifier.padding(32.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            // Phase 17.5: MXF (XAVC Intra on cinema bodies) has no Android extractor; say so instead of a system error.
            format == MediaFormat.MXF -> Text(t(MXF_NOT_PLAYABLE), color = Color.White, modifier = Modifier.padding(32.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center)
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
            else -> Icon(Icons.Rounded.PlayCircle, t("Play"), Modifier.size(84.dp).clickable { play = true }, tint = Color.White)
        }
    }
}

private const val VIDEO_NOT_PLAYABLE = "This phone cannot decode this video (its codec, profile or bit depth is not supported by the phone's decoders). The file is unchanged."
private const val MXF_NOT_PLAYABLE = "MXF files cannot be played on Android: the system has no MXF reader, and XAVC Intra 4:2:2 10-bit is not supported by phone decoders. The file is listed and can be shared or exported."

/**
 * Phase 17.5: AVCHD (.MTS/.M2TS, 192-byte packets) through Android's own MPEG-TS extractor, via
 * [app.scai.core.media.M2tsDataSource] (no copy). Tap pauses/resumes.
 */
@Composable
private fun AvchdPlayer(m: LocalMedia, onError: (String) -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val player = remember(m.key) { android.media.MediaPlayer() }
    val pfd = remember(m.key) { runCatching { context.contentResolver.openFileDescriptor(m.uri, "r") }.getOrNull() }
    androidx.compose.runtime.DisposableEffect(m.key) {
        onDispose { runCatching { player.release() }; runCatching { pfd?.close() } }
    }
    AndroidView(factory = { ctx ->
        android.view.TextureView(ctx).apply {
            surfaceTextureListener = object : android.view.TextureView.SurfaceTextureListener {
                override fun onSurfaceTextureAvailable(st: android.graphics.SurfaceTexture, w: Int, h: Int) {
                    val source = pfd?.let { runCatching { app.scai.core.media.M2tsDataSource.open(java.io.FileInputStream(it.fileDescriptor).channel) }.getOrNull() }
                    if (source == null) { onError("This file is not a valid AVCHD/MPEG-TS stream."); return }
                    runCatching {
                        player.setDataSource(source)
                        player.setSurface(android.view.Surface(st))
                        player.setOnPreparedListener { it.start() }
                        player.setOnErrorListener { _, _, _ -> onError(VIDEO_NOT_PLAYABLE); true }
                        player.prepareAsync()
                    }.onFailure { onError(VIDEO_NOT_PLAYABLE) }
                }
                override fun onSurfaceTextureSizeChanged(st: android.graphics.SurfaceTexture, w: Int, h: Int) {}
                override fun onSurfaceTextureDestroyed(st: android.graphics.SurfaceTexture): Boolean { runCatching { player.pause() }; return true }
                override fun onSurfaceTextureUpdated(st: android.graphics.SurfaceTexture) {}
            }
            setOnClickListener { runCatching { if (player.isPlaying) player.pause() else player.start() } }
        }
    }, modifier = Modifier.fillMaxSize())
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
    var query by rememberSaveable { mutableStateOf("") }
    var collection by rememberSaveable { mutableStateOf(MediaCollection.ALL) }
    var sort by rememberSaveable { mutableStateOf(MediaSort.NEWEST) }
    var sortPicker by remember { mutableStateOf(false) }
    val visible = remember(items, query, collection, sort) { MediaQuery.runCard(items, query, collection, sort) }
    // Latest card-import record per card file, so each tile can say queued / transferring / failed.
    val transfers by vm.transfers.collectAsState()
    val bySource = remember(transfers) {
        transfers.filter { it.origin == app.scai.core.camera.TransferOrigin.CARD_IMPORT }.sortedBy { it.id }.associateBy { it.sourceId }
    }
    Box(Modifier.fillMaxSize()) {
        LazyVerticalGrid(GridCells.Adaptive(108.dp), Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 12.dp, end = 12.dp, bottom = 120.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            item(span = { GridItemSpan(maxLineSpan) }) {
                Column {
                    Row(Modifier.padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(if (loading) t("Reading the memory card…") else if (visible.size == items.size) t("%d files on the card", items.size) else t("%d of %d files on the card", visible.size, items.size),
                            style = ScaiType.caption, color = ScaiColors.TextSecondary, modifier = Modifier.weight(1f))
                        GlassIconButton(Icons.Rounded.Refresh, t("Refresh"), { vm.loadCard() }, size = 38.dp)
                        GlassButton(if (visible.size == items.size) t("Import all") else t("Import shown"), { vm.importFromCard(visible) }, icon = Icons.Rounded.Download, enabled = visible.isNotEmpty())
                    }
                    SearchField(query) { query = it }
                    Row(Modifier.padding(top = 6.dp, bottom = 4.dp).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        GlassChip(t(sortLabel(sort)), false, { sortPicker = true }, icon = Icons.AutoMirrored.Rounded.Sort)
                        MediaQuery.cardCollections.forEach { c -> GlassChip(t(collectionLabel(c)), collection == c, { collection = c }) }
                    }
                    if (!loading && items.isNotEmpty() && visible.isEmpty())
                        Text(t("No file on the card matches."), style = ScaiType.body, color = ScaiColors.TextTertiary, modifier = Modifier.padding(16.dp))
                }
            }
            items(visible, key = { it.id }) { item ->
                fun toggle() { if (item.id in selected) selected.remove(item.id) else selected.add(item.id) }
                Box(Modifier.animateItem(fadeInSpec = Motion.plain(), placementSpec = Motion.plain(), fadeOutSpec = Motion.plain())) {
                    CardThumb(vm, item, item.id in selected, bySource[app.scai.core.transfer.TransferManager.cardSourceId(item)], onClick = { if (selected.isNotEmpty()) toggle() else preview = item }, onLongClick = { toggle() })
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
    if (sortPicker) OptionPicker(t("Sort by"), MediaSort.entries.map { it.name to t(sortLabel(it)) },
        sort.name, { sort = MediaSort.valueOf(it); sortPicker = false }, { sortPicker = false })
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
private fun CardThumb(vm: AppViewModel, item: RemoteMediaItem, selected: Boolean, transfer: TransferRecord?, onClick: () -> Unit, onLongClick: () -> Unit) {
    val bmp by produceState<Bitmap?>(null, item.id) {
        if (item.thumbnailAvailable) value = vm.cardThumb(item)?.let { b -> withContext(Dispatchers.Default) { BitmapFactory.decodeByteArray(b, 0, b.size) } }
    }
    // Re-checked when this file's transfer changes state, so "saved on phone" appears only after verification.
    val saved by produceState<Boolean?>(null, item.id, transfer?.state) { value = vm.cardItemSaved(item) }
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
        else when (transfer?.state) {
            TransferState.RECEIVING, TransferState.VERIFYING -> Box(Modifier.align(Alignment.TopEnd).padding(5.dp)) {
                Badge(if (transfer.state == TransferState.VERIFYING) t("Verifying") else "${(transfer.progress * 100).toInt()}%")
            }
            TransferState.QUEUED -> Box(Modifier.align(Alignment.TopEnd).padding(5.dp)) { Badge(t("Queued")) }
            TransferState.FAILED -> Icon(Icons.Rounded.Warning, t("Transfer failed"), Modifier.align(Alignment.TopEnd).padding(6.dp).size(18.dp), tint = ScaiColors.Rec)
            else -> {}
        }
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

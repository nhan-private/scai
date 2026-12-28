package app.scai.ui.screens

import android.app.Activity
import android.app.PendingIntent
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.documentfile.provider.DocumentFile
import androidx.lifecycle.compose.LifecycleResumeEffect
import app.scai.core.camera.MediaKind
import app.scai.core.media.DateRange
import app.scai.core.media.LocalMedia
import app.scai.core.media.LocalMediaRepository
import app.scai.core.media.MediaAccess
import app.scai.core.media.MediaCollection
import app.scai.core.media.MediaFilter
import app.scai.core.media.MediaFormat
import app.scai.core.media.MediaGrouping
import app.scai.core.media.MediaLocation
import app.scai.core.media.MediaQuery
import app.scai.core.media.MediaSection
import app.scai.core.media.MediaSort
import app.scai.core.media.RenameResult
import app.scai.core.media.ResolutionBucket
import app.scai.core.media.SizeBucket
import app.scai.core.media.StorageReport
import app.scai.core.transfer.files
import app.scai.ui.AppViewModel
import app.scai.ui.FACTS
import app.scai.ui.I18n
import app.scai.ui.LocalLanguage
import app.scai.ui.ToastKind
import app.scai.ui.components.ButtonKind
import app.scai.ui.components.ConfirmDialog
import app.scai.ui.components.DialogFrame
import app.scai.ui.components.EmptyState
import app.scai.ui.components.FocusClearOfBars
import app.scai.ui.components.GlassButton
import app.scai.ui.components.GlassChip
import app.scai.ui.components.GlassIconButton
import app.scai.ui.components.GlassSegmented
import app.scai.ui.components.GlassSheet
import app.scai.ui.components.GlassTextField
import app.scai.ui.components.LiquidProgress
import app.scai.ui.components.LocalRowScroll
import app.scai.ui.components.NameDialog
import app.scai.ui.components.OptionPicker
import app.scai.ui.components.PAGE_MARGIN
import app.scai.ui.components.ScreenTitle
import app.scai.ui.components.SectionHeader
import app.scai.ui.components.SheetHeader
import app.scai.ui.components.Spinner
import app.scai.ui.components.StatusPill
import app.scai.ui.components.fadeEnds
import app.scai.ui.components.fadeUnderBars
import app.scai.ui.components.sides
import app.scai.ui.components.statusBarHeight
import app.scai.ui.dateTime
import app.scai.ui.fileSize
import app.scai.ui.glass.GlassKind
import app.scai.ui.glass.GlassSurface
import app.scai.ui.icons.Glyph
import app.scai.ui.icons.ScaiIcon
import app.scai.ui.t
import app.scai.ui.theme.LocalScaiPalette
import app.scai.ui.theme.Motion
import app.scai.ui.theme.ScaiColors
import app.scai.ui.theme.ScaiType
import app.scai.ui.theme.Tone
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import java.text.DateFormat
import java.util.Calendar
import java.util.Date

internal val TILE_GAP = 6.dp
internal val TILE_MIN = 108.dp
internal val TILE_RADIUS = 18.dp

/** Everything the phone library shows is chosen here, so it survives switching between the tabs. */
internal data class LibraryView(
    val all: Boolean = false,
    val collection: MediaCollection = MediaCollection.ALL,
    val sort: MediaSort = MediaSort.NEWEST,
    val grouping: MediaGrouping = MediaGrouping.DATE,
    val list: Boolean = false,
    val date: DatePreset = DatePreset.ANY,
    val models: Set<String> = emptySet(),
    val resolutions: Set<ResolutionBucket> = emptySet(),
    val sizes: Set<SizeBucket> = emptySet(),
    val album: Long? = null,
    val query: String = "",
) {
    /** Filters that hide files, without the collection chips (those are visible above the photos). */
    val filters: Int get() = (if (date != DatePreset.ANY) 1 else 0) + models.size + resolutions.size + sizes.size

    fun cleared() = copy(date = DatePreset.ANY, models = emptySet(), resolutions = emptySet(), sizes = emptySet())

    companion object {
        val Saver = listSaver<LibraryView, Any?>(
            save = { v ->
                listOf(v.all, v.collection.name, v.sort.name, v.grouping.name, v.list, v.date.name, ArrayList(v.models), ArrayList(v.resolutions.map { it.name }), ArrayList(v.sizes.map { it.name }), v.album, v.query)
            },
            restore = { s ->
                fun strings(i: Int) = (s[i] as List<*>).filterIsInstance<String>()
                LibraryView(s[0] as Boolean, MediaCollection.valueOf(s[1] as String), MediaSort.valueOf(s[2] as String), MediaGrouping.valueOf(s[3] as String), s[4] as Boolean, DatePreset.valueOf(s[5] as String),
                    strings(6).toSet(), strings(7).map(ResolutionBucket::valueOf).toSet(), strings(8).map(SizeBucket::valueOf).toSet(), s[9] as Long?, s[10] as String)
            },
        )
    }
}

private enum class LibrarySheet { FILTER, STORAGE }

@Composable
fun LibraryScreen(vm: AppViewModel, bars: PaddingValues, onConnect: () -> Unit) {
    var section by rememberSaveable { mutableIntStateOf(0) }
    var view by rememberSaveable(stateSaver = LibraryView.Saver) { mutableStateOf(LibraryView()) }
    var sheet by remember { mutableStateOf<LibrarySheet?>(null) }
    val bottom = bars.calculateBottomPadding() + 12.dp
    Column(Modifier.fillMaxSize().padding(bars.sides()).padding(top = statusBarHeight() + 8.dp).imePadding()) {
        val buttons: @Composable RowScope.() -> Unit = {
            if (section == 0) {
                GlassIconButton(Glyph.Filter, t("Sort and filter"), { sheet = LibrarySheet.FILTER }, active = view.filters > 0)
                GlassIconButton(if (view.list) Glyph.Tiles else Glyph.List, t(if (view.list) "Show as a grid" else "Show as a list"), { view = view.copy(list = !view.list) })
                GlassIconButton(Glyph.Storage, t("Storage"), { sheet = LibrarySheet.STORAGE })
            }
        }
        val sections = listOf(t("Phone"), t("Camera"), t("Transfers"), t("Frames"))
        BoxWithConstraints(Modifier.padding(horizontal = PAGE_MARGIN)) {
            // Low windows (a phone held sideways) keep the title and the sections on one line.
            if (maxWidth > 560.dp) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Text(t("Library"), style = ScaiType.title, color = ScaiColors.TextPrimary, maxLines = 1, modifier = Modifier.semantics { heading() })
                Box(Modifier.weight(1f)) { GlassSegmented(sections, section, { section = it }, Modifier.widthIn(max = 460.dp)) }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), content = buttons)
            } else Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                ScreenTitle(t("Library"), trailing = buttons)
                GlassSegmented(sections, section, { section = it }, Modifier.fillMaxWidth())
            }
        }
        AnimatedContent(section, Modifier.padding(top = 10.dp).weight(1f).fadeUnderBars(0.dp, bars), transitionSpec = { fadeIn(Motion.fade()) togetherWith fadeOut(Motion.press()) }, label = "lib") { s ->
            when (s) {
                0 -> PhoneLibrary(vm, view, { view = it }, bottom)
                1 -> CameraCard(vm, bottom, onConnect)
                2 -> TransferCenter(vm, bottom)
                else -> FramesGallery(vm, bottom)
            }
        }
    }
    val items by vm.graph.media.items.collectAsState()
    when (sheet) {
        LibrarySheet.FILTER -> FilterSheet(view, { view = it }, remember(items) { MediaQuery.models(items) }, onDismiss = { sheet = null })
        LibrarySheet.STORAGE -> StoragePanel(vm, onDismiss = { sheet = null })
        null -> {}
    }
}

// ================================================================================ phone

/** Date presets for the library filter; ranges are computed against the phone's clock and time zone. */
internal enum class DatePreset(val label: String) { ANY("Any date"), TODAY("Today"), WEEK("Last 7 days"), MONTH("Last 30 days"), YEAR("This year");
    fun range(now: Long = System.currentTimeMillis()): DateRange {
        val c = Calendar.getInstance().apply { timeInMillis = now; set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0) }
        return when (this) {
            ANY -> DateRange()
            TODAY -> DateRange(c.timeInMillis, null)
            WEEK -> DateRange(now - 7 * 86_400_000L, null)
            MONTH -> DateRange(now - 30 * 86_400_000L, null)
            YEAR -> DateRange(c.apply { set(Calendar.DAY_OF_YEAR, 1) }.timeInMillis, null)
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

/** Title of a day in the library: today and yesterday by name, other days as a full date. */
internal fun dayTitle(lang: String, millis: Long, format: DateFormat, now: Long = System.currentTimeMillis()): String =
    when (MediaQuery.localDay(now) - MediaQuery.localDay(millis)) {
        0L -> I18n.translate(lang, "Today")
        1L -> I18n.translate(lang, "Yesterday")
        else -> format.format(Date(millis)).replaceFirstChar { it.uppercase() }
    }

/** What the page shows: the files that fit, in groups. [ofNothing]: they were chosen from an empty list. */
internal class LibraryResult(val sections: List<MediaSection<LocalMedia>>, val ofNothing: Boolean)

/** What stands in place of the files when none is shown. */
internal enum class EmptyLibrary { LOADING, NO_FILES, NO_MATCH }

/**
 * The files are chosen beside the drawing, so [result] can still be that of the list before. Only what it was made from says why it holds
 * nothing: an empty list is no failed search, and files that have just been read are not missing. Null: nothing to say yet.
 */
internal fun emptyLibrary(result: LibraryResult?, noFiles: Boolean, loading: Boolean): EmptyLibrary? = when {
    result != null && !result.ofNothing -> EmptyLibrary.NO_MATCH
    result != null && noFiles && !loading -> EmptyLibrary.NO_FILES
    result != null || noFiles -> EmptyLibrary.LOADING
    else -> null
}

@Composable
private fun PhoneLibrary(vm: AppViewModel, view: LibraryView, onView: (LibraryView) -> Unit, bottom: Dp) {
    val context = LocalContext.current
    val items by vm.graph.media.items.collectAsState()
    val favorites by vm.graph.media.favorites.collectAsState()
    val albums by vm.graph.media.albums.collectAsState()
    val loading by vm.graph.media.loading.collectAsState()
    val selected = remember { mutableStateListOf<String>() }
    var viewerIndex by remember { mutableStateOf<Int?>(null) }
    var albumPicker by remember { mutableStateOf(false) }
    var newAlbum by remember { mutableStateOf(false) }
    var deleteAlbum by remember { mutableStateOf(false) }
    val album = albums.firstOrNull { it.id == view.album }
    var renaming by remember { mutableStateOf<LocalMedia?>(null) }
    var pendingRename by remember { mutableStateOf<Pair<LocalMedia, String>?>(null) }
    var confirmDelete by remember { mutableStateOf<List<LocalMedia>?>(null) }
    val scope = rememberCoroutineScope()
    val transfers by vm.transferSummary.collectAsState()

    val access = rememberMediaAccess { answer ->
        // Reading again covers a changed choice of files: the view itself stays the same then.
        if (answer != MediaAccess.NONE) { onView(view.copy(all = true)); vm.refreshLibrary(true) }
        else vm.toast("Allow access to photos and videos in Android settings to see files that SCAI did not save.", ToastKind.PROBLEM)
    }
    LaunchedEffect(view.all, transfers.savedThisSession, access.now) { vm.refreshLibrary(view.all) }
    var deleteQuestion by remember { mutableStateOf<PendingIntent?>(null) }
    val deleteLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { res ->
        vm.deleteAnswered(res.resultCode == Activity.RESULT_OK) { deleteQuestion = it }
        vm.refreshLibrary(view.all)
    }
    LaunchedEffect(deleteQuestion) {
        val q = deleteQuestion ?: return@LaunchedEffect
        deleteQuestion = null
        deleteLauncher.launch(IntentSenderRequest.Builder(q.intentSender).build())
    }
    fun handleRename(r: RenameResult, retry: (() -> Unit)?) = when (r) {
        is RenameResult.Done -> { pendingRename = null; vm.toast("Renamed to ${r.media.name}", ToastKind.DONE) }
        is RenameResult.Invalid -> { pendingRename = null; vm.toast(r.reason, ToastKind.PROBLEM) }
        is RenameResult.Failed -> { pendingRename = null; vm.toast(r.reason, ToastKind.PROBLEM) }
        is RenameResult.NeedsPermission -> retry?.invoke() ?: run { pendingRename = null; vm.toast("Android did not allow SCAI to rename this file", ToastKind.PROBLEM) }
    }
    val writeLauncher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { res ->
        val p = pendingRename
        if (p != null && res.resultCode == Activity.RESULT_OK) vm.renameMedia(p.first, p.second) { handleRename(it, null) }
        else pendingRename = null
    }
    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { tree ->
        if (tree != null) {
            val chosen = items.filter { it.key in selected }
            scope.launch {
                val n = withContext(Dispatchers.IO) { exportTo(context, tree, chosen) }
                vm.toast("Copied $n of ${files(chosen.size)}", if (n == chosen.size) ToastKind.DONE else ToastKind.PROBLEM)
            }
        }
    }

    // The date range is fixed when the preset is picked, so the query does not re-run on every recomposition.
    val range = remember(view.date) { view.date.range() }
    val filter = MediaFilter(view.collection, view.query, range, view.models, view.resolutions, view.sizes)
    val lang = LocalLanguage.current
    // Filtering, sorting and grouping work on the metadata list only (no file is opened) and run
    // off the main thread; the previous result stays on screen until the new one is ready.
    var result by remember { mutableStateOf<LibraryResult?>(null) }
    LaunchedEffect(items, filter, view.sort, view.grouping, favorites, view.album, albums, lang) {
        val albumUris = view.album?.let { id -> albums.firstOrNull { it.id == id }?.uris?.toSet() }
        val sections = withContext(Dispatchers.Default) {
            // Section dates follow SCAI's language setting, not only the phone's. One formatter per run: they are not thread-safe.
            val day = DateFormat.getDateInstance(DateFormat.FULL, I18n.locale(lang))
            val list = MediaQuery.run(items, filter, view.sort, favorites).let { l -> if (albumUris == null) l else l.filter { it.key in albumUris } }
            MediaQuery.group(list, view.grouping) { dayTitle(lang, it, day) }
        }
        result = LibraryResult(sections, ofNothing = items.isEmpty())
    }
    val sections = result?.sections.orEmpty()
    val ordered = remember(sections) { sections.flatMap { it.items } }
    val indexOf = remember(ordered) { ordered.withIndex().associate { (i, m) -> m.key to i } }
    val selecting = selected.isNotEmpty()
    BackHandler(selecting) { selected.clear() }

    Box(Modifier.fillMaxSize()) {
        FocusClearOfBars(0.dp, bottom) {
            LazyVerticalGrid(
                if (view.list) GridCells.Fixed(1) else GridCells.Adaptive(TILE_MIN), Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = PAGE_MARGIN, end = PAGE_MARGIN, top = 2.dp, bottom = bottom + if (selecting) 76.dp else 0.dp),
                horizontalArrangement = Arrangement.spacedBy(TILE_GAP), verticalArrangement = Arrangement.spacedBy(TILE_GAP),
            ) {
                item(span = { GridItemSpan(maxLineSpan) }, key = "header") {
                    Column(Modifier.padding(bottom = 2.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Box(Modifier.widthIn(max = 460.dp)) { SearchField(view.query) { onView(view.copy(query = it)) } }
                        ChipRow { MediaCollection.entries.forEach { c -> GlassChip(t(collectionLabel(c)), view.collection == c, { onView(view.copy(collection = c)) }) } }
                        if (albums.isNotEmpty()) ChipRow {
                            GlassChip(t("All albums"), view.album == null, { onView(view.copy(album = null)) }, icon = Glyph.Folder)
                            albums.forEach { a -> GlassChip("${a.name} · ${a.uris.size}", view.album == a.id, { onView(view.copy(album = if (view.album == a.id) null else a.id)) }) }
                            if (album != null) GlassChip(t("Delete album"), false, { deleteAlbum = true }, icon = Glyph.Trash)
                        }
                        if (view.all && access.now == MediaAccess.SELECTED) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text(t("SCAI sees only the photos and videos you chose."), style = ScaiType.caption, color = ScaiColors.TextSecondary, modifier = Modifier.weight(1f).padding(start = 4.dp))
                            GlassChip(t("Choose more"), false, access.ask, icon = Glyph.ImageAdd)
                        }
                        if (view.filters > 0) StatusPill(if (view.filters == 1) t("1 filter is on") else t("%d filters are on", view.filters), ScaiColors.Accent, icon = Glyph.Filter)
                        val stats = remember(items) { vm.graph.media.storageStats() }
                        if (stats.totalBytes > 0 && stats.freeBytes in 0 until StorageReport.LOW_SPACE_BYTES)
                            StatusPill(t("Only %s left on this phone. Large files may not fit.", fileSize(stats.freeBytes)), ScaiColors.Warn, icon = Glyph.Warning)
                    }
                }
                val message = if (ordered.isEmpty()) emptyLibrary(result, items.isEmpty(), loading) else null
                if (message == EmptyLibrary.LOADING) item(span = { GridItemSpan(maxLineSpan) }, key = "loading") {
                    Row(Modifier.padding(24.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Spinner(size = 22.dp)
                        Text(t("Loading your photos and videos…"), style = ScaiType.body, color = ScaiColors.TextSecondary)
                    }
                }
                if (message == EmptyLibrary.NO_FILES || message == EmptyLibrary.NO_MATCH) item(span = { GridItemSpan(maxLineSpan) }, key = "empty") {
                    if (message == EmptyLibrary.NO_FILES) EmptyState(Glyph.Library, t("No photos or videos yet"), t("Photos you take or copy with SCAI appear here once they are saved and checked."), tone = Tone.Orange) {
                        if (!view.all) GlassButton(t("Show everything on this phone"), { if (access.now != MediaAccess.NONE) onView(view.copy(all = true)) else access.ask() }, icon = Glyph.Phone)
                    } else EmptyState(Glyph.Search, t("Nothing found"), t("No file fits the search and the filters."), tone = Tone.Neutral) {
                        GlassButton(t("Show all files"), { onView(view.cleared().copy(collection = MediaCollection.ALL, album = null, query = "")) }, icon = Glyph.Restore)
                    }
                }
                sections.forEach { sec ->
                    if (sec.items.isNotEmpty()) item(span = { GridItemSpan(maxLineSpan) }, key = "sec_${sec.title}") {
                        val title = when { sec.title.isEmpty() -> t(sortLabel(view.sort)); view.grouping == MediaGrouping.TYPE -> t(sec.title); else -> sec.title }
                        val bytes = remember(sec) { sec.items.sumOf { it.size } }
                        Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, top = 8.dp, bottom = 2.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Text(title, style = ScaiType.headline, color = ScaiColors.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).semantics { heading() })
                            Text(t(if (sec.items.size == 1) "%1\$d file · %2\$s" else "%1\$d files · %2\$s", sec.items.size, fileSize(bytes)), style = ScaiType.caption, color = ScaiColors.TextTertiary)
                        }
                    }
                    items(sec.items, key = { it.key }) { m ->
                        val onClick: () -> Unit = { if (selecting) { if (m.key in selected) selected.remove(m.key) else selected.add(m.key) } else viewerIndex = indexOf[m.key] ?: 0 }
                        val onLong: () -> Unit = { if (m.key !in selected) selected.add(m.key) }
                        Box(Modifier.animateItem(fadeInSpec = Motion.fade(), placementSpec = Motion.plain(), fadeOutSpec = Motion.fade())) {
                            if (view.list) ListRow(vm, m, m.key in favorites, m.key in selected, selecting, onClick, onLong)
                            else Thumb(vm, m, m.key in favorites, m.key in selected, selecting, onClick, onLong)
                        }
                    }
                }
            }
        }
        val chosen = items.filter { it.key in selected }
        SelectionBar(selecting, selected.size, bottom, onCancel = { selected.clear() }, onDelete = { confirmDelete = chosen }, deleteName = t("Delete")) {
            GlassIconButton(Glyph.SelectAll, t("Select all"), { selected.clear(); selected.addAll(ordered.map { it.key }) })
            GlassIconButton(Glyph.Share, t("Share"), { if (!share(context, chosen)) vm.toast("Too many files to share at once. Choose fewer.", ToastKind.PROBLEM) })
            GlassIconButton(Glyph.Frame, if (chosen.isNotEmpty() && chosen.all { it.kind == MediaKind.VIDEO }) t("Video frame") else t("Photo frame"), { vm.graph.frames.open(chosen.map { it.uri }) })
            GlassIconButton(Glyph.Heart, t("Favourite"), { vm.graph.mediaControl.setFavorite(chosen, !chosen.all { it.key in favorites }) })
            GlassIconButton(Glyph.FolderAdd, t("Add to album"), { albumPicker = true })
            if (chosen.any { it.location != MediaLocation.GALLERY }) GlassIconButton(Glyph.ImageAdd, t("Save to Gallery"), { vm.saveToGallery(chosen) { vm.refreshLibrary(view.all) }; selected.clear() })
            GlassIconButton(Glyph.Download, t("Copy to a folder"), { exportLauncher.launch(null) })
            if (chosen.size == 1) GlassIconButton(Glyph.Edit, t("Rename"), { renaming = chosen.first() })
        }
    }
    if (albumPicker) OptionPicker(t("Add to album"), listOfNotNull("__new" to t("New album…"), album?.let { "__out" to t("Remove from “%s”", it.name) }) +
        (albums - setOfNotNull(album)).map { it.id.toString() to it.name }, null, { k ->
        albumPicker = false
        val chosen = items.filter { it.key in selected }
        if (k == "__new") newAlbum = true else {
            if (k != "__out") vm.graph.mediaControl.addToAlbum(k.toLong(), chosen) else if (album != null) vm.graph.mediaControl.removeFromAlbum(album.id, chosen)
            selected.clear()
        }
    }, { albumPicker = false })
    if (deleteAlbum && album != null) ConfirmDialog(Glyph.Trash, t("Delete the album “%s”?", album.name), t("The files in it stay on this phone."), t("Delete album"), onDismiss = { deleteAlbum = false }, onConfirm = {
        deleteAlbum = false; onView(view.copy(album = null)); vm.graph.mediaControl.deleteAlbum(album.id)
    })
    if (newAlbum) NameDialog(t("New album"), "", t("Album name"), 60, confirm = t("Create album"), onDismiss = { newAlbum = false }, onDone = { name ->
        newAlbum = false; vm.graph.mediaControl.createAlbum(name, items.filter { it.key in selected }); selected.clear()
    })
    renaming?.let { m ->
        NameDialog(t("Rename file"), m.name.substringBeforeLast('.'), t("File name"), LocalMediaRepository.MAX_NAME, confirm = t("Rename"),
            note = t("The ending .%s and everything inside the file stay the same.", m.name.substringAfterLast('.', "")),
            check = { LocalMediaRepository.validateName(it) }, onDismiss = { renaming = null }, onDone = { name ->
                renaming = null; selected.clear()
                vm.renameMedia(m, name) { r ->
                    handleRename(r) {
                        pendingRename = m to name
                        writeLauncher.launch(IntentSenderRequest.Builder((r as RenameResult.NeedsPermission).intent.intentSender).build())
                    }
                }
            })
    }
    confirmDelete?.let { list ->
        val body = t("The files are removed from this phone and cannot be restored here. Files on the camera's memory card stay.") + if (list.any { it.location == MediaLocation.GALLERY }) " " + t("For Gallery files, Android may ask you to confirm again.") else ""
        ConfirmDialog(Glyph.Trash, if (list.size == 1) t("Delete %s from this phone?", list.first().name) else t("Delete %d files from this phone?", list.size), body + " " + t("Frees %s.", fileSize(list.sumOf { it.size })),
            if (list.size == 1) t("Delete file") else t("Delete %d files", list.size), onDismiss = { confirmDelete = null }, onConfirm = {
                confirmDelete = null; selected.clear()
                vm.deleteMedia(list) { deleteQuestion = it }
            })
    }
    viewerIndex?.let { start -> Viewer(vm, ordered, start, favorites, onClose = { viewerIndex = null }, onDelete = { m -> confirmDelete = listOf(m) }, onSaved = { vm.refreshLibrary(view.all) }) }
}

// ---------------------------------------------------------------------------- access to the files of other apps

private class MediaAccessState(val now: MediaAccess, val ask: () -> Unit)

/** What Android allows at the moment, read again on every return to SCAI, and the question to Android; [onAnswer] gets the result. */
@Composable
private fun rememberMediaAccess(onAnswer: (MediaAccess) -> Unit): MediaAccessState {
    val context = LocalContext.current
    fun read() = MediaAccess.of(Build.VERSION.SDK_INT) { ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED }
    var now by remember { mutableStateOf(read()) }
    LifecycleResumeEffect(Unit) { now = read(); onPauseOrDispose {} }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { now = read(); onAnswer(now) }
    return MediaAccessState(now) { launcher.launch(MediaAccess.permissions(Build.VERSION.SDK_INT).toTypedArray()) }
}

// ---------------------------------------------------------------------------- sheets

@Composable
private fun FilterSheet(view: LibraryView, onView: (LibraryView) -> Unit, models: List<String>, onDismiss: () -> Unit) = DialogFrame(onDismiss) {
    fun <T> Set<T>.toggle(v: T) = if (v in this) this - v else this + v
    var refused by remember { mutableStateOf(false) }
    val access = rememberMediaAccess { answer -> refused = answer == MediaAccess.NONE; if (!refused) onView(view.copy(all = true)) }
    GlassSheet(padding = 18.dp, gap = 12.dp, scroll = false) {
        SheetHeader(t("Sort and filter"), onDismiss)
        Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            SectionHeader(t("Show"), inset = 0.dp)
            FlowChips {
                GlassChip(t("Saved by SCAI"), !view.all, { onView(view.copy(all = false)) })
                GlassChip(t("Everything on this phone"), view.all, { if (access.now != MediaAccess.NONE) onView(view.copy(all = true)) else access.ask() })
            }
            if (refused) Text(t("Allow access to photos and videos in Android settings to see files that SCAI did not save."), style = ScaiType.caption, color = ScaiColors.Warn)
            SectionHeader(t("Sort by"), inset = 0.dp)
            FlowChips {
                MediaSort.entries.forEach { s ->
                    // Days only make sense when the list is in date order.
                    val grouping = when { s == MediaSort.NEWEST || s == MediaSort.OLDEST -> view.grouping; view.grouping == MediaGrouping.DATE -> MediaGrouping.NONE; else -> view.grouping }
                    GlassChip(t(sortLabel(s)), view.sort == s, { onView(view.copy(sort = s, grouping = grouping)) })
                }
            }
            SectionHeader(t("Group by"), inset = 0.dp)
            FlowChips {
                MediaGrouping.entries.forEach { g ->
                    val sort = if (g == MediaGrouping.DATE && view.sort != MediaSort.OLDEST) MediaSort.NEWEST else view.sort
                    GlassChip(t(when (g) { MediaGrouping.NONE -> "No groups"; MediaGrouping.DATE -> "Day"; MediaGrouping.TYPE -> "File type" }), view.grouping == g, { onView(view.copy(grouping = g, sort = sort)) })
                }
            }
            SectionHeader(t("Date"), inset = 0.dp)
            FlowChips { DatePreset.entries.forEach { d -> GlassChip(t(d.label), view.date == d, { onView(view.copy(date = d)) }) } }
            if (models.isNotEmpty()) {
                SectionHeader(t("Camera"), inset = 0.dp)
                FlowChips { models.forEach { m -> GlassChip(t(m), m in view.models, { onView(view.copy(models = view.models.toggle(m))) }) } }
                Text(t("SCAI only knows the camera of files it received from one."), style = ScaiType.caption, color = ScaiColors.TextTertiary)
            }
            SectionHeader(t("Picture size"), inset = 0.dp)
            FlowChips { ResolutionBucket.entries.forEach { r -> GlassChip(t(r.label), r in view.resolutions, { onView(view.copy(resolutions = view.resolutions.toggle(r))) }) } }
            Text(t("Android gives the picture size. It is unknown for files kept only in SCAI or in a folder you chose."), style = ScaiType.caption, color = ScaiColors.TextTertiary)
            SectionHeader(t("File size"), inset = 0.dp)
            FlowChips { SizeBucket.entries.forEach { s -> GlassChip(t(s.label), s in view.sizes, { onView(view.copy(sizes = view.sizes.toggle(s))) }) } }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            GlassButton(t("Clear filters"), { onView(view.cleared()) }, Modifier.weight(1f), enabled = view.filters > 0)
            GlassButton(t("Done"), onDismiss, Modifier.weight(1f), kind = ButtonKind.Primary)
        }
    }
}

@Composable
private fun FlowChips(content: @Composable () -> Unit) = FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { content() }

/** Storage overview and a cache clear that cannot remove media, LUTs, presets or running transfers. */
@Composable
private fun StoragePanel(vm: AppViewModel, onDismiss: () -> Unit) {
    var tick by remember { mutableIntStateOf(0) }
    val report by produceState<StorageReport?>(null, tick) { value = withContext(Dispatchers.IO) { vm.storageReport() } }
    DialogFrame(onDismiss) {
        GlassSheet(padding = 18.dp, gap = 12.dp, scroll = false) {
            SheetHeader(t("Storage"), onDismiss)
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                val rep = report
                if (rep == null) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Spinner(size = 22.dp); Text(t("Adding up the sizes…"), style = ScaiType.body, color = ScaiColors.TextSecondary)
                } else {
                    if (rep.deviceTotalBytes > 0) {
                        Text(t("%1\$s of %2\$s free on this phone", fileSize(rep.deviceFreeBytes), fileSize(rep.deviceTotalBytes)), style = ScaiType.headline, color = ScaiColors.TextPrimary)
                        LiquidProgress(1f - rep.deviceFreeBytes.toFloat() / rep.deviceTotalBytes, Modifier.padding(vertical = 4.dp), color = if (rep.lowSpace) ScaiColors.Warn else null)
                    } else Text(t("Android did not say how much space is free."), style = ScaiType.body, color = ScaiColors.TextTertiary)
                    if (rep.lowSpace) StatusPill(t("Almost full. Large files may not fit."), ScaiColors.Warn, icon = Glyph.Warning)
                    SectionHeader(t("Library") + " · " + t(if (rep.libraryCount == 1) "%1\$d file · %2\$s" else "%1\$d files · %2\$s", rep.libraryCount, fileSize(rep.libraryBytes)), inset = 0.dp)
                    rep.byFormat.forEach { (k, n, b) -> KeyValueLine(t(k), "$n · ${fileSize(b)}") }
                    if (rep.byLocation.isNotEmpty()) SectionHeader(t("Where the files are"), inset = 0.dp)
                    rep.byLocation.forEach { (k, n, b) -> KeyValueLine(t(placeName(k)), "$n · ${fileSize(b)}") }
                    SectionHeader(t("Temporary files"), inset = 0.dp)
                    KeyValueLine(t("Small pictures of your files"), "${fileSize(rep.thumbnailMemoryBytes)} / ${fileSize(rep.thumbnailMemoryMaxBytes)}")
                    KeyValueLine(t("Small pictures from the camera"), fileSize(rep.cardThumbBytes))
                    KeyValueLine(t("Other temporary files"), fileSize(rep.cacheBytes))
                    KeyValueLine(t("Files being transferred (kept)"), fileSize(rep.transferTempBytes))
                }
                Text(t("Clearing removes only small pictures and temporary files. Photos, videos, LUTs, presets and running transfers stay."), style = ScaiType.caption, color = ScaiColors.TextTertiary, modifier = Modifier.padding(top = 6.dp))
            }
            GlassButton(t("Clear temporary files"), { vm.clearCaches { tick++ } }, Modifier.fillMaxWidth(), icon = Glyph.Clean, kind = ButtonKind.Primary, enabled = report != null)
        }
    }
}

internal fun placeName(key: String) = when (key) { "GALLERY" -> "Gallery"; "PRIVATE" -> "Only in SCAI"; "FOLDER" -> "Folder you chose"; else -> key }

@Composable
private fun KeyValueLine(k: String, v: String) = Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
    Text(k, style = ScaiType.caption, color = ScaiColors.TextSecondary, modifier = Modifier.weight(1f))
    Text(v, style = ScaiType.mono, color = ScaiColors.TextPrimary)
}

// ---------------------------------------------------------------------------- shared pieces

@Composable
internal fun ChipRow(content: @Composable RowScope.() -> Unit) {
    val scroll = rememberScrollState()
    CompositionLocalProvider(LocalRowScroll provides scroll) { Row(Modifier.fillMaxWidth().fadeEnds(scroll).horizontalScroll(scroll), horizontalArrangement = Arrangement.spacedBy(8.dp), content = content) }
}

@Composable
internal fun SearchField(value: String, onChange: (String) -> Unit) = GlassTextField(value, onChange, t("Search by file name"), icon = Glyph.Search,
    trailing = if (value.isEmpty()) null else ({ GlassIconButton(Glyph.Close, t("Clear the search"), { onChange("") }, size = 30.dp) }))

/** Floating bar for the chosen files. Deleting sits apart from the other actions at the end. */
@Composable
internal fun BoxScope.SelectionBar(visible: Boolean, count: Int, bottom: Dp, onCancel: () -> Unit, onDelete: (() -> Unit)?, deleteName: String, actions: @Composable RowScope.() -> Unit) {
    AnimatedVisibility(visible, Modifier.align(Alignment.BottomCenter).padding(start = 12.dp, end = 12.dp, bottom = bottom),
        enter = slideInVertically(Motion.plain()) { it } + fadeIn(Motion.fade()), exit = slideOutVertically(Motion.plain()) { it } + fadeOut(Motion.fade())) {
        // Keeps the last number while the bar leaves.
        val shown = remember { mutableIntStateOf(count) }.also { if (count > 0) it.intValue = count }.intValue
        val scroll = rememberScrollState()
        val name = if (shown == 1) t("1 file selected") else t("%d files selected", shown)
        GlassSurface(Modifier.widthIn(max = 560.dp), radius = 30.dp, kind = GlassKind.Bar) {
            Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GlassIconButton(Glyph.Close, t("Cancel selection"), onCancel)
                Text("$shown", style = ScaiType.headline, color = ScaiColors.TextPrimary, modifier = Modifier.padding(horizontal = 4.dp).semantics { contentDescription = name })
                Row(Modifier.weight(1f, fill = false).fadeEnds(scroll).horizontalScroll(scroll), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically, content = actions)
                if (onDelete != null) GlassIconButton(Glyph.Trash, deleteName, onDelete, active = true, tone = Tone.Red)
            }
        }
    }
}

/** One picture in a grid. A selected tile shrinks a little and gets a ring and a tick. */
@Composable
internal fun MediaTile(name: String, selected: Boolean, selecting: Boolean, onClick: () -> Unit, onLongClick: () -> Unit, content: @Composable BoxScope.() -> Unit) {
    val scale by animateFloatAsState(if (selected) 0.9f else 1f, Motion.bouncy(), label = "sel")
    val p = LocalScaiPalette.current
    Box(
        Modifier.aspectRatio(1f).graphicsLayer { scaleX = scale; scaleY = scale }.clip(RoundedCornerShape(TILE_RADIUS)).background(p.fill)
            .then(if (selected) Modifier.border(2.5.dp, p.accent, RoundedCornerShape(TILE_RADIUS)) else Modifier)
            .combinedClickable(onLongClickLabel = t("Select"), onClick = onClick, onLongClick = onLongClick).semantics { contentDescription = name; if (selecting) this.selected = selected },
    ) {
        content()
        if (selecting || selected) SelectionMark(selected, Modifier.align(Alignment.TopStart).padding(8.dp))
    }
}

@Composable
private fun SelectionMark(on: Boolean, modifier: Modifier = Modifier) {
    val p = LocalScaiPalette.current
    Box(modifier.size(22.dp).clip(CircleShape).background(if (on) p.accentLo else Color.Black.copy(alpha = .35f)).border(1.5.dp, Color.White, CircleShape), contentAlignment = Alignment.Center) {
        if (on) ScaiIcon(Glyph.Check, null, Modifier.size(15.dp), tint = Color.White)
    }
}

/** Dark glass behind white signs and labels that lie on a picture. */
private val OnPicture = Color(0x9E080B14)

/** Small label on a picture: dark glass with white text in both appearances. */
@Composable
internal fun Badge(text: String, modifier: Modifier = Modifier, icon: Glyph? = null, tint: Color = Color.White) = Row(
    modifier.clip(RoundedCornerShape(8.dp)).background(OnPicture).padding(horizontal = 6.dp, vertical = 3.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp),
) {
    if (icon != null) ScaiIcon(icon, null, Modifier.size(11.dp), tint = tint)
    if (text.isNotEmpty()) Text(text, style = ScaiType.label, fontSize = 10.sp, lineHeight = 12.sp, color = Color.White, maxLines = 1)
}

@Composable
private fun Thumb(vm: AppViewModel, m: LocalMedia, fav: Boolean, sel: Boolean, selecting: Boolean, onClick: () -> Unit, onLongClick: () -> Unit) {
    val bmp by produceState(vm.graph.media.cachedThumb(m.key), m.key) { if (value == null) value = vm.graph.media.thumbnail(m) }
    MediaTile(m.name, sel, selecting, onClick, onLongClick) {
        val pic = bmp
        if (pic != null) Image(pic.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        else if (m.kind != MediaKind.VIDEO) ScaiIcon(Glyph.Image, null, Modifier.align(Alignment.Center).size(26.dp), tint = ScaiColors.TextTertiary)
        // The dark disc fills the ring of the sign, so it reads on a bright picture and on a tile without one.
        if (m.kind == MediaKind.VIDEO) ScaiIcon(Glyph.PlayCircle, null, Modifier.align(Alignment.Center).size(32.dp).drawBehind { drawCircle(OnPicture, size.minDimension * .39f) }, tint = Color.White)
        Row(Modifier.align(Alignment.BottomStart).padding(7.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            if (m.kind == MediaKind.RAW) Badge("RAW")
            if (m.kind == MediaKind.VIDEO && m.durationMs > 0) Badge(LocalMediaRepository.formatDuration(m.durationMs))
            if (m.location == MediaLocation.PRIVATE) Badge("", icon = Glyph.Lock)
        }
        if (fav) Badge("", Modifier.align(Alignment.TopEnd).padding(7.dp), icon = Glyph.HeartFill, tint = Color(0xFFFF6B7D))
    }
}

@Composable
private fun ListRow(vm: AppViewModel, m: LocalMedia, fav: Boolean, sel: Boolean, selecting: Boolean, onClick: () -> Unit, onLongClick: () -> Unit) {
    val bmp by produceState(vm.graph.media.cachedThumb(m.key), m.key) { if (value == null) value = vm.graph.media.thumbnail(m) }
    val p = LocalScaiPalette.current
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(TILE_RADIUS)).background(if (sel) p.accentSoft else p.fill).combinedClickable(onLongClickLabel = t("Select"), onClick = onClick, onLongClick = onLongClick)
            .semantics { if (selecting) selected = sel }.padding(7.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(Modifier.size(58.dp).clip(RoundedCornerShape(12.dp)).background(p.fillStrong), contentAlignment = Alignment.Center) {
            bmp?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) } ?: ScaiIcon(if (m.kind == MediaKind.VIDEO) Glyph.Video else Glyph.Image, null, Modifier.size(22.dp), tint = p.ink3)
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(m.name, style = ScaiType.headline, color = p.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(listOfNotNull(MediaFormat.of(m.name, m.mime).label.let { t(it) }, fileSize(m.size), if (m.width > 0) "${m.width} × ${m.height}" else null,
                if (m.kind == MediaKind.VIDEO && m.durationMs > 0) LocalMediaRepository.formatDuration(m.durationMs) else null).joinToString(FACTS),
                style = ScaiType.caption, color = p.ink2, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(listOfNotNull(dateTime(m.dateMillis, short = true), m.cameraModel?.let { t(it) }).joinToString(FACTS), style = ScaiType.caption, color = p.ink3, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (m.location == MediaLocation.PRIVATE) ScaiIcon(Glyph.Lock, t("Only in SCAI"), Modifier.size(16.dp), tint = p.ink3)
        if (fav) ScaiIcon(Glyph.HeartFill, t("Favourite"), Modifier.size(17.dp), tint = p.bad)
        if (selecting) SelectionMark(sel)
        Spacer(Modifier.width(2.dp).height(1.dp))
    }
}

/** Opens Android's share sheet. Returns false when Android refuses, which happens with several thousand files at once. */
internal fun share(context: Context, items: List<LocalMedia>): Boolean {
    if (items.isEmpty()) return true
    val uris = ArrayList(items.map { it.uri })
    val intent = if (uris.size == 1) Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, uris[0])
    else Intent(Intent.ACTION_SEND_MULTIPLE).putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
    intent.type = if (items.all { it.kind == MediaKind.VIDEO }) "video/*" else if (items.none { it.kind == MediaKind.VIDEO }) "image/*" else "*/*"
    intent.clipData = ClipData.newRawUri("", uris[0]).apply { uris.drop(1).forEach { addItem(ClipData.Item(it)) } }
    intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    return runCatching { context.startActivity(Intent.createChooser(intent, null)) }.isSuccess
}

/** Copies originals byte-for-byte to a user-chosen folder, verifying the copied length. */
private fun exportTo(context: Context, tree: Uri, items: List<LocalMedia>): Int {
    val dir = DocumentFile.fromTreeUri(context, tree) ?: return 0
    var ok = 0
    for (m in items) {
        val doc = runCatching { dir.createFile(m.mime.ifBlank { "application/octet-stream" }, m.name) }.getOrNull() ?: continue
        val copied = runCatching {
            val input = context.contentResolver.openInputStream(m.uri) ?: throw IOException("Cannot read ${m.name}")
            input.use { i ->
                val out = context.contentResolver.openOutputStream(doc.uri) ?: throw IOException("Cannot write ${m.name}")
                out.use { o -> i.copyTo(o, 256 * 1024) }
            }
        }.getOrNull()
        // A failed or short copy must not leave a partial file in the user's folder.
        if (copied != null && (m.size <= 0 || copied == m.size)) ok++ else runCatching { doc.delete() }
    }
    return ok
}

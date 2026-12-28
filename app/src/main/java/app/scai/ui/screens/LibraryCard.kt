package app.scai.ui.screens

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.scai.core.camera.Capability
import app.scai.core.camera.MediaKind
import app.scai.core.camera.RemoteMediaItem
import app.scai.core.camera.TransferOrigin
import app.scai.core.media.MediaCollection
import app.scai.core.media.MediaQuery
import app.scai.core.media.MediaSort
import app.scai.core.transfer.TransferManager
import app.scai.core.transfer.TransferRecord
import app.scai.core.transfer.TransferState
import app.scai.ui.AppViewModel
import app.scai.ui.FACTS
import app.scai.ui.components.ButtonKind
import app.scai.ui.components.DialogTitle
import app.scai.ui.components.EmptyState
import app.scai.ui.components.FocusClearOfBars
import app.scai.ui.components.GlassButton
import app.scai.ui.components.GlassChip
import app.scai.ui.components.GlassDialog
import app.scai.ui.components.GlassIconButton
import app.scai.ui.components.OptionPicker
import app.scai.ui.components.PAGE_MARGIN
import app.scai.ui.components.SheetHeader
import app.scai.ui.components.Spinner
import app.scai.ui.components.StatusPill
import app.scai.ui.dateTime
import app.scai.ui.fileSize
import app.scai.ui.icons.GlassIcon
import app.scai.ui.icons.Glyph
import app.scai.ui.icons.ScaiIcon
import app.scai.ui.t
import app.scai.ui.theme.DarkPalette
import app.scai.ui.theme.LocalScaiPalette
import app.scai.ui.theme.Motion
import app.scai.ui.theme.ScaiColors
import app.scai.ui.theme.ScaiType
import app.scai.ui.theme.Tone
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Files on the memory card in the camera: browse, copy to this phone, delete (MTP connections). */
@Composable
internal fun CameraCard(vm: AppViewModel, bottom: Dp, onConnect: () -> Unit) {
    val caps by vm.caps.collectAsState()
    val files by vm.cardItems.collectAsState()
    val items = files.orEmpty()
    val loading by vm.cardLoading.collectAsState()
    val session by vm.session.collectAsState()
    if (Capability.CONTENT_BROWSE !in caps) {
        Box(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = bottom), contentAlignment = Alignment.TopCenter) {
            if (session == null) EmptyState(Glyph.Card, t("No camera connected"), t("Connect the camera over USB in MTP mode to see the photos and movies on its memory card. Some Wi-Fi cameras can show them too."), tone = Tone.Orange) {
                GlassButton(t("Connect a camera"), onConnect, icon = Glyph.Connect, kind = ButtonKind.Primary)
            } else EmptyState(Glyph.Card, t("The card cannot be read on this connection"), t("On the camera, set the USB connection mode to MTP, then connect again. In PC Remote mode SCAI only receives new photos."), tone = Tone.Orange) {
                GlassButton(t("Change connection"), onConnect, icon = Glyph.Connect)
            }
        }
        return
    }
    val selected = remember { mutableStateListOf<String>() }
    var preview by remember { mutableStateOf<RemoteMediaItem?>(null) }
    var confirmDelete by remember { mutableStateOf<List<RemoteMediaItem>?>(null) }
    LaunchedEffect(Unit) { if (items.isEmpty()) vm.loadCard() }
    var query by rememberSaveable { mutableStateOf("") }
    var collection by rememberSaveable { mutableStateOf(MediaCollection.ALL) }
    var sort by rememberSaveable { mutableStateOf(MediaSort.NEWEST) }
    var sortPicker by remember { mutableStateOf(false) }
    val visible = remember(items, query, collection, sort) { MediaQuery.runCard(items, query, collection, sort) }
    // Latest card-import record per card file, so each tile can say queued / transferring / failed.
    val transfers by vm.transfers.collectAsState()
    val bySource = remember(transfers) { transfers.filter { it.origin == TransferOrigin.CARD_IMPORT }.sortedBy { it.id }.associateBy { it.sourceId } }
    val selecting = selected.isNotEmpty()
    BackHandler(selecting) { selected.clear() }
    Box(Modifier.fillMaxSize()) {
        FocusClearOfBars(0.dp, bottom) {
            LazyVerticalGrid(GridCells.Adaptive(TILE_MIN), Modifier.fillMaxSize(), contentPadding = PaddingValues(start = PAGE_MARGIN, end = PAGE_MARGIN, top = 2.dp, bottom = bottom + if (selecting) 76.dp else 0.dp),
                horizontalArrangement = Arrangement.spacedBy(TILE_GAP), verticalArrangement = Arrangement.spacedBy(TILE_GAP)) {
                item(span = { GridItemSpan(maxLineSpan) }, key = "header") {
                    Column(Modifier.padding(bottom = 4.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        SearchField(query) { query = it }
                        ChipRow {
                            GlassChip(t(sortLabel(sort)), false, { sortPicker = true }, icon = Glyph.Sort)
                            MediaQuery.cardCollections.forEach { c -> GlassChip(t(collectionLabel(c)), collection == c, { collection = c }) }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            if (loading) Spinner()
                            Text(when {
                                loading -> t("Reading the memory card…")
                                files == null -> t("The card has not been read yet")
                                visible.size == items.size -> if (items.size == 1) t("1 file on the card") else t("%d files on the card", items.size)
                                else -> t("%1\$d of %2\$d files on the card", visible.size, items.size)
                            }, style = ScaiType.caption, color = ScaiColors.TextSecondary, modifier = Modifier.weight(1f))
                            GlassIconButton(Glyph.Refresh, t("Read the card again"), { vm.loadCard() }, enabled = !loading)
                            GlassButton(if (visible.size == items.size) t("Copy all") else t("Copy these"), { vm.importFromCard(visible) }, icon = Glyph.Download, enabled = visible.isNotEmpty(), kind = ButtonKind.Primary)
                        }
                    }
                }
                if (!loading && files != null && visible.isEmpty()) item(span = { GridItemSpan(maxLineSpan) }, key = "empty") {
                    if (items.isEmpty()) EmptyState(Glyph.Card, t("No files on the card"), t("The camera reports no photos or movies on its memory card."), tone = Tone.Orange)
                    else EmptyState(Glyph.Search, t("Nothing found"), t("No file on the card fits the search."), tone = Tone.Neutral)
                }
                items(visible, key = { it.id }) { item ->
                    fun toggle() { if (item.id in selected) selected.remove(item.id) else selected.add(item.id) }
                    Box(Modifier.animateItem(fadeInSpec = Motion.fade(), placementSpec = Motion.plain(), fadeOutSpec = Motion.fade())) {
                        CardThumb(vm, item, item.id in selected, selecting, bySource[TransferManager.cardSourceId(item)], onClick = { if (selecting) toggle() else preview = item }, onLongClick = { toggle() })
                    }
                }
            }
        }
        val chosen = items.filter { it.id in selected }
        SelectionBar(selecting, selected.size, bottom, onCancel = { selected.clear() }, onDelete = if (Capability.CONTENT_DELETE in caps) ({ confirmDelete = chosen }) else null, deleteName = t("Delete from the camera")) {
            GlassIconButton(Glyph.SelectAll, t("Select all"), { selected.clear(); selected.addAll(visible.map { it.id }) })
            GlassButton(t("Copy to this phone"), { vm.importFromCard(chosen); selected.clear() }, icon = Glyph.Download, kind = ButtonKind.Primary)
        }
    }
    confirmDelete?.let { list -> DeleteFromCameraDialog(vm, list, onConfirm = { vm.deleteFromCard(list); selected.clear(); confirmDelete = null }, onDismiss = { confirmDelete = null }) }
    if (sortPicker) OptionPicker(t("Sort by"), MediaSort.entries.map { it.name to t(sortLabel(it)) }, sort.name, { sort = MediaSort.valueOf(it); sortPicker = false }, { sortPicker = false })
    preview?.let { p -> CardPreview(vm, p, onImport = { vm.importFromCard(listOf(p)); preview = null }, onDismiss = { preview = null }) }
}

/**
 * Explicit confirmation before deleting originals on the camera card. States how many of the
 * files are not saved on this phone, and that the deletion cannot be undone.
 */
@Composable
private fun DeleteFromCameraDialog(vm: AppViewModel, items: List<RemoteMediaItem>, onConfirm: () -> Unit, onDismiss: () -> Unit) = GlassDialog(onDismiss, maxWidth = 400.dp) {
    val notSaved by produceState<Int?>(null, items) { value = vm.countNotSaved(items) }
    GlassIcon(Glyph.Trash, tone = Tone.Red, size = 52.dp)
    DialogTitle(if (items.size == 1) t("Delete %s from the memory card?", items.first().name) else t("Delete %d files from the memory card?", items.size))
    Text(t("The originals disappear from the card in the camera and cannot be restored. Copies on this phone stay."), style = ScaiType.body, color = ScaiColors.TextSecondary)
    when (val n = notSaved) {
        null -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) { Spinner(); Text(t("Checking which files are already on this phone…"), style = ScaiType.caption, color = ScaiColors.TextSecondary) }
        0 -> StatusPill(t("All of them are saved on this phone"), ScaiColors.Good, icon = Glyph.CheckCircle)
        else -> StatusPill(if (n == 1) t("1 file is not saved on this phone") else t("%d files are not saved on this phone", n), ScaiColors.Warn, icon = Glyph.Warning)
    }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        GlassButton(t("Delete from the card"), onConfirm, Modifier.fillMaxWidth(), icon = Glyph.Trash, kind = ButtonKind.Danger, enabled = notSaved != null)
        GlassButton(t("Keep"), onDismiss, Modifier.fillMaxWidth(), kind = ButtonKind.Plain)
    }
}

/**
 * Preview of a file on the camera card. Only the camera's own embedded thumbnail is available
 * without transferring the file, so it is labelled as such; import shows the full image.
 */
@Composable
private fun CardPreview(vm: AppViewModel, item: RemoteMediaItem, onImport: () -> Unit, onDismiss: () -> Unit) = GlassDialog(onDismiss, padding = 18.dp) {
    val bmp by produceState<Bitmap?>(null, item.id) { value = vm.cardThumb(item)?.let { b -> withContext(Dispatchers.Default) { BitmapFactory.decodeByteArray(b, 0, b.size) } } }
    val saved by produceState<Boolean?>(null, item.id) { value = vm.cardItemSaved(item) }
    SheetHeader(item.name, onDismiss)
    Box(Modifier.fillMaxWidth().aspectRatio(1.5f).clip(RoundedCornerShape(18.dp)).background(Color.Black), contentAlignment = Alignment.Center) {
        bmp?.let { Image(it.asImageBitmap(), item.name, Modifier.fillMaxSize(), contentScale = ContentScale.Fit) } ?: ScaiIcon(if (item.kind == MediaKind.VIDEO) Glyph.Video else Glyph.Image, null, Modifier.size(40.dp), tint = DarkPalette.ink3)
    }
    Text(listOfNotNull(
        t(when (item.kind) { MediaKind.PHOTO -> "Photo"; MediaKind.RAW -> "RAW"; MediaKind.VIDEO -> "Video"; else -> "File" }), item.size.takeIf { it > 0 }?.let { fileSize(it) }, item.dateMillis?.let { dateTime(it) },
        if (item.width > 0) "${item.width} × ${item.height}" else null,
    ).joinToString(FACTS), style = ScaiType.caption, color = ScaiColors.TextSecondary)
    Text(t(if (bmp != null) "This is the camera's small picture. Copy the file to see it in full size." else "The camera sends no small picture for this file."), style = ScaiType.caption, color = ScaiColors.TextTertiary)
    if (saved == true) StatusPill(t("Already on this phone"), ScaiColors.Good, icon = Glyph.CheckCircle)
    GlassButton(t("Copy to this phone"), onImport, Modifier.fillMaxWidth(), icon = Glyph.Download, kind = ButtonKind.Primary, enabled = saved != true)
}

@Composable
private fun CardThumb(vm: AppViewModel, item: RemoteMediaItem, selected: Boolean, selecting: Boolean, transfer: TransferRecord?, onClick: () -> Unit, onLongClick: () -> Unit) {
    val bmp by produceState<Bitmap?>(null, item.id) {
        if (item.thumbnailAvailable) value = vm.cardThumb(item)?.let { b -> withContext(Dispatchers.Default) { BitmapFactory.decodeByteArray(b, 0, b.size) } }
    }
    // Re-checked when this file's transfer changes state, so "saved on phone" appears only after verification.
    val saved by produceState<Boolean?>(null, item.id, transfer?.state) { value = vm.cardItemSaved(item) }
    MediaTile(item.name, selected, selecting, onClick, onLongClick) {
        bmp?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
            ?: Text(item.name, style = ScaiType.caption, color = LocalScaiPalette.current.ink2, textAlign = TextAlign.Center, modifier = Modifier.align(Alignment.Center).padding(8.dp))
        Row(Modifier.align(Alignment.BottomStart).padding(7.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Badge(item.name.substringAfterLast('.').uppercase())
            if (item.size > 0) Badge(fileSize(item.size))
        }
        Box(Modifier.align(Alignment.TopEnd).padding(7.dp)) {
            // Distinguishes card files that already have a verified copy on this phone.
            if (saved == true) Badge(t("Saved"), icon = Glyph.Check, tint = DarkPalette.good)
            else when (transfer?.state) {
                TransferState.RECEIVING -> Badge("${(transfer.progress * 100).toInt()}%", icon = Glyph.Download, tint = DarkPalette.info)
                TransferState.VERIFYING -> Badge(t("Checking"))
                TransferState.QUEUED -> Badge(t("Waiting"))
                TransferState.FAILED -> Badge(t("Not copied"), icon = Glyph.Warning, tint = DarkPalette.bad)
                else -> {}
            }
        }
    }
}

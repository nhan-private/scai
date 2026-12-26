package app.scai.ui.screens

import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.background
import app.scai.core.frames.Badge as FrameBadge
import app.scai.core.frames.Category
import app.scai.core.frames.FramePhoto
import app.scai.core.frames.FrameTemplate
import app.scai.core.frames.FrameTemplates
import app.scai.core.frames.SamplePhoto
import app.scai.domain.FramesController
import app.scai.ui.AppViewModel
import app.scai.ui.components.ButtonKind
import app.scai.ui.components.EmptyState
import app.scai.ui.components.FocusClearOfBars
import app.scai.ui.components.GlassButton
import app.scai.ui.components.GlassChip
import app.scai.ui.components.GlassIconButton
import app.scai.ui.components.PAGE_MARGIN
import app.scai.ui.components.PressableBox
import app.scai.ui.components.Spinner
import app.scai.ui.glass.GlassKind
import app.scai.ui.glass.GlassSurface
import app.scai.ui.icons.Glyph
import app.scai.ui.icons.ScaiIcon
import app.scai.ui.t
import app.scai.ui.theme.LocalScaiPalette
import app.scai.ui.theme.ScaiColors
import app.scai.ui.theme.ScaiType
import app.scai.ui.theme.Tone
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** What the gallery shows: everything, the marked ones, or one group. */
private const val ALL = "all"; private const val HOT = "hot"; private const val NEW = "new"; private const val LIKED = "liked"
private const val CARD_WIDTH = 460

/** The question for photos: Android's own photo picker, which needs no permission. */
@Composable
internal fun rememberPhotoPicker(onPicked: (List<android.net.Uri>) -> Unit): () -> Unit {
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(FramesController.MOST_PHOTOS)) { if (it.isNotEmpty()) onPicked(it) }
    return { launcher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }
}

/** All frames, shown with SCAI's example pictures or with the person's own photos. A tap on one asks for photos and opens the editor. */
@Composable
internal fun FramesGallery(vm: AppViewModel, bottom: Dp) {
    val frames = vm.graph.frames
    val memory by frames.memory.collectAsState()
    val trial by frames.trial.collectAsState()
    var group by rememberSaveable { mutableStateOf(ALL) }
    var wanted by rememberSaveable { mutableStateOf<String?>(null) }
    val pickForFrame = rememberPhotoPicker { uris -> frames.open(uris, wanted) }
    val pickToTry = rememberPhotoPicker { frames.tryWith(it) }
    val list = remember(group, memory.favorites) {
        when (group) {
            ALL -> FrameTemplates.all; HOT -> FrameTemplates.all.filter { it.badge == FrameBadge.HOT }; NEW -> FrameTemplates.all.filter { it.badge == FrameBadge.NEW }
            LIKED -> FrameTemplates.all.filter { it.id in memory.favorites }
            else -> FrameTemplates.all.filter { it.category.name == group }
        }
    }
    val state = rememberLazyStaggeredGridState()
    LaunchedEffect(group) { state.scrollToItem(0) }
    FocusClearOfBars(0.dp, bottom) {
        LazyVerticalStaggeredGrid(
            StaggeredGridCells.Adaptive(152.dp), Modifier.fillMaxSize(), state, contentPadding = PaddingValues(start = PAGE_MARGIN, end = PAGE_MARGIN, top = 2.dp, bottom = bottom),
            horizontalArrangement = Arrangement.spacedBy(12.dp), verticalItemSpacing = 12.dp,
        ) {
            item(span = StaggeredGridItemSpan.FullLine, key = "header") {
                Column(Modifier.padding(bottom = 2.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (trial.isEmpty()) GlassButton(t("Try all frames with your photos"), pickToTry, Modifier.widthIn(max = 460.dp).fillMaxWidth(), icon = Glyph.ImageAdd, kind = ButtonKind.Primary)
                    else Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(t("Shown with your photos"), style = ScaiType.caption, color = ScaiColors.TextSecondary, modifier = Modifier.weight(1f).padding(start = 4.dp))
                        GlassChip(t("Other photos"), false, pickToTry, icon = Glyph.ImageAdd)
                        GlassChip(t("Examples"), false, { frames.tryWith(emptyList()) }, icon = Glyph.Restore)
                    }
                    ChipRow {
                        GlassChip(t("All"), group == ALL, { group = ALL })
                        GlassChip(t("Popular"), group == HOT, { group = HOT })
                        GlassChip(t("New"), group == NEW, { group = NEW })
                        GlassChip(t("Favourites"), group == LIKED, { group = LIKED }, icon = Glyph.Heart)
                        Category.entries.forEach { c -> GlassChip(t(c.label), group == c.name, { group = c.name }) }
                    }
                }
            }
            if (list.isEmpty()) item(span = StaggeredGridItemSpan.FullLine, key = "empty") {
                EmptyState(Glyph.Heart, t("No favourite frames yet"), t("Tap the heart on a frame to find it here again."), tone = Tone.Red)
            }
            items(list, key = { it.id }) { f ->
                val index = remember(f.id) { FrameTemplates.all.indexOf(f) }
                FrameCard(vm, f, index, trial.getOrNull(if (trial.isEmpty()) 0 else index % trial.size), f.id in memory.favorites, onLike = { frames.favorite(f.id) }) {
                    if (trial.isEmpty()) { wanted = f.id; pickForFrame() } else frames.start(trial, f.id)
                }
            }
        }
    }
}

@Composable
private fun FrameCard(vm: AppViewModel, f: FrameTemplate, index: Int, own: app.scai.domain.DraftPhoto?, liked: Boolean, onLike: () -> Unit, onClick: () -> Unit) {
    val frames = vm.graph.frames
    val version by frames.pictures.version.collectAsState()
    var broken by remember(own) { mutableStateOf(false) }
    val shape by produceState<Pair<FramePhoto, Float>?>(null, own, f.id) {
        value = null
        value = try { withContext(Dispatchers.Default) { (own?.let { frames.photo(it) } ?: SamplePhoto.of(index, f)).let { it to frames.renderer.shape(it, f.style()) } } }
        catch (e: CancellationException) { throw e } catch (_: Exception) { broken = true; null }
    }
    val picture by produceState<Bitmap?>(null, shape, version) { shape?.let { (p, _) -> value = frames.thumbnail(p, f.style(), CARD_WIDTH, CARD_WIDTH * 2) } }
    val name = t(f.title)
    GlassSurface(Modifier.fillMaxWidth(), radius = 20.dp, kind = GlassKind.Tile) {
        Column {
            PressableBox(onClick, Modifier.fillMaxWidth(), radius = 20.dp, onClickLabel = t("Use this frame")) {
                Column {
                    Box(Modifier.fillMaxWidth().aspectRatio((shape?.second ?: .9f).coerceIn(.45f, 2.4f)).clip(RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp)).background(LocalScaiPalette.current.fillStrong), contentAlignment = Alignment.Center) {
                        picture?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit) } ?: if (broken) ScaiIcon(Glyph.Warning, t("SCAI cannot open this photo."), tint = ScaiColors.TextTertiary) else Spinner(size = 20.dp)
                        f.badge?.let { b -> Badge(t(if (b == FrameBadge.HOT) "Popular" else "New"), Modifier.align(Alignment.TopStart).padding(8.dp)) }
                    }
                    Column(Modifier.padding(start = 12.dp, end = 46.dp, top = 9.dp, bottom = 11.dp)) {
                        Text(name, style = ScaiType.headline, color = ScaiColors.TextPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Text(t(f.category.label), style = ScaiType.caption, color = ScaiColors.TextTertiary, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.clearAndSetSemantics { })
                    }
                }
            }
        }
        GlassIconButton(if (liked) Glyph.HeartFill else Glyph.Heart, t("Favourite: %s", name), onLike, Modifier.align(Alignment.BottomEnd).padding(6.dp), size = 38.dp, active = liked, tone = Tone.Red)
    }
}

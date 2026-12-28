package app.scai.ui.screens

import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.items
import androidx.compose.foundation.lazy.staggeredgrid.rememberLazyStaggeredGridState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.scai.core.frames.Badge as FrameBadge
import app.scai.core.frames.Category
import app.scai.core.frames.FramePhoto
import app.scai.core.frames.FrameTemplate
import app.scai.core.frames.FrameTemplates
import app.scai.core.frames.Gear
import app.scai.core.frames.GearPicture
import app.scai.core.frames.GearPictures
import app.scai.core.frames.SamplePhoto
import app.scai.domain.FramesController
import app.scai.ui.AppViewModel
import app.scai.ui.components.EmptyState
import app.scai.ui.components.FocusClearOfBars
import app.scai.ui.components.GlassChip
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

/** The question for photos and videos: Android's own photo picker, which needs no permission. */
@Composable
internal fun rememberPhotoPicker(onPicked: (List<android.net.Uri>) -> Unit): () -> Unit {
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.PickMultipleVisualMedia(FramesController.MOST_PHOTOS)) { if (it.isNotEmpty()) onPicked(it) }
    return { launcher.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageAndVideo)) }
}

/** All frames, shown with SCAI's example pictures or with the person's own photos. A tap on one asks for photos and opens the editor. */
@Composable
internal fun FramesGallery(vm: AppViewModel, bottom: Dp) {
    val frames = vm.graph.frames
    val memory by frames.memory.collectAsState()
    val trial by frames.trial.collectAsState()
    val settings by vm.settings.collectAsState()
    var group by rememberSaveable { mutableStateOf(ALL) }
    var wanted by rememberSaveable { mutableStateOf<String?>(null) }
    val pickForFrame = rememberPhotoPicker { uris -> frames.open(uris, wanted) }
    val pickToTry = rememberPhotoPicker { frames.tryWith(it) }
    LaunchedEffect(settings.gearPictures) { frames.fetchExamples() }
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
            StaggeredGridCells.Adaptive(160.dp), Modifier.fillMaxSize(), state, contentPadding = PaddingValues(start = PAGE_MARGIN, end = PAGE_MARGIN, top = 2.dp, bottom = bottom),
            horizontalArrangement = Arrangement.spacedBy(11.dp), verticalItemSpacing = 11.dp,
        ) {
            item(span = StaggeredGridItemSpan.FullLine, key = "header") {
                Column(Modifier.padding(bottom = 3.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ChipRow {
                        GlassChip(t(if (trial.isEmpty()) "Your photos" else "Other photos"), trial.isNotEmpty(), pickToTry, icon = Glyph.ImageAdd)
                        if (trial.isNotEmpty()) GlassChip(t("Examples"), false, { frames.tryWith(emptyList()) }, icon = Glyph.Restore)
                        GlassChip(t("All"), group == ALL, { group = ALL })
                        GlassChip(t("Popular"), group == HOT, { group = HOT })
                        GlassChip(t("New"), group == NEW, { group = NEW })
                        GlassChip(t("Favourites"), group == LIKED, { group = LIKED }, icon = Glyph.Heart)
                        Category.entries.forEach { c -> GlassChip(t(c.label), group == c.name, { group = c.name }) }
                    }
                    if (settings.gearPictures) PicturesMissing(vm)
                }
            }
            if (list.isEmpty()) item(span = StaggeredGridItemSpan.FullLine, key = "empty") {
                EmptyState(Glyph.Heart, t("No favourite frames yet"), t("Tap the heart on a frame to find it here again."), tone = Tone.Red)
            }
            items(list, key = { it.id }) { f ->
                val index = remember(f.id) { FrameTemplates.all.indexOf(f) }
                FrameCard(vm, f, if (trial.isEmpty()) null else trial[index % trial.size], f.id in memory.favorites, onLike = { frames.favorite(f.id) }) {
                    if (trial.isEmpty()) { wanted = f.id; pickForFrame() } else frames.start(trial, f.id)
                }
            }
            if (list.isNotEmpty()) item(span = StaggeredGridItemSpan.FullLine, key = "sources") {
                Text(
                    listOfNotNull(if (settings.gearPictures) t("Product pictures belong to their makers. SCAI loads them from the makers' sites for private use.") else null, if (trial.isEmpty()) t("The example photos are free of rights; their shooting details are made up.") else null).joinToString(" "),
                    style = ScaiType.label, color = ScaiColors.TextTertiary, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp),
                )
            }
        }
    }
}

/** Without internet the frames stand without cameras and lenses: says so, and offers another try. */
@Composable
private fun PicturesMissing(vm: AppViewModel) {
    val states by vm.graph.frames.pictures.states.collectAsState()
    if (states.values.none { it is GearPicture.Failed } || states.values.any { it == GearPicture.Loading }) return
    Row(Modifier.padding(start = 4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(t("The pictures of cameras and lenses could not be loaded."), style = ScaiType.caption, color = ScaiColors.TextSecondary, modifier = Modifier.weight(1f))
        GlassChip(t("Try again"), false, { vm.graph.frames.fetchExamples(again = true) }, icon = Glyph.Refresh)
    }
}

private val CARD = 18.dp

@Composable
private fun FrameCard(vm: AppViewModel, f: FrameTemplate, own: app.scai.domain.DraftPhoto?, liked: Boolean, onLike: () -> Unit, onClick: () -> Unit) {
    val frames = vm.graph.frames; val context = LocalContext.current
    // Frames with a name show the person's own, once SCAI knows it.
    val memory by frames.memory.collectAsState(); val style = remember(f.id, memory.author, memory.avatar) { frames.designed(f, memory) }
    var broken by remember(own) { mutableStateOf(false) }
    val photo by produceState<FramePhoto?>(null, own, f.id) {
        value = null
        value = try { withContext(Dispatchers.Default) { own?.let { frames.photo(it) } ?: SamplePhoto.of(context, f) } } catch (e: CancellationException) { throw e } catch (_: Throwable) { broken = true; null }
    }
    // The place of the picture first, then the picture: the wall does not jump while it is drawn.
    val looks = gearLooks(frames.pictures, photo?.info?.body, photo?.info?.glass)
    val shape by produceState<Float?>(null, photo, looks, style) { photo?.let { p -> value = withContext(Dispatchers.Default) { frames.renderer.shape(p, style) } } }
    val picture by produceState<Bitmap?>(null, photo, looks, style) { photo?.let { value = frames.thumbnail(it, style, CARD_WIDTH, CARD_WIDTH * 2) } }
    val name = t(f.title); val top = RoundedCornerShape(topStart = CARD, topEnd = CARD)
    GlassSurface(Modifier.fillMaxWidth(), radius = CARD, kind = GlassKind.Tile) {
        Column {
            PressableBox(onClick, Modifier.fillMaxWidth(), radius = CARD, onClickLabel = t("Use this frame")) {
                Column {
                    Box(Modifier.fillMaxWidth().aspectRatio((shape ?: .9f).coerceIn(.45f, 2.4f)).clip(top).background(LocalScaiPalette.current.fillStrong), contentAlignment = Alignment.Center) {
                        picture?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit) } ?: if (broken) ScaiIcon(Glyph.Warning, t("SCAI cannot open this photo."), tint = ScaiColors.TextTertiary) else Spinner(size = 20.dp)
                        f.badge?.let { Ribbon(it, Modifier.align(Alignment.TopStart).padding(8.dp)) }
                    }
                    Column(Modifier.padding(start = 12.dp, end = 12.dp, top = 10.dp, bottom = 11.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(name, style = ScaiType.caption, fontWeight = FontWeight.SemiBold, color = ScaiColors.TextPrimary, maxLines = 2, overflow = TextOverflow.Ellipsis)
                        Row(Modifier.clearAndSetSemantics { }.padding(end = 26.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            ScaiIcon(Glyph.Layers, null, Modifier.size(13.dp), tint = ScaiColors.TextTertiary)
                            Text(t(f.category.label), style = ScaiType.label, color = ScaiColors.TextTertiary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }
        }
        Heart(liked, t("Favourite: %s", name), onLike, Modifier.align(Alignment.BottomEnd))
    }
}

/**
 * Changes when a picture of this camera or this lens arrives. The gallery loads a dozen of them at the same time: a card that began anew with
 * each would stay empty until the last one had come.
 */
@Composable
internal fun gearLooks(pictures: GearPictures, gear: Gear?, other: Gear? = null): String {
    val version by pictures.version.collectAsState()
    return remember(version, gear, other) { pictures.stamp(gear, other) }
}

/** A plain outline: the picture is the point of the card, not its buttons. */
@Composable
private fun Heart(on: Boolean, name: String, onClick: () -> Unit, modifier: Modifier) {
    val state = t(if (on) "On" else "Off")
    Box(modifier.size(46.dp).clip(CircleShape).toggleable(on, role = Role.Button) { onClick() }.semantics { contentDescription = name; stateDescription = state }, contentAlignment = Alignment.Center) {
        ScaiIcon(if (on) Glyph.HeartFill else Glyph.Heart, null, Modifier.padding(top = 9.dp, start = 7.dp).size(19.dp), tint = if (on) ScaiColors.Bad else ScaiColors.TextTertiary)
    }
}

@Composable
private fun Ribbon(b: FrameBadge, modifier: Modifier) = Text(
    t(if (b == FrameBadge.HOT) "Popular" else "New"), style = ScaiType.label, fontWeight = FontWeight.SemiBold, color = if (b == FrameBadge.HOT) Color(0xFFFFC08A) else Color(0xFFA9DCFF), maxLines = 1,
    modifier = modifier.clip(RoundedCornerShape(50)).background(Color(0xC21B1E25)).padding(horizontal = 9.dp, vertical = 4.dp),
)

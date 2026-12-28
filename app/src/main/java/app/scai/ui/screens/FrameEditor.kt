package app.scai.ui.screens

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.WindowCompat
import app.scai.core.camera.MediaKind
import app.scai.core.frames.Category
import app.scai.core.frames.Control
import app.scai.core.frames.Device
import app.scai.core.frames.FramePhoto
import app.scai.core.frames.FrameStyle
import app.scai.core.frames.FrameTemplate
import app.scai.core.frames.FrameTemplates
import app.scai.core.frames.Ground
import app.scai.core.frames.Letters
import app.scai.core.frames.MovieLoader
import app.scai.core.frames.Ratio
import app.scai.core.video.MovieSettings
import app.scai.domain.DraftPhoto
import app.scai.domain.FrameDraft
import app.scai.domain.FrameSaving
import app.scai.domain.FramesController
import app.scai.ui.AppViewModel
import app.scai.ui.FrozenWindowGuard
import app.scai.ui.ToastHost
import app.scai.ui.components.ButtonKind
import app.scai.ui.components.ConfirmDialog
import app.scai.ui.components.DialogTitle
import app.scai.ui.components.EmptyState
import app.scai.ui.components.GlassButton
import app.scai.ui.components.GlassChip
import app.scai.ui.components.GlassDialog
import app.scai.ui.components.GlassIconButton
import app.scai.ui.components.LiquidProgress
import app.scai.ui.components.LocalRowScroll
import app.scai.ui.components.NameDialog
import app.scai.ui.components.SliderRow
import app.scai.ui.components.Spinner
import app.scai.ui.components.keptInView
import app.scai.ui.icons.GlassIcon
import app.scai.ui.icons.Glyph
import app.scai.ui.icons.ScaiIcon
import app.scai.ui.t
import app.scai.ui.theme.Appearance
import app.scai.ui.theme.DarkPalette
import app.scai.ui.theme.LocalScaiPalette
import app.scai.ui.theme.ScaiColors
import app.scai.ui.theme.ScaiType
import app.scai.ui.theme.Tone
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.withContext

private enum class EditorTab(val label: String) {
    FRAME("Frame"), PLACE("Position"), GLASS("Glass"), DEVICE("Device"), LOGO("Logo"), DETAILS("Settings shown"), GROUND("Background"), SHADOW("Drop shadow"), MARGINS("Margins"), RECIPES("Styles");

    fun fits(f: FrameTemplate): Boolean = when (this) {
        FRAME, MARGINS, RECIPES -> true
        DETAILS -> Control.FIELDS in f.uses || Control.AVATAR in f.uses || f.texts.isNotEmpty()
        PLACE -> Control.SPOT in f.uses
        GLASS -> Control.GLASS in f.uses
        DEVICE -> Control.DEVICE in f.uses || Control.FIELDS in f.uses || Control.MARK in f.uses
        LOGO -> Control.MARK in f.uses
        GROUND -> Control.GROUND in f.uses
        SHADOW -> Control.SHADOW in f.uses || Control.CORNER in f.uses
    }
}

/** The editor lies over the whole app while a photo is being framed. */
@Composable
internal fun FrameEditorHost(vm: AppViewModel) {
    val draft by vm.graph.frames.draft.collectAsState()
    draft?.let { FrameEditor(vm, it) }
}

@Composable
private fun FrameEditor(vm: AppViewModel, draft: FrameDraft) {
    val frames = vm.graph.frames
    Dialog(onDismissRequest = frames::close, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        val view = LocalView.current
        SideEffect { (view.parent as? DialogWindowProvider)?.window?.let { w -> WindowCompat.getInsetsController(w, view).run { isAppearanceLightStatusBars = false; isAppearanceLightNavigationBars = false } } }
        FrozenWindowGuard.InstallInDialog()
        Appearance(DarkPalette) { EditorPage(vm, draft) }
    }
}

private class Opened(val photo: FramePhoto?, val of: DraftPhoto, /** What SCAI can say about a file that does not open. */ val why: String? = null)

/** Air at both sides of a row; the row itself runs from edge to edge. */
internal val EDGE = 16.dp

/** A small phone, or one with everything set to large: the rows are lower there, so that the names below the pictures stay on the screen. */
@Composable
internal fun lowWindow(): Boolean = with(LocalDensity.current) { LocalWindowInfo.current.containerSize.height.toDp() } < 640.dp

/**
 * The page has one order from bottom to top: the subject, its choices, the pictures to choose from, the photos and the frame. The photo
 * itself, strongly blurred, lies behind everything.
 */
@Composable
internal fun EditorPage(vm: AppViewModel, draft: FrameDraft) {
    val frames = vm.graph.frames
    val opened by produceState<Opened?>(null, draft.photo) {
        // The photo before stays on the screen until the next one is ready.
        value = try { Opened(frames.photo(draft.photo), draft.photo) } catch (e: CancellationException) { throw e } catch (e: Throwable) { Opened(null, draft.photo, e.message.takeIf { it == MovieLoader.UNREADABLE || it == MovieLoader.IS_RAW }) }
    }
    val photo = opened?.photo
    val template = FrameTemplates[draft.style.template]
    var tab by rememberSaveable { mutableStateOf(EditorTab.FRAME) }
    val tabs = EditorTab.entries.filter { it.fits(template) }
    if (tab !in tabs) tab = EditorTab.FRAME
    // The pictures of this camera and this lens come by themselves, as far as the person lets SCAI load them.
    val settings by vm.settings.collectAsState()
    LaunchedEffect(photo?.info?.body, photo?.info?.glass, settings.gearPictures, settings.makerPictures) { photo?.info?.body?.let { frames.fetch(it, back = true) }; photo?.info?.glass?.let { frames.fetch(it) } }

    BoxWithConstraints(Modifier.fillMaxSize().background(Color(0xFF14171E))) {
        photo?.let { p ->
            val ground by produceState<Bitmap?>(null, p.key) { value = withContext(Dispatchers.Default) { p.ground } }
            ground?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
        }
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0x590B0D12), Color(0x4D0B0D12), Color(0xB80B0D12)))))
        val panel: @Composable (Modifier) -> Unit = { m -> Panel(vm, draft, photo, template, tabs, tab, { tab = it }, m) }
        val high = maxHeight
        if (maxWidth > maxHeight && maxWidth > 560.dp) Row(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 12.dp, vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Column(Modifier.weight(1f)) { TopLine(vm, draft, opened); Preview(vm, draft, opened, Modifier.weight(1f).fillMaxWidth().padding(top = 10.dp)) }
            panel(Modifier.width(380.dp).fillMaxHeight().clip(RoundedCornerShape(26.dp)).background(PANEL))
        } else Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))) {
            TopLine(vm, draft, opened, Modifier.padding(horizontal = 14.dp, vertical = 8.dp))
            Preview(vm, draft, opened, Modifier.weight(1f).fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 6.dp, bottom = 16.dp))
            // The panel reaches the lower edge of the screen, behind Android's own bar.
            panel(Modifier.fillMaxWidth().height(if (lowWindow()) (high * .56f).coerceAtLeast(280.dp) else (high * .49f).coerceIn(300.dp, 420.dp)).clip(RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp)).background(PANEL).windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom)))
        }
        Box(Modifier.align(Alignment.TopCenter).safeDrawingPadding().padding(top = 6.dp, start = 16.dp, end = 16.dp)) { ToastHost(vm) }
    }
    SavingDialog(vm)
}

private val PANEL = Color(0x8A0E1118)

@Composable
private fun TopLine(vm: AppViewModel, draft: FrameDraft, opened: Opened?, modifier: Modifier = Modifier) {
    var ask by remember { mutableStateOf(false) }
    val frames = vm.graph.frames; val movie = draft.photo.movie; val movies = draft.photos.count { it.movie }
    val ready = opened?.photo?.takeIf { opened.of == draft.photo && it.movie != null }
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        GlassIconButton(Glyph.ChevronLeft, t("Back"), frames::close, size = 44.dp, onPicture = true)
        Text(if (movie) t("Video frame") else t("Photo frame"), style = ScaiType.title, color = Color.White, maxLines = 1, autoSize = TextAutoSize.StepBased(13.sp, ScaiType.title.fontSize, 1.sp), overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).semantics { heading() })
        GlassButton(t("Save"), { if (movie || draft.photos.size > 1) ask = true else frames.save(false) }, icon = Glyph.Download, kind = ButtonKind.Primary, enabled = !movie || ready != null)
    }
    if (ask && movie) ready?.let { MovieSaveDialog(vm, draft, it) { ask = false } }
    else if (ask) GlassDialog({ ask = false }, maxWidth = 400.dp) {
        DialogTitle(if (movies == 0) t("Which photos?") else t("Which files?"))
        Text(if (movies == 0) t("Every photo gets this frame with its own details. Your photos stay as they are; SCAI saves new files.") else t("Every file gets this frame with its own details. The originals stay as they are; SCAI saves new files."), style = ScaiType.body, color = ScaiColors.TextSecondary)
        if (movies > 0) Text(if (vm.graph.settings.current.movie.mode == MovieSettings.Mode.STRAIGHT) t("Videos are saved straight. To choose otherwise, open a video first and tap Save there.") else t("Videos are compressed as you set it last. To choose otherwise, open a video first and tap Save there."), style = ScaiType.caption, color = ScaiColors.TextTertiary)
        GlassButton(if (movies == 0) t("Save all %d photos", draft.photos.size) else t("Save all %d files", draft.photos.size), { ask = false; frames.save(true) }, Modifier.fillMaxWidth(), icon = Glyph.SelectAll, kind = ButtonKind.Primary)
        GlassButton(t("Only this photo"), { ask = false; frames.save(false) }, Modifier.fillMaxWidth(), icon = Glyph.Image)
        GlassButton(t("Cancel"), { ask = false }, Modifier.fillMaxWidth(), kind = ButtonKind.Plain)
    }
}

/** The framed photo. While a slider moves only the newest state is drawn; states in between are skipped. */
@Composable
private fun Preview(vm: AppViewModel, draft: FrameDraft, opened: Opened?, modifier: Modifier) {
    val frames = vm.graph.frames
    val version by frames.pictures.version.collectAsState()
    var size by remember { mutableStateOf(IntSize.Zero) }
    var shown by remember { mutableStateOf<Bitmap?>(null) }
    val style by rememberUpdatedState(draft.style); val photo by rememberUpdatedState(opened?.photo); val v by rememberUpdatedState(version)
    LaunchedEffect(Unit) {
        snapshotFlow { listOf(photo, style, photo?.info?.let { frames.pictures.stamp(it.body, it.glass) } to v.coerceAtMost(0), size) }.conflate().collect {
            val p = photo; val s = size
            if (p != null && s.width > 0 && s.height > 0) shown = withContext(Dispatchers.Default) { frames.renderer.preview(p, style, s.width.coerceAtMost(1600), s.height.coerceAtMost(1600)) }
        }
    }
    val name = t("Preview: %s", t(FrameTemplates[draft.style.template].title))
    Box(modifier.onSizeChanged { size = it }, contentAlignment = Alignment.Center) {
        if (opened != null && opened.photo == null) EmptyState(Glyph.Warning, if (draft.photo.movie) t("SCAI cannot open this video.") else t("SCAI cannot open this photo."), opened.why?.let { t(it) } ?: t("The file may be damaged or in a format that this phone does not know."), tone = Tone.Orange)
        else shown?.let { Image(it.asImageBitmap(), name, Modifier.fillMaxSize(), contentScale = ContentScale.Fit) } ?: Spinner(size = 28.dp, color = Color.White)
        opened?.photo?.let { p -> shown?.let { if (p.movie != null) FramedVideo(vm, p, draft.style, size, it) } }
    }
}

// ------------------------------------------------------------------------------------------------ the panel

private enum class LogoPart(val label: String) { SUGGESTED("Suggested"), MINE("Mine"), SIZE("Size") }

@Composable
private fun Panel(vm: AppViewModel, draft: FrameDraft, photo: FramePhoto?, template: FrameTemplate, tabs: List<EditorTab>, tab: EditorTab, onTab: (EditorTab) -> Unit, modifier: Modifier) {
    val frames = vm.graph.frames; val style = draft.style
    val memory by frames.memory.collectAsState()
    // "" = favourites
    var group by rememberSaveable { mutableStateOf(template.category.name) }
    var part by rememberSaveable { mutableStateOf(LogoPart.SUGGESTED) }
    var device by rememberSaveable { mutableStateOf(if (designedDevice(template) == Device.LENS) DevicePart.LENS else DevicePart.CAMERA) }
    if (!device.fits(template)) device = DevicePart.CAMERA
    val body = photo?.let { it.file.body ?: it.info.body }; LaunchedEffect(body) { frames.seen(body) }
    var naming by remember { mutableStateOf(false) }
    Column(modifier) {
        PhotoStrip(vm, draft)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(7.dp, if (tab == EditorTab.DEVICE) Alignment.Top else Alignment.CenterVertically)) {
            when (tab) {
                EditorTab.FRAME -> { NamelessNote(vm, photo, draft.style) { device = DevicePart.CAMERA; onTab(EditorTab.DEVICE) }; FrameTab(vm, draft, photo, group) }
                EditorTab.PLACE -> PlaceTab(vm, style, template)
                EditorTab.GLASS -> GlassTab(vm, style)
                EditorTab.DEVICE -> DeviceTab(vm, draft, photo, template, device)
                EditorTab.LOGO -> when (part) {
                    LogoPart.SUGGESTED -> MarkGrid(vm, style, photo)
                    LogoPart.MINE -> OwnPictures(vm, style, logo = true)
                    LogoPart.SIZE -> {
                        Column(Modifier.padding(horizontal = EDGE)) { Size(t("Size"), style.markSize) { v -> frames.edit { it.copy(markSize = v) } } }
                        if (Control.LETTERS in template.uses && !EditorTab.DETAILS.fits(template)) LetterChoices(vm, style)
                    }
                }
                EditorTab.DETAILS -> Column(Modifier.padding(horizontal = EDGE), verticalArrangement = Arrangement.spacedBy(4.dp)) { DetailsTab(vm, draft, photo, template) }
                EditorTab.GROUND -> GroundTab(vm, style, photo, template)
                EditorTab.SHADOW -> Column(Modifier.padding(horizontal = EDGE)) { ShadowTab(vm, style, template) }
                EditorTab.MARGINS -> Column(Modifier.padding(horizontal = EDGE)) { MarginsTab(vm, style, template) }
                EditorTab.RECIPES -> RecipesTab(vm, photo)
            }
        }
        // The choices of a subject stand right above its name, within reach of the thumb.
        when (tab) {
            EditorTab.FRAME -> Choices { if (memory.favorites.isNotEmpty()) GlassChip(t("Favourites"), group == "", { group = "" }, icon = Glyph.Heart); Category.entries.forEach { c -> GlassChip(t(c.label), group == c.name, { group = c.name }) } }
            EditorTab.DEVICE -> Choices(middle = true) { DevicePart.entries.filter { it.fits(template) }.forEach { p -> GlassChip(t(p.label), device == p, { device = p }) } }
            // On glass the colour of the letters follows from that of the glass.
            EditorTab.PLACE -> if (Control.GLASS !in template.uses) LetterChoices(vm, style)
            EditorTab.GLASS -> Choices(middle = true) { listOf(Letters.AUTO to t("Automatic"), Letters.WHITE to t("Dark glass"), Letters.BLACK to t("Light glass")).forEach { (l, name) -> GlassChip(name, style.letters == l, { frames.edit { it.copy(letters = l) } }) } }
            EditorTab.LOGO -> Choices(middle = true) { LogoPart.entries.forEach { p -> GlassChip(t(p.label), part == p, { part = p }) } }
            EditorTab.GROUND -> Choices { Ground.entries.forEach { g -> GlassChip(t(g.label), (style.ground ?: template.ground) == g, { frames.edit { it.copy(ground = g) } }) } }
            EditorTab.MARGINS -> Choices { Ratio.entries.forEach { r -> GlassChip(t(r.label), style.ratio == r, { frames.edit { it.copy(ratio = r) } }) } }
            EditorTab.RECIPES -> Choices(middle = true) { GlassChip(t("Save this style"), false, { naming = true }, icon = Glyph.Plus) }
            EditorTab.DETAILS -> if (Control.LETTERS in template.uses && Control.SPOT !in template.uses && Control.GLASS !in template.uses) LetterChoices(vm, style)
            EditorTab.SHADOW -> {}
        }
        TabRow(tabs, tab, onTab)
    }
    if (naming) NameDialog(t("Save this style"), "", t("Name of the style"), 40, onDone = { naming = false; frames.saveRecipe(it) }, onDismiss = { naming = false })
}

@Composable
internal fun Choices(middle: Boolean = false, content: @Composable RowScope.() -> Unit) {
    val scroll = rememberScrollState()
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        CompositionLocalProvider(LocalRowScroll provides scroll) { Row((if (middle) Modifier else Modifier.fillMaxWidth()).horizontalScroll(scroll).padding(horizontal = EDGE, vertical = 2.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), content = content) }
    }
}

/** The colour of the letters that stand on the photo. */
@Composable
private fun LetterChoices(vm: AppViewModel, style: FrameStyle) = Choices(middle = true) { Letters.entries.forEach { l -> GlassChip(t(l.label), style.letters == l, { vm.graph.frames.edit { it.copy(letters = l) } }) } }

/** The subjects as plain words; a short line stands under the open one. */
@Composable
private fun TabRow(tabs: List<EditorTab>, now: EditorTab, onTab: (EditorTab) -> Unit) {
    val scroll = rememberScrollState(); val p = LocalScaiPalette.current
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { CompositionLocalProvider(LocalRowScroll provides scroll) {
        Row(Modifier.horizontalScroll(scroll).padding(horizontal = 8.dp)) {
            tabs.forEach { tab ->
                val on = tab == now; val line by animateFloatAsState(if (on) 1f else 0f, label = "tab")
                Column(Modifier.keptInView(on).clip(RoundedCornerShape(12.dp)).selectable(on, role = Role.Tab) { onTab(tab) }.heightIn(min = 50.dp).padding(horizontal = 9.dp, vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                    Text(t(tab.label), style = ScaiType.headline, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Medium, color = if (on) Color.White else p.ink2, maxLines = 1)
                    Box(Modifier.padding(top = 6.dp).size(24.dp, 3.dp).graphicsLayer { scaleX = line; alpha = line }.clip(CircleShape).background(Color.White))
                }
            }
        }
    } }
}

// ------------------------------------------------------------------------------------------------ pictures in rows

private val TILE = 58.dp

/** A square to choose from: a picture on light grey, as in a shop. */
@Composable
internal fun ChoiceTile(name: String, on: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, ground: Color = Color(0xFFDFE1E6), side: Dp = TILE, content: @Composable () -> Unit) = Box(
    modifier.size(side).then(if (on) Modifier.border(2.5.dp, Color.White, RoundedCornerShape(13.dp)) else Modifier).padding(if (on) 1.dp else 2.dp).clip(RoundedCornerShape(12.dp)).background(ground)
        .selectable(on, role = Role.RadioButton, onClick = onClick).semantics { contentDescription = name }.padding(4.dp), contentAlignment = Alignment.Center,
) { content() }

/** A word inside a tile, where there is no picture. */
@Composable
internal fun TileWord(text: String) = Text(text, style = ScaiType.label, lineHeight = 12.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFF3A3F4B), textAlign = TextAlign.Center,
    // A line for a word, and smaller letters rather than a word in two parts.
    maxLines = text.trim().count { it == ' ' }.coerceAtMost(2) + 1, autoSize = TextAutoSize.StepBased(4.sp, 10.sp, .5.sp))

@Composable
internal fun Tiles(state: LazyListState = rememberLazyListState(), content: LazyListScope.() -> Unit) = LazyRow(Modifier.fillMaxWidth(), state, contentPadding = PaddingValues(horizontal = EDGE), horizontalArrangement = Arrangement.spacedBy(9.dp), content = content)

/** What a row is about, and what is chosen in it. */
@Composable
internal fun RowTitle(text: String, chosen: String?, end: @Composable RowScope.() -> Unit = {}) = Row(Modifier.fillMaxWidth().padding(horizontal = EDGE), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
    Text(text, style = ScaiType.caption, color = ScaiColors.TextSecondary, maxLines = 1)
    Text(chosen.orEmpty(), style = ScaiType.caption, fontWeight = FontWeight.SemiBold, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
    end()
}

@Composable
private fun PhotoStrip(vm: AppViewModel, draft: FrameDraft) {
    val frames = vm.graph.frames
    val add = rememberPhotoPicker { frames.addPhotos(it) }
    val state = rememberLazyListState(); val side = if (lowWindow()) 40.dp else 52.dp
    LaunchedEffect(draft.current) { state.animateScrollToItem(draft.current) }
    Row(Modifier.fillMaxWidth().padding(start = 10.dp, end = 10.dp, top = 10.dp).clip(RoundedCornerShape(18.dp)).background(Color(0x73090B10)).padding(7.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        LazyRow(Modifier.weight(1f), state, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            itemsIndexed(draft.photos, key = { _, p -> p.uri }) { i, p ->
                val small by produceState<Bitmap?>(null, p.uri) {
                    value = vm.thumbnail(Uri.parse(p.uri), if (p.movie) MediaKind.VIDEO else null)
                        // Android keeps no small picture of it: take the opened photo.
                        ?: try { frames.photo(p).small } catch (e: CancellationException) { throw e } catch (_: Throwable) { null }
                }
                val on = i == draft.current
                Box(Modifier.size(side)) {
                    Box(Modifier.fillMaxSize().clip(RoundedCornerShape(11.dp)).background(Color.White.copy(alpha = .12f)).then(if (on) Modifier.border(2.dp, Color.White, RoundedCornerShape(11.dp)) else Modifier)
                        .selectable(on, role = Role.Tab) { frames.show(i) }.semantics { contentDescription = p.name }) {
                        small?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
                        if (p.movie) Box(Modifier.align(Alignment.BottomStart).padding(3.dp).clip(CircleShape).background(Color(0x99000000)).padding(3.dp)) { ScaiIcon(Glyph.Play, null, Modifier.size(11.dp), tint = Color.White) }
                    }
                    if (draft.photos.size > 1 && on) GlassIconButton(Glyph.Close, t("Take %s out", p.name), { frames.removePhoto(i) }, Modifier.align(Alignment.TopEnd), size = 24.dp, onPicture = true)
                }
            }
        }
        val name = t("Add photos or videos")
        if (draft.photos.size < FramesController.MOST_PHOTOS) Box(Modifier.size(side).clip(RoundedCornerShape(11.dp)).background(Color.White.copy(alpha = .16f)).clickable(role = Role.Button, onClick = add).semantics { contentDescription = name }, contentAlignment = Alignment.Center) { ScaiIcon(Glyph.Plus, null, Modifier.size(22.dp), tint = Color.White) }
    }
}

// ------------------------------------------------------------------------------------------------ frame

/** This photo in the frames of a group, small. */
@Composable
private fun FrameTab(vm: AppViewModel, draft: FrameDraft, photo: FramePhoto?, group: String) {
    val frames = vm.graph.frames
    val memory by frames.memory.collectAsState(); val looks = gearLooks(frames.pictures, photo?.info?.body, photo?.info?.glass)
    val list = remember(group, memory.favorites) { FrameTemplates.all.filter { if (group == "") it.id in memory.favorites else it.category.name == group } }
    val state = rememberLazyListState()
    LaunchedEffect(group) { state.scrollToItem(list.indexOfFirst { it.id == draft.style.template }.coerceAtLeast(0)) }
    Tiles(state) {
        items(list, key = { it.id }) { f ->
            val small by produceState<Bitmap?>(null, photo, f.id, looks, memory.author, memory.avatar) { photo?.let { value = frames.thumbnail(it, frames.designed(f, memory), 420, 300) } }
            Sample(t(f.title), small, f.id == draft.style.template) { frames.switchTo(f.id) }
        }
    }
}

/** A framed photo to choose from, as high as its neighbours and as wide as its frame. */
@Composable
private fun Sample(name: String, picture: Bitmap?, on: Boolean, onClick: () -> Unit) {
    val shape = (picture?.let { it.width.toFloat() / it.height } ?: 1f).coerceIn(.5f, 1.7f); val high = 96.dp
    Column(Modifier.width((high * shape).coerceAtLeast(84.dp)).clip(RoundedCornerShape(12.dp)).selectable(on, role = Role.RadioButton, onClick = onClick), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(Modifier.height(high).aspectRatio(shape).then(if (on) Modifier.border(2.5.dp, Color.White, RoundedCornerShape(10.dp)) else Modifier).padding(if (on) 4.dp else 0.dp).clip(RoundedCornerShape(7.dp)).background(Color.White.copy(alpha = .08f)), contentAlignment = Alignment.Center) {
            picture?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit) } ?: Spinner(size = 18.dp, color = Color.White)
        }
        Text(name, style = ScaiType.label, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Medium, color = if (on) Color.White else LocalScaiPalette.current.ink2, maxLines = 2, minLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
    }
}

/** A word that is on or off, smaller than a chip. */
@Composable
internal fun Toggle(text: String, on: Boolean, onClick: () -> Unit) = Text(
    text, style = ScaiType.label, fontWeight = FontWeight.SemiBold, color = if (on) Color(0xFF12151C) else Color.White, maxLines = 1,
    modifier = Modifier.clip(CircleShape).selectable(on, role = Role.RadioButton, onClick = onClick).background(if (on) Color(0xF2FFFFFF) else Color(0x24FFFFFF)).padding(horizontal = 11.dp, vertical = 7.dp),
)

@Composable
internal fun Size(label: String, value: Float, enabled: Boolean = true, onChange: (Float) -> Unit) = SliderRow(label, value * 100, 0f..100f, "${(value * 100).toInt()}", { onChange(it / 100) }, enabled = enabled)

// ------------------------------------------------------------------------------------------------ background, shadow, margins

private val COLORS = listOf(0xFFFFFFFF, 0xFFF6F2EA, 0xFFE9E2D6, 0xFFD8CFC0, 0xFFC9D6DF, 0xFFA9C5DB, 0xFFB7D3C2, 0xFFF2D0C9, 0xFFF4D58D, 0xFFE76F51, 0xFF9B2335, 0xFF1A3E9C, 0xFF264653, 0xFF2F4A34, 0xFF3A3F47, 0xFF0B0B0D).map { it.toInt() }

@Composable
private fun GroundTab(vm: AppViewModel, style: FrameStyle, photo: FramePhoto?, template: FrameTemplate) {
    val frames = vm.graph.frames
    val now = style.ground ?: template.ground
    val own by produceState(emptyList<Int>(), photo) { value = photo?.let { p -> withContext(Dispatchers.Default) { p.palette.map { it.color } } }.orEmpty() }
    @Composable fun colors(title: String, list: List<Int>) {
        if (list.isEmpty()) return
        RowTitle(title, null)
        LazyRow(Modifier.fillMaxWidth(), contentPadding = PaddingValues(horizontal = EDGE), horizontalArrangement = Arrangement.spacedBy(11.dp)) {
            items(list.distinct()) { c ->
                val on = now == Ground.COLOR && style.color == c; val name = t("Colour %s", "#%06X".format(c and 0xFFFFFF))
                Box(Modifier.size(44.dp).then(if (on) Modifier.border(2.5.dp, Color.White, CircleShape) else Modifier).padding(if (on) 5.dp else 2.dp).clip(CircleShape).background(Color(c)).border(1.dp, Color.White.copy(alpha = .28f), CircleShape)
                    .selectable(on, role = Role.RadioButton) { frames.edit { it.copy(ground = Ground.COLOR, color = c) } }.semantics { contentDescription = name })
            }
        }
    }
    colors(t("Colours of the photo"), own); colors(t("More colours"), COLORS)
}

@Composable
private fun ColumnScope.ShadowTab(vm: AppViewModel, style: FrameStyle, template: FrameTemplate) {
    val frames = vm.graph.frames
    if (Control.SHADOW in template.uses) Size(t("Drop shadow"), style.shadow ?: template.shade) { v -> frames.edit { it.copy(shadow = v) } }
    if (Control.CORNER in template.uses) Size(t("Round corners"), style.corner ?: template.round) { v -> frames.edit { it.copy(corner = v) } }
    if (style.shadow != null || style.corner != null) GlassChip(t("As designed"), false, { frames.edit { it.copy(shadow = null, corner = null) } }, Modifier.align(Alignment.CenterHorizontally).padding(top = 8.dp), icon = Glyph.Restore)
}

@Composable
private fun ColumnScope.MarginsTab(vm: AppViewModel, style: FrameStyle, template: FrameTemplate) {
    val frames = vm.graph.frames
    if (Control.MARGIN in template.uses) Size(t("Margins"), style.margin) { v -> frames.edit { it.copy(margin = v) } }
    if (Control.TEXT_SIZE in template.uses) Size(t("Text size"), style.textSize) { v -> frames.edit { it.copy(textSize = v) } }
    if (Control.MARGIN !in template.uses && Control.TEXT_SIZE !in template.uses) Text(t("In this frame only the shape of the picture can be changed."), style = ScaiType.caption, color = ScaiColors.TextTertiary)
    if (style.margin != .5f || style.textSize != .5f || style.ratio != Ratio.ORIGINAL) GlassChip(t("As designed"), false, { frames.edit { it.copy(margin = .5f, textSize = .5f, ratio = Ratio.ORIGINAL) } }, Modifier.align(Alignment.CenterHorizontally).padding(top = 8.dp), icon = Glyph.Restore)
}

// ------------------------------------------------------------------------------------------------ saved styles

@Composable
private fun RecipesTab(vm: AppViewModel, photo: FramePhoto?) {
    val frames = vm.graph.frames
    val memory by frames.memory.collectAsState(); val looks = gearLooks(frames.pictures, photo?.info?.body, photo?.info?.glass)
    var removing by remember { mutableStateOf<app.scai.domain.FrameRecipe?>(null) }
    if (memory.recipes.isEmpty()) Text(t("A style keeps the frame with everything you set in it. It fits every photo."), style = ScaiType.caption, color = ScaiColors.TextSecondary, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(horizontal = 32.dp))
    else Tiles {
        items(memory.recipes, key = { it.id }) { r ->
            val small by produceState<Bitmap?>(null, photo, r.style, looks) { photo?.let { value = frames.thumbnail(it, r.style, 420, 300) } }
            Box {
                Sample(r.name, small, false) { frames.applyRecipe(r) }
                GlassIconButton(Glyph.Trash, t("Delete the style %s", r.name), { removing = r }, Modifier.align(Alignment.TopEnd).padding(4.dp), size = 28.dp, onPicture = true)
            }
        }
    }
    removing?.let { r -> ConfirmDialog(Glyph.Trash, t("Delete the style %s?", r.name), t("Photos that you saved with it stay as they are."), t("Delete"), onConfirm = { removing = null; frames.deleteRecipe(r.id) }, onDismiss = { removing = null }) }
}

// ------------------------------------------------------------------------------------------------ saving

@Composable
private fun SavingDialog(vm: AppViewModel) {
    val frames = vm.graph.frames; val context = LocalContext.current
    when (val s = frames.saving.collectAsState().value) {
        FrameSaving.Idle -> {}
        is FrameSaving.Working -> if (s.part != null) MovieWorkingDialog(vm, s) else GlassDialog({}, maxWidth = 380.dp) {
            DialogTitle(if (s.all == 1) t("Saving the photo…") else t("Saving photo %1\$d of %2\$d…", s.done + 1, s.all))
            if (s.all == 1) Spinner(size = 28.dp) else LiquidProgress(s.done.toFloat() / s.all)
            if (s.all > 1) GlassButton(t("Stop"), frames::stopSaving, Modifier.fillMaxWidth(), kind = ButtonKind.Plain)
        }
        is FrameSaving.Done -> GlassDialog(frames::savingSeen, maxWidth = 400.dp) {
            val good = s.saved.isNotEmpty()
            GlassIcon(if (good) Glyph.Check else Glyph.Alert, tone = if (good) Tone.Green else Tone.Orange, size = 52.dp)
            DialogTitle(when { !good -> t("Nothing was saved"); s.movies == 0 -> if (s.saved.size == 1) t("Photo saved") else t("%d photos saved", s.saved.size); s.movies < s.saved.size -> t("%d files saved", s.saved.size); s.movies == 1 -> t("Video saved"); else -> t("%d videos saved", s.movies) })
            s.movie?.let { MovieFacts(it) }; MovieLess(s.films)
            if (good) Text(if (s.movies == 0) t("New files in %s. Your photos stay as they were.", t(s.place)) else t("New files in %s. The originals stay as they were.", t(s.place)), style = ScaiType.body, color = ScaiColors.TextSecondary)
            if (s.smaller) Text(t("This phone has too little memory for the full size, so the picture is a little smaller."), style = ScaiType.caption, color = ScaiColors.Warn)
            s.failed.take(4).forEach { Text(it.substringBefore(": ") + ": " + t(it.substringAfter(": ")), style = ScaiType.caption, color = ScaiColors.Warn) }
            if (s.failed.size > 4) Text(t("and %d more", s.failed.size - 4), style = ScaiType.caption, color = ScaiColors.Warn)
            Column(Modifier.padding(top = 2.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (good) GlassButton(t("Share"), { if (!shareFiles(context, s.saved, if (s.movies == 0) "image/jpeg" else if (s.movies == s.saved.size) "video/mp4" else "*/*")) vm.toast("Too many files to share at once. Choose fewer.", app.scai.ui.ToastKind.PROBLEM) }, Modifier.fillMaxWidth(), icon = Glyph.Share, kind = ButtonKind.Primary)
                GlassButton(t("Keep editing"), frames::savingSeen, Modifier.fillMaxWidth())
                GlassButton(t("Done"), { frames.savingSeen(); frames.close() }, Modifier.fillMaxWidth(), kind = ButtonKind.Plain)
            }
        }
    }
}

private fun shareFiles(context: Context, uris: List<Uri>, type: String): Boolean {
    val intent = if (uris.size == 1) Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, uris[0]) else Intent(Intent.ACTION_SEND_MULTIPLE).putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris))
    intent.type = type
    intent.clipData = ClipData.newRawUri("", uris[0]).apply { uris.drop(1).forEach { addItem(ClipData.Item(it)) } }
    intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    return runCatching { context.startActivity(Intent.createChooser(intent, null)) }.isSuccess
}

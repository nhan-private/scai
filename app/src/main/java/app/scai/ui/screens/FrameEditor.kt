package app.scai.ui.screens

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import androidx.compose.ui.platform.LocalView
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
import app.scai.core.frames.Category
import app.scai.core.frames.Control
import app.scai.core.frames.Device
import app.scai.core.frames.FramePhoto
import app.scai.core.frames.FrameStyle
import app.scai.core.frames.FrameTemplate
import app.scai.core.frames.FrameTemplates
import app.scai.core.frames.Gear
import app.scai.core.frames.GearDatabase
import app.scai.core.frames.GearPicture
import app.scai.core.frames.GearPictures
import app.scai.core.frames.Ground
import app.scai.core.frames.Mark
import app.scai.core.frames.Ratio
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
import app.scai.ui.components.NameDialog
import app.scai.ui.components.SliderRow
import app.scai.ui.components.Spinner
import app.scai.ui.components.fadeEnds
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
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class EditorTab(val label: String) {
    FRAME("Frame"), LOGO("Logo"), DETAILS("Settings shown"), GROUND("Background"), SHADOW("Drop shadow"), MARGINS("Margins"), RECIPES("Styles");

    fun fits(f: FrameTemplate): Boolean = when (this) {
        FRAME, MARGINS, RECIPES, DETAILS -> true
        LOGO -> Control.MARK in f.uses || Control.DEVICE in f.uses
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

private class Opened(val photo: FramePhoto?, val of: DraftPhoto)

/** Air at both sides of a row; the row itself runs from edge to edge. */
private val EDGE = 16.dp

/**
 * The page has one order from bottom to top: the subject, its choices, the pictures to choose from, the photos and the frame. The photo
 * itself, strongly blurred, lies behind everything.
 */
@Composable
internal fun EditorPage(vm: AppViewModel, draft: FrameDraft) {
    val frames = vm.graph.frames
    val opened by produceState<Opened?>(null, draft.photo) {
        // The photo before stays on the screen until the next one is ready.
        value = try { Opened(frames.photo(draft.photo), draft.photo) } catch (e: CancellationException) { throw e } catch (_: Exception) { Opened(null, draft.photo) }
    }
    val photo = opened?.photo
    val template = FrameTemplates[draft.style.template]
    var tab by rememberSaveable { mutableStateOf(EditorTab.FRAME) }
    val tabs = EditorTab.entries.filter { it.fits(template) }
    if (tab !in tabs) tab = EditorTab.FRAME
    // Sony's pictures of this camera and this lens come by themselves.
    val settings by vm.settings.collectAsState()
    LaunchedEffect(photo?.info?.body, photo?.info?.glass, settings.gearPictures) { photo?.info?.body?.let { frames.fetch(it, back = true) }; photo?.info?.glass?.let { frames.fetch(it) } }

    BoxWithConstraints(Modifier.fillMaxSize().background(Color(0xFF14171E))) {
        photo?.let { p ->
            val ground by produceState<Bitmap?>(null, p.key) { value = withContext(Dispatchers.Default) { p.ground } }
            ground?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
        }
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0x590B0D12), Color(0x4D0B0D12), Color(0xB80B0D12)))))
        val panel: @Composable (Modifier) -> Unit = { m -> Panel(vm, draft, photo, template, tabs, tab, { tab = it }, m) }
        val high = maxHeight
        if (maxWidth > maxHeight && maxWidth > 560.dp) Row(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 12.dp, vertical = 10.dp), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
            Column(Modifier.weight(1f)) { TopLine(vm, draft); Preview(vm, draft, opened, Modifier.weight(1f).fillMaxWidth().padding(top = 10.dp)) }
            panel(Modifier.width(380.dp).fillMaxHeight().clip(RoundedCornerShape(26.dp)).background(PANEL))
        } else Column(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))) {
            TopLine(vm, draft, Modifier.padding(horizontal = 14.dp, vertical = 8.dp))
            Preview(vm, draft, opened, Modifier.weight(1f).fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 6.dp, bottom = 16.dp))
            // The panel reaches the lower edge of the screen, behind Android's own bar.
            panel(Modifier.fillMaxWidth().height((high * .47f).coerceIn(300.dp, 410.dp)).clip(RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp)).background(PANEL).windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Bottom)))
        }
        Box(Modifier.align(Alignment.TopCenter).safeDrawingPadding().padding(top = 6.dp, start = 16.dp, end = 16.dp)) { ToastHost(vm) }
    }
    SavingDialog(vm)
}

private val PANEL = Color(0x8A0E1118)

@Composable
private fun TopLine(vm: AppViewModel, draft: FrameDraft, modifier: Modifier = Modifier) {
    var ask by remember { mutableStateOf(false) }
    val frames = vm.graph.frames
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        GlassIconButton(Glyph.ChevronLeft, t("Back"), frames::close, size = 44.dp, onPicture = true)
        Text(t("Photo frame"), style = ScaiType.title, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).semantics { heading() })
        GlassButton(t("Save"), { if (draft.photos.size > 1) ask = true else frames.save(false) }, icon = Glyph.Download, kind = ButtonKind.Primary)
    }
    if (ask) GlassDialog({ ask = false }, maxWidth = 400.dp) {
        DialogTitle(t("Which photos?"))
        Text(t("Every photo gets this frame with its own details. Your photos stay as they are; SCAI saves new files."), style = ScaiType.body, color = ScaiColors.TextSecondary)
        GlassButton(t("Save all %d photos", draft.photos.size), { ask = false; frames.save(true) }, Modifier.fillMaxWidth(), icon = Glyph.SelectAll, kind = ButtonKind.Primary)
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
        if (opened != null && opened.photo == null) EmptyState(Glyph.Warning, t("SCAI cannot open this photo."), t("The file may be damaged or in a format that this phone does not know."), tone = Tone.Orange)
        else shown?.let { Image(it.asImageBitmap(), name, Modifier.fillMaxSize(), contentScale = ContentScale.Fit) } ?: Spinner(size = 28.dp, color = Color.White)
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
    var naming by remember { mutableStateOf(false) }
    Column(modifier) {
        PhotoStrip(vm, draft)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(vertical = 9.dp), verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically)) {
            when (tab) {
                EditorTab.FRAME -> FrameTab(vm, draft, photo, group)
                EditorTab.LOGO -> LogoTab(vm, draft, photo, template, part)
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
            EditorTab.LOGO -> Choices(middle = true) { LogoPart.entries.forEach { p -> GlassChip(t(p.label), part == p, { part = p }) } }
            EditorTab.GROUND -> Choices { Ground.entries.forEach { g -> GlassChip(t(g.label), (style.ground ?: template.ground) == g, { frames.edit { it.copy(ground = g) } }) } }
            EditorTab.MARGINS -> Choices { Ratio.entries.forEach { r -> GlassChip(t(r.label), style.ratio == r, { frames.edit { it.copy(ratio = r) } }) } }
            EditorTab.RECIPES -> Choices(middle = true) { GlassChip(t("Save this style"), false, { naming = true }, icon = Glyph.Plus) }
            EditorTab.SHADOW, EditorTab.DETAILS -> {}
        }
        TabRow(tabs, tab, onTab)
    }
    if (naming) NameDialog(t("Save this style"), "", t("Name of the style"), 40, onDone = { naming = false; frames.saveRecipe(it) }, onDismiss = { naming = false })
}

@Composable
private fun Choices(middle: Boolean = false, content: @Composable RowScope.() -> Unit) {
    val scroll = rememberScrollState()
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Row((if (middle) Modifier else Modifier.fillMaxWidth()).horizontalScroll(scroll).padding(horizontal = EDGE, vertical = 2.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), content = content)
    }
}

/** The subjects as plain words; a short line stands under the open one. */
@Composable
private fun TabRow(tabs: List<EditorTab>, now: EditorTab, onTab: (EditorTab) -> Unit) {
    val scroll = rememberScrollState(); val p = LocalScaiPalette.current
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        Row(Modifier.horizontalScroll(scroll).padding(horizontal = 8.dp)) {
            tabs.forEach { tab ->
                val on = tab == now; val line by animateFloatAsState(if (on) 1f else 0f, label = "tab")
                Column(Modifier.clip(RoundedCornerShape(12.dp)).selectable(on, role = Role.Tab) { onTab(tab) }.heightIn(min = 50.dp).padding(horizontal = 9.dp, vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                    Text(t(tab.label), style = ScaiType.headline, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Medium, color = if (on) Color.White else p.ink2, maxLines = 1)
                    Box(Modifier.padding(top = 6.dp).size(24.dp, 3.dp).graphicsLayer { scaleX = line; alpha = line }.clip(CircleShape).background(Color.White))
                }
            }
        }
    }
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
private fun TileWord(text: String) = Text(text, style = ScaiType.label, fontSize = 10.sp, lineHeight = 12.sp, fontWeight = FontWeight.SemiBold, color = Color(0xFF3A3F4B), textAlign = TextAlign.Center, maxLines = 3, overflow = TextOverflow.Ellipsis)

@Composable
private fun Tiles(state: LazyListState = rememberLazyListState(), content: LazyListScope.() -> Unit) = LazyRow(Modifier.fillMaxWidth(), state, contentPadding = PaddingValues(horizontal = EDGE), horizontalArrangement = Arrangement.spacedBy(9.dp), content = content)

/** What a row is about, and what is chosen in it. */
@Composable
private fun RowTitle(text: String, chosen: String?, end: @Composable RowScope.() -> Unit = {}) = Row(Modifier.fillMaxWidth().padding(horizontal = EDGE), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
    Text(text, style = ScaiType.caption, color = ScaiColors.TextSecondary, maxLines = 1)
    Text(chosen.orEmpty(), style = ScaiType.caption, fontWeight = FontWeight.SemiBold, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
    end()
}

@Composable
private fun PhotoStrip(vm: AppViewModel, draft: FrameDraft) {
    val frames = vm.graph.frames
    val add = rememberPhotoPicker { frames.addPhotos(it) }
    val state = rememberLazyListState()
    LaunchedEffect(draft.current) { state.animateScrollToItem(draft.current) }
    Row(Modifier.fillMaxWidth().padding(start = 10.dp, end = 10.dp, top = 10.dp).clip(RoundedCornerShape(18.dp)).background(Color(0x73090B10)).padding(7.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        LazyRow(Modifier.weight(1f), state, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            itemsIndexed(draft.photos, key = { _, p -> p.uri }) { i, p ->
                val small by produceState<Bitmap?>(null, p.uri) {
                    value = vm.thumbnail(Uri.parse(p.uri), null)
                        // Android keeps no small picture of it: take the opened photo.
                        ?: try { frames.photo(p).small } catch (e: CancellationException) { throw e } catch (_: Exception) { null }
                }
                val on = i == draft.current
                Box(Modifier.size(52.dp)) {
                    Box(Modifier.fillMaxSize().clip(RoundedCornerShape(11.dp)).background(Color.White.copy(alpha = .12f)).then(if (on) Modifier.border(2.dp, Color.White, RoundedCornerShape(11.dp)) else Modifier)
                        .selectable(on, role = Role.Tab) { frames.show(i) }.semantics { contentDescription = p.name }) {
                        small?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
                    }
                    if (draft.photos.size > 1 && on) GlassIconButton(Glyph.Close, t("Take %s out", p.name), { frames.removePhoto(i) }, Modifier.align(Alignment.TopEnd), size = 24.dp, onPicture = true)
                }
            }
        }
        val name = t("Add photos")
        if (draft.photos.size < FramesController.MOST_PHOTOS) Box(Modifier.size(52.dp).clip(RoundedCornerShape(11.dp)).background(Color.White.copy(alpha = .16f)).clickable(role = Role.Button, onClick = add).semantics { contentDescription = name }, contentAlignment = Alignment.Center) { ScaiIcon(Glyph.Plus, null, Modifier.size(22.dp), tint = Color.White) }
    }
}

// ------------------------------------------------------------------------------------------------ frame

/** This photo in the frames of a group, small. */
@Composable
private fun FrameTab(vm: AppViewModel, draft: FrameDraft, photo: FramePhoto?, group: String) {
    val frames = vm.graph.frames
    val memory by frames.memory.collectAsState(); val version by frames.pictures.version.collectAsState()
    val list = remember(group, memory.favorites) { FrameTemplates.all.filter { if (group == "") it.id in memory.favorites else it.category.name == group } }
    val state = rememberLazyListState()
    LaunchedEffect(group) { state.scrollToItem(list.indexOfFirst { it.id == draft.style.template }.coerceAtLeast(0)) }
    Tiles(state) {
        items(list, key = { it.id }) { f ->
            val small by produceState<Bitmap?>(null, photo, f.id, version) { photo?.let { value = frames.thumbnail(it, f.style(), 420, 300) } }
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

// ------------------------------------------------------------------------------------------------ logo, camera and lens

@Composable
private fun LogoTab(vm: AppViewModel, draft: FrameDraft, photo: FramePhoto?, template: FrameTemplate, part: LogoPart) {
    val frames = vm.graph.frames; val style = draft.style
    val gear = Control.DEVICE in template.uses; val mark = Control.MARK in template.uses
    when (part) {
        LogoPart.SUGGESTED -> {
            if (gear && photo != null) {
                val device = style.device ?: designedDevice(template); val lens = device == Device.LENS
                val info = photo.info
                RowTitle(t(if (lens) "Lens" else "Camera"), if (device == Device.NONE) t("No picture") else (if (lens) info.lensName else info.cameraName)) {
                    listOf(Device.BODY, Device.LENS, Device.BOTH).forEach { d -> Toggle(t(if (d == Device.BOTH) "Both" else d.label), device == d) { frames.edit { it.copy(device = d) } } }
                }
                Trouble(vm, photo)
                val none = device == Device.NONE; val hide = { frames.edit { it.copy(device = Device.NONE) } }; val show = { d: Device -> if (none) frames.edit { it.copy(device = d) } }
                if (!lens) GearRow(vm, photo, info.body, GearDatabase.bodies, none, hide) { b -> show(Device.BODY); frames.details(info.copy(make = "SONY", model = b.code)) }
                if (lens || device == Device.BOTH) GearRow(vm, photo, info.glass, GearDatabase.lenses, none, hide) { l -> show(Device.LENS); frames.details(info.copy(lens = l.label)) }
            }
            if (mark) MarkRow(vm, style, photo)
        }
        LogoPart.MINE -> OwnPictures(vm, style, gear, mark)
        LogoPart.SIZE -> Column(Modifier.padding(horizontal = EDGE)) {
            if (gear) Size(t("Camera and lens"), style.deviceSize) { v -> frames.edit { it.copy(deviceSize = v) } }
            if (mark) Size(t("Logo"), style.markSize) { v -> frames.edit { it.copy(markSize = v) } }
        }
    }
}

private fun designedDevice(f: FrameTemplate) = when (f.id) { "gear_lens", "gear_master", "gear_zeiss" -> Device.LENS; "gear_pair" -> Device.BOTH; else -> Device.BODY }

/** A word that is on or off, smaller than a chip. */
@Composable
private fun Toggle(text: String, on: Boolean, onClick: () -> Unit) = Text(
    text, style = ScaiType.label, fontWeight = FontWeight.SemiBold, color = if (on) Color(0xFF12151C) else Color.White, maxLines = 1,
    modifier = Modifier.clip(CircleShape).selectable(on, role = Role.RadioButton, onClick = onClick).background(if (on) Color(0xF2FFFFFF) else Color(0x24FFFFFF)).padding(horizontal = 11.dp, vertical = 7.dp),
)

@Composable
internal fun Size(label: String, value: Float, enabled: Boolean = true, onChange: (Float) -> Unit) = SliderRow(label, value * 100, 0f..100f, "${(value * 100).toInt()}", { onChange(it / 100) }, enabled = enabled)

/** Why there is no picture of this photo's camera or lens. */
@Composable
private fun Trouble(vm: AppViewModel, photo: FramePhoto) {
    val settings by vm.settings.collectAsState(); val states by vm.graph.frames.pictures.states.collectAsState()
    val gear = listOfNotNull(photo.info.body, photo.info.glass)
    val failed = gear.firstNotNullOfOrNull { g -> (states[g.code] as? GearPicture.Failed)?.let { g to it.reason } }
    if (settings.gearPictures && failed == null) return
    Row(Modifier.padding(horizontal = EDGE), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(if (failed != null && settings.gearPictures) failed.first.label + ": " + t(failed.second) else t("Loading Sony's pictures is turned off."), style = ScaiType.caption, color = ScaiColors.Warn, modifier = Modifier.weight(1f))
        if (settings.gearPictures) GlassChip(t("Try again"), false, { gear.forEach { vm.graph.frames.fetch(it, again = true) } }, icon = Glyph.Refresh)
        else GlassChip(t("Turn on"), false, { vm.graph.settings.setGearPictures(true) })
    }
}

/**
 * All cameras or lenses that SCAI knows, in the groups of the maker. The row opens at the one of this photo, with one neighbour before it;
 * the words above lead to the other groups. Pictures come while the row moves past them.
 */
@Composable
private fun <T : Gear> GearRow(vm: AppViewModel, photo: FramePhoto, now: T?, all: List<T>, none: Boolean, onNone: () -> Unit, onPick: (T) -> Unit) {
    val frames = vm.graph.frames
    val settings by vm.settings.collectAsState(); val states by frames.pictures.states.collectAsState(); val version by frames.pictures.version.collectAsState()
    key(photo.key, all) { Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        val state = rememberLazyListState((all.indexOfFirst { it.code == now?.code } - 1).coerceAtLeast(0))
        GearGroups(all, state)
        Row(Modifier.padding(start = EDGE), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
            ChoiceTile(t("No picture"), none, onNone, ground = Color.White.copy(alpha = .14f)) { ScaiIcon(Glyph.None, null, Modifier.size(24.dp), tint = Color.White) }
            LazyRow(Modifier.weight(1f).clip(RoundedCornerShape(topStart = 12.dp, bottomStart = 12.dp)), state, contentPadding = PaddingValues(end = EDGE), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
                items(all, key = { it.code }) { g ->
                    LaunchedEffect(g.code, settings.gearPictures) { frames.fetch(g) }
                    val picture by produceState<Bitmap?>(null, g.code, version) { value = withContext(Dispatchers.Default) { frames.renderer.gearPicture(g, 168) } }
                    ChoiceTile(g.label, !none && g.code == now?.code, { onPick(g) }) {
                        picture?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit) } ?: if (states[g.code] == GearPicture.Loading) Spinner(size = 18.dp, color = Color(0xFF5A6070)) else TileWord(g.label)
                    }
                }
            }
        }
    } }
    if (now != null && !none) LooksRow(vm, now, states[now.code] ?: frames.pictures.state(now), version)
}

/** The groups of a long row as words: the one on the screen is lit, a tap goes there. */
@Composable
private fun GearGroups(all: List<Gear>, state: LazyListState) {
    val groups = remember(all) { all.map { it.group }.distinct() }
    val seen by remember(all) { derivedStateOf { state.layoutInfo.visibleItemsInfo.let { v -> v.firstOrNull { it.offset + it.size / 2 >= 0 } ?: v.firstOrNull() }?.let { all.getOrNull(it.index)?.group } } }
    val scope = rememberCoroutineScope(); val scroll = rememberScrollState()
    Row(Modifier.fillMaxWidth().fadeEnds(scroll).horizontalScroll(scroll).padding(horizontal = EDGE - 9.dp)) {
        groups.forEach { g ->
            val on = g == seen
            Text(
                t(g.label), style = ScaiType.caption, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Medium, color = if (on) Color.White else ScaiColors.TextTertiary, maxLines = 1,
                modifier = Modifier.clip(RoundedCornerShape(10.dp)).selectable(on, role = Role.Tab) { scope.launch { state.scrollToItem(all.indexOfFirst { it.group == g }) } }.padding(horizontal = 9.dp, vertical = 5.dp),
            )
        }
    }
}

/** The colours that Sony shows a camera in, and the person's own pictures in its place. */
@Composable
private fun LooksRow(vm: AppViewModel, g: Gear, state: GearPicture, version: Int) {
    val pictures = vm.graph.frames.pictures
    val own by pictures.own.collectAsState()
    val parts = (state as? GearPicture.Ready)?.parts ?: 0
    if (state == GearPicture.None) Text(t("Sony shows no picture of %s that SCAI can use.", g.label), style = ScaiType.caption, color = ScaiColors.TextTertiary, modifier = Modifier.padding(horizontal = EDGE))
    if (parts < 2 && own.isEmpty()) return
    val choice = remember(g.code, version) { pictures.choice(g) }
    Tiles {
        items(parts, key = { "part$it" }) { i ->
            val b by produceState<Bitmap?>(null, g.code, i, version) { value = withContext(Dispatchers.IO) { pictures.part(g, i) } }
            ChoiceTile(t("Colour %d", i + 1), choice == "$i", { pictures.choose(g, "$i") }, side = 48.dp) { b?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit) } }
        }
        items(own, key = { it }) { name ->
            val b by produceState<Bitmap?>(null, name) { value = withContext(Dispatchers.IO) { pictures.own(name) } }
            ChoiceTile(t("Your picture"), choice == GearPictures.OWN + name, { pictures.choose(g, GearPictures.OWN + name) }, side = 48.dp) { b?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit) } }
        }
    }
}

@Composable
private fun MarkRow(vm: AppViewModel, style: FrameStyle, photo: FramePhoto?) {
    val frames = vm.graph.frames
    Tiles {
        items(listOf(Mark.NONE, Mark.AUTO, Mark.SONY, Mark.ALPHA, Mark.G_MASTER, Mark.G, Mark.ZEISS, Mark.CINEMA_LINE, Mark.CINE_ALTA) + listOfNotNull(if (style.ownMark != null) Mark.OWN else null), key = { it.name }) { m ->
            val b by produceState<Bitmap?>(null, m, photo?.key, style.ownMark) {
                value = when (m) { Mark.NONE, Mark.AUTO -> null; Mark.OWN -> withContext(Dispatchers.IO) { frames.pictures.own(style.ownMark) }; else -> photo?.let { p -> withContext(Dispatchers.Default) { frames.renderer.markPicture(p, m, 170) } } }
            }
            ChoiceTile(t(m.label), style.mark == m, { frames.edit { it.copy(mark = m) } }, ground = if (m == Mark.NONE) Color.White.copy(alpha = .14f) else Color(0xFFDFE1E6)) {
                when (m) { Mark.NONE -> ScaiIcon(Glyph.None, null, Modifier.size(24.dp), tint = Color.White); Mark.AUTO -> TileWord(t(m.label)); else -> b?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize().padding(1.dp), contentScale = ContentScale.Fit) } }
            }
        }
    }
}

/** The person's own logo, camera or lens. */
@Composable
private fun OwnPictures(vm: AppViewModel, style: FrameStyle, gear: Boolean, mark: Boolean) {
    val frames = vm.graph.frames
    val own by frames.pictures.own.collectAsState()
    // What a tapped picture becomes in this frame.
    var asLogo by rememberSaveable { mutableStateOf(!gear) }
    if (!gear) asLogo = true else if (!mark) asLogo = false
    var removing by remember { mutableStateOf<String?>(null) }
    fun use(name: String) = frames.edit { if (asLogo) it.copy(mark = Mark.OWN, ownMark = name) else it.copy(device = Device.OWN, ownDevice = name) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> if (uri != null) frames.addPicture(uri, cut = true) { use(it) } }
    if (gear && mark) RowTitle(t("Use as"), null) { Toggle(t("Camera or lens"), !asLogo) { asLogo = false }; Toggle(t("Logo"), asLogo) { asLogo = true } }
    Tiles {
        item(key = "add") { ChoiceTile(t("Add"), false, { pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }, ground = Color.White.copy(alpha = .14f)) { ScaiIcon(Glyph.Plus, null, Modifier.size(24.dp), tint = Color.White) } }
        items(own, key = { it }) { name ->
            val b by produceState<Bitmap?>(null, name) { value = withContext(Dispatchers.IO) { frames.pictures.own(name) } }
            val on = if (asLogo) style.mark == Mark.OWN && style.ownMark == name else style.device == Device.OWN && style.ownDevice == name
            Box {
                ChoiceTile(t("Your picture"), on, { use(name) }) { b?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit) } }
                GlassIconButton(Glyph.Trash, t("Delete this picture"), { removing = name }, Modifier.align(Alignment.TopEnd), size = 26.dp, onPicture = true)
            }
        }
    }
    Text(t("Pick a picture of your camera, your lens or your logo. SCAI removes a white background."), style = ScaiType.caption, color = ScaiColors.TextTertiary, modifier = Modifier.padding(horizontal = EDGE))
    removing?.let { name ->
        ConfirmDialog(Glyph.Trash, t("Delete this picture from SCAI?"), t("Frames and styles that use it go back to the design. The original on this phone stays."), t("Delete"), onConfirm = { removing = null; frames.removePicture(name) }, onDismiss = { removing = null })
    }
}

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
    if (Control.SHADOW in template.uses) Size(t("Drop shadow"), style.shadow) { v -> frames.edit { it.copy(shadow = v) } }
    if (Control.CORNER in template.uses) Size(t("Round corners"), style.corner ?: 0f) { v -> frames.edit { it.copy(corner = v) } }
    if (style.shadow != .5f || style.corner != null) GlassChip(t("As designed"), false, { frames.edit { it.copy(shadow = .5f, corner = null) } }, Modifier.align(Alignment.CenterHorizontally).padding(top = 8.dp), icon = Glyph.Restore)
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
    val memory by frames.memory.collectAsState(); val version by frames.pictures.version.collectAsState()
    var removing by remember { mutableStateOf<app.scai.domain.FrameRecipe?>(null) }
    if (memory.recipes.isEmpty()) Text(t("A style keeps the frame with everything you set in it. It fits every photo."), style = ScaiType.caption, color = ScaiColors.TextSecondary, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(horizontal = 32.dp))
    else Tiles {
        items(memory.recipes, key = { it.id }) { r ->
            val small by produceState<Bitmap?>(null, photo, r.style, version) { photo?.let { value = frames.thumbnail(it, r.style, 420, 300) } }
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
        is FrameSaving.Working -> GlassDialog({}, maxWidth = 380.dp) {
            DialogTitle(if (s.all == 1) t("Saving the photo…") else t("Saving photo %1\$d of %2\$d…", s.done + 1, s.all))
            if (s.all == 1) Spinner(size = 28.dp) else LiquidProgress(s.done.toFloat() / s.all)
            if (s.all > 1) GlassButton(t("Stop"), frames::stopSaving, Modifier.fillMaxWidth(), kind = ButtonKind.Plain)
        }
        is FrameSaving.Done -> GlassDialog(frames::savingSeen, maxWidth = 400.dp) {
            val good = s.saved.isNotEmpty()
            GlassIcon(if (good) Glyph.Check else Glyph.Alert, tone = if (good) Tone.Green else Tone.Orange, size = 52.dp)
            DialogTitle(when { !good -> t("Nothing was saved"); s.saved.size == 1 -> t("Photo saved"); else -> t("%d photos saved", s.saved.size) })
            if (good) Text(t("New files in %s. Your photos stay as they were.", t(s.place)), style = ScaiType.body, color = ScaiColors.TextSecondary)
            if (s.smaller) Text(t("This phone has too little memory for the full size, so the picture is a little smaller."), style = ScaiType.caption, color = ScaiColors.Warn)
            s.failed.take(4).forEach { Text(it.substringBefore(": ") + ": " + t(it.substringAfter(": ")), style = ScaiType.caption, color = ScaiColors.Warn) }
            if (s.failed.size > 4) Text(t("and %d more", s.failed.size - 4), style = ScaiType.caption, color = ScaiColors.Warn)
            Column(Modifier.padding(top = 2.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (good) GlassButton(t("Share"), { if (!sharePictures(context, s.saved)) vm.toast("Too many files to share at once. Choose fewer.", app.scai.ui.ToastKind.PROBLEM) }, Modifier.fillMaxWidth(), icon = Glyph.Share, kind = ButtonKind.Primary)
                GlassButton(t("Keep editing"), frames::savingSeen, Modifier.fillMaxWidth())
                GlassButton(t("Done"), { frames.savingSeen(); frames.close() }, Modifier.fillMaxWidth(), kind = ButtonKind.Plain)
            }
        }
    }
}

private fun sharePictures(context: Context, uris: List<Uri>): Boolean {
    val intent = if (uris.size == 1) Intent(Intent.ACTION_SEND).putExtra(Intent.EXTRA_STREAM, uris[0]) else Intent(Intent.ACTION_SEND_MULTIPLE).putParcelableArrayListExtra(Intent.EXTRA_STREAM, ArrayList(uris))
    intent.type = "image/jpeg"
    intent.clipData = ClipData.newRawUri("", uris[0]).apply { uris.drop(1).forEach { addItem(ClipData.Item(it)) } }
    intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    return runCatching { context.startActivity(Intent.createChooser(intent, null)) }.isSuccess
}

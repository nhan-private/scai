package app.scai.ui.screens

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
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
import app.scai.core.frames.GearSource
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
import app.scai.ui.components.PressableBox
import app.scai.ui.components.SliderRow
import app.scai.ui.components.Spinner
import app.scai.ui.components.fadeEnds
import app.scai.ui.glass.GlassKind
import app.scai.ui.glass.GlassSurface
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

private enum class EditorTab(val label: String, val icon: Glyph) {
    FRAME("Frame", Glyph.Frame), LOGO("Logo", Glyph.Camera), DETAILS("Shooting details", Glyph.List), GROUND("Background", Glyph.Layers), SHADOW("Drop shadow", Glyph.Sun), MARGINS("Margins", Glyph.Aspect), RECIPES("Styles", Glyph.StarFill);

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
    // Product pictures come by themselves once the person has agreed to it.
    val settings by vm.settings.collectAsState()
    LaunchedEffect(photo?.info?.body, photo?.info?.glass, settings.gearPictures) { if (settings.gearPictures == true) listOfNotNull(photo?.info?.body, photo?.info?.glass).forEach { frames.fetch(it) } }

    BoxWithConstraints(Modifier.fillMaxSize().background(Color(0xFF12151D))) {
        photo?.let { p ->
            val ground by produceState<Bitmap?>(null, p.key) { value = withContext(Dispatchers.Default) { p.ground } }
            ground?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop, alpha = .5f) }
        }
        val wide = maxWidth > maxHeight && maxWidth > 560.dp
        val panel: @Composable (Modifier) -> Unit = { m ->
            GlassSurface(m, radius = 28.dp, kind = GlassKind.Overlay, blur = false) {
                Column(Modifier.padding(top = 12.dp)) {
                    PhotoStrip(vm, draft)
                    Box(Modifier.weight(1f)) {
                        Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            when (tab) {
                                EditorTab.FRAME -> FrameTab(vm, draft, photo)
                                EditorTab.LOGO -> LogoTab(vm, draft, photo, template)
                                EditorTab.DETAILS -> DetailsTab(vm, draft, photo, template)
                                EditorTab.GROUND -> GroundTab(vm, draft.style, photo, template)
                                EditorTab.SHADOW -> ShadowTab(vm, draft.style, template)
                                EditorTab.MARGINS -> MarginsTab(vm, draft.style, template)
                                EditorTab.RECIPES -> RecipesTab(vm, photo)
                            }
                        }
                    }
                    TabRow(tabs, tab) { tab = it }
                }
            }
        }
        val high = maxHeight
        if (wide) Row(Modifier.fillMaxSize().safeDrawingPadding().padding(12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f)) { TopLine(vm, draft); Preview(vm, draft, opened, Modifier.weight(1f).fillMaxWidth().padding(top = 10.dp)) }
            panel(Modifier.width(380.dp).fillMaxHeight())
        } else Column(Modifier.fillMaxSize().safeDrawingPadding().padding(horizontal = 10.dp, vertical = 8.dp)) {
            TopLine(vm, draft)
            Preview(vm, draft, opened, Modifier.weight(1f).fillMaxWidth().padding(vertical = 12.dp))
            panel(Modifier.fillMaxWidth().height((high * .46f).coerceIn(280.dp, 430.dp)))
        }
        Box(Modifier.align(Alignment.TopCenter).safeDrawingPadding().padding(top = 6.dp, start = 16.dp, end = 16.dp)) { ToastHost(vm) }
    }
    SavingDialog(vm)
}

@Composable
private fun TopLine(vm: AppViewModel, draft: FrameDraft) {
    var ask by remember { mutableStateOf(false) }
    val frames = vm.graph.frames
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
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
        snapshotFlow { listOf(photo, style, v, size) }.conflate().collect {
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

@Composable
private fun TabRow(tabs: List<EditorTab>, now: EditorTab, onTab: (EditorTab) -> Unit) {
    val scroll = rememberScrollState()
    val p = LocalScaiPalette.current
    Row(Modifier.fillMaxWidth().background(Color.White.copy(alpha = .05f)).fadeEnds(scroll).horizontalScroll(scroll).padding(horizontal = 6.dp, vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        tabs.forEach { tab ->
            val on = tab == now
            Column(
                Modifier.clip(RoundedCornerShape(16.dp)).background(if (on) p.accentSoft else Color.Transparent).selectable(on, role = Role.Tab) { onTab(tab) }.padding(horizontal = 12.dp, vertical = 7.dp).widthIn(min = 40.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                ScaiIcon(tab.icon, null, Modifier.size(20.dp), tint = if (on) p.accent else p.ink2)
                Text(t(tab.label), style = ScaiType.label, color = if (on) p.accent else p.ink2, maxLines = 1)
            }
        }
    }
}

// ------------------------------------------------------------------------------------------------ pictures in rows

private val TILE = 58.dp

/** A square to choose from: a picture on light grey, as in a shop, with a name below. */
@Composable
internal fun ChoiceTile(name: String, on: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, ground: Color = Color(0xFFDDE0E5), caption: Boolean = true, content: @Composable () -> Unit) = Column(modifier.width(TILE + 6.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(4.dp)) {
    val p = LocalScaiPalette.current
    Box(
        Modifier.size(TILE).clip(RoundedCornerShape(14.dp)).background(ground).then(if (on) Modifier.border(2.5.dp, p.accent, RoundedCornerShape(14.dp)) else Modifier)
            .selectable(on, role = Role.RadioButton, onClick = onClick).semantics { contentDescription = name }.padding(5.dp), contentAlignment = Alignment.Center,
    ) { content() }
    if (caption) Text(name, style = ScaiType.label, color = if (on) p.accent else p.ink2, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
}

@Composable
private fun PhotoStrip(vm: AppViewModel, draft: FrameDraft) {
    val frames = vm.graph.frames
    val add = rememberPhotoPicker { frames.addPhotos(it) }
    val state = rememberLazyListState()
    LaunchedEffect(draft.current) { state.animateScrollToItem(draft.current) }
    Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        LazyRow(Modifier.weight(1f), state, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            itemsIndexed(draft.photos, key = { _, p -> p.uri }) { i, p ->
                val small by produceState<Bitmap?>(null, p.uri) {
                    value = vm.thumbnail(Uri.parse(p.uri), null)
                        // Android keeps no small picture of it: take the opened photo.
                        ?: try { frames.photo(p).small } catch (e: CancellationException) { throw e } catch (_: Exception) { null }
                }
                val on = i == draft.current
                Box(Modifier.size(50.dp)) {
                    Box(Modifier.fillMaxSize().clip(RoundedCornerShape(12.dp)).background(Color.White.copy(alpha = .12f)).then(if (on) Modifier.border(2.dp, Color.White, RoundedCornerShape(12.dp)) else Modifier)
                        .selectable(on, role = Role.Tab) { frames.show(i) }.semantics { contentDescription = p.name }) {
                        small?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop) }
                    }
                    if (draft.photos.size > 1 && on) GlassIconButton(Glyph.Close, t("Take %s out", p.name), { frames.removePhoto(i) }, Modifier.align(Alignment.TopEnd), size = 24.dp, onPicture = true)
                }
            }
        }
        if (draft.photos.size < FramesController.MOST_PHOTOS) GlassIconButton(Glyph.Plus, t("Add photos"), add, size = 46.dp)
    }
}

// ------------------------------------------------------------------------------------------------ frame

@Composable
private fun FrameTab(vm: AppViewModel, draft: FrameDraft, photo: FramePhoto?) {
    val frames = vm.graph.frames
    val memory by frames.memory.collectAsState(); val version by frames.pictures.version.collectAsState()
    val now = FrameTemplates[draft.style.template]
    // "" = favourites
    var group by rememberSaveable { mutableStateOf(now.category.name) }
    val chips = rememberScrollState()
    Row(Modifier.fillMaxWidth().fadeEnds(chips).horizontalScroll(chips), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        if (memory.favorites.isNotEmpty()) GlassChip(t("Favourites"), group == "", { group = "" }, icon = Glyph.Heart)
        Category.entries.forEach { c -> GlassChip(t(c.label), group == c.name, { group = c.name }) }
    }
    val list = remember(group, memory.favorites) { FrameTemplates.all.filter { if (group == "") it.id in memory.favorites else it.category.name == group } }
    val state = rememberLazyListState()
    LaunchedEffect(group) { state.scrollToItem(list.indexOfFirst { it.id == draft.style.template }.coerceAtLeast(0)) }
    LazyRow(Modifier.fillMaxWidth(), state, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        items(list, key = { it.id }) { f ->
            val on = f.id == draft.style.template
            val small by produceState<Bitmap?>(null, photo, f.id, version) { photo?.let { value = frames.thumbnail(it, f.style(), 300, 300) } }
            val p = LocalScaiPalette.current
            Column(Modifier.width(112.dp).clip(RoundedCornerShape(16.dp)).background(if (on) p.accentSoft else Color.White.copy(alpha = .06f)).selectable(on, role = Role.RadioButton) { frames.switchTo(f.id) }.padding(6.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Box(Modifier.fillMaxWidth().aspectRatio(1f), contentAlignment = Alignment.Center) { small?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit) } }
                Text(t(f.title), style = ScaiType.label, color = if (on) p.accent else p.ink, maxLines = 2, minLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
            }
        }
    }
}

// ------------------------------------------------------------------------------------------------ logo, camera and lens

private enum class LogoPart(val label: String) { SUGGESTED("Suggested"), MINE("Mine"), SIZE("Size") }

@Composable
private fun LogoTab(vm: AppViewModel, draft: FrameDraft, photo: FramePhoto?, template: FrameTemplate) {
    var part by rememberSaveable { mutableStateOf(LogoPart.SUGGESTED) }
    val frames = vm.graph.frames; val style = draft.style
    val gear = Control.DEVICE in template.uses; val mark = Control.MARK in template.uses
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally)) { LogoPart.entries.forEach { p -> GlassChip(t(p.label), part == p, { part = p }) } }
    when (part) {
        LogoPart.SUGGESTED -> {
            if (gear) {
                val device = style.device ?: designedDevice(template)
                val scroll = rememberScrollState()
                Row(Modifier.fillMaxWidth().fadeEnds(scroll).horizontalScroll(scroll), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(Device.BODY, Device.LENS, Device.BOTH, Device.NONE).forEach { d -> GlassChip(t(d.label), device == d, { frames.edit { it.copy(device = d) } }) }
                }
                if (photo != null && device != Device.NONE) {
                    PictureConsent(vm, photo)
                    if (device != Device.LENS) GearRow(vm, photo, photo.info.body, GearDatabase.bodies) { b -> frames.details(photo.info.copy(make = "SONY", model = b.code)) }
                    if (device == Device.LENS || device == Device.BOTH || template.category == Category.GEAR) GearRow(vm, photo, photo.info.glass, GearDatabase.lenses) { l -> frames.details(photo.info.copy(lens = l.label)) }
                }
            }
            if (mark) MarkRow(vm, style, photo)
        }
        LogoPart.MINE -> OwnPictures(vm, style, gear, mark)
        LogoPart.SIZE -> {
            if (gear) Size(t("Camera and lens"), style.deviceSize) { v -> frames.edit { it.copy(deviceSize = v) } }
            if (mark) Size(t("Logo"), style.markSize) { v -> frames.edit { it.copy(markSize = v) } }
        }
    }
}

private fun designedDevice(f: FrameTemplate) = if (f.id in setOf("gear_lens", "gear_master", "gear_zeiss")) Device.LENS else Device.BODY

@Composable
internal fun Size(label: String, value: Float, enabled: Boolean = true, onChange: (Float) -> Unit) = SliderRow(label, value * 100, 0f..100f, "${(value * 100).toInt()}", { onChange(it / 100) }, enabled = enabled)

/** Says where product pictures come from before the first one is fetched, and what went wrong afterwards. */
@Composable
private fun PictureConsent(vm: AppViewModel, photo: FramePhoto) {
    val settings by vm.settings.collectAsState(); val states by vm.graph.frames.pictures.states.collectAsState()
    val gear = listOfNotNull(photo.info.body, photo.info.glass)
    if (settings.gearPictures == null) Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Color.White.copy(alpha = .07f)).padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(t("SCAI can load Sony's own pictures of cameras and lenses from %s. They stay on this phone and are for private use only. Until then SCAI shows its own drawings.", GearSource.SITE), style = ScaiType.caption, color = ScaiColors.TextSecondary)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            GlassButton(t("Load pictures"), { vm.graph.settings.setGearPictures(true) }, icon = Glyph.Download)
            GlassButton(t("Keep the drawings"), { vm.graph.settings.setGearPictures(false) }, kind = ButtonKind.Plain)
        }
    } else gear.firstNotNullOfOrNull { g -> (states[g.code] as? GearPicture.Failed)?.let { g to it.reason } }?.let { (g, why) ->
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(g.label + ": " + t(why), style = ScaiType.caption, color = ScaiColors.Warn, modifier = Modifier.weight(1f))
            GlassChip(t("Try again"), false, { gear.forEach { vm.graph.frames.fetch(it, again = true) } }, icon = Glyph.Refresh)
        }
    }
}

/** All cameras or lenses that SCAI knows, the one of this photo first. Pictures come while the row moves past them. */
@Composable
private fun <T : Gear> GearRow(vm: AppViewModel, photo: FramePhoto, now: T?, all: List<T>, onPick: (T) -> Unit) {
    val frames = vm.graph.frames
    val settings by vm.settings.collectAsState(); val states by frames.pictures.states.collectAsState(); val version by frames.pictures.version.collectAsState()
    val first = remember(photo.key, all) { now }
    val list = remember(first, all) { listOfNotNull(first) + (all - listOfNotNull(first).toSet()) }
    LazyRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(list, key = { it.code }) { g ->
            if (settings.gearPictures == true) LaunchedEffect(g.code) { frames.fetch(g) }
            val picture by produceState<Bitmap?>(null, g.code, version) { value = withContext(Dispatchers.Default) { frames.renderer.gearPicture(g, 132) } }
            ChoiceTile(g.label, g.code == now?.code, { onPick(g) }) {
                picture?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit) }
                if (states[g.code] == GearPicture.Loading) Spinner(size = 20.dp)
            }
        }
    }
    if (now != null) PartsRow(vm, photo, now, states[now.code] ?: frames.pictures.state(now), version)
}

/** Sony's picture can show several colours or a lens beside the camera; the drawing and the person's own pictures can stand in as well. */
@Composable
private fun PartsRow(vm: AppViewModel, photo: FramePhoto, g: Gear, state: GearPicture, version: Int) {
    val pictures = vm.graph.frames.pictures
    val own by pictures.own.collectAsState()
    val parts = (state as? GearPicture.Ready)?.parts ?: 0
    if (state == GearPicture.None) Text(t("Sony shows no picture of %s that SCAI can use.", g.label), style = ScaiType.caption, color = ScaiColors.TextTertiary)
    if (parts == 0 && own.isEmpty()) return
    val choice = remember(g.code, version) { pictures.choice(g) }
    LazyRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(parts, key = { "part$it" }) { i ->
            val b by produceState<Bitmap?>(null, g.code, i, version) { value = withContext(Dispatchers.IO) { pictures.part(g, i) } }
            ChoiceTile(if (parts == 1) t("From Sony") else t("Picture %d", i + 1), choice == "$i", { pictures.choose(g, "$i") }) { b?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit) } }
        }
        item(key = "drawn") {
            val b by produceState<Bitmap?>(null, g.code) { value = withContext(Dispatchers.Default) { vm.graph.frames.renderer.gearPicture(g, 132, drawn = true) } }
            ChoiceTile(t("Drawing"), choice == GearPictures.DRAWN || parts == 0 && !choice.startsWith(GearPictures.OWN), { pictures.choose(g, GearPictures.DRAWN) }) { b?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit) } }
        }
        items(own, key = { it }) { name ->
            val b by produceState<Bitmap?>(null, name) { value = withContext(Dispatchers.IO) { pictures.own(name) } }
            ChoiceTile(t("Mine"), choice == GearPictures.OWN + name, { pictures.choose(g, GearPictures.OWN + name) }) { b?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit) } }
        }
    }
}

@Composable
private fun MarkRow(vm: AppViewModel, style: FrameStyle, photo: FramePhoto?) {
    val frames = vm.graph.frames
    val scroll = rememberScrollState()
    Row(Modifier.fillMaxWidth().fadeEnds(scroll).horizontalScroll(scroll), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        listOf(Mark.NONE, Mark.AUTO, Mark.SONY, Mark.ALPHA, Mark.G_MASTER, Mark.G, Mark.ZEISS, Mark.CINEMA_LINE).forEach { m ->
            val b by produceState<Bitmap?>(null, m, photo) { if (photo != null && m != Mark.NONE && m != Mark.AUTO) value = withContext(Dispatchers.Default) { frames.renderer.markPicture(photo, m, 150) } }
            ChoiceTile(t(m.label), style.mark == m, { frames.edit { it.copy(mark = m) } }) {
                b?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize().padding(2.dp), contentScale = ContentScale.Fit) } ?: ScaiIcon(if (m == Mark.NONE) Glyph.Close else Glyph.Sparkles, null, Modifier.size(24.dp), tint = Color(0xFF4A5060))
            }
        }
        if (style.ownMark != null) {
            val b by produceState<Bitmap?>(null, style.ownMark) { value = withContext(Dispatchers.IO) { frames.pictures.own(style.ownMark) } }
            ChoiceTile(t(Mark.OWN.label), style.mark == Mark.OWN, { frames.edit { it.copy(mark = Mark.OWN) } }) { b?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit) } }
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
    if (gear && mark) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { GlassChip(t("As camera or lens"), !asLogo, { asLogo = false }); GlassChip(t("As logo"), asLogo, { asLogo = true }) }
    Text(t("Pick a picture of your camera, your lens or your logo. SCAI removes a white background."), style = ScaiType.caption, color = ScaiColors.TextTertiary)
    LazyRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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
    val scroll = rememberScrollState()
    Row(Modifier.fillMaxWidth().fadeEnds(scroll).horizontalScroll(scroll), horizontalArrangement = Arrangement.spacedBy(8.dp)) { Ground.entries.forEach { g -> GlassChip(t(g.label), now == g, { frames.edit { it.copy(ground = g) } }) } }
    val own by produceState(emptyList<Int>(), photo) { value = photo?.let { p -> withContext(Dispatchers.Default) { p.palette.map { it.color } } }.orEmpty() }
    @Composable fun colors(title: String, list: List<Int>) {
        if (list.isEmpty()) return
        Text(title, style = ScaiType.caption, color = ScaiColors.TextSecondary)
        val s = rememberScrollState()
        Row(Modifier.fillMaxWidth().fadeEnds(s).horizontalScroll(s), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            list.distinct().forEach { c ->
                val on = now == Ground.COLOR && style.color == c; val name = t("Colour %s", "#%06X".format(c and 0xFFFFFF))
                Box(Modifier.size(40.dp).clip(CircleShape).background(Color(c)).border(if (on) 3.dp else 1.dp, if (on) LocalScaiPalette.current.accent else Color.White.copy(alpha = .5f), CircleShape)
                    .selectable(on, role = Role.RadioButton) { frames.edit { it.copy(ground = Ground.COLOR, color = c) } }.semantics { contentDescription = name })
            }
        }
    }
    colors(t("Colours of the photo"), own); colors(t("More colours"), COLORS)
}

@Composable
private fun ShadowTab(vm: AppViewModel, style: FrameStyle, template: FrameTemplate) {
    val frames = vm.graph.frames
    if (Control.SHADOW in template.uses) Size(t("Drop shadow"), style.shadow) { v -> frames.edit { it.copy(shadow = v) } }
    if (Control.CORNER in template.uses) Size(t("Round corners"), style.corner ?: 0f) { v -> frames.edit { it.copy(corner = v) } }
    if (style.shadow != .5f || style.corner != null) GlassChip(t("As designed"), false, { frames.edit { it.copy(shadow = .5f, corner = null) } }, icon = Glyph.Restore)
}

@Composable
private fun MarginsTab(vm: AppViewModel, style: FrameStyle, template: FrameTemplate) {
    val frames = vm.graph.frames
    Text(t("Shape of the picture"), style = ScaiType.caption, color = ScaiColors.TextSecondary)
    val scroll = rememberScrollState()
    Row(Modifier.fillMaxWidth().fadeEnds(scroll).horizontalScroll(scroll), horizontalArrangement = Arrangement.spacedBy(8.dp)) { Ratio.entries.forEach { r -> GlassChip(t(r.label), style.ratio == r, { frames.edit { it.copy(ratio = r) } }) } }
    if (Control.MARGIN in template.uses) Size(t("Margins"), style.margin) { v -> frames.edit { it.copy(margin = v) } }
    if (Control.TEXT_SIZE in template.uses) Size(t("Text size"), style.textSize) { v -> frames.edit { it.copy(textSize = v) } }
    if (style.margin != .5f || style.textSize != .5f || style.ratio != Ratio.ORIGINAL) GlassChip(t("As designed"), false, { frames.edit { it.copy(margin = .5f, textSize = .5f, ratio = Ratio.ORIGINAL) } }, icon = Glyph.Restore)
}

// ------------------------------------------------------------------------------------------------ saved styles

@Composable
private fun RecipesTab(vm: AppViewModel, photo: FramePhoto?) {
    val frames = vm.graph.frames
    val memory by frames.memory.collectAsState(); val version by frames.pictures.version.collectAsState()
    var naming by remember { mutableStateOf(false) }
    var removing by remember { mutableStateOf<app.scai.domain.FrameRecipe?>(null) }
    Text(t("A style keeps the frame with everything you set in it. It fits every photo."), style = ScaiType.caption, color = ScaiColors.TextTertiary)
    GlassButton(t("Save this style"), { naming = true }, icon = Glyph.Plus)
    if (memory.recipes.isNotEmpty()) LazyRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        items(memory.recipes, key = { it.id }) { r ->
            val small by produceState<Bitmap?>(null, photo, r.style, version) { photo?.let { value = frames.thumbnail(it, r.style, 300, 300) } }
            Box(Modifier.width(118.dp)) {
                PressableBox({ frames.applyRecipe(r) }, radius = 16.dp, onClickLabel = t("Use this style")) {
                    Column(Modifier.background(Color.White.copy(alpha = .06f)).padding(6.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp)) {
                        Box(Modifier.fillMaxWidth().aspectRatio(1f), contentAlignment = Alignment.Center) { small?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit) } }
                        Text(r.name, style = ScaiType.label, color = ScaiColors.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }
                GlassIconButton(Glyph.Trash, t("Delete the style %s", r.name), { removing = r }, Modifier.align(Alignment.TopEnd).padding(4.dp), size = 28.dp, onPicture = true)
            }
        }
    }
    if (naming) NameDialog(t("Save this style"), "", t("Name of the style"), 40, onDone = { naming = false; frames.saveRecipe(it) }, onDismiss = { naming = false })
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

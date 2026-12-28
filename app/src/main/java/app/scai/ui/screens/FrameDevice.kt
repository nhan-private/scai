package app.scai.ui.screens

import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.scai.core.frames.Body
import app.scai.core.frames.Control
import app.scai.core.frames.Device
import app.scai.core.frames.FramePhoto
import app.scai.core.frames.FrameStyle
import app.scai.core.frames.FrameTemplate
import app.scai.core.frames.Gear
import app.scai.core.frames.GearDatabase
import app.scai.core.frames.GearPicture
import app.scai.core.frames.GearPictures
import app.scai.core.frames.Lens
import app.scai.core.frames.Maker
import app.scai.core.frames.Mark
import app.scai.core.frames.Mount
import app.scai.core.frames.PhotoInfo
import app.scai.domain.FrameDraft
import app.scai.domain.loads
import app.scai.ui.AppViewModel
import app.scai.ui.ToastKind
import app.scai.ui.components.ButtonKind
import app.scai.ui.components.ConfirmDialog
import app.scai.ui.components.DialogTitle
import app.scai.ui.components.GlassButton
import app.scai.ui.components.GlassChip
import app.scai.ui.components.GlassDialog
import app.scai.ui.components.GlassIconButton
import app.scai.ui.components.LocalRowScroll
import app.scai.ui.components.Spinner
import app.scai.ui.components.fadeEnds
import app.scai.ui.components.keptInView
import app.scai.ui.icons.GlassIcon
import app.scai.ui.icons.Glyph
import app.scai.ui.icons.ScaiIcon
import app.scai.ui.t
import app.scai.ui.theme.ScaiColors
import app.scai.ui.theme.ScaiType
import app.scai.ui.theme.Tone
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

internal enum class DevicePart(val label: String) {
    CAMERA("Camera"), LENS("Lens"), PICTURE("Picture");

    fun fits(f: FrameTemplate): Boolean = this != PICTURE || Control.DEVICE in f.uses
}

/** The picture that a frame shows as it is designed. */
internal fun designedDevice(f: FrameTemplate) = when (f.id) { "gear_lens", "gear_master", "gear_zeiss" -> Device.LENS; "gear_pair" -> Device.BOTH; else -> Device.BODY }

/** The camera and the lens whose pictures the frame shows for this photo. */
internal fun shownGear(f: FrameTemplate, style: FrameStyle, info: PhotoInfo): List<Gear> = if (Control.DEVICE !in f.uses) emptyList() else when (style.device ?: designedDevice(f)) {
    Device.BODY -> listOfNotNull(info.body); Device.LENS -> listOfNotNull(info.glass); Device.BOTH -> listOfNotNull(info.body, info.glass); Device.OWN, Device.NONE -> emptyList()
}

/** Another camera or lens for the photo on the screen: its name, its picture and the values that belong to it. The photo's own file stays as it is. */
@Composable
internal fun DeviceTab(vm: AppViewModel, draft: FrameDraft, photo: FramePhoto?, template: FrameTemplate, part: DevicePart) {
    if (photo == null) return
    when (part) {
        DevicePart.CAMERA -> GearPart(vm, draft, photo, lens = false)
        DevicePart.LENS -> GearPart(vm, draft, photo, lens = true)
        DevicePart.PICTURE -> PicturePart(vm, draft.style, photo, template)
    }
}

@Composable
private fun GearPart(vm: AppViewModel, draft: FrameDraft, photo: FramePhoto, lens: Boolean) {
    val frames = vm.graph.frames; val info = photo.info; val file = photo.file
    val now: Gear? = if (lens) info.glass else info.body
    val name = if (lens) info.lensName else info.cameraName
    var renaming by remember { mutableStateOf(false) }; var searching by remember { mutableStateOf(false) }
    fun change(i: PhotoInfo) = frames.details(i.takeIf { it != file })
    fun pick(g: Gear) = change(when (g) { is Body -> info.with(g, file); is Lens -> info.with(g, file) })
    val choose = t(if (lens) "Choose the lens" else "Choose the camera")
    val all: List<Gear> = remember(lens, info.body?.pl, info.body?.aMount) { if (lens) GearDatabase.lensesFor(info.body) else GearDatabase.bodies }

    val moved = lens && (info.focal != file.focal || info.aperture != file.aperture) && file.hasSettings
    val changed = if (lens) info.lens != file.lens || info.lensText != null || moved else info.model != file.model || info.cameraText != null
    // The name and the row stay where they are; whatever there is to say about them comes below.
    Row(Modifier.fillMaxWidth().padding(horizontal = EDGE), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(name ?: t("Not in the photo"), style = ScaiType.headline, color = if (name != null) Color.White else ScaiColors.TextSecondary, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
        if (changed) GlassIconButton(Glyph.Restore, t("As in the photo"), { change(if (lens) info.copy(lens = file.lens, lensText = null, focal = file.focal, aperture = file.aperture) else info.copy(make = file.make, model = file.model, cameraText = null)) }, size = 36.dp)
        if (now != null) GlassIconButton(Glyph.Edit, t("Change the printed name"), { renaming = true }, size = 36.dp)
        GlassIconButton(Glyph.Search, choose, { searching = true }, size = 36.dp)
    }
    val seen = GearRow(vm, photo.key, now, all, ::pick)
    val states by frames.pictures.states.collectAsState(); val version by frames.pictures.version.collectAsState()
    Trouble(vm, listOfNotNull(now, seen))
    if (now != null) LooksRow(vm, now, states[now.pictured] ?: frames.pictures.state(now), version)
    if (now is Lens) {
        GearDatabase.lens(now.like)?.let { Note(t("The picture shows the %1\$s: %2\$s has none of this lens.", it.plain, now.maker.label)) }
        if (now.mount == Mount.LPL && info.body?.pl == true) Note(t("This lens has the LPL mount, not PL: the camera needs an LPL mount for it."))
    }
    if (lens && now == null && info.body?.fixed == true) Note(t("The %s has a built-in lens.", info.body?.label.orEmpty()))
    if (moved) Row(Modifier.padding(horizontal = EDGE), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(t("The photo says %1\$s; the frame now shows %2\$s.", values(file), values(info)), style = ScaiType.caption, color = ScaiColors.TextSecondary, modifier = Modifier.weight(1f))
        GlassChip(t("Keep the photo's values"), false, { change(info.copy(focal = file.focal, aperture = file.aperture)) })
    }
    if (changed && draft.photos.size > 1) Choices(middle = true) {
        GlassChip(t("Use in all %d photos", draft.photos.size), false, { frames.toAll(info, lens) { vm.toast(if (lens) "All photos now show this lens." else "All photos now show this camera.", ToastKind.DONE) } }, icon = Glyph.SelectAll)
    }

    if (renaming) TextDialog(t("Printed name"), name.orEmpty(), "", t("Empty = the official name, %s.", now?.label.orEmpty()), onDismiss = { renaming = false }) { s ->
        renaming = false; val own = s.takeIf { it.isNotEmpty() && it != now?.label }; change(if (lens) info.copy(lensText = own) else info.copy(cameraText = own))
    }
    if (searching) GearPicker(choose, all, name, { searching = false; pick(it) }, { searching = false; change(info.named(it, lens)) }) { searching = false }
}

private fun values(i: PhotoInfo) = listOfNotNull(i.focalText, i.stopText).joinToString(", ")

/** A name that SCAI does not know, written by the person. It stands in place of the official one; without a known camera or lens it is all there is. */
internal fun PhotoInfo.named(text: String?, lens: Boolean): PhotoInfo = when {
    lens -> if (text == null) copy(lens = null, lensText = null) else if (glass != null) copy(lensText = text) else copy(lens = text, lensText = null)
    else -> if (text == null) copy(make = null, model = null, cameraText = null) else if (body != null) copy(cameraText = text) else copy(make = null, model = text, cameraText = null)
}

@Composable
private fun Note(text: String) = Text(text, style = ScaiType.caption, color = ScaiColors.TextSecondary, modifier = Modifier.padding(horizontal = EDGE))

/** Which picture the frame shows, how large, or a picture of the person's own. */
@Composable
private fun PicturePart(vm: AppViewModel, style: FrameStyle, photo: FramePhoto, template: FrameTemplate) {
    val frames = vm.graph.frames; val now = style.device ?: designedDevice(template)
    Choices(middle = true) { listOf(Device.BODY, Device.LENS, Device.BOTH, Device.NONE).forEach { d -> Toggle(t(if (d == Device.BOTH) "Both" else d.label), now == d) { frames.edit { it.copy(device = d) } } } }
    Trouble(vm, shownGear(template, style, photo.info))
    Column(Modifier.padding(horizontal = EDGE)) { Size(t("Size"), style.deviceSize, enabled = now != Device.NONE) { v -> frames.edit { it.copy(deviceSize = v) } } }
    OwnPictures(vm, style, logo = false)
}

/**
 * Why a picture is missing, and the way to it. Sony's pictures come by themselves unless the person has turned that off. Those of other
 * makers come after one question, because these makers want to be asked before anyone uses their pictures.
 */
@Composable
internal fun Trouble(vm: AppViewModel, gear: List<Gear>) {
    val frames = vm.graph.frames; val settings by vm.settings.collectAsState(); val states by frames.pictures.states.collectAsState()
    var asking by remember { mutableStateOf(false) }
    val off = gear.map { it.maker }.firstOrNull { !settings.loads(it) }
    val failed = gear.firstNotNullOfOrNull { g -> (states[g.pictured] as? GearPicture.Failed)?.let { g to it.reason } }
    if (off != null || failed != null) Row(Modifier.padding(horizontal = EDGE), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        val text = when (off) { null -> failed!!.first.label + ": " + t(failed.second); Maker.SONY -> t("Loading Sony's pictures is turned off."); else -> t("SCAI has not loaded pictures of %s yet.", off.label) }
        Text(text, style = ScaiType.caption, color = ScaiColors.Warn, modifier = Modifier.weight(1f))
        when (off) {
            null -> GlassChip(t("Try again"), false, { gear.forEach { frames.fetch(it, again = true) } }, icon = Glyph.Refresh)
            Maker.SONY -> GlassChip(t("Turn on"), false, { vm.graph.settings.setGearPictures(true) })
            else -> GlassChip(t("Load pictures"), false, { asking = true }, icon = Glyph.Download)
        }
    }
    if (asking) MakerPicturesDialog({ asking = false }) { asking = false; vm.graph.settings.setMakerPictures(true) }
}

/** Asked once, before the first picture of a maker other than Sony is loaded. */
@Composable
internal fun MakerPicturesDialog(onDismiss: () -> Unit, onLoad: () -> Unit) = GlassDialog(onDismiss, maxWidth = 420.dp) {
    GlassIcon(Glyph.Aperture, tone = Tone.Blue, size = 52.dp)
    DialogTitle(t("Load pictures of other lenses?"))
    Text(t("SCAI loads them from the sites of SIGMA, TAMRON, VILTROX, ZEISS and ARRI onto this phone."), style = ScaiType.body, color = ScaiColors.TextSecondary)
    Text(t("The pictures belong to these makers. The terms of TAMRON, ZEISS and ARRI ask for their permission before the pictures are used, also in photos that you publish."), style = ScaiType.body, color = ScaiColors.TextSecondary)
    Column(Modifier.padding(top = 2.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        GlassButton(t("Load pictures"), onLoad, Modifier.fillMaxWidth(), icon = Glyph.Download, kind = ButtonKind.Primary)
        GlassButton(t("Not now"), onDismiss, Modifier.fillMaxWidth(), kind = ButtonKind.Plain)
    }
}

/**
 * All cameras or lenses that SCAI knows, in the groups of their makers. The row opens at the one of this photo, with one neighbour before
 * it; the words above lead to the other groups. Returns the first one on the screen.
 */
@Composable
private fun GearRow(vm: AppViewModel, photo: String, now: Gear?, all: List<Gear>, onPick: (Gear) -> Unit): Gear? = key(photo, all) {
    val frames = vm.graph.frames
    val settings by vm.settings.collectAsState(); val states by frames.pictures.states.collectAsState(); val version by frames.pictures.version.collectAsState()
    val at = all.indexOfFirst { it.code == now?.code }
    val state = rememberLazyListState((at - 1).coerceAtLeast(0))
    // A camera or a lens found by its name can lie far away in the row.
    LaunchedEffect(at) { val v = state.layoutInfo.visibleItemsInfo; if (at >= 0 && v.isNotEmpty() && v.none { it.index == at }) state.scrollToItem((at - 1).coerceAtLeast(0)) }
    val seen by remember { derivedStateOf { state.layoutInfo.visibleItemsInfo.let { v -> v.firstOrNull { it.offset + it.size / 2 >= 0 } ?: v.firstOrNull() }?.let { all.getOrNull(it.index) } } }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        GearGroups(all, seen, state)
        LazyRow(Modifier.fillMaxWidth(), state, contentPadding = PaddingValues(horizontal = EDGE), horizontalArrangement = Arrangement.spacedBy(9.dp)) {
            items(all, key = { it.code }) { g -> GearTile(vm, g, g.code == now?.code, settings.loads(g.maker), states[g.pictured] == GearPicture.Loading, version) { onPick(g) } }
        }
    }
    seen
}

/** A picture as in a shop, with the name below. */
@Composable
private fun GearTile(vm: AppViewModel, g: Gear, on: Boolean, wanted: Boolean, loading: Boolean, version: Int, onClick: () -> Unit) {
    val frames = vm.graph.frames
    // Only what stays on the screen is loaded, not what a quick swipe passes.
    LaunchedEffect(g.code, wanted) { delay(250); frames.fetch(g) }
    val picture by produceState<Bitmap?>(null, g.code, version) { value = withContext(Dispatchers.Default) { frames.renderer.gearPicture(g, 240) } }
    Column(Modifier.width(106.dp).clip(RoundedCornerShape(13.dp)).selectable(on, role = Role.RadioButton, onClick = onClick).semantics { contentDescription = g.label }, horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Box(Modifier.fillMaxWidth().height(if (lowWindow()) 56.dp else 68.dp).then(if (on) Modifier.border(2.5.dp, Color.White, RoundedCornerShape(13.dp)) else Modifier).padding(if (on) 1.dp else 2.dp).clip(RoundedCornerShape(12.dp)).background(Color(0xFFDFE1E6)).padding(6.dp), contentAlignment = Alignment.Center) {
            picture?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit) } ?: if (loading) Spinner(size = 18.dp, color = Color(0xFF5A6070)) else ScaiIcon(if (g is Lens) Glyph.Aperture else Glyph.Camera, null, Modifier.size(24.dp), tint = Color(0xFF9CA1AC))
        }
        // As high as the longest name, so that nothing jumps while the row moves; "F/2.8" stays in one piece.
        Text((g as? Lens)?.plain?.replace(" | ", "\n")?.replace("/", "/\u2060") ?: g.label, style = ScaiType.label.copy(lineBreak = LineBreak.Heading), fontSize = 10.5.sp, lineHeight = 12.5.sp, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Medium, color = if (on) Color.White else ScaiColors.TextSecondary, textAlign = TextAlign.Center, minLines = if (g is Lens) 3 else 1, maxLines = 3, overflow = TextOverflow.Ellipsis, modifier = Modifier.clearAndSetSemantics {})
    }
}

/** The groups of a long row as words: the one on the screen is lit, a tap goes there. */
@Composable
private fun GearGroups(all: List<Gear>, seen: Gear?, state: LazyListState) {
    val groups = remember(all) { all.map { it.group }.distinct() }
    val scope = rememberCoroutineScope(); val scroll = rememberScrollState()
    CompositionLocalProvider(LocalRowScroll provides scroll) { Row(Modifier.fillMaxWidth().fadeEnds(scroll).horizontalScroll(scroll).padding(horizontal = EDGE - 9.dp)) {
        groups.forEach { g ->
            val on = g == seen?.group
            Text(
                t(g.label), style = ScaiType.caption, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Medium, color = if (on) Color.White else ScaiColors.TextTertiary, maxLines = 1,
                modifier = Modifier.keptInView(on).clip(RoundedCornerShape(10.dp)).selectable(on, role = Role.Tab) { scope.launch { state.scrollToItem(all.indexOfFirst { it.group == g }) } }.padding(horizontal = 9.dp, vertical = 5.dp),
            )
        }
    } }
}

/** The colours that the maker shows a camera or a lens in, and the person's own pictures in its place. */
@Composable
private fun LooksRow(vm: AppViewModel, g: Gear, state: GearPicture, version: Int) {
    val pictures = vm.graph.frames.pictures
    val own by pictures.own.collectAsState()
    val parts = (state as? GearPicture.Ready)?.parts ?: 0
    if (state == GearPicture.None) Note(t("%1\$s shows no picture of the %2\$s that SCAI can use.", g.maker.label, (g as? Lens)?.plain ?: g.label))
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

// ------------------------------------------------------------------------------------------------ logo

/** Every mark at once. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MarkGrid(vm: AppViewModel, style: FrameStyle, photo: FramePhoto?) {
    val frames = vm.graph.frames
    val marks = Mark.entries.filter { it != Mark.OWN || style.ownMark != null }.sortedBy { if (it == Mark.NONE) 0 else 1 }
    FlowRow(Modifier.fillMaxWidth().padding(horizontal = EDGE), horizontalArrangement = Arrangement.spacedBy(9.dp, Alignment.CenterHorizontally), verticalArrangement = Arrangement.spacedBy(9.dp)) {
        marks.forEach { m ->
            val b by produceState<Bitmap?>(null, m, photo?.key, style.ownMark) {
                value = when (m) { Mark.NONE, Mark.AUTO -> null; Mark.OWN -> withContext(Dispatchers.IO) { frames.pictures.own(style.ownMark) }; else -> photo?.let { p -> withContext(Dispatchers.Default) { frames.renderer.markPicture(p, m, 170) } } }
            }
            ChoiceTile(t(m.label), style.mark == m, { frames.edit { it.copy(mark = m) } }, ground = if (m == Mark.NONE) Color.White.copy(alpha = .14f) else Color(0xFFDFE1E6)) {
                when (m) { Mark.NONE -> ScaiIcon(Glyph.None, null, Modifier.size(24.dp), tint = Color.White); Mark.AUTO -> TileWord(t(m.label)); else -> b?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize().padding(1.dp), contentScale = ContentScale.Fit) } }
            }
        }
    }
}

/** The person's own [logo], or their own picture of a camera or a lens. */
@Composable
internal fun OwnPictures(vm: AppViewModel, style: FrameStyle, logo: Boolean) {
    val frames = vm.graph.frames
    val own by frames.pictures.own.collectAsState()
    var removing by remember { mutableStateOf<String?>(null) }
    fun use(name: String) = frames.edit { if (logo) it.copy(mark = Mark.OWN, ownMark = name) else it.copy(device = Device.OWN, ownDevice = name) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> if (uri != null) frames.addPicture(uri, cut = true) { use(it) } }
    Tiles {
        item(key = "add") { ChoiceTile(t("Add"), false, { pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }, ground = Color.White.copy(alpha = .14f)) { ScaiIcon(Glyph.Plus, null, Modifier.size(24.dp), tint = Color.White) } }
        items(own, key = { it }) { name ->
            val b by produceState<Bitmap?>(null, name) { value = withContext(Dispatchers.IO) { frames.pictures.own(name) } }
            val on = if (logo) style.mark == Mark.OWN && style.ownMark == name else style.device == Device.OWN && style.ownDevice == name
            Box {
                ChoiceTile(t("Your picture"), on, { use(name) }) { b?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize(), contentScale = ContentScale.Fit) } }
                GlassIconButton(Glyph.Trash, t("Delete this picture"), { removing = name }, Modifier.align(Alignment.TopEnd), size = 26.dp, onPicture = true)
            }
        }
    }
    Note(t(if (logo) "Pick a picture of your logo. SCAI removes a white background." else "Or pick a picture of your own camera or lens. SCAI removes a white background."))
    removing?.let { name ->
        ConfirmDialog(Glyph.Trash, t("Delete this picture from SCAI?"), t("Frames and styles that use it go back to the design. The original on this phone stays."), t("Delete"), onConfirm = { removing = null; frames.removePicture(name) }, onDismiss = { removing = null })
    }
}

package app.scai.ui.screens

import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.scai.core.frames.Control
import app.scai.core.frames.Field
import app.scai.core.frames.FramePhoto
import app.scai.core.frames.FrameTemplate
import app.scai.core.frames.Gear
import app.scai.core.frames.GearDatabase
import app.scai.core.frames.PhotoInfo
import app.scai.core.frames.Slot
import app.scai.domain.FrameDraft
import app.scai.ui.AppViewModel
import app.scai.ui.components.ButtonKind
import app.scai.ui.components.DialogTitle
import app.scai.ui.components.GlassButton
import app.scai.ui.components.GlassChip
import app.scai.ui.components.GlassDialog
import app.scai.ui.components.GlassTextField
import app.scai.ui.components.LiquidSwitch
import app.scai.ui.components.SheetHeader
import app.scai.ui.icons.Glyph
import app.scai.ui.icons.ScaiIcon
import app.scai.ui.t
import app.scai.ui.theme.LocalScaiPalette
import app.scai.ui.theme.ScaiColors
import app.scai.ui.theme.ScaiType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/** What is typed into a detail and what the photo then says; null when the text cannot be read. An empty text removes the detail. */
internal object DetailText {
    private val DATE = DateTimeFormatter.ofPattern("d/M/yyyy", Locale.US); private val TIME = DateTimeFormatter.ofPattern("H:mm", Locale.US)

    fun of(f: Field, i: PhotoInfo): String = when (f) {
        Field.MODEL -> i.cameraName; Field.LENS -> i.lensName; Field.FOCAL -> i.focal?.let(PhotoInfo::number); Field.APERTURE -> i.apertureText
        Field.SHUTTER -> i.exposureText?.removeSuffix("″"); Field.ISO -> i.isoText; Field.DATE -> i.taken?.let(DATE::format); Field.TIME -> i.taken?.let(TIME::format)
        Field.PLACE, Field.AUTHOR, Field.COORDINATES -> null
    }.orEmpty()

    private fun number(s: String) = s.trim().replace(',', '.').toDoubleOrNull()?.takeIf { it > 0 && it.isFinite() }

    fun apply(f: Field, text: String, i: PhotoInfo): PhotoInfo? {
        val s = text.trim(); val none = s.isEmpty()
        return when (f) {
            Field.MODEL -> i.copy(model = s.ifEmpty { null })
            Field.LENS -> i.copy(lens = s.ifEmpty { null })
            Field.FOCAL -> if (none) i.copy(focal = null) else number(s.lowercase().removeSuffix("mm"))?.takeIf { it < 5000 }?.let { i.copy(focal = it) }
            Field.APERTURE -> if (none) i.copy(aperture = null) else number(s.lowercase().removePrefix("f/").removePrefix("f"))?.takeIf { it < 100 }?.let { i.copy(aperture = it) }
            Field.SHUTTER -> if (none) i.copy(exposure = null) else {
                val t = s.lowercase().removeSuffix("s").removeSuffix("″").removeSuffix("\"").trim()
                val v = if ('/' in t) { val a = number(t.substringBefore('/')); val b = number(t.substringAfter('/')); if (a != null && b != null) a / b else null } else number(t)
                v?.takeIf { it <= 36_000 }?.let { i.copy(exposure = it) }
            }
            Field.ISO -> if (none) i.copy(iso = null) else s.lowercase().removePrefix("iso").trim().toIntOrNull()?.takeIf { it in 1..1_000_000 }?.let { i.copy(iso = it) }
            Field.DATE -> if (none) i.copy(taken = null) else runCatching { LocalDate.parse(s, DATE) }.getOrNull()?.let { d -> i.copy(taken = LocalDateTime.of(d, i.taken?.toLocalTime() ?: LocalTime.NOON)) }
            Field.TIME -> runCatching { LocalTime.parse(s, TIME) }.getOrNull()?.let { t -> i.taken?.let { d -> i.copy(taken = LocalDateTime.of(d.toLocalDate(), t)) } }
            Field.PLACE, Field.AUTHOR, Field.COORDINATES -> null
        }
    }

    fun example(f: Field): String = when (f) { Field.FOCAL -> "35"; Field.APERTURE -> "2.8"; Field.SHUTTER -> "1/250"; Field.ISO -> "100"; Field.DATE -> "26/12/2026"; Field.TIME -> "17:30"; else -> "" }
}

@Composable
internal fun DetailsTab(vm: AppViewModel, draft: FrameDraft, photo: FramePhoto?, template: FrameTemplate) {
    val frames = vm.graph.frames; val style = draft.style; val info = photo?.info ?: return
    var editing by remember { mutableStateOf<Field?>(null) }
    var writing by remember { mutableStateOf<Slot?>(null) }
    Slot.entries.filter { it in template.texts }.forEach { s ->
        val text = style.texts[s] ?: if (s == Slot.TITLE || s == Slot.LINE && Slot.PLACE !in template.texts) template.texts[s].orEmpty() else ""
        DetailRow(t(s.label), text.ifEmpty { t("Tap to write") }, text.isNotEmpty(), { writing = s })
    }
    if (Control.AVATAR in template.uses) AvatarRow(vm, draft)
    if (Control.FIELDS in template.uses) {
        if (!info.hasSettings && info.model == null) Text(t("This photo holds no shooting details, for example because another app removed them. You can write them yourself."), style = ScaiType.caption, color = ScaiColors.TextTertiary)
        Field.entries.filter { it != Field.PLACE && it != Field.AUTHOR }.forEach { f ->
            val value = when (f) { Field.COORDINATES -> info.coordinates; Field.FOCAL -> info.focalText; Field.APERTURE -> info.apertureText?.let { "f/$it" }; Field.SHUTTER -> info.exposureText; else -> DetailText.of(f, info).ifEmpty { null } }
            // The place is only shown when the photo has one: nobody types coordinates.
            if (f == Field.COORDINATES && value == null || f == Field.TIME && info.taken == null) return@forEach
            DetailRow(t(f.label), value ?: t("Not in the photo"), value != null, if (f == Field.COORDINATES) null else ({ editing = f }), f !in style.hidden) { on -> frames.edit { it.copy(hidden = if (on) it.hidden - f else it.hidden + f) } }
        }
        if (draft.photo.info != null) GlassChip(t("Details from the file"), false, { frames.details(null) }, icon = Glyph.Restore)
    }
    editing?.let { f ->
        val done: (PhotoInfo) -> Unit = { editing = null; frames.details(it.takeIf { i -> i != photo.file }) }
        when (f) {
            Field.MODEL -> GearPicker(t("Choose the camera"), GearDatabase.bodies, info.cameraName, { done(info.with(it, photo.file)) }, { done(info.named(it, lens = false)) }) { editing = null }
            Field.LENS -> GearPicker(t("Choose the lens"), GearDatabase.lensesFor(info.body), info.lensName, { done(info.with(it, photo.file)) }, { done(info.named(it, lens = true)) }) { editing = null }
            else -> TextDialog(t(f.label), DetailText.of(f, info), DetailText.example(f), t("Empty = not shown."), numbers = f != Field.DATE && f != Field.TIME && f != Field.SHUTTER,
                check = { if (DetailText.apply(f, it, info) == null) "SCAI cannot read this. Write it like the example." else null }, onDismiss = { editing = null }) { s -> DetailText.apply(f, s, info)?.let(done) }
        }
    }
    writing?.let { s ->
        TextDialog(t(s.label), style.texts[s] ?: if (s == Slot.TITLE || s == Slot.LINE && Slot.PLACE !in template.texts) template.texts[s].orEmpty() else "", "", t("Empty = not shown."), onDismiss = { writing = null }) { text ->
            writing = null; if (s == Slot.AUTHOR) frames.author(text) else frames.edit { it.copy(texts = it.texts + (s to text)) }
        }
    }
}

@Composable
private fun DetailRow(label: String, value: String, known: Boolean, onEdit: (() -> Unit)?, shown: Boolean? = null, onShown: (Boolean) -> Unit = {}) {
    val p = LocalScaiPalette.current
    Row(Modifier.fillMaxWidth().heightIn(min = 46.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).then(if (onEdit != null) Modifier.clickable(onClickLabel = t("Change"), onClick = onEdit) else Modifier).padding(horizontal = 6.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(label, style = ScaiType.caption, color = p.ink2, modifier = Modifier.weight(.8f))
            Text(value, style = ScaiType.headline, color = if (known) p.ink else p.ink3, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1.2f))
            if (onEdit != null) ScaiIcon(Glyph.Edit, null, Modifier.size(16.dp), tint = p.ink3)
        }
        if (shown != null) { val name = t("Show %s", label); androidx.compose.foundation.layout.Box(Modifier.semantics { contentDescription = name }) { LiquidSwitch(shown && known, onShown, enabled = known) } }
    }
}

@Composable
private fun AvatarRow(vm: AppViewModel, draft: FrameDraft) {
    val frames = vm.graph.frames; val name = draft.style.avatar
    val picture by produceState<Bitmap?>(null, name) { value = withContext(Dispatchers.IO) { frames.pictures.own(name) } }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri -> if (uri != null) frames.addPicture(uri, cut = false) { frames.avatar(it) } }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        ChoiceTile(t("Your portrait or sign"), false, { pick.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) }, ground = Color.White.copy(alpha = .14f)) {
            picture?.let { Image(it.asImageBitmap(), null, Modifier.fillMaxSize().clip(RoundedCornerShape(50)), contentScale = ContentScale.Crop) } ?: ScaiIcon(Glyph.ImageAdd, null, Modifier.size(24.dp), tint = Color.White)
        }
        Column(Modifier.weight(1f)) {
            Text(t("Your portrait or sign"), style = ScaiType.headline, color = ScaiColors.TextPrimary)
            Text(t("Without one the first letter of the name stands there."), style = ScaiType.caption, color = ScaiColors.TextTertiary)
        }
        if (name != null) GlassChip(t("Remove"), false, { frames.avatar(null) })
    }
}

@Composable
internal fun TextDialog(title: String, initial: String, example: String, note: String, numbers: Boolean = false, check: (String) -> String? = { null }, onDismiss: () -> Unit, onDone: (String) -> Unit) = GlassDialog(onDismiss, maxWidth = 420.dp) {
    var text by remember { mutableStateOf(initial) }
    val problem = check(text)
    DialogTitle(title)
    GlassTextField(text, { if (it.length <= 120) text = it }, if (example.isEmpty()) title else t("For example %s", example), keyboard = KeyboardOptions(imeAction = ImeAction.Done, keyboardType = if (numbers) KeyboardType.Decimal else KeyboardType.Text),
        actions = KeyboardActions(onDone = { if (problem == null) onDone(text.trim()) }), error = problem != null)
    if (problem != null) Text(t(problem) + if (example.isEmpty()) "" else " " + t("For example %s", example), style = ScaiType.caption, color = ScaiColors.Bad, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
    else Text(note, style = ScaiType.caption, color = ScaiColors.TextTertiary)
    Column(Modifier.padding(top = 2.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        GlassButton(t("Apply"), { onDone(text.trim()) }, Modifier.fillMaxWidth(), kind = ButtonKind.Primary, enabled = problem == null)
        GlassButton(t("Cancel"), onDismiss, Modifier.fillMaxWidth(), kind = ButtonKind.Plain)
    }
}

/** Finds a camera or a lens by any part of its name or code; a name that is not in the list can be used as it is written. */
@Composable
internal fun <T : Gear> GearPicker(title: String, all: List<T>, now: String?, onPick: (T) -> Unit, onName: (String?) -> Unit, onDismiss: () -> Unit) = GlassDialog(onDismiss, maxWidth = 460.dp, padding = 0.dp, gap = 0.dp, scroll = false) {
    var text by remember { mutableStateOf("") }
    val found = remember(text) { val w = text.trim().lowercase().replace("a", "α").let { listOf(text.trim().lowercase(), it) }.distinct(); all.filter { g -> w.any { q -> q.split(' ').all { p -> g.label.lowercase().contains(p) || g.code.lowercase().replace("-", "").contains(p.replace("-", "")) } } } }
    SheetHeader(title, onDismiss, Modifier.padding(start = 22.dp, end = 12.dp, top = 14.dp, bottom = 6.dp))
    GlassTextField(text, { if (it.length <= 80) text = it }, t("Search or write a name"), Modifier.padding(horizontal = 16.dp, vertical = 6.dp), icon = Glyph.Search)
    LazyColumn(Modifier.weight(1f, fill = false).heightIn(max = 420.dp), contentPadding = PaddingValues(start = 10.dp, end = 10.dp, bottom = 12.dp)) {
        if (text.isNotBlank() && found.none { it.label.equals(text.trim(), true) }) item(key = "own") { PickRow(t("Use “%s”", text.trim()), false) { onName(text.trim()) } }
        if (text.isBlank()) item(key = "none") { PickRow(t("Show nothing"), now == null) { onName(null) } }
        found.groupBy { it.group }.forEach { (group, gear) ->
            item(key = group.name) { Text(t(group.label), style = ScaiType.label, color = ScaiColors.TextTertiary, modifier = Modifier.padding(start = 14.dp, top = 12.dp, bottom = 4.dp).semantics { heading() }) }
            items(gear, key = { it.code }) { g -> PickRow(g.label, g.label == now) { onPick(g) } }
        }
    }
}

@Composable
private fun PickRow(text: String, on: Boolean, onClick: () -> Unit) = Row(
    Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).clickable(onClick = onClick).heightIn(min = 46.dp).padding(horizontal = 14.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically,
) {
    Text(text, style = if (on) ScaiType.headline else ScaiType.body, color = if (on) ScaiColors.Accent else ScaiColors.TextPrimary, modifier = Modifier.weight(1f))
    if (on) ScaiIcon(Glyph.Check, null, Modifier.size(20.dp), tint = ScaiColors.Accent)
}

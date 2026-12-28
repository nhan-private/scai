package app.scai.ui.screens

import android.graphics.Bitmap
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import app.scai.core.analysis.LutInfo
import app.scai.core.analysis.LutStore
import app.scai.core.live.MonitorFrame
import app.scai.ui.AppViewModel
import app.scai.ui.FACTS
import app.scai.ui.components.ButtonKind
import app.scai.ui.components.ConfirmDialog
import app.scai.ui.components.DialogFrame
import app.scai.ui.components.DialogTitle
import app.scai.ui.components.EmptyState
import app.scai.ui.components.GlassButton
import app.scai.ui.components.GlassChip
import app.scai.ui.components.GlassDialog
import app.scai.ui.components.GlassIconButton
import app.scai.ui.components.GlassSheet
import app.scai.ui.components.GlassTextField
import app.scai.ui.components.SheetHeader
import app.scai.ui.dateTime
import app.scai.ui.fileSize
import app.scai.ui.icons.Glyph
import app.scai.ui.t
import app.scai.ui.theme.ScaiColors
import app.scai.ui.theme.ScaiType
import app.scai.ui.theme.Tone
import java.util.Locale

/**
 * LUT library (Phase 10): search, favourites, categories, rename, information with a preview, apply
 * and delete (with confirmation). Only SCAI's own stored copies are changed; the original file the
 * user imported from is never touched.
 */
@Composable
internal fun LutLibrary(vm: AppViewModel, luts: List<LutInfo>, active: String?, frameState: State<MonitorFrame?>, onDismiss: () -> Unit) {
    var query by remember { mutableStateOf("") }
    var category by remember { mutableStateOf<String?>(null) }
    var favoritesOnly by remember { mutableStateOf(false) }
    var details by remember { mutableStateOf<String?>(null) }
    var editing by remember { mutableStateOf<LutInfo?>(null) }
    var deleting by remember { mutableStateOf<LutInfo?>(null) }
    val categories = luts.map { it.category }.filter { it.isNotBlank() }.distinct().sortedBy { it.lowercase() }
    val shown = luts.filter { it.matches(query) && (category == null || it.category == category) && (!favoritesOnly || it.favorite) }
    // Same validated import as the Colour page of the tools; the picked file is only read.
    val importer = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> uri?.let { vm.importLut(it) } }

    DialogFrame(onDismiss) {
        GlassSheet(padding = 18.dp, gap = 12.dp, scroll = false) {
            SheetHeader(t("LUT library"), onDismiss) { GlassIconButton(Glyph.FolderAdd, t("Import a LUT"), { importer.launch(arrayOf("*/*")) }, size = 36.dp) }
            GlassTextField(query, { query = it }, t("Search LUTs"), icon = Glyph.Search, trailing = if (query.isEmpty()) null else ({ GlassIconButton(Glyph.Close, t("Clear the search"), { query = "" }, size = 30.dp) }))
            ChipRow {
                GlassChip(t("All"), category == null && !favoritesOnly, { category = null; favoritesOnly = false })
                GlassChip(t("Favourites"), favoritesOnly, { favoritesOnly = !favoritesOnly }, icon = Glyph.Star)
                categories.forEach { c -> GlassChip(c, category == c, { category = if (category == c) null else c }) }
            }
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                if (shown.isEmpty()) {
                    if (luts.isEmpty()) EmptyState(Glyph.Lut, t("No LUTs yet"), t("Import a .cube file to see the picture with its colours."), tone = Tone.Violet) { GlassButton(t("Import a LUT"), { importer.launch(arrayOf("*/*")) }, icon = Glyph.FolderAdd, kind = ButtonKind.Primary) }
                    else Text(t("No LUT fits the search."), style = ScaiType.body, color = ScaiColors.TextSecondary, modifier = Modifier.padding(vertical = 12.dp))
                }
                shown.forEach { l ->
                    val used = l.fileName == active
                    val inUse = t("In use")
                    Row(Modifier.fillMaxWidth().clickable(role = Role.Button, onClickLabel = t("Use this LUT")) { vm.graph.settings.updateMonitor { it.copy(lutFile = l.fileName, lutEnabled = true) } }.semantics { if (used) stateDescription = inUse }.padding(vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        GlassIconButton(if (l.favorite) Glyph.StarFill else Glyph.Star, t("Favourite"), { vm.setLutFavorite(l.fileName, !l.favorite) }, size = 38.dp, active = l.favorite, tone = Tone.Orange)
                        Column(Modifier.weight(1f)) {
                            Text(l.title, style = ScaiType.headline, color = if (used) ScaiColors.Accent else ScaiColors.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(listOfNotNull(if (used) inUse else null, "${l.kind} ${l.size}", l.category.ifBlank { null }).joinToString(FACTS), style = ScaiType.caption, color = ScaiColors.TextTertiary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        GlassIconButton(Glyph.Info, t("LUT information"), { details = if (details == l.fileName) null else l.fileName }, size = 38.dp, active = details == l.fileName)
                        GlassIconButton(Glyph.Edit, t("Rename"), { editing = l }, size = 38.dp)
                        GlassIconButton(Glyph.Trash, t("Delete"), { deleting = l }, size = 38.dp)
                    }
                    AnimatedVisibility(details == l.fileName) { LutDetails(vm, l, frameState) }
                }
            }
            if (luts.isNotEmpty()) Text(t("SCAI checks each LUT when you import it and keeps its own copy on this phone."), style = ScaiType.caption, color = ScaiColors.TextTertiary)
        }
    }
    editing?.let { l -> EditLutDialog(l, categories, onSave = { name, cat -> vm.renameLut(l.fileName, name); vm.setLutCategory(l.fileName, cat); editing = null }, onDismiss = { editing = null }) }
    deleting?.let { l ->
        ConfirmDialog(Glyph.Trash, t("Delete the LUT “%s”?", l.title), t("SCAI's copy is removed from this phone. The file you imported stays where it is."), t("Delete LUT"),
            onConfirm = { vm.deleteLut(l.fileName); deleting = null }, onDismiss = { deleting = null })
    }
}

/** Information and a preview: the LUT applied to the current live frame, or to SCAI's reference chart. */
@Composable
private fun LutDetails(vm: AppViewModel, l: LutInfo, frameState: State<MonitorFrame?>) {
    val pw = 192; val ph = 108
    var before by remember(l.fileName) { mutableStateOf<Bitmap?>(null) }
    var after by remember(l.fileName) { mutableStateOf<Bitmap?>(null) }
    var fromLive by remember(l.fileName) { mutableStateOf(false) }
    LaunchedEffect(l.fileName) {
        // The camera picture before any LUT. Phase 17: never a LUT/log-converted picture (USB Streaming
        // with a LUT on has no untouched copy), else the preview would stack two LUTs; the chart is used instead.
        val src = frameState.value?.untransformedPicture()
        val base: IntArray? = src?.let { b ->
            runCatching {
                val small = Bitmap.createScaledBitmap(b, pw, ph, true)
                IntArray(pw * ph).also { small.getPixels(it, 0, pw, 0, 0, pw, ph) }
            }.getOrNull()
        }
        fromLive = base != null
        val basePx = base ?: LutStore.referenceChart(pw, ph)
        before = Bitmap.createBitmap(basePx, pw, ph, Bitmap.Config.ARGB_8888)
        after = vm.graph.luts.preview(l.fileName, basePx, pw, ph)?.let { Bitmap.createBitmap(it, pw, ph, Bitmap.Config.ARGB_8888) }
    }
    Column(Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, top = 4.dp, bottom = 10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(t("Before") to before, t("After") to after).forEach { (label, b) ->
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(12.dp)).background(Color.Black)) {
                        b?.let { Image(it.asImageBitmap(), label, Modifier.fillMaxSize(), contentScale = ContentScale.Fit) }
                    }
                    Text(label, style = ScaiType.caption, color = ScaiColors.TextSecondary)
                }
            }
        }
        Text(t(if (fromLive) "Shown on the picture from the camera." else "Shown on SCAI's test chart because there is no picture from the camera."), style = ScaiType.caption, color = ScaiColors.TextTertiary)
        val domain = if (l.domainLow.all { it == 0f } && l.domainHigh.all { it == 1f }) "0–1"
            else l.domainLow.zip(l.domainHigh).joinToString(", ") { (a, b) -> String.format(Locale.US, "%.3g–%.3g", a, b) }
        listOf(
            t("Type") to "${l.kind} · ${l.size}" + if (l.kind == "3D") " (${l.size}³)" else "",
            t("Input range") to domain,
            t("Title in the file") to l.fileTitle.ifBlank { "–" },
            t("Stored as") to "${l.fileName} · ${fileSize(l.bytes)}",
            t("Imported") to if (l.importedAtMillis > 0) dateTime(l.importedAtMillis) else "–",
        ).forEach { (k, v) ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(k, style = ScaiType.caption, color = ScaiColors.TextTertiary, modifier = Modifier.width(110.dp))
                Text(v, style = ScaiType.caption, color = ScaiColors.TextPrimary, modifier = Modifier.weight(1f))
            }
        }
        Text(t("A .cube file does not say which picture profile it is made for. Pick a LUT made for the profile set on your camera."), style = ScaiType.caption, color = ScaiColors.TextTertiary)
    }
}

@Composable
private fun EditLutDialog(l: LutInfo, categories: List<String>, onSave: (String, String) -> Unit, onDismiss: () -> Unit) = GlassDialog(onDismiss, maxWidth = 420.dp) {
    var name by remember { mutableStateOf(l.title) }
    var cat by remember { mutableStateOf(l.category) }
    DialogTitle(t("Name and category"))
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(t("Name"), style = ScaiType.caption, color = ScaiColors.TextSecondary)
        GlassTextField(name, { name = it.take(LutStore.MAX_NAME) }, l.fileTitle.ifBlank { l.fileName })
    }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(t("Category"), style = ScaiType.caption, color = ScaiColors.TextSecondary)
        GlassTextField(cat, { cat = it.take(LutStore.MAX_NAME) }, t("For example S-Log3 or Creative"))
        if (categories.isNotEmpty()) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 4.dp)) { categories.forEach { c -> GlassChip(c, cat == c, { cat = c }) } }
    }
    Text(t("This changes only the name shown in SCAI."), style = ScaiType.caption, color = ScaiColors.TextTertiary)
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        GlassButton(t("Save"), { onSave(name, cat) }, Modifier.fillMaxWidth(), kind = ButtonKind.Primary)
        GlassButton(t("Cancel"), onDismiss, Modifier.fillMaxWidth(), kind = ButtonKind.Plain)
    }
}

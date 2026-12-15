package app.scai.ui.screens

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarBorder
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.unit.dp
import app.scai.core.analysis.LutInfo
import app.scai.core.analysis.LutStore
import app.scai.core.live.MonitorFrame
import app.scai.ui.AppViewModel
import app.scai.ui.components.GlassButton
import app.scai.ui.components.GlassChip
import app.scai.ui.components.GlassIconButton
import app.scai.ui.glass.GlassSurface
import app.scai.ui.glass.GlassTone
import app.scai.ui.t
import app.scai.ui.theme.ScaiColors
import app.scai.ui.theme.ScaiType
import java.text.DateFormat
import java.util.Date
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

    androidx.compose.ui.window.Dialog(onDismissRequest = onDismiss) {
        GlassSurface(Modifier.widthIn(max = 460.dp).fillMaxWidth(), shape = RoundedCornerShape(28.dp), tone = GlassTone.Thick) {
            Column(Modifier.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(t("LUT library"), style = ScaiType.title, color = ScaiColors.TextPrimary, modifier = Modifier.weight(1f))
                    // Import from here too (same validated import as the Colour section; the picked file is only read).
                    val importer = androidx.activity.compose.rememberLauncherForActivityResult(
                        androidx.activity.result.contract.ActivityResultContracts.OpenDocument()) { uri -> uri?.let { vm.importLut(it) } }
                    GlassIconButton(Icons.Rounded.Add, t("Import LUT"), { importer.launch(arrayOf("*/*")) }, size = 34.dp)
                    Spacer(Modifier.width(6.dp))
                    GlassIconButton(Icons.Rounded.Close, t("Close"), onDismiss, size = 34.dp)
                }
                Spacer(Modifier.height(8.dp))
                TextInput(query, { query = it }, t("Search LUTs"), Icons.Rounded.Search)
                Spacer(Modifier.height(8.dp))
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    GlassChip(t("All"), category == null && !favoritesOnly, { category = null; favoritesOnly = false })
                    GlassChip(t("Favourites"), favoritesOnly, { favoritesOnly = !favoritesOnly })
                    categories.forEach { c -> GlassChip(c, category == c, { category = if (category == c) null else c }) }
                }
                Spacer(Modifier.height(8.dp))
                Column(Modifier.heightIn(max = 380.dp).verticalScroll(rememberScrollState())) {
                    if (shown.isEmpty()) Text(t(if (luts.isEmpty()) "No LUTs imported yet." else "No LUT matches."), style = ScaiType.caption,
                        color = ScaiColors.TextTertiary, modifier = Modifier.padding(vertical = 12.dp))
                    shown.forEach { l ->
                        Row(Modifier.fillMaxWidth().clickable { vm.graph.settings.updateMonitor { it.copy(lutFile = l.fileName, lutEnabled = true) } }.padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            Icon(if (l.favorite) Icons.Rounded.Star else Icons.Rounded.StarBorder, t("Favourite"),
                                Modifier.size(22.dp).clickable { vm.setLutFavorite(l.fileName, !l.favorite) }, tint = if (l.favorite) ScaiColors.Warn else ScaiColors.TextTertiary)
                            Spacer(Modifier.width(10.dp))
                            Column(Modifier.weight(1f)) {
                                Text(l.title, style = ScaiType.body, color = if (l.fileName == active) ScaiColors.Accent else ScaiColors.TextPrimary, maxLines = 1)
                                Text(listOfNotNull("${l.kind} ${l.size}", l.category.ifBlank { null }, if (l.fileName == active) t("in use") else null).joinToString(" · "),
                                    style = ScaiType.caption, color = ScaiColors.TextTertiary, maxLines = 1)
                            }
                            GlassIconButton(Icons.Rounded.Info, t("LUT information"), { details = if (details == l.fileName) null else l.fileName }, size = 34.dp, active = details == l.fileName)
                            GlassIconButton(Icons.Rounded.Edit, t("Rename"), { editing = l }, size = 34.dp)
                            GlassIconButton(Icons.Rounded.Delete, t("Delete LUT"), { deleting = l }, size = 34.dp)
                        }
                        if (details == l.fileName) LutDetails(vm, l, frameState)
                    }
                }
                Text(t("LUTs are validated when imported and stored only on this phone. Deleting removes SCAI's copy, not the file you imported from."),
                    style = ScaiType.caption, color = ScaiColors.TextTertiary, modifier = Modifier.padding(top = 6.dp))
            }
        }
    }
    editing?.let { l -> EditLutDialog(l, categories, onSave = { name, cat -> vm.renameLut(l.fileName, name); vm.setLutCategory(l.fileName, cat); editing = null }, onDismiss = { editing = null }) }
    deleting?.let { l ->
        androidx.compose.ui.window.Dialog(onDismissRequest = { deleting = null }) {
            GlassSurface(Modifier.widthIn(max = 380.dp).fillMaxWidth(), shape = RoundedCornerShape(26.dp), tone = GlassTone.Thick) {
                Column(Modifier.padding(16.dp)) {
                    Text(t("Delete this LUT?"), style = ScaiType.title, color = ScaiColors.TextPrimary)
                    Spacer(Modifier.height(6.dp))
                    Text(l.title, style = ScaiType.body, color = ScaiColors.TextSecondary)
                    Spacer(Modifier.height(6.dp))
                    Text(t("SCAI's copy is removed from this phone. The file you imported from is not changed."), style = ScaiType.caption, color = ScaiColors.TextTertiary)
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        GlassButton(t("Cancel"), { deleting = null }, modifier = Modifier.weight(1f))
                        GlassButton(t("Delete"), { vm.deleteLut(l.fileName); deleting = null }, modifier = Modifier.weight(1f), tint = ScaiColors.Rec)
                    }
                }
            }
        }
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
    Column(Modifier.fillMaxWidth().padding(start = 32.dp, bottom = 8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(t("Before") to before, t("After") to after).forEach { (label, b) ->
                Column(Modifier.weight(1f)) {
                    Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(RoundedCornerShape(8.dp)).background(Color.Black)) {
                        b?.let { Image(it.asImageBitmap(), label, Modifier.fillMaxSize(), contentScale = androidx.compose.ui.layout.ContentScale.Fit) }
                    }
                    Text(label, style = ScaiType.caption, color = ScaiColors.TextTertiary)
                }
            }
        }
        Text(t(if (fromLive) "Preview on the current live view frame" else "Preview on SCAI's reference chart (no live view frame)"), style = ScaiType.caption, color = ScaiColors.TextTertiary)
        Spacer(Modifier.height(4.dp))
        val domain = if (l.domainLow.all { it == 0f } && l.domainHigh.all { it == 1f }) "0–1"
            else l.domainLow.zip(l.domainHigh).joinToString(", ") { (a, b) -> String.format(Locale.US, "%.3g–%.3g", a, b) }
        listOf(
            t("Type") to "${l.kind} · ${l.size}" + if (l.kind == "3D") " (${l.size}³)" else "",
            t("Input range") to domain,
            t("Title in file") to l.fileTitle.ifBlank { "–" },
            t("Stored file") to "${l.fileName} · " + if (l.bytes < 1024) "${l.bytes} B" else "${l.bytes / 1024} KB",
            t("Imported") to if (l.importedAtMillis > 0) DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date(l.importedAtMillis)) else "–",
        ).forEach { (k, v) ->
            Row { Text("$k: ", style = ScaiType.caption, color = ScaiColors.TextTertiary); Text(v, style = ScaiType.caption, color = ScaiColors.TextSecondary) }
        }
        Text(t("A .cube file does not record which camera colour space or gamma it expects. Choose LUTs made for the picture profile the camera is set to."),
            style = ScaiType.caption, color = ScaiColors.TextTertiary, modifier = Modifier.padding(top = 4.dp))
    }
}

@Composable
private fun EditLutDialog(l: LutInfo, categories: List<String>, onSave: (String, String) -> Unit, onDismiss: () -> Unit) {
    var name by remember { mutableStateOf(l.title) }
    var cat by remember { mutableStateOf(l.category) }
    androidx.compose.ui.window.Dialog(onDismissRequest = onDismiss) {
        GlassSurface(Modifier.widthIn(max = 400.dp).fillMaxWidth(), shape = RoundedCornerShape(26.dp), tone = GlassTone.Thick) {
            Column(Modifier.padding(16.dp)) {
                Text(t("Rename and organise"), style = ScaiType.title, color = ScaiColors.TextPrimary)
                Spacer(Modifier.height(10.dp))
                Text(t("Name"), style = ScaiType.label, color = ScaiColors.TextTertiary)
                TextInput(name, { name = it.take(LutStore.MAX_NAME) }, l.fileTitle.ifBlank { l.fileName })
                Spacer(Modifier.height(8.dp))
                Text(t("Category"), style = ScaiType.label, color = ScaiColors.TextTertiary)
                TextInput(cat, { cat = it.take(LutStore.MAX_NAME) }, t("e.g. S-Log3, Creative"))
                if (categories.isNotEmpty()) FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(top = 6.dp)) {
                    categories.forEach { c -> GlassChip(c, cat == c, { cat = c }) }
                }
                Text(t("Only the name shown in SCAI changes; the file itself is not modified."), style = ScaiType.caption, color = ScaiColors.TextTertiary, modifier = Modifier.padding(top = 8.dp))
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GlassButton(t("Cancel"), onDismiss, modifier = Modifier.weight(1f))
                    GlassButton(t("Save"), { onSave(name, cat) }, modifier = Modifier.weight(1f), prominent = true)
                }
            }
        }
    }
}

@Composable
internal fun TextInput(value: String, onChange: (String) -> Unit, hint: String, icon: androidx.compose.ui.graphics.vector.ImageVector? = null) {
    GlassSurface(Modifier.fillMaxWidth().height(44.dp), shape = RoundedCornerShape(22.dp), tone = GlassTone.Regular, elevation = 4.dp) {
        Row(Modifier.padding(horizontal = 14.dp).height(44.dp), verticalAlignment = Alignment.CenterVertically) {
            icon?.let { Icon(it, null, Modifier.size(18.dp), tint = ScaiColors.TextTertiary); Spacer(Modifier.width(8.dp)) }
            Box(Modifier.weight(1f)) {
                if (value.isEmpty()) Text(hint, style = ScaiType.body, color = ScaiColors.TextTertiary, maxLines = 1)
                BasicTextField(value, onChange, singleLine = true, textStyle = ScaiType.body.copy(color = ScaiColors.TextPrimary), cursorBrush = SolidColor(Color.White), modifier = Modifier.fillMaxWidth())
            }
            if (value.isNotEmpty()) Icon(Icons.Rounded.Close, t("Clear"), Modifier.size(18.dp).clickable { onChange("") }, tint = ScaiColors.TextSecondary)
        }
    }
}

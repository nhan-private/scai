package app.scai.ui.screens

import android.content.Intent
import android.net.Uri
import android.provider.Settings as AndroidSettings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.documentfile.provider.DocumentFile
import app.scai.BuildConfig
import app.scai.R
import app.scai.core.frames.Maker
import app.scai.settings.CameraSaveTarget
import app.scai.settings.FormatFilter
import app.scai.settings.InputProfile
import app.scai.settings.SignalFormat
import app.scai.settings.StorageDestination
import app.scai.settings.ThemeMode
import app.scai.settings.TransferSettings
import app.scai.settings.TransferSize
import app.scai.ui.AppViewModel
import app.scai.ui.ToastKind
import app.scai.ui.components.ConfirmDialog
import app.scai.ui.components.GlassCard
import app.scai.ui.components.GlassDialog
import app.scai.ui.components.GlassSegmented
import app.scai.ui.components.GlassTextField
import app.scai.ui.components.Hairline
import app.scai.ui.components.OptionPicker
import app.scai.ui.components.Page
import app.scai.ui.components.ScreenTitle
import app.scai.ui.components.SectionHeader
import app.scai.ui.components.SettingBlock
import app.scai.ui.components.SettingRow
import app.scai.ui.components.SheetHeader
import app.scai.ui.components.SliderRow
import app.scai.ui.components.ToggleRow
import app.scai.ui.components.UnavailableNote
import app.scai.ui.components.rise
import app.scai.ui.icons.GlassIcon
import app.scai.ui.icons.Glyph
import app.scai.ui.icons.IconShape
import app.scai.ui.t
import app.scai.ui.theme.ScaiColors
import app.scai.ui.theme.ScaiType
import app.scai.ui.theme.Tone

private enum class Pick { SAVE_TARGET, SIGNAL, PROFILE, LANGUAGE }

@Composable
fun SettingsScreen(vm: AppViewModel, bars: PaddingValues, onLanguageChanged: () -> Unit) {
    val s by vm.settings.collectAsState()
    val repo = vm.graph.settings
    val context = LocalContext.current
    var pick by rememberSaveable { mutableStateOf<Pick?>(null) }
    var restore by rememberSaveable { mutableStateOf(false) }
    var licences by rememberSaveable { mutableStateOf(false) }
    var makers by rememberSaveable { mutableStateOf(false) }
    val chooseFolder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri: Uri? ->
        if (uri != null) {
            runCatching { context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION) }
            val label = DocumentFile.fromTreeUri(context, uri)?.name ?: uri.lastPathSegment
            repo.updateTransfer { it.copy(folderUri = uri.toString(), folderLabel = label, destination = StorageDestination.FOLDER) }
        }
    }

    Page(bars) {
        ScreenTitle(t("Settings"), Modifier.rise(0))

        Column(Modifier.rise(1)) {
            SectionHeader(t("Appearance"))
            GlassCard {
                SettingBlock(null) { GlassSegmented(listOf(t("Automatic"), t("Dark"), t("Light")), s.ui.theme.ordinal, { i -> repo.updateUi { it.copy(theme = ThemeMode.entries[i]) } }) }
                SliderRow(t("Glass transparency"), s.ui.glassIntensity, 0f..1f, "${(s.ui.glassIntensity * 100).toInt()}%", { v -> repo.updateUi { it.copy(glassIntensity = v) } }, enabled = !s.ui.reduceTransparency)
                Hairline()
                ToggleRow(t("Reduce transparency"), s.ui.reduceTransparency, { v -> repo.updateUi { it.copy(reduceTransparency = v) } }, t("Solid backgrounds, easier to read"), Glyph.Layers, Tone.Violet)
                Hairline()
                ToggleRow(t("Reduce motion"), s.ui.reduceMotion, { v -> repo.updateUi { it.copy(reduceMotion = v) } }, t("Also follows “Remove animations” in Android settings"), Glyph.Accessibility, Tone.Green)
                Hairline()
                SettingRow(t("Language"), when (s.language) { "vi" -> "Tiếng Việt"; "en" -> "English"; else -> t("Same as the phone") }, Glyph.Globe, Tone.Blue, onClick = { pick = Pick.LANGUAGE })
            }
        }

        Column(Modifier.rise(2)) {
            SectionHeader(t("Saving to this phone"))
            SavingCard(vm, s.transfer) { pick = Pick.SAVE_TARGET }
            SectionHeader(t("Where files go"))
            DestinationCard(vm, s.transfer) { chooseFolder.launch(null) }
        }

        Column(Modifier.rise(3)) {
            SectionHeader(t("Shooting"))
            GlassCard {
                ToggleRow(t("Focus before each shot"), s.ui.halfPressBeforeCapture, { v -> repo.updateUi { it.copy(halfPressBeforeCapture = v) } }, t("Half-presses the shutter first, on Wi-Fi connections"), Glyph.Focus, Tone.Teal)
                Hairline()
                ToggleRow(t("Keep the screen on"), s.ui.keepScreenOn, { v -> repo.updateUi { it.copy(keepScreenOn = v) } }, t("While SCAI is open"), Glyph.Sun, Tone.Orange)
                Hairline()
                ToggleRow(t("Vibrate on touch"), s.ui.haptics, { v -> repo.updateUi { it.copy(haptics = v) } }, icon = Glyph.Vibration, tone = Tone.Violet)
            }

            SectionHeader(t("Live View"))
            GlassCard {
                SettingBlock(t("Detail for monitoring tools"), t("A higher number is sharper but uses more battery. Scopes always measure the picture you see.")) {
                    val widths = listOf(640, 960, 1280)
                    GlassSegmented(widths.map { "$it px" }, widths.indexOf(s.processingWidth).coerceAtLeast(0), { i -> repo.setProcessingWidth(widths[i]) })
                }
                Hairline()
                SettingRow(t("Picture profile on the camera"), profileName(s.monitor.profile), Glyph.Lut, Tone.Violet, onClick = { pick = Pick.PROFILE })
                Hairline()
                SettingRow(t("USB video signal"), t(signalName(s.monitor.signal)), Glyph.Source, Tone.Teal, onClick = { pick = Pick.SIGNAL })
                Hairline()
                SliderRow(t("Zebra level"), s.monitor.zebraLevel.toFloat(), 70f..100f, "${s.monitor.zebraLevel}%", { v -> repo.updateMonitor { it.copy(zebraLevel = v.toInt()) } })
                SliderRow(t("Peaking sensitivity"), s.monitor.peakingSensitivity, 0f..1f, "${(s.monitor.peakingSensitivity * 100).toInt()}%", { v -> repo.updateMonitor { it.copy(peakingSensitivity = v) } })
                Hairline()
                SettingRow(t("Reset monitoring tools"), null, Glyph.Restore, Tone.Neutral, onClick = { restore = true })
            }

            SectionHeader(t("Connection"))
            GlassCard {
                ToggleRow(t("Newest Sony protocol"), s.newestProtocol, { v -> repo.setNewestProtocol(v) },
                    t("Cameras from 2020 on need it to show all their settings. Turn it off only if the camera connects but does not work properly. Applies from the next connection."), Glyph.Connect, Tone.Blue)
            }

            SectionHeader(t("Photo frames"))
            GlassCard {
                ToggleRow(t("Load Sony's product pictures"), s.gearPictures, { v -> repo.setGearPictures(v) },
                    t("Pictures of cameras and lenses come from %s, stay on this phone and are for private use only.", Maker.SONY.site), Glyph.Camera, Tone.Violet)
                Hairline()
                ToggleRow(t("Load pictures of other lenses"), s.makerPictures, { v -> if (v) makers = true else repo.setMakerPictures(false) }, t("SIGMA, TAMRON, VILTROX, ZEISS and ARRI, each from its own site."), Glyph.Aperture, Tone.Blue)
                Hairline()
                SettingRow(t("Delete the product pictures"), t("They are loaded again when a frame needs them."), Glyph.Trash, Tone.Red, onClick = { vm.graph.frames.pictures.forgetFetched(); vm.toast("Pictures deleted", ToastKind.DONE) })
            }

            SectionHeader(t("About SCAI"))
            GlassCard {
                AboutHead()
                Hairline()
                SettingRow(t("App permissions"), t("Open Android settings"), Glyph.Shield, Tone.Green, onClick = {
                    context.startActivity(Intent(AndroidSettings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}")))
                })
                Hairline()
                SettingRow(t("Copyright and licences"), t("SCAI, trademarks, typeface and libraries"), Glyph.Book, Tone.Violet, onClick = { licences = true })
            }
            UnavailableNote(t("SCAI is an independent app, not made by Sony. This version has not been tested with a real camera yet."), Modifier.padding(top = 12.dp), Glyph.Info)
        }
    }

    when (pick) {
        Pick.SAVE_TARGET -> OptionPicker(t("Where the camera saves files"), CameraSaveTarget.entries.map { it.name to t(saveTargetName(it)) }, s.transfer.cameraSaveTarget.name,
            { k -> repo.updateTransfer { it.copy(cameraSaveTarget = CameraSaveTarget.valueOf(k)) }; pick = null }, { pick = null })
        Pick.SIGNAL -> OptionPicker(t("USB video signal"), SignalFormat.entries.map { it.name to t(signalName(it)) }, s.monitor.signal.name,
            { k -> repo.updateMonitor { it.copy(signal = SignalFormat.valueOf(k)) }; pick = null }, { pick = null })
        Pick.PROFILE -> OptionPicker(t("Picture profile on the camera"), InputProfile.entries.map { it.name to profileName(it) }, s.monitor.profile.name,
            { k -> repo.updateMonitor { it.copy(profile = InputProfile.valueOf(k)) }; pick = null }, { pick = null })
        Pick.LANGUAGE -> OptionPicker(t("Language"), listOf("system" to t("Same as the phone"), "vi" to "Tiếng Việt", "en" to "English"), s.language ?: "system", { k ->
            pick = null
            repo.setLanguage(if (k == "system") null else k)
            onLanguageChanged()
        }, { pick = null })
        null -> {}
    }
    if (makers) MakerPicturesDialog({ makers = false }) { makers = false; repo.setMakerPictures(true) }
    if (restore) ConfirmDialog(Glyph.Restore, t("Reset monitoring tools?"), t("Zebra, peaking, scopes and guides go back to their defaults. Your LUTs stay."), t("Reset"),
        { repo.restoreMonitorDefaults(); restore = false; vm.toast("Monitoring tools reset", ToastKind.DONE) }, { restore = false }, danger = false, dismiss = t("Cancel"))
    if (licences) Licences { licences = false }
}

internal fun signalName(f: SignalFormat) = when (f) { SignalFormat.Auto -> "Automatic"; SignalFormat.Bt709Legal -> "BT.709 · 16–235"; SignalFormat.Bt709Full -> "BT.709 · 0–255"; SignalFormat.Bt601Full -> "BT.601 · 0–255" }
internal fun profileName(p: InputProfile) = when (p) { InputProfile.Rec709 -> "Rec.709"; InputProfile.SLog3 -> "S-Log3 → Rec.709"; InputProfile.Hlg -> "HLG → Rec.709" }
private fun saveTargetName(t: CameraSaveTarget) = when (t) { CameraSaveTarget.PHONE_AND_CARD -> "Phone and memory card"; CameraSaveTarget.PHONE_ONLY -> "Phone only" }

@Composable
private fun SavingCard(vm: AppViewModel, tr: TransferSettings, onSaveTarget: () -> Unit) = GlassCard {
    val repo = vm.graph.settings
    ToggleRow(t("Save right after shooting"), tr.autoTransfer, { v -> repo.updateTransfer { it.copy(autoTransfer = v) } }, t("New files go straight to this phone"), Glyph.Sync, Tone.Green)
    Hairline()
    ToggleRow(t("Save over Wi-Fi"), tr.overWifi, { v -> repo.updateTransfer { it.copy(overWifi = v) } }, icon = Glyph.Wifi, tone = Tone.Teal, enabled = tr.autoTransfer)
    Hairline()
    ToggleRow(t("Save over USB"), tr.overUsb, { v -> repo.updateTransfer { it.copy(overUsb = v) } }, icon = Glyph.Usb, tone = Tone.Blue, enabled = tr.autoTransfer)
    Hairline()
    ToggleRow(t("Save movies"), tr.transferVideos, { v -> repo.updateTransfer { it.copy(transferVideos = v) } }, t("Original files, never re-encoded"), Glyph.Video, Tone.Red)
    Hairline()
    ToggleRow(t("Copy new files from the card"), tr.autoImportNewCardFiles, { v -> repo.updateTransfer { it.copy(autoImportNewCardFiles = v) } }, t("When the camera is connected in MTP mode"), Glyph.Card, Tone.Orange)
    Hairline()
    SettingBlock(t("Photo files to save")) {
        GlassSegmented(listOf("RAW + JPEG", "JPEG", "RAW"), tr.formatFilter.ordinal, { i -> repo.updateTransfer { it.copy(formatFilter = FormatFilter.entries[i]) } })
    }
    val small = tr.size == TransferSize.OPTIMIZED_PREVIEW
    SettingBlock(t("Photo size"), t(if (small) "Saves a JPEG copy 2048 px wide, named _preview. RAW files and originals stay on the memory card." else "Saves the exact file from the camera, at full size and quality. SCAI sets Save Image Size on the camera to Original."),
        noteColor = if (small) ScaiColors.Warn else ScaiColors.TextTertiary) {
        GlassSegmented(listOf(t("Original file"), t("Small copy")), tr.size.ordinal, { i -> repo.updateTransfer { it.copy(size = TransferSize.entries[i]) } })
    }
    Hairline()
    SettingRow(t("Where the camera saves files"), t(saveTargetName(tr.cameraSaveTarget)), Glyph.Camera, Tone.Violet, onClick = onSaveTarget)
    Hairline()
    SliderRow(t("Retries when a file fails"), tr.maxRetries.toFloat(), 0f..6f, tr.maxRetries.toString(), { v -> repo.updateTransfer { it.copy(maxRetries = v.toInt()) } }, steps = 5)
    Hairline()
    ToggleRow(t("Pause all transfers"), tr.paused, { v -> vm.graph.transfers.setPaused(v) }, icon = Glyph.Pause, tone = Tone.Neutral)
}

@Composable
private fun DestinationCard(vm: AppViewModel, tr: TransferSettings, onChooseFolder: () -> Unit) = GlassCard {
    val repo = vm.graph.settings
    SettingBlock(null, t(when (tr.destination) {
        StorageDestination.GALLERY -> "Shown in Google Photos and other gallery apps, and in the SCAI library."
        StorageDestination.SCAI_PRIVATE -> "Only SCAI can open these files. Android deletes them if you uninstall SCAI."
        StorageDestination.FOLDER -> "Saved in the folder you choose, such as an SD card or a USB drive."
    })) {
        GlassSegmented(listOf(t("Gallery"), t("Only in SCAI"), t("Folder")), tr.destination.ordinal, { i ->
            if (StorageDestination.entries[i] == StorageDestination.FOLDER && tr.folderUri == null) onChooseFolder()
            else repo.updateTransfer { it.copy(destination = StorageDestination.entries[i]) }
        })
    }
    if (tr.destination == StorageDestination.GALLERY) SettingBlock(t("Album name")) {
        var name by remember(tr.albumName) { mutableStateOf(tr.albumName) }
        GlassTextField(name, { name = it; if (it.isNotBlank()) repo.updateTransfer { old -> old.copy(albumName = it.trim()) } }, "SCAI", icon = Glyph.Library)
    }
    if (tr.destination == StorageDestination.FOLDER) {
        Hairline()
        SettingRow(tr.folderLabel ?: t("No folder chosen"), t("Choose another folder"), Glyph.Folder, Tone.Orange, onClick = onChooseFolder)
    }
    if (tr.destination != StorageDestination.SCAI_PRIVATE) {
        Hairline()
        ToggleRow(t("One folder per day"), tr.organizeByDate, { v -> repo.updateTransfer { it.copy(organizeByDate = v) } }, t("Named by shooting date, such as 2026-01-31"), Glyph.Calendar, Tone.Red)
    }
}

/** What this is and whose it is. */
@Composable
private fun AboutHead() = Row(Modifier.fillMaxWidth().padding(16.dp).semantics(mergeDescendants = true) {}, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(15.dp)) {
    GlassIcon(Glyph.Logo, size = 58.dp, shape = IconShape.Vivid)
    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text("SCAI", style = ScaiType.title, color = ScaiColors.TextPrimary)
        Text(t("Version %s", "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})"), style = ScaiType.caption, color = ScaiColors.TextTertiary)
        Text(stringResource(R.string.copyright), style = ScaiType.headline, color = ScaiColors.TextPrimary)
    }
}

/** SCAI belongs to its owner; the names of the cameras and the open-source parts do not, so each is said on its own. */
@Composable
private fun Licences(onDismiss: () -> Unit) = GlassDialog(onDismiss, maxWidth = 520.dp) {
    val context = LocalContext.current
    val texts = remember { listOf(R.raw.inter_license, R.raw.frame_fonts_license).map { id -> context.resources.openRawResource(id).bufferedReader().use { it.readText() } } }
    @Composable fun Part(title: String, vararg lines: String) = Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(title, Modifier.semantics { heading() }, style = ScaiType.headline, color = ScaiColors.TextPrimary)
        lines.forEach { Text(it, style = ScaiType.body, color = ScaiColors.TextSecondary) }
    }
    SheetHeader(t("Copyright and licences"), onDismiss)
    Part("SCAI", stringResource(R.string.copyright) + ". " + t("All rights reserved."), t("Trần Đắc Nhân is the author and owner of the app, its interface and its icons."))
    Part(t("Trademarks"), t("Sony and the names of its cameras and lenses are trademarks of Sony. SCAI is an independent app, not made or endorsed by Sony."),
        t("ZEISS and the names of its lenses are trademarks of Carl Zeiss AG. The marks in the photo frames only say which camera and lens took the photo."))
    Part(t("Open-source parts"), t("AndroidX and Jetpack Compose, Kotlin and kotlinx.coroutines: Apache License 2.0."), t("Inter typeface: SIL Open Font License 1.1."),
        t("Typefaces of the photo frames: SIL Open Font License 1.1."))
    texts.forEach { Text(it, style = ScaiType.caption, color = ScaiColors.TextTertiary) }
}

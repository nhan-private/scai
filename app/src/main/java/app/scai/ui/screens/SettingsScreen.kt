package app.scai.ui.screens

import android.content.Intent
import android.net.Uri
import android.provider.Settings as AndroidSettings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Accessibility
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.CloudSync
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material.icons.rounded.Restore
import androidx.compose.material.icons.rounded.SdCard
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material.icons.rounded.Videocam
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.documentfile.provider.DocumentFile
import app.scai.BuildConfig
import app.scai.settings.CameraSaveTarget
import app.scai.settings.FormatFilter
import app.scai.settings.InputProfile
import app.scai.settings.SignalFormat
import app.scai.settings.StorageDestination
import app.scai.settings.TransferSize
import app.scai.ui.AppViewModel
import app.scai.ui.components.GlassButton
import app.scai.ui.components.GlassCard
import app.scai.ui.components.GlassSegmented
import app.scai.ui.components.Hairline
import app.scai.ui.components.OptionPicker
import app.scai.ui.components.SectionHeader
import app.scai.ui.components.SettingRow
import app.scai.ui.components.SliderRow
import app.scai.ui.components.ToggleRow
import app.scai.ui.components.UnavailableNote
import app.scai.ui.glass.GlassSurface
import app.scai.ui.glass.GlassTone
import app.scai.ui.t
import app.scai.ui.theme.ScaiColors
import app.scai.ui.theme.ScaiType

@Composable
fun SettingsScreen(vm: AppViewModel, contentPadding: Modifier, onLanguageChanged: () -> Unit) {
    val s by vm.settings.collectAsState()
    val repo = vm.graph.settings
    val tr = s.transfer
    val context = LocalContext.current
    var picker by remember { mutableStateOf<String?>(null) }
    val folderLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri: Uri? ->
        if (uri != null) {
            runCatching { context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION) }
            val label = DocumentFile.fromTreeUri(context, uri)?.name ?: uri.lastPathSegment
            repo.updateTransfer { it.copy(folderUri = uri.toString(), folderLabel = label, destination = StorageDestination.FOLDER) }
        }
    }

    LazyColumn(Modifier.fillMaxSize().then(contentPadding).wrapContentWidth().widthIn(max = 820.dp), contentPadding = PaddingValues(start = 14.dp, end = 14.dp, bottom = 40.dp)) {
        item {
            Text(t("Settings"), style = ScaiType.display, color = ScaiColors.TextPrimary, modifier = Modifier.windowInsetsPadding(WindowInsets.statusBars).padding(start = 4.dp, top = 8.dp))
        }
        // ---------------------------------------------------------- Auto Transfer
        item {
            SectionHeader(t("Auto Transfer"))
            GlassCard {
                ToggleRow(t("Transfer automatically after capture"), tr.autoTransfer, { v -> repo.updateTransfer { it.copy(autoTransfer = v) } },
                    t("Files the camera produces are saved straight to this phone"), Icons.Rounded.CloudSync)
                Hairline()
                ToggleRow(t("Over Wi-Fi"), tr.overWifi, { v -> repo.updateTransfer { it.copy(overWifi = v) } }, icon = Icons.Rounded.Wifi, enabled = tr.autoTransfer)
                Hairline()
                ToggleRow(t("Over USB"), tr.overUsb, { v -> repo.updateTransfer { it.copy(overUsb = v) } }, icon = Icons.Rounded.Usb, enabled = tr.autoTransfer)
                Hairline()
                Column(Modifier.padding(16.dp)) {
                    Text(t("File types"), style = ScaiType.body, color = ScaiColors.TextPrimary)
                    Spacer(Modifier.height(8.dp))
                    GlassSegmented(listOf(t("RAW + JPEG"), t("JPEG only"), t("RAW only")), tr.formatFilter.ordinal, { i -> repo.updateTransfer { it.copy(formatFilter = FormatFilter.entries[i]) } })
                    Spacer(Modifier.height(12.dp))
                    Text(t("Transfer size"), style = ScaiType.body, color = ScaiColors.TextPrimary)
                    Spacer(Modifier.height(8.dp))
                    GlassSegmented(listOf(t("Original file"), t("Optimized preview")), tr.size.ordinal, { i -> repo.updateTransfer { it.copy(size = TransferSize.entries[i]) } })
                    Text(t(if (tr.size == TransferSize.ORIGINAL) "Byte-for-byte originals at full resolution and quality." else "Saves a 2048 px JPEG copy with EXIF instead of the original (explicitly named _preview). RAW files are not kept in this mode; originals stay on the camera card."),
                        style = ScaiType.caption, color = if (tr.size == TransferSize.ORIGINAL) ScaiColors.TextTertiary else ScaiColors.Warn, modifier = Modifier.padding(top = 6.dp))
                }
                Hairline()
                ToggleRow(t("Transfer videos"), tr.transferVideos, { v -> repo.updateTransfer { it.copy(transferVideos = v) } }, t("Original movie files, never re-encoded"), Icons.Rounded.Videocam)
                Hairline()
                ToggleRow(t("Import new card files automatically"), tr.autoImportNewCardFiles, { v -> repo.updateTransfer { it.copy(autoImportNewCardFiles = v) } },
                    t("MTP mode: watches the card and imports new photos/videos"), Icons.Rounded.SdCard)
                Hairline()
                SettingRow(t("Camera save destination"), t(if (tr.cameraSaveTarget == CameraSaveTarget.PHONE_AND_CARD) "Phone + camera card (recommended: keeps a backup)" else "Phone only"),
                    Icons.Rounded.CameraAlt, onClick = { picker = "save" })
                Hairline()
                SliderRow(t("Automatic retries"), tr.maxRetries.toFloat(), 0f..6f, tr.maxRetries.toString(), { v -> repo.updateTransfer { it.copy(maxRetries = v.toInt()) } }, steps = 5)
                Hairline()
                ToggleRow(t("Pause transfer queue"), tr.paused, { v -> vm.graph.transfers.setPaused(v) })
            }
        }
        // ---------------------------------------------------------- Storage
        item {
            SectionHeader(t("Storage destination"))
            GlassCard {
                Column(Modifier.padding(16.dp)) {
                    GlassSegmented(listOf(t("Gallery"), t("SCAI private"), t("Folder")), tr.destination.ordinal, { i ->
                        if (StorageDestination.entries[i] == StorageDestination.FOLDER && tr.folderUri == null) folderLauncher.launch(null)
                        else repo.updateTransfer { it.copy(destination = StorageDestination.entries[i]) }
                    })
                    Spacer(Modifier.height(8.dp))
                    Text(t(when (tr.destination) {
                        StorageDestination.GALLERY -> "Visible in Google Photos and gallery apps (Pictures / Movies). Also shown in the SCAI Library."
                        StorageDestination.SCAI_PRIVATE -> "Kept in SCAI's own storage, hidden from gallery apps. Removed if SCAI is uninstalled."
                        StorageDestination.FOLDER -> "Saved into a folder you chose (SD card, USB drive or cloud folder via the system picker)."
                    }), style = ScaiType.caption, color = ScaiColors.TextTertiary)
                }
                if (tr.destination == StorageDestination.GALLERY) {
                    Hairline()
                    Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(t("Album folder"), style = ScaiType.body, color = ScaiColors.TextPrimary, modifier = Modifier.weight(1f))
                        var name by remember(tr.albumName) { mutableStateOf(tr.albumName) }
                        GlassSurface(Modifier.width(150.dp).height(40.dp), shape = RoundedCornerShape(12.dp), tone = GlassTone.Thick, elevation = 0.dp) {
                            Box(Modifier.fillMaxSize().padding(horizontal = 12.dp), contentAlignment = Alignment.CenterStart) {
                                BasicTextField(name, { name = it; if (it.isNotBlank()) repo.updateTransfer { s2 -> s2.copy(albumName = it.trim()) } }, singleLine = true,
                                    textStyle = ScaiType.body.copy(color = ScaiColors.TextPrimary), cursorBrush = SolidColor(Color.White))
                            }
                        }
                    }
                }
                if (tr.destination != StorageDestination.SCAI_PRIVATE) {
                    Hairline()
                    ToggleRow(t("Organise by date"), tr.organizeByDate, { v -> repo.updateTransfer { it.copy(organizeByDate = v) } },
                        t("One subfolder per day of capture (yyyy-MM-dd)"), Icons.Rounded.CalendarMonth)
                }
                Hairline()
                SettingRow(t("Chosen folder"), tr.folderLabel ?: t("None"), Icons.Rounded.Folder, onClick = { folderLauncher.launch(null) })
            }
        }
        // ---------------------------------------------------------- Monitoring
        item {
            SectionHeader(t("Monitoring"))
            GlassCard {
                Column(Modifier.padding(16.dp)) {
                    Text(t("Processing resolution"), style = ScaiType.body, color = ScaiColors.TextPrimary)
                    Spacer(Modifier.height(8.dp))
                    val opts = listOf(640, 960, 1280)
                    GlassSegmented(opts.map { "$it px" }, opts.indexOf(s.processingWidth).coerceAtLeast(0), { i -> repo.setProcessingWidth(opts[i]) })
                    Text(t("Higher is sharper but uses more power. Scopes always use the frame being shown."), style = ScaiType.caption, color = ScaiColors.TextTertiary, modifier = Modifier.padding(top = 6.dp))
                }
                Hairline()
                SettingRow(t("Signal format (video devices)"), t(when (s.monitor.signal) { SignalFormat.Auto -> "Automatic"; SignalFormat.Bt709Legal -> "BT.709 · legal 16–235"; SignalFormat.Bt709Full -> "BT.709 · full range"; SignalFormat.Bt601Full -> "BT.601 · full range" }),
                    onClick = { picker = "signal" })
                Hairline()
                SettingRow(t("Input profile"), when (s.monitor.profile) { InputProfile.Rec709 -> "Rec.709"; InputProfile.SLog3 -> "S-Log3 → Rec.709"; InputProfile.Hlg -> "HLG → Rec.709" }, onClick = { picker = "profile" })
                Hairline()
                SliderRow(t("Zebra level"), s.monitor.zebraLevel.toFloat(), 70f..105f, "${s.monitor.zebraLevel}%", { v -> repo.updateMonitor { it.copy(zebraLevel = v.toInt()) } })
                Hairline()
                SliderRow(t("Peaking sensitivity"), s.monitor.peakingSensitivity, 0f..1f, "${(s.monitor.peakingSensitivity * 100).toInt()}%", { v -> repo.updateMonitor { it.copy(peakingSensitivity = v) } })
                Hairline()
                SettingRow(t("Restore monitoring defaults"), null, Icons.Rounded.Restore, onClick = { repo.restoreMonitorDefaults(); vm.toast("Monitoring settings restored") })
            }
        }
        // ---------------------------------------------------------- Interface
        item {
            SectionHeader(t("Interface & accessibility"))
            GlassCard {
                SliderRow(t("Glass intensity"), s.ui.glassIntensity, 0f..1f, "${(s.ui.glassIntensity * 100).toInt()}%", { v -> repo.updateUi { it.copy(glassIntensity = v) } })
                Hairline()
                ToggleRow(t("Reduce transparency"), s.ui.reduceTransparency, { v -> repo.updateUi { it.copy(reduceTransparency = v) } }, t("Solid surfaces for maximum legibility"), Icons.Rounded.LightMode)
                Hairline()
                ToggleRow(t("Reduce motion"), s.ui.reduceMotion, { v -> repo.updateUi { it.copy(reduceMotion = v) } }, t("Also follows Android's \"Remove animations\""), Icons.Rounded.Accessibility)
                Hairline()
                ToggleRow(t("Haptic feedback"), s.ui.haptics, { v -> repo.updateUi { it.copy(haptics = v) } }, icon = Icons.Rounded.Vibration)
                Hairline()
                ToggleRow(t("Keep screen on while SCAI is open"), s.ui.keepScreenOn, { v -> repo.updateUi { it.copy(keepScreenOn = v) } }, icon = Icons.Rounded.AutoAwesome)
                Hairline()
                ToggleRow(t("Half-press before capture (Wi-Fi)"), s.ui.halfPressBeforeCapture, { v -> repo.updateUi { it.copy(halfPressBeforeCapture = v) } })
                Hairline()
                SettingRow(t("Language"), when (s.language) { "vi" -> "Tiếng Việt"; "en" -> "English"; else -> t("System default") }, Icons.Rounded.Language, onClick = { picker = "lang" })
            }
        }
        // ---------------------------------------------------------- Application
        item {
            SectionHeader(t("Application"))
            GlassCard {
                SettingRow(t("App version"), "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}) · ${BuildConfig.APPLICATION_ID}", Icons.Rounded.Info)
                Hairline()
                SettingRow(t("Permissions"), t("Open Android app settings"), Icons.Rounded.Security, onClick = {
                    context.startActivity(Intent(AndroidSettings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}")))
                })
                Hairline()
                SettingRow(t("SCAI Library"), t("%d items saved through SCAI this session", vm.transferSummary.collectAsState().value.savedThisSession), Icons.Rounded.PhotoLibrary)
            }
            Spacer(Modifier.height(10.dp))
            UnavailableNote(t("Remote control, transfer and monitoring follow Sony's documented and community-documented protocols. This build has not yet been validated with physical cameras — see the compatibility list in Connect → Info."))
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.Center, modifier = Modifier.fillMaxWidth()) {
                Text("SCAI · Sony camera companion", style = ScaiType.caption, color = ScaiColors.TextTertiary)
            }
        }
    }

    when (picker) {
        "save" -> OptionPicker(t("Camera save destination"), listOf(CameraSaveTarget.PHONE_AND_CARD.name to t("Phone + camera card"), CameraSaveTarget.PHONE_ONLY.name to t("Phone only")),
            tr.cameraSaveTarget.name, { k -> repo.updateTransfer { it.copy(cameraSaveTarget = CameraSaveTarget.valueOf(k)) }; picker = null }, { picker = null })
        "signal" -> OptionPicker(t("Signal format"), SignalFormat.entries.map { it.name to t(when (it) { SignalFormat.Auto -> "Automatic"; SignalFormat.Bt709Legal -> "BT.709 · legal 16–235"; SignalFormat.Bt709Full -> "BT.709 · full range"; SignalFormat.Bt601Full -> "BT.601 · full range" }) },
            s.monitor.signal.name, { k -> repo.updateMonitor { it.copy(signal = SignalFormat.valueOf(k)) }; picker = null }, { picker = null })
        "profile" -> OptionPicker(t("Input profile"), listOf("Rec709" to "Rec.709", "SLog3" to "S-Log3 → Rec.709", "Hlg" to "HLG → Rec.709"), s.monitor.profile.name,
            { k -> repo.updateMonitor { it.copy(profile = InputProfile.valueOf(k)) }; picker = null }, { picker = null })
        "lang" -> OptionPicker(t("Language"), listOf("system" to t("System default"), "en" to "English", "vi" to "Tiếng Việt"), s.language ?: "system", { k ->
            picker = null
            repo.setLanguage(if (k == "system") null else k)
            onLanguageChanged()
        }, { picker = null })
    }
}

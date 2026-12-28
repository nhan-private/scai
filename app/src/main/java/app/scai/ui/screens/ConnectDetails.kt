package app.scai.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.scai.BuildConfig
import app.scai.ScaiApplication
import app.scai.core.camera.Verification
import app.scai.core.compat.CameraDatabase
import app.scai.core.compat.CameraModel
import app.scai.core.compat.CompatibilityRegistry
import app.scai.core.compat.Conn
import app.scai.core.compat.Support
import app.scai.core.log.ReportFile
import app.scai.core.camera.LensInfo
import app.scai.ui.AppViewModel
import app.scai.ui.FACTS
import app.scai.ui.ToastKind
import app.scai.ui.components.Chevron
import app.scai.ui.components.GlassButton
import app.scai.ui.components.GlassCard
import app.scai.ui.components.GlassDialog
import app.scai.ui.components.GlassIconButton
import app.scai.ui.components.GlassSegmented
import app.scai.ui.components.GlassTextField
import app.scai.ui.components.Hairline
import app.scai.ui.components.SectionHeader
import app.scai.ui.components.SettingRow
import app.scai.ui.components.SheetHeader
import app.scai.ui.components.StatusPill
import app.scai.ui.components.UnavailableNote
import app.scai.ui.decimal
import app.scai.ui.glass.well
import app.scai.ui.icons.Glyph
import app.scai.ui.t
import app.scai.ui.theme.ScaiColors
import app.scai.ui.theme.ScaiType
import app.scai.ui.theme.Tokens
import app.scai.ui.theme.Tone
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

// ------------------------------------------------------------------------------------------------ setup guide

/** Steps to prepare the camera, with menu names exactly as the camera shows them. */
@Composable
internal fun SetupGuide(initial: Int, onDismiss: () -> Unit) {
    var page by rememberSaveable { mutableIntStateOf(initial) }
    GlassDialog(onDismiss, maxWidth = 500.dp) {
        SheetHeader(t("Set up the camera"), onDismiss)
        GlassSegmented(listOf("USB-C", "Wi-Fi", "Bluetooth"), page, { page = it })
        when (page) {
            0 -> {
                Steps(
                    t("Use a USB-C cable that carries data, plugged straight into the phone."),
                    t("On the camera, open MENU → Setup → USB → USB Connection Mode and choose what you need:"),
                )
                GlassCard {
                    SettingRow("Remote Shooting", t("Control the camera, shoot, and save photos to this phone. Older cameras call it PC Remote."), Glyph.Sliders, Tone.Blue)
                    Hairline(); SettingRow("MTP", t("Copy files from the memory card."), Glyph.Card, Tone.Orange)
                    Hairline(); SettingRow("USB Streaming", t("Send the picture to this phone as video."), Glyph.Video, Tone.Red)
                }
                Steps(t("Open SCAI and plug in the cable. When Android asks whether SCAI may access the camera, tick “Always open SCAI” and choose OK. From then on, plugging in is enough."), from = 3)
                UnavailableNote(t("The phone does not see the camera? If the phone's settings have an OTG switch, turn it on. With some cables you also have to open MENU → Setup → USB on the camera and turn off USB Power Supply; this spares the phone's battery too."), icon = Glyph.Usb)
            }
            1 -> {
                Steps(
                    t("On the camera, open MENU → Network → Cnct./Remote Sht. → Remote Shoot Function and turn on Remote Shooting. Older cameras: choose Ctrl w/ Smartphone."),
                    t("On the FX30 and other recent cameras, also open MENU → Network → Network Option → Access Authen. Settings, turn Access Authen. off, then pair once (Remote Shoot Function → Pairing)."),
                    t("Put the phone and the camera on the same network: on the camera, open MENU → Network → Wi-Fi and turn on Wi-Fi Connect. Or join the Wi-Fi the camera creates: Remote Shoot Function → Wi-Fi Direct Info. shows its name and password."),
                    t("Come back to SCAI and choose Find camera."),
                )
                UnavailableNote(t("The Wi-Fi the camera creates uses 2.4 GHz until you change it. 5 GHz is faster and steadier: on the camera, open MENU → Network → Wi-Fi → Wi-Fi Frequency Band."), icon = Glyph.Speed)
                UnavailableNote(t("No Wi-Fi nearby? Turn on this phone's hotspot and let the camera join it: on the camera, open MENU → Network → Wi-Fi → Access Point Set."), icon = Glyph.Wifi)
                UnavailableNote(t("With Access Authen. off the connection is not encrypted. Use it only on a network you trust, or use a USB-C cable."), icon = Glyph.Shield)
            }
            else -> {
                Steps(
                    t("On the camera, open MENU → Network → Bluetooth, then turn on Bluetooth Function and Bluetooth Rmt Ctrl."),
                    t("Choose Pairing on the camera."),
                    t("In SCAI, open Connect → Bluetooth and choose Scan."),
                )
                UnavailableNote(t("Bluetooth is only a remote button. It carries no picture, photos or settings."), icon = Glyph.Info)
            }
        }
    }
}

@Composable
private fun Steps(vararg steps: String, from: Int = 1) = Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
    steps.forEachIndexed { i, s ->
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("${from + i}", style = ScaiType.headline, color = ScaiColors.Accent, modifier = Modifier.width(14.dp))
            Text(s, style = ScaiType.body, color = ScaiColors.TextSecondary)
        }
    }
}

// ------------------------------------------------------------------------------------------------ technical details

@Composable
internal fun DetailsSection(vm: AppViewModel) {
    val log by vm.graph.connection.diagnostics.collectAsState()
    val session by vm.session.collectAsState()
    val props by vm.props.collectAsState()
    val live by vm.liveViewStatus.collectAsState()
    val reconnects by vm.graph.connection.reconnectCount.collectAsState()
    val context = LocalContext.current
    var crash by remember { mutableStateOf(ScaiApplication.lastCrash(context)) }
    var models by rememberSaveable { mutableStateOf(false) }
    val report = { vm.graph.diagnosticsReport() + (crash?.let { "\n--- last crash ---\n$it" } ?: "") }

    crash?.let { text ->
        SectionHeader(t("Last run"))
        GlassCard {
            SettingRow(t("SCAI stopped unexpectedly"), text.lineSequence().drop(2).firstOrNull()?.take(160), Glyph.Bug, Tone.Red) {
                GlassButton(t("Hide"), { ScaiApplication.clearCrash(context); crash = null })
            }
        }
    }
    val scope = rememberCoroutineScope()
    val notSaved = { vm.toast("The report could not be saved. Try sharing it instead.", ToastKind.PROBLEM) }
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/plain")) { uri ->
        if (uri != null) scope.launch {
            val ok = withContext(Dispatchers.IO) { runCatching { context.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(report().toByteArray()) } }.isSuccess }
            if (ok) vm.toast("Report saved", ToastKind.DONE) else notSaved()
        }
    }
    SectionHeader(t("Diagnostic report")) {
        GlassIconButton(Glyph.Copy, t("Copy report"), {
            val text = report()
            context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("SCAI diagnostics", text.take(ReportFile.MAX_COPIED)))
            if (text.length <= ReportFile.MAX_COPIED) vm.toast("Report copied", ToastKind.DONE)
            else vm.toast("The report is long, so only its first part was copied. Save or share it to send everything.", ToastKind.INFO)
        }, size = 36.dp)
        GlassIconButton(Glyph.Download, t("Save report"), { runCatching { save.launch(ReportFile.name()) }.onFailure { notSaved() } }, size = 36.dp)
        GlassIconButton(Glyph.Share, t("Share report"), {
            scope.launch {
                val send = withContext(Dispatchers.IO) { runCatching { ReportFile.shareIntent(context, report()) } }
                send.mapCatching { context.startActivity(Intent.createChooser(it, null)) }.onFailure { vm.toast("The report could not be sent. Try saving it to this phone.", ToastKind.PROBLEM) }
            }
        }, size = 36.dp)
    }
    GlassCard(padding = PaddingValues(14.dp), gap = 6.dp) {
        val yes = t("yes"); val no = t("no")
        Fact(t("App"), "SCAI ${BuildConfig.VERSION_NAME}")
        Fact(t("Phone"), "${Build.MANUFACTURER} ${Build.MODEL} · Android ${Build.VERSION.RELEASE}")
        Fact(t("Reads USB devices"), if (context.packageManager.hasSystemFeature(PackageManager.FEATURE_USB_HOST)) yes else no)
        Fact(t("Accepts USB video"), if (vm.graph.videoSource.hasExternalSupport) yes else no)
        session?.let { s ->
            Fact(t("Camera"), "${t(s.identity.displayName)} · ${kindLabel(s.kind)}")
            if (s.identity.firmware.isNotBlank()) Fact(t("Camera firmware"), s.identity.firmware)
            s.protocolLevel?.let { Fact(t("Sony protocol"), "%.2f".format(java.util.Locale.ROOT, it / 100f)) }
            LensInfo.of(props, s.protocolLevel)?.name?.let { Fact(t("Lens"), it) }
            s.linkInfo?.let { Fact(t("Link"), it) }
            if (reconnects > 0) Fact(t("Times reconnected"), reconnects.toString())
            if (live.frameWidth > 0 || live.fps > 0f) {
                Fact(t("Live View"), "${live.frameWidth} × ${live.frameHeight} · ${decimal(live.fps)} fps")
                Fact(t("Received from the camera"), "${decimal(live.receivedFps)} fps · ${decimal(live.decodeMillis)} ms")
            }
            s.liveViewSummary()?.let { Text(it, style = ScaiType.caption, color = ScaiColors.TextSecondary) }
        }
        LazyColumn(Modifier.padding(top = 6.dp).fillMaxWidth().well(Tokens.radiusControl.dp).heightIn(max = 220.dp), contentPadding = PaddingValues(12.dp)) {
            if (log.isEmpty()) item { Text(t("Nothing recorded yet."), style = ScaiType.caption, color = ScaiColors.TextTertiary) }
            items(log.takeLast(80).reversed()) { e ->
                Text(e.toString(), style = ScaiType.code, fontSize = 10.5.sp, lineHeight = 15.sp, color = when (e.level) { 'E' -> ScaiColors.Bad; 'W' -> ScaiColors.Warn; else -> ScaiColors.TextSecondary })
            }
        }
    }
    SectionHeader(t("Sony camera models"))
    GlassCard {
        session?.identity?.model?.let { CameraDatabase.find(it) }?.let { m -> ModelRow(m, t("Connected")); Hairline() }
        SettingRow(t("Look up a camera"), t("What %d models should support, from Sony's documents", CameraDatabase.models.size), Glyph.Search, Tone.Blue, onClick = { models = true })
    }
    if (models) ModelLookup { models = false }
}

@Composable
private fun Fact(name: String, value: String) = Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
    Text(name, style = ScaiType.caption, color = ScaiColors.TextTertiary, modifier = Modifier.weight(.42f))
    Text(value, style = ScaiType.caption, fontWeight = FontWeight.Medium, color = ScaiColors.TextPrimary, modifier = Modifier.weight(.58f))
}

// ------------------------------------------------------------------------------------------------ camera models

@Composable
private fun ModelRow(m: CameraModel, badge: String? = null, onClick: (() -> Unit)? = null) = Row(
    Modifier.fillMaxWidth().then(if (onClick != null) Modifier.clickable(role = Role.Button, onClick = onClick) else Modifier).padding(horizontal = 16.dp, vertical = 12.dp),
    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
) {
    Column(Modifier.weight(1f)) {
        Text(m.name, style = ScaiType.headline, color = ScaiColors.TextPrimary)
        Text("${m.code} · ${t(m.family.label)} · ${m.year}", style = ScaiType.caption, color = ScaiColors.TextSecondary)
    }
    if (badge != null) StatusPill(badge, ScaiColors.Good) else if (onClick != null) Chevron()
}

@Composable
private fun ModelLookup(onDismiss: () -> Unit) {
    var query by rememberSaveable { mutableStateOf("") }
    var detail by remember { mutableStateOf<CameraModel?>(null) }
    GlassDialog(onDismiss, maxWidth = 520.dp, padding = 0.dp, gap = 0.dp, scroll = false) {
        val m = detail
        SheetHeader(m?.name ?: t("Sony camera models"), onDismiss, Modifier.padding(start = if (m == null) 22.dp else 12.dp, end = 12.dp, top = 14.dp, bottom = 10.dp),
            onBack = if (m == null) null else ({ detail = null }))
        if (m == null) {
            GlassTextField(query, { query = it }, t("Model name, such as FX30 or α7 IV"), Modifier.padding(horizontal = 16.dp), Glyph.Search)
            val found = remember(query) { CameraDatabase.models.filter { it.matches(query) } }
            LazyColumn(Modifier.weight(1f, fill = false).heightIn(max = 520.dp), contentPadding = PaddingValues(top = 8.dp, bottom = 14.dp)) {
                if (found.isEmpty()) item { Text(t("No model matches. Check the name or type only part of it."), style = ScaiType.body, color = ScaiColors.TextSecondary, modifier = Modifier.padding(22.dp)) }
                items(found, key = { it.code }) { ModelRow(it) { detail = it } }
            }
        } else LazyColumn(Modifier.weight(1f, fill = false).heightIn(max = 580.dp), contentPadding = PaddingValues(start = 22.dp, end = 22.dp, bottom = 20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item { ModelIntro(m) }
            items(CompatibilityRegistry.Default.features(m)) { f ->
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(t(f.feature), style = ScaiType.headline, color = ScaiColors.TextPrimary, modifier = Modifier.weight(1f))
                        // A documented but untested feature never shows the "good" colour.
                        when (f.verification) {
                            Verification.FULL -> StatusPill(t(f.verification.label), ScaiColors.Good)
                            Verification.PARTIAL -> StatusPill(t(f.verification.label), ScaiColors.Warn)
                            Verification.NOT_VERIFIED -> StatusPill(t(f.verification.label), ScaiColors.TextSecondary)
                            Verification.UNSUPPORTED -> StatusPill(t(f.support.label), if (f.support == Support.CAMERA) ScaiColors.TextSecondary else ScaiColors.Bad)
                        }
                    }
                    val expected = if (f.verification == Verification.NOT_VERIFIED) t("Per documents: %s", t(f.support.label)) else ""
                    val more = listOf(expected, t(f.via), t(f.note)).filter { it.isNotBlank() && it != "—" }.joinToString(FACTS)
                    if (more.isNotEmpty()) Text(more, style = ScaiType.caption, color = ScaiColors.TextTertiary)
                }
            }
        }
    }
}

@Composable
private fun ModelIntro(m: CameraModel) = Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    Text("${m.code} · ${t(m.family.label)} · ${m.year}", style = ScaiType.caption, color = ScaiColors.TextSecondary)
    Text(t(m.generation.description), style = ScaiType.body, color = ScaiColors.TextSecondary)
    Text(t("Ways to connect: %s", m.connections.map { connName(it) }.joinToString(", ")), style = ScaiType.caption, color = ScaiColors.TextSecondary)
    m.firmware.forEach { Text(t("Needs camera firmware: %s", t(it)), style = ScaiType.caption, color = ScaiColors.Warn) }
    m.notes.forEach { Text("• " + t(it), style = ScaiType.caption, color = ScaiColors.TextSecondary) }
    UnavailableNote(t("This list comes from Sony's documents and protocol research. SCAI has not been tested with a real camera of this model, so treat it as expected, not confirmed."), icon = Glyph.Info)
}

private fun connName(c: Conn): String = when (c) {
    Conn.USB_PC_REMOTE -> "USB PC Remote"; Conn.USB_MTP -> "USB MTP"; Conn.USB_STREAMING -> "USB Streaming"; Conn.WIFI_REMOTE_API -> "Wi-Fi Remote API"
    Conn.WIFI_PTP_IP -> "Wi-Fi PC Remote"; Conn.BLE_REMOTE -> "Bluetooth"; Conn.HDMI -> "HDMI"
}

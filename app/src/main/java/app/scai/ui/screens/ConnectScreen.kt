package app.scai.ui.screens

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Bluetooth
import androidx.compose.material.icons.rounded.BluetoothSearching
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.FiberManualRecord
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.MenuBook
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Usb
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material.icons.rounded.WifiFind
import androidx.compose.material.icons.rounded.ZoomIn
import androidx.compose.material.icons.rounded.ZoomOut
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.core.content.ContextCompat
import app.scai.BuildConfig
import app.scai.ScaiApplication
import app.scai.core.ble.BleState
import app.scai.core.camera.ConnectionKind
import app.scai.core.compat.CameraDatabase
import app.scai.core.compat.CompatibilityRegistry
import app.scai.core.camera.Verification
import app.scai.core.compat.CameraModel
import app.scai.core.compat.Support
import app.scai.core.connection.LinkState
import app.scai.core.connection.UsbCameraMode
import app.scai.core.media.LocalMediaRepository
import app.scai.ui.AppViewModel
import app.scai.ui.components.GlassButton
import app.scai.ui.components.GlassCard
import app.scai.ui.components.GlassIconButton
import app.scai.ui.components.GlassSegmented
import app.scai.ui.components.Hairline
import app.scai.ui.components.SectionHeader
import app.scai.ui.components.SettingRow
import app.scai.ui.components.StatusPill
import app.scai.ui.components.UnavailableNote
import app.scai.ui.glass.GlassSurface
import app.scai.ui.glass.GlassTone
import app.scai.ui.t
import app.scai.ui.theme.LocalScaiUi
import app.scai.ui.theme.Motion
import app.scai.ui.theme.ScaiColors
import app.scai.ui.theme.ScaiType
import kotlinx.coroutines.launch

@Composable
fun ConnectScreen(vm: AppViewModel, contentPadding: Modifier) {
    var section by rememberSaveable { mutableStateOf(0) }
    LazyColumn(Modifier.fillMaxSize().then(contentPadding).wrapContentWidth().widthIn(max = 820.dp), contentPadding = PaddingValues(start = 14.dp, end = 14.dp, bottom = 40.dp)) {
        item {
            Column(Modifier.windowInsetsPadding(WindowInsets.statusBars)) {
                Text(t("Connect"), style = ScaiType.display, color = ScaiColors.TextPrimary, modifier = Modifier.padding(start = 4.dp, top = 8.dp, bottom = 10.dp))
                Dashboard(vm)
                Spacer(Modifier.height(12.dp))
                GlassSegmented(listOf("USB", "Wi-Fi", "Bluetooth", t("Info")), section, { section = it }, Modifier.fillMaxWidth())
            }
        }
        item {
            AnimatedContent(section, transitionSpec = { fadeIn(Motion.plain()) togetherWith fadeOut(Motion.plain()) }, label = "conn") { s ->
                Column(Modifier.animateContentSize()) {
                    when (s) {
                        0 -> UsbSection(vm)
                        1 -> WifiSection(vm)
                        2 -> BleSection(vm)
                        else -> InfoSection(vm)
                    }
                }
            }
        }
    }
}

@Composable
private fun Dashboard(vm: AppViewModel) {
    val link by vm.link.collectAsState()
    val wifi by vm.graph.connection.wifi.collectAsState()
    val sum by vm.transferSummary.collectAsState()
    val status by vm.status.collectAsState()
    val reconnects by vm.graph.connection.reconnectCount.collectAsState()
    val scope = rememberCoroutineScope()
    val now by androidx.compose.runtime.produceState(System.currentTimeMillis(), link) {
        while (true) { value = System.currentTimeMillis(); kotlinx.coroutines.delay(1000) }
    }
    val color by animateColorAsState(when (link) {
        is LinkState.Connected -> ScaiColors.Good; is LinkState.Connecting, is LinkState.Reconnecting -> ScaiColors.Warn
        is LinkState.Failed -> ScaiColors.Rec; else -> ScaiColors.TextTertiary
    }, Motion.plain(), label = "linkc")
    GlassSurface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(30.dp), tone = GlassTone.Regular) {
        Column(Modifier.padding(18.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                ConnectionOrb(color, active = link is LinkState.Connecting || link is LinkState.Reconnecting || link is LinkState.Connected)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f)) {
                    val (title, sub) = when (val l = link) {
                        is LinkState.Connected -> l.session.identity.displayName to "${kindLabel(l.session.kind)} · fw ${l.session.identity.firmware.ifBlank { "—" }}"
                        is LinkState.Connecting -> t("Connecting…") to t(l.step)
                        is LinkState.Reconnecting -> t("Reconnecting (attempt %d of %d)", l.attempt, app.scai.core.connection.ConnectionPolicy.MAX_RECONNECT_ATTEMPTS) to l.reason
                        is LinkState.Failed -> t(l.title) to t(l.message)
                        LinkState.Idle -> t("No camera connected") to t("Choose USB, Wi-Fi or Bluetooth below.")
                    }
                    Text(title, style = ScaiType.title, color = ScaiColors.TextPrimary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(sub, style = ScaiType.caption, color = ScaiColors.TextSecondary, maxLines = 4)
                }
            }
            val l = link
            if (l is LinkState.Connected) {
                Spacer(Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                    if (l.session.kind.isWifi) {
                        Metric(t("Signal"), wifi.rssi?.let { "$it dBm" } ?: "—", signalColor(wifi.rssi))
                        Metric(t("Link"), wifi.linkSpeedMbps?.let { "$it Mbps" } ?: "—", ScaiColors.TextPrimary)
                        Metric(t("Quality"), t(quality(wifi.rssi)), signalColor(wifi.rssi))
                    } else Metric(t("Link"), "USB", ScaiColors.TextPrimary)
                    Metric(t("Transfer"), if (sum.bytesPerSecond > 0) "${LocalMediaRepository.formatBytes(sum.bytesPerSecond)}/s" else "—", ScaiColors.Info)
                    status.batteryPercent?.let { Metric(t("Battery"), "$it%", if (it < 15) ScaiColors.Rec else ScaiColors.TextPrimary) }
                }
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                    val up = ((now - l.sinceMillis) / 1000).coerceAtLeast(0)
                    Metric(t("Connected for"), "%d:%02d:%02d".format(up / 3600, (up / 60) % 60, up % 60), ScaiColors.TextPrimary)
                    Metric(t("Reconnects"), reconnects.toString(), if (reconnects > 0) ScaiColors.Warn else ScaiColors.TextPrimary)
                    app.scai.core.compat.CameraDatabase.find(l.session.identity.model)?.let { Metric(t("Model"), it.name, ScaiColors.TextPrimary) }
                }
                Spacer(Modifier.height(14.dp))
                GlassButton(t("Disconnect"), { scope.launch { vm.graph.connection.disconnect() } }, icon = Icons.Rounded.LinkOff, modifier = Modifier.fillMaxWidth())
            }
            if (l is LinkState.Failed) {
                Spacer(Modifier.height(12.dp))
                GlassButton(t("Try again"), { vm.graph.connection.retryLast() }, icon = Icons.Rounded.Refresh, modifier = Modifier.fillMaxWidth())
            }
        }
    }
}

private fun signalColor(rssi: Int?) = when { rssi == null -> ScaiColors.TextSecondary; rssi > -60 -> ScaiColors.Good; rssi > -72 -> ScaiColors.Warn; else -> ScaiColors.Rec }
private fun quality(rssi: Int?) = when { rssi == null -> "Unknown"; rssi > -55 -> "Excellent"; rssi > -65 -> "Good"; rssi > -75 -> "Fair"; else -> "Poor" }

@Composable
private fun kindLabel(k: ConnectionKind) = t(when (k) {
    ConnectionKind.USB_PTP_REMOTE -> "USB · PC Remote"; ConnectionKind.USB_MTP -> "USB · MTP (file transfer)"; ConnectionKind.USB_STREAMING -> "USB Streaming"
    ConnectionKind.WIFI_REMOTE_API -> "Wi-Fi · Remote API"; ConnectionKind.WIFI_PTP_IP -> "Wi-Fi · PC Remote"; ConnectionKind.BLUETOOTH -> "Bluetooth"
})

@Composable
private fun Metric(label: String, value: String, color: Color) {
    Column {
        Text(value, style = ScaiType.value, color = color)
        Text(label, style = ScaiType.caption, color = ScaiColors.TextTertiary)
    }
}

/** Animated connection indicator: rings ripple outward while connecting or connected. */
@Composable
private fun ConnectionOrb(color: Color, active: Boolean) {
    val reduce = LocalScaiUi.current.reduceMotion
    val tr = rememberInfiniteTransition(label = "orb")
    val p by tr.animateFloat(0f, 1f, infiniteRepeatable(tween(1800, easing = LinearEasing), RepeatMode.Restart), label = "p")
    Canvas(Modifier.size(54.dp)) {
        val c = Offset(size.width / 2, size.height / 2)
        if (active && !reduce) for (k in 0..1) {
            val q = (p + k * 0.5f) % 1f
            drawCircle(color.copy(alpha = (1f - q) * 0.45f), radius = size.minDimension / 2 * (0.45f + q * 0.55f), center = c, style = Stroke(2.dp.toPx()))
        }
        drawCircle(Brush.radialGradient(listOf(color, color.copy(alpha = 0.4f)), center = c, radius = size.minDimension * 0.25f), radius = size.minDimension * 0.22f, center = c)
        drawCircle(Color.White.copy(alpha = 0.5f), radius = size.minDimension * 0.07f, center = c - Offset(size.minDimension * 0.06f, size.minDimension * 0.06f))
    }
}

// ------------------------------------------------------------------------------ USB

@Composable
private fun UsbSection(vm: AppViewModel) {
    val usb by vm.graph.connection.usbCameras.collectAsState()
    val scope = rememberCoroutineScope()
    val hasHost = LocalContext.current.packageManager.hasSystemFeature(PackageManager.FEATURE_USB_HOST)
    SectionHeader(t("USB-C"), trailing = { GlassIconButton(Icons.Rounded.Refresh, t("Refresh"), { vm.graph.connection.refreshUsb() }, size = 34.dp) })
    if (!hasHost) UnavailableNote(t("This device does not report USB host support, so cameras cannot be connected by cable."))
    if (usb.isEmpty()) {
        GlassCard {
            SettingRow(t("No Sony camera on USB"), t("Connect with a USB-C data cable. On the camera set MENU → Setup → USB → USB Connection Mode: \"Remote Shooting\" (\"PC Remote\" on older bodies) for control, shooting and direct transfer; \"MTP\" to import from the card; \"USB Streaming\" for video monitoring."), Icons.Rounded.Usb)
        }
    } else GlassCard {
        usb.forEachIndexed { i, d ->
            if (i > 0) Hairline()
            SettingRow(d.knownModel ?: d.productName, listOfNotNull(
                d.productName.takeIf { d.knownModel != null && it != d.knownModel },
                "%04X:%04X".format(d.vendorId, d.productId),
                t(app.scai.core.connection.ConnectionPolicy.modeLabel(d.mode)),
            ).joinToString(" · "), Icons.Rounded.Usb) {
                when {
                    d.inUse -> StatusPill(t("Connected"), ScaiColors.Good)
                    d.mode == UsbCameraMode.USB_STREAMING -> StatusPill(t("Video"), ScaiColors.Info)
                    d.mode != UsbCameraMode.PC_REMOTE_OR_MTP -> {}
                    !d.hasPermission -> GlassButton(t("Allow USB access"), { vm.graph.connection.usbDevice(d.deviceName)?.let { vm.graph.connection.requestUsbPermission(it) } })
                    else -> GlassButton(t("Connect"), { vm.graph.connection.usbDevice(d.deviceName)?.let { scope.launch { vm.graph.connection.connectUsb(it) } } }, prominent = true)
                }
            }
        }
    }
    Spacer(Modifier.height(8.dp))
    UnavailableNote(t("USB gives the most reliable control and the fastest original-file transfer. Avoid USB hubs and charge-only cables. If Android shows \"Use USB for\", keep \"File transfer\" selected."))
}

// ------------------------------------------------------------------------------ Wi-Fi

@Composable
private fun WifiSection(vm: AppViewModel) {
    val wifi by vm.graph.connection.wifi.collectAsState()
    val found by vm.graph.connection.discovered.collectAsState()
    val searching by vm.graph.connection.searching.collectAsState()
    val settings by vm.settings.collectAsState()
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var manualIp by rememberSaveable { mutableStateOf(settings.lastWifiHost ?: "192.168.122.1") }
    var ssid by rememberSaveable { mutableStateOf("") }
    var pass by rememberSaveable { mutableStateOf("") }
    val perms = app.scai.core.connection.ConnectionPermissions.wifi(Build.VERSION.SDK_INT).toTypedArray()
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { scope.launch { vm.graph.connection.discoverWifi() } }

    SectionHeader(t("Current network"))
    GlassCard {
        SettingRow(wifi.ssid ?: if (wifi.connected) t("Wi-Fi connected") else t("Not connected to Wi-Fi"),
            listOfNotNull(wifi.ipAddress?.let { "IP $it" }, wifi.gateway?.let { t("gateway") + " $it" }, wifi.rssi?.let { "$it dBm" }, wifi.frequencyMhz?.let { if (it > 4000) "5 GHz" else "2.4 GHz" }).joinToString(" · ").ifBlank { null },
            Icons.Rounded.Wifi)
    }
    SectionHeader(t("Find cameras"), trailing = {
        GlassButton(if (searching) t("Searching…") else t("Search"), {
            if (perms.all { ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED }) scope.launch { vm.graph.connection.discoverWifi() }
            else launcher.launch(perms)
        }, icon = Icons.Rounded.WifiFind, enabled = !searching)
    })
    GlassCard {
        if (found.isEmpty()) SettingRow(t("No cameras found yet"), t("FX30 and other recent bodies: MENU → Network → Cnct./Remote Sht. → Remote Shoot Function → Remote Shooting On (Access Authen. Off), join the camera's Wi-Fi Direct network or the same access point, then search. Older bodies: \"Ctrl w/ Smartphone\"."), Icons.Rounded.Search)
        found.forEachIndexed { i, c ->
            if (i > 0) Hairline()
            SettingRow(c.modelName.ifBlank { c.friendlyName }, "${c.host} · " + listOfNotNull("Remote API".takeIf { c.remoteApiBase != null }, "PC Remote (PTP/IP)".takeIf { c.ptpIp }).joinToString(" + "), Icons.Rounded.CameraAlt) {
                GlassButton(t("Connect"), { scope.launch { vm.graph.connection.connectWifi(c) } }, prominent = true)
            }
        }
    }
    SectionHeader(t("Connect by address"))
    GlassCard {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            Field(manualIp, { manualIp = it }, "192.168.122.1", Modifier.weight(1f), KeyboardType.Uri)
            Spacer(Modifier.width(8.dp))
            GlassButton(t("Probe"), {
                scope.launch {
                    val cam = vm.graph.connection.probeHost(manualIp.trim())
                    if (cam != null) vm.graph.connection.connectWifi(cam) else vm.toast("No Sony remote service found at ${manualIp.trim()}")
                }
            })
        }
    }
    SectionHeader(t("Join the camera's Wi-Fi"))
    GlassCard {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Field(ssid, { ssid = it }, "DIRECT-xxxx:ILCE-…", Modifier.fillMaxWidth())
            Field(pass, { pass = it }, t("Password (shown on the camera)"), Modifier.fillMaxWidth(), KeyboardType.Password, password = true)
            GlassButton(t("Join network"), { if (ssid.isNotBlank()) vm.graph.connection.joinCameraWifi(ssid.trim(), pass) }, icon = Icons.Rounded.Wifi, modifier = Modifier.fillMaxWidth(), enabled = ssid.isNotBlank())
            Text(t("Android will ask you to approve the connection. SCAI binds its traffic to this network, because camera networks have no internet."), style = ScaiType.caption, color = ScaiColors.TextTertiary)
        }
    }
    Spacer(Modifier.height(8.dp))
    UnavailableNote(t("Recent cameras such as the FX30 ship with \"Access Authen.\" On, which uses an encrypted (SSH) connection that only Sony's own software can open. For Wi-Fi remote shooting with SCAI set MENU → Network → Network Option → Access Authen. Settings → Access Authen. Off and pair once (Remote Shoot Function → Pairing). The link is then unencrypted, so use it only on a network you trust, or use USB."))
}

@Composable
private fun Field(value: String, onChange: (String) -> Unit, hint: String, modifier: Modifier, type: KeyboardType = KeyboardType.Text, password: Boolean = false) {
    GlassSurface(modifier.height(46.dp), shape = RoundedCornerShape(14.dp), tone = GlassTone.Thick, elevation = 0.dp) {
        Box(Modifier.fillMaxSize().padding(horizontal = 14.dp), contentAlignment = Alignment.CenterStart) {
            if (value.isEmpty()) Text(hint, style = ScaiType.body, color = ScaiColors.TextTertiary, maxLines = 1)
            BasicTextField(value, onChange, singleLine = true, textStyle = ScaiType.body.copy(color = ScaiColors.TextPrimary), cursorBrush = SolidColor(Color.White),
                keyboardOptions = KeyboardOptions(keyboardType = type), visualTransformation = if (password) PasswordVisualTransformation() else androidx.compose.ui.text.input.VisualTransformation.None,
                modifier = Modifier.fillMaxWidth())
        }
    }
}

// ------------------------------------------------------------------------------ Bluetooth

@Composable
private fun BleSection(vm: AppViewModel) {
    val ble = vm.graph.connection.ble
    val st by ble.status.collectAsState()
    val found by ble.found.collectAsState()
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val perms = app.scai.core.connection.ConnectionPermissions.bluetooth(Build.VERSION.SDK_INT).toTypedArray()
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { r -> if (r.values.all { it }) ble.startScan() else vm.toast("Bluetooth permission is needed to find the camera.") }

    if (!ble.isAvailable) { Spacer(Modifier.height(12.dp)); UnavailableNote(t("This device has no Bluetooth LE.")); return }
    SectionHeader(t("Bluetooth remote (experimental)"), trailing = {
        GlassButton(if (st.state == BleState.SCANNING) t("Stop") else t("Scan"), {
            if (st.state == BleState.SCANNING) ble.stopScan()
            else if (!ble.isEnabled) vm.toast("Turn on Bluetooth first.")
            else if (perms.all { ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED }) ble.startScan() else launcher.launch(perms)
        }, icon = Icons.Rounded.BluetoothSearching)
    })
    st.message?.let { UnavailableNote(t(it)); Spacer(Modifier.height(6.dp)) }
    GlassCard {
        if (found.isEmpty()) SettingRow(t("No cameras found"), t("On the camera: MENU → Network → Bluetooth → Bluetooth Function On, Bluetooth Rmt Ctrl On, then Pairing."), Icons.Rounded.Bluetooth)
        found.forEachIndexed { i, c ->
            if (i > 0) Hairline()
            val connected = st.device?.address == c.address && st.state == BleState.READY
            SettingRow(c.name, listOfNotNull(c.address, if (c.bonded) t("paired") else null, if (c.rssi != 0) "${c.rssi} dBm" else null).joinToString(" · "), Icons.Rounded.Bluetooth) {
                if (connected) StatusPill(t("Ready"), ScaiColors.Good)
                else GlassButton(t(if (st.state == BleState.CONNECTING || st.state == BleState.BONDING) "Pairing…" else "Connect"), {
                    if (Build.VERSION.SDK_INT >= 31 && ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) launcher.launch(perms)
                    else scope.launch { if (ble.connect(c.address)) vm.graph.settings.setLastBle(c.address) }
                })
            }
        }
    }
    if (st.state == BleState.READY) {
        SectionHeader(t("Remote"))
        GlassCard {
            Row(Modifier.fillMaxWidth().padding(14.dp), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                HoldButton(t("AF"), { scope.launch { ble.halfPress(true) } }, { scope.launch { ble.halfPress(false) } })
                GlassIconButton(Icons.Rounded.CameraAlt, t("Shutter"), { scope.launch { ble.shutter() } }, size = 64.dp)
                GlassIconButton(Icons.Rounded.FiberManualRecord, t("Record"), { scope.launch { ble.toggleRecord() } }, size = 64.dp, active = st.recording, activeColor = ScaiColors.Rec)
            }
            Row(Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, bottom = 14.dp), horizontalArrangement = Arrangement.SpaceEvenly) {
                GlassButton(t("Focus near"), { scope.launch { ble.focus(-0x30) } })
                GlassButton(t("Focus far"), { scope.launch { ble.focus(0x30) } })
                GlassIconButton(Icons.Rounded.ZoomOut, t("Zoom out"), { scope.launch { ble.zoom(false) } })
                GlassIconButton(Icons.Rounded.ZoomIn, t("Zoom in"), { scope.launch { ble.zoom(true) } })
            }
        }
        if (st.wifiSsid != null) {
            SectionHeader(t("Bluetooth → Wi-Fi handoff (experimental)"))
            GlassCard {
                SettingRow(st.wifiSsid!!, t("The camera shared its Wi-Fi details over Bluetooth."), Icons.Rounded.Wifi) {
                    GlassButton(t("Join"), { vm.graph.connection.joinCameraWifi(st.wifiSsid!!, st.wifiPassphrase) }, prominent = true)
                }
            }
        }
    }
    Spacer(Modifier.height(8.dp))
    UnavailableNote(t("Experimental: Sony does not publish its Bluetooth remote-commander protocol; SCAI uses the community-documented commands, which are not yet verified on every camera. Bluetooth is a remote button only (shutter, record, AF, focus/zoom). It carries no live view, images or settings; use USB or Wi-Fi for those."))
}

// ------------------------------------------------------------------------------ Info: diagnostics + compatibility

@Composable
private fun InfoSection(vm: AppViewModel) {
    val diag by vm.graph.connection.diagnostics.collectAsState()
    val session by vm.session.collectAsState()
    val context = LocalContext.current
    var query by rememberSaveable { mutableStateOf("") }
    var detail by remember { mutableStateOf<CameraModel?>(null) }
    val crash = remember { ScaiApplication.lastCrash(context) }

    SectionHeader(t("Diagnostics"), trailing = {
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            GlassIconButton(Icons.Rounded.ContentCopy, t("Copy report"), {
                context.getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("SCAI diagnostics", vm.graph.diagnosticsReport() + (crash?.let { "\n--- last crash ---\n$it" } ?: "")))
                vm.toast("Diagnostic report copied")
            }, size = 36.dp)
            GlassIconButton(Icons.Rounded.Share, t("Export diagnostics"), {
                val i = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, vm.graph.diagnosticsReport() + (crash?.let { "\n--- last crash ---\n$it" } ?: ""))
                context.startActivity(Intent.createChooser(i, null))
            }, size = 36.dp)
        }
    })
    GlassCard {
        Column(Modifier.padding(12.dp).heightIn(max = 260.dp)) {
            Text("SCAI ${BuildConfig.VERSION_NAME} · Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT}) · ${Build.MANUFACTURER} ${Build.MODEL}", style = ScaiType.caption, color = ScaiColors.TextSecondary)
            Text(t("External camera (UVC) support") + ": " + t(if (vm.graph.videoSource.hasExternalSupport) "yes" else "no") + " · USB host: " +
                t(if (context.packageManager.hasSystemFeature(PackageManager.FEATURE_USB_HOST)) "yes" else "no"), style = ScaiType.caption, color = ScaiColors.TextSecondary)
            // Measurements (read-only): link speed and live view, so they can be read without exporting.
            val live by vm.liveViewStatus.collectAsState()
            session?.let { s ->
                s.linkInfo?.let { Text(t("Link") + ": " + it, style = ScaiType.caption, color = ScaiColors.TextSecondary) }
                if (live.frameWidth > 0 || live.fps > 0f) Text(t("Live view") + ": %.1f fps shown · %.1f fps received · %d×%d · decode %.1f ms"
                    .format(live.fps, live.receivedFps, live.frameWidth, live.frameHeight, live.decodeMillis), style = ScaiType.caption, color = ScaiColors.TextSecondary)
                s.liveViewSummary()?.let { Text(it, style = ScaiType.caption, color = ScaiColors.TextSecondary) }
            }
            Spacer(Modifier.height(8.dp))
            LazyColumn {
                items(diag.takeLast(80).reversed()) { e ->
                    Text(e.toString(), style = ScaiType.mono.copy(fontSize = androidx.compose.ui.unit.TextUnit(10.5f, androidx.compose.ui.unit.TextUnitType.Sp)),
                        color = when (e.level) { 'E' -> ScaiColors.Rec; 'W' -> ScaiColors.Warn; else -> ScaiColors.TextSecondary })
                }
            }
            if (diag.isEmpty()) Text(t("No events yet."), style = ScaiType.caption, color = ScaiColors.TextTertiary)
        }
    }
    if (crash != null) {
        Spacer(Modifier.height(8.dp))
        GlassCard {
            SettingRow(t("SCAI recovered from a crash"), crash.lineSequence().drop(2).firstOrNull()?.take(160), Icons.Rounded.BugReport) {
                GlassButton(t("Dismiss"), { ScaiApplication.clearCrash(context) })
            }
        }
    }

    SectionHeader(t("Camera compatibility"))
    val detected = session?.identity?.model?.let { CameraDatabase.find(it) }
    Field(query, { query = it }, t("Search model (e.g. FX30, α7 IV)"), Modifier.fillMaxWidth())
    Spacer(Modifier.height(8.dp))
    UnavailableNote(t("Capabilities below come from Sony's documentation and protocol research. SCAI has not yet been verified with physical cameras: every entry is expected, not tested, until a hardware test is recorded."))
    Spacer(Modifier.height(8.dp))
    GlassCard {
        val list = CameraDatabase.models.filter { it.matches(query) }
        if (detected != null) { ModelRow(detected, t("Connected camera")) { detail = detected }; Hairline() }
        list.take(if (query.isBlank()) 30 else 200).forEachIndexed { i, m ->
            if (i > 0) Hairline()
            ModelRow(m, null) { detail = m }
        }
        Text(t("%d models in the database", CameraDatabase.models.size), style = ScaiType.caption, color = ScaiColors.TextTertiary, modifier = Modifier.padding(14.dp))
    }
    detail?.let { ModelDetail(it) { detail = null } }
}

@Composable
private fun ModelRow(m: CameraModel, badge: String?, onClick: () -> Unit) {
    SettingRow("${m.name}  ·  ${m.code}", "${t(m.family.label)} · ${m.year} · ${t(m.generation.label)}", Icons.Rounded.MenuBook, onClick) {
        badge?.let { StatusPill(it, ScaiColors.Good) }
    }
}

@Composable
private fun ModelDetail(m: CameraModel, onDismiss: () -> Unit) {
    Dialog(onDismissRequest = onDismiss) {
        GlassSurface(Modifier.fillMaxWidth().heightIn(max = 640.dp), shape = RoundedCornerShape(28.dp), tone = GlassTone.Thick) {
            LazyColumn(Modifier.padding(18.dp)) {
                item {
                    Text(m.name, style = ScaiType.title, color = ScaiColors.TextPrimary)
                    Text("${m.code} · ${m.year} · ${t(m.family.label)}", style = ScaiType.caption, color = ScaiColors.TextSecondary)
                    Spacer(Modifier.height(6.dp))
                    Text(t(m.generation.description), style = ScaiType.caption, color = ScaiColors.TextTertiary)
                    Spacer(Modifier.height(10.dp))
                    Text(t("Connections") + ": " + m.connections.joinToString { it.name.replace('_', ' ').lowercase() }, style = ScaiType.caption, color = ScaiColors.TextSecondary)
                    m.firmware.forEach { Text(t("Firmware") + ": $it", style = ScaiType.caption, color = ScaiColors.Warn) }
                    m.notes.forEach { Text("• " + t(it), style = ScaiType.caption, color = ScaiColors.TextSecondary) }
                    Spacer(Modifier.height(10.dp))
                }
                items(CompatibilityRegistry.Default.features(m)) { f ->
                    Column(Modifier.padding(vertical = 6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(t(f.feature), style = ScaiType.body, color = ScaiColors.TextPrimary, modifier = Modifier.weight(1f))
                            // A documented but untested feature never shows the "good" colour (T-CP-4).
                            when (f.verification) {
                                Verification.FULL -> StatusPill(t(f.verification.label), ScaiColors.Good)
                                Verification.PARTIAL -> StatusPill(t(f.verification.label), ScaiColors.Warn)
                                Verification.NOT_VERIFIED -> StatusPill(t(f.verification.label), ScaiColors.TextSecondary)
                                Verification.UNSUPPORTED -> StatusPill(t(f.support.label), if (f.support == Support.CAMERA) ScaiColors.TextSecondary else ScaiColors.Rec)
                            }
                        }
                        val expected = if (f.verification == Verification.NOT_VERIFIED) t("Documented") + ": " + t(f.support.label) else ""
                        Text(listOf(expected, f.via, t(f.note)).filter { it.isNotBlank() && it != "—" }.joinToString(" · "), style = ScaiType.caption, color = ScaiColors.TextTertiary)
                    }
                }
                item {
                    Spacer(Modifier.height(10.dp))
                    GlassButton(t("Close"), onDismiss, Modifier.fillMaxWidth())
                }
            }
        }
    }
}

@Suppress("unused") private val unusedW = Modifier.widthIn(max = 1.dp)
@Suppress("unused") private val unusedBg = Modifier.background(Color.Transparent).clip(RoundedCornerShape(1.dp)).clickable { }

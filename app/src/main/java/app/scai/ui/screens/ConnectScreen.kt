package app.scai.ui.screens

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.LocationManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.viewModelScope
import app.scai.core.ble.BleState
import app.scai.core.camera.Capability
import app.scai.core.camera.ConnectionKind
import app.scai.core.connection.ConnectionPermissions
import app.scai.core.connection.ConnectionPolicy
import app.scai.core.connection.LinkState
import app.scai.core.connection.UsbCameraMode
import app.scai.settings.ThemeMode
import app.scai.ui.AppViewModel
import app.scai.ui.FACTS
import app.scai.ui.ToastKind
import app.scai.ui.components.ButtonKind
import app.scai.ui.components.GlassButton
import app.scai.ui.components.GlassCard
import app.scai.ui.components.GlassIconButton
import app.scai.ui.components.GlassSegmented
import app.scai.ui.components.GlassTextField
import app.scai.ui.components.Hairline
import app.scai.ui.components.HeroCard
import app.scai.ui.components.HoldButton
import app.scai.ui.components.Page
import app.scai.ui.components.SectionHeader
import app.scai.ui.components.SettingRow
import app.scai.ui.components.Spinner
import app.scai.ui.components.StatCard
import app.scai.ui.components.StatusPill
import app.scai.ui.components.Timecode
import app.scai.ui.components.UnavailableNote
import app.scai.ui.components.rise
import app.scai.ui.icons.GlassIcon
import app.scai.ui.icons.Glyph
import app.scai.ui.icons.IconShape
import app.scai.ui.fileSize
import app.scai.ui.t
import app.scai.ui.theme.LocalScaiPalette
import app.scai.ui.theme.Motion
import app.scai.ui.theme.ScaiColors
import app.scai.ui.theme.ScaiType
import app.scai.ui.theme.Tone
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun ConnectScreen(vm: AppViewModel, bars: PaddingValues, onOpenMonitor: () -> Unit, onOpenLibrary: () -> Unit) {
    var section by rememberSaveable { mutableIntStateOf(0) }
    var guide by rememberSaveable { mutableStateOf(false) }
    val sections = remember { BringIntoViewRequester() }
    val scope = rememberCoroutineScope()
    val searchWifi = rememberWifiSearch(vm)
    val link by vm.link.collectAsState()
    Page(bars) {
        AppHeader(vm, Modifier.rise(0)) { guide = true }
        LinkCard(vm, link, Modifier.rise(1),
            onFind = {
                // Cable first: it is the more reliable link. Otherwise look on the Wi-Fi network.
                vm.graph.connection.refreshUsb()
                if (vm.graph.connection.usbCameras.value.isNotEmpty()) section = 0 else { section = 1; searchWifi() }
                scope.launch { delay(120); sections.bringIntoView() }
            },
            onGuide = { guide = true }, onOpenMonitor = onOpenMonitor, onOpenLibrary = onOpenLibrary)
        (link as? LinkState.Connected)?.let { LinkFigures(vm, it, Modifier.rise(2)) }
        Column(Modifier.rise(2).bringIntoViewRequester(sections)) {
            GlassSegmented(listOf("USB-C", "Wi-Fi", "Bluetooth", t("Details")), section, { section = it })
            AnimatedContent(section, transitionSpec = { fadeIn(Motion.fade()) togetherWith fadeOut(Motion.press()) }, label = "section") { s ->
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    when (s) {
                        0 -> UsbSection(vm) { guide = true }
                        1 -> WifiSection(vm, searchWifi) { guide = true }
                        2 -> BleSection(vm) { guide = true }
                        else -> DetailsSection(vm)
                    }
                }
            }
        }
    }
    if (guide) SetupGuide(section.coerceAtMost(2)) { guide = false }
}

/** Brand, appearance switch and the setup guide. */
@Composable
private fun AppHeader(vm: AppViewModel, modifier: Modifier, onGuide: () -> Unit) = Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    val dark = LocalScaiPalette.current.dark
    GlassIcon(Glyph.Logo, size = 42.dp, shape = IconShape.Vivid)
    Column(Modifier.weight(1f).padding(start = 3.dp)) {
        Text("SCAI", style = ScaiType.title, color = ScaiColors.TextPrimary)
        Text(t("For Sony cameras"), style = ScaiType.caption, fontSize = 12.5.sp, lineHeight = 16.sp, color = ScaiColors.TextTertiary)
    }
    GlassIconButton(Glyph.Theme, if (dark) t("Switch to light appearance") else t("Switch to dark appearance"),
        { vm.graph.settings.updateUi { it.copy(theme = if (dark) ThemeMode.LIGHT else ThemeMode.DARK) } })
    GlassIconButton(Glyph.Book, t("How to set up the camera"), onGuide)
}

// ------------------------------------------------------------------------------------------------ state of the connection

@Composable
private fun LinkCard(vm: AppViewModel, link: LinkState, modifier: Modifier, onFind: () -> Unit, onGuide: () -> Unit, onOpenMonitor: () -> Unit, onOpenLibrary: () -> Unit) {
    val scope = rememberCoroutineScope()
    val searching by vm.graph.connection.searching.collectAsState()
    val caps by vm.caps.collectAsState()
    val disconnect = { scope.launch { vm.graph.connection.disconnect() }; Unit }
    when (link) {
        LinkState.Idle -> HeroCard({ StatusPill(t("No camera connected"), ScaiColors.TextTertiary) }, t("Connect your Sony,"), t("see the live picture."),
            t("A USB-C cable is the most reliable way to control the camera and save original files. No cable? Use Wi-Fi."), modifier) {
            GlassButton(if (searching) t("Searching…") else t("Find camera"), onFind, Modifier.fillMaxWidth(), Glyph.Search, ButtonKind.Primary, enabled = !searching)
            GlassButton(t("How to set up the camera"), onGuide, Modifier.fillMaxWidth(), Glyph.Book, ButtonKind.Plain)
        }
        is LinkState.Connecting, is LinkState.Reconnecting -> {
            // One card for all attempts to bring a camera back: it stays still while the waits and the attempts follow each other.
            val text = if (link is LinkState.Connecting) link.step else (link as LinkState.Reconnecting).reason
            if (link.recovering) HeroCard({ BusyPill(if (link is LinkState.Reconnecting) t("Attempt %1\$d of %2\$d", link.attempt, ConnectionPolicy.MAX_RECONNECT_ATTEMPTS) else t("Connecting")) }, t("Connection lost,"), t("reconnecting…"), t(text), modifier) {
                GlassButton(t("Stop reconnecting"), disconnect, Modifier.fillMaxWidth(), Glyph.LinkOff, ButtonKind.Plain)
            } else HeroCard({ BusyPill(t("Connecting")) }, t("Connecting"), t("to the camera…"), t(text), modifier) {
                GlassButton(t("Cancel"), disconnect, Modifier.fillMaxWidth(), Glyph.Close, ButtonKind.Plain)
            }
        }
        is LinkState.Failed -> HeroCard({ StatusPill(t(link.title), ScaiColors.Bad, icon = Glyph.Alert) }, t("Not connected"), t("to the camera yet."), t(link.message), modifier) {
            GlassButton(t("Try again"), { if (!vm.graph.connection.retry(link)) onFind() }, Modifier.fillMaxWidth(), Glyph.Refresh, ButtonKind.Primary)
            GlassButton(t("How to set up the camera"), onGuide, Modifier.fillMaxWidth(), Glyph.Book, ButtonKind.Plain)
        }
        is LinkState.Connected -> {
            val kind = link.session.kind
            val watch = Capability.LIVE_VIEW in caps
            HeroCard({ StatusPill(t(if (kind.isUsb) "Connected by USB-C" else if (kind.isWifi) "Connected by Wi-Fi" else "Connected by Bluetooth"), ScaiColors.Good) },
                t(link.session.identity.displayName), if (watch) t("is ready.") else t("is ready to copy from."), usable(caps), modifier) {
                if (watch) GlassButton(t("Open Live View"), onOpenMonitor, Modifier.fillMaxWidth(), Glyph.Monitor, ButtonKind.Primary)
                else if (Capability.CONTENT_BROWSE in caps) GlassButton(t("Open the memory card"), onOpenLibrary, Modifier.fillMaxWidth(), Glyph.Card, ButtonKind.Primary)
                GlassButton(t("Disconnect"), disconnect, Modifier.fillMaxWidth(), Glyph.LinkOff, ButtonKind.Plain)
            }
        }
    }
}

@Composable
private fun BusyPill(text: String) = Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(9.dp)) {
    Spinner(size = 18.dp, color = ScaiColors.Warn)
    Text(text, style = ScaiType.label, fontSize = 12.sp, color = ScaiColors.Warn)
}

/** What this connection offers, from the camera's own list. */
@Composable
private fun usable(caps: Set<Capability>): String? = listOfNotNull(
    t("live view").takeIf { Capability.LIVE_VIEW in caps },
    t("camera settings").takeIf { Capability.PROPERTY_CONTROL in caps },
    t("photos").takeIf { Capability.STILL_CAPTURE in caps },
    t("movies").takeIf { Capability.MOVIE_RECORD in caps },
    t("tap to focus").takeIf { Capability.TOUCH_AF in caps },
    t("copying files").takeIf { Capability.CONTENT_TRANSFER in caps || Capability.DIRECT_TRANSFER_ORIGINAL in caps },
).takeIf { it.isNotEmpty() }?.let { t("This connection supports: %s.", it.joinToString(", ")) }

@Composable
private fun LinkFigures(vm: AppViewModel, link: LinkState.Connected, modifier: Modifier) {
    val wifi by vm.graph.connection.wifi.collectAsState()
    val transfer by vm.transferSummary.collectAsState()
    val status by vm.status.collectAsState()
    val reconnects by vm.graph.connection.reconnectCount.collectAsState()
    val now by produceState(System.currentTimeMillis(), link) { while (true) { value = System.currentTimeMillis(); delay(1000) } }
    val cells = buildList<@Composable (Modifier) -> Unit> {
        status.batteryPercent?.let { b -> add { m -> StatCard(Glyph.Battery, if (b < 15) Tone.Red else Tone.Green, "$b%", t("Camera battery"), m, if (b < 15) ScaiColors.Bad else ScaiColors.TextPrimary) } }
        cardLeft(status)?.let { (n, unit) -> add { m -> StatCard(Glyph.Card, Tone.Orange, t(unit, n), t("Left on the memory card"), m) } }
        if (transfer.bytesPerSecond > 0) add { m -> StatCard(Glyph.Transfer, Tone.Blue, "${fileSize(transfer.bytesPerSecond)}/s", t("Transfer speed"), m) }
        add { m -> StatCard(Glyph.Timer, Tone.Teal, Timecode.format(now - link.sinceMillis), t("Connected for"), m) }
        if (link.session.kind.isWifi) add { m -> StatCard(Glyph.Wifi, Tone.Teal, t(signalName(wifi.rssi)), listOfNotNull(t("Wi-Fi signal"), wifi.rssi?.let { "$it dBm" }, wifi.linkSpeedMbps?.let { "$it Mbps" }).joinToString(FACTS), m, signalColor(wifi.rssi)) }
        if (reconnects > 0) add { m -> StatCard(Glyph.Refresh, Tone.Orange, reconnects.toString(), t("Times reconnected"), m, ScaiColors.Warn) }
    }
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val perRow = if (maxWidth > 560.dp) 4 else 2
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            cells.chunked(perRow).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    row.forEach { it(Modifier.weight(1f)) }
                    repeat((if (cells.size < perRow) 0 else perRow - row.size)) { androidx.compose.foundation.layout.Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

/** Space left on the card as the camera reports it: recording time first, then photos. */
internal fun cardLeft(s: app.scai.core.camera.CameraStatus): Pair<Long, String>? =
    s.remainingRecordSeconds?.let { it / 60 to "%d min" } ?: s.remainingShots?.let { it to "%d photos" }

@Composable
private fun signalColor(rssi: Int?): Color = when { rssi == null -> ScaiColors.TextSecondary; rssi > -60 -> ScaiColors.Good; rssi > -72 -> ScaiColors.Warn; else -> ScaiColors.Bad }
private fun signalName(rssi: Int?) = when { rssi == null -> "Unknown"; rssi > -55 -> "Very good"; rssi > -65 -> "Good"; rssi > -75 -> "Fair"; else -> "Weak" }

@Composable
internal fun kindLabel(k: ConnectionKind) = t(when (k) {
    ConnectionKind.USB_PTP_REMOTE -> "USB · PC Remote"; ConnectionKind.USB_MTP -> "USB · MTP (file transfer)"; ConnectionKind.USB_STREAMING -> "USB Streaming"
    ConnectionKind.WIFI_REMOTE_API -> "Wi-Fi · Remote API"; ConnectionKind.WIFI_PTP_IP -> "Wi-Fi · PC Remote"; ConnectionKind.BLUETOOTH -> "Bluetooth"
})

private fun Context.has(permissions: Array<String>) = permissions.all { ContextCompat.checkSelfPermission(this, it) == PackageManager.PERMISSION_GRANTED }

/** Starts a Wi-Fi search, asking first for the permission Android requires. */
@Composable
private fun rememberWifiSearch(vm: AppViewModel): () -> Unit {
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val permissions = remember { ConnectionPermissions.wifi(Build.VERSION.SDK_INT).toTypedArray() }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { scope.launch { vm.graph.connection.discoverWifi() } }
    return { if (context.has(permissions)) scope.launch { vm.graph.connection.discoverWifi() } else ask.launch(permissions) }
}

// ------------------------------------------------------------------------------------------------ USB

@Composable
private fun UsbSection(vm: AppViewModel, onGuide: () -> Unit) {
    val cameras by vm.graph.connection.usbCameras.collectAsState()
    val scope = rememberCoroutineScope()
    val hasHost = LocalContext.current.packageManager.hasSystemFeature(PackageManager.FEATURE_USB_HOST)
    SectionHeader(t("Cameras on USB-C")) { GlassIconButton(Glyph.Refresh, t("Look again"), { vm.graph.connection.refreshUsb() }, size = 36.dp) }
    if (!hasHost) UnavailableNote(t("This phone cannot read USB devices, so a camera cannot be connected by cable. Use Wi-Fi."))
    GlassCard {
        if (cameras.isEmpty()) SettingRow(t("No camera found yet"), t("Plug in a USB-C data cable, then turn the camera on."), Glyph.Usb, Tone.Blue)
        cameras.forEachIndexed { i, d ->
            if (i > 0) Hairline()
            SettingRow(d.knownModel ?: d.productName, t(ConnectionPolicy.modeLabel(d.mode)), Glyph.Camera, Tone.Blue) {
                when {
                    d.inUse -> StatusPill(t("Connected"), ScaiColors.Good)
                    d.mode == UsbCameraMode.USB_STREAMING -> StatusPill(t("Video"), ScaiColors.Info)
                    d.mode != UsbCameraMode.PC_REMOTE_OR_MTP -> {}
                    !d.hasPermission -> GlassButton(t("Allow"), { vm.graph.connection.usbDevice(d.deviceName)?.let { vm.graph.connection.requestUsbPermission(it) } }, icon = Glyph.Unlock)
                    else -> GlassButton(t("Connect"), { vm.graph.connection.usbDevice(d.deviceName)?.let { scope.launch { vm.graph.connection.connectUsb(it) } } }, icon = Glyph.Connect)
                }
            }
        }
        Hairline()
        SettingRow(t("Choose the USB mode on the camera"), t("To control it, copy files or send video"), Glyph.Sliders, Tone.Teal, onClick = onGuide)
    }
    UnavailableNote(t("Plug the cable straight into the phone: USB hubs and charge-only cables cause dropouts."), icon = Glyph.Info)
}

// ------------------------------------------------------------------------------------------------ Wi-Fi

@Composable
private fun WifiSection(vm: AppViewModel, onSearch: () -> Unit, onGuide: () -> Unit) {
    val wifi by vm.graph.connection.wifi.collectAsState()
    val found by vm.graph.connection.discovered.collectAsState()
    val searching by vm.graph.connection.searching.collectAsState()
    val hotspot by vm.graph.connection.hotspotOn.collectAsState()
    // The hotspot is switched in Android's own settings: SCAI looks again when it has the screen back.
    val focused = LocalWindowInfo.current.isWindowFocused
    LaunchedEffect(focused) { vm.graph.connection.refreshHotspot() }
    val settings by vm.settings.collectAsState()
    val scope = rememberCoroutineScope()
    var address by rememberSaveable { mutableStateOf(settings.lastWifiHost ?: DEFAULT_CAMERA_IP) }
    var probing by remember { mutableStateOf(false) }
    var silent by rememberSaveable { mutableStateOf<String?>(null) } // the address that did not answer, until it is changed
    var vpn by rememberSaveable { mutableStateOf(false) } // and whether a VPN was on then
    var ssid by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }
    val probe: () -> Unit = {
        val host = address.trim()
        if (host.isNotEmpty() && !probing) scope.launch {
            probing = true; silent = null
            val cam = vm.graph.connection.probeHost(host)
            probing = false
            vpn = vm.graph.connection.vpnOn()
            if (cam != null) vm.graph.connection.connectWifi(cam) else silent = host
        }
    }

    SectionHeader(t("Cameras on Wi-Fi")) {
        if (searching) Spinner() else GlassButton(t("Search"), onSearch, icon = Glyph.WifiSearch)
    }
    GlassCard {
        if (found.isEmpty()) SettingRow(t("No camera found yet"), t("Turn on remote shooting on the camera, put it on the same network as this phone, then search."), Glyph.WifiSearch, Tone.Teal)
        found.forEachIndexed { i, c ->
            if (i > 0) Hairline()
            SettingRow(c.modelName.ifBlank { t(c.friendlyName) }, "${c.host} · " + listOfNotNull("Remote API".takeIf { c.remoteApiBase != null }, "PC Remote".takeIf { c.ptpIp }).joinToString(" + "), Glyph.Camera, Tone.Blue) {
                GlassButton(t("Connect"), { scope.launch { vm.graph.connection.connectWifi(c) } }, icon = Glyph.Connect)
            }
        }
        Hairline()
        SettingRow(wifi.ssid ?: if (wifi.connected) t("Phone is on Wi-Fi") else if (hotspot) t("This phone's hotspot is on") else t("Phone is not on Wi-Fi"),
            listOfNotNull(wifi.ipAddress?.let { "IP $it" }, wifi.frequencyMhz?.let { if (it > 4000) "5 GHz" else "2.4 GHz" }, wifi.rssi?.let { "$it dBm" }).joinToString(FACTS).ifBlank { null }, Glyph.Phone, Tone.Neutral)
    }
    UnavailableNote(t("FX30 and other recent cameras ship with Access Authen. on, which only Sony's apps can open. Turn it off on the camera before connecting over Wi-Fi."), icon = Glyph.Shield)
    GlassButton(t("How to set up the camera"), onGuide, Modifier.fillMaxWidth(), Glyph.Book, ButtonKind.Plain)

    SectionHeader(t("Connect by IP address"))
    GlassCard(padding = PaddingValues(12.dp), gap = 8.dp) {
        GlassTextField(address, { address = it; silent = null }, DEFAULT_CAMERA_IP, error = silent != null, keyboard = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Go), actions = KeyboardActions { probe() },
            trailing = { if (probing) Spinner() else GlassIconButton(Glyph.ChevronRight, t("Connect"), probe, size = 34.dp, enabled = address.isNotBlank()) })
        silent?.let { host ->
            Text(if (vpn) t("No camera answered at %s. The phone is using a VPN, which can block the way. Turn it off, then try again.", host)
                else if (wifi.connected || hotspot) t("No camera answered at %s. Check the address and turn on remote shooting on the camera.", host) else t("No camera answered at %s. The phone is not on Wi-Fi.", host),
                style = ScaiType.caption, color = ScaiColors.Bad, modifier = Modifier.padding(horizontal = 4.dp).semantics { liveRegion = LiveRegionMode.Polite })
        }
    }

    SectionHeader(t("Join the camera's own Wi-Fi"))
    GlassCard(padding = PaddingValues(12.dp), gap = 10.dp) {
        GlassTextField(ssid, { ssid = it }, t("Network name, starts with DIRECT-"), icon = Glyph.Wifi, keyboard = KeyboardOptions(imeAction = ImeAction.Next))
        GlassTextField(password, { password = it }, t("Password shown on the camera"), icon = Glyph.Lock, keyboard = KeyboardOptions(keyboardType = KeyboardType.Password), transformation = PasswordVisualTransformation())
        GlassButton(t("Join network"), { vm.graph.connection.joinCameraWifi(ssid.trim(), password) }, Modifier.fillMaxWidth(), Glyph.Connect, enabled = ssid.isNotBlank())
        Text(t("Android will ask you to confirm. This network has no internet; SCAI uses it only for the camera."), style = ScaiType.caption, color = ScaiColors.TextTertiary, modifier = Modifier.padding(horizontal = 4.dp))
    }
}

private const val DEFAULT_CAMERA_IP = "192.168.122.1"

// ------------------------------------------------------------------------------------------------ Bluetooth

@Composable
private fun BleSection(vm: AppViewModel, onGuide: () -> Unit) {
    val ble = vm.graph.connection.ble
    val st by ble.status.collectAsState()
    val found by ble.found.collectAsState()
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    val permissions = remember { ConnectionPermissions.bluetooth(Build.VERSION.SDK_INT).toTypedArray() }
    // Android 10 and 11 tie Bluetooth scanning to location: the permission, and Location switched on.
    val byLocation = ConnectionPermissions.FINE_LOCATION in permissions
    val scan: () -> Unit = {
        if (byLocation && !context.getSystemService(LocationManager::class.java).isLocationEnabled)
            vm.toast("Turn on Location on this phone first. This Android version needs it to search over Bluetooth.", ToastKind.PROBLEM)
        else ble.startScan()
    }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { r ->
        if (r.values.all { it }) scan()
        else vm.toast(if (byLocation) "Allow the location permission so that SCAI can search over Bluetooth." else "Allow Bluetooth so that SCAI can find the camera.", ToastKind.PROBLEM)
    }
    if (!ble.isAvailable) { SectionHeader(t("Bluetooth remote")); UnavailableNote(t("This phone has no Bluetooth LE. Use USB-C or Wi-Fi.")); return }
    val scanning = st.state == BleState.SCANNING
    SectionHeader(t("Bluetooth remote")) {
        GlassButton(if (scanning) t("Stop") else t("Scan"), {
            if (scanning) ble.stopScan()
            else if (!ble.isEnabled) vm.toast("Turn on Bluetooth on this phone first.", ToastKind.PROBLEM)
            else if (context.has(permissions)) scan() else ask.launch(permissions)
        }, icon = if (scanning) Glyph.Close else Glyph.BluetoothSearch)
    }
    st.message?.let { UnavailableNote(t(it), icon = Glyph.Info) }
    if (byLocation && !context.has(permissions))
        UnavailableNote(t("This Android version asks for the location permission to search over Bluetooth. SCAI uses it only to find cameras, never to see where you are."), icon = Glyph.Shield)
    GlassCard {
        if (found.isEmpty()) SettingRow(t("No camera found yet"), t("On the camera, turn on Bluetooth Rmt Ctrl and choose Pairing."), Glyph.Bluetooth, Tone.Blue, onClick = onGuide)
        found.forEachIndexed { i, c ->
            if (i > 0) Hairline()
            val connected = st.device?.address == c.address && st.state == BleState.READY
            SettingRow(t(c.name), listOfNotNull(if (c.bonded) t("Paired") else null, if (c.rssi != 0) "${c.rssi} dBm" else null, c.address).joinToString(FACTS), Glyph.Camera, Tone.Blue) {
                if (connected) StatusPill(t("Ready"), ScaiColors.Good)
                else GlassButton(t(if (st.state == BleState.CONNECTING || st.state == BleState.BONDING) "Pairing…" else "Connect"), {
                    if (Build.VERSION.SDK_INT >= 31 && ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) != PackageManager.PERMISSION_GRANTED) ask.launch(permissions)
                    else scope.launch { if (ble.connect(c.address)) vm.graph.settings.setLastBle(c.address) }
                })
            }
        }
    }
    if (st.state == BleState.READY) {
        GlassCard(padding = PaddingValues(16.dp), gap = 14.dp) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                // Not in this screen's scope: the release must be sent even if the screen goes away meanwhile.
                HoldButton("AF", t("Hold to focus"), { vm.viewModelScope.launch { ble.halfPress(true) } }, { vm.viewModelScope.launch { ble.halfPress(false) } })
                GlassIconButton(Glyph.Camera, t("Shutter button"), { scope.launch { ble.shutter() } }, size = 64.dp)
                GlassIconButton(Glyph.Record, t("Record"), { scope.launch { ble.toggleRecord() } }, size = 64.dp, active = st.recording, tone = Tone.Red)
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceEvenly, verticalAlignment = Alignment.CenterVertically) {
                GlassIconButton(Glyph.Back, t("Focus nearer"), { scope.launch { ble.focus(-0x30) } }, size = 46.dp)
                GlassIconButton(Glyph.Forward, t("Focus farther"), { scope.launch { ble.focus(0x30) } }, size = 46.dp)
                GlassIconButton(Glyph.ZoomOut, t("Zoom the lens out"), { scope.launch { ble.zoom(false) } }, size = 46.dp)
                GlassIconButton(Glyph.ZoomIn, t("Zoom the lens in"), { scope.launch { ble.zoom(true) } }, size = 46.dp)
            }
        }
        st.wifiSsid?.let { name ->
            GlassCard { SettingRow(name, t("The camera sent its Wi-Fi details over Bluetooth."), Glyph.Wifi, Tone.Teal) { GlassButton(t("Join"), { vm.graph.connection.joinCameraWifi(name, st.wifiPassphrase) }) } }
        }
    }
    UnavailableNote(t("Experimental. Bluetooth is only a remote button: shoot, record, focus, zoom. For the picture and settings use USB-C or Wi-Fi. Sony does not publish this protocol, so SCAI relies on commands documented by the community."), icon = Glyph.Info)
}

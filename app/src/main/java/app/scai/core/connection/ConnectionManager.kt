package app.scai.core.connection

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbManager
import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.wifi.WifiManager
import android.net.wifi.WifiNetworkSpecifier
import android.os.Build
import androidx.core.content.ContextCompat
import app.scai.core.ble.SonyBleRemote
import app.scai.core.camera.CameraSession
import app.scai.core.camera.ConnectionKind
import app.scai.core.camera.MediaKind
import app.scai.core.camera.SessionEvent
import app.scai.core.camera.TransferOrigin
import app.scai.core.log.LogLevel
import app.scai.core.log.ProtocolTrace
import app.scai.core.log.ScaiLog
import app.scai.core.log.TracingPtpTransport
import app.scai.core.sony.SonyPtpCamera
import app.scai.core.ptp.PtpIpTransport
import app.scai.core.ptp.PtpOp
import app.scai.core.ptp.PtpSession
import app.scai.core.ptp.UsbPtpTransport
import app.scai.core.remoteapi.DiscoveredCamera
import app.scai.core.remoteapi.RemoteApiCamera
import app.scai.core.remoteapi.RemoteApiClient
import app.scai.core.remoteapi.SsdpDiscovery
import app.scai.core.sony.PtpCardSession
import app.scai.core.transfer.TransferManager
import app.scai.settings.SettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.net.Inet4Address
import java.net.InetSocketAddress
import java.net.Socket
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class UsbCameraMode { PC_REMOTE_OR_MTP, USB_STREAMING, MASS_STORAGE, UNKNOWN }

data class UsbCamera(
    val deviceName: String,
    val productName: String,
    val vendorId: Int,
    val productId: Int,
    val mode: UsbCameraMode,
    val hasPermission: Boolean,
)

sealed interface LinkState {
    data object Idle : LinkState
    data class Connecting(val kind: ConnectionKind, val step: String) : LinkState
    data class Connected(val session: CameraSession) : LinkState
    data class Reconnecting(val kind: ConnectionKind, val attempt: Int, val reason: String) : LinkState
    data class Failed(val kind: ConnectionKind?, val title: String, val message: String) : LinkState
}

data class DiagEntry(val time: Long, val level: Char, val message: String) {
    override fun toString() = "${SimpleDateFormat("HH:mm:ss.SSS", Locale.US).format(Date(time))} $level $message"
}

data class WifiInfoSnapshot(
    val connected: Boolean,
    val ssid: String?,
    val rssi: Int?,
    val linkSpeedMbps: Int?,
    val frequencyMhz: Int?,
    val gateway: String?,
    val ipAddress: String?,
)

class ConnectionManager(
    private val context: Context,
    private val settings: SettingsRepository,
    private val transfers: TransferManager,
    private val scope: CoroutineScope,
) {
    private val usbManager = context.getSystemService(UsbManager::class.java)
    private val connectivity = context.getSystemService(ConnectivityManager::class.java)
    private val wifiManager = context.applicationContext.getSystemService(WifiManager::class.java)

    private val _state = MutableStateFlow<LinkState>(LinkState.Idle)
    val state: StateFlow<LinkState> = _state
    private val _session = MutableStateFlow<CameraSession?>(null)
    val session: StateFlow<CameraSession?> = _session
    private val _usb = MutableStateFlow<List<UsbCamera>>(emptyList())
    val usbCameras: StateFlow<List<UsbCamera>> = _usb
    private val _discovered = MutableStateFlow<List<DiscoveredCamera>>(emptyList())
    val discovered: StateFlow<List<DiscoveredCamera>> = _discovered
    private val _searching = MutableStateFlow(false)
    val searching: StateFlow<Boolean> = _searching
    /** Diagnostics view of the central log (all modules, not only connection events). */
    val diagnostics: StateFlow<List<DiagEntry>> = ScaiLog.entries
        .map { list -> list.map { DiagEntry(it.timeMillis, it.level.letter, "${it.tag}: ${it.message}" + (it.error?.let { e -> " — $e" } ?: "")) } }
        .stateIn(scope, SharingStarted.Eagerly, emptyList())

    /** PTP traffic of the current/last session, exported with the diagnostics report. */
    val trace = ProtocolTrace().apply {
        summarise(PtpOp.GetObject, SonyPtpCamera.LIVE_VIEW_HANDLE)
        summarise(PtpOp.SonyGetAllDevicePropData)
    }
    private val _wifi = MutableStateFlow(WifiInfoSnapshot(false, null, null, null, null, null, null))
    val wifi: StateFlow<WifiInfoSnapshot> = _wifi
    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 16)
    val messages = _messages.asSharedFlow()

    val ble = SonyBleRemote(context)

    private val connectMutex = Mutex()
    private var sessionJob: Job? = null
    private var wifiNetwork: Network? = null
    private var specifierCallback: ConnectivityManager.NetworkCallback? = null
    private var lastTarget: Target? = null
    private var userDisconnected = false

    private sealed interface Target {
        data class Usb(val deviceName: String) : Target
        data class Wifi(val camera: DiscoveredCamera?, val host: String) : Target
    }

    fun log(level: Char, msg: String) {
        ScaiLog.log(when (level) { 'E' -> LogLevel.ERROR; 'W' -> LogLevel.WARN; 'D' -> LogLevel.DEBUG; else -> LogLevel.INFO }, TAG, msg)
    }

    /** USB devices that were unplugged; the session for them must not try to reconnect. */
    private val detachedUsb = java.util.Collections.synchronizedSet(HashSet<String>())

    // ------------------------------------------------------------------ USB

    private val permissionAction = "${context.packageName}.USB_PERMISSION"

    private val usbReceiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, intent: Intent) {
            val device: UsbDevice? = if (Build.VERSION.SDK_INT >= 33) intent.getParcelableExtra(UsbManager.EXTRA_DEVICE, UsbDevice::class.java)
            else @Suppress("DEPRECATION") intent.getParcelableExtra(UsbManager.EXTRA_DEVICE)
            when (intent.action) {
                UsbManager.ACTION_USB_DEVICE_ATTACHED -> { refreshUsb(); device?.let { onUsbAttached(it) } }
                UsbManager.ACTION_USB_DEVICE_DETACHED -> { refreshUsb(); device?.let { onUsbDetached(it) } }
                permissionAction -> {
                    val granted = intent.getBooleanExtra(UsbManager.EXTRA_PERMISSION_GRANTED, false)
                    refreshUsb()
                    log('I', "USB permission ${if (granted) "granted" else "denied"} for ${device?.productName}")
                    if (granted && device != null) scope.launch { connectUsb(device) }
                    else if (!granted) _state.value = LinkState.Failed(ConnectionKind.USB_PTP_REMOTE, "USB access not allowed",
                        "Tap \"Allow USB access\" and choose Allow when Android asks.")
                }
            }
        }
    }

    private fun registerUsbReceiver() {
        val f = IntentFilter().apply {
            addAction(UsbManager.ACTION_USB_DEVICE_ATTACHED)
            addAction(UsbManager.ACTION_USB_DEVICE_DETACHED)
            addAction(permissionAction)
        }
        ContextCompat.registerReceiver(context, usbReceiver, f, ContextCompat.RECEIVER_NOT_EXPORTED)
    }

    fun refreshUsb() {
        val list = usbManager?.deviceList?.values.orEmpty()
            .filter { it.vendorId == UsbPtpTransport.SONY_VENDOR_ID }
            .map { d ->
                UsbCamera(
                    deviceName = d.deviceName,
                    productName = d.productName ?: "Sony USB device",
                    vendorId = d.vendorId, productId = d.productId,
                    mode = when {
                        UsbPtpTransport.hasVideoInterface(d) -> UsbCameraMode.USB_STREAMING
                        UsbPtpTransport.findPtpInterface(d) != null -> UsbCameraMode.PC_REMOTE_OR_MTP
                        UsbPtpTransport.hasMassStorageInterface(d) -> UsbCameraMode.MASS_STORAGE
                        else -> UsbCameraMode.UNKNOWN
                    },
                    hasPermission = usbManager.hasPermission(d),
                )
            }
        _usb.value = list
    }

    fun usbDevice(name: String): UsbDevice? = usbManager?.deviceList?.get(name)

    /** Called from MainActivity when launched by USB_DEVICE_ATTACHED (permission is pre-granted). */
    fun onUsbAttached(device: UsbDevice) {
        if (device.vendorId != UsbPtpTransport.SONY_VENDOR_ID) return
        refreshUsb()
        log('I', "Sony USB device attached: ${device.productName} (%04X)".format(device.productId))
        val cam = _usb.value.firstOrNull { it.deviceName == device.deviceName } ?: return
        if (cam.mode == UsbCameraMode.PC_REMOTE_OR_MTP && _session.value == null) {
            if (usbManager.hasPermission(device)) scope.launch { connectUsb(device) } else requestUsbPermission(device)
        }
    }

    private fun onUsbDetached(device: UsbDevice) {
        val t = lastTarget
        if (t is Target.Usb && t.deviceName == device.deviceName) {
            detachedUsb += device.deviceName
            log('W', "Camera USB cable disconnected")
            scope.launch { closeSession("USB cable disconnected", reconnect = false) }
            _state.value = LinkState.Failed(ConnectionKind.USB_PTP_REMOTE, "Camera disconnected", "The USB cable was unplugged. Plug it back in to continue.")
        }
    }

    fun requestUsbPermission(device: UsbDevice) {
        val intent = Intent(permissionAction).setPackage(context.packageName)
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or (if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0)
        usbManager.requestPermission(device, PendingIntent.getBroadcast(context, 1, intent, flags))
    }

    suspend fun connectUsb(device: UsbDevice) = connectMutex.withLock {
        userDisconnected = false
        if (!usbManager.hasPermission(device)) { requestUsbPermission(device); return@withLock }
        detachedUsb -= device.deviceName
        closeSessionLocked()
        lastTarget = Target.Usb(device.deviceName)
        _state.value = LinkState.Connecting(ConnectionKind.USB_PTP_REMOTE, "Opening USB connection")
        log('I', "Connecting over USB to ${device.productName}")
        try {
            val session = withContext(Dispatchers.IO) { openUsbSession(device) }
            attach(session)
        } catch (e: Exception) {
            log('E', "USB connection failed: ${e.message}")
            _state.value = LinkState.Failed(ConnectionKind.USB_PTP_REMOTE, "Could not connect over USB", explainUsb(e))
        }
    }

    private suspend fun openUsbSession(device: UsbDevice): CameraSession {
        if (UsbPtpTransport.hasVideoInterface(device)) {
            throw IllegalStateException("USB_STREAMING")
        }
        trace.clear()
        val transport = TracingPtpTransport(UsbPtpTransport.open(usbManager, device), trace)
        log('I', "USB interfaces: " + (0 until device.interfaceCount).joinToString { i ->
            device.getInterface(i).let { "#$i class=${it.interfaceClass}/${it.interfaceSubclass} eps=${it.endpointCount}" } })
        val ptp = PtpSession(transport)
        // Peek at the operations to choose PC Remote vs MTP card access.
        val info = runCatching { ptp.exclusive { refreshDeviceInfo() } }.getOrElse { ptp.close(); throw it }
        return if (info.supports(PtpOp.SonySdioConnect)) {
            _state.value = LinkState.Connecting(ConnectionKind.USB_PTP_REMOTE, "Starting remote control")
            SonyPtpCamera(ptp, ConnectionKind.USB_PTP_REMOTE, transfers, scope) { settings.current.transfer.cameraSaveTarget.ptpValue }
                .also { cam -> runCatching { cam.start() }.onFailure { cam.close(); throw it } }
        } else {
            _state.value = LinkState.Connecting(ConnectionKind.USB_MTP, "Reading memory card")
            PtpCardSession(ptp, scope) { settings.current.transfer.autoImportNewCardFiles && settings.current.transfer.overUsb }
                .also { cam -> runCatching { cam.start() }.onFailure { cam.close(); throw it } }
        }
    }

    private fun explainUsb(e: Exception): String = when {
        e.message == "USB_STREAMING" -> "The camera is in USB Streaming mode. Open Monitor and choose the external video source, or set the camera's USB mode to PC Remote for control."
        e.message?.contains("claim", true) == true -> "Another app is using the camera (for example Files or Photos import). Close it, unplug and reconnect the cable."
        e.message?.contains("permission", true) == true -> "Android did not allow USB access. Tap \"Allow USB access\"."
        else -> "${e.message}. Check the cable, set the camera's USB connection mode to \"PC Remote\" (control) or \"MTP\" (import), then try again."
    }

    // ------------------------------------------------------------------ Wi-Fi

    private fun registerWifiCallback() {
        val req = NetworkRequest.Builder().addTransportType(NetworkCapabilities.TRANSPORT_WIFI).build()
        runCatching {
            // The flags constructor exists only on API 31+; on Android 10/11 it threw NoSuchMethodError.
            val cb = if (Build.VERSION.SDK_INT >= 31) WifiMonitor(ConnectivityManager.NetworkCallback.FLAG_INCLUDE_LOCATION_INFO) else WifiMonitor()
            connectivity.registerNetworkCallback(req, cb)
        }.onFailure { log('W', "Wi-Fi monitoring unavailable: ${it.message}") }
    }

    private inner class WifiMonitor : ConnectivityManager.NetworkCallback {
        constructor() : super()
        @androidx.annotation.RequiresApi(31) constructor(flags: Int) : super(flags)

        override fun onAvailable(network: Network) { if (specifierCallback == null) wifiNetwork = network; updateWifi(network, null, null) }
        override fun onLost(network: Network) {
            if (wifiNetwork == network) wifiNetwork = null
            _wifi.value = WifiInfoSnapshot(false, null, null, null, null, null, null)
        }
        override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) = updateWifi(network, caps, null)
        override fun onLinkPropertiesChanged(network: Network, lp: LinkProperties) = updateWifi(network, null, lp)
    }

    private fun updateWifi(network: Network, capsIn: NetworkCapabilities?, lpIn: LinkProperties?) {
        val caps = capsIn ?: connectivity.getNetworkCapabilities(network)
        val lp = lpIn ?: connectivity.getLinkProperties(network)
        // WifiInfo is carried in NetworkCapabilities from API 31; older releases use WifiManager.
        @Suppress("DEPRECATION")
        val info = (caps?.transportInfo as? android.net.wifi.WifiInfo)
            ?: if (Build.VERSION.SDK_INT < 31) wifiManager?.connectionInfo else null
        val gateway = lp?.routes?.firstOrNull { it.isDefaultRoute && it.gateway is Inet4Address }?.gateway?.hostAddress
        val ip = lp?.linkAddresses?.firstOrNull { it.address is Inet4Address }?.address?.hostAddress
        _wifi.value = WifiInfoSnapshot(
            connected = true,
            ssid = info?.ssid?.trim('"')?.takeIf { it != WifiManager.UNKNOWN_SSID.trim('"') && it.isNotBlank() },
            rssi = info?.rssi?.takeIf { it > -127 },
            linkSpeedMbps = info?.linkSpeed?.takeIf { it > 0 },
            frequencyMhz = info?.frequency?.takeIf { it > 0 },
            gateway = gateway ?: _wifi.value.gateway,
            ipAddress = ip ?: _wifi.value.ipAddress,
        )
    }

    /** Joins the camera's Wi-Fi Direct network from inside the app (Android 10+ specifier). */
    fun joinCameraWifi(ssid: String, passphrase: String?) {
        specifierCallback?.let { runCatching { connectivity.unregisterNetworkCallback(it) } }
        val spec = WifiNetworkSpecifier.Builder().setSsid(ssid).apply { if (!passphrase.isNullOrEmpty()) setWpa2Passphrase(passphrase) }.build()
        val req = NetworkRequest.Builder()
            .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
            .removeCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .setNetworkSpecifier(spec).build()
        _state.value = LinkState.Connecting(ConnectionKind.WIFI_REMOTE_API, "Joining $ssid — approve on screen if Android asks")
        log('I', "Requesting Wi-Fi network $ssid")
        val cb = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                wifiNetwork = network
                connectivity.bindProcessToNetwork(network)
                log('I', "Joined camera Wi-Fi $ssid")
                updateWifi(network, null, null)
                scope.launch { delay(1200); discoverWifi(autoConnect = true) }
            }
            override fun onUnavailable() {
                log('W', "Could not join $ssid")
                _state.value = LinkState.Failed(ConnectionKind.WIFI_REMOTE_API, "Could not join the camera's Wi-Fi",
                    "Make sure the camera is showing its SSID/QR screen (\"Ctrl w/ Smartphone\" or \"PC Remote\") and the password is correct.")
            }
            override fun onLost(network: Network) { log('W', "Camera Wi-Fi lost") }
        }
        specifierCallback = cb
        runCatching { connectivity.requestNetwork(req, cb, 60_000) }
            .onFailure { log('E', "Wi-Fi request failed: ${it.message}") }
    }

    /** Ensures all sockets use Wi-Fi (camera networks have no internet; Android would prefer mobile data). */
    private fun bindToWifi(): Network? {
        val n = wifiNetwork ?: connectivity.allNetworks.firstOrNull {
            connectivity.getNetworkCapabilities(it)?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
        }
        if (n != null) connectivity.bindProcessToNetwork(n)
        return n
    }

    suspend fun discoverWifi(autoConnect: Boolean = false) {
        if (_searching.value) return
        _searching.value = true
        try {
            val network = bindToWifi()
            if (network == null) {
                _state.value = LinkState.Failed(ConnectionKind.WIFI_REMOTE_API, "Not on the camera's Wi-Fi",
                    "Connect this phone to the camera's Wi-Fi network (DIRECT-xxxx) or join it from the Connect tab.")
                return
            }
            val lock = wifiManager?.createMulticastLock("scai-ssdp")?.apply { setReferenceCounted(false); acquire() }
            val found = try {
                withContext(Dispatchers.IO) { SsdpDiscovery.search(network) }
            } finally { lock?.release() }
            val withGateway = found.toMutableList()
            val gw = _wifi.value.gateway
            if (found.isEmpty() && gw != null) {
                log('I', "SSDP found nothing; probing gateway $gw")
                probeHost(gw)?.let { withGateway += it }
            }
            _discovered.value = withGateway
            log('I', "Wi-Fi discovery found ${withGateway.size} camera(s)")
            if (autoConnect && withGateway.size == 1 && _session.value == null) connectWifi(withGateway.first())
        } catch (e: Exception) {
            log('E', "Discovery failed: ${e.message}")
        } finally {
            _searching.value = false
        }
    }

    /** Probes a host for the Remote API (8080/10000) and PTP/IP (15740). */
    suspend fun probeHost(host: String): DiscoveredCamera? = withContext(Dispatchers.IO) {
        val network = bindToWifi()
        for (port in listOf(8080, 10000)) {
            val base = "http://$host:$port/sony"
            val ok = runCatching { RemoteApiClient(base, network).camera("getVersions", timeoutMs = 2500) }.isSuccess
            if (ok) return@withContext DiscoveredCamera(host, "Sony camera", "", base, false, base)
        }
        val ptp = runCatching {
            (network?.socketFactory?.createSocket() ?: Socket()).use { it.connect(InetSocketAddress(host, PtpIpTransport.PORT), 2500) }
        }.isSuccess
        if (ptp) DiscoveredCamera(host, "Sony camera (PC Remote)", "", null, true, "ptpip://$host") else null
    }

    suspend fun connectWifi(cam: DiscoveredCamera) = connectMutex.withLock {
        userDisconnected = false
        closeSessionLocked()
        lastTarget = Target.Wifi(cam, cam.host)
        settings.setLastWifiHost(cam.host)
        val network = bindToWifi()
        try {
            val session: CameraSession = withContext(Dispatchers.IO) {
                if (cam.remoteApiBase != null) {
                    _state.value = LinkState.Connecting(ConnectionKind.WIFI_REMOTE_API, "Starting remote shooting on ${cam.friendlyName}")
                    log('I', "Connecting via Camera Remote API ${cam.remoteApiBase}")
                    RemoteApiCamera(RemoteApiClient(cam.remoteApiBase, network), cam, transfers, scope).also { it.start() }
                } else {
                    _state.value = LinkState.Connecting(ConnectionKind.WIFI_PTP_IP, "Pairing — confirm on the camera if asked")
                    log('I', "Connecting via PTP/IP to ${cam.host}")
                    trace.clear()
                    val transport = TracingPtpTransport(PtpIpTransport.connect(cam.host, settings.installationGuid, "SCAI ${Build.MODEL}",
                        network?.socketFactory ?: javax.net.SocketFactory.getDefault()), trace)
                    val ptp = PtpSession(transport)
                    SonyPtpCamera(ptp, ConnectionKind.WIFI_PTP_IP, transfers, scope) { settings.current.transfer.cameraSaveTarget.ptpValue }
                        .also { c -> runCatching { c.start() }.onFailure { c.close(); throw it } }
                }
            }
            attach(session)
        } catch (e: Exception) {
            log('E', "Wi-Fi connection failed: ${e.message}")
            val kind = if (cam.remoteApiBase != null) ConnectionKind.WIFI_REMOTE_API else ConnectionKind.WIFI_PTP_IP
            _state.value = LinkState.Failed(kind, "Could not connect over Wi-Fi",
                (e.message ?: "Unknown error") + ". On the camera, start \"Ctrl w/ Smartphone\" or \"PC Remote\" (Wi-Fi) and keep the phone on its network.")
        }
    }

    // ------------------------------------------------------------------ session lifecycle

    private fun attach(session: CameraSession) {
        _session.value = session
        transfers.session = session
        _state.value = LinkState.Connected(session)
        log('I', "Connected: ${session.identity.model} via ${session.kind} (fw ${session.identity.firmware})")
        log('I', "Capabilities: ${session.capabilities.value.sorted().joinToString()}")
        CameraSessionServiceStarter.start(context)
        sessionJob = scope.launch {
            session.events.collect { ev ->
                when (ev) {
                    is SessionEvent.Disconnected -> {
                        log('W', "Session lost: ${ev.reason}")
                        // Separate coroutine: closing cancels this collector.
                        // An unplugged USB camera is not reconnected (the detach handler owns that state).
                        val t = lastTarget
                        val unplugged = t is Target.Usb && (t.deviceName in detachedUsb || usbDevice(t.deviceName) == null)
                        scope.launch { closeSession(ev.reason, reconnect = !userDisconnected && !unplugged) }
                    }
                    is SessionEvent.Message -> { log('I', ev.text); _messages.tryEmit(ev.text) }
                    is SessionEvent.NewRemoteMedia -> {
                        val t = settings.current.transfer
                        val allowed = t.autoTransfer && (if (session.kind.isUsb) t.overUsb else t.overWifi) &&
                            (ev.item.kind != MediaKind.VIDEO || t.transferVideos)
                        if (allowed) {
                            val n = transfers.enqueue(listOf(ev.item),
                                if (ev.item.kind == MediaKind.VIDEO) TransferOrigin.RECORDED_MOVIE else TransferOrigin.AUTO_IMPORT)
                            if (n > 0) log('I', "Auto transfer queued ${ev.item.name}")
                        }
                    }
                    else -> {}
                }
            }
        }
    }

    private suspend fun closeSessionLocked() {
        sessionJob?.cancel(); sessionJob = null
        val s = _session.value ?: return
        _session.value = null
        transfers.session = null
        runCatching { withTimeoutOrNull(4000) { s.close() } }
    }

    private suspend fun closeSession(reason: String, reconnect: Boolean) {
        connectMutex.withLock { closeSessionLocked() }
        if (reconnect) reconnectLoop(reason) else if (_state.value is LinkState.Connected) _state.value = LinkState.Idle
    }

    /** Graceful recovery with backoff; keeps transfers and UI state intact. */
    private suspend fun reconnectLoop(reason: String) {
        val target = lastTarget ?: run { _state.value = LinkState.Idle; return }
        val kind = if (target is Target.Usb) ConnectionKind.USB_PTP_REMOTE else if ((target as? Target.Wifi)?.camera?.remoteApiBase != null) ConnectionKind.WIFI_REMOTE_API else ConnectionKind.WIFI_PTP_IP
        for (attempt in 1..6) {
            if (userDisconnected) return
            if (target is Target.Usb && target.deviceName in detachedUsb) return
            _state.value = LinkState.Reconnecting(kind, attempt, reason)
            delay(1000L * attempt)
            when (target) {
                is Target.Usb -> {
                    refreshUsb()
                    val dev = usbDevice(target.deviceName) ?: usbManager.deviceList.values.firstOrNull { it.vendorId == UsbPtpTransport.SONY_VENDOR_ID }
                    if (dev != null && usbManager.hasPermission(dev)) connectUsb(dev)
                }
                is Target.Wifi -> {
                    val cam = target.camera ?: probeHost(target.host)
                    if (cam != null) connectWifi(cam)
                }
            }
            if (_state.value is LinkState.Connected) { log('I', "Reconnected after $attempt attempt(s)"); return }
        }
        _state.value = LinkState.Failed(kind, "Connection lost", "$reason. SCAI tried to reconnect 6 times. Check the camera and connect again.")
    }

    fun retryLast() {
        when (val t = lastTarget) {
            is Target.Usb -> usbDevice(t.deviceName)?.let { scope.launch { connectUsb(it) } }
            is Target.Wifi -> scope.launch { (t.camera ?: probeHost(t.host))?.let { connectWifi(it) } }
            null -> {}
        }
    }

    suspend fun disconnect() {
        userDisconnected = true
        connectMutex.withLock { closeSessionLocked() }
        specifierCallback?.let { runCatching { connectivity.unregisterNetworkCallback(it) } }
        specifierCallback = null
        connectivity.bindProcessToNetwork(null)
        _state.value = LinkState.Idle
        log('I', "Disconnected by user")
    }

    fun diagnosticsReport(): String = buildString {
        appendLine("SCAI diagnostics — ${Date()}")
        appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT}), ABI ${Build.SUPPORTED_ABIS.joinToString()}")
        appendLine("USB host: ${context.packageManager.hasSystemFeature("android.hardware.usb.host")}")
        appendLine("External camera: ${context.packageManager.hasSystemFeature("android.hardware.camera.external")}")
        appendLine("Link: ${_state.value}")
        _session.value?.let { s ->
            appendLine("Camera: ${s.identity} via ${s.kind}")
            appendLine("Capabilities: ${s.capabilities.value.sorted().joinToString()}")
            s.capabilityEvidence.forEach { (c, why) -> appendLine("  ${if (c in s.capabilities.value) "+" else "-"} $c: $why") }
            appendLine("Status: ${s.status.value}")
            appendLine("Properties (${s.properties.value.size}):")
            s.properties.value.forEach { p -> appendLine("  ${p.code} ${p.label} = ${p.valueLabel}${if (p.writable) "" else " (read-only)"}") }
        }
        appendLine("Wi-Fi: ${_wifi.value}")
        appendLine("USB devices: ${_usb.value}")
        appendLine("BLE: ${ble.status.value.state}")
        appendLine("--- log ---")
        ScaiLog.snapshot().forEach { appendLine(it.toString()) }
        appendLine("--- PTP trace ---")
        append(trace.dump())
    }

    private companion object { const val TAG = "Connection" }

    // Declared last: Kotlin runs initialisers in order, and these use the receiver/fields above.
    init {
        registerUsbReceiver()
        registerWifiCallback()
        refreshUsb()
    }
}

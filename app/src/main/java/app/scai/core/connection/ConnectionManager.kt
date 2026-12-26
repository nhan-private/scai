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
import android.os.SystemClock
import androidx.core.content.ContextCompat
import app.scai.core.ble.SonyBleRemote
import app.scai.core.camera.CameraSession
import app.scai.core.camera.ConnectionKind
import app.scai.core.camera.MediaKind
import app.scai.core.camera.SessionEvent
import app.scai.core.camera.TransferOrigin
import app.scai.core.compat.CameraDatabase
import app.scai.core.log.LogLevel
import app.scai.core.log.ProtocolTrace
import app.scai.core.log.ScaiLog
import app.scai.core.log.TracingPtpTransport
import app.scai.core.sony.SonyPtpCamera
import app.scai.core.sony.WantedFiles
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
import app.scai.settings.FormatFilter
import app.scai.settings.SettingsRepository
import app.scai.settings.TransferSize
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.net.Inet4Address
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.Socket
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class UsbCamera(
    val deviceName: String,
    val productName: String,
    val vendorId: Int,
    val productId: Int,
    val mode: UsbCameraMode,
    val hasPermission: Boolean,
    /** Model name if the USB product string matches a known Sony body (confirmed after connecting). */
    val knownModel: String? = null,
    /** True while SCAI has an open session on this device. */
    val inUse: Boolean = false,
)

sealed interface LinkState {
    data object Idle : LinkState
    /** [again]: an automatic attempt after the connection was lost. */
    data class Connecting(val kind: ConnectionKind, val step: String, val again: Boolean = false) : LinkState
    data class Connected(val session: CameraSession, val sinceMillis: Long = System.currentTimeMillis()) : LinkState
    data class Reconnecting(val kind: ConnectionKind, val attempt: Int, val reason: String) : LinkState
    data class Failed(val kind: ConnectionKind?, val title: String, val message: String) : LinkState

    /** A lost camera is being brought back: SCAI waits for the next attempt or is in the middle of one. */
    val recovering: Boolean get() = this is Reconnecting || this is Connecting && again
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
    private val _hotspotOn = MutableStateFlow(false)
    /** The phone's own hotspot was on when SCAI last looked: see [refreshHotspot]. */
    val hotspotOn: StateFlow<Boolean> = _hotspotOn
    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 16)
    val messages = _messages.asSharedFlow()

    val ble = SonyBleRemote(context)

    private val connectMutex = Mutex()

    /**
     * Bumped by every user or system connect request and by [disconnect]. A reconnect loop remembers the
     * value it started with and stops as soon as it changes, so it can never undo a disconnect the user
     * made during its back-off, nor replace a camera the user switched to (Phase 16 defect P16-D2).
     */
    private val connectEpoch = java.util.concurrent.atomic.AtomicInteger()
    private var sessionJob: Job? = null
    private var wifiNetwork: Network? = null
    private var specifierCallback: ConnectivityManager.NetworkCallback? = null
    private var lastTarget: ConnectionTarget? = null
    /** The discovered camera behind the last Wi-Fi target (for reconnection). */
    private var lastWifiCamera: DiscoveredCamera? = null
    @Volatile private var userDisconnected = false
    /** Grows every time the phone joins a Wi-Fi network: a lost camera is then looked for at once. */
    private val wifiJoins = MutableStateFlow(0)
    /** Sessions opened since the app started; tells a reconnect loop that its own attempt worked. */
    private val opened = java.util.concurrent.atomic.AtomicInteger()
    private val _reconnects = MutableStateFlow(0)
    /** Automatic reconnections performed in this app session (shown in connection status). */
    val reconnectCount: StateFlow<Int> = _reconnects
    /** When Android was asked for access to a device, until it answers. */
    private val askedAt = java.util.concurrent.ConcurrentHashMap<String, Long>()
    /** SCAI has gone on with a camera on the cable, or has looked for one when it was opened. */
    private var cableSeen = false

    private fun event(level: LogLevel, name: String, msg: String, vararg fields: Pair<String, Any?>) =
        ScaiLog.event(level, TAG, name, msg, mapOf(*fields))

    fun log(level: Char, msg: String) {
        ScaiLog.log(when (level) { 'E' -> LogLevel.ERROR; 'W' -> LogLevel.WARN; 'D' -> LogLevel.DEBUG; else -> LogLevel.INFO }, TAG, msg)
    }

    /**
     * Something the user asked for did not work. A camera that is connected all the while stays on the screen, with its live
     * view and controls: then it is only a message.
     */
    private fun notPossible(kind: ConnectionKind, title: String, message: String) {
        if (_session.value == null) _state.value = LinkState.Failed(kind, title, message) else _messages.tryEmit(title)
    }

    /** USB devices that were unplugged; the session for them must not try to reconnect. */
    private val detachedUsb = java.util.Collections.synchronizedSet(HashSet<String>())
    private val unplugged = LinkState.Failed(ConnectionKind.USB_PTP_REMOTE, "Camera disconnected",
        // Android only says that the device is gone, and a camera that is switched off is gone as well.
        "The USB cable was unplugged or the camera was switched off. Plug it back in, or switch the camera on, to continue.")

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
                    device?.let { askedAt -= it.deviceName }
                    refreshUsb()
                    // Unplugged while Android was asking: the question went away by itself, nobody refused.
                    val there = device == null || usbDevice(device.deviceName) != null
                    log('I', "USB permission ${if (granted) "granted" else if (there) "denied" else "no longer needed"} for ${device?.productName}")
                    if (granted && device != null) scope.launch { connectUsb(device) }
                    else if (!granted && there) notPossible(ConnectionKind.USB_PTP_REMOTE, "USB access not allowed",
                        "Under “Cameras on USB-C”, choose Allow, then confirm when Android asks.")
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
                    knownModel = d.productName?.let { CameraDatabase.find(it)?.name },
                    inUse = (lastTarget as? ConnectionTarget.Usb)?.deviceName == d.deviceName && _session.value != null,
                )
            }
        _usb.value = list
    }

    fun usbDevice(name: String): UsbDevice? = usbManager?.deviceList?.get(name)

    /** Called from MainActivity when launched by USB_DEVICE_ATTACHED (permission is pre-granted). */
    fun onUsbAttached(device: UsbDevice) {
        if (device.vendorId != UsbPtpTransport.SONY_VENDOR_ID) return
        cableSeen = true
        refreshUsb()
        log('I', "Sony USB device attached: ${device.productName} (%04X)".format(device.productId))
        val cam = _usb.value.firstOrNull { it.deviceName == device.deviceName } ?: return
        log('I', "USB mode: ${ConnectionPolicy.modeLabel(cam.mode)}")
        if (cam.mode == UsbCameraMode.PC_REMOTE_OR_MTP && _session.value == null && _state.value !is LinkState.Connecting) {
            if (usbManager.hasPermission(device)) scope.launch { connectUsb(device) } else requestUsbPermission(device)
        }
    }

    /**
     * SCAI was opened by the user. Android tells an app about a camera only at the moment it is plugged in; with SCAI closed
     * it shows no more than a quiet notification. A camera that is already on the cable is taken as if it had just been
     * plugged in. Once per run: a connection the user has ended stays ended.
     */
    fun onOpened() {
        if (cableSeen) return
        cableSeen = true
        refreshUsb()
        if (_session.value != null || _state.value != LinkState.Idle) return
        _usb.value.singleOrNull { it.mode == UsbCameraMode.PC_REMOTE_OR_MTP }?.let { usbDevice(it.deviceName) }?.let(::onUsbAttached)
    }

    private fun onUsbDetached(device: UsbDevice) {
        val t = lastTarget
        if (t is ConnectionTarget.Usb && t.deviceName == device.deviceName) {
            detachedUsb += device.deviceName
            log('W', "Camera USB cable disconnected")
            scope.launch { closeSession(null, "USB cable disconnected", reconnect = false) }
            if (!userDisconnected) _state.value = unplugged // after Disconnect the cable may go: nothing is wrong
        }
    }

    /**
     * Has Android ask the user. Requests that come together (one plug-in can reach SCAI more than once) make one question.
     * Later ones ask again, so that *Allow* works even if an answer from Android should ever get lost.
     */
    fun requestUsbPermission(device: UsbDevice) {
        val now = SystemClock.elapsedRealtime()
        if (askedAt[device.deviceName]?.let { now - it < ASK_AGAIN_MS } == true) { log('D', "USB permission already requested for ${device.productName}"); return }
        askedAt[device.deviceName] = now
        log('I', "Asking for access to ${device.productName}")
        val intent = Intent(permissionAction).setPackage(context.packageName)
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or (if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0)
        usbManager.requestPermission(device, PendingIntent.getBroadcast(context, 1, intent, flags))
    }

    /** Joining a camera's Wi-Fi is a step before a connection, not an attempt that is already running. */
    private fun decide(target: ConnectionTarget) =
        ConnectionPolicy.onConnectRequest(_state.value.takeIf { it !== joining } ?: LinkState.Idle, lastTarget, target)

    suspend fun connectUsb(device: UsbDevice, reconnectEpoch: Int? = null) = connectMutex.withLock {
        if (!ownsAttempt(reconnectEpoch)) return@withLock
        val target = ConnectionTarget.Usb(device.deviceName)
        when (decide(target)) {
            ConnectionPolicy.Decision.ALREADY_CONNECTED -> { log('I', "Already connected to ${device.productName}"); return@withLock }
            ConnectionPolicy.Decision.ALREADY_CONNECTING -> { log('I', "Already connecting to ${device.productName}"); return@withLock }
            ConnectionPolicy.Decision.CONNECT -> {}
        }
        if (reconnectEpoch == null) userDisconnected = false
        if (!usbManager.hasPermission(device)) { requestUsbPermission(device); return@withLock }
        detachedUsb -= device.deviceName
        closeSessionLocked()
        lastTarget = target
        val epoch = connectEpoch.get()
        val before = _state.value
        _state.value = LinkState.Connecting(ConnectionKind.USB_PTP_REMOTE, "Opening the USB connection", again = reconnectEpoch != null)
        event(LogLevel.INFO, "connection.connecting", "Connecting over USB to ${device.productName} (%04X:%04X)".format(device.vendorId, device.productId),
            "transport" to "usb", "vid" to "%04X".format(device.vendorId), "pid" to "%04X".format(device.productId))
        try {
            attachUnlessStopped(withContext(Dispatchers.IO) { openUsbSession(device, again = reconnectEpoch != null) }, epoch)
        } catch (e: Exception) {
            val d = ConnectionPolicy.diagnose(ConnectionKind.USB_PTP_REMOTE, e)
            event(LogLevel.ERROR, "connection.failed", "USB connection failed: ${e.javaClass.simpleName}: ${e.message}",
                "transport" to "usb", "title" to d.title, "error" to e.javaClass.simpleName,
                "category" to app.scai.core.error.ErrorMapper.map(e).category)
            val failed = if (device.deviceName in detachedUsb) unplugged else LinkState.Failed(ConnectionKind.USB_PTP_REMOTE, d.title, d.message)
            attemptFailed(epoch, if (reconnectEpoch == null || failed === unplugged) failed else before)
        }
    }

    private suspend fun openUsbSession(device: UsbDevice, again: Boolean): CameraSession {
        if (AdapterSelector.usbStage1(UsbPtpTransport.hasVideoInterface(device)) == AdapterSelector.UsbStage1.UsbStreaming) {
            event(LogLevel.INFO, "connection.adapter", "USB video interface found: USB Streaming mode", "adapter" to AdapterSelector.descriptor(ConnectionKind.USB_STREAMING).id)
            throw IllegalStateException(ConnectionPolicy.USB_STREAMING_MARKER)
        }
        trace.clear()
        val transport = TracingPtpTransport(UsbPtpTransport.open(usbManager, device), trace)
        log('I', "USB interfaces: " + (0 until device.interfaceCount).joinToString { i ->
            device.getInterface(i).let { "#$i class=${it.interfaceClass}/${it.interfaceSubclass} eps=${it.endpointCount}" } })
        val ptp = PtpSession(transport)
        // Peek at the operations to choose PC Remote vs MTP card access.
        val info = runCatching { ptp.exclusive { refreshDeviceInfo() } }.getOrElse { ptp.close(); throw it }
        val kind = AdapterSelector.usbStage2(info)
        event(LogLevel.INFO, "connection.adapter", "Adapter ${AdapterSelector.descriptor(kind).id} for ${info.model}",
            "adapter" to AdapterSelector.descriptor(kind).id, "kind" to kind, "model" to info.model, "sdio" to (kind == ConnectionKind.USB_PTP_REMOTE))
        return if (kind == ConnectionKind.USB_PTP_REMOTE) {
            _state.value = LinkState.Connecting(ConnectionKind.USB_PTP_REMOTE, "Starting remote control", again)
            SonyPtpCamera(ptp, ConnectionKind.USB_PTP_REMOTE, transfers, scope, { settings.current.transfer.cameraSaveTarget.ptpValue },
                pollIntervalMs = { if (AppVisibility.foreground) SonyPtpCamera.POLL_FOREGROUND_MS else SonyPtpCamera.POLL_BACKGROUND_MS },
                wantedFiles = { wantedFiles(ConnectionKind.USB_PTP_REMOTE) }, newestProtocol = { settings.current.newestProtocol })
                .also { cam -> runCatching { cam.start() }.onFailure { cam.close(); throw it } }
        } else {
            _state.value = LinkState.Connecting(ConnectionKind.USB_MTP, "Reading the memory card", again)
            PtpCardSession(ptp, scope) { settings.current.transfer.autoImportNewCardFiles && settings.current.transfer.overUsb }
                .also { cam -> runCatching { cam.start() }.onFailure { cam.close(); throw it } }
        }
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

        override fun onAvailable(network: Network) {
            if (specifierCallback == null) wifiNetwork = network
            updateWifi(network, null, null)
            wifiJoins.update { it + 1 }
        }
        override fun onLost(network: Network) {
            forget(network)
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

    /** [network] is gone. A process that stays bound to it cannot open any connection, not even over another network. */
    private fun forget(network: Network) {
        if (wifiNetwork == network) wifiNetwork = null
        if (connectivity.boundNetworkForProcess == network) bindProcess(null)
    }

    /** What the screen shows while Android joins the camera's network. */
    @Volatile private var joining: LinkState? = null

    /** Joins the camera's Wi-Fi Direct network from inside the app (Android 10+ specifier). */
    fun joinCameraWifi(ssid: String, passphrase: String?) {
        specifierCallback?.let { runCatching { connectivity.unregisterNetworkCallback(it) } }
        // The user's own request: an older attempt to bring a camera back ends. A camera that is connected stays until the new one answers.
        val asked = connectEpoch.incrementAndGet()
        val request = LinkState.Connecting(ConnectionKind.WIFI_REMOTE_API, "Joining $ssid. Confirm if Android asks.")
        joining = request
        if (_session.value == null) _state.value = request
        log('I', "Requesting Wi-Fi network $ssid")
        fun refused() {
            if (connectEpoch.get() == asked) notPossible(ConnectionKind.WIFI_REMOTE_API, "Could not join the camera's Wi-Fi",
                "Keep the camera on the screen that shows its network name and QR code, then check the password.")
        }
        val cb = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                wifiNetwork = network
                connectivity.bindProcessToNetwork(network)
                log('I', "Joined camera Wi-Fi $ssid")
                updateWifi(network, null, null)
                scope.launch {
                    delay(1200)
                    _searching.first { !it }
                    // Android can report the same network again later. The camera is connected by itself only right after the request.
                    if (connectEpoch.get() != asked) return@launch
                    discoverWifi(autoConnect = true)
                    if (connectEpoch.get() != asked) return@launch
                    if (_discovered.value.isEmpty()) { if (!vpnOn()) ConnectionPolicy.NO_ANSWER.let { notPossible(ConnectionKind.WIFI_PTP_IP, it.title, it.message) } }
                    else if (_state.value === request) _state.value = LinkState.Idle // several cameras: the user chooses
                }
            }
            override fun onUnavailable() { log('W', "Could not join $ssid"); refused() }
            override fun onLost(network: Network) { forget(network); log('W', "Camera Wi-Fi lost") }
        }
        specifierCallback = cb
        runCatching {
            // Android accepts only plain ASCII characters in a password.
            val spec = WifiNetworkSpecifier.Builder().setSsid(ssid).apply { if (!passphrase.isNullOrEmpty()) setWpa2Passphrase(passphrase) }.build()
            connectivity.requestNetwork(NetworkRequest.Builder()
                .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
                .removeCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .setNetworkSpecifier(spec).build(), cb, 60_000)
        }.onFailure { log('E', "Wi-Fi request failed: ${it.javaClass.simpleName}: ${it.message}"); refused() }
    }

    /** The Wi-Fi network the phone is on. */
    private fun joinedWifi(): Network? = wifiNetwork ?: connectivity.allNetworks.firstOrNull {
        connectivity.getNetworkCapabilities(it)?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true
    }

    /**
     * Ensures all sockets use Wi-Fi (camera networks have no internet; Android would prefer mobile data). Returns null when
     * connections take the phone's normal way instead: without Wi-Fi, when [host] is a camera on the phone's own hotspot, or
     * when a VPN keeps apps from choosing a network. A VPN that leaves local addresses alone lets the normal way through.
     */
    private fun bindToWifi(host: String? = null): Network? {
        val n = if (host != null && ownHotspot()?.contains(host) == true) null else joinedWifi()
        if (n != null && bindProcess(n)) return n
        bindProcess(null)
        return null
    }

    /** Replaced in tests: false = Android refuses, as it does while a VPN is on. */
    @Volatile internal var bindProcess: (Network?) -> Boolean = { connectivity.bindProcessToNetwork(it) }

    /** Android sends SCAI's connections through a VPN. */
    fun vpnOn(): Boolean = connectivity.getNetworkCapabilities(connectivity.activeNetwork)?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true

    /** The phone's own hotspot, if it is on. */
    private fun ownHotspot(): Hotspot.Link? =
        findHotspot(connectivity.allNetworks.mapNotNullTo(HashSet()) { connectivity.getLinkProperties(it)?.interfaceName }).also { _hotspotOn.value = it != null }

    /** A camera on Wi-Fi can be reached at all: the phone has joined a network or is one itself. */
    private fun onWifi() = joinedWifi() != null || ownHotspot() != null

    /** Looks whether the phone's own hotspot is on. Android does not tell apps when that changes. */
    fun refreshHotspot() { scope.launch(Dispatchers.IO) { ownHotspot() } }

    /** Replaced in tests: a computer has no hotspot. */
    @Volatile internal var findHotspot: (Set<String>) -> Hotspot.Link? = Hotspot::find

    /** Cameras that joined the phone's hotspot: those that announce themselves, otherwise every address where one answers. */
    private suspend fun searchHotspot(own: Hotspot.Link): List<DiscoveredCamera> = withContext(Dispatchers.IO) {
        log('I', "Looking for a camera on this phone's hotspot (${own.name})")
        bindProcess(null)
        runCatching { SsdpDiscovery.search(null, via = own.itf) }.getOrDefault(emptyList()).ifEmpty { remoteShootingAt(own.others()) }
    }

    /** The phone's private address in a Wi-Fi network, and how many of its bits belong to the network. Replaced in tests: a computer is on no Wi-Fi. */
    @Volatile internal var addressIn: (Network) -> Pair<String, Int>? = { n ->
        connectivity.getLinkProperties(n)?.linkAddresses?.firstOrNull { it.address is Inet4Address && it.address.isSiteLocalAddress }
            ?.let { it.address.hostAddress!! to it.prefixLength }
    }

    /**
     * Cameras that do not announce themselves, or whose router does not pass that on: every address near the phone's own is tried.
     * Only while connections are bound to the Wi-Fi network; otherwise a VPN could lead them to somebody else's network.
     */
    private suspend fun searchNeighbours(network: Network): List<DiscoveredCamera> {
        val (own, prefix) = addressIn(network) ?: return emptyList()
        log('I', "No camera announced itself; trying the addresses near the phone's own")
        return remoteShootingAt(Hotspot.neighbours(own, prefix))
    }

    /** The addresses of [hosts] where remote shooting (PTP/IP) answers. */
    private suspend fun remoteShootingAt(hosts: List<String>): List<DiscoveredCamera> = Hotspot.answering(hosts, PtpIpTransport.PORT).map(::remoteShooting)

    private fun remoteShooting(host: String) = DiscoveredCamera(host, "Sony camera (PC Remote)", "", null, true, "ptpip://$host")

    suspend fun discoverWifi(autoConnect: Boolean = false) {
        if (_searching.value) return
        _searching.value = true
        try {
            val joined = joinedWifi()
            val network = bindToWifi()
            val own = ownHotspot()
            if (joined == null && own == null) {
                ConnectionPolicy.NO_WIFI.let { notPossible(ConnectionKind.WIFI_REMOTE_API, it.title, it.message) }
                return
            }
            val lock = wifiManager?.createMulticastLock("scai-ssdp")?.apply { setReferenceCounted(false); acquire() }
            val found = try {
                if (joined == null) emptyList() else withContext(Dispatchers.IO) {
                    val card = if (network != null) null else connectivity.getLinkProperties(joined)?.interfaceName?.let(NetworkInterface::getByName)
                    runCatching { SsdpDiscovery.search(network, via = card) }.onFailure { log('W', "Search: ${it.message}") }.getOrDefault(emptyList())
                }
            } finally { lock?.release() }
            val withGateway = found.toMutableList()
            val gw = _wifi.value.gateway
            if (found.isEmpty() && gw != null) {
                log('I', "SSDP found nothing; probing gateway $gw")
                probeHost(gw)?.let { withGateway += it }
            }
            if (withGateway.isEmpty() && own != null) withGateway += searchHotspot(own)
            if (withGateway.isEmpty() && network != null) withGateway += searchNeighbours(network)
            _discovered.value = withGateway
            log('I', "Wi-Fi discovery found ${withGateway.size} camera(s)")
            if (withGateway.isEmpty() && vpnOn()) ConnectionPolicy.VPN.let { notPossible(ConnectionKind.WIFI_PTP_IP, it.title, it.message) }
            if (autoConnect && withGateway.size == 1) connectWifi(withGateway.first())
        } catch (e: Exception) {
            log('E', "Discovery failed: ${e.message}")
        } finally {
            _searching.value = false
        }
    }

    /** Probes a host for the Remote API (8080/10000) and PTP/IP (15740). */
    suspend fun probeHost(host: String): DiscoveredCamera? = withContext(Dispatchers.IO) {
        val network = bindToWifi(host)
        for (port in listOf(8080, 10000)) {
            val base = "http://$host:$port/sony"
            val ok = runCatching { RemoteApiClient(base, network).camera("getVersions", timeoutMs = 2500) }.isSuccess
            if (ok) return@withContext DiscoveredCamera(host, "Sony camera", "", base, false, base)
        }
        val ptp = runCatching {
            (network?.socketFactory?.createSocket() ?: Socket()).use { it.connect(InetSocketAddress(host, PtpIpTransport.PORT), 2500) }
        }.isSuccess
        if (ptp) remoteShooting(host) else null
    }

    suspend fun connectWifi(cam: DiscoveredCamera, reconnectEpoch: Int? = null) = connectMutex.withLock {
        if (!ownsAttempt(reconnectEpoch)) return@withLock
        val target = ConnectionTarget.Wifi(cam.host, cam.remoteApiBase != null)
        when (decide(target)) {
            ConnectionPolicy.Decision.ALREADY_CONNECTED -> { log('I', "Already connected to ${cam.host}"); return@withLock }
            ConnectionPolicy.Decision.ALREADY_CONNECTING -> { log('I', "Already connecting to ${cam.host}"); return@withLock }
            ConnectionPolicy.Decision.CONNECT -> {}
        }
        if (reconnectEpoch == null) userDisconnected = false
        closeSessionLocked()
        lastTarget = target
        lastWifiCamera = cam
        val epoch = connectEpoch.get()
        val before = _state.value
        settings.setLastWifiHost(cam.host)
        val network = bindToWifi(cam.host)
        try {
            val session: CameraSession = withContext(Dispatchers.IO) {
                val kind = AdapterSelector.wifi(cam.remoteApiBase)
                event(LogLevel.INFO, "connection.adapter", "Adapter ${AdapterSelector.descriptor(kind).id} for ${cam.host}",
                    "transport" to "wifi", "adapter" to AdapterSelector.descriptor(kind).id, "kind" to kind)
                if (kind == ConnectionKind.WIFI_REMOTE_API && cam.remoteApiBase != null) {
                    _state.value = LinkState.Connecting(ConnectionKind.WIFI_REMOTE_API, "Starting remote shooting on ${cam.friendlyName}", again = reconnectEpoch != null)
                    log('I', "Connecting via Camera Remote API ${cam.remoteApiBase}")
                    RemoteApiCamera(RemoteApiClient(cam.remoteApiBase, network), cam, transfers, scope)
                        .also { c -> runCatching { c.start() }.onFailure { runCatching { c.close() }; throw it } }
                } else {
                    _state.value = LinkState.Connecting(ConnectionKind.WIFI_PTP_IP, "Pairing. Confirm on the camera if it asks.", again = reconnectEpoch != null)
                    log('I', "Connecting via PTP/IP to ${cam.host}")
                    trace.clear()
                    val transport = TracingPtpTransport(PtpIpTransport.connect(cam.host, settings.installationGuid, "SCAI ${Build.MODEL}",
                        network?.socketFactory ?: javax.net.SocketFactory.getDefault()), trace)
                    val ptp = PtpSession(transport)
                    SonyPtpCamera(ptp, ConnectionKind.WIFI_PTP_IP, transfers, scope, { settings.current.transfer.cameraSaveTarget.ptpValue },
                        pollIntervalMs = { if (AppVisibility.foreground) SonyPtpCamera.POLL_FOREGROUND_MS else SonyPtpCamera.POLL_BACKGROUND_MS },
                        wantedFiles = { wantedFiles(ConnectionKind.WIFI_PTP_IP) }, newestProtocol = { settings.current.newestProtocol })
                        .also { c -> runCatching { c.start() }.onFailure { c.close(); throw it } }
                }
            }
            attachUnlessStopped(session, epoch)
        } catch (e: Exception) {
            val kind = AdapterSelector.wifi(cam.remoteApiBase)
            val d = ConnectionPolicy.diagnoseWifi(kind, e, onWifi(), vpn = network == null && vpnOn())
            event(LogLevel.ERROR, "connection.failed", "Wi-Fi connection failed: ${e.javaClass.simpleName}: ${e.message}",
                "transport" to "wifi", "kind" to kind, "title" to d.title, "error" to e.javaClass.simpleName,
                "category" to app.scai.core.error.ErrorMapper.map(e).category)
            attemptFailed(epoch, if (reconnectEpoch == null) LinkState.Failed(kind, d.title, d.message) else before)
        }
    }

    /** The files SCAI saves right after a shot over this link, from its settings; null when it saves none. */
    private fun wantedFiles(kind: ConnectionKind): WantedFiles? = settings.current.transfer.let { t ->
        val original = t.size == TransferSize.ORIGINAL
        if (!t.autoTransfer || !(if (kind.isUsb) t.overUsb else t.overWifi)) null
        else WantedFiles(original, raw = original && t.formatFilter != FormatFilter.JPEG_ONLY, picture = t.formatFilter != FormatFilter.RAW_ONLY)
    }

    // ------------------------------------------------------------------ session lifecycle

    /**
     * TEST ONLY: attaches an already-started session, so UI tests can render the real app with a
     * scripted camera. Never called by app code.
     */
    @androidx.annotation.VisibleForTesting
    internal fun attachForTest(session: CameraSession) = attach(session)

    /** The camera answered. If the user pressed Disconnect or Stop meanwhile ([epoch] is over), the new session is closed again. */
    private suspend fun attachUnlessStopped(session: CameraSession, epoch: Int) {
        if (connectEpoch.get() == epoch) attach(session)
        else runCatching { withTimeoutOrNull(4000) { session.close() } }
    }

    /**
     * An attempt did not work. The user's own attempt shows why; an automatic one goes back to what was on the screen
     * before it, so that [ConnectionPolicy.onConnectRequest] never takes an attempt that is over for one that is running.
     */
    private fun attemptFailed(epoch: Int, shown: LinkState) { if (connectEpoch.get() == epoch) _state.value = shown }

    private fun attach(session: CameraSession) {
        opened.incrementAndGet()
        _session.value = session
        transfers.session = session
        _state.value = LinkState.Connected(session)
        refreshUsb() // marks the device in use
        // Only reached after the adapter's start() completed its protocol handshake with the camera.
        event(LogLevel.INFO, "connection.connected", "Connected: ${session.identity.model} via ${session.kind} (fw ${session.identity.firmware})",
            "kind" to session.kind, "adapter" to AdapterSelector.descriptor(session.kind).id, "model" to session.identity.model,
            "firmware" to session.identity.firmware, "link" to session.linkSpeed.name, "protocolLevel" to session.protocolLevel,
            "capabilities" to session.capabilities.value.size)
        log('I', "Capabilities: ${session.capabilities.value.sorted().joinToString()}")
        CameraSessionServiceStarter.start(context)
        sessionJob = scope.launch {
            launch { settings.settings.map { it.transfer.run { listOf(cameraSaveTarget, size, formatFilter, autoTransfer, overUsb, overWifi) } }.distinctUntilChanged().drop(1).collect { session.savingChanged() } }
            session.events.collect { ev ->
                when (ev) {
                    is SessionEvent.Disconnected -> {
                        event(LogLevel.WARN, "connection.lost", "Session lost: ${ev.reason}", "kind" to session.kind, "reason" to ev.reason)
                        // Separate coroutine: closing cancels this collector.
                        // An unplugged USB camera is not reconnected (the detach handler owns that state).
                        val t = lastTarget
                        val present = t !is ConnectionTarget.Usb || (t.deviceName !in detachedUsb && usbDevice(t.deviceName) != null)
                        scope.launch { closeSession(session, ev.reason, reconnect = ConnectionPolicy.shouldReconnect(userDisconnected, t, present)) }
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

    /**
     * A user/system request ([reconnectEpoch] null) starts a new epoch. A reconnect attempt proceeds only if
     * nothing happened since its loop started and the user has not disconnected.
     */
    private fun ownsAttempt(reconnectEpoch: Int?): Boolean {
        if (reconnectEpoch == null) { connectEpoch.incrementAndGet(); return true }
        val ok = !userDisconnected && connectEpoch.get() == reconnectEpoch
        if (!ok) log('I', "Reconnect attempt dropped: the user disconnected or chose another camera")
        return ok
    }

    private suspend fun closeSessionLocked() {
        sessionJob?.cancel(); sessionJob = null
        val s = _session.value ?: return
        _session.value = null
        transfers.session = null
        runCatching { withTimeoutOrNull(4000) { s.close() } }
    }

    /**
     * Ends [lost], or whatever session is open when it is null. A session can report its loss more than once (poll loop,
     * live view) and the user may have connected another camera meanwhile: only the first report for the open session counts.
     */
    private suspend fun closeSession(lost: CameraSession?, reason: String, reconnect: Boolean) {
        val epoch = connectMutex.withLock {
            if (lost != null && _session.value !== lost) return
            closeSessionLocked()
            connectEpoch.get()
        }
        refreshUsb()
        if (reconnect) reconnectLoop(reason, epoch) else if (_state.value is LinkState.Connected) _state.value = LinkState.Idle
    }

    /**
     * Graceful recovery with backoff; keeps transfers and UI state intact. When the phone joins a Wi-Fi network the
     * attempts start again from the first. After the last attempt a Wi-Fi camera is still looked for ([lookAgain]).
     */
    private suspend fun reconnectLoop(reason: String, epoch: Int) {
        val target = lastTarget ?: run { _state.value = LinkState.Idle; return }
        val kind = when (target) {
            is ConnectionTarget.Usb -> ConnectionKind.USB_PTP_REMOTE
            is ConnectionTarget.Wifi -> if (target.remoteApi) ConnectionKind.WIFI_REMOTE_API else ConnectionKind.WIFI_PTP_IP
        }
        val max = ConnectionPolicy.MAX_RECONNECT_ATTEMPTS
        var joins = wifiJoins.value
        var attempt = 1
        while (attempt <= max) {
            if (superseded(epoch)) return
            if (target is ConnectionTarget.Usb && target.deviceName in detachedUsb) { _state.value = unplugged; return }
            _state.value = LinkState.Reconnecting(kind, attempt, reason)
            val wait = ConnectionPolicy.reconnectDelayMs(attempt)
            event(LogLevel.INFO, "connection.reconnect_attempt", "Reconnect attempt $attempt/$max in ${wait / 1000.0} s ($reason)",
                "attempt" to attempt, "max" to max, "waitMs" to wait)
            val before = joins
            if (target is ConnectionTarget.Wifi) joins = awaitWifiJoin(joins, wait) else delay(wait)
            if (superseded(epoch)) return
            val sessions = opened.get()
            when (target) {
                is ConnectionTarget.Usb -> {
                    refreshUsb()
                    val dev = usbDevice(target.deviceName) ?: usbManager.deviceList.values.firstOrNull { it.vendorId == UsbPtpTransport.SONY_VENDOR_ID }
                    if (dev != null && usbManager.hasPermission(dev)) connectUsb(dev, reconnectEpoch = epoch)
                }
                is ConnectionTarget.Wifi -> {
                    val cam = lastWifiCamera?.takeIf { it.host == target.host } ?: probeHost(target.host)
                    if (cam != null) connectWifi(cam, reconnectEpoch = epoch)
                }
            }
            if (reconnected(sessions, attempt) || superseded(epoch)) return
            attempt = if (joins != before) 1 else attempt + 1
        }
        event(LogLevel.WARN, "connection.reconnect_gave_up", "Reconnect gave up after $max attempts", "attempts" to max, "reason" to reason)
        if (target is ConnectionTarget.Wifi) {
            _state.value = ConnectionPolicy.lostOverWifi(reason, onWifi()).let { LinkState.Failed(kind, it.title, it.message) }
            if (lookAgain(target, epoch, joins)) return
        }
        _state.value = LinkState.Failed(kind, "Connection lost", "$reason. SCAI tried to reconnect $max times. Check the camera and connect again.")
    }

    /**
     * A camera that was switched off, got a new battery or was out of reach comes back without a tap: while SCAI is on
     * the screen its address is tried every few seconds, for some minutes. In the background nothing is sent; opening SCAI
     * again goes on. The reason of the loss stays on the screen meanwhile. True when the camera is back or the user has
     * done something else.
     */
    private suspend fun lookAgain(target: ConnectionTarget.Wifi, epoch: Int, joinsSeen: Int): Boolean {
        var joins = joinsSeen
        repeat(ConnectionPolicy.LOOK_AGAIN_TIMES) {
            joins = awaitWifiJoin(joins, ConnectionPolicy.LOOK_AGAIN_EVERY_MS)
            AppVisibility.awaitForeground()
            if (superseded(epoch)) return true
            val found = probeHost(target.host) ?: return@repeat
            if (superseded(epoch)) return true
            val sessions = opened.get()
            connectWifi(lastWifiCamera?.takeIf { it.host == found.host && (it.remoteApiBase == null) == (found.remoteApiBase == null) } ?: found, reconnectEpoch = epoch)
            if (reconnected(sessions, ConnectionPolicy.MAX_RECONNECT_ATTEMPTS)) return true
        }
        return superseded(epoch)
    }

    /** The user disconnected or connected something else since [epoch]: an older reconnect loop ends. */
    private fun superseded(epoch: Int) = userDisconnected || connectEpoch.get() != epoch

    /** Waits [ms], or shorter when the phone joins a Wi-Fi network. Returns the number of joins it has seen. */
    private suspend fun awaitWifiJoin(seen: Int, ms: Long): Int = withTimeoutOrNull(ms) { wifiJoins.first { it != seen } } ?: seen

    /** True when a session was opened since [sessions]; counts it. */
    private fun reconnected(sessions: Int, attempts: Int): Boolean {
        if (opened.get() == sessions) return false
        _reconnects.update { it + 1 }
        event(LogLevel.INFO, "connection.reconnected", "Reconnected after $attempts attempt(s)", "attempts" to attempts)
        return true
    }

    /**
     * "Try again" after [failed]. False when there is nothing to try again with (cable unplugged, no camera chosen yet):
     * the screen then goes to the search.
     */
    fun retry(failed: LinkState.Failed): Boolean {
        val t = lastTarget
        if (failed.kind?.isWifi == true) {
            if (t !is ConnectionTarget.Wifi) return false
            scope.launch { (lastWifiCamera?.takeIf { it.host == t.host } ?: probeHost(t.host))?.let { connectWifi(it) } }
            return true
        }
        refreshUsb()
        val device = (t as? ConnectionTarget.Usb)?.let { usbDevice(it.deviceName) }
            ?: _usb.value.firstOrNull { it.mode == UsbCameraMode.PC_REMOTE_OR_MTP }?.let { usbDevice(it.deviceName) } ?: return false
        scope.launch { connectUsb(device) }
        return true
    }

    suspend fun disconnect() {
        userDisconnected = true
        connectEpoch.incrementAndGet()
        if (_session.value == null) _state.value = LinkState.Idle // an attempt that is under way ends by itself
        connectMutex.withLock { closeSessionLocked() }
        specifierCallback?.let { runCatching { connectivity.unregisterNetworkCallback(it) } }
        specifierCallback = null
        bindProcess(null)
        _state.value = LinkState.Idle
        log('I', "Disconnected by user")
    }

    /**
     * The support report. [extraSections] is inserted before the log (e.g. live-view pipeline
     * measurements that live outside the connection layer).
     */
    fun diagnosticsReport(extraSections: String = ""): String = buildString {
        appendLine("SCAI diagnostics — ${Date()}")
        appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT}), ABI ${Build.SUPPORTED_ABIS.joinToString()}")
        appendLine("USB host: ${context.packageManager.hasSystemFeature("android.hardware.usb.host")}")
        appendLine("External camera: ${context.packageManager.hasSystemFeature("android.hardware.camera.external")}")
        appendLine("Link: ${_state.value}")
        _session.value?.let { s ->
            // The serial number identifies one physical body: shortened so a shared export does not carry it.
            appendLine("Camera: ${s.identity.manufacturer} ${s.identity.model} · firmware ${s.identity.firmware.ifBlank { "?" }} · serial ${ConnectionPolicy.redactSerial(s.identity.serial)} via ${s.kind}")
            appendLine("Capabilities: ${s.capabilities.value.sorted().joinToString()}")
            s.capabilityEvidence.forEach { (c, why) -> appendLine("  ${if (c in s.capabilities.value) "+" else "-"} $c: $why") }
            appendLine("Status: ${s.status.value}")
            appendLine("Properties (${s.properties.value.size}):")
            s.properties.value.forEach { p -> appendLine("  ${p.code} ${p.label} = ${p.valueLabel}${if (p.writable) "" else " (read-only)"}") }
            append(app.scai.core.camera.ControlSupport.report(s.properties.value, s.capabilities.value))
            append(app.scai.core.camera.MediaSupport.report(s.capabilities.value, s.kind, s.status.value.recordingStateReported))
            val probe = runCatching { s.diagnostics() }.getOrElse { "diagnostics failed: ${it.message}" }
            if (probe.isNotBlank()) { appendLine("--- camera probe ---"); append(probe); if (!probe.endsWith("\n")) appendLine() }
        }
        appendLine("Wi-Fi: ${_wifi.value}")
        appendLine("USB devices: ${_usb.value}")
        appendLine("BLE: ${ble.status.value.state}")
        append(runCatching { app.scai.core.media.DecoderSupport.report() }.getOrElse { "phone decoders: ${it.message}\n" })
        if (extraSections.isNotBlank()) { append(extraSections); if (!extraSections.endsWith("\n")) appendLine() }
        appendLine("--- log ---")
        ScaiLog.snapshot().forEach { appendLine(it.toString()) }
        appendLine("--- PTP trace ---")
        append(trace.dump())
    }

    private companion object {
        const val TAG = "Connection"
        /** Requests for the same device within this time are one question. */
        const val ASK_AGAIN_MS = 3_000L
    }

    // Declared last: Kotlin runs initialisers in order, and these use the receiver/fields above.
    init {
        registerUsbReceiver()
        registerWifiCallback()
        refreshUsb()
    }
}

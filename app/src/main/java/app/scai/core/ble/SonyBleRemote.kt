package app.scai.core.ble

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.os.Build
import app.scai.core.error.ErrorMapper
import app.scai.core.log.ScaiLog
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.UUID

data class BleCamera(val address: String, val name: String, val rssi: Int, val bonded: Boolean)

enum class BleState { IDLE, SCANNING, CONNECTING, BONDING, READY, ERROR }

data class BleRemoteStatus(
    val state: BleState = BleState.IDLE,
    val device: BleCamera? = null,
    val message: String? = null,
    val focusAcquired: Boolean = false,
    val shutterActive: Boolean = false,
    val recording: Boolean = false,
    val wifiSsid: String? = null,
    val wifiPassphrase: String? = null,
)

/**
 * EXPERIMENTAL Sony Bluetooth LE remote. Sony documents that cameras such as the FX30 accept a
 * "Bluetooth compatible remote commander" (MENU → Network → Bluetooth → Bluetooth Function On,
 * Bluetooth Rmt Ctrl On, Pairing), but does not publish the commander protocol. The GATT
 * service (8000FF00-FF00-FFFF-FFFF-FFFFFFFFFFFF, command FF01, notify FF02) and command bytes
 * used here come from public community reverse-engineering of Sony's remote commanders, so every
 * command is unverified until tested on the camera. Bluetooth carries no live view, images or
 * settings; it is a remote button only.
 *
 * Not used: the Wi-Fi credential "handoff" (service 8000CC00) is a smartphone-app mechanism that
 * Sony does not document for remote commanders, so SCAI does not rely on it.
 */
@SuppressLint("MissingPermission")
class SonyBleRemote(private val context: Context) {

    private val manager = context.getSystemService(BluetoothManager::class.java)
    private val adapter: BluetoothAdapter? get() = manager?.adapter
    private val _status = MutableStateFlow(BleRemoteStatus())
    val status: StateFlow<BleRemoteStatus> = _status
    private val _found = MutableStateFlow<List<BleCamera>>(emptyList())
    val found: StateFlow<List<BleCamera>> = _found

    private var gatt: BluetoothGatt? = null
    private var command: BluetoothGattCharacteristic? = null
    private val writeLock = Mutex()
    private var pendingWrite: CompletableDeferred<Boolean>? = null
    private var pendingRead: CompletableDeferred<ByteArray?>? = null
    private var servicesReady: CompletableDeferred<Boolean>? = null

    val isAvailable: Boolean get() = adapter != null
    val isEnabled: Boolean get() = adapter?.isEnabled == true

    private val scanCallback = object : ScanCallback() {
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            val d = result.device
            val cam = BleCamera(d.address, result.scanRecord?.deviceName ?: d.name ?: "Sony camera", result.rssi,
                d.bondState == BluetoothDevice.BOND_BONDED)
            _found.value = (_found.value.filter { it.address != cam.address } + cam).sortedByDescending { it.rssi }
        }
        override fun onScanFailed(errorCode: Int) {
            _status.value = _status.value.copy(state = BleState.ERROR, message = "Scanning did not start (error $errorCode). Turn Bluetooth off and on, then scan again.")
        }
    }

    fun startScan() {
        val scanner = adapter?.bluetoothLeScanner ?: run {
            _status.value = BleRemoteStatus(BleState.ERROR, message = "Turn on Bluetooth on this phone first."); return
        }
        _found.value = bondedSonyCameras()
        val filter = ScanFilter.Builder().setManufacturerData(SONY_COMPANY_ID, byteArrayOf(0x03, 0x00), byteArrayOf(0xFF.toByte(), 0x00)).build()
        val settings = ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build()
        runCatching { scanner.startScan(listOf(filter), settings, scanCallback) }
            .onFailure {
                ScaiLog.w(TAG, "Scan did not start", it)
                _status.value = BleRemoteStatus(BleState.ERROR, message = ErrorMapper.map(it, fallback = "Scanning did not start. Turn Bluetooth off and on, then scan again.").message)
                return
            }
        _status.value = _status.value.copy(state = BleState.SCANNING, message = null)
    }

    fun stopScan() {
        runCatching { adapter?.bluetoothLeScanner?.stopScan(scanCallback) }
        if (_status.value.state == BleState.SCANNING) _status.value = _status.value.copy(state = BleState.IDLE)
    }

    private fun bondedSonyCameras(): List<BleCamera> = runCatching {
        adapter?.bondedDevices.orEmpty().filter { d ->
            val n = d.name ?: ""
            n.startsWith("ILCE") || n.startsWith("ILME") || n.startsWith("ZV") || n.startsWith("DSC") || n.startsWith("ILCA")
        }.map { BleCamera(it.address, it.name ?: it.address, 0, true) }
    }.getOrDefault(emptyList())

    private val gattCallback = object : BluetoothGattCallback() {
        override fun onConnectionStateChange(g: BluetoothGatt, status: Int, newState: Int) {
            if (newState == BluetoothProfile.STATE_CONNECTED) {
                g.requestConnectionPriority(BluetoothGatt.CONNECTION_PRIORITY_HIGH)
                g.discoverServices()
            } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                command = null
                servicesReady?.complete(false)
                _status.value = _status.value.copy(state = BleState.IDLE, message = "The Bluetooth remote disconnected.")
                g.close()
                if (gatt == g) gatt = null
            }
        }

        override fun onServicesDiscovered(g: BluetoothGatt, status: Int) {
            val svc = g.getService(REMOTE_SERVICE)
            command = svc?.getCharacteristic(COMMAND_CHAR)
            svc?.getCharacteristic(NOTIFY_CHAR)?.let { n ->
                g.setCharacteristicNotification(n, true)
                n.getDescriptor(CCCD)?.let { d ->
                    if (Build.VERSION.SDK_INT >= 33) g.writeDescriptor(d, BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE)
                    else @Suppress("DEPRECATION") { d.value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE; g.writeDescriptor(d) }
                }
            }
            servicesReady?.complete(command != null)
        }

        override fun onCharacteristicWrite(g: BluetoothGatt, c: BluetoothGattCharacteristic, status: Int) {
            pendingWrite?.complete(status == BluetoothGatt.GATT_SUCCESS)
        }

        @Deprecated("API < 33")
        override fun onCharacteristicRead(g: BluetoothGatt, c: BluetoothGattCharacteristic, status: Int) {
            @Suppress("DEPRECATION")
            pendingRead?.complete(if (status == BluetoothGatt.GATT_SUCCESS) c.value else null)
        }

        override fun onCharacteristicRead(g: BluetoothGatt, c: BluetoothGattCharacteristic, value: ByteArray, status: Int) {
            pendingRead?.complete(if (status == BluetoothGatt.GATT_SUCCESS) value else null)
        }

        override fun onCharacteristicChanged(g: BluetoothGatt, c: BluetoothGattCharacteristic, value: ByteArray) = notify(value)

        @Deprecated("API < 33")
        override fun onCharacteristicChanged(g: BluetoothGatt, c: BluetoothGattCharacteristic) {
            @Suppress("DEPRECATION") notify(c.value ?: return)
        }
    }

    /** FF02 notifications: 02 3F xx = focus, 02 A0 xx = shutter, 02 D5 xx = recording. 0x20 = active. */
    private fun notify(v: ByteArray) {
        if (v.size < 3 || v[0] != 0x02.toByte()) return
        val active = v[2] == 0x20.toByte()
        _status.value = when (v[1]) {
            0x3F.toByte() -> _status.value.copy(focusAcquired = active)
            0xA0.toByte() -> _status.value.copy(shutterActive = active)
            0xD5.toByte() -> _status.value.copy(recording = active)
            else -> _status.value
        }
    }

    suspend fun connect(address: String): Boolean {
        stopScan()
        disconnect()
        val device = adapter?.getRemoteDevice(address) ?: return false
        val cam = _found.value.firstOrNull { it.address == address } ?: BleCamera(address, device.name ?: address, 0, false)
        _status.value = BleRemoteStatus(BleState.CONNECTING, cam)
        if (device.bondState != BluetoothDevice.BOND_BONDED) {
            _status.value = _status.value.copy(state = BleState.BONDING, message = "Confirm pairing on the camera if it asks.")
            device.createBond()
            withTimeoutOrNull(30_000) { while (device.bondState != BluetoothDevice.BOND_BONDED) delay(300) }
                ?: run {
                    _status.value = _status.value.copy(state = BleState.ERROR, message = "Pairing did not finish. On the camera, turn on Bluetooth Rmt Ctrl, then choose Pairing.")
                    return false
                }
        }
        servicesReady = CompletableDeferred()
        gatt = device.connectGatt(context, false, gattCallback, BluetoothDevice.TRANSPORT_LE)
        val ok = withTimeoutOrNull(15_000) { servicesReady!!.await() } ?: false
        _status.value = if (ok) _status.value.copy(state = BleState.READY, message = null, device = cam.copy(bonded = true))
        else _status.value.copy(state = BleState.ERROR, message = "The camera does not offer its Bluetooth remote. Turn on Bluetooth Rmt Ctrl on the camera.")
        // Wi-Fi handoff (readWifiCredentials) is intentionally not used; see class documentation.
        ScaiLog.i(TAG, if (ok) "Bluetooth remote ready (${cam.name})" else "Bluetooth remote service not found on ${cam.name}")
        return ok
    }

    fun disconnect() {
        gatt?.let { runCatching { it.disconnect(); it.close() } }
        gatt = null; command = null
        if (_status.value.state != BleState.SCANNING) _status.value = BleRemoteStatus()
    }

    private suspend fun write(bytes: ByteArray): Boolean = writeLock.withLock {
        val g = gatt ?: return false
        val c = command ?: return false
        val d = CompletableDeferred<Boolean>()
        pendingWrite = d
        val started = if (Build.VERSION.SDK_INT >= 33) {
            g.writeCharacteristic(c, bytes, BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT) == android.bluetooth.BluetoothStatusCodes.SUCCESS
        } else @Suppress("DEPRECATION") { c.value = bytes; c.writeType = BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT; g.writeCharacteristic(c) }
        if (!started) return false
        withTimeoutOrNull(2000) { d.await() } ?: false
    }

    private suspend fun read(service: UUID, characteristic: UUID): ByteArray? = writeLock.withLock {
        val g = gatt ?: return null
        val c = g.getService(service)?.getCharacteristic(characteristic) ?: return null
        val d = CompletableDeferred<ByteArray?>()
        pendingRead = d
        if (!g.readCharacteristic(c)) return null
        withTimeoutOrNull(2000) { d.await() }
    }

    /**
     * Experimental: some bodies expose their Wi-Fi Direct SSID/passphrase over BLE (service
     * 8000CC00…, characteristics CC06/CC07), which enables a Bluetooth → Wi-Fi handoff.
     */
    private suspend fun readWifiCredentials() {
        val ssid = read(WIFI_SERVICE, WIFI_SSID)?.let { String(it, Charsets.US_ASCII).trim('\u0000', ' ') }?.takeIf { it.startsWith("DIRECT-") }
        val pass = if (ssid != null) read(WIFI_SERVICE, WIFI_PASS)?.let { String(it, Charsets.US_ASCII).trim('\u0000', ' ') } else null
        if (ssid != null) _status.value = _status.value.copy(wifiSsid = ssid, wifiPassphrase = pass?.takeIf { it.length >= 8 })
        ScaiLog.i(TAG, "Wi-Fi handoff available: ${ssid != null}")
    }

    suspend fun halfPress(down: Boolean) = write(if (down) cmd(0x0107) else cmd(0x0106))

    /** Full shutter release: half → full → release. Once pressed it always ends with the release, also when the caller goes away. */
    suspend fun shutter(): Boolean = withContext(NonCancellable) {
        if (!write(cmd(0x0107))) return@withContext false
        withTimeoutOrNull(1500) { while (!_status.value.focusAcquired) delay(30) }
        val ok = write(cmd(0x0109))
        delay(80)
        write(cmd(0x0108)); write(cmd(0x0106))
        ok
    }

    suspend fun shutterHold(down: Boolean) = if (down) write(cmd(0x0107)) && write(cmd(0x0109)) else write(cmd(0x0108)) && write(cmd(0x0106))

    suspend fun toggleRecord(): Boolean = withContext(NonCancellable) { val a = write(cmd(0x010F)); delay(60); write(cmd(0x010E)); a }

    suspend fun afOn(down: Boolean) = write(if (down) cmd(0x0115) else cmd(0x0114))

    /** Focus drive: negative = near. Magnitude 1..127 is speed. */
    suspend fun focus(step: Int): Boolean {
        val speed = kotlin.math.abs(step).coerceIn(0x10, 0x7F).toByte()
        return if (step < 0) write(byteArrayOf(0x02, 0x47, speed)) && write(byteArrayOf(0x02, 0x46, 0x00))
        else write(byteArrayOf(0x02, 0x45, speed)) && write(byteArrayOf(0x02, 0x44, 0x00))
    }

    suspend fun zoom(tele: Boolean): Boolean =
        if (tele) write(byteArrayOf(0x02, 0x6D, 0x20)) && run { delay(150); write(byteArrayOf(0x02, 0x6C, 0x00)) }
        else write(byteArrayOf(0x02, 0x6B, 0x20)) && run { delay(150); write(byteArrayOf(0x02, 0x6A, 0x00)) }

    private fun cmd(v: Int) = byteArrayOf((v shr 8).toByte(), v.toByte())

    companion object {
        private const val TAG = "SonyBleRemote"
        const val SONY_COMPANY_ID = 0x012D
        val REMOTE_SERVICE: UUID = UUID.fromString("8000ff00-ff00-ffff-ffff-ffffffffffff")
        val COMMAND_CHAR: UUID = UUID.fromString("0000ff01-0000-1000-8000-00805f9b34fb")
        val NOTIFY_CHAR: UUID = UUID.fromString("0000ff02-0000-1000-8000-00805f9b34fb")
        val WIFI_SERVICE: UUID = UUID.fromString("8000cc00-cc00-ffff-ffff-ffffffffffff")
        val WIFI_SSID: UUID = UUID.fromString("0000cc06-0000-1000-8000-00805f9b34fb")
        val WIFI_PASS: UUID = UUID.fromString("0000cc07-0000-1000-8000-00805f9b34fb")
        val CCCD: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")
    }
}

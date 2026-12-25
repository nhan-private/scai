package app.scai.core.uvc

import android.annotation.SuppressLint
import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.MediaRecorder
import app.scai.core.log.ScaiLog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.sqrt

data class AudioLevels(
    val available: Boolean = false,
    val deviceName: String? = null,
    val channels: Int = 0,
    val peakDb: FloatArray = floatArrayOf(-90f, -90f),
    val rmsDb: FloatArray = floatArrayOf(-90f, -90f),
    val holdDb: FloatArray = floatArrayOf(-90f, -90f),
    val message: String? = null,
)

/**
 * Audio meters from the camera's USB audio interface (cameras in USB Streaming mode expose UAC
 * audio). PTP and Wi-Fi remote protocols do not carry audio, so meters are only real here.
 */
class UsbAudioMeter(private val context: Context) {
    private val _levels = MutableStateFlow(AudioLevels())
    val levels: StateFlow<AudioLevels> = _levels
    private var job: Job? = null

    fun usbInput(): AudioDeviceInfo? = context.getSystemService(AudioManager::class.java)
        .getDevices(AudioManager.GET_DEVICES_INPUTS)
        .firstOrNull { it.type == AudioDeviceInfo.TYPE_USB_DEVICE || it.type == AudioDeviceInfo.TYPE_USB_HEADSET }

    @SuppressLint("MissingPermission")
    fun start(scope: CoroutineScope) {
        if (job?.isActive == true) return
        val dev = usbInput()
        if (dev == null) { _levels.value = AudioLevels(message = "No sound over USB. Set the camera to USB Streaming."); return }
        // Without the permission AudioRecord does not throw: it is created uninitialised and fails
        // later, so check first and say why the meters are empty.
        if (androidx.core.content.ContextCompat.checkSelfPermission(context, android.Manifest.permission.RECORD_AUDIO) !=
            android.content.pm.PackageManager.PERMISSION_GRANTED) {
            _levels.value = AudioLevels(message = "Allow the microphone so that SCAI can read the camera's sound over USB."); return
        }
        val ch = if (dev.channelCounts.any { it >= 2 } || dev.channelCounts.isEmpty()) 2 else 1
        val rate = dev.sampleRates.firstOrNull { it == 48000 } ?: 48000
        val cfg = if (ch == 2) AudioFormat.CHANNEL_IN_STEREO else AudioFormat.CHANNEL_IN_MONO
        val minBuf = AudioRecord.getMinBufferSize(rate, cfg, AudioFormat.ENCODING_PCM_16BIT).coerceAtLeast(4096)
        val rec = try {
            AudioRecord(MediaRecorder.AudioSource.UNPROCESSED, rate, cfg, AudioFormat.ENCODING_PCM_16BIT, minBuf * 2)
        } catch (e: SecurityException) {
            _levels.value = AudioLevels(message = "Allow the microphone so that SCAI can read the camera's sound over USB."); return
        } catch (e: Exception) {
            runCatching { AudioRecord(MediaRecorder.AudioSource.MIC, rate, cfg, AudioFormat.ENCODING_PCM_16BIT, minBuf * 2) }.getOrNull()
                ?: run { ScaiLog.w("UsbAudio", "AudioRecord", e); _levels.value = AudioLevels(message = "The sound over USB could not be opened. Another app may be using it."); return }
        }
        if (rec.state != AudioRecord.STATE_INITIALIZED) {
            rec.release()
            _levels.value = AudioLevels(message = "The sound over USB could not be opened. Another app may be using it."); return
        }
        rec.setPreferredDevice(dev)
        job = scope.launch(Dispatchers.IO) {
            val buf = ShortArray(rate / 25 * ch)
            val hold = floatArrayOf(-90f, -90f); val holdT = longArrayOf(0, 0)
            try {
                rec.startRecording()
                if (rec.recordingState != AudioRecord.RECORDSTATE_RECORDING) {
                    _levels.value = AudioLevels(message = "The sound over USB did not start."); return@launch
                }
                while (isActive) {
                    val n = rec.read(buf, 0, buf.size)
                    if (n < 0) { _levels.value = AudioLevels(message = "The sound over USB stopped (error $n)."); break }
                    if (n == 0) continue
                    val peak = IntArray(2); val sumSq = DoubleArray(2); val cnt = IntArray(2)
                    for (i in 0 until n) {
                        val c = if (ch == 2) i and 1 else 0
                        val v = kotlin.math.abs(buf[i].toInt())
                        peak[c] = max(peak[c], v); sumSq[c] += v.toDouble() * v; cnt[c]++
                    }
                    if (ch == 1) { peak[1] = peak[0]; sumSq[1] = sumSq[0]; cnt[1] = cnt[0] }
                    val now = System.currentTimeMillis()
                    val p = FloatArray(2) { db(peak[it] / 32768.0) }
                    val r = FloatArray(2) { db(sqrt(sumSq[it] / cnt[it].coerceAtLeast(1)) / 32768.0) }
                    for (c in 0..1) if (p[c] >= hold[c] || now - holdT[c] > 1500) { hold[c] = p[c]; holdT[c] = now }
                    _levels.value = AudioLevels(true, dev.productName?.toString(), ch, p, r, hold.copyOf())
                }
            } catch (e: Exception) {
                _levels.value = AudioLevels(message = "The sound over USB stopped.")
            } finally {
                runCatching { rec.stop() }; rec.release()
            }
        }
    }

    private fun db(x: Double): Float = if (x <= 1e-5) -90f else (20 * log10(x)).toFloat().coerceAtLeast(-90f)

    fun stop() {
        job?.cancel(); job = null
        _levels.value = AudioLevels()
    }
}

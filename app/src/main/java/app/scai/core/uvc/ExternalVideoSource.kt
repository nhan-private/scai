package app.scai.core.uvc

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.ImageFormat
import android.graphics.SurfaceTexture
import android.hardware.camera2.CameraCaptureSession
import android.hardware.camera2.CameraCharacteristics
import android.hardware.camera2.CameraDevice
import android.hardware.camera2.CameraManager
import android.hardware.camera2.CaptureRequest
import android.hardware.camera2.params.OutputConfiguration
import android.hardware.camera2.params.SessionConfiguration
import android.media.ImageReader
import android.os.Handler
import android.os.HandlerThread
import app.scai.core.log.ScaiLog
import android.util.Size
import android.view.Surface
import app.scai.core.live.ArgbFrame
import app.scai.settings.SignalFormat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.util.concurrent.Executor

data class VideoSourceInfo(val id: String, val facing: Int, val label: String) {
    val external get() = facing == CameraCharacteristics.LENS_FACING_EXTERNAL
}

data class VideoSourceState(
    val activeId: String? = null,
    val previewSize: Size? = null,
    val analysisSize: Size? = null,
    val fps: Float = 0f,
    val error: String? = null,
    val disconnected: Boolean = false,
)

/**
 * Video sources exposed by Android's camera framework: UVC devices (camera in "USB Streaming"
 * mode, HDMI capture cards) appear as LENS_FACING_EXTERNAL cameras. Not every phone supports
 * external cameras; [hasExternalSupport] reports that honestly.
 */
class ExternalVideoSource(private val context: Context) {
    private val manager = context.getSystemService(CameraManager::class.java)
    private val _state = MutableStateFlow(VideoSourceState())
    val state: StateFlow<VideoSourceState> = _state
    private val _sources = MutableStateFlow<List<VideoSourceInfo>>(emptyList())
    val sources: StateFlow<List<VideoSourceInfo>> = _sources

    private var thread: HandlerThread? = null
    private var handler: Handler? = null
    private var device: CameraDevice? = null
    private var session: CameraCaptureSession? = null
    private var reader: ImageReader? = null
    private var sink: ((ArgbFrame) -> Unit)? = null
    @Volatile var signal: SignalFormat = SignalFormat.Auto
    private var rowY = ByteArray(0); private var rowU = ByteArray(0); private var rowV = ByteArray(0)
    private val argbBuffers = arrayOf(IntArray(0), IntArray(0))
    private var argbIndex = 0
    private var frames = 0; private var t0 = 0L

    val hasExternalSupport: Boolean get() = context.packageManager.hasSystemFeature("android.hardware.camera.external")

    private val availability = object : CameraManager.AvailabilityCallback() {
        override fun onCameraAvailable(cameraId: String) = refresh()
        override fun onCameraUnavailable(cameraId: String) = refresh()
    }

    init {
        runCatching { manager.registerAvailabilityCallback(availability, null) }
        refresh()
    }

    fun refresh() {
        _sources.value = runCatching {
            manager.cameraIdList.map { id ->
                val facing = manager.getCameraCharacteristics(id).get(CameraCharacteristics.LENS_FACING) ?: -1
                VideoSourceInfo(id, facing, when (facing) {
                    CameraCharacteristics.LENS_FACING_EXTERNAL -> "USB video device $id"
                    CameraCharacteristics.LENS_FACING_BACK -> "Back camera of this phone"
                    else -> "Front camera of this phone"
                })
            }.sortedBy { if (it.external) 0 else 1 }
        }.getOrDefault(emptyList())
    }

    @SuppressLint("MissingPermission")
    fun open(id: String, preview: SurfaceTexture?, processingWidth: Int, onFrame: (ArgbFrame) -> Unit) {
        close()
        sink = onFrame
        val t = HandlerThread("scai-uvc").apply { start() }
        thread = t; handler = Handler(t.looper)
        val chars = manager.getCameraCharacteristics(id)
        val map = chars.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP)
            ?: run { _state.value = VideoSourceState(error = "This video device offers no format SCAI can use."); return }
        val previewSizes = map.getOutputSizes(SurfaceTexture::class.java).orEmpty()
        val yuvSizes = map.getOutputSizes(ImageFormat.YUV_420_888).orEmpty()
        val previewSize = previewSizes.filter { it.width <= 3840 }.maxByOrNull { it.width * it.height } ?: previewSizes.firstOrNull()
        val aspect = previewSize?.let { it.width.toFloat() / it.height } ?: (16f / 9f)
        val analysis = yuvSizes.filter { kotlin.math.abs(it.width.toFloat() / it.height - aspect) < 0.05f && it.width <= processingWidth }
            .maxByOrNull { it.width } ?: yuvSizes.minByOrNull { kotlin.math.abs(it.width - processingWidth) }
        if (analysis == null) { _state.value = VideoSourceState(error = "This video device offers no format SCAI can use."); return }
        val r = ImageReader.newInstance(analysis.width, analysis.height, ImageFormat.YUV_420_888, 3)
        r.setOnImageAvailableListener({ rd -> rd.acquireLatestImage()?.use { img -> convert(img, previewSize ?: analysis) } }, handler)
        reader = r
        _state.value = VideoSourceState(activeId = id, previewSize = previewSize, analysisSize = analysis)
        try {
            manager.openCamera(id, object : CameraDevice.StateCallback() {
                override fun onOpened(d: CameraDevice) {
                    device = d
                    val surfaces = mutableListOf(r.surface)
                    var previewSurface: Surface? = null
                    if (preview != null && previewSize != null) {
                        preview.setDefaultBufferSize(previewSize.width, previewSize.height)
                        previewSurface = Surface(preview); surfaces += previewSurface
                    }
                    val exec = Executor { handler?.post(it) }
                    val cfg = SessionConfiguration(SessionConfiguration.SESSION_REGULAR, surfaces.map { OutputConfiguration(it) }, exec,
                        object : CameraCaptureSession.StateCallback() {
                            override fun onConfigured(s: CameraCaptureSession) {
                                session = s
                                val req = d.createCaptureRequest(CameraDevice.TEMPLATE_PREVIEW).apply { surfaces.forEach { addTarget(it) } }
                                runCatching { s.setRepeatingRequest(req.build(), null, handler) }
                                    .onFailure { ScaiLog.w("ExternalVideo", "Preview request", it); _state.value = _state.value.copy(error = NOT_STARTED) }
                            }
                            override fun onConfigureFailed(s: CameraCaptureSession) {
                                _state.value = _state.value.copy(error = "SCAI cannot use this video format. Change the resolution or the frame rate on the camera or the HDMI capture device.")
                            }
                        })
                    d.createCaptureSession(cfg)
                }
                override fun onDisconnected(d: CameraDevice) {
                    d.close(); device = null
                    _state.value = _state.value.copy(disconnected = true, error = "The video device disconnected.")
                }
                override fun onError(d: CameraDevice, error: Int) {
                    d.close(); device = null
                    _state.value = _state.value.copy(error = when (error) {
                        ERROR_CAMERA_IN_USE, ERROR_MAX_CAMERAS_IN_USE -> "Another app is using this video device."
                        ERROR_CAMERA_DISABLED -> "This phone does not allow apps to use a camera."
                        else -> "The video device reported error $error."
                    })
                }
            }, handler)
        } catch (e: SecurityException) {
            _state.value = VideoSourceState(error = "Allow camera access so that SCAI can receive video.")
        } catch (e: Exception) {
            ScaiLog.w("ExternalVideo", "Open $id", e)
            _state.value = VideoSourceState(error = NOT_STARTED)
        }
    }

    /** YUV_420_888 → ARGB with the selected matrix and range. */
    private fun convert(img: android.media.Image, source: Size) {
        val w = img.width; val h = img.height
        val py = img.planes[0]; val pu = img.planes[1]; val pv = img.planes[2]
        argbIndex = argbIndex xor 1
        if (argbBuffers[argbIndex].size != w * h) argbBuffers[argbIndex] = IntArray(w * h)
        val argb = argbBuffers[argbIndex]
        val yRow = py.rowStride; val uvRow = pu.rowStride; val uvPix = pu.pixelStride
        if (rowY.size < yRow) rowY = ByteArray(yRow)
        if (rowU.size < uvRow) { rowU = ByteArray(uvRow); rowV = ByteArray(uvRow) }
        val by = py.buffer; val bu = pu.buffer; val bv = pv.buffer
        // Coefficients ×1024
        val (legal, kr, kgU, kgV, kb) = when (signal) {
            SignalFormat.Bt709Legal -> Coeff(true, 1613, 192, 479, 1900)
            SignalFormat.Bt709Full -> Coeff(false, 1613, 192, 479, 1900)
            SignalFormat.Bt601Full, SignalFormat.Auto -> Coeff(false, 1436, 352, 731, 1815)
        }
        for (y in 0 until h) {
            by.position(y * yRow); by.get(rowY, 0, minOf(yRow, by.remaining()))
            if (y % 2 == 0) {
                val off = (y / 2) * uvRow
                bu.position(off); bu.get(rowU, 0, minOf(uvRow, bu.remaining()))
                bv.position(off); bv.get(rowV, 0, minOf(uvRow, bv.remaining()))
            }
            val o = y * w
            for (x in 0 until w) {
                var yy = rowY[x].toInt() and 0xFF
                val ci = (x / 2) * uvPix
                val u = (rowU[ci].toInt() and 0xFF) - 128
                val v = (rowV[ci].toInt() and 0xFF) - 128
                if (legal) yy = ((yy - 16) * 1192) shr 10
                val r = (yy + ((kr * v) shr 10)).coerceIn(0, 255)
                val g = (yy - ((kgU * u + kgV * v) shr 10)).coerceIn(0, 255)
                val b = (yy + ((kb * u) shr 10)).coerceIn(0, 255)
                argb[o + x] = -0x1000000 or (r shl 16) or (g shl 8) or b
            }
        }
        sink?.invoke(ArgbFrame(argb, w, h, source.width, source.height))
        frames++
        val now = System.nanoTime()
        if (t0 == 0L) t0 = now
        if (now - t0 > 1_000_000_000L) {
            _state.value = _state.value.copy(fps = frames * 1e9f / (now - t0)); frames = 0; t0 = now
        }
    }

    private data class Coeff(val legal: Boolean, val kr: Int, val kgU: Int, val kgV: Int, val kb: Int)

    fun close() {
        runCatching { session?.close() }; session = null
        runCatching { device?.close() }; device = null
        runCatching { reader?.close() }; reader = null
        thread?.quitSafely(); thread = null; handler = null
        sink = null
        _state.value = VideoSourceState()
        ScaiLog.d("ExternalVideoSource", "closed")
    }

    private companion object {
        const val NOT_STARTED = "The video device did not start. Unplug it, then plug it in again."
    }
}

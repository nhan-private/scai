package app.scai.ui

import android.app.Application
import android.graphics.SurfaceTexture
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.scai.ScaiApplication
import app.scai.core.camera.CameraProp
import app.scai.core.camera.CameraSession
import app.scai.core.camera.CameraStatus
import app.scai.core.camera.Capability
import app.scai.core.camera.ConnectionKind
import app.scai.core.camera.MediaKind
import app.scai.core.camera.PropId
import app.scai.core.camera.RemoteMediaItem
import app.scai.core.camera.TransferOrigin
import app.scai.core.camera.UnsupportedByCameraException
import app.scai.core.media.LocalMedia
import app.scai.core.remoteapi.RemoteApiCamera
import app.scai.core.transfer.TransferRecord
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class MonitorSourceKind { CAMERA, VIDEO_DEVICE }

data class CaptureFeedback(val record: TransferRecord?, val message: String? = null)

@OptIn(ExperimentalCoroutinesApi::class)
class AppViewModel(app: Application) : AndroidViewModel(app) {
    val graph = (app as ScaiApplication).graph
    val settings = graph.settings.settings
    val link = graph.connection.state
    val session = graph.connection.session

    val status: StateFlow<CameraStatus> = session.flatMapLatest { it?.status ?: flowOf(CameraStatus()) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, CameraStatus())
    val props: StateFlow<List<CameraProp>> = session.flatMapLatest { it?.properties ?: flowOf(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())
    val caps: StateFlow<Set<Capability>> = session.flatMapLatest { it?.capabilities ?: flowOf(emptySet()) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptySet())

    val frames = graph.pipeline.frames
    val transfers = graph.transfers.items
    val transferSummary = graph.transfers.summary

    private val _toasts = MutableSharedFlow<String>(extraBufferCapacity = 16)
    val toasts = _toasts.asSharedFlow()
    private val _captured = MutableSharedFlow<CaptureFeedback>(extraBufferCapacity = 8)
    val captured = _captured.asSharedFlow()

    private val _capturing = MutableStateFlow(false)
    val capturing: StateFlow<Boolean> = _capturing
    private val _countdown = MutableStateFlow(0)
    val countdown: StateFlow<Int> = _countdown
    private val _monitorSource = MutableStateFlow(MonitorSourceKind.CAMERA)
    val monitorSource: StateFlow<MonitorSourceKind> = _monitorSource

    private var liveDemand = 0
    private var liveJob: Job? = null
    private var uvcJob: Job? = null

    init {
        viewModelScope.launch { graph.connection.messages.collect { _toasts.tryEmit(it) } }
        viewModelScope.launch { graph.transfers.saved.collect { _captured.tryEmit(CaptureFeedback(it)) } }
        viewModelScope.launch {
            session.collect { restartLiveView() }
        }
        viewModelScope.launch {
            settings.collect { s ->
                graph.luts.select(s.monitor.lutFile)
                graph.videoSource.signal = s.monitor.signal
                if (s.monitor.audioMeters) graph.audio.start(viewModelScope) else graph.audio.stop()
            }
        }
        viewModelScope.launch { graph.luts.refresh() }
    }

    fun toast(msg: String) { _toasts.tryEmit(msg) }

    private fun run(label: String, block: suspend (CameraSession) -> Unit) {
        val s = session.value ?: run { toast("Connect a camera first"); return }
        viewModelScope.launch {
            try { block(s) } catch (e: UnsupportedByCameraException) { toast(e.message ?: "Not supported by this camera") }
            catch (e: Exception) { toast("$label: ${e.message ?: e.javaClass.simpleName}") }
        }
    }

    // ------------------------------------------------------------ live view

    fun acquireLiveView() { liveDemand++; restartLiveView() }
    fun releaseLiveView() { liveDemand = (liveDemand - 1).coerceAtLeast(0); if (liveDemand == 0) { liveJob?.cancel(); liveJob = null } }

    private fun restartLiveView() {
        liveJob?.cancel(); liveJob = null
        if (liveDemand == 0 || _monitorSource.value != MonitorSourceKind.CAMERA) return
        val s = session.value ?: run { graph.pipeline.clear(); return }
        if (Capability.LIVE_VIEW !in s.capabilities.value && s.kind != ConnectionKind.USB_PTP_REMOTE && s.kind != ConnectionKind.WIFI_PTP_IP && s.kind != ConnectionKind.WIFI_REMOTE_API) return
        liveJob = viewModelScope.launch {
            var attempt = 0
            while (attempt < 5) {
                try { graph.pipeline.runJpeg(s.liveView()); break } catch (e: Exception) {
                    attempt++
                    if (attempt >= 5) toast("Live view stopped: ${e.message}")
                    delay(800L * attempt)
                }
            }
        }
    }

    fun setMonitorSource(kind: MonitorSourceKind) {
        _monitorSource.value = kind
        graph.pipeline.clear()
        if (kind == MonitorSourceKind.CAMERA) { closeVideoDevice(); restartLiveView() } else { liveJob?.cancel(); liveJob = null }
    }

    fun openVideoDevice(id: String, surface: SurfaceTexture?) {
        graph.settings.setVideoSource(id)
        uvcJob?.cancel()
        uvcJob = graph.pipeline.startArgbWorker(viewModelScope)
        graph.videoSource.open(id, surface, graph.settings.current.processingWidth) { graph.pipeline.submitArgb(it) }
    }

    fun closeVideoDevice() {
        graph.videoSource.close()
        uvcJob?.cancel(); uvcJob = null
    }

    // ------------------------------------------------------------ shooting

    fun capture(timerSeconds: Int = 0) {
        if (_capturing.value) return
        run("Capture failed") { s ->
            _capturing.value = true
            try {
                for (i in timerSeconds downTo 1) { _countdown.value = i; delay(1000) }
                _countdown.value = 0
                if (graph.settings.current.ui.halfPressBeforeCapture && Capability.HALF_PRESS in s.capabilities.value && s.kind == ConnectionKind.WIFI_REMOTE_API) {
                    runCatching { s.halfPress(true) }
                }
                s.capture()
            } finally {
                _countdown.value = 0
                _capturing.value = false
            }
        }
    }

    fun continuous(start: Boolean) = run("Burst") { s -> if (start) s.startContinuous() else s.stopContinuous() }

    fun toggleRecording() = run("Recording") { s -> if (s.status.value.recording) s.stopRecording() else s.startRecording() }

    fun halfPress(down: Boolean) = run("Autofocus") { it.halfPress(down) }
    fun touchFocus(x: Float, y: Float) = run("Touch AF") { it.touchFocus(x, y) }
    fun driveFocus(step: Int) = run("Focus") { it.driveFocus(step) }
    fun zoom(tele: Boolean) = run("Zoom") { s -> (s as? RemoteApiCamera)?.zoom(if (tele) "in" else "out") ?: throw UnsupportedByCameraException("Zoom is not available on this connection") }

    fun setProperty(p: CameraProp, key: String) = run(p.label) { it.setProperty(p.id, p.code, key) }
    fun stepProperty(p: CameraProp, delta: Int) = run(p.label) { it.stepProperty(p.id, p.code, delta) }

    fun propOf(id: PropId): CameraProp? = props.value.firstOrNull { it.id == id }

    // ------------------------------------------------------------ camera card

    private val _cardItems = MutableStateFlow<List<RemoteMediaItem>>(emptyList())
    val cardItems: StateFlow<List<RemoteMediaItem>> = _cardItems
    private val _cardLoading = MutableStateFlow(false)
    val cardLoading: StateFlow<Boolean> = _cardLoading

    fun loadCard() = run("Reading card") { s ->
        _cardLoading.value = true
        try { _cardItems.value = s.listMedia() } finally { _cardLoading.value = false }
    }

    suspend fun cardThumb(item: RemoteMediaItem): ByteArray? = session.value?.thumbnail(item)

    fun importFromCard(items: List<RemoteMediaItem>) {
        val n = graph.transfers.enqueue(items, TransferOrigin.CARD_IMPORT)
        toast(if (n == 0) "Nothing new to import" else "Importing $n file(s)")
    }

    // ------------------------------------------------------------ library

    fun refreshLibrary(all: Boolean) = viewModelScope.launch { graph.media.refresh(all) }

    fun deleteMedia(items: Collection<LocalMedia>, onConfirmNeeded: (android.app.PendingIntent) -> Unit) = viewModelScope.launch {
        graph.media.delete(items)?.let(onConfirmNeeded)
    }

    fun importLut(uri: Uri) = viewModelScope.launch {
        graph.luts.import(uri).onSuccess { info ->
            toast("Imported ${info.title}")
            graph.settings.updateMonitor { it.copy(lutFile = info.fileName) }
        }.onFailure { e -> toast(lutMessage(e)) }
    }

    private fun lutMessage(e: Throwable): String {
        val le = e as? app.scai.core.analysis.LutException ?: return "Could not read the LUT: ${e.message}"
        return when (le.kind) {
            app.scai.core.analysis.LutErrorKind.Empty -> "This file has no LUT data. Choose another .cube file."
            app.scai.core.analysis.LutErrorKind.ReadFailed -> "Could not open the selected file. Try choosing it again."
            app.scai.core.analysis.LutErrorKind.TooLarge -> "The LUT is too large. Use a smaller LUT, e.g. 33 or 65 points."
            app.scai.core.analysis.LutErrorKind.LineTooLong -> "Line ${le.line} is too long. This does not look like a .cube LUT."
            app.scai.core.analysis.LutErrorKind.InvalidTitle -> "The LUT title on line ${le.line} must be in double quotes."
            app.scai.core.analysis.LutErrorKind.DuplicateKeyword -> "Line ${le.line} repeats a setting that was already declared."
            app.scai.core.analysis.LutErrorKind.InvalidSize -> "The size on line ${le.line} is invalid. SCAI supports 3D LUTs from 2 to 256 points."
            app.scai.core.analysis.LutErrorKind.InvalidDomain -> "DOMAIN_MIN must be lower than DOMAIN_MAX for every channel."
            app.scai.core.analysis.LutErrorKind.KeywordAfterData -> "Line ${le.line} has a keyword after the data, so the LUT cannot be read reliably."
            app.scai.core.analysis.LutErrorKind.UnsupportedKeyword -> "Line ${le.line} uses a setting SCAI does not support; the LUT was not applied to avoid wrong colours."
            app.scai.core.analysis.LutErrorKind.InvalidData -> "Line ${le.line} must contain exactly 3 numbers. Re-export the LUT."
            app.scai.core.analysis.LutErrorKind.MissingSize -> "The file does not declare LUT_1D_SIZE or LUT_3D_SIZE."
            app.scai.core.analysis.LutErrorKind.WrongEntryCount -> "The number of data lines does not match the declared LUT size."
            app.scai.core.analysis.LutErrorKind.CombinedUnsupported -> "The file contains both a 1D and a 3D LUT; only one per file is supported."
        }
    }

    override fun onCleared() {
        liveJob?.cancel()
        closeVideoDevice()
        super.onCleared()
    }

    companion object {
        fun isPhotoKind(k: MediaKind) = k == MediaKind.PHOTO || k == MediaKind.RAW
    }
}

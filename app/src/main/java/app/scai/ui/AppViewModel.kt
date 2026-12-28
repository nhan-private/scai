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
import app.scai.core.camera.MediaKind
import app.scai.core.camera.RemoteMediaItem
import app.scai.core.media.LocalMedia
import app.scai.core.transfer.TransferRecord
import app.scai.core.transfer.files
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch

/** Kept in the ui package for source compatibility; defined by the live view module. */
typealias MonitorSourceKind = app.scai.domain.MonitorSourceKind

/** What a message is about; decides its icon (the text always says what happened). */
enum class ToastKind { DONE, INFO, PROBLEM }

class Toast(val text: String, val kind: ToastKind = ToastKind.INFO)

data class CaptureFeedback(val record: TransferRecord?, val message: String? = null)

/**
 * Thin UI facade over the feature modules in `app.scai.domain`. It holds no camera logic:
 * it exposes state for Compose and forwards user actions. Errors from every module arrive
 * through the central `ErrorReporter` and are shown as toasts.
 */
class AppViewModel(app: Application) : AndroidViewModel(app) {
    val graph = (app as ScaiApplication).graph
    private val camera = graph.camera
    private val liveView = graph.liveView
    private val shooting = graph.shooting
    private val controls = graph.controls
    private val media = graph.mediaControl

    val settings = graph.settings.settings
    val link = graph.connection.state
    val session: StateFlow<CameraSession?> = graph.connection.session
    val status: StateFlow<CameraStatus> = camera.status
    val props: StateFlow<List<CameraProp>> = camera.properties
    val caps: StateFlow<Set<Capability>> = camera.capabilities

    val frames = liveView.frames
    fun liveViewer() = liveView.viewer()
    val transfers = graph.transfers.items
    val transferSummary = graph.transfers.summary

    private val _toasts = MutableSharedFlow<Toast>(extraBufferCapacity = 16)
    val toasts = _toasts.asSharedFlow()
    private val _captured = MutableSharedFlow<CaptureFeedback>(extraBufferCapacity = 8)
    val captured = _captured.asSharedFlow()

    val capturing: StateFlow<Boolean> = shooting.capturing
    val countdown: StateFlow<Int> = shooting.countdown
    val monitorSource: StateFlow<MonitorSourceKind> = liveView.source

    init {
        viewModelScope.launch { graph.connection.messages.collect { toast(it) } }
        viewModelScope.launch { graph.errors.errors.collect { toast(it.display, ToastKind.PROBLEM) } }
        viewModelScope.launch { graph.monitoring.notices.collect { toast(it, ToastKind.DONE) } }
        viewModelScope.launch { graph.modes.notices.collect { toast(it) } }
        viewModelScope.launch { graph.transfers.saved.collect { _captured.tryEmit(CaptureFeedback(it)) } }
        viewModelScope.launch { graph.transfers.notices.collect { toast(it) } }
    }

    fun toast(msg: String, kind: ToastKind = ToastKind.INFO) { _toasts.tryEmit(Toast(msg, kind)) }

    // ------------------------------------------------------------ live view
    fun acquireLiveView() = liveView.acquire()
    fun releaseLiveView() = liveView.release()
    fun setMonitorSource(kind: MonitorSourceKind) = liveView.setSource(kind)
    fun openVideoDevice(id: String, surface: SurfaceTexture?) = liveView.openVideoDevice(id, surface)
    fun closeVideoDevice() = liveView.closeVideoDevice()
    val liveViewStatus = liveView.status
    fun retryLiveView() = liveView.retry()

    // ------------------------------------------------------------ shooting
    fun capture(timerSeconds: Int = 0) { shooting.capture(timerSeconds) }
    fun continuous(start: Boolean) { shooting.continuous(start) }
    val bursting: StateFlow<Boolean> = shooting.bursting
    fun toggleRecording() { shooting.toggleRecording() }
    fun halfPress(down: Boolean) { shooting.halfPress(down) }
    fun touchFocus(x: Float, y: Float) { shooting.touchFocus(x, y) }
    fun driveFocus(step: Int) { shooting.driveFocus(step) }
    fun focusMagnifier(action: app.scai.core.camera.MagnifierAction) { shooting.focusMagnifier(action) }
    fun zoom(tele: Boolean) { shooting.zoom(tele) }

    // ------------------------------------------------------------ settings on the camera
    fun setProperty(p: CameraProp, key: String) { controls.setProperty(p, key) }
    fun stepProperty(p: CameraProp, delta: Int) { controls.stepProperty(p, delta) }

    // ------------------------------------------------------------ photography controls
    val photoControls = controls.photoControls
    val controlPending = controls.pending
    val controlFeedback = controls.feedback
    fun stepControl(c: app.scai.domain.PhotoControl, delta: Int) { controls.step(c, delta) }
    fun selectControl(c: app.scai.domain.PhotoControl, key: String) { controls.select(c, key) }
    fun setControlAuto(c: app.scai.domain.PhotoControl, on: Boolean) { controls.setAuto(c, on) }
    val videoControls = controls.videoControls

    /** The shooting modes of a camera without a mode dial. */
    val modeDial = graph.modes.dial
    val modePending = graph.modes.pending
    fun chooseMode(p: app.scai.domain.ModePosition) { graph.modes.choose(p) }
    fun chooseMode(c: app.scai.domain.ModeChoice) { graph.modes.choose(c) }
    val recording = graph.video.state

    // ------------------------------------------------------------ camera card & library
    /** Null as long as the card was not read. */
    val cardItems: StateFlow<List<RemoteMediaItem>?> = media.cardItems
    val cardLoading: StateFlow<Boolean> = media.cardLoading
    fun loadCard() { media.loadCard() }
    suspend fun cardThumb(item: RemoteMediaItem): ByteArray? = media.cardThumb(item)
    suspend fun cardItemSaved(item: RemoteMediaItem): Boolean = media.cardItemSaved(item)

    fun importFromCard(items: List<RemoteMediaItem>) {
        val n = media.importFromCard(items)
        toast(if (n == 0) "Nothing new to copy" else "Copying ${files(n)}")
    }

    /** Deletes card files after the user confirmed; the message reports only confirmed deletions. */
    fun deleteFromCard(items: List<RemoteMediaItem>) = media.deleteFromCard(items) { r ->
        val parts = buildList {
            if (r.deleted.isNotEmpty()) add("Deleted ${files(r.deleted.size)} from the memory card")
            if (r.failed.isNotEmpty()) add("${files(r.failed.size)} not deleted. ${r.failed.first()}")
        }
        if (parts.isNotEmpty()) toast(parts.joinToString(". "), if (r.failed.isEmpty()) ToastKind.DONE else ToastKind.PROBLEM)
    }

    /** How many of [items] are not saved on this phone (shown before deleting them on the camera). */
    suspend fun countNotSaved(items: List<RemoteMediaItem>): Int = items.count { !media.cardItemSaved(it) }

    fun refreshLibrary(all: Boolean) = media.refreshLibrary(all)
    suspend fun thumbnail(uri: Uri, kind: MediaKind?) = media.thumbnail(uri, kind)

    /** Save to Gallery with an honest result message; [onDone] runs after (e.g. to refresh the library view). */
    fun saveToGallery(items: Collection<LocalMedia>, onDone: () -> Unit) = media.saveToGallery(items) { r ->
        val parts = buildList {
            if (r.saved > 0) add("Saved ${files(r.saved)} to Gallery")
            if (r.alreadyInGallery > 0) add("${files(r.alreadyInGallery)} already in Gallery")
            if (r.failed.isNotEmpty()) add("${files(r.failed.size)} not saved. ${r.failed.first()}")
        }
        toast(parts.joinToString(". ").ifEmpty { "Nothing to save" }, if (r.failed.isNotEmpty()) ToastKind.PROBLEM else if (r.saved > 0) ToastKind.DONE else ToastKind.INFO)
        onDone()
    }
    fun deleteMedia(items: Collection<LocalMedia>, onQuestion: (android.app.PendingIntent) -> Unit) = media.deleteMedia(items, ::notDeleted, onQuestion)
    fun deleteAnswered(allowed: Boolean, onQuestion: (android.app.PendingIntent) -> Unit) = media.deleteAnswered(allowed, ::notDeleted, onQuestion)
    private fun notDeleted(n: Int) = toast("Could not delete ${files(n)}. Still on this phone.", ToastKind.PROBLEM)
    fun renameMedia(m: LocalMedia, newBase: String, onResult: (app.scai.core.media.RenameResult) -> Unit) = media.rename(m, newBase, onResult)
    fun storageReport() = media.storageReport()
    fun clearCaches(onDone: () -> Unit = {}) = media.clearCaches { freed ->
        toast(if (freed > 0) "Temporary files cleared. ${app.scai.core.media.LocalMediaRepository.formatBytes(freed, I18n.locale(I18n.resolve(settings.value.language)))} is free again." else "Temporary files cleared", ToastKind.DONE)
        onDone()
    }

    // ------------------------------------------------------------ monitoring
    fun importLut(uri: Uri) = graph.monitoring.importLut(uri)
    fun deleteLut(fileName: String) = graph.monitoring.deleteLut(fileName)
    fun renameLut(fileName: String, name: String) = graph.monitoring.renameLut(fileName, name)
    fun setLutFavorite(fileName: String, favorite: Boolean) = graph.monitoring.setLutFavorite(fileName, favorite)
    fun setLutCategory(fileName: String, category: String) = graph.monitoring.setLutCategory(fileName, category)
    fun stepLut(forward: Boolean) = graph.monitoring.stepLut(forward)
    fun resetMonitorView() = graph.monitoring.resetView()

    override fun onCleared() {
        liveView.reset()
        super.onCleared()
    }
}

/**
 * Holds live view while this screen is shown AND the app is in the foreground (STARTED). Going to
 * the background releases it, so the camera stops streaming and nothing is decoded or analysed
 * behind the home screen; transfers keep running in the foreground service.
 */
@androidx.compose.runtime.Composable
fun HoldLiveView(vm: AppViewModel) {
    androidx.lifecycle.compose.LifecycleStartEffect(vm) {
        vm.acquireLiveView()
        onStopOrDispose { vm.releaseLiveView() }
    }
}

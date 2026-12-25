package app.scai.domain

import android.net.Uri
import app.scai.core.analysis.LutErrorKind
import app.scai.core.analysis.LutException
import app.scai.core.analysis.LutStore
import app.scai.core.error.ErrorCategory
import app.scai.core.error.ErrorReporter
import app.scai.core.error.ScaiError
import app.scai.core.uvc.ExternalVideoSource
import app.scai.core.uvc.UsbAudioMeter
import app.scai.settings.SettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch

/**
 * Monitoring tools configuration: keeps the LUT, signal format and audio meters in line with
 * the monitor settings, and imports LUTs. (Frame analysis itself lives in `MonitorPipeline` /
 * `FrameAnalyzer`.)
 */
class MonitoringController(
    private val settings: SettingsRepository,
    private val luts: LutStore,
    private val videoSource: ExternalVideoSource,
    private val audio: UsbAudioMeter,
    private val errors: ErrorReporter,
    private val scope: CoroutineScope,
) {
    private val _notices = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val notices: SharedFlow<String> = _notices.asSharedFlow()

    init {
        scope.launch {
            settings.settings.collect { s ->
                luts.select(s.monitor.lutFile)
                videoSource.signal = s.monitor.signal
                if (s.monitor.audioMeters) audio.start(scope) else audio.stop()
            }
        }
        scope.launch { luts.refresh() }
    }

    /** Starts the audio meters again (e.g. after the microphone permission was granted). */
    fun retryAudio() { if (settings.current.monitor.audioMeters) audio.start(scope) }

    fun importLut(uri: Uri): Job = scope.launch {
        luts.import(uri).onSuccess { info ->
            _notices.tryEmit("Imported ${info.title}")
            settings.updateMonitor { it.copy(lutFile = info.fileName) }
        }.onFailure { e ->
            errors.report(ScaiError(ErrorCategory.UNKNOWN, "LUT", lutMessage(e), "${e.javaClass.simpleName}: ${e.message}"))
        }
    }

    /** Deletes an imported LUT; if it was active, monitoring falls back to no LUT. */
    fun deleteLut(fileName: String): Job = scope.launch {
        if (settings.current.monitor.lutFile == fileName) settings.updateMonitor { it.copy(lutFile = null) }
        luts.delete(fileName)
        _notices.tryEmit("LUT deleted")
    }

    fun renameLut(fileName: String, name: String): Job = scope.launch { luts.rename(fileName, name) }
    fun setLutFavorite(fileName: String, favorite: Boolean): Job = scope.launch { luts.setFavorite(fileName, favorite) }
    fun setLutCategory(fileName: String, category: String): Job = scope.launch { luts.setCategory(fileName, category) }

    /**
     * Next / previous LUT in library order (quick switching). With no LUT active it starts at the first
     * (or last). Turns the LUT on.
     */
    fun stepLut(forward: Boolean) {
        val list = luts.luts.value
        if (list.isEmpty()) return
        val cur = list.indexOfFirst { it.fileName == settings.current.monitor.lutFile }
        val next = when {
            cur < 0 -> if (forward) 0 else list.size - 1
            else -> Math.floorMod(cur + if (forward) 1 else -1, list.size)
        }
        settings.updateMonitor { it.copy(lutFile = list[next].fileName, lutEnabled = true) }
    }

    /** Back to the camera picture as received: LUT off, input profile Rec.709, no compare split, no sharpening. */
    fun resetView() {
        settings.updateMonitor { it.copy(lutEnabled = false, profile = app.scai.settings.InputProfile.Rec709, lutCompare = false, sharpen = 0f) }
    }

    companion object {
        fun lutMessage(e: Throwable): String {
            val le = e as? LutException ?: return "The LUT could not be read. Choose another .cube file."
            return when (le.kind) {
                LutErrorKind.Empty -> "This file has no LUT data. Choose another .cube file."
                LutErrorKind.ReadFailed -> "Could not open the selected file. Try choosing it again."
                LutErrorKind.TooLarge -> "The LUT is too large. Use one with 33 or 65 points."
                LutErrorKind.LineTooLong -> "Line ${le.line} is too long. This does not look like a .cube file."
                LutErrorKind.InvalidTitle -> "The title on line ${le.line} must be in double quotes."
                LutErrorKind.DuplicateKeyword -> "Line ${le.line} sets something that was already set."
                LutErrorKind.InvalidSize -> "The size on line ${le.line} is invalid. SCAI supports 3D LUTs from 2 to 256 points."
                LutErrorKind.InvalidDomain -> "DOMAIN_MIN must be lower than DOMAIN_MAX for each colour channel."
                LutErrorKind.KeywordAfterData -> "Line ${le.line} has a setting after the colour data, so the LUT cannot be read safely."
                LutErrorKind.UnsupportedKeyword -> "Line ${le.line} uses a setting SCAI does not know. The LUT was not imported, to avoid wrong colours."
                LutErrorKind.InvalidData -> "Line ${le.line} must hold exactly 3 numbers. Export the LUT again."
                LutErrorKind.MissingSize -> "The file does not say its LUT size (LUT_1D_SIZE or LUT_3D_SIZE)."
                LutErrorKind.WrongEntryCount -> "The number of colour lines does not match the LUT size in the file."
                LutErrorKind.CombinedUnsupported -> "The file holds both a 1D and a 3D LUT. SCAI reads only one per file."
            }
        }
    }
}

package app.scai

import android.app.Application
import android.content.Context
import android.os.Build
import android.util.Log
import app.scai.core.analysis.LutStore
import app.scai.core.connection.ConnectionManager
import app.scai.core.diag.TelemetrySnapshot
import app.scai.core.error.ErrorReporter
import app.scai.core.log.LogLevel
import app.scai.core.log.LogSink
import app.scai.core.log.ScaiLog
import app.scai.core.live.MonitorPipeline
import app.scai.core.analysis.FrameAnalyzer
import app.scai.core.media.LocalMediaRepository
import app.scai.core.transfer.MediaWriter
import app.scai.core.transfer.TransferDatabase
import app.scai.core.transfer.TransferManager
import app.scai.core.uvc.ExternalVideoSource
import app.scai.core.uvc.UsbAudioMeter
import app.scai.settings.SettingsRepository
import app.scai.domain.CameraControlsController
import app.scai.domain.CameraStateStore
import app.scai.domain.LiveViewController
import app.scai.domain.MediaController
import app.scai.domain.MonitoringController
import app.scai.domain.ShootingController
import app.scai.domain.VideoController
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter

/**
 * Application-wide object graph (manual dependency injection). Camera sessions, transfers and
 * feature controllers outlive activities; the UI only talks to the controllers and state store.
 *
 *  core:    protocol, transport, storage and analysis building blocks
 *  domain:  feature modules: state, live view, shooting, controls, media, monitoring
 *  ui:      Compose screens; AppViewModel is a thin facade over the domain modules
 */
class AppGraph(val context: Context) {
    val errors = ErrorReporter()
    /** What no other place has caught: never without a word to the person, who is waiting for something. */
    private val uncaught = CoroutineExceptionHandler { _, e -> ScaiLog.e("SCAI", "Background task failed", e); errors.report(e) }
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default + uncaught)
    val settings = SettingsRepository(context)
    val database = TransferDatabase(context)
    val writer = MediaWriter(context)
    val transfers = TransferManager(settings, database, writer, scope)
    val connection = ConnectionManager(context, settings, transfers, scope)
    val luts = LutStore(context)
    val pipeline = MonitorPipeline(settings) { luts.active }
    val videoSource = ExternalVideoSource(context)
    val audio = UsbAudioMeter(context)
    val media = LocalMediaRepository(context, settings, database)

    // Feature modules
    val camera = CameraStateStore(connection.state, connection.session, scope)
    val deviceHealth = app.scai.core.diag.DeviceHealthTracker(context)
    val liveView = LiveViewController(camera, pipeline, videoSource, settings, errors, scope, deviceHealth,
        photoArriving = { transfers.summary.value.cameraPhotoDownloading })
    val video = VideoController(camera, errors, scope)
    val shooting = ShootingController(camera, settings, errors, scope, video)
    val controls = CameraControlsController(camera, errors, scope)
    val modes = app.scai.domain.ShootingModeController(camera, controls, errors, scope)
    val mediaControl = MediaController(camera, transfers, media, errors, scope)
    val monitoring = MonitoringController(settings, luts, videoSource, audio, errors, scope)
    val presets = app.scai.domain.PresetController(camera, controls, app.scai.domain.PresetStore(File(context.filesDir, "presets.json")), errors, scope)

    val frames = app.scai.domain.FramesController(context, settings, writer, errors, scope, locale = { app.scai.ui.I18n.locale(app.scai.ui.I18n.resolve(settings.current.language)) })

    /** Live-view pipeline measurements for the support report (read-only). */
    fun liveViewReport(): String = buildString {
        val st = liveView.status.value
        val c = pipeline.counters()
        appendLine("--- live view (phone side) ---")
        appendLine("Phase ${st.phase} · source ${liveView.source.value} · holders ${liveView.holders}")
        appendLine("Displayed %.1f fps · received %.1f fps · drop ratio %.0f%% · frame %d×%d · age %d ms"
            .format(st.fps, st.receivedFps, st.dropRatio * 100, st.frameWidth, st.frameHeight, st.frameAgeMillis))
        appendLine("Decode %.1f ms · analysis %.1f ms · arrival→display %.1f ms (last frame)"
            .format(st.decodeMillis, st.analysisMillis, st.pipelineLatencyMillis))
        appendLine("Pipeline counters: received ${c.received} · displayed ${c.displayed} · corrupt ${c.corrupt} · " +
            "bitmap allocations ${c.bitmapAllocations} · analysis allocations ${pipeline.analysisAllocations} · main-thread frames ${c.mainThreadFrames}")
        appendLine("Processing width ${settings.current.processingWidth} px")
        val m = settings.current.monitor
        appendLine("Monitoring tools on: " + FrameAnalyzer.activeTools(m).ifEmpty { listOf("none") }.joinToString(", "))
        appendLine("Scopes: run ${c.scopeRuns} · skipped while busy ${c.scopeSkips} · last %.1f ms · sharpening last %.1f ms · LUT last %.1f ms"
            .format(c.lastScopeMillis, pipeline.sharpenMillis, pipeline.lutMillis))
        appendLine("Colour view: " + when {
            m.lutEnabled && m.lutFile != null -> "LUT ${m.lutFile} at ${(m.lutIntensity * 100).toInt()} % (replaces the ${m.profile} tone view)"
            else -> "input profile ${m.profile}, no LUT"
        })
        camera.profile.value?.let { appendLine("--- camera profile ---"); appendLine(it.describe()) }
        if (camera.state.value.connected) {
            appendLine("--- workflow (Phase 11) ---")
            append(app.scai.core.camera.WorkflowSupport.report(camera.properties.value, camera.capabilities.value))
        }
        appendLine(presets.report())
        append(telemetry().toKeyValue())
        // Phase 14: phone battery, temperature, thermal status, app CPU and memory since live view started.
        runCatching { append(deviceHealth.summary().toKeyValue()) }
    }

    /** Structured live-view telemetry (export v2). Measured on the phone; not hardware-verified. */
    fun telemetry(): TelemetrySnapshot {
        val st = liveView.status.value
        val c = pipeline.counters()
        val p = camera.profile.value
        return TelemetrySnapshot(
            appVersion = "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})",
            phone = "${Build.MANUFACTURER} ${Build.MODEL}", androidApi = Build.VERSION.SDK_INT,
            cameraModel = p?.identity?.model, firmware = p?.identity?.firmware?.ifBlank { null },
            connection = p?.connection?.name, linkSpeed = p?.linkSpeed?.name, protocolLevel = p?.protocolLevel,
            camera = camera.session.value?.liveViewCounters(),
            presentedFps = st.fps, receivedFps = st.receivedFps, dropRatio = st.dropRatio,
            decodeMillis = st.decodeMillis, analysisMillis = st.analysisMillis, arrivalToDisplayMillis = st.pipelineLatencyMillis,
            frameAgeMillis = st.frameAgeMillis, pipelineReceived = c.received, pipelineDisplayed = c.displayed,
            corruptFrames = c.corrupt, bitmapAllocations = c.bitmapAllocations, mainThreadFrames = c.mainThreadFrames,
        )
    }

    /**
     * Phase 16 (P16-D6): Android memory pressure. Only re-creatable in-memory caches are dropped;
     * live view, transfers, LUTs and user files are never touched. Returns true when caches were trimmed.
     */
    fun onTrimMemory(level: Int): Boolean {
        if (level < android.content.ComponentCallbacks2.TRIM_MEMORY_UI_HIDDEN) return false
        media.trimMemory()
        mediaControl.trimMemory()
        frames.trimMemory()
        ScaiLog.i("SCAI", "Memory pressure (level $level): thumbnail caches cleared")
        return true
    }

    /** Full support report: connection, camera probe, live view, log and PTP trace. */
    fun diagnosticsReport(): String = connection.diagnosticsReport(liveViewReport())
}

class ScaiApplication : Application() {
    lateinit var graph: AppGraph
        private set

    /**
     * Set when the object graph could not be built. The process then stays alive so that
     * MainActivity can show the error (CrashReportScreen) instead of closing at once.
     */
    var startupError: Throwable? = null
        private set

    val graphReady: Boolean get() = ::graph.isInitialized

    override fun onCreate() {
        super.onCreate()
        installCrashLog()
        ScaiLog.addSink(LogcatSink)
        if (BuildConfig.DEBUG) ScaiLog.minRingLevel = LogLevel.DEBUG
        ScaiLog.i("SCAI", "SCAI ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}) on ${Build.MANUFACTURER} ${Build.MODEL}, API ${Build.VERSION.SDK_INT}")
        try {
            graph = AppGraph(this)
            app.scai.core.connection.AppVisibility.install()
        } catch (e: Throwable) {
            startupError = e
            writeCrash(this, Thread.currentThread(), e)
            Log.e("SCAI", "Startup failed", e)
        }
    }

    @Suppress("OVERRIDE_DEPRECATION")
    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (::graph.isInitialized) graph.onTrimMemory(level)
    }

    /** Crash recovery: the last uncaught exception is kept and shown in Settings → Diagnostics. */
    private fun installCrashLog() {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e ->
            writeCrash(this, t, e)
            previous?.uncaughtException(t, e)
        }
    }

    private object LogcatSink : LogSink {
        override fun write(entry: app.scai.core.log.LogEntry, throwable: Throwable?) {
            val p = when (entry.level) { LogLevel.DEBUG -> Log.DEBUG; LogLevel.INFO -> Log.INFO; LogLevel.WARN -> Log.WARN; LogLevel.ERROR -> Log.ERROR }
            Log.println(p, "SCAI/${entry.tag}", entry.message + (throwable?.let { "\n" + Log.getStackTraceString(it) } ?: ""))
        }
    }

    companion object {
        fun lastCrash(context: Context): String? = File(context.filesDir, "last_crash.txt").takeIf { it.exists() }?.readText()
        fun clearCrash(context: Context) {
            File(context.filesDir, "last_crash.txt").delete()
            File(context.filesDir, CRASH_SEEN).delete()
        }

        /** True when a crash was recorded and its report screen has not been shown yet. */
        fun crashReportPending(context: Context): Boolean =
            File(context.filesDir, "last_crash.txt").exists() && !File(context.filesDir, CRASH_SEEN).exists()

        fun markCrashSeen(context: Context) { runCatching { File(context.filesDir, CRASH_SEEN).writeText("1") } }

        internal fun writeCrash(context: Context, t: Thread, e: Throwable) {
            runCatching {
                val sw = StringWriter(); e.printStackTrace(PrintWriter(sw))
                File(context.filesDir, "last_crash.txt").writeText(
                    "SCAI ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE}) on ${Build.MANUFACTURER} ${Build.MODEL} API ${Build.VERSION.SDK_INT}\n" +
                        "Thread ${t.name}\n$sw"
                )
                File(context.filesDir, CRASH_SEEN).delete()
            }
        }

        private const val CRASH_SEEN = "last_crash.seen"
    }
}

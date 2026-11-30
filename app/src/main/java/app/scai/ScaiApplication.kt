package app.scai

import android.app.Application
import android.content.Context
import android.os.Build
import android.util.Log
import app.scai.core.analysis.LutStore
import app.scai.core.connection.ConnectionManager
import app.scai.core.live.MonitorPipeline
import app.scai.core.media.LocalMediaRepository
import app.scai.core.transfer.MediaWriter
import app.scai.core.transfer.TransferDatabase
import app.scai.core.transfer.TransferManager
import app.scai.core.uvc.ExternalVideoSource
import app.scai.core.uvc.UsbAudioMeter
import app.scai.settings.SettingsRepository
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter

/** Application-wide object graph. Camera sessions and transfers outlive activities. */
class AppGraph(val context: Context) {
    private val errors = CoroutineExceptionHandler { _, e -> Log.e("SCAI", "Background task failed", e) }
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default + errors)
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
}

class ScaiApplication : Application() {
    lateinit var graph: AppGraph
        private set

    override fun onCreate() {
        super.onCreate()
        installCrashLog()
        graph = AppGraph(this)
    }

    /** Crash recovery: the last uncaught exception is kept and shown in Settings → Diagnostics. */
    private fun installCrashLog() {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e ->
            runCatching {
                val sw = StringWriter(); e.printStackTrace(PrintWriter(sw))
                File(filesDir, "last_crash.txt").writeText(
                    "SCAI ${BuildConfig.VERSION_NAME} on ${Build.MANUFACTURER} ${Build.MODEL} API ${Build.VERSION.SDK_INT}\n" +
                        "Thread ${t.name}\n$sw"
                )
            }
            previous?.uncaughtException(t, e)
        }
    }

    companion object {
        fun lastCrash(context: Context): String? = File(context.filesDir, "last_crash.txt").takeIf { it.exists() }?.readText()
        fun clearCrash(context: Context) { File(context.filesDir, "last_crash.txt").delete() }
    }
}

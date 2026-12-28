package app.scai

import android.content.Context
import android.content.Intent
import android.content.res.Configuration
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbManager
import android.os.Build
import android.os.Bundle
import android.view.Menu
import android.view.Window
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.lifecycleScope
import app.scai.settings.SettingsRepository
import app.scai.settings.ThemeMode
import app.scai.ui.FrozenWindowGuard
import app.scai.ui.ScaiRoot
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private val graph get() = (application as ScaiApplication).graph

    // Language preference from 0.3.0 ("scai_language"); unset = follow the device.
    override fun attachBaseContext(newBase: Context) = super.attachBaseContext(SettingsRepository.localized(newBase))

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        val app = application as ScaiApplication
        if (!app.graphReady) {
            // Start-up failed: show the error instead of closing, so it can be sent to the developer.
            val report = ScaiApplication.lastCrash(this) ?: app.startupError?.stackTraceToString() ?: "Unknown start-up error"
            CrashReportScreen.show(this, report, onContinue = null)
            return
        }
        if (savedInstanceState == null && ScaiApplication.crashReportPending(this)) {
            // The previous run crashed: show the report once, then open the app normally.
            ScaiApplication.markCrashSeen(this)
            CrashReportScreen.show(this, ScaiApplication.lastCrash(this).orEmpty(), onContinue = { startUi(); graph.connection.refreshUsb(); graph.videoSource.refresh() })
            return
        }
        startUi()
    }

    private var uiStarted = false

    private fun startUi() {
        uiStarted = true
        // Seen for a moment before the first frame (start, rotation): the colour of the chosen appearance.
        val night = resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
        val dark = when (graph.settings.settings.value.ui.theme) { ThemeMode.DARK -> true; ThemeMode.LIGHT -> false; ThemeMode.SYSTEM -> night }
        window.setBackgroundDrawableResource(if (dark) R.color.window_dark else R.color.window_light)
        setContent { ScaiRoot(graph, onLanguageChanged = { recreate() }) }
        FrozenWindowGuard.install(window)
        if (!handleUsbIntent(intent)) graph.connection.onOpened()
        lifecycleScope.launch {
            graph.settings.settings.collectLatest { s ->
                if (s.ui.keepScreenOn) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleUsbIntent(intent)
    }

    /**
     * SCAI has no options menu. Told otherwise, Android 10 answers the Menu key of a keyboard, pressed twice, with an empty
     * window that nobody can see and that keeps every tap and key from the app (later versions check for that themselves).
     */
    override fun onCreatePanelMenu(featureId: Int, menu: Menu) = featureId != Window.FEATURE_OPTIONS_PANEL && super.onCreatePanelMenu(featureId, menu)

    /** True when SCAI was opened, or brought back, by a camera on the cable. */
    private fun handleUsbIntent(intent: Intent?): Boolean {
        if (!uiStarted || intent?.action != UsbManager.ACTION_USB_DEVICE_ATTACHED) return false
        val device: UsbDevice? = if (Build.VERSION.SDK_INT >= 33) intent.getParcelableExtra(UsbManager.EXTRA_DEVICE, UsbDevice::class.java)
        else @Suppress("DEPRECATION") intent.getParcelableExtra(UsbManager.EXTRA_DEVICE)
        // Android hands the same intent to the page when it is built anew, for example in another language. The camera is not
        // plugged in a second time then, and the user may have disconnected it.
        intent.action = Intent.ACTION_MAIN
        device?.let { graph.connection.onUsbAttached(it) }
        return device != null
    }

    override fun onStart() {
        super.onStart()
        if (!uiStarted) return
        graph.connection.refreshUsb()
        graph.videoSource.refresh()
    }
}

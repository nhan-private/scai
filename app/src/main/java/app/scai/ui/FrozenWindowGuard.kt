package app.scai.ui

import android.os.Build
import android.os.SystemClock
import android.view.Display
import android.view.View
import android.view.Window
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.window.DialogWindowProvider
import app.scai.core.log.ScaiLog

/**
 * Wakes a window that Android 10 no longer draws.
 *
 * When the part of Android that puts the screen together is held up for more than half a second while a window waits for its next
 * buffer, Android 10 takes the window's surface for dead, lets go of it and never fetches another one. The app goes on and
 * answers touches, but the screen stands still until the phone is turned. A window that is drawn without a pause, like the live
 * view, is the likeliest one to be hit. Later versions fetch a new surface themselves (docs/LIVE_VIEW.md, "How it works").
 *
 * The sign is a drawing that Android announces and then leaves out. [renew] makes Android ask for a surface again.
 */
internal class FrozenWindowGuard(
    private val now: () -> Long,
    private val later: (delayMs: Long, run: () -> Unit) -> Unit,
    /** The window can be seen, so its drawings are not left out on purpose. */
    private val visible: () -> Boolean,
    private val renew: () -> Unit,
) {
    private var announcedAt: Long? = null
    private var checking = false

    /** Android is about to draw. */
    fun announced() {
        if (announcedAt == null) announcedAt = now()
        checkIn(LIMIT_MS)
    }

    /** Android draws. */
    fun drawn() { announcedAt = null }

    private fun checkIn(ms: Long) {
        if (!checking) { checking = true; later(ms, ::check) }
    }

    private fun check() {
        checking = false
        val waited = now() - (announcedAt ?: return)
        if (waited < LIMIT_MS) return checkIn(LIMIT_MS - waited)
        announcedAt = null
        if (visible()) renew()
    }

    companion object {
        const val LIMIT_MS = 500L

        /** Watches [window] for as long as it exists. */
        fun install(window: Window) {
            if (Build.VERSION.SDK_INT > Build.VERSION_CODES.Q) return
            val page = window.decorView
            val guard = FrozenWindowGuard(
                now = SystemClock::uptimeMillis,
                later = { ms, check -> page.postDelayed(check, ms) },
                visible = { page.isAttachedToWindow && page.windowVisibility == View.VISIBLE && page.display?.state != Display.STATE_OFF },
                renew = {
                    ScaiLog.w("Window", "Android stopped drawing SCAI. Asking for a new surface.")
                    window.attributes = window.attributes
                },
            )
            page.viewTreeObserver.addOnPreDrawListener { guard.announced(); true }
            page.viewTreeObserver.addOnDrawListener(guard::drawn)
        }

        /** The same for a dialog: it is a window of its own. */
        @Composable fun InstallInDialog() {
            val view = LocalView.current
            DisposableEffect(view) { (view.parent as? DialogWindowProvider)?.window?.let(::install); onDispose { } }
        }
    }
}

package app.scai.core.connection

import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner

/**
 * Whether any SCAI screen is visible. Used to lower background work (e.g. the camera property
 * poll) while the app is in the background; transfers are not affected.
 */
object AppVisibility {
    @Volatile var foreground: Boolean = true
        private set

    /** Call once from Application.onCreate (main thread). */
    fun install() {
        ProcessLifecycleOwner.get().lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onStart(owner: LifecycleOwner) { foreground = true }
            override fun onStop(owner: LifecycleOwner) { foreground = false }
        })
    }
}

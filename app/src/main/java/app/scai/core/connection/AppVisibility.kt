package app.scai.core.connection

import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first

/**
 * Whether any SCAI screen is visible. Used to lower background work (e.g. the camera property
 * poll) while the app is in the background; transfers are not affected.
 */
object AppVisibility {
    private val onScreen = MutableStateFlow(true)
    val foreground: Boolean get() = onScreen.value

    /** Returns at once while SCAI is on the screen, otherwise when it is opened again. */
    suspend fun awaitForeground() { onScreen.first { it } }

    /** Call once from Application.onCreate (main thread). */
    fun install() {
        ProcessLifecycleOwner.get().lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onStart(owner: LifecycleOwner) { onScreen.value = true }
            override fun onStop(owner: LifecycleOwner) { onScreen.value = false }
        })
    }
}

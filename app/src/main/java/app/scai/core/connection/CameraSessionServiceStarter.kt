package app.scai.core.connection

import android.content.Context
import android.content.Intent
import app.scai.core.log.ScaiLog
import androidx.core.content.ContextCompat
import app.scai.core.transfer.CameraSessionService

object CameraSessionServiceStarter {
    /**
     * A plain start first. It is allowed while SCAI is on the screen, which is when cameras are connected, and it has no time limit.
     * After startForegroundService() Android closes the whole app when the notification is not there in time, and the first screen can
     * keep a slow phone busy for longer than that: seen on Android 17 when plugging in the camera opened SCAI.
     */
    fun start(context: Context) {
        val service = Intent(context, CameraSessionService::class.java)
        runCatching { context.startService(service) }
            // Not on the screen: allowed up to Android 11. From Android 12 on it is refused; the session still works while SCAI
            // is visible, and the service starts with the next connection made on the screen.
            .recoverCatching { ContextCompat.startForegroundService(context, service) }
            .onFailure { ScaiLog.w("SCAI", "Foreground service not started: ${it.message}") }
    }
}

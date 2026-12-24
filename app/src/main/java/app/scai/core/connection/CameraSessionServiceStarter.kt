package app.scai.core.connection

import android.content.Context
import android.content.Intent
import app.scai.core.log.ScaiLog
import androidx.core.content.ContextCompat
import app.scai.core.transfer.CameraSessionService

object CameraSessionServiceStarter {
    fun start(context: Context) {
        runCatching {
            ContextCompat.startForegroundService(context, Intent(context, CameraSessionService::class.java))
        }.onFailure {
            // Starting from the background is restricted on Android 12+; the session still works
            // while SCAI is visible, and the service starts on the next foreground connection.
            ScaiLog.w("SCAI", "Foreground service not started: ${it.message}")
        }
    }
}

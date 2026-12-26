package app.scai.core.transfer

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import app.scai.MainActivity
import app.scai.R
import app.scai.ScaiApplication
import app.scai.core.connection.LinkState
import app.scai.core.log.ScaiLog
import app.scai.settings.SettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * Foreground service (type connectedDevice) that keeps the camera session and the transfer
 * queue alive while SCAI is in the background, so captures keep saving when the screen is off.
 * Stops itself once the camera is disconnected and no transfers remain.
 */
class CameraSessionService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var job: Job? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var lastStart = 0

    override fun onBind(intent: Intent?): IBinder? = null

    override fun attachBaseContext(newBase: Context) = super.attachBaseContext(SettingsRepository.localized(newBase))

    override fun onCreate() {
        super.onCreate()
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CHANNEL, getString(R.string.notif_channel), NotificationManager.IMPORTANCE_LOW))
        val type = if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE else 0
        // Android refuses when SCAI has left the screen in the meantime; the session then works without the service while SCAI is open.
        runCatching { ServiceCompat.startForeground(this, ID, build(getString(R.string.notif_connecting), null, -1f), type) }.onFailure {
            ScaiLog.w("SCAI", "Foreground service refused: ${it.message}")
            stopSelf(); return
        }
        wakeLock = getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "scai:session").apply {
            setReferenceCounted(false); acquire(4 * 60 * 60 * 1000L)
        }
        val graph = (application as ScaiApplication).graph
        job = scope.launch {
            // conflate: the newest state is always shown, however fast they come; states in between may be skipped.
            combine(graph.connection.state, graph.transfers.summary, shown) { s, t, _ -> s to t }.conflate().collect { (state, sum) ->
                if (idle(state, sum)) {
                    // Only the start seen last is ended: a camera connected at this very moment has asked for the service again.
                    do delay(3000) while (idle(graph.connection.state.value, graph.transfers.summary.value) && !stopSelfResult(lastStart))
                    return@collect
                }
                val busy = sum.active + sum.queued > 0
                val title = when {
                    state is LinkState.Connected -> getString(R.string.notif_connected, state.session.identity.displayName)
                    state.recovering -> getString(R.string.notif_reconnecting)
                    state is LinkState.Connecting -> getString(R.string.notif_connecting)
                    else -> getString(R.string.notif_saving)
                }
                val text = if (busy) getString(R.string.notif_transfers, sum.active + sum.queued, sum.savedThisSession)
                else getString(R.string.notif_saved, sum.savedThisSession)
                nm.notify(ID, build(title, text, if (sum.active > 0) sum.currentProgress else -1f))
                // Android drops updates when many come in less than a second, and the dropped one could be the last.
                delay(UPDATE_MILLIS)
            }
        }
    }

    private fun idle(state: LinkState, sum: TransferSummary) =
        state !is LinkState.Connected && state !is LinkState.Reconnecting && state !is LinkState.Connecting && sum.active + sum.queued == 0

    private fun build(title: String, text: String?, progress: Float): Notification {
        val pi = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        return NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_stat_scai)
            .setContentTitle(title)
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(pi)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .apply { if (progress >= 0f) setProgress(1000, (progress * 1000).toInt(), false) }
            .build()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int { lastStart = startId; return START_NOT_STICKY }

    override fun onDestroy() {
        job?.cancel()
        scope.cancel()
        wakeLock?.let { if (it.isHeld) it.release() }
        super.onDestroy()
    }

    companion object {
        private const val CHANNEL = "camera_session"
        private const val ID = 42
        private const val UPDATE_MILLIS = 400L
        private val shown = MutableStateFlow(0)

        /** Android drops notifications sent before the user allowed them, so the current one is sent again after a yes. */
        fun showAgain() = shown.update { it + 1 }
    }
}

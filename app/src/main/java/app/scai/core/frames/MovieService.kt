package app.scai.core.frames

import android.app.ActivityManager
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
import app.scai.MainActivity
import app.scai.R
import app.scai.ScaiApplication
import app.scai.core.log.ScaiLog
import app.scai.domain.FrameSaving
import app.scai.settings.SettingsRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.takeWhile
import kotlinx.coroutines.launch

/** Keeps SCAI running while a framed video is being written, shows how far it is, and says when it is finished. Ends with the work. */
class MovieService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var awake: PowerManager.WakeLock? = null

    override fun onBind(intent: Intent?): IBinder? = null
    override fun attachBaseContext(newBase: Context) = super.attachBaseContext(SettingsRepository.localized(newBase))

    override fun onCreate() {
        super.onCreate()
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CHANNEL, getString(R.string.notif_movies), NotificationManager.IMPORTANCE_LOW))
        val type = if (Build.VERSION.SDK_INT >= 35) ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROCESSING else ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
        // Not by way of ServiceCompat: androidx.core 1.18.0 does not know media processing yet and passes "no type" on, which Android 15 refuses.
        // When Android refuses, the video is still written as long as SCAI stays open.
        runCatching { startForeground(ID, build(FrameSaving.Working(0, 1)), type) }.onFailure { ScaiLog.w("Video", "Foreground service refused: ${it.message}"); stopSelf(); return }
        awake = getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "scai:movie").apply { setReferenceCounted(false); acquire(LONGEST) }
        val frames = (application as ScaiApplication).graph.frames
        scope.launch {
            frames.saving.takeWhile { it is FrameSaving.Working }.collect { nm.notify(ID, build(it as FrameSaving.Working)); delay(500) }
            val end = frames.saving.value
            if (end is FrameSaving.Done && away()) nm.notify(ID + 1, finished(end))
            stopSelf()
        }
    }

    /** Another app is on the screen: this process is only kept for the service. */
    private fun away() = ActivityManager.RunningAppProcessInfo().also(ActivityManager::getMyMemoryState).importance > ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND

    private fun base(title: String, text: String?) = NotificationCompat.Builder(this, CHANNEL).setSmallIcon(R.drawable.ic_stat_scai).setContentTitle(title).setContentText(text)
        .setContentIntent(PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE))

    private fun build(s: FrameSaving.Working): Notification {
        val percent = ((s.part ?: 0f) * 100).toInt()
        return base(getString(R.string.notif_movie), if (s.all == 1) getString(R.string.notif_movie_percent, percent) else getString(R.string.notif_movie_of, s.done + 1, s.all, percent))
            .setOngoing(true).setOnlyAlertOnce(true).setCategory(NotificationCompat.CATEGORY_PROGRESS).setProgress(1000, (s.whole * 1000).toInt(), s.part == null)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE).build()
    }

    private fun finished(s: FrameSaving.Done) = base(getString(if (s.saved.isNotEmpty()) R.string.notif_movie_done else R.string.notif_movie_failed), s.movie?.name ?: getString(R.string.notif_movie_open)).setAutoCancel(true).build()

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int = START_NOT_STICKY

    /** Android 15 and later: six hours a day are the most. The work goes on as long as SCAI is on the screen. */
    override fun onTimeout(startId: Int, type: Int) { ScaiLog.w("Video", "Foreground time is used up"); stopSelf() }

    override fun onDestroy() { scope.cancel(); awake?.let { if (it.isHeld) it.release() }; super.onDestroy() }

    companion object {
        private const val CHANNEL = "movies"
        private const val ID = 51
        private const val LONGEST = 6 * 60 * 60 * 1000L

        /** A plain start, which is allowed while SCAI is on the screen: that is where "Save" is tapped. */
        fun start(context: Context) { runCatching { context.startService(Intent(context, MovieService::class.java)) }.onFailure { ScaiLog.w("Video", "Service not started: ${it.message}") } }
    }
}

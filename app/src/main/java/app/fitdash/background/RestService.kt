package app.fitdash.background

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.app.ServiceCompat
import app.fitdash.MainActivity
import app.fitdash.R
import java.time.Instant

private const val COUNTDOWN_CHANNEL = "rest_countdown"
private const val OVER_CHANNEL = "rest_over"
private const val COUNTDOWN_ID = 20
private const val OVER_ID = 21
private const val UNTIL = "until"
private const val NEXT = "next"

// Counts a rest down while the workout is out of sight: screen off, or another app in front. In sight, the screen does it.
// A short service may run for three minutes, which covers a rest; an alarm would need its own permission to be on time.
class RestService : Service() {
    private val handler = Handler(Looper.getMainLooper())
    private var awake: PowerManager.WakeLock? = null

    override fun onBind(intent: Intent?) = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val until = intent?.getLongExtra(UNTIL, 0L) ?: 0L
        val left = until - System.currentTimeMillis()
        if (left <= 0) {
            stopSelf()
            return START_NOT_STICKY
        }
        val next = intent?.getStringExtra(NEXT).orEmpty()
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel(COUNTDOWN_CHANNEL, "Rest countdown", NotificationManager.IMPORTANCE_LOW))
        manager.createNotificationChannel(NotificationChannel(OVER_CHANNEL, "Rest over", NotificationManager.IMPORTANCE_HIGH).apply { enableVibration(true) })
        val open = PendingIntent.getActivity(this, OVER_ID, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val base = { channel: String, title: String ->
            NotificationCompat.Builder(this, channel).setSmallIcon(R.drawable.ic_notify).setContentTitle(title).setContentText(next)
                .setContentIntent(open).setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
        }
        try {
            ServiceCompat.startForeground(
                this, COUNTDOWN_ID,
                base(COUNTDOWN_CHANNEL, "Rest").setOngoing(true).setSilent(true).setUsesChronometer(true).setChronometerCountDown(true).setWhen(until)
                    .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE).build(),
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SHORT_SERVICE,
            )
        } catch (e: IllegalStateException) {
            // The app was already in the background when this ran.
            Log.w("fitdash", "Could not count the rest down", e)
            stopSelf()
            return START_NOT_STICKY
        }
        awake = getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "fitdash:rest").apply { acquire(left + 5_000) }
        handler.postDelayed({
            if (NotificationManagerCompat.from(this).areNotificationsEnabled()) {
                manager.notify(OVER_ID, base(OVER_CHANNEL, "Rest over").setCategory(NotificationCompat.CATEGORY_ALARM).setPriority(NotificationCompat.PRIORITY_HIGH).setAutoCancel(true).build())
            }
            stopSelf()
        }, left)
        return START_NOT_STICKY
    }

    override fun onTimeout(startId: Int) = stopSelf()

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        awake?.let { if (it.isHeld) it.release() }
    }

    companion object {
        fun start(context: Context, until: Instant, next: String) {
            context.startService(Intent(context, RestService::class.java).putExtra(UNTIL, until.toEpochMilli()).putExtra(NEXT, next))
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, RestService::class.java))
            context.getSystemService(NotificationManager::class.java).cancel(OVER_ID)
        }
    }
}

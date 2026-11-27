package com.stepan.boostr.service

import android.annotation.SuppressLint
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
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.stepan.boostr.MainActivity
import com.stepan.boostr.R
import com.stepan.boostr.data.BoostrState
import com.stepan.boostr.data.BoostrStore
import com.stepan.boostr.data.fmtDb
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * Foreground service – drží Boostr naživu na pozadí a ukazuje ovládací notifikaci.
 * V kroku 2 sem přibude audio engine (DynamicsProcessing navěšený na session Spotify).
 */
@SuppressLint("MissingPermission") // bez POST_NOTIFICATIONS se notifikace jen nezobrazí, service běží dál
class BoostrService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var observing = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // Po každém startForegroundService() musíme zavolat startForeground(), jinak Android appku shodí.
        goForeground()

        when (intent?.action) {
            ACTION_TOGGLE -> BoostrStore.toggle()
            ACTION_NEXT_PRESET -> BoostrStore.nextPreset()
            ACTION_BOOST_UP -> BoostrStore.setBoost(BoostrStore.state.value.boostDb + 1f)
        }

        if (!observing) {
            observing = true
            scope.launch {
                BoostrStore.state
                    .map { Triple(it.enabled, it.presetLabel, it.boostDb) }
                    .distinctUntilChanged()
                    .collect { notificationManager().notify(NOTIFICATION_ID, buildNotification(BoostrStore.state.value)) }
            }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private fun goForeground() {
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        } else 0
        ServiceCompat.startForeground(this, NOTIFICATION_ID, buildNotification(BoostrStore.state.value), type)
    }

    private fun notificationManager(): NotificationManager =
        getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    private fun createChannel() {
        val channel = NotificationChannel(CHANNEL_ID, "Boostr controls", NotificationManager.IMPORTANCE_LOW).apply {
            description = "Quick controls for effects, presets and boost"
            setShowBadge(false)
        }
        notificationManager().createNotificationChannel(channel)
    }

    private fun buildNotification(s: BoostrState): Notification {
        val open = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val b = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_boostr)
            .setContentIntent(open)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)

        if (s.enabled) {
            b.setContentTitle("${s.presetLabel} · ${fmtDb(s.boostDb)} dB")
                .setContentText("Effects on")
                .addAction(0, "Turn off", action(ACTION_TOGGLE))
                .addAction(0, "Next preset", action(ACTION_NEXT_PRESET))
                .addAction(0, "Boost +1", action(ACTION_BOOST_UP))
        } else {
            b.setContentTitle("Boostr is paused")
                .setContentText("Effects off · ${s.presetLabel}")
                .addAction(0, "Turn on", action(ACTION_TOGGLE))
        }
        return b.build()
    }

    private fun action(name: String): PendingIntent = PendingIntent.getService(
        this, name.hashCode(),
        Intent(this, BoostrService::class.java).setAction(name),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    companion object {
        private const val CHANNEL_ID = "boostr_controls"
        private const val NOTIFICATION_ID = 1
        private const val ACTION_TOGGLE = "com.stepan.boostr.TOGGLE"
        private const val ACTION_NEXT_PRESET = "com.stepan.boostr.NEXT_PRESET"
        private const val ACTION_BOOST_UP = "com.stepan.boostr.BOOST_UP"

        fun start(context: Context) {
            ContextCompat.startForegroundService(context, Intent(context, BoostrService::class.java))
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, BoostrService::class.java))
        }
    }
}

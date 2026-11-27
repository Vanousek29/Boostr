package com.stepan.boostr.service

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.media.audiofx.AudioEffect
import android.os.Build
import android.os.IBinder
import android.service.quicksettings.TileService
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.stepan.boostr.MainActivity
import com.stepan.boostr.R
import com.stepan.boostr.audio.AudioEngine
import com.stepan.boostr.audio.DeviceWatcher
import com.stepan.boostr.data.BoostrState
import com.stepan.boostr.data.BoostrStore
import com.stepan.boostr.data.EngineStatus
import com.stepan.boostr.data.EngineStatusStore
import com.stepan.boostr.data.engineSummary
import com.stepan.boostr.data.fmtDb
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * Foreground service – srdce Boostru.
 * - drží audio engine a posílá mu každou změnu nastavení
 * - poslouchá, když přehrávač (Spotify…) otevře nebo zavře audio session
 * - hlídá sluchátka (auto-switch presetů)
 * - ukládá nastavení a ukazuje ovládací notifikaci
 */
@SuppressLint("MissingPermission") // bez POST_NOTIFICATIONS se notifikace jen nezobrazí, service běží dál
class BoostrService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var engine: AudioEngine
    private lateinit var devices: DeviceWatcher
    private var started = false

    /** Přehrávače posílají tyhle broadcasty, aby se na ně mohly navěsit ekvalizéry. */
    private val sessionReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            val session = intent.getIntExtra(AudioEffect.EXTRA_AUDIO_SESSION, -1)
            val pkg = intent.getStringExtra(AudioEffect.EXTRA_PACKAGE_NAME)
            when (intent.action) {
                AudioEffect.ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION -> engine.onSessionOpened(session, pkg)
                AudioEffect.ACTION_CLOSE_AUDIO_EFFECT_CONTROL_SESSION -> engine.onSessionClosed(session)
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        BoostrStore.init(this)
        createChannel()
        engine = AudioEngine(this)
        devices = DeviceWatcher(this)
    }

    @OptIn(FlowPreview::class)
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // Po každém startForegroundService() musíme zavolat startForeground(), jinak Android appku shodí.
        goForeground()

        when (intent?.action) {
            ACTION_TOGGLE -> BoostrStore.toggle()
            ACTION_NEXT_PRESET -> BoostrStore.nextPreset()
            ACTION_BOOST_UP -> BoostrStore.setBoost(BoostrStore.state.value.boostDb + 1f)
        }

        if (!started) {
            started = true

            ContextCompat.registerReceiver(
                this,
                sessionReceiver,
                IntentFilter().apply {
                    addAction(AudioEffect.ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION)
                    addAction(AudioEffect.ACTION_CLOSE_AUDIO_EFFECT_CONTROL_SESSION)
                },
                ContextCompat.RECEIVER_EXPORTED, // posílají to jiné appky
            )
            devices.start()

            // Každá změna nastavení → do engine
            scope.launch {
                BoostrStore.state.collect { engine.apply(it) }
            }

            // Ukládání – až se posuvník přestane hýbat
            scope.launch {
                BoostrStore.state.drop(1).debounce(400).collect { BoostrStore.persistNow() }
            }

            // Notifikace + Quick Settings dlaždice – jen když se změní něco, co je v nich vidět
            scope.launch {
                BoostrStore.state
                    .map { Triple(it.enabled, it.presetLabel, it.boostDb) }
                    .distinctUntilChanged()
                    .combine(EngineStatusStore.status) { _, status -> status }
                    .collect { status ->
                        notificationManager().notify(NOTIFICATION_ID, buildNotification(BoostrStore.state.value, status))
                        refreshTile()
                    }
            }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        if (started) {
            runCatching { unregisterReceiver(sessionReceiver) }
            devices.stop()
        }
        BoostrStore.persistNow()
        scope.cancel()
        engine.release()
        super.onDestroy()
    }

    private fun refreshTile() {
        runCatching {
            TileService.requestListeningState(this, ComponentName(this, BoostrTileService::class.java))
        }
    }

    private fun goForeground() {
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        } else 0
        ServiceCompat.startForeground(
            this,
            NOTIFICATION_ID,
            buildNotification(BoostrStore.state.value, EngineStatusStore.status.value),
            type,
        )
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

    private fun buildNotification(s: BoostrState, status: EngineStatus): Notification {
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
                .setContentText(engineSummary(s, status))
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

        /** Spustí service. Na pozadí to Android někdy nedovolí – pak nespadneme, jen to zalogujeme. */
        fun start(context: Context) {
            try {
                ContextCompat.startForegroundService(context, Intent(context, BoostrService::class.java))
            } catch (e: Exception) {
                Log.w("BoostrService", "Could not start service", e)
            }
        }
    }
}

package com.vibralab.dsp.audio

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.media.audiofx.AudioEffect
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.vibralab.dsp.MainActivity
import com.vibralab.dsp.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class DspForegroundService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var engine: SystemDspEngine
    private var receiverRegistered = false

    private val sessionReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent == null) return
            val sessionId = intent.getIntExtra(AudioEffect.EXTRA_AUDIO_SESSION, AudioEffect.ERROR_BAD_VALUE)
            if (sessionId <= 0) return
            when (intent.action) {
                AudioEffect.ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION -> {
                    engine.attachSession(sessionId, DspRepository.state.value)
                    updateNotification()
                }
                AudioEffect.ACTION_CLOSE_AUDIO_EFFECT_CONTROL_SESSION -> {
                    engine.detachSession(sessionId)
                    updateNotification()
                }
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        DspRepository.init(this)
        engine = SystemDspEngine(this)
        createNotificationChannel()
        startForegroundCompat(buildNotification(DspRepository.state.value))

        engine.attachGlobalSession(DspRepository.state.value)
        registerSessionReceiver()

        scope.launch {
            DspRepository.state.collectLatest { st ->
                engine.applyState(st)
                updateNotification()
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_TOGGLE_DSP -> DspRepository.updateState { it.copy(enabled = !it.enabled) }
            ACTION_RESET_ZERO -> DspRepository.resetToZero()
            ACTION_REFRESH_VISUALIZER -> engine.ensureVisualizer()
            ACTION_STOP_SERVICE -> {
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        unregisterSessionReceiver()
        engine.release()
        scope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun registerSessionReceiver() {
        if (receiverRegistered) return
        val filter = IntentFilter().apply {
            addAction(AudioEffect.ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION)
            addAction(AudioEffect.ACTION_CLOSE_AUDIO_EFFECT_CONTROL_SESSION)
        }
        ContextCompat.registerReceiver(
            this,
            sessionReceiver,
            filter,
            ContextCompat.RECEIVER_EXPORTED
        )
        receiverRegistered = true
    }

    private fun unregisterSessionReceiver() {
        if (!receiverRegistered) return
        runCatching { unregisterReceiver(sessionReceiver) }
        receiverRegistered = false
    }

    private fun startForegroundCompat(notification: Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun createNotificationChannel() {
        val manager = getSystemService(NotificationManager::class.java) ?: return
        val channel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.service_channel_name),
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = getString(R.string.service_channel_desc)
            setShowBadge(false)
        }
        manager.createNotificationChannel(channel)
    }

    private fun updateNotification() {
        val manager = getSystemService(NotificationManager::class.java) ?: return
        manager.notify(NOTIFICATION_ID, buildNotification(DspRepository.state.value))
    }

    private fun buildNotification(state: DspState): Notification {
        val openIntent = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val toggleIntent = PendingIntent.getService(
            this, 1,
            Intent(this, DspForegroundService::class.java).setAction(ACTION_TOGGLE_DSP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val resetIntent = PendingIntent.getService(
            this, 2,
            Intent(this, DspForegroundService::class.java).setAction(ACTION_RESET_ZERO),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val status = DspRepository.status.value
        val subtitle = if (state.enabled) {
            "${state.countActiveControls()} ajustes activos · ${status.statusMessage}"
        } else {
            "Bypass activo — toca para reactivar"
        }

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(if (state.enabled) "VibraLab DSP activo" else "VibraLab DSP en pausa")
            .setContentText(subtitle)
            .setContentIntent(openIntent)
            .setOngoing(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .addAction(0, if (state.enabled) "Pausar" else "Activar", toggleIntent)
            .addAction(0, "Todo en 0", resetIntent)
            .build()
    }

    companion object {
        const val CHANNEL_ID = "vibralab_dsp_channel"
        const val NOTIFICATION_ID = 1001
        const val ACTION_TOGGLE_DSP = "com.vibralab.dsp.TOGGLE_DSP"
        const val ACTION_RESET_ZERO = "com.vibralab.dsp.RESET_ZERO"
        const val ACTION_REFRESH_VISUALIZER = "com.vibralab.dsp.REFRESH_VISUALIZER"
        const val ACTION_STOP_SERVICE = "com.vibralab.dsp.STOP_SERVICE"

        fun start(context: Context, action: String? = null) {
            val intent = Intent(context, DspForegroundService::class.java).apply {
                this.action = action
            }
            ContextCompat.startForegroundService(context, intent)
        }
    }
}

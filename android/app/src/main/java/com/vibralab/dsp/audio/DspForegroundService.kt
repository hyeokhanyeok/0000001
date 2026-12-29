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
import android.media.AudioManager
import android.media.AudioPlaybackConfiguration
import android.media.audiofx.AudioEffect
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.vibralab.dsp.MainActivity
import com.vibralab.dsp.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

class DspForegroundService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var engine: SystemDspEngine
    private var audioManager: AudioManager? = null
    private var receiverRegistered = false
    private var playbackCallbackRegistered = false
    private var lfoJob: Job? = null

    private val playbackCallback = object : AudioManager.AudioPlaybackCallback() {
        override fun onPlaybackConfigChanged(configs: List<AudioPlaybackConfiguration>) {
            // Re-apply effects whenever another app starts/changes audio playback!
            runCatching {
                engine.applyState(DspRepository.state.value)
                updateNotification()
            }
        }
    }

    private val sessionReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent == null) return
            if (intent.getStringExtra(AudioEffect.EXTRA_PACKAGE_NAME) == packageName) return
            val sessionId = intent.getIntExtra(AudioEffect.EXTRA_AUDIO_SESSION, AudioEffect.ERROR_BAD_VALUE)
            if (sessionId <= 0) return
            when (intent.action) {
                AudioEffect.ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION -> {
                    engine.attachSession(sessionId, DspRepository.state.value, isLocalPlayer = false)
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
        audioManager = getSystemService(AudioManager::class.java)

        createNotificationChannel()
        startForegroundCompat(buildNotification(DspRepository.state.value))

        engine.attachGlobalSession(DspRepository.state.value)
        registerSessionReceiver()
        registerPlaybackCallback()

        val enginePrefs = getSharedPreferences("vibralab_engine_prefs", Context.MODE_PRIVATE)
        engine.setForceHwEq(enginePrefs.getBoolean("force_hw_eq", false))
        engine.setCoexistMode(enginePrefs.getBoolean("coexist_mode", false))

        NativeAudioPlayer.setSessionListener { sid ->
            if (sid > 0) {
                engine.attachLocalPlayerSession(sid, DspRepository.state.value)
            } else {
                engine.detachLocalPlayerSession()
            }
            engine.ensureVisualizer()
            updateNotification()
        }

        scope.launch {
            DspRepository.state.collectLatest { st ->
                engine.applyState(st)
                updateLfoLoop(st)
                updateNotification()
            }
        }
    }

    private fun updateLfoLoop(state: DspState) {
        val needsLfo = !state.bypassed && (
            (state.tremor.enabled && state.tremor.rateHz > 0.1f && state.tremor.depth > 0.02f) ||
                (state.woofer.active && state.woofer.pulseHz > 0.1f) ||
                (state.toneGen.enabled && state.toneGen.lfoRateHz > 0.05f && state.toneGen.lfoDepth > 0.01f) ||
                (state.surround.orbitEnabled && state.surround.orbitRateHz > 0.04f)
            )
        if (!needsLfo) {
            lfoJob?.cancel()
            lfoJob = null
            return
        }
        if (lfoJob?.isActive == true) return
        lfoJob = scope.launch {
            val startNs = System.nanoTime()
            while (true) {
                val st = DspRepository.state.value
                val t = (System.nanoTime() - startNs) / 1_000_000_000.0
                val tremorVal = if (st.tremor.enabled && st.tremor.rateHz > 0.1f) {
                    val phase = (t * st.tremor.rateHz) % 1.0
                    when (st.tremor.waveform) {
                        "square" -> if (phase < 0.5) 1f else -1f
                        "sawtooth" -> (phase * 2.0 - 1.0).toFloat()
                        "seismic" -> (sin(phase * 2.0 * PI) * 0.7 + sin(phase * 6.0 * PI) * 0.3).toFloat()
                        else -> sin(phase * 2.0 * PI).toFloat()
                    }
                } else 0f
                val pulseVal = if (st.woofer.active && st.woofer.pulseHz > 0.1f) {
                    abs(sin(t * st.woofer.pulseHz * PI)).toFloat()
                } else 0f
                val orbitVal = if (st.surround.orbitEnabled && st.surround.orbitRateHz > 0.04f) {
                    ((sin(t * st.surround.orbitRateHz * 2.0 * PI) + 1.0) * 0.5).toFloat()
                } else 0f
                val toneLfoVal = if (st.toneGen.enabled && st.toneGen.lfoRateHz > 0.05f && st.toneGen.lfoDepth > 0.01f) {
                    sin(t * st.toneGen.lfoRateHz * 2.0 * PI).toFloat()
                } else 0f

                engine.applyState(st, tremorVal, pulseVal, orbitVal, toneLfoVal)
                delay(75L)
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_TOGGLE_DSP -> DspRepository.updateState { it.copy(bypassed = !it.bypassed) }
            ACTION_RESET_ZERO -> DspRepository.resetToZero()
            ACTION_REFRESH_VISUALIZER -> {
                engine.releaseVisualizer()
                engine.ensureVisualizer()
            }
            ACTION_REATTACH_ALL -> engine.reattachAll()
            ACTION_TOGGLE_HW_EQ -> {
                val prefs = getSharedPreferences("vibralab_engine_prefs", Context.MODE_PRIVATE)
                val next = !prefs.getBoolean("force_hw_eq", false)
                prefs.edit().putBoolean("force_hw_eq", next).apply()
                engine.setForceHwEq(next)
            }
            ACTION_TOGGLE_COEXIST_MODE -> {
                val prefs = getSharedPreferences("vibralab_engine_prefs", Context.MODE_PRIVATE)
                val next = !prefs.getBoolean("coexist_mode", false)
                prefs.edit().putBoolean("coexist_mode", next).apply()
                engine.setCoexistMode(next)
            }
            ACTION_ATTACH_LOCAL_SESSION -> {
                val sid = NativeAudioPlayer.ui.value.audioSessionId
                if (sid > 0) engine.attachLocalPlayerSession(sid, DspRepository.state.value)
                engine.ensureVisualizer()
            }
            ACTION_STOP_SERVICE -> {
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
        }
        return START_STICKY
    }

    override fun onDestroy() {
        lfoJob?.cancel()
        unregisterPlaybackCallback()
        unregisterSessionReceiver()
        engine.release()
        scope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun registerPlaybackCallback() {
        if (playbackCallbackRegistered) return
        runCatching {
            audioManager?.registerAudioPlaybackCallback(playbackCallback, Handler(Looper.getMainLooper()))
            playbackCallbackRegistered = true
        }
    }

    private fun unregisterPlaybackCallback() {
        if (!playbackCallbackRegistered) return
        runCatching { audioManager?.unregisterAudioPlaybackCallback(playbackCallback) }
        playbackCallbackRegistered = false
    }

    private fun registerSessionReceiver() {
        if (receiverRegistered) return
        val filter = IntentFilter().apply {
            addAction(AudioEffect.ACTION_OPEN_AUDIO_EFFECT_CONTROL_SESSION)
            addAction(AudioEffect.ACTION_CLOSE_AUDIO_EFFECT_CONTROL_SESSION)
        }
        ContextCompat.registerReceiver(this, sessionReceiver, filter, ContextCompat.RECEIVER_EXPORTED)
        receiverRegistered = true
    }

    private fun unregisterSessionReceiver() {
        if (!receiverRegistered) return
        runCatching { unregisterReceiver(sessionReceiver) }
        receiverRegistered = false
    }

    private fun startForegroundCompat(notification: Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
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
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val toggleIntent = PendingIntent.getService(
            this, 1, Intent(this, DspForegroundService::class.java).setAction(ACTION_TOGGLE_DSP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val resetIntent = PendingIntent.getService(
            this, 2, Intent(this, DspForegroundService::class.java).setAction(ACTION_RESET_ZERO),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val subtitle = if (!state.bypassed) {
            "${state.countActiveModules()} módulos · ${DspRepository.status.value.statusMessage}"
        } else {
            "Bypass activo — toca para reactivar"
        }
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(if (!state.bypassed) "VibraLab DSP activo" else "VibraLab DSP en pausa")
            .setContentText(subtitle)
            .setContentIntent(openIntent)
            .setOngoing(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .addAction(0, if (!state.bypassed) "Bypass" else "Activar", toggleIntent)
            .addAction(0, "Todo en 0", resetIntent)
            .build()
    }

    companion object {
        const val CHANNEL_ID = "vibralab_dsp_channel"
        const val NOTIFICATION_ID = 1001
        const val ACTION_TOGGLE_DSP = "com.vibralab.dsp.TOGGLE_DSP"
        const val ACTION_RESET_ZERO = "com.vibralab.dsp.RESET_ZERO"
        const val ACTION_REFRESH_VISUALIZER = "com.vibralab.dsp.REFRESH_VISUALIZER"
        const val ACTION_REATTACH_ALL = "com.vibralab.dsp.REATTACH_ALL"
        const val ACTION_TOGGLE_HW_EQ = "com.vibralab.dsp.TOGGLE_HW_EQ"
        const val ACTION_TOGGLE_COEXIST_MODE = "com.vibralab.dsp.TOGGLE_COEXIST_MODE"
        const val ACTION_ATTACH_LOCAL_SESSION = "com.vibralab.dsp.ATTACH_LOCAL_SESSION"
        const val ACTION_STOP_SERVICE = "com.vibralab.dsp.STOP_SERVICE"

        fun start(context: Context, action: String? = null) {
            val intent = Intent(context, DspForegroundService::class.java).apply {
                this.action = action
            }
            ContextCompat.startForegroundService(context, intent)
        }
    }
}

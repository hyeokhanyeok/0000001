package com.vibralab.dsp.audio

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.audiofx.BassBoost
import android.media.audiofx.DynamicsProcessing
import android.media.audiofx.Virtualizer
import android.media.audiofx.Visualizer
import android.util.Log
import androidx.core.content.ContextCompat
import kotlin.math.hypot
import kotlin.math.log10

class SystemDspEngine(private val context: Context) {

    private class SessionEffects(
        val sessionId: Int,
        var dynamics: DynamicsProcessing? = null,
        var bassBoost: BassBoost? = null,
        var virtualizer: Virtualizer? = null
    ) {
        fun release() {
            runCatching { dynamics?.release() }
            runCatching { bassBoost?.release() }
            runCatching { virtualizer?.release() }
            dynamics = null
            bassBoost = null
            virtualizer = null
        }
    }

    private val sessions = LinkedHashMap<Int, SessionEffects>()
    private var visualizer: Visualizer? = null
    private var globalAttached = false
    private var currentState: DspState = DspState.zeroBaseline()

    fun attachGlobalSession(state: DspState) {
        currentState = state
        attachSession(0, state)
        ensureVisualizer()
        publishStatus()
    }

    fun attachSession(sessionId: Int, state: DspState = currentState) {
        currentState = state
        if (sessions.containsKey(sessionId)) {
            applyToEffects(sessions[sessionId]!!, state)
            publishStatus()
            return
        }

        val bundle = SessionEffects(sessionId)

        // 1) 32-band DynamicsProcessing (PreEQ + 4-band MBC + PostEQ + Limiter)
        runCatching {
            val cfg = DynamicsProcessing.Config.Builder(
                DynamicsProcessing.VARIANT_FAVOR_FREQUENCY_RESOLUTION,
                2,
                true, 32,
                true, 4,
                false, 0,
                true
            )
                .setPreferredFrameDuration(10f)
                .build()

            val dp = DynamicsProcessing(0, sessionId, cfg)
            bundle.dynamics = dp
        }.onFailure {
            Log.w(TAG, "DynamicsProcessing no disponible para sesión $sessionId: ${it.message}")
        }

        // 2) Native hardware BassBoost
        runCatching {
            bundle.bassBoost = BassBoost(0, sessionId)
        }.onFailure {
            Log.w(TAG, "BassBoost no disponible para sesión $sessionId: ${it.message}")
        }

        // 3) Native hardware Virtualizer (Surround)
        runCatching {
            bundle.virtualizer = Virtualizer(0, sessionId)
        }.onFailure {
            Log.w(TAG, "Virtualizer no disponible para sesión $sessionId: ${it.message}")
        }

        val hasAny = bundle.dynamics != null || bundle.bassBoost != null || bundle.virtualizer != null
        if (hasAny) {
            sessions[sessionId] = bundle
            if (sessionId == 0) globalAttached = true
            applyToEffects(bundle, state)
        } else {
            bundle.release()
        }

        publishStatus()
    }

    fun detachSession(sessionId: Int) {
        if (sessionId == 0) return
        sessions.remove(sessionId)?.release()
        publishStatus()
    }

    fun applyState(state: DspState) {
        currentState = state
        if (sessions.isEmpty()) {
            attachSession(0, state)
        } else {
            sessions.values.forEach { applyToEffects(it, state) }
        }
        ensureVisualizer()
        publishStatus()
    }

    private fun applyToEffects(bundle: SessionEffects, state: DspState) {
        val active = state.enabled

        // DynamicsProcessing
        bundle.dynamics?.let { dp ->
            runCatching {
                dp.enabled = active
                val inputGain = (state.masterGainDb + if (state.compEnabled) state.compMakeupDb * 0.5f else 0f)
                    .coerceIn(-12f, 12f)
                dp.setInputGainAllChannelsTo(if (active) inputGain else 0f)

                val combined = state.computeCombinedEq32Bands()
                val eq = DynamicsProcessing.Eq(true, active, 32)
                for (i in 0 until 32) {
                    val band = DynamicsProcessing.EqBand(
                        active,
                        EQ32_FREQS[i],
                        if (active) combined[i] else 0f
                    )
                    eq.setBand(i, band)
                }
                dp.setPreEqAllChannelsTo(eq)

                // 4-band MBC (Sub, Low-Mid, Vocal Mid, Air)
                val mbc = DynamicsProcessing.Mbc(true, active && state.compEnabled, 4)
                val cutoffs = floatArrayOf(120f, 380f, 3600f, 20000f)
                for (b in 0 until 4) {
                    val ratio = if (b == 2 && state.vocalProtection) {
                        state.compRatio.coerceAtMost(3.5f)
                    } else {
                        state.compRatio
                    }
                    mbc.setBand(
                        b,
                        DynamicsProcessing.MbcBand(
                            active && state.compEnabled,
                            cutoffs[b],
                            state.compAttackMs.coerceIn(1f, 200f),
                            state.compReleaseMs.coerceIn(10f, 1000f),
                            ratio.coerceIn(1f, 20f),
                            state.compThresholdDb.coerceIn(-48f, 0f),
                            state.compKneeDb.coerceIn(0f, 24f),
                            -90f,
                            1f,
                            0f,
                            if (state.compEnabled) (state.compMakeupDb * 0.5f).coerceIn(0f, 8f) else 0f
                        )
                    )
                }
                dp.setMbcAllChannelsTo(mbc)

                // Final anti-clip limiter
                val limiter = DynamicsProcessing.Limiter(
                    true,
                    active && state.limiterEnabled,
                    0,
                    2f,
                    60f,
                    10f,
                    state.limiterThresholdDb.coerceIn(-12f, 0f),
                    0f
                )
                dp.setLimiterAllChannelsTo(limiter)
            }.onFailure {
                Log.w(TAG, "Error aplicando DynamicsProcessing en sesión ${bundle.sessionId}: ${it.message}")
            }
        }

        // Native BassBoost
        bundle.bassBoost?.let { bb ->
            runCatching {
                val strength = if (active) state.bassBoostStrength.coerceIn(0, 1000) else 0
                bb.enabled = active && strength > 0
                if (bb.strengthSupported) {
                    bb.setStrength(strength.toShort())
                }
            }
        }

        // Native Virtualizer (Surround)
        bundle.virtualizer?.let { vz ->
            runCatching {
                val strength = if (active) state.surroundStrength.coerceIn(0, 1000) else 0
                vz.enabled = active && strength > 0
                if (vz.strengthSupported) {
                    vz.setStrength(strength.toShort())
                }
            }
        }
    }

    fun ensureVisualizer() {
        val granted = ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED

        if (!granted) {
            releaseVisualizer()
            return
        }
        if (visualizer != null) return

        runCatching {
            val sizeRange = Visualizer.getCaptureSizeRange()
            val captureSize = sizeRange.getOrElse(1) { 512 }.coerceAtMost(512)
            val vz = Visualizer(0).apply {
                this.captureSize = captureSize
                setDataCaptureListener(
                    object : Visualizer.OnDataCaptureListener {
                        override fun onWaveFormDataCapture(
                            v: Visualizer?,
                            waveform: ByteArray?,
                            samplingRate: Int
                        ) = Unit

                        override fun onFftDataCapture(
                            v: Visualizer?,
                            fft: ByteArray?,
                            samplingRate: Int
                        ) {
                            if (fft == null || fft.size < 64) return
                            val bins = FloatArray(32)
                            val half = fft.size / 2
                            for (i in 0 until 32) {
                                val start = ((i.toFloat() / 32f) * (i.toFloat() / 32f) * (half - 2)).toInt()
                                    .coerceIn(1, half - 2)
                                val end = (((i + 1).toFloat() / 32f) * ((i + 1).toFloat() / 32f) * (half - 1)).toInt()
                                    .coerceIn(start + 1, half - 1)
                                var peak = 0f
                                for (k in start until end) {
                                    val re = fft[2 * k].toFloat()
                                    val im = fft[2 * k + 1].toFloat()
                                    val mag = hypot(re, im)
                                    if (mag > peak) peak = mag
                                }
                                val db = if (peak > 0.5f) (20f * log10(peak / 128f)) else -60f
                                bins[i] = ((db + 52f) / 52f).coerceIn(0f, 1f)
                            }
                            DspRepository.publishFft(bins)
                        }
                    },
                    (Visualizer.getMaxCaptureRate() / 2).coerceAtLeast(10000),
                    false,
                    true
                )
                enabled = true
            }
            visualizer = vz
        }.onFailure {
            Log.w(TAG, "Visualizer no disponible: ${it.message}")
            releaseVisualizer()
        }
    }

    private fun releaseVisualizer() {
        runCatching { visualizer?.enabled = false }
        runCatching { visualizer?.release() }
        visualizer = null
    }

    private fun publishStatus() {
        val appSessions = sessions.keys.count { it != 0 }
        val activeAny = sessions.isNotEmpty()
        val msg = when {
            !currentState.enabled -> "Bypass activo (audio original sin filtros)"
            globalAttached && appSessions > 0 -> "Global + $appSessions app(s) activas"
            globalAttached -> "Mezcla global del sistema activa (sesión 0)"
            appSessions > 0 -> "Activo en $appSessions sesión(es) de audio"
            else -> "Esperando sesión de audio del sistema"
        }
        DspRepository.updateStatus {
            it.copy(
                serviceRunning = true,
                dspActive = currentState.enabled && activeAny,
                globalAttached = globalAttached,
                activeSessions = appSessions,
                visualizerActive = visualizer != null,
                statusMessage = msg
            )
        }
    }

    fun release() {
        releaseVisualizer()
        sessions.values.forEach { it.release() }
        sessions.clear()
        globalAttached = false
        DspRepository.updateStatus {
            it.copy(
                serviceRunning = false,
                dspActive = false,
                globalAttached = false,
                activeSessions = 0,
                visualizerActive = false,
                statusMessage = "Motor detenido"
            )
        }
    }

    companion object {
        private const val TAG = "VibraLabDspEngine"
    }
}

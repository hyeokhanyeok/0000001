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
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.max

class SystemDspEngine(private val context: Context) {

    private class SessionEffects(
        val sessionId: Int,
        var dynamics: DynamicsProcessing? = null,
        var hasPostEq: Boolean = false,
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
        sessions[sessionId]?.let {
            applyToEffects(it, state, 0f, 0f, 0f)
            publishStatus()
            return
        }

        val bundle = SessionEffects(sessionId)

        // Try full Dual 32-band DynamicsProcessing (PreEQ=32 + MBC=4 + PostEQ=32 + Limiter)
        runCatching {
            val cfg = DynamicsProcessing.Config.Builder(
                DynamicsProcessing.VARIANT_FAVOR_FREQUENCY_RESOLUTION,
                2,
                true, 32,
                true, 4,
                true, 32,
                true
            )
                .setPreferredFrameDuration(10f)
                .build()
            bundle.dynamics = DynamicsProcessing(0, sessionId, cfg)
            bundle.hasPostEq = true
        }.onFailure {
            // Safe fallback for HALs that limit total bands: single 32-band PreEQ + MBC=4 + Limiter
            runCatching {
                val cfgFallback = DynamicsProcessing.Config.Builder(
                    DynamicsProcessing.VARIANT_FAVOR_FREQUENCY_RESOLUTION,
                    2,
                    true, 32,
                    true, 4,
                    false, 0,
                    true
                )
                    .setPreferredFrameDuration(10f)
                    .build()
                bundle.dynamics = DynamicsProcessing(0, sessionId, cfgFallback)
                bundle.hasPostEq = false
            }.onFailure { err ->
                Log.w(TAG, "DynamicsProcessing no disponible en sesión $sessionId: ${err.message}")
            }
        }

        runCatching { bundle.bassBoost = BassBoost(0, sessionId) }
        runCatching { bundle.virtualizer = Virtualizer(0, sessionId) }

        if (bundle.dynamics != null || bundle.bassBoost != null || bundle.virtualizer != null) {
            sessions[sessionId] = bundle
            if (sessionId == 0) globalAttached = true
            applyToEffects(bundle, state, 0f, 0f, 0f)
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

    fun applyState(
        state: DspState,
        tremorLfoFactor: Float = 0f,
        wooferPulseFactor: Float = 0f,
        orbitLfoFactor: Float = 0f
    ) {
        currentState = state
        if (sessions.isEmpty()) {
            attachSession(0, state)
        } else {
            sessions.values.forEach {
                applyToEffects(it, state, tremorLfoFactor, wooferPulseFactor, orbitLfoFactor)
            }
        }
        ensureVisualizer()
        publishStatus()
    }

    private fun applyToEffects(
        bundle: SessionEffects,
        state: DspState,
        tremorLfoFactor: Float,
        wooferPulseFactor: Float,
        orbitLfoFactor: Float
    ) {
        val active = !state.bypassed

        bundle.dynamics?.let { dp ->
            runCatching {
                dp.enabled = active

                // Convert masterVol (0..1.25, default 0.82) relative to 0.82 neutral into dB
                val masterDb = if (state.masterVol <= 0.001f) {
                    -24f
                } else {
                    (20.0 * ln((state.masterVol / 0.82f).toDouble()) / ln(10.0)).toFloat()
                }
                val compMakeup = if (state.masterComp.enabled) {
                    state.masterComp.makeupGainDb * (state.masterComp.mix / 100f)
                } else 0f
                val inputGain = (masterDb + compMakeup * 0.45f).coerceIn(-24f, 12f)
                dp.setInputGainAllChannelsTo(if (active) inputGain else 0f)

                val pre = state.computePreEq32Bands()
                val post = state.computePostEq32Bands(tremorLfoFactor, wooferPulseFactor)

                if (bundle.hasPostEq) {
                    val preEq = DynamicsProcessing.Eq(true, active && state.eq32Enabled, 32)
                    val postEq = DynamicsProcessing.Eq(true, active, 32)
                    for (i in 0 until 32) {
                        val bandEnabled = active && state.eq32Bands.getOrElse(i) { DEFAULT_EQ_32_BANDS[i] }.enabled
                        preEq.setBand(i, DynamicsProcessing.EqBand(bandEnabled, EQ32_ISO_FREQS[i], if (bandEnabled) pre[i] else 0f))
                        postEq.setBand(i, DynamicsProcessing.EqBand(active, EQ32_ISO_FREQS[i], if (active) post[i] else 0f))
                    }
                    dp.setPreEqAllChannelsTo(preEq)
                    dp.setPostEqAllChannelsTo(postEq)
                } else {
                    val combinedEq = DynamicsProcessing.Eq(true, active, 32)
                    for (i in 0 until 32) {
                        val g = (pre[i] + post[i]).coerceIn(-18f, 18f)
                        combinedEq.setBand(i, DynamicsProcessing.EqBand(active, EQ32_ISO_FREQS[i], if (active) g else 0f))
                    }
                    dp.setPreEqAllChannelsTo(combinedEq)
                }

                // 4-band MBC: band 0 integrates Bass subCompressorDb, band 2 integrates Vocal dynamics
                val masterWet = state.masterComp.mix.coerceIn(0f, 100f) / 100f
                val vocalCompThresh = state.vocalValue("compThresholdDb")
                val vocalCompRatio = state.vocalValue("compRatio")
                val vocalCompAttack = state.vocalValue("compAttackMs")
                val vocalCompRelease = state.vocalValue("compReleaseMs")
                val vocalCompActive = vocalCompRatio > 1.05f || vocalCompThresh < -0.5f
                val subCompActive = state.bass.subCompressorDb > 0.5f
                val mbcAnyActive = active && (state.masterComp.enabled || subCompActive || vocalCompActive)

                val mbc = DynamicsProcessing.Mbc(true, mbcAnyActive, 4)
                val cutoffs = floatArrayOf(state.bass.crossoverHz.coerceIn(60f, 220f), 420f, 3800f, 20000f)
                for (b in 0 until 4) {
                    val bandEnabled: Boolean
                    val thresh: Float
                    val ratio: Float
                    val atk: Float
                    val rel: Float
                    val knee: Float
                    val postGain: Float

                    when {
                        b == 0 && subCompActive && !state.masterComp.enabled -> {
                            bandEnabled = active
                            thresh = (-state.bass.subCompressorDb * 1.6f).coerceIn(-36f, -2f)
                            ratio = (2f + state.bass.subCompressorDb / 4f).coerceIn(1.5f, 8f)
                            atk = 8f
                            rel = 110f
                            knee = 8f
                            postGain = (state.bass.subCompressorDb * 0.2f).coerceIn(0f, 4f)
                        }
                        b == 2 && vocalCompActive && !state.masterComp.enabled -> {
                            bandEnabled = active
                            thresh = vocalCompThresh.coerceIn(-42f, 0f)
                            ratio = vocalCompRatio.coerceIn(1f, 12f)
                            atk = vocalCompAttack.coerceIn(1f, 80f)
                            rel = vocalCompRelease.coerceIn(30f, 500f)
                            knee = 6f
                            postGain = 0f
                        }
                        state.masterComp.enabled -> {
                            bandEnabled = active
                            thresh = state.masterComp.thresholdDb.coerceIn(-48f, 0f)
                            val baseRatio = state.masterComp.ratio.coerceIn(1f, 20f)
                            ratio = (1f + (baseRatio - 1f) * masterWet).coerceIn(1f, 20f)
                            if (b == 2 && state.bass.antiDucking && ratio > 4f) {
                                // Keep vocal mid dynamic and natural under heavy compression
                                atk = max(12f, state.masterComp.attackMs)
                            } else {
                                atk = state.masterComp.attackMs.coerceIn(0.5f, 200f)
                            }
                            rel = state.masterComp.releaseMs.coerceIn(10f, 1000f)
                            knee = state.masterComp.kneeDb.coerceIn(0f, 40f)
                            postGain = (compMakeup * 0.55f).coerceIn(-6f, 12f)
                        }
                        else -> {
                            bandEnabled = false
                            thresh = 0f
                            ratio = 1f
                            atk = 10f
                            rel = 100f
                            knee = 0f
                            postGain = 0f
                        }
                    }

                    mbc.setBand(
                        b,
                        DynamicsProcessing.MbcBand(
                            bandEnabled, cutoffs[b], atk, rel, ratio, thresh, knee,
                            -90f, 1f, 0f, postGain
                        )
                    )
                }
                dp.setMbcAllChannelsTo(mbc)

                // Always-on safety anti-clip limiter
                val limiter = DynamicsProcessing.Limiter(
                    true,
                    active,
                    0,
                    2f,
                    65f,
                    12f,
                    -0.8f,
                    0f
                )
                dp.setLimiterAllChannelsTo(limiter)
            }.onFailure {
                Log.w(TAG, "Error aplicando DynamicsProcessing en sesión ${bundle.sessionId}: ${it.message}")
            }
        }

        // Hardware BassBoost driven by woofer + bassBus + cabinet air pressure
        bundle.bassBoost?.let { bb ->
            runCatching {
                val bassEnergy = (
                    (if (state.woofer.active) max(0f, state.woofer.gainDb) * 40f else 0f) +
                        max(0f, state.bass.subLowDb) * 35f +
                        max(0f, state.bass.lowPunchDb) * 20f +
                        (if (state.cabinet.enabled) state.cabinet.airPressure * 300f else 0f) +
                        (if (state.tremor.enabled) state.tremor.depth * 250f * (0.6f + 0.4f * tremorLfoFactor) else 0f)
                    ).toInt().coerceIn(0, 1000)
                bb.enabled = active && bassEnergy > 10
                if (bb.strengthSupported) bb.setStrength(bassEnergy.toShort())
            }
        }

        // Hardware Virtualizer driven by Surround width, Haas delay, Reverb mix & Orbit LFO
        bundle.virtualizer?.let { vz ->
            runCatching {
                val widthExtra = max(0f, state.surround.width - 100f) * 6f
                val haasFactor = (state.surround.haasDelayMs / 35f) * 320f
                val revFactor = state.surround.reverbMix * 350f
                val orbitBoost = if (state.surround.orbitEnabled) (orbitLfoFactor * 140f) else 0f
                val strength = (widthExtra + haasFactor + revFactor + orbitBoost).toInt().coerceIn(0, 1000)
                vz.enabled = active && strength > 10
                if (vz.strengthSupported) vz.setStrength(strength.toShort())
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
            visualizer = Visualizer(0).apply {
                this.captureSize = captureSize
                setDataCaptureListener(
                    object : Visualizer.OnDataCaptureListener {
                        override fun onWaveFormDataCapture(v: Visualizer?, waveform: ByteArray?, samplingRate: Int) = Unit
                        override fun onFftDataCapture(v: Visualizer?, fft: ByteArray?, samplingRate: Int) {
                            if (fft == null || fft.size < 64) return
                            val bins = FloatArray(32)
                            val half = fft.size / 2
                            for (i in 0 until 32) {
                                val start = ((i.toFloat() / 32f) * (i.toFloat() / 32f) * (half - 2)).toInt().coerceIn(1, half - 2)
                                val end = (((i + 1).toFloat() / 32f) * ((i + 1).toFloat() / 32f) * (half - 1)).toInt().coerceIn(start + 1, half - 1)
                                var peak = 0f
                                for (k in start until end) {
                                    val mag = hypot(fft[2 * k].toFloat(), fft[2 * k + 1].toFloat())
                                    if (mag > peak) peak = mag
                                }
                                val db = if (peak > 0.5f) 20f * log10(peak / 128f) else -60f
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
        val dualEq = sessions.values.any { it.hasPostEq }
        val activeAny = sessions.isNotEmpty()
        val msg = when {
            currentState.bypassed -> "Bypass activo (audio original)"
            globalAttached && appSessions > 0 -> "Global + $appSessions app(s)${if (dualEq) " · Dual 32 EQ" else ""}"
            globalAttached -> "Sistema global (sesión 0)${if (dualEq) " · Dual 32 EQ" else ""}"
            appSessions > 0 -> "$appSessions app(s) activas"
            else -> "Esperando sesión de audio"
        }
        DspRepository.updateStatus {
            it.copy(
                serviceRunning = true,
                dspActive = !currentState.bypassed && activeAny,
                globalAttached = globalAttached,
                activeSessions = appSessions,
                dualEqActive = dualEq,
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
                dualEqActive = false,
                visualizerActive = false,
                statusMessage = "Motor detenido"
            )
        }
    }

    companion object {
        private const val TAG = "VibraLabDspEngine"
    }
}

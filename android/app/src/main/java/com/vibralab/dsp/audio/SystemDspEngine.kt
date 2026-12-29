package com.vibralab.dsp.audio

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.media.audiofx.AudioEffect
import android.media.audiofx.BassBoost
import android.media.audiofx.DynamicsProcessing
import android.media.audiofx.Equalizer
import android.media.audiofx.LoudnessEnhancer
import android.media.audiofx.Virtualizer
import android.media.audiofx.Visualizer
import android.util.Log
import androidx.core.content.ContextCompat
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.roundToInt

class SystemDspEngine(private val context: Context) {

    private class SessionEffects(
        val sessionId: Int,
        var dynamics: DynamicsProcessing? = null,
        var dpPreBands: Int = 0,
        var dpPostBands: Int = 0,
        var equalizer: Equalizer? = null,
        var bassBoost: BassBoost? = null,
        var virtualizer: Virtualizer? = null,
        var loudness: LoudnessEnhancer? = null,
        var lastPreEq: FloatArray? = null,
        var lastPreFreqs: FloatArray? = null,
        var lastPostEq: FloatArray? = null,
        var lastDpError: String? = null,
        var controlLostCount: Int = 0
    ) {
        fun release() {
            runCatching { dynamics?.release() }
            runCatching { equalizer?.release() }
            runCatching { bassBoost?.release() }
            runCatching { virtualizer?.release() }
            runCatching { loudness?.release() }
            dynamics = null
            equalizer = null
            bassBoost = null
            virtualizer = null
            loudness = null
            lastPreEq = null
            lastPreFreqs = null
            lastPostEq = null
        }
    }

    private val sessions = LinkedHashMap<Int, SessionEffects>()
    private var visualizer: Visualizer? = null
    private var visualizerSessionId: Int = -1
    private var globalAttached = false
    private var localPlayerSessionId: Int = -1
    private var forceHwEq: Boolean = false
    private var coexistMode: Boolean = false
    private var currentState: DspState = DspState.zeroBaseline()

    fun setForceHwEq(enabled: Boolean) {
        forceHwEq = enabled
        sessions.values.forEach {
            it.lastPreEq = null
            it.lastPreFreqs = null
            it.lastPostEq = null
            applyToEffects(it, currentState, 0f, 0f, 0f, 0f)
        }
        publishStatus()
    }

    fun setCoexistMode(enabled: Boolean) {
        if (coexistMode == enabled) return
        coexistMode = enabled
        reattachAll()
    }

    fun attachGlobalSession(state: DspState) {
        currentState = state
        attachSession(0, state, isLocalPlayer = false)
        ensureVisualizer()
        publishStatus()
    }

    fun attachLocalPlayerSession(sessionId: Int, state: DspState = currentState) {
        if (sessionId <= 0) return
        if (localPlayerSessionId > 0 && localPlayerSessionId != sessionId) {
            detachSession(localPlayerSessionId)
        }
        localPlayerSessionId = sessionId
        attachSession(sessionId, state, isLocalPlayer = true)
    }

    fun detachLocalPlayerSession() {
        if (localPlayerSessionId > 0) {
            detachSession(localPlayerSessionId)
            localPlayerSessionId = -1
            publishStatus()
        }
    }

    fun attachSession(sessionId: Int, state: DspState = currentState, isLocalPlayer: Boolean = false) {
        currentState = state
        sessions[sessionId]?.let {
            applyToEffects(it, state, 0f, 0f, 0f, 0f)
            publishStatus()
            return
        }

        // Cap dynamic app sessions so AudioFlinger HAL slots are never exhausted for other EQs/studio apps
        if (sessionId > 0 && !isLocalPlayer) {
            val dynamicIds = sessions.keys.filter { it > 0 && it != localPlayerSessionId }
            if (dynamicIds.size >= MAX_APP_SESSIONS) {
                val oldestId = dynamicIds.first()
                sessions.remove(oldestId)?.release()
            }
        }

        val bundle = SessionEffects(sessionId)
        // Safe non-destructive priorities so other EQs & studio apps can coexist cleanly
        val priority = when {
            isLocalPlayer -> 100
            coexistMode -> 0
            else -> 50
        }

        val controlListener = AudioEffect.OnControlStatusChangeListener { _, controlGranted ->
            if (!controlGranted) {
                bundle.controlLostCount++
            } else {
                bundle.controlLostCount = (bundle.controlLostCount - 1).coerceAtLeast(0)
            }
            publishStatus()
        }

        // 1) Try DynamicsProcessing with cascading HAL-safe band configurations:
        //    Dual 32+32 -> Single 32 -> Single 16
        val configs = listOf(
            Triple(32, 4, 32),
            Triple(32, 4, 0),
            Triple(16, 2, 0)
        )
        for ((preCount, mbcCount, postCount) in configs) {
            if (bundle.dynamics != null) break
            runCatching {
                val cfg = DynamicsProcessing.Config.Builder(
                    DynamicsProcessing.VARIANT_FAVOR_FREQUENCY_RESOLUTION,
                    2,
                    preCount > 0, preCount,
                    mbcCount > 0, mbcCount,
                    postCount > 0, postCount,
                    true
                )
                    .setPreferredFrameDuration(10f)
                    .build()
                val dp = DynamicsProcessing(priority, sessionId, cfg)
                dp.setControlStatusListener(controlListener)
                if (dp.hasControl()) dp.enabled = !state.bypassed
                bundle.dynamics = dp
                bundle.dpPreBands = preCount
                bundle.dpPostBands = postCount
                bundle.lastDpError = null
            }.onFailure { err ->
                bundle.lastDpError = err.message ?: err.javaClass.simpleName
                Log.w(TAG, "DynamicsProcessing (${preCount}/${postCount}) falló en sesión $sessionId: ${err.message}")
            }
        }

        // 2) Hardware Equalizer companion/fallback (works on almost all OEM ROMs!)
        runCatching {
            val eq = Equalizer(priority, sessionId)
            eq.setControlStatusListener(controlListener)
            if (eq.hasControl()) eq.enabled = !state.bypassed
            bundle.equalizer = eq
        }.onFailure {
            Log.w(TAG, "Equalizer no disponible en sesión $sessionId: ${it.message}")
        }

        // 3) Hardware BassBoost
        runCatching {
            bundle.bassBoost = BassBoost(priority, sessionId).apply {
                setControlStatusListener(controlListener)
            }
        }.onFailure {
            Log.w(TAG, "BassBoost no disponible en sesión $sessionId: ${it.message}")
        }

        // 4) Hardware Virtualizer (Surround)
        runCatching {
            bundle.virtualizer = Virtualizer(priority, sessionId).apply {
                setControlStatusListener(controlListener)
            }
        }.onFailure {
            Log.w(TAG, "Virtualizer no disponible en sesión $sessionId: ${it.message}")
        }

        // 5) Hardware LoudnessEnhancer (real audible output boost in millibels!)
        runCatching {
            bundle.loudness = LoudnessEnhancer(sessionId).apply {
                setControlStatusListener(controlListener)
            }
        }.onFailure {
            Log.w(TAG, "LoudnessEnhancer no disponible en sesión $sessionId: ${it.message}")
        }

        val hasAny = bundle.dynamics != null || bundle.equalizer != null ||
            bundle.bassBoost != null || bundle.virtualizer != null || bundle.loudness != null
        if (hasAny) {
            sessions[sessionId] = bundle
            if (sessionId == 0) globalAttached = true
            applyToEffects(bundle, state, 0f, 0f, 0f, 0f)
        } else {
            bundle.release()
        }
        publishStatus()
    }

    fun detachSession(sessionId: Int) {
        if (sessionId == 0) return
        sessions.remove(sessionId)?.release()
        if (sessionId == localPlayerSessionId) localPlayerSessionId = -1
        publishStatus()
    }

    fun reattachAll() {
        val ids = sessions.keys.toList()
        sessions.values.forEach { it.release() }
        sessions.clear()
        globalAttached = false
        attachSession(0, currentState, isLocalPlayer = false)
        ids.filter { it > 0 }.forEach { id ->
            attachSession(id, currentState, isLocalPlayer = (id == localPlayerSessionId))
        }
        ensureVisualizer()
        publishStatus()
    }

    fun applyState(
        state: DspState,
        tremorLfoFactor: Float = 0f,
        wooferPulseFactor: Float = 0f,
        orbitLfoFactor: Float = 0f,
        toneLfoFactor: Float = 0f
    ) {
        currentState = state
        if (sessions.isEmpty()) {
            attachSession(0, state, isLocalPlayer = false)
        } else {
            sessions.values.forEach {
                applyToEffects(it, state, tremorLfoFactor, wooferPulseFactor, orbitLfoFactor, toneLfoFactor)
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
        orbitLfoFactor: Float,
        toneLfoFactor: Float
    ) {
        val active = !state.bypassed
        val pre = state.computePreEq32Bands()
        val post = state.computePostEq32Bands(tremorLfoFactor, wooferPulseFactor, toneLfoFactor)
        val combined32 = FloatArray(32) { i -> (pre[i] + post[i]).coerceIn(-18f, 18f) }

        val masterDb = if (state.masterVol <= 0.001f) {
            -24f
        } else {
            (20.0 * ln((state.masterVol / 0.82f).toDouble()) / ln(10.0)).toFloat()
        }
        val compMakeup = if (state.masterComp.enabled) {
            state.masterComp.makeupGainDb * (state.masterComp.mix / 100f)
        } else 0f

        // 1) DynamicsProcessing (per-band safe updates + min 20 Hz cutoff + hasControl() guard!)
        bundle.dynamics?.let { dp ->
            runCatching {
                if (!dp.hasControl()) return@runCatching
                dp.enabled = active
                val inputGain = (masterDb + compMakeup * 0.4f).coerceIn(-24f, 12f)
                dp.setInputGainAllChannelsTo(if (active) inputGain else 0f)

                val preCount = bundle.dpPreBands
                val postCount = bundle.dpPostBands

                if (postCount == 32 && preCount == 32) {
                    val prevPre = bundle.lastPreEq
                    val prevFreqs = bundle.lastPreFreqs
                    val prevPost = bundle.lastPostEq
                    val appliedPre = FloatArray(32)
                    val appliedFreqs = FloatArray(32)
                    var lastCutoff = 19f
                    for (i in 0 until 32) {
                        val bandMeta = state.eq32Bands.getOrElse(i) { DEFAULT_EQ_32_BANDS[i] }
                        val maxAllowed = (20000f - (31 - i) * 1f).coerceAtLeast(20f)
                        val minAllowed = max(20f, lastCutoff + 1f)
                        val preCutoff = bandMeta.freqHz.coerceIn(minAllowed, maxAllowed)
                        lastCutoff = preCutoff
                        appliedFreqs[i] = preCutoff

                        val postCutoff = max(20f, EQ32_ISO_FREQS[i]).coerceAtMost(20000f)
                        val preEnabled = active && state.eq32Enabled && bandMeta.enabled
                        val preGain = if (preEnabled) pre[i].coerceIn(-15f, 15f) else 0f
                        appliedPre[i] = preGain

                        val preChanged = prevPre == null ||
                            prevFreqs == null ||
                            abs(prevPre[i] - preGain) > 0.08f ||
                            abs(prevFreqs[i] - preCutoff) > 0.5f
                        if (preChanged) {
                            dp.setPreEqBandAllChannelsTo(
                                i,
                                DynamicsProcessing.EqBand(preEnabled, preCutoff, preGain)
                            )
                        }
                        val postGain = if (active) post[i].coerceIn(-18f, 18f) else 0f
                        if (prevPost == null || abs(prevPost[i] - postGain) > 0.08f) {
                            dp.setPostEqBandAllChannelsTo(
                                i,
                                DynamicsProcessing.EqBand(active, postCutoff, postGain)
                            )
                        }
                    }
                    bundle.lastPreEq = appliedPre
                    bundle.lastPreFreqs = appliedFreqs
                    bundle.lastPostEq = post.copyOf()
                } else if (preCount > 0) {
                    for (i in 0 until preCount) {
                        val srcIdx = if (preCount == 32) i else (i * 2).coerceIn(0, 31)
                        val cutoff = max(20f, EQ32_ISO_FREQS[srcIdx]).coerceAtMost(20000f)
                        val g = if (active) combined32[srcIdx].coerceIn(-18f, 18f) else 0f
                        dp.setPreEqBandAllChannelsTo(
                            i,
                            DynamicsProcessing.EqBand(active, cutoff, g)
                        )
                    }
                }

                // Multi-band Compressor (4 or 2 bands)
                val mbcBands = runCatching {
                    val cfg = dp.config
                    if (cfg.isMbcInUse) cfg.mbcBandCount else 0
                }.getOrDefault(0)
                if (mbcBands > 0) {
                    val masterWet = state.masterComp.mix.coerceIn(0f, 100f) / 100f
                    val vocalCompThresh = state.vocalValue("compThresholdDb")
                    val vocalCompRatio = state.vocalValue("compRatio")
                    val vocalCompAttack = state.vocalValue("compAttackMs")
                    val vocalCompRelease = state.vocalValue("compReleaseMs")
                    val vocalCompActive = vocalCompRatio > 1.05f || vocalCompThresh < -0.5f
                    val subCompActive = state.bass.subCompressorDb > 0.5f
                    val cutoffs = if (mbcBands == 4) {
                        floatArrayOf(state.bass.crossoverHz.coerceIn(60f, 220f), 420f, 3800f, 20000f)
                    } else {
                        floatArrayOf(state.bass.crossoverHz.coerceIn(60f, 250f), 20000f)
                    }

                    for (b in 0 until mbcBands) {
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
                                atk = 8f; rel = 110f; knee = 8f
                                postGain = (state.bass.subCompressorDb * 0.2f).coerceIn(0f, 4f)
                            }
                            b == 2 && mbcBands == 4 && vocalCompActive && !state.masterComp.enabled -> {
                                bandEnabled = active
                                thresh = vocalCompThresh.coerceIn(-42f, 0f)
                                ratio = vocalCompRatio.coerceIn(1f, 12f)
                                atk = vocalCompAttack.coerceIn(1f, 80f)
                                rel = vocalCompRelease.coerceIn(30f, 500f)
                                knee = 6f; postGain = 0f
                            }
                            state.masterComp.enabled -> {
                                bandEnabled = active
                                thresh = state.masterComp.thresholdDb.coerceIn(-48f, 0f)
                                val baseRatio = state.masterComp.ratio.coerceIn(1f, 20f)
                                ratio = (1f + (baseRatio - 1f) * masterWet).coerceIn(1f, 20f)
                                atk = if (b == 2 && state.bass.antiDucking && ratio > 4f) {
                                    max(12f, state.masterComp.attackMs)
                                } else {
                                    state.masterComp.attackMs.coerceIn(0.5f, 200f)
                                }
                                rel = state.masterComp.releaseMs.coerceIn(10f, 1000f)
                                knee = state.masterComp.kneeDb.coerceIn(0f, 40f)
                                postGain = (compMakeup * 0.55f).coerceIn(-6f, 12f)
                            }
                            else -> {
                                bandEnabled = false
                                thresh = 0f; ratio = 1f; atk = 10f; rel = 100f; knee = 0f; postGain = 0f
                            }
                        }
                        dp.setMbcBandAllChannelsTo(
                            b,
                            DynamicsProcessing.MbcBand(
                                bandEnabled, cutoffs[b], atk, rel, ratio, thresh, knee,
                                -90f, 1f, 0f, postGain
                            )
                        )
                    }
                }

                // Always-on safety anti-clip limiter
                dp.setLimiterAllChannelsTo(
                    DynamicsProcessing.Limiter(true, active, 0, 2f, 65f, 12f, -0.8f, 0f)
                )
                bundle.lastDpError = null
            }.onFailure {
                bundle.lastDpError = it.message ?: it.javaClass.simpleName
                Log.w(TAG, "Error aplicando DP en sesión ${bundle.sessionId}: ${it.message}")
            }
        }

        // 2) Hardware Equalizer fallback (used automatically if DP is null OR as companion boost on basic OEM HALs)
        bundle.equalizer?.let { eq ->
            runCatching {
                if (!eq.hasControl()) return@runCatching
                val useHardwareEq = active && (bundle.dynamics == null || forceHwEq)
                eq.enabled = useHardwareEq
                if (useHardwareEq) {
                    val range = eq.bandLevelRange
                    val minMb = range[0].toInt()
                    val maxMb = range[1].toInt()
                    val numBands = eq.numberOfBands.toInt()
                    for (b in 0 until numBands) {
                        val centerHz = eq.getCenterFreq(b.toShort()) / 1000f
                        // Find closest ISO band in combined32
                        var bestIdx = 0
                        var bestDist = Float.MAX_VALUE
                        for (k in 0 until 32) {
                            val d = abs(ln((EQ32_ISO_FREQS[k] / centerHz.coerceAtLeast(16f)).toDouble())).toFloat()
                            if (d < bestDist) {
                                bestDist = d
                                bestIdx = k
                            }
                        }
                        val targetMb = (combined32[bestIdx] * 100f).roundToInt().coerceIn(minMb, maxMb)
                        eq.setBandLevel(b.toShort(), targetMb.toShort())
                    }
                }
            }
        }

        // 3) Hardware BassBoost driven by woofer + bassBus + cabinet air pressure + tremor LFO
        bundle.bassBoost?.let { bb ->
            runCatching {
                if (!bb.hasControl()) return@runCatching
                val bassEnergy = (
                    (if (state.woofer.active) max(0f, state.woofer.gainDb) * 62f else 0f) +
                        max(0f, state.bass.subLowDb) * 48f +
                        max(0f, state.bass.lowPunchDb) * 34f +
                        (if (state.bass.wooferDrive > 0.01f) state.bass.wooferDrive * 260f else 0f) +
                        (if (state.cabinet.enabled) state.cabinet.airPressure * 380f else 0f) +
                        (if (state.tremor.enabled) state.tremor.depth * 340f * (0.55f + 0.45f * tremorLfoFactor) else 0f)
                    ).toInt().coerceIn(0, 1000)
                bb.enabled = active && bassEnergy > 5
                if (bb.strengthSupported) bb.setStrength(bassEnergy.toShort())
            }
        }

        // 4) Hardware Virtualizer (Surround width, Haas delay, Reverb mix & Orbit LFO)
        bundle.virtualizer?.let { vz ->
            runCatching {
                if (!vz.hasControl()) return@runCatching
                val widthExtra = max(0f, state.surround.width - 100f) * 9f
                val haasFactor = (state.surround.haasDelayMs / 35f) * 480f
                val revFactor = state.surround.reverbMix * 460f
                val orbitBoost = if (state.surround.orbitEnabled) (orbitLfoFactor * 240f) else 0f
                val strength = (widthExtra + haasFactor + revFactor + orbitBoost).toInt().coerceIn(0, 1000)
                vz.enabled = active && strength > 5
                if (vz.strengthSupported) vz.setStrength(strength.toShort())
            }
        }

        // 5) LoudnessEnhancer (real hardware gain boost in millibels — makes Loud/Makeup unmistakably audible!)
        bundle.loudness?.let { le ->
            runCatching {
                if (!le.hasControl()) return@runCatching
                val wooferBoostDb = if (state.woofer.active) max(0f, state.woofer.gainDb) * 0.35f else 0f
                val boostDb = (max(0f, masterDb) + max(0f, compMakeup * 0.45f) + max(0f, state.bass.makeupBoostDb * 0.6f) + wooferBoostDb)
                    .coerceIn(0f, 12f)
                val targetMb = (boostDb * 100f).roundToInt()
                le.enabled = active && targetMb > 15
                le.setTargetGain(if (active) targetMb else 0)
            }
        }
    }

    fun ensureVisualizer() {
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED
        if (!granted) {
            releaseVisualizer()
            return
        }
        // Prefer local player session if active; else session 0
        val vzSession = if (localPlayerSessionId > 0) localPlayerSessionId else 0
        if (visualizer != null && visualizerSessionId == vzSession) return
        if (visualizer != null) releaseVisualizer()
        runCatching {
            val sizeRange = Visualizer.getCaptureSizeRange()
            val minSize = sizeRange.getOrElse(0) { 128 }
            val maxSize = sizeRange.getOrElse(1) { 512 }
            val captureSize = 512.coerceIn(minSize, maxSize)
            visualizer = Visualizer(vzSession).apply {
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
            visualizerSessionId = vzSession
        }.onFailure {
            Log.w(TAG, "Visualizer no disponible en sesión $vzSession: ${it.message}")
            releaseVisualizer()
        }
    }

    fun releaseVisualizer() {
        runCatching { visualizer?.enabled = false }
        runCatching { visualizer?.release() }
        visualizer = null
        visualizerSessionId = -1
    }

    private fun publishStatus() {
        val primary = sessions[localPlayerSessionId] ?: sessions[0] ?: sessions.values.firstOrNull()
        val appSessions = sessions.keys.count { it > 0 && it != localPlayerSessionId }
        val dumpGranted = context.checkCallingOrSelfPermission("android.permission.DUMP") == PackageManager.PERMISSION_GRANTED
        val dpLabelBase = when {
            primary?.dynamics != null && primary.dpPostBands == 32 -> "Dual 32 EQ + MBC + Limiter"
            primary?.dynamics != null -> "${primary.dpPreBands} EQ + MBC + Limiter"
            primary?.equalizer != null -> "HW Equalizer (${primary.equalizer?.numberOfBands} bandas)"
            else -> "No disponible"
        }
        val pcmActive = NativeAudioPlayer.isSoftwarePcmActive()
        val dpLabel = when {
            pcmActive -> "Motor PCM real + $dpLabelBase"
            else -> dpLabelBase
        }
        val yielded = !pcmActive && primary != null && (
            (runCatching { primary.dynamics?.hasControl() }.getOrNull() == false) ||
                (primary.dynamics == null && runCatching { primary.equalizer?.hasControl() }.getOrNull() == false)
            )
        val msg = when {
            currentState.bypassed -> "Bypass activo (audio original)"
            pcmActive -> "Motor PCM real activo · todos los efectos al 100%"
            yielded -> "Compartiendo sesión con otro EQ/estudio · $dpLabelBase"
            localPlayerSessionId > 0 -> "Reproductor local #$localPlayerSessionId · $dpLabelBase"
            globalAttached && appSessions > 0 -> "Global + $appSessions app(s) · $dpLabelBase"
            globalAttached -> "Sesión 0 (global) · $dpLabelBase"
            appSessions > 0 -> "$appSessions app(s) · $dpLabelBase"
            else -> "Sin sesión de audio activa"
        }
        DspRepository.updateStatus {
            it.copy(
                serviceRunning = true,
                dspActive = !currentState.bypassed && (pcmActive || primary != null),
                globalAttached = globalAttached,
                activeSessions = appSessions,
                localSessionId = localPlayerSessionId,
                dualEqActive = pcmActive || primary?.dpPostBands == 32,
                visualizerActive = pcmActive || visualizer != null,
                dynamicsActive = pcmActive || primary?.dynamics != null,
                equalizerActive = pcmActive || primary?.equalizer != null,
                bassBoostActive = pcmActive || primary?.bassBoost != null,
                virtualizerActive = pcmActive || primary?.virtualizer != null,
                loudnessActive = pcmActive || primary?.loudness != null,
                dumpPermissionGranted = dumpGranted,
                forceHwEq = forceHwEq,
                coexistMode = coexistMode,
                controlYielded = yielded,
                visualizerSessionId = visualizerSessionId,
                engineSummary = dpLabel,
                lastError = primary?.lastDpError,
                statusMessage = msg
            )
        }
    }

    fun release() {
        releaseVisualizer()
        sessions.values.forEach { it.release() }
        sessions.clear()
        globalAttached = false
        localPlayerSessionId = -1
        DspRepository.updateStatus {
            it.copy(
                serviceRunning = false,
                dspActive = false,
                globalAttached = false,
                activeSessions = 0,
                localSessionId = -1,
                dualEqActive = false,
                visualizerActive = false,
                statusMessage = "Motor detenido"
            )
        }
    }

    companion object {
        private const val TAG = "VibraLabDspEngine"
        private const val MAX_APP_SESSIONS = 12
    }
}

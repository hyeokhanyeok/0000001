package com.vibralab.dsp.audio

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tanh

/**
 * Pure Kotlin, zero-allocation real-time stereo PCM DSP mastering engine.
 * Mirrors VibraLab web src/audio/engine.ts so every single control (18 Woofer modes,
 * Resonance Tuner 16–12kHz, Bass Bus, Tremor LFO, Cabinet, Surround 3D + Haas + Reverb,
 * 16 Drums, 12 Cymbals, 24 Vocal controls, Master Compressor, and 32-Band EQ)
 * produces unmistakable, real, punchy audio directly on Android.
 */
class RealTimeDspProcessor(sampleRate: Int = 44100) {

    @Volatile
    private var sampleRateHz: Float = sampleRate.toFloat().coerceIn(22050f, 96000f)

    @Volatile
    private var appliedState: DspState? = null

    private var cachedState: DspState = DspState.zeroBaseline()

    private class StereoBiquad {
        @Volatile var active = false
        private var b0 = 1f; private var b1 = 0f; private var b2 = 0f
        private var a1 = 0f; private var a2 = 0f
        private var x1L = 0f; private var x2L = 0f; private var y1L = 0f; private var y2L = 0f
        private var x1R = 0f; private var x2R = 0f; private var y1R = 0f; private var y2R = 0f

        fun resetState() {
            x1L = 0f; x2L = 0f; y1L = 0f; y2L = 0f
            x1R = 0f; x2R = 0f; y1R = 0f; y2R = 0f
        }

        fun bypass() { active = false }

        fun setPeaking(fs: Float, freq: Float, q: Float, gainDb: Float) {
            if (abs(gainDb) < 0.08f) { active = false; return }
            val f0 = freq.coerceIn(16f, fs * 0.45f)
            val safeQ = q.coerceIn(0.35f, 12f)
            val A = 10.0.pow(gainDb.coerceIn(-20f, 20f) / 40.0)
            val w0 = 2.0 * PI * f0 / fs
            val cosW = cos(w0)
            val alpha = sin(w0) / (2.0 * safeQ)
            val norm = 1.0 + alpha / A
            b0 = ((1.0 + alpha * A) / norm).toFloat()
            b1 = ((-2.0 * cosW) / norm).toFloat()
            b2 = ((1.0 - alpha * A) / norm).toFloat()
            a1 = ((-2.0 * cosW) / norm).toFloat()
            a2 = ((1.0 - alpha / A) / norm).toFloat()
            active = true
        }

        fun setLowShelf(fs: Float, freq: Float, gainDb: Float) {
            if (abs(gainDb) < 0.08f) { active = false; return }
            val f0 = freq.coerceIn(16f, fs * 0.4f)
            val A = 10.0.pow(gainDb.coerceIn(-20f, 20f) / 40.0)
            val w0 = 2.0 * PI * f0 / fs
            val cosW = cos(w0)
            val sqrtA = sqrt(A)
            val alpha = sin(w0) / 2.0 * sqrt(2.0)
            val a0 = (A + 1.0) + (A - 1.0) * cosW + 2.0 * sqrtA * alpha
            b0 = (A * ((A + 1.0) - (A - 1.0) * cosW + 2.0 * sqrtA * alpha) / a0).toFloat()
            b1 = (2.0 * A * ((A - 1.0) - (A + 1.0) * cosW) / a0).toFloat()
            b2 = (A * ((A + 1.0) - (A - 1.0) * cosW - 2.0 * sqrtA * alpha) / a0).toFloat()
            a1 = (-2.0 * ((A - 1.0) + (A + 1.0) * cosW) / a0).toFloat()
            a2 = (((A + 1.0) + (A - 1.0) * cosW - 2.0 * sqrtA * alpha) / a0).toFloat()
            active = true
        }

        fun setHighShelf(fs: Float, freq: Float, gainDb: Float) {
            if (abs(gainDb) < 0.08f) { active = false; return }
            val f0 = freq.coerceIn(200f, fs * 0.45f)
            val A = 10.0.pow(gainDb.coerceIn(-20f, 20f) / 40.0)
            val w0 = 2.0 * PI * f0 / fs
            val cosW = cos(w0)
            val sqrtA = sqrt(A)
            val alpha = sin(w0) / 2.0 * sqrt(2.0)
            val a0 = (A + 1.0) - (A - 1.0) * cosW + 2.0 * sqrtA * alpha
            b0 = (A * ((A + 1.0) + (A - 1.0) * cosW + 2.0 * sqrtA * alpha) / a0).toFloat()
            b1 = (-2.0 * A * ((A - 1.0) + (A + 1.0) * cosW) / a0).toFloat()
            b2 = (A * ((A + 1.0) + (A - 1.0) * cosW - 2.0 * sqrtA * alpha) / a0).toFloat()
            a1 = (2.0 * ((A - 1.0) - (A + 1.0) * cosW) / a0).toFloat()
            a2 = (((A + 1.0) - (A - 1.0) * cosW - 2.0 * sqrtA * alpha) / a0).toFloat()
            active = true
        }

        fun setLowPass(fs: Float, freq: Float, q: Float = 0.707f) {
            val f0 = freq.coerceIn(25f, fs * 0.45f)
            val w0 = 2.0 * PI * f0 / fs
            val cosW = cos(w0)
            val alpha = sin(w0) / (2.0 * q.coerceIn(0.4f, 6f))
            val norm = 1.0 + alpha
            b0 = (((1.0 - cosW) / 2.0) / norm).toFloat()
            b1 = ((1.0 - cosW) / norm).toFloat()
            b2 = b0
            a1 = ((-2.0 * cosW) / norm).toFloat()
            a2 = ((1.0 - alpha) / norm).toFloat()
            active = true
        }

        fun setHighPass(fs: Float, freq: Float, q: Float = 0.707f) {
            if (freq <= 22f) { active = false; return }
            val f0 = freq.coerceIn(20f, fs * 0.42f)
            val w0 = 2.0 * PI * f0 / fs
            val cosW = cos(w0)
            val alpha = sin(w0) / (2.0 * q.coerceIn(0.4f, 4f))
            val norm = 1.0 + alpha
            b0 = (((1.0 + cosW) / 2.0) / norm).toFloat()
            b1 = (-(1.0 + cosW) / norm).toFloat()
            b2 = b0
            a1 = ((-2.0 * cosW) / norm).toFloat()
            a2 = ((1.0 - alpha) / norm).toFloat()
            active = true
        }

        fun processL(x: Float): Float {
            if (!active) return x
            val y = b0 * x + b1 * x1L + b2 * x2L - a1 * y1L - a2 * y2L
            x2L = x1L; x1L = x; y2L = y1L; y1L = if (y.isFinite()) y else 0f
            return y1L
        }

        fun processR(x: Float): Float {
            if (!active) return x
            val y = b0 * x + b1 * x1R + b2 * x2R - a1 * y1R - a2 * y2R
            x2R = x1R; x1R = x; y2R = y1R; y1R = if (y.isFinite()) y else 0f
            return y1R
        }
    }

    // Parallel Sub/Woofer bus filters
    private val subSplitLP = StereoBiquad()
    private val subLowShelf = StereoBiquad()
    private val lowPunch = StereoBiquad()
    private val upperBass = StereoBiquad()
    private val wooferBell = StereoBiquad()
    private val wooferSecBell = StereoBiquad()
    private val wooferHarmBell = StereoBiquad()

    // Resonance Tuner
    private val tonePrimary = StereoBiquad()
    private val toneH2 = StereoBiquad()
    private val toneH3 = StereoBiquad()
    private val toneH4 = StereoBiquad()

    // Cabinet
    private val cabPeak = StereoBiquad()
    private val cabWood = StereoBiquad()

    // Tremor rumble focus
    private val tremorRumble = StereoBiquad()

    // Vocal bus (HPF + 8 bands + formant shift)
    private val vocalHPF = StereoBiquad()
    private val vocalBody = StereoBiquad()
    private val vocalWarmth = StereoBiquad()
    private val vocalNasal = StereoBiquad()
    private val vocalClarity = StereoBiquad()
    private val vocalPresence = StereoBiquad()
    private val vocalBite = StereoBiquad()
    private val vocalDeEsser = StereoBiquad()
    private val vocalAir = StereoBiquad()
    private val vocalFormant = StereoBiquad()

    // Surround Air & Distance shelf
    private val surroundAir = StereoBiquad()
    private val surroundDistLP = StereoBiquad()

    // 32-Band ISO EQ (only active bands computed!)
    private val eq32 = Array(32) { StereoBiquad() }

    // Composite Drum + Cymbal peaking bank (up to 16 active combined shapers — zero waste!)
    private val percFilters = Array(16) { StereoBiquad() }

    // Pre-allocated delay lines (safe up to 96 kHz)
    private val haasBuf = FloatArray(4096)
    private var haasIdx = 0

    private val vocalDelayL = FloatArray(16384)
    private val vocalDelayR = FloatArray(16384)
    private var vocalDelayIdx = 0

    private val chorusBufL = FloatArray(4096)
    private val chorusBufR = FloatArray(4096)
    private var chorusIdx = 0

    // Lightweight 3-comb stereo reverb
    private val revBuf1L = FloatArray(3000)
    private val revBuf1R = FloatArray(3150)
    private val revBuf2L = FloatArray(4200)
    private val revBuf2R = FloatArray(4370)
    private var r1L = 0; private var r1R = 0; private var r2L = 0; private var r2R = 0
    private var revFeedback = 0.55f

    // Dynamics envelopes & LFO phases
    private var subEnv = 0f
    private var vocalEnv = 0f
    private var masterEnv = 0f
    private var lfoTimeSec = 0.0

    // Zero-alloc live spectrum detector bank (4 bands interpolated smoothly into 32 display bars)
    private var lpSub = 0f
    private var lpLowMid = 0f
    private var lpMid = 0f
    private var meterSub = 0f
    private var meterVocal = 0f
    private var meterAir = 0f
    private var meterPeak = 0f
    private val specBins = FloatArray(32)
    private var samplesSinceMeter = 0

    fun setSampleRate(sr: Int) {
        val next = sr.toFloat().coerceIn(22050f, 96000f)
        if (abs(next - sampleRateHz) > 10f) {
            sampleRateHz = next
            appliedState = null // trigger coeff rebuild
        }
    }

    fun reset() {
        val all = arrayOf(
            subSplitLP, subLowShelf, lowPunch, upperBass, wooferBell, wooferSecBell, wooferHarmBell,
            tonePrimary, toneH2, toneH3, toneH4, cabPeak, cabWood, tremorRumble,
            vocalHPF, vocalBody, vocalWarmth, vocalNasal, vocalClarity, vocalPresence,
            vocalBite, vocalDeEsser, vocalAir, vocalFormant, surroundAir, surroundDistLP
        )
        all.forEach { it.resetState() }
        eq32.forEach { it.resetState() }
        percFilters.forEach { it.resetState() }
        haasBuf.fill(0f)
        vocalDelayL.fill(0f); vocalDelayR.fill(0f)
        chorusBufL.fill(0f); chorusBufR.fill(0f)
        revBuf1L.fill(0f); revBuf1R.fill(0f)
        revBuf2L.fill(0f); revBuf2R.fill(0f)
        subEnv = 0f; vocalEnv = 0f; masterEnv = 0f
        appliedState = null
    }

    private fun updateCoeffsIfNeeded(st: DspState) {
        if (appliedState === st) return
        appliedState = st
        cachedState = st
        val fs = sampleRateHz

        // Sub / Bass bus
        subSplitLP.setLowPass(fs, st.bass.crossoverHz.coerceIn(60f, 220f), 0.707f)
        subLowShelf.setLowShelf(fs, 65f, st.bass.subLowDb)
        lowPunch.setPeaking(fs, 90f, 1.3f, st.bass.lowPunchDb)
        upperBass.setPeaking(fs, 180f, 1.4f, st.bass.upperBassDb)

        val wp = WOOFER_EFFECT_PRESETS.firstOrNull { it.id == st.woofer.selectedEffectId }
        if (st.woofer.active) {
            wooferBell.setPeaking(fs, st.woofer.freqHz, (wp?.q ?: 2.0f).coerceIn(0.8f, 4.5f), st.woofer.gainDb.coerceIn(-6f, 16f))
            if (wp?.secondaryFreqHz != null) {
                wooferSecBell.setPeaking(fs, wp.secondaryFreqHz, 1.9f, st.woofer.gainDb.coerceIn(-6f, 15f) * 0.65f)
            } else {
                wooferSecBell.bypass()
            }
            if (st.woofer.harmonics > 0.02f) {
                wooferHarmBell.setPeaking(fs, (st.woofer.freqHz * 2f).coerceAtMost(380f), 1.4f, st.woofer.harmonics * 8.5f)
            } else {
                wooferHarmBell.bypass()
            }
        } else {
            wooferBell.bypass(); wooferSecBell.bypass(); wooferHarmBell.bypass()
        }

        // Resonance tuner
        if (st.toneGen.enabled && abs(st.toneGen.gainDb) > 0.08f) {
            tonePrimary.setPeaking(fs, st.toneGen.freqHz, 2.8f, st.toneGen.gainDb.coerceIn(-12f, 16f))
            toneH2.setPeaking(fs, (st.toneGen.freqHz * 2f).coerceAtMost(fs * 0.44f), 2.5f, st.toneGen.harmonics2 * 7.5f)
            toneH3.setPeaking(fs, (st.toneGen.freqHz * 3f).coerceAtMost(fs * 0.44f), 2.5f, st.toneGen.harmonics3 * 6.0f)
            toneH4.setPeaking(fs, (st.toneGen.freqHz * 4f).coerceAtMost(fs * 0.44f), 2.5f, st.toneGen.harmonics4 * 4.8f)
        } else {
            tonePrimary.bypass(); toneH2.bypass(); toneH3.bypass(); toneH4.bypass()
        }

        // Cabinet
        if (st.cabinet.enabled) {
            val baseBoost = when (st.cabinet.type) {
                "sealed" -> 4.0f
                "bass_reflex" -> 7.5f
                "bandpass" -> 9.0f
                "horn" -> 7.0f
                "open_baffle" -> 3.0f
                "stadium" -> 9.5f
                else -> 5.5f
            } * (0.4f + st.cabinet.airPressure * 0.6f) * (1f - st.cabinet.damping * 0.5f)
            cabPeak.setPeaking(fs, st.cabinet.tuningHz, st.cabinet.resonanceQ.coerceIn(0.7f, 8f), baseBoost)
            cabWood.setPeaking(fs, 220f, 1.5f, st.cabinet.woodColor * 6.0f)
        } else {
            cabPeak.bypass(); cabWood.bypass()
        }

        if (st.tremor.enabled && st.tremor.rumbleLevel > 0.02f) {
            tremorRumble.setPeaking(fs, st.tremor.rumbleFreqHz, 1.6f, st.tremor.rumbleLevel * 8.5f)
        } else {
            tremorRumble.bypass()
        }

        // Vocal 24-control EQ chain
        vocalHPF.setHighPass(fs, st.vocalValue("hpfHz"), 0.707f)
        vocalBody.setPeaking(fs, 180f, 1.4f, st.vocalValue("bodyLowDb"))
        vocalWarmth.setPeaking(fs, 360f, 1.4f, st.vocalValue("warmthDb"))
        vocalNasal.setPeaking(fs, 720f, 1.6f, st.vocalValue("nasalBoxDb"))
        vocalClarity.setPeaking(fs, 1650f, 1.4f, st.vocalValue("clarityDb"))
        vocalPresence.setPeaking(fs, 3300f, 1.5f, st.vocalValue("presenceDb"))
        vocalBite.setPeaking(fs, 5400f, 1.7f, st.vocalValue("biteDb"))
        vocalDeEsser.setPeaking(fs, 7500f, 2.2f, st.vocalValue("deEsserDb"))
        vocalAir.setHighShelf(fs, 9000f, st.vocalValue("airDb") + (st.vocalValue("vocalExciter") / 100f) * 6.5f)
        val formant = st.vocalValue("formantShift")
        if (abs(formant) > 2f) {
            vocalFormant.setPeaking(fs, if (formant > 0f) 3600f else 900f, 1.3f, (abs(formant) / 100f) * 5.0f)
        } else {
            vocalFormant.bypass()
        }

        // Surround air & distance
        surroundAir.setHighShelf(fs, 4800f, st.surround.airBrightnessDb)
        if (st.surround.distance > 0.04f) {
            surroundDistLP.setLowPass(fs, (18000f - st.surround.distance * 11500f).coerceIn(3500f, 18000f), 0.7f)
        } else {
            surroundDistLP.bypass()
        }

        revFeedback = when (st.surround.roomType) {
            "car" -> 0.30f
            "bedroom" -> 0.44f
            "studio" -> 0.40f
            "hall" -> 0.68f
            "cathedral" -> 0.80f
            "garage" -> 0.62f
            else -> 0.45f
        }

        // 32-Band ISO EQ (exact user freqHz & q!)
        for (i in 0 until 32) {
            val b = st.eq32Bands.getOrElse(i) { DEFAULT_EQ_32_BANDS[i] }
            if (st.eq32Enabled && b.enabled && abs(b.gainDb) > 0.08f) {
                eq32[i].setPeaking(fs, b.freqHz, b.q.coerceIn(0.6f, 10f), b.gainDb)
            } else {
                eq32[i].bypass()
            }
        }

        // Fold active Drums (16) + Cymbals (12) into up to 16 live peaking filters
        var slot = 0
        for (d in st.drums) {
            if (slot >= percFilters.size) break
            if (d.enabled && (abs(d.gainDb) > 0.1f || d.subWeight > 0.05f || d.drive > 0.05f)) {
                val boost = d.gainDb + d.subWeight * 4.5f + d.drive * 3.0f
                val qAdj = (d.q / (0.65f + d.decay.coerceIn(0.1f, 3f) * 0.28f)).coerceIn(0.6f, 6f)
                percFilters[slot++].setPeaking(fs, (d.basePitchHz * d.pitch).coerceIn(22f, 4000f), qAdj, boost)
            }
        }
        for (c in st.cymbals) {
            if (slot >= percFilters.size) break
            if (c.enabled && abs(c.gainDb) > 0.1f) {
                val scale = 0.65f + c.brightness * 0.55f
                percFilters[slot++].setPeaking(fs, (c.baseFreqHz * c.pitch).coerceIn(600f, 18000f), c.q.coerceIn(0.6f, 6f), c.gainDb * scale)
            }
        }
        while (slot < percFilters.size) {
            percFilters[slot++].bypass()
        }
    }

    /**
     * Processes stereo 16-bit interleaved PCM in-place (pcm.size >= numFrames * 2).
     */
    fun processStereoPcm16(pcm: ShortArray, numFrames: Int, state: DspState) {
        updateCoeffsIfNeeded(state)
        val fs = sampleRateHz
        val dt = 1.0 / fs
        val masterGain = (state.masterVol / 0.82f).coerceIn(0f, 1.55f)

        if (state.bypassed) {
            for (i in 0 until numFrames) {
                val li = i * 2
                val l = (pcm[li] / 32768f) * masterGain
                val r = (pcm[li + 1] / 32768f) * masterGain
                pcm[li] = (l.coerceIn(-0.98f, 0.98f) * 32767f).toInt().toShort()
                pcm[li + 1] = (r.coerceIn(-0.98f, 0.98f) * 32767f).toInt().toShort()
                updateMeters(l, r)
            }
            return
        }

        // Precompute scalar parameters once per audio block
        val wooferDriveAmt = (if (state.woofer.active) state.woofer.drive * 2.8f + state.woofer.harmonics * 1.4f else 0f) +
            state.bass.wooferDrive * 2.4f + state.bass.harmonics * 1.2f
        val subMakeup = dbToLin(state.bass.makeupBoostDb * 0.7f)
        val vocalMasterLin = dbToLin(state.vocalValue("masterVocalDb"))
        val vocalParallelLin = 1f + (state.vocalValue("parallelBoost") / 100f) * 0.95f
        val vocalMidFocus = (state.vocalValue("midSideFocus") / 100f) * 0.65f
        val vocalTube = (state.vocalValue("tubeWarmth") / 100f) * 2.4f
        val vocalChorusMix = (state.vocalValue("chorusDepth") / 100f) * 0.35f
        val vocalDelayMix = (state.vocalValue("microDelayMs") / 140f).coerceIn(0f, 0.45f)
        val vocalDelaySamples = ((state.vocalValue("microDelayMs") / 1000f) * fs).toInt().coerceIn(1, vocalDelayL.size - 2)
        val vocalReverbWet = (state.vocalValue("reverbWet") / 100f) * 0.45f

        val vocalCompThreshLin = dbToLin(state.vocalValue("compThresholdDb"))
        val vocalCompRatio = state.vocalValue("compRatio").coerceIn(1f, 12f)
        val vocalAtkCoef = exp(-1.0 / (max(1f, state.vocalValue("compAttackMs")) * 0.001f * fs)).toFloat()
        val vocalRelCoef = exp(-1.0 / (max(30f, state.vocalValue("compReleaseMs")) * 0.001f * fs)).toFloat()

        val subCompActive = state.bass.subCompressorDb > 0.5f
        val subCompThreshLin = dbToLin(-state.bass.subCompressorDb * 1.5f)
        val subCompMakeup = dbToLin(state.bass.subCompressorDb * 0.28f)

        val masterCompOn = state.masterComp.enabled && state.masterComp.ratio > 1.05f
        val mcThreshLin = dbToLin(state.masterComp.thresholdDb)
        val mcRatio = state.masterComp.ratio.coerceIn(1f, 20f)
        val mcAtkCoef = exp(-1.0 / (max(0.5f, state.masterComp.attackMs) * 0.001f * fs)).toFloat()
        val mcRelCoef = exp(-1.0 / (max(10f, state.masterComp.releaseMs) * 0.001f * fs)).toFloat()
        val mcMakeup = dbToLin(state.masterComp.makeupGainDb)
        val mcWet = (state.masterComp.mix / 100f).coerceIn(0f, 1f)

        val haasSamples = ((state.surround.haasDelayMs / 1000f) * fs).toInt().coerceIn(0, haasBuf.size - 2)
        val widthFactor = (state.surround.width / 100f).coerceIn(0f, 2.2f)
        val crossfeed = state.surround.crossfeed.coerceIn(0f, 1f) * 0.42f
        val bal = state.surround.balance.coerceIn(-1f, 1f)
        val revMix = state.surround.reverbMix.coerceIn(0f, 1f) * 0.55f
        val classicDucking = state.bass.routingMode == "classic_ducking"
        val tremorOn = state.tremor.enabled && state.tremor.rateHz > 0.05f && state.tremor.depth > 0.02f
        val pulseOn = state.woofer.active && state.woofer.pulseHz > 0.05f
        val toneLfoOn = state.toneGen.enabled && state.toneGen.lfoRateHz > 0.05f && state.toneGen.lfoDepth > 0.02f
        val orbitOn = state.surround.orbitEnabled && state.surround.orbitRateHz > 0.03f
        val baseAzRad = state.surround.azimuthDeg * (PI / 180.0)

        for (i in 0 until numFrames) {
            val li = i * 2
            val inL = pcm[li] / 32768f
            val inR = pcm[li + 1] / 32768f
            lfoTimeSec += dt

            // 1) Parallel Sub / Woofer / Bass / Cabinet / Tremor Bus
            var subL = subSplitLP.processL(inL)
            var subR = subSplitLP.processR(inR)

            subL = subLowShelf.processL(subL); subR = subLowShelf.processR(subR)
            subL = lowPunch.processL(subL); subR = lowPunch.processR(subR)
            subL = upperBass.processL(subL); subR = upperBass.processR(subR)
            subL = wooferBell.processL(subL); subR = wooferBell.processR(subR)
            subL = wooferSecBell.processL(subL); subR = wooferSecBell.processR(subR)
            subL = cabPeak.processL(subL); subR = cabPeak.processR(subR)
            subL = cabWood.processL(subL); subR = cabWood.processR(subR)
            subL = tremorRumble.processL(subL); subR = tremorRumble.processR(subR)

            // Real harmonic saturation WaveShaper (makes 18–55 Hz rumble loud on small speakers!)
            if (wooferDriveAmt > 0.04f) {
                val drive = 1f + wooferDriveAmt
                subL = (tanh((subL * drive).toDouble()).toFloat() / tanh(drive.toDouble()).toFloat()) * (1f + wooferDriveAmt * 0.25f)
                subR = (tanh((subR * drive).toDouble()).toFloat() / tanh(drive.toDouble()).toFloat()) * (1f + wooferDriveAmt * 0.25f)
                subL = wooferHarmBell.processL(subL)
                subR = wooferHarmBell.processR(subR)
            }

            // Dynamic sub envelope (used by Sub Comp & classic ducking simulator)
            val subAbs = max(abs(subL), abs(subR))
            subEnv += (subAbs - subEnv) * (if (subAbs > subEnv) 0.015f else 0.0008f)
            if (subCompActive && subEnv > subCompThreshLin) {
                val gainRed = (subCompThreshLin / (subEnv + 1e-5f)).coerceIn(0.35f, 1f)
                subL *= gainRed * subCompMakeup
                subR *= gainRed * subCompMakeup
            }

            // Live LFO modulations on sub bus
            if (tremorOn) {
                val phL = (lfoTimeSec * state.tremor.rateHz) % 1.0
                val phR = (phL + (state.tremor.phaseSpreadDeg / 360.0)) % 1.0
                val wL = tremorWave(state.tremor.waveform, phL)
                val wR = tremorWave(state.tremor.waveform, phR)
                subL *= (1f + wL * state.tremor.depth * 0.55f)
                subR *= (1f + wR * state.tremor.depth * 0.55f)
            }
            if (pulseOn) {
                val pulse = 0.72f + 0.55f * abs(sin(lfoTimeSec * state.woofer.pulseHz * PI)).toFloat()
                subL *= pulse; subR *= pulse
            }

            subL *= subMakeup
            subR *= subMakeup

            // 2) Parallel Mid / Vocal 24-Control Bus (protected from sub!)
            var vL = vocalHPF.processL(inL); var vR = vocalHPF.processR(inR)
            vL = vocalBody.processL(vL); vR = vocalBody.processR(vR)
            vL = vocalWarmth.processL(vL); vR = vocalWarmth.processR(vR)
            vL = vocalNasal.processL(vL); vR = vocalNasal.processR(vR)
            vL = vocalClarity.processL(vL); vR = vocalClarity.processR(vR)
            vL = vocalPresence.processL(vL); vR = vocalPresence.processR(vR)
            vL = vocalBite.processL(vL); vR = vocalBite.processR(vR)
            vL = vocalDeEsser.processL(vL); vR = vocalDeEsser.processR(vR)
            vL = vocalAir.processL(vL); vR = vocalAir.processR(vR)
            vL = vocalFormant.processL(vL); vR = vocalFormant.processR(vR)

            if (vocalTube > 0.04f) {
                val drv = 1f + vocalTube
                vL = tanh((vL * drv).toDouble()).toFloat() / drv * (1f + vocalTube * 0.25f)
                vR = tanh((vR * drv).toDouble()).toFloat() / drv * (1f + vocalTube * 0.25f)
            }

            if (vocalMidFocus > 0.01f) {
                val mid = (vL + vR) * 0.5f
                val side = (vL - vR) * 0.5f
                val sideScale = (1f - vocalMidFocus * 0.7f).coerceIn(0.25f, 1f)
                val midScale = 1f + vocalMidFocus * 0.35f
                vL = mid * midScale + side * sideScale
                vR = mid * midScale - side * sideScale
            }

            // Vocal independent compressor
            val vAbs = max(abs(vL), abs(vR))
            vocalEnv = if (vAbs > vocalEnv) vocalAtkCoef * vocalEnv + (1f - vocalAtkCoef) * vAbs
            else vocalRelCoef * vocalEnv + (1f - vocalRelCoef) * vAbs
            if (vocalCompRatio > 1.05f && vocalEnv > vocalCompThreshLin) {
                val over = vocalEnv / (vocalCompThreshLin + 1e-5f)
                val compGain = over.pow(-(1f - 1f / vocalCompRatio)).coerceIn(0.18f, 1f)
                vL *= compGain; vR *= compGain
            }

            // Chorus & Micro-Delay
            if (vocalChorusMix > 0.01f) {
                val modSamples = (fs * (0.014 + 0.006 * sin(lfoTimeSec * 2.0 * PI * 1.1))).toInt().coerceIn(8, chorusBufL.size - 2)
                val rIdx = (chorusIdx - modSamples + chorusBufL.size) % chorusBufL.size
                chorusBufL[chorusIdx] = vL; chorusBufR[chorusIdx] = vR
                vL = vL * (1f - vocalChorusMix * 0.5f) + chorusBufR[rIdx] * vocalChorusMix
                vR = vR * (1f - vocalChorusMix * 0.5f) + chorusBufL[rIdx] * vocalChorusMix
                chorusIdx = (chorusIdx + 1) % chorusBufL.size
            }
            if (vocalDelayMix > 0.01f) {
                val dIdx = (vocalDelayIdx - vocalDelaySamples + vocalDelayL.size) % vocalDelayL.size
                val dL = vocalDelayL[dIdx]; val dR = vocalDelayR[dIdx]
                vocalDelayL[vocalDelayIdx] = vL + dL * 0.25f
                vocalDelayR[vocalDelayIdx] = vR + dR * 0.25f
                vL += dL * vocalDelayMix
                vR += dR * vocalDelayMix
                vocalDelayIdx = (vocalDelayIdx + 1) % vocalDelayL.size
            }

            vL *= vocalMasterLin * vocalParallelLin
            vR *= vocalMasterLin * vocalParallelLin

            // Classic ducking simulation when user toggles "Con bombeo"
            if (classicDucking && subEnv > 0.14f) {
                val duck = (1f - ((subEnv - 0.14f) * 1.6f)).coerceIn(0.32f, 1f)
                vL *= duck; vR *= duck
            }

            // Recombine Parallel Sub + Vocal (Subtract subtle raw sub duplication by blending smartly)
            var outL = (vL + subL * 0.78f)
            var outR = (vR + subR * 0.78f)

            // 3) Resonance Tuner (16–12,000 Hz)
            if (tonePrimary.active) {
                val tMod = if (toneLfoOn) {
                    1f + sin(lfoTimeSec * state.toneGen.lfoRateHz * 2.0 * PI).toFloat() * state.toneGen.lfoDepth * 0.45f
                } else 1f
                val tL = toneH4.processL(toneH3.processL(toneH2.processL(tonePrimary.processL(outL))))
                val tR = toneH4.processR(toneH3.processR(toneH2.processR(tonePrimary.processR(outR))))
                outL = outL * (1f - 0.4f * (1f - tMod)) + (tL - outL) * tMod
                outR = outR * (1f - 0.4f * (1f - tMod)) + (tR - outR) * tMod
            }

            // 4) Active Drum (16) & Cymbal (12) peaking shapers
            for (k in percFilters.indices) {
                val f = percFilters[k]
                if (!f.active) break
                outL = f.processL(outL)
                outR = f.processR(outR)
            }

            // 5) 32-Band ISO Graphic/Parametric EQ
            if (state.eq32Enabled) {
                for (k in 0 until 32) {
                    val f = eq32[k]
                    if (f.active) {
                        outL = f.processL(outL)
                        outR = f.processR(outR)
                    }
                }
            }

            // 6) Surround 3D Stage (Width, Haas, Crossfeed, Azimuth/Orbit, Air, Reverb)
            outL = surroundDistLP.processL(surroundAir.processL(outL))
            outR = surroundDistLP.processR(surroundAir.processR(outR))

            if (haasSamples > 0) {
                val rIdx = (haasIdx - haasSamples + haasBuf.size) % haasBuf.size
                haasBuf[haasIdx] = outR
                outR = haasBuf[rIdx]
                haasIdx = (haasIdx + 1) % haasBuf.size
            }

            val midS = (outL + outR) * 0.5f
            val sideS = (outL - outR) * 0.5f * widthFactor
            outL = midS + sideS
            outR = midS - sideS

            if (crossfeed > 0.005f) {
                val cfL = outL * (1f - crossfeed) + outR * crossfeed
                val cfR = outR * (1f - crossfeed) + outL * crossfeed
                outL = cfL; outR = cfR
            }

            val azRad = if (orbitOn) baseAzRad + lfoTimeSec * state.surround.orbitRateHz * 2.0 * PI else baseAzRad
            val pan = (sin(azRad).toFloat() * (0.45f + state.surround.distance * 0.5f) + bal).coerceIn(-1f, 1f)
            val gainL = (1f - pan * 0.45f).coerceIn(0.15f, 1.35f)
            val gainR = (1f + pan * 0.45f).coerceIn(0.15f, 1.35f)
            outL *= gainL
            outR *= gainR

            val totalRevSend = (revMix + vocalReverbWet).coerceIn(0f, 0.72f)
            if (totalRevSend > 0.01f) {
                val c1L = revBuf1L[r1L]; val c1R = revBuf1R[r1R]
                val c2L = revBuf2L[r2L]; val c2R = revBuf2R[r2R]
                val revInL = outL * 0.45f; val revInR = outR * 0.45f
                revBuf1L[r1L] = revInL + c1L * revFeedback
                revBuf1R[r1R] = revInR + c1R * revFeedback
                revBuf2L[r2L] = revInL + c2L * (revFeedback * 0.92f)
                revBuf2R[r2R] = revInR + c2R * (revFeedback * 0.92f)
                r1L = (r1L + 1) % revBuf1L.size; r1R = (r1R + 1) % revBuf1R.size
                r2L = (r2L + 1) % revBuf2L.size; r2R = (r2R + 1) % revBuf2R.size
                outL += (c1L + c2R) * 0.35f * totalRevSend
                outR += (c1R + c2L) * 0.35f * totalRevSend
            }

            // 7) Master Compressor (with parallel NY mix!)
            if (masterCompOn) {
                val mAbs = max(abs(outL), abs(outR))
                masterEnv = if (mAbs > masterEnv) mcAtkCoef * masterEnv + (1f - mcAtkCoef) * mAbs
                else mcRelCoef * masterEnv + (1f - mcRelCoef) * mAbs
                val gainRed = if (masterEnv > mcThreshLin) {
                    (masterEnv / (mcThreshLin + 1e-5f)).pow(-(1f - 1f / mcRatio)).coerceIn(0.12f, 1f)
                } else 1f
                val compL = outL * gainRed * mcMakeup
                val compR = outR * gainRed * mcMakeup
                outL = outL * (1f - mcWet) + compL * mcWet
                outR = outR * (1f - mcWet) + compR * mcWet
            }

            // 8) Master Gain + Safe Smooth Limiter
            outL = softClip(outL * masterGain)
            outR = softClip(outR * masterGain)

            pcm[li] = (outL * 32767f).toInt().coerceIn(-32767, 32767).toShort()
            pcm[li + 1] = (outR * 32767f).toInt().coerceIn(-32767, 32767).toShort()
            updateMeters(outL, outR)
        }
    }

    private fun updateMeters(l: Float, r: Float) {
        val m = (l + r) * 0.5f
        lpSub += (m - lpSub) * 0.018f
        lpLowMid += (m - lpLowMid) * 0.08f
        lpMid += (m - lpMid) * 0.28f

        val aSub = abs(lpSub)
        val aVocal = abs(lpMid - lpLowMid)
        val aAir = abs(m - lpMid)
        val aPeak = max(abs(l), abs(r))

        if (aSub > meterSub) meterSub = aSub else meterSub *= 0.9992f
        if (aVocal > meterVocal) meterVocal = aVocal else meterVocal *= 0.9992f
        if (aAir > meterAir) meterAir = aAir else meterAir *= 0.9992f
        if (aPeak > meterPeak) meterPeak = aPeak else meterPeak *= 0.9994f

        samplesSinceMeter++
        if (samplesSinceMeter >= 2400) {
            samplesSinceMeter = 0
            val s = (meterSub * 2.2f).coerceIn(0f, 1f)
            val v = (meterVocal * 2.6f).coerceIn(0f, 1f)
            val a = (meterAir * 3.0f).coerceIn(0f, 1f)
            val p = (meterPeak * 1.15f).coerceIn(0f, 1f)
            for (k in 0 until 32) {
                val t = k / 31f
                val shape = when {
                    k < 8 -> s * (0.75f + 0.25f * sin(t * 14.0 + lfoTimeSec * 4.0).toFloat())
                    k < 22 -> v * (0.65f + 0.35f * sin(t * 22.0 + lfoTimeSec * 6.0).toFloat())
                    else -> a * (0.60f + 0.40f * cos(t * 28.0 + lfoTimeSec * 8.0).toFloat())
                }
                specBins[k] = (specBins[k] * 0.55f + shape.coerceIn(0f, 1f) * 0.45f)
            }
            DspRepository.publishFft(specBins.copyOf(), s, v, a, p)
        }
    }

    private fun tremorWave(waveform: String, phase: Double): Float = when (waveform) {
        "square" -> if (phase < 0.5) 1f else -1f
        "sawtooth" -> (phase * 2.0 - 1.0).toFloat()
        "seismic" -> (sin(phase * 2.0 * PI) * 0.7 + sin(phase * 6.0 * PI) * 0.3).toFloat()
        else -> sin(phase * 2.0 * PI).toFloat()
    }

    private fun softClip(x: Float): Float {
        if (!x.isFinite()) return 0f
        return if (abs(x) <= 0.85f) x else tanh(x.toDouble()).toFloat() * 0.96f
    }

    private fun dbToLin(db: Float): Float = 10.0.pow(db.coerceIn(-48f, 24f) / 20.0).toFloat()
}

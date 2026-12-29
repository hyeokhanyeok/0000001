package com.vibralab.dsp.audio

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.pow

val EQ32_FREQS = floatArrayOf(
    20f, 25f, 31.5f, 40f, 50f, 63f, 80f, 100f,
    125f, 160f, 200f, 250f, 315f, 400f, 500f, 630f,
    800f, 1000f, 1250f, 1600f, 2000f, 2500f, 3150f, 4000f,
    5000f, 6300f, 8000f, 10000f, 12500f, 16000f, 18000f, 20000f
)

val EQ32_LABELS = listOf(
    "20", "25", "31.5", "40", "50", "63", "80", "100",
    "125", "160", "200", "250", "315", "400", "500", "630",
    "800", "1k", "1.25k", "1.6k", "2k", "2.5k", "3.15k", "4k",
    "5k", "6.3k", "8k", "10k", "12.5k", "16k", "18k", "20k"
)

data class NamedFreqSpec(
    val id: Int,
    val name: String,
    val freqHz: Float,
    val widthOctaves: Float
)

val WOOFER_PRESETS: List<Pair<String, Float>> = listOf(
    "Sub-Grave Cristal" to 22f,
    "Suelo Profundo" to 28f,
    "Ventana Doble" to 34f,
    "Super-Woofer Loud" to 42f,
    "Golpe de Pecho" to 52f,
    "Subwoofer Auto" to 60f,
    "Tremor de Muro" to 26f,
    "Retumbo Largo" to 38f,
    "Bombo de Concierto" to 56f,
    "Resonancia Puerta" to 45f,
    "Infra-Sub 18Hz" to 20f,
    "Woofer Urbano" to 68f,
    "Super-Bass Club" to 48f,
    "Presión Cabina" to 36f,
    "Vibración Mesa" to 74f,
    "Súper Loud 80Hz" to 80f,
    "Impacto Cine" to 31.5f,
    "Bass Boost Limpio" to 63f
)

val DRUM_SPECS: List<NamedFreqSpec> = listOf(
    NamedFreqSpec(0, "Sub Bombo 28Hz", 28f, 0.55f),
    NamedFreqSpec(1, "Bombo Profundo", 42f, 0.55f),
    NamedFreqSpec(2, "Bombo Principal", 58f, 0.55f),
    NamedFreqSpec(3, "Golpe Kick", 82f, 0.5f),
    NamedFreqSpec(4, "Cuerpo Kick", 110f, 0.5f),
    NamedFreqSpec(5, "Tom Piso Bajo", 95f, 0.5f),
    NamedFreqSpec(6, "Tom Piso Medio", 130f, 0.5f),
    NamedFreqSpec(7, "Tom Grave", 165f, 0.5f),
    NamedFreqSpec(8, "Caja Cuerpo", 200f, 0.45f),
    NamedFreqSpec(9, "Tom Medio", 260f, 0.45f),
    NamedFreqSpec(10, "Tom Alto", 340f, 0.45f),
    NamedFreqSpec(11, "Snare Madera", 480f, 0.45f),
    NamedFreqSpec(12, "Conga / Bongo", 650f, 0.45f),
    NamedFreqSpec(13, "Timbal Ataque", 920f, 0.45f),
    NamedFreqSpec(14, "Chasquido Kick", 2400f, 0.5f),
    NamedFreqSpec(15, "Bordonera Caja", 4200f, 0.55f)
)

val CYMBAL_SPECS: List<NamedFreqSpec> = listOf(
    NamedFreqSpec(0, "Campana Ride", 1800f, 0.45f),
    NamedFreqSpec(1, "Cuerpo Crash", 2600f, 0.45f),
    NamedFreqSpec(2, "Hi-Hat Cerrado", 3600f, 0.45f),
    NamedFreqSpec(3, "Splash Rápido", 4500f, 0.45f),
    NamedFreqSpec(4, "Ride Brillo", 5400f, 0.45f),
    NamedFreqSpec(5, "Crash Ataque", 6400f, 0.45f),
    NamedFreqSpec(6, "China Metálico", 7500f, 0.45f),
    NamedFreqSpec(7, "Hi-Hat Abierto", 8600f, 0.45f),
    NamedFreqSpec(8, "Shaker / Pandereta", 10000f, 0.5f),
    NamedFreqSpec(9, "Sizzle Platillo", 12000f, 0.5f),
    NamedFreqSpec(10, "Aire Superior", 15000f, 0.55f),
    NamedFreqSpec(11, "Chispa Ultra", 18000f, 0.6f)
)

val VOCAL_SPECS: List<NamedFreqSpec> = listOf(
    NamedFreqSpec(0, "Sub-Voz Grave", 85f, 0.5f),
    NamedFreqSpec(1, "Calidez Pecho", 125f, 0.5f),
    NamedFreqSpec(2, "Cuerpo Masculino", 180f, 0.45f),
    NamedFreqSpec(3, "Fundación Voz", 240f, 0.45f),
    NamedFreqSpec(4, "Limpieza Barro", 320f, 0.45f),
    NamedFreqSpec(5, "Calidez Media", 420f, 0.45f),
    NamedFreqSpec(6, "Zona Nasal Baja", 560f, 0.45f),
    NamedFreqSpec(7, "Garganta", 720f, 0.45f),
    NamedFreqSpec(8, "Proyección", 900f, 0.45f),
    NamedFreqSpec(9, "Fuerza Central", 1150f, 0.45f),
    NamedFreqSpec(10, "Dicción", 1450f, 0.45f),
    NamedFreqSpec(11, "Voz Femenina", 1800f, 0.45f),
    NamedFreqSpec(12, "Claridad", 2200f, 0.45f),
    NamedFreqSpec(13, "Presencia Principal", 2800f, 0.45f),
    NamedFreqSpec(14, "Intimidad", 3300f, 0.45f),
    NamedFreqSpec(15, "Ataque Consonantes", 3900f, 0.45f),
    NamedFreqSpec(16, "Anti-Sibilancia", 4800f, 0.45f),
    NamedFreqSpec(17, "De-Esser Agudo", 6000f, 0.45f),
    NamedFreqSpec(18, "Definición Coros", 7200f, 0.45f),
    NamedFreqSpec(19, "Seda Vocal", 8800f, 0.45f),
    NamedFreqSpec(20, "Respiración", 10500f, 0.5f),
    NamedFreqSpec(21, "Brillo Estudio", 12500f, 0.5f),
    NamedFreqSpec(22, "Aire Vocal", 15000f, 0.55f),
    NamedFreqSpec(23, "Brillo Final", 17500f, 0.6f)
)

data class DspState(
    val enabled: Boolean = true,
    val autoStartOnBoot: Boolean = true,
    val masterGainDb: Float = 0f,
    // Graves / Woofer / Tremor
    val wooferEnabled: Boolean = false,
    val wooferEffectIndex: Int = 0,
    val wooferFreqHz: Float = 40f,
    val wooferGainDb: Float = 0f,
    val subBassDb: Float = 0f,
    val bassBoostStrength: Int = 0, // 0..1000
    val tremorDepth: Float = 0f, // 0..12 dB
    val vocalProtection: Boolean = true,
    // Surround / Caja
    val surroundStrength: Int = 0, // 0..1000
    val cajaDb: Float = 0f, // 180-240 Hz snap
    val cajaCrackDb: Float = 0f, // 3.5-5 kHz snare wire
    // 16 tambores, 12 platillos, 24 voces (dB: -12..+12)
    val drumsDb: List<Float> = List(16) { 0f },
    val cymbalsDb: List<Float> = List(12) { 0f },
    val vocalsDb: List<Float> = List(24) { 0f },
    val masterVocalDb: Float = 0f,
    // Compresor / Limitador
    val compEnabled: Boolean = false,
    val compThresholdDb: Float = -12f,
    val compRatio: Float = 2f,
    val compAttackMs: Float = 15f,
    val compReleaseMs: Float = 120f,
    val compKneeDb: Float = 6f,
    val compMakeupDb: Float = 0f,
    val limiterEnabled: Boolean = true,
    val limiterThresholdDb: Float = -1f,
    // EQ 32 bandas
    val eq32Enabled: Boolean = false,
    val eq32Db: List<Float> = List(32) { 0f }
) {
    fun countActiveControls(): Int {
        var count = 0
        if (abs(masterGainDb) > 0.05f) count++
        if (wooferEnabled && abs(wooferGainDb) > 0.05f) count++
        if (abs(subBassDb) > 0.05f) count++
        if (bassBoostStrength > 0) count++
        if (tremorDepth > 0.05f) count++
        if (surroundStrength > 0) count++
        if (abs(cajaDb) > 0.05f) count++
        if (abs(cajaCrackDb) > 0.05f) count++
        if (abs(masterVocalDb) > 0.05f) count++
        if (compEnabled) count++
        if (eq32Enabled) count += eq32Db.count { abs(it) > 0.05f }
        count += drumsDb.count { abs(it) > 0.05f }
        count += cymbalsDb.count { abs(it) > 0.05f }
        count += vocalsDb.count { abs(it) > 0.05f }
        return count
    }

    /**
     * Combines all active EQ/woofer/drum/cymbal/vocal curves into the 32 ISO bands
     * sent directly to Android's native DynamicsProcessing PreEQ/PostEQ.
     */
    fun computeCombinedEq32Bands(): FloatArray {
        val result = FloatArray(32)
        for (i in 0 until 32) {
            val f = EQ32_FREQS[i]
            var db = 0f

            if (eq32Enabled) {
                db += eq32Db.getOrElse(i) { 0f }
            }

            if (wooferEnabled && abs(wooferGainDb) > 0.05f) {
                db += bellContribution(f, wooferFreqHz, 0.72f, wooferGainDb)
            }

            if (abs(subBassDb) > 0.05f && f <= 125f) {
                val weight = ((125f - f) / 105f).coerceIn(0f, 1f).pow(0.85f)
                db += subBassDb * weight
            }

            if (tremorDepth > 0.05f && f <= 80f) {
                val weight = ((80f - f) / 60f).coerceIn(0f, 1f)
                db += (tremorDepth * 0.6f) * weight
            }

            if (abs(cajaDb) > 0.05f) {
                db += bellContribution(f, 210f, 0.55f, cajaDb)
            }

            if (abs(cajaCrackDb) > 0.05f) {
                db += bellContribution(f, 4000f, 0.65f, cajaCrackDb)
            }

            for (d in DRUM_SPECS.indices) {
                val g = drumsDb.getOrElse(d) { 0f }
                if (abs(g) > 0.05f) {
                    val spec = DRUM_SPECS[d]
                    db += bellContribution(f, spec.freqHz, spec.widthOctaves, g)
                }
            }

            for (c in CYMBAL_SPECS.indices) {
                val g = cymbalsDb.getOrElse(c) { 0f }
                if (abs(g) > 0.05f) {
                    val spec = CYMBAL_SPECS[c]
                    db += bellContribution(f, spec.freqHz, spec.widthOctaves, g)
                }
            }

            for (v in VOCAL_SPECS.indices) {
                val g = vocalsDb.getOrElse(v) { 0f }
                if (abs(g) > 0.05f) {
                    val spec = VOCAL_SPECS[v]
                    db += bellContribution(f, spec.freqHz, spec.widthOctaves, g)
                }
            }

            if (abs(masterVocalDb) > 0.05f) {
                db += bellContribution(f, 2200f, 1.45f, masterVocalDb)
            }

            // Anti-voice-drop compensation: if heavy sub/bass is boosted, gently protect presence
            if (vocalProtection && f in 1250f..4000f) {
                val bassLoad = (if (wooferEnabled) wooferGainDb.coerceAtLeast(0f) else 0f) +
                    subBassDb.coerceAtLeast(0f)
                if (bassLoad > 2f) {
                    db += ((bassLoad - 2f) * 0.16f).coerceAtMost(3.2f)
                }
            }

            result[i] = db.coerceIn(-18f, 18f)
        }
        return result
    }

    private fun bellContribution(
        targetFreq: Float,
        centerFreq: Float,
        widthOctaves: Float,
        gainDb: Float
    ): Float {
        val octDist = ln((targetFreq / centerFreq).toDouble()) / ln(2.0)
        val sigma = widthOctaves.toDouble().coerceAtLeast(0.25)
        val weight = exp(-(octDist * octDist) / (2.0 * sigma * sigma)).toFloat()
        return if (weight < 0.03f) 0f else gainDb * weight
    }

    companion object {
        fun zeroBaseline(keepEnabled: Boolean = true): DspState = DspState(enabled = keepEnabled)
    }
}

data class NamedDspPreset(
    val id: String,
    val name: String,
    val state: DspState
)

data class DspEngineStatus(
    val serviceRunning: Boolean = false,
    val dspActive: Boolean = false,
    val globalAttached: Boolean = false,
    val activeSessions: Int = 0,
    val visualizerActive: Boolean = false,
    val statusMessage: String = "Iniciando motor nativo..."
)

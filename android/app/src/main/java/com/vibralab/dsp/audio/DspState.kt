package com.vibralab.dsp.audio

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.pow

// Exact 32 ISO bands matching VibraLab web src/audio/presets.ts
val EQ32_ISO_FREQS = floatArrayOf(
    16f, 20f, 25f, 31.5f, 40f, 50f, 63f, 80f,
    100f, 125f, 160f, 200f, 250f, 315f, 400f, 500f,
    630f, 800f, 1000f, 1250f, 1600f, 2000f, 2500f, 3150f,
    4000f, 5000f, 6300f, 8000f, 10000f, 12500f, 16000f, 20000f
)

fun formatEqLabel(hz: Float): String {
    return if (hz >= 1000f) {
        val k = hz / 1000f
        if (abs(k - k.toInt()) < 0.01f) "${k.toInt()}k"
        else String.format("%.2fk", k).trimEnd('0').trimEnd('.')
    } else {
        if (abs(hz - hz.toInt()) < 0.01f) "${hz.toInt()}" else "$hz"
    }
}

data class WooferEffectPreset(
    val id: String,
    val name: String,
    val category: String, // subwoofer | super_woofer | super_woofer_loud
    val freqHz: Float,
    val secondaryFreqHz: Float? = null,
    val harmonicRatio: Float,
    val drive: Float,
    val decaySec: Float,
    val q: Float,
    val pulseRateHz: Float,
    val lowpassHz: Float,
    val gainDb: Float,
    val waveform: String, // sine | triangle | sawtooth | square
    val surfaceTag: String,
    val description: String
)

data class SurfaceResonanceItem(
    val id: String,
    val surface: String,
    val freqRange: String,
    val primaryHz: Float,
    val harmonicHz: Float,
    val bestEffectId: String,
    val effectName: String,
    val physicalExplanation: String
)

data class CabinetTypeMeta(
    val id: String,
    val label: String,
    val desc: String,
    val defaultTune: Float,
    val q: Float
)

data class RoomTypeMeta(
    val id: String,
    val label: String,
    val decaySec: Float,
    val size: String
)

data class ToneGeneratorParams(
    val enabled: Boolean = false,
    val freqHz: Float = 36f,
    val waveform: String = "sine",
    val gainDb: Float = 0f,
    val harmonics2: Float = 0f,
    val harmonics3: Float = 0f,
    val harmonics4: Float = 0f,
    val lfoRateHz: Float = 0f,
    val lfoDepth: Float = 0f,
    val stereoDetuneHz: Float = 0f
)

data class BassBusParams(
    val subLowDb: Float = 0f,
    val lowPunchDb: Float = 0f,
    val upperBassDb: Float = 0f,
    val crossoverHz: Float = 115f,
    val harmonics: Float = 0f,
    val wooferDrive: Float = 0f,
    val subCompressorDb: Float = 0f,
    val makeupBoostDb: Float = 0f,
    val antiDucking: Boolean = true,
    val routingMode: String = "parallel_protected" // parallel_protected | crossover_clean | classic_ducking
)

data class TremorParams(
    val enabled: Boolean = false,
    val rateHz: Float = 0f,
    val depth: Float = 0f,
    val waveform: String = "sine", // sine | square | sawtooth | seismic
    val phaseSpreadDeg: Float = 0f,
    val rumbleLevel: Float = 0f,
    val rumbleFreqHz: Float = 34f
)

data class CabinetParams(
    val enabled: Boolean = false,
    val type: String = "bass_reflex",
    val tuningHz: Float = 38f,
    val resonanceQ: Float = 0.7f,
    val damping: Float = 0f,
    val woodColor: Float = 0f,
    val airPressure: Float = 0f
)

data class SurroundParams(
    val width: Float = 100f, // 0..200%
    val azimuthDeg: Float = 0f, // -180..180
    val elevationDeg: Float = 0f, // -45..90
    val distance: Float = 0f, // 0..1
    val orbitEnabled: Boolean = false,
    val orbitRateHz: Float = 0f, // 0..2
    val haasDelayMs: Float = 0f, // 0..35
    val roomType: String = "studio",
    val reverbMix: Float = 0f, // 0..1
    val crossfeed: Float = 0f, // 0..1
    val airBrightnessDb: Float = 0f, // -6..12
    val balance: Float = 0f // -1..1
)

data class WooferState(
    val selectedEffectId: String = "sub-infra-18",
    val active: Boolean = false,
    val freqHz: Float = 18f,
    val gainDb: Float = 0f,
    val harmonics: Float = 0f,
    val drive: Float = 0f,
    val pulseHz: Float = 0f
)

data class DrumParams(
    val id: String,
    val index: Int,
    val name: String,
    val shortName: String,
    val keyBind: String,
    val group: String, // bombo | taiko | tom | caja | percusion
    val enabled: Boolean = false,
    val basePitchHz: Float,
    val pitchEnvHz: Float,
    val pitch: Float = 1f,
    val gainDb: Float = 0f,
    val q: Float = 1.6f,
    val decay: Float = 0.5f,
    val attack: Float = 0.5f,
    val subWeight: Float = 0f,
    val drive: Float = 0f,
    val pan: Float = 0f,
    val volume: Float = 1.0f,
    val toneHz: Float = 1000f
)

data class CymbalParams(
    val id: String,
    val index: Int,
    val name: String,
    val shortName: String,
    val keyBind: String,
    val group: String, // hihat | crash | ride | efecto
    val enabled: Boolean = false,
    val baseFreqHz: Float,
    val pitch: Float = 1f,
    val gainDb: Float = 0f,
    val q: Float = 1.5f,
    val brightness: Float = 0.75f,
    val decay: Float = 0.5f,
    val attack: Float = 0.85f,
    val pan: Float = 0f,
    val volume: Float = 0.65f
)

data class VocalControlMeta(
    val id: String,
    val number: Int,
    val label: String,
    val group: String, // rango | tonos | dinamica | efectos
    val min: Float,
    val max: Float,
    val step: Float,
    val defaultValue: Float,
    val unit: String,
    val hint: String
)

data class MasterCompressorParams(
    val enabled: Boolean = false,
    val thresholdDb: Float = 0f,
    val ratio: Float = 1f,
    val kneeDb: Float = 0f,
    val attackMs: Float = 10f,
    val releaseMs: Float = 100f,
    val makeupGainDb: Float = 0f,
    val mix: Float = 100f // 0..100%
)

data class CompPresetMeta(
    val id: String,
    val label: String,
    val desc: String,
    val params: MasterCompressorParams
)

data class Eq32Band(
    val index: Int, // 1..32
    val freqHz: Float,
    val label: String,
    val gainDb: Float = 0f,
    val q: Float = 4.3f,
    val enabled: Boolean = true
)

data class Eq32PresetMeta(
    val id: String,
    val label: String,
    val gains: List<Float>
)

data class SequencerPatternPreset(
    val id: String,
    val name: String,
    val bpm: Int,
    val drumBoosts: Map<String, Float>,
    val cymbalBoosts: Map<String, Float>
)

// Exact 18 Woofer presets from web VibraLab
val WOOFER_EFFECT_PRESETS: List<WooferEffectPreset> = listOf(
    // SUBWOOFER (6)
    WooferEffectPreset("sub-infra-18", "Infrasónico 18 Hz", "subwoofer", 18f, null, 0.15f, 0.12f, 1.6f, 2.2f, 0f, 75f, 4f, "sine", "Ventanales / Aire", "Presión de aire pura que mueve cristales grandes y el diafragma."),
    WooferEffectPreset("sub-vidrio-24", "Resonancia Cristal 24 Hz", "subwoofer", 24f, null, 0.22f, 0.18f, 1.2f, 3.1f, 0.8f, 95f, 5f, "sine", "Vidrios y ventanas", "Onda estacionaria afinada al modo típico de ventanas corredizas."),
    WooferEffectPreset("sub-piso-32", "Piso de Madera 32 Hz", "subwoofer", 32f, null, 0.28f, 0.22f, 1.0f, 2.6f, 0f, 110f, 5f, "triangle", "Pisos y tarimas", "Hace vibrar suelos de madera, puertas huecas y estructuras ligeras."),
    WooferEffectPreset("sub-retumbe-40", "Retumbe Profundo 40 Hz", "subwoofer", 40f, null, 0.35f, 0.25f, 0.9f, 2.0f, 1.5f, 130f, 6f, "sine", "Paredes / Auto", "El clásico golpe grave que llena toda la habitación y retumba."),
    WooferEffectPreset("sub-sweep-28-52", "Onda Sísmica 28–52 Hz", "subwoofer", 36f, 52f, 0.32f, 0.28f, 2.2f, 2.4f, 0.4f, 140f, 5f, "sine", "Barrido estructural", "Desliza la frecuencia para encontrar qué vibra exactamente en tu cuarto."),
    WooferEffectPreset("sub-pulso-808", "Pulso Sub-808 45 Hz", "subwoofer", 45f, null, 0.42f, 0.3f, 0.75f, 1.8f, 2.0f, 160f, 6f, "triangle", "Pecho y muebles", "Caída rápida estilo 808 que golpea y sostiene el sub-grave largo."),
    // SUPER-WOOFER (6)
    WooferEffectPreset("super-doble-30-60", "Doble Capa 30 + 60 Hz", "super_woofer", 30f, 60f, 0.58f, 0.38f, 1.1f, 2.2f, 0f, 200f, 6f, "sine", "Sub + audible", "Combina sub-frecuencia real con su octava para sentirse y oírse fuerte."),
    WooferEffectPreset("super-excursion-36", "Súper-Excursión 36 Hz", "super_woofer", 36f, null, 0.55f, 0.45f, 0.95f, 2.8f, 1.2f, 220f, 7f, "triangle", "Alto desplazamiento", "Maximiza el empuje del cono con compresión cálida sin recortar voces."),
    WooferEffectPreset("super-saturacion-48", "Saturación Cálida 48 Hz", "super_woofer", 48f, null, 0.65f, 0.52f, 0.85f, 1.9f, 0f, 240f, 6f, "sawtooth", "Bocinas pequeñas", "Genera armónicos pares que simulan un subwoofer enorme en cualquier equipo."),
    WooferEffectPreset("super-camara-22-44", "Cámara Triple 22/44/66 Hz", "super_woofer", 22f, 44f, 0.62f, 0.42f, 1.5f, 2.5f, 0.6f, 210f, 6f, "sine", "Vidrios + madera", "Tres capas armónicas simultáneas para excitación total del cuarto."),
    WooferEffectPreset("super-impacto-55", "Impacto Sub-Grave 55 Hz", "super_woofer", 55f, null, 0.6f, 0.48f, 0.6f, 2.1f, 2.2f, 250f, 7f, "triangle", "Golpe físico", "Ataque denso en el rango del pecho con cola sub-grave controlada."),
    WooferEffectPreset("super-cuadrada-38", "Onda Cuadrada Filtrada 38 Hz", "super_woofer", 38f, null, 0.72f, 0.5f, 1.0f, 2.4f, 0f, 230f, 6f, "square", "Presión densa", "Contenido impar intenso recortado arriba para máxima energía en bajos."),
    // SUPER-WOOFER LOUD (6)
    WooferEffectPreset("loud-maximo-26-60", "Super-Woofer Loud Máximo", "super_woofer_loud", 34f, 68f, 0.88f, 0.74f, 1.2f, 2.3f, 1.4f, 320f, 8f, "sawtooth", "SPL Extremo", "Emisión de alto volumen con armónicos ricos audibles incluso en celular."),
    WooferEffectPreset("loud-presion-spl", "Presión SPL Doble 34 Hz", "super_woofer_loud", 34f, 51f, 0.84f, 0.68f, 1.1f, 2.9f, 0f, 290f, 8f, "triangle", "Maletero / Ventana", "Simula doble subwoofer de competencia con refuerzo paralelo anti-recorte."),
    WooferEffectPreset("loud-club-42", "Sub-Loud Club 42 Hz", "super_woofer_loud", 42f, 84f, 0.9f, 0.7f, 0.8f, 2.0f, 2.13f, 340f, 8f, "sawtooth", "Discoteca / Piso", "Bombo y sub-grave constante de discoteca a 128 BPM sin apagar la voz."),
    WooferEffectPreset("loud-estruendo-ventanas", "Estruendo Ventanas 20/40/80", "super_woofer_loud", 26f, 80f, 0.92f, 0.78f, 1.4f, 3.0f, 0.9f, 360f, 8f, "square", "Vibración total", "Suma sub-infrasónico físico con armónicos fuertes para máxima sensación."),
    WooferEffectPreset("loud-dynamic-boost", "Refuerzo Bass-Boost Loud", "super_woofer_loud", 48f, 96f, 0.85f, 0.65f, 0.75f, 2.2f, 1.6f, 350f, 7f, "triangle", "Música + Sub", "Impulsa el grave con saturación armónica limpia para sonar el doble de fuerte."),
    WooferEffectPreset("loud-distorsion-50", "Súper-Sub Distorsionado 50 Hz", "super_woofer_loud", 50f, 100f, 0.96f, 0.86f, 0.9f, 1.8f, 1.8f, 420f, 8f, "sawtooth", "Rugido grave", "Textura agresiva y rugiente de alto impacto ideal para drops y cine.")
)

val SURFACE_RESONANCE_GUIDE: List<SurfaceResonanceItem> = listOf(
    SurfaceResonanceItem("res-window-large", "Ventanales grandes y vitrinas", "16 – 26 Hz", 20f, 40f, "sub-infra-18", "Infrasónico 18 Hz", "Las hojas grandes de vidrio tienen rigidez baja y se flexionan con ondas largas de alta presión de aire."),
    SurfaceResonanceItem("res-window-sliding", "Ventanas corredizas y marcos metálicos", "24 – 38 Hz", 28f, 56f, "sub-vidrio-24", "Resonancia Cristal 24 Hz", "El vidrio golpea suavemente contra los rieles del marco cuando el sub-grave entra en fase con la vibración."),
    SurfaceResonanceItem("res-wood-floor", "Pisos de madera y entrepisos", "22 – 45 Hz", 32f, 64f, "sub-piso-32", "Piso de Madera 32 Hz", "Las vigas y tarimas actúan como una caja de resonancia acoplada al piso."),
    SurfaceResonanceItem("res-concrete-floor", "Pisos de concreto y losa", "30 – 55 Hz", 40f, 80f, "sub-retumbe-40", "Retumbe Profundo 40 Hz", "Se requiere mayor energía de impacto (SPL) para transmitir vibración perceptible a los pies."),
    SurfaceResonanceItem("res-doors", "Puertas huecas, clósets y drywall", "35 – 65 Hz", 48f, 96f, "super-saturacion-48", "Saturación Cálida 48 Hz", "Los paneles huecos amplifican el rango medio-sub y generan ese retumbe característico."),
    SurfaceResonanceItem("res-chest", "Pecho, diafragma y muebles", "55 – 90 Hz", 65f, 130f, "super-impacto-55", "Impacto Sub-Grave 55 Hz", "Aquí nace la patada física del bombo que se siente directo en el tórax."),
    SurfaceResonanceItem("res-car", "Cabina de auto y maletero", "28 – 48 Hz", 38f, 76f, "loud-presion-spl", "Presión SPL Doble 34 Hz", "La ganancia de cabina aumenta naturalmente los sub-graves debajo de 50 Hz.")
)

val CABINET_TYPES: List<CabinetTypeMeta> = listOf(
    CabinetTypeMeta("sealed", "Sellada", "Grave rápido y preciso sin pico exagerado", 46f, 0.9f),
    CabinetTypeMeta("bass_reflex", "Porteada (Bass Reflex)", "Refuerzo fuerte en la sintonía del puerto", 36f, 2.8f),
    CabinetTypeMeta("bandpass", "Bandpass", "Presión enfocada tipo maletero SPL", 42f, 3.6f),
    CabinetTypeMeta("horn", "Horn / Corneta", "Proyección larga de sonido de estadio", 52f, 2.1f),
    CabinetTypeMeta("open_baffle", "Abierta", "Natural y aireada, menor presión frontal", 60f, 1.1f),
    CabinetTypeMeta("stadium", "Estadio Dual", "Cámara enorme con eco sub-estructural", 32f, 3.2f)
)

val ROOM_TYPES: List<RoomTypeMeta> = listOf(
    RoomTypeMeta("car", "Cabina de Auto", 0.32f, "Pequeño"),
    RoomTypeMeta("bedroom", "Cuarto", 0.65f, "Compacto"),
    RoomTypeMeta("studio", "Estudio", 0.48f, "Controlado"),
    RoomTypeMeta("hall", "Sala de Concierto", 1.85f, "Amplio"),
    RoomTypeMeta("cathedral", "Catedral", 3.2f, "Enorme"),
    RoomTypeMeta("garage", "Estacionamiento", 1.4f, "Reflectante")
)

val DEFAULT_DRUMS: List<DrumParams> = listOf(
    DrumParams("drum-01", 1, "Bombo Sub 808", "Sub 808", "1", "bombo", false, 46f, 130f, 1f, 0f, 1.6f, 1.15f, 0.45f, 0f, 0f, 0f, 1.0f, 420f),
    DrumParams("drum-02", 2, "Bombo Club Punch", "Club Kick", "2", "bombo", false, 58f, 190f, 1f, 0f, 1.4f, 0.48f, 0.85f, 0f, 0f, 0f, 1.0f, 680f),
    DrumParams("drum-03", 3, "Bombo Estadio", "Estadio", "3", "bombo", false, 52f, 160f, 1f, 0f, 1.8f, 0.88f, 0.7f, 0f, 0f, 0f, 1.0f, 580f),
    DrumParams("drum-04", 4, "Bombo Infrasónico", "Infra Kick", "4", "bombo", false, 32f, 95f, 1f, 0f, 2.2f, 1.55f, 0.25f, 0f, 0f, 0f, 1.0f, 260f),
    DrumParams("drum-05", 5, "Taiko Grave", "Taiko G", "Q", "taiko", false, 64f, 90f, 1f, 0f, 1.5f, 0.95f, 0.75f, 0f, 0f, -0.18f, 1.0f, 900f),
    DrumParams("drum-06", 6, "Taiko Medio", "Taiko M", "W", "taiko", false, 96f, 115f, 1f, 0f, 1.4f, 0.65f, 0.8f, 0f, 0f, 0.18f, 1.0f, 1200f),
    DrumParams("drum-07", 7, "Tom de Piso 16\"", "Tom 16\"", "E", "tom", false, 78f, 85f, 1f, 0f, 1.8f, 0.72f, 0.55f, 0f, 0f, -0.35f, 1.0f, 1100f),
    DrumParams("drum-08", 8, "Tom Bajo 14\"", "Tom 14\"", "R", "tom", false, 102f, 100f, 1f, 0f, 1.8f, 0.56f, 0.58f, 0f, 0f, -0.12f, 1.0f, 1450f),
    DrumParams("drum-09", 9, "Tom Medio 12\"", "Tom 12\"", "A", "tom", false, 138f, 120f, 1f, 0f, 2.0f, 0.44f, 0.6f, 0f, 0f, 0.16f, 1.0f, 1850f),
    DrumParams("drum-10", 10, "Tom Alto 10\"", "Tom 10\"", "S", "tom", false, 182f, 140f, 1f, 0f, 2.0f, 0.36f, 0.65f, 0f, 0f, 0.38f, 1.0f, 2200f),
    DrumParams("drum-11", 11, "Redoblante Principal", "Tarola", "D", "caja", false, 190f, 110f, 1f, 0f, 1.6f, 0.26f, 0.92f, 0f, 0f, 0f, 1.0f, 4200f),
    DrumParams("drum-12", 12, "Tarola Rimshot Seca", "Rimshot", "F", "caja", false, 280f, 160f, 1f, 0f, 2.2f, 0.14f, 0.98f, 0f, 0f, 0.08f, 1.0f, 5200f),
    DrumParams("drum-13", 13, "Caja Acústica Profunda", "Caja Prof", "Z", "caja", false, 145f, 95f, 1f, 0f, 1.5f, 0.42f, 0.84f, 0f, 0f, -0.06f, 1.0f, 3200f),
    DrumParams("drum-14", 14, "Djembe Bajo", "Djembe", "X", "percusion", false, 112f, 125f, 1f, 0f, 1.9f, 0.5f, 0.72f, 0f, 0f, -0.28f, 1.0f, 1650f),
    DrumParams("drum-15", 15, "Conga Grave (Tumba)", "Conga", "C", "percusion", false, 162f, 105f, 1f, 0f, 1.9f, 0.38f, 0.62f, 0f, 0f, 0.28f, 1.0f, 2100f),
    DrumParams("drum-16", 16, "Surdo Brasileño", "Surdo", "V", "percusion", false, 70f, 68f, 1f, 0f, 1.7f, 1.05f, 0.5f, 0f, 0f, -0.08f, 1.0f, 860f)
)

val DEFAULT_CYMBALS: List<CymbalParams> = listOf(
    CymbalParams("cym-01", 1, "Hi-Hat Cerrado", "HH Cerr.", "5", "hihat", false, 7600f, 1f, 0f, 1.6f, 0.72f, 0.065f, 0.92f, -0.3f, 0.62f),
    CymbalParams("cym-02", 2, "Hi-Hat Semi-Abierto", "HH Semi", "6", "hihat", false, 6800f, 1f, 0f, 1.5f, 0.78f, 0.22f, 0.86f, -0.28f, 0.65f),
    CymbalParams("cym-03", 3, "Hi-Hat Abierto", "HH Abier.", "7", "hihat", false, 6400f, 1f, 0f, 1.3f, 0.84f, 0.58f, 0.8f, -0.26f, 0.68f),
    CymbalParams("cym-04", 4, "Pedal Hi-Hat (Chick)", "HH Pedal", "8", "hihat", false, 5900f, 1f, 0f, 2.0f, 0.65f, 0.08f, 0.95f, -0.3f, 0.55f),
    CymbalParams("cym-05", 5, "Crash 16\" Brillante", "Crash 16\"", "T", "crash", false, 4600f, 1f, 0f, 1.2f, 0.88f, 1.45f, 0.9f, -0.45f, 0.7f),
    CymbalParams("cym-06", 6, "Crash 18\" Explosivo", "Crash 18\"", "Y", "crash", false, 3900f, 1f, 0f, 1.2f, 0.82f, 1.95f, 0.92f, 0.45f, 0.72f),
    CymbalParams("cym-07", 7, "Crash Oscuro 20\"", "Crash 20\"", "U", "crash", false, 3100f, 1f, 0f, 1.3f, 0.62f, 2.35f, 0.75f, -0.32f, 0.68f),
    CymbalParams("cym-08", 8, "Ride 20\" Campana", "Ride Bell", "I", "ride", false, 3450f, 1f, 0f, 2.2f, 0.9f, 1.25f, 0.95f, 0.36f, 0.66f),
    CymbalParams("cym-09", 9, "Ride 22\" Arco", "Ride Bow", "G", "ride", false, 4200f, 1f, 0f, 1.6f, 0.74f, 1.65f, 0.72f, 0.38f, 0.64f),
    CymbalParams("cym-10", 10, "Splash 8\" Rápido", "Splash 8\"", "H", "efecto", false, 5600f, 1f, 0f, 1.8f, 0.92f, 0.52f, 0.96f, 0.14f, 0.62f),
    CymbalParams("cym-11", 11, "China 18\" Agresivo", "China 18\"", "J", "efecto", false, 3600f, 1f, 0f, 1.5f, 0.94f, 1.35f, 0.98f, -0.52f, 0.72f),
    CymbalParams("cym-12", 12, "Gong Cinematográfico", "Gong", "K", "efecto", false, 1180f, 1f, 0f, 1.4f, 0.55f, 3.1f, 0.5f, 0f, 0.78f)
)

val VOCAL_CONTROLS_META: List<VocalControlMeta> = listOf(
    // Grupo 1: Rango y Presencia Vocal (1-6)
    VocalControlMeta("hpfHz", 1, "Sub-Corte Anti-Lodo", "rango", 20f, 260f, 1f, 20f, "Hz", "Limpia graves de la voz para no pelear con el subwoofer."),
    VocalControlMeta("bodyLowDb", 2, "Cuerpo Grave Vocal", "rango", -12f, 12f, 0.5f, 0f, "dB", "120–250 Hz: peso en voces masculinas y narración."),
    VocalControlMeta("warmthDb", 3, "Calidez / Pecho", "rango", -12f, 12f, 0.5f, 0f, "dB", "250–500 Hz: tono lleno y cercano."),
    VocalControlMeta("nasalBoxDb", 4, "Control Nasal / Caja", "rango", -12f, 12f, 0.5f, 0f, "dB", "500–1000 Hz: reduce sonido encajonado."),
    VocalControlMeta("clarityDb", 5, "Claridad / Dicción", "rango", -12f, 12f, 0.5f, 0f, "dB", "1–2.5 kHz: mantiene la letra legible sobre el bajo."),
    VocalControlMeta("presenceDb", 6, "Presencia Frontal", "rango", -12f, 12f, 0.5f, 0f, "dB", "2.5–4.5 kHz: coloca la voz al frente de la mezcla."),
    // Grupo 2: Tonos, Brillo y Formantes (7-12)
    VocalControlMeta("biteDb", 7, "Mordida / Articulación", "tonos", -12f, 12f, 0.5f, 0f, "dB", "4.5–6.5 kHz: definición de consonantes."),
    VocalControlMeta("deEsserDb", 8, "Control Sibilancia (De-Ess)", "tonos", -15f, 6f, 0.5f, 0f, "dB", "6–9 kHz: suaviza \"S\" y \"T\" chillonas."),
    VocalControlMeta("airDb", 9, "Aire y Seda Aguda", "tonos", -12f, 12f, 0.5f, 0f, "dB", "9–16 kHz: brillo de estudio abierto."),
    VocalControlMeta("pitchSemi", 10, "Tono Vocal (Pitch)", "tonos", -12f, 12f, 1f, 0f, "st", "Cambia la altura tonal en semitonos."),
    VocalControlMeta("detuneCents", 11, "Afinación Fina (Detune)", "tonos", -50f, 50f, 1f, 0f, "ct", "Micro-ajuste fino del tono en cents."),
    VocalControlMeta("formantShift", 12, "Desplazamiento Formante", "tonos", -100f, 100f, 1f, 0f, "%", "Timbre vocal más grave/grande o ligero/agudo."),
    // Grupo 3: Dinámica y Separación Anti-Pumping (13-18)
    VocalControlMeta("parallelBoost", 13, "Realce Vocal Paralelo", "dinamica", 0f, 100f, 1f, 0f, "%", "Mezcla una vía vocal directa para que no baje con el sub."),
    VocalControlMeta("compThresholdDb", 14, "Umbral Compresor Vocal", "dinamica", -42f, 0f, 1f, 0f, "dB", "Controla solo el canal de voz (no el subwoofer)."),
    VocalControlMeta("compRatio", 15, "Ratio Compresión Vocal", "dinamica", 1f, 12f, 0.5f, 1f, ":1", "Estabiliza el volumen de la voz al frente."),
    VocalControlMeta("compAttackMs", 16, "Ataque Vocal", "dinamica", 1f, 80f, 1f, 1f, "ms", "Tiempo antes de nivelar sílabas fuertes."),
    VocalControlMeta("compReleaseMs", 17, "Liberación Vocal", "dinamica", 30f, 500f, 5f, 30f, "ms", "Suavidad de recuperación del compresor vocal."),
    VocalControlMeta("midSideFocus", 18, "Aislamiento Central (M/S)", "dinamica", 0f, 100f, 1f, 0f, "%", "Destaca la voz en el centro frente a instrumentos laterales."),
    // Grupo 4: Efectos, Espacio y Color Vocal (19-24)
    VocalControlMeta("tubeWarmth", 19, "Armónicos / Tubo", "efectos", 0f, 100f, 1f, 0f, "%", "Saturación analógica suave para dar presencia."),
    VocalControlMeta("vocalExciter", 20, "Exciter Agudo Vocal", "efectos", 0f, 100f, 1f, 0f, "%", "Añade armónicos altos claros sobre mezclas densas."),
    VocalControlMeta("chorusDepth", 21, "Doblaje / Chorus", "efectos", 0f, 100f, 1f, 0f, "%", "Engrosa la voz con doble pista estéreo sutil."),
    VocalControlMeta("microDelayMs", 22, "Micro-Delay Profundidad", "efectos", 0f, 140f, 1f, 0f, "ms", "Eco corto de presencia tipo cabina de radio."),
    VocalControlMeta("reverbWet", 23, "Reverb Vocal Sala", "efectos", 0f, 100f, 1f, 0f, "%", "Espacio acústico independiente para la voz."),
    VocalControlMeta("masterVocalDb", 24, "Nivel Maestro Vocal", "efectos", -12f, 12f, 0.5f, 0f, "dB", "Ganancia directa de la voz separada del subwoofer.")
)

val DEFAULT_VOCAL_MAP: Map<String, Float> = VOCAL_CONTROLS_META.associate { it.id to it.defaultValue }

val COMP_PRESETS: List<CompPresetMeta> = listOf(
    CompPresetMeta("master-smooth", "Mastering suave", "Cohesiona bajos, voz y platillos con naturalidad.", MasterCompressorParams(true, -14f, 2.5f, 18f, 25f, 180f, 2f, 100f)),
    CompPresetMeta("punch-club", "Pegada / Club", "Acentúa bombos y transientes manteniendo fuerza.", MasterCompressorParams(true, -18f, 4.5f, 8f, 12f, 95f, 4f, 100f)),
    CompPresetMeta("ny-parallel", "Paralelo (NY)", "Mezcla compresión fuerte al 45% para engordar sin aplastar.", MasterCompressorParams(true, -28f, 8f, 6f, 8f, 110f, 6f, 45f)),
    CompPresetMeta("loud-limiter", "Loud / Limitador", "Máximo volumen percibido protegiendo picos.", MasterCompressorParams(true, -10f, 14f, 2f, 2f, 60f, 5f, 100f))
)

val DEFAULT_EQ_32_BANDS: List<Eq32Band> = EQ32_ISO_FREQS.mapIndexed { idx, freq ->
    Eq32Band(index = idx + 1, freqHz = freq, label = formatEqLabel(freq), gainDb = 0f, q = 4.3f, enabled = true)
}

val EQ_32_PRESETS: List<Eq32PresetMeta> = listOf(
    Eq32PresetMeta("flat", "Plana (0 dB)", List(32) { 0f }),
    Eq32PresetMeta("glass-sub", "Sub-Vidrios +", listOf(7f, 9f, 8.5f, 7.5f, 6f, 4.5f, 3f, 1.5f, 0.5f, 0f, -0.5f, -0.5f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0.5f, 1f, 1f, 0.5f, 0f, 0f, 0f, 0f, 0f, 0.5f, 0.5f, 0f, 0f)),
    Eq32PresetMeta("super-bass-v", "Curva V Potente", listOf(5f, 6f, 6.5f, 6f, 5.5f, 4.5f, 3.5f, 2.5f, 1.5f, 0.5f, -0.5f, -1f, -1.5f, -1.5f, -1f, -0.5f, 0f, 0f, 0.5f, 1f, 1.5f, 2f, 2.5f, 3f, 3.5f, 4f, 4.5f, 5f, 5.5f, 5f, 4.5f, 3.5f)),
    Eq32PresetMeta("vocal-crystal", "Voz Cristalina", listOf(-1f, -1f, -0.5f, 0f, 0f, 0f, 0f, 0f, 0f, -0.5f, -1f, -1.5f, -2f, -2f, -1.5f, -1f, 0f, 0.5f, 1.5f, 2.5f, 3f, 3.5f, 4f, 4f, 3.5f, 2.5f, 1.5f, 0.5f, 1.5f, 2.5f, 2.5f, 1.5f)),
    Eq32PresetMeta("club-loud", "Club / Loud", listOf(4f, 5f, 6f, 7f, 7f, 6.5f, 5.5f, 4.5f, 3.5f, 2f, 1f, 0f, -0.5f, -1f, -0.5f, 0f, 0f, 0.5f, 1f, 1.5f, 2f, 2f, 2.5f, 3f, 3.5f, 4f, 4.5f, 5f, 4.5f, 4f, 3f, 2f)),
    Eq32PresetMeta("warm-smooth", "Cálido / Suave", listOf(1f, 1.5f, 2f, 2.5f, 3f, 3f, 2.5f, 2f, 1.5f, 1.5f, 1f, 1f, 0.5f, 0.5f, 0f, 0f, 0f, 0f, -0.5f, -0.5f, -1f, -1f, -1.5f, -1.5f, -2f, -2f, -2.5f, -2.5f, -3f, -3f, -3.5f, -4f))
)

// Exact 4 rhythm presets matching web src/audio/presets.ts SEQUENCER_PATTERNS
val SEQUENCER_PATTERNS: List<SequencerPatternPreset> = listOf(
    SequencerPatternPreset(
        id = "reggaeton-sub",
        name = "Reggaetón Sub",
        bpm = 96,
        drumBoosts = mapOf("drum-01" to 6.5f, "drum-04" to 5.5f, "drum-11" to 4.0f, "drum-13" to 3.0f),
        cymbalBoosts = mapOf("cym-01" to 3.5f, "cym-03" to 2.5f)
    ),
    SequencerPatternPreset(
        id = "club-boom",
        name = "Club Boom",
        bpm = 126,
        drumBoosts = mapOf("drum-02" to 6.5f, "drum-01" to 5.0f, "drum-12" to 4.0f, "drum-07" to 3.5f),
        cymbalBoosts = mapOf("cym-01" to 3.0f, "cym-03" to 3.5f, "cym-05" to 3.0f)
    ),
    SequencerPatternPreset(
        id = "trap-808",
        name = "Trap 808",
        bpm = 140,
        drumBoosts = mapOf("drum-01" to 7.0f, "drum-04" to 6.0f, "drum-11" to 3.5f, "drum-12" to 4.5f),
        cymbalBoosts = mapOf("cym-01" to 4.0f, "cym-02" to 3.0f, "cym-10" to 3.0f)
    ),
    SequencerPatternPreset(
        id = "estadio-taiko",
        name = "Estadio Taiko",
        bpm = 112,
        drumBoosts = mapOf("drum-03" to 6.5f, "drum-05" to 5.5f, "drum-06" to 4.5f, "drum-16" to 5.0f),
        cymbalBoosts = mapOf("cym-06" to 3.5f, "cym-08" to 3.0f, "cym-12" to 4.0f)
    )
)

data class DspState(
    val bypassed: Boolean = false,
    val autoStartOnBoot: Boolean = true,
    val masterVol: Float = 0.82f, // 0..1.25 matching web
    val woofer: WooferState = WooferState(),
    val toneGen: ToneGeneratorParams = ToneGeneratorParams(),
    val bass: BassBusParams = BassBusParams(),
    val tremor: TremorParams = TremorParams(),
    val cabinet: CabinetParams = CabinetParams(),
    val surround: SurroundParams = SurroundParams(),
    val vocal: Map<String, Float> = DEFAULT_VOCAL_MAP,
    val drums: List<DrumParams> = DEFAULT_DRUMS,
    val cymbals: List<CymbalParams> = DEFAULT_CYMBALS,
    val masterComp: MasterCompressorParams = MasterCompressorParams(),
    val eq32Enabled: Boolean = false,
    val eq32Bands: List<Eq32Band> = DEFAULT_EQ_32_BANDS
) {
    val enabled: Boolean get() = !bypassed

    fun vocalValue(id: String): Float =
        vocal[id] ?: VOCAL_CONTROLS_META.firstOrNull { it.id == id }?.defaultValue ?: 0f

    fun updateVocal(id: String, value: Float): DspState =
        copy(vocal = vocal.toMutableMap().apply { put(id, value) })

    fun countActiveModules(): Int {
        var count = 0
        if (woofer.active) count++
        if (toneGen.enabled) count++
        if (bass.subLowDb != 0f || bass.lowPunchDb != 0f || bass.upperBassDb != 0f ||
            bass.harmonics != 0f || bass.wooferDrive != 0f || bass.subCompressorDb != 0f ||
            bass.makeupBoostDb != 0f
        ) count++
        if (tremor.enabled) count++
        if (cabinet.enabled) count++
        if (surround.reverbMix > 0f || surround.haasDelayMs > 0f || surround.orbitEnabled ||
            surround.azimuthDeg != 0f || surround.elevationDeg != 0f || surround.distance > 0f ||
            surround.crossfeed > 0f || surround.airBrightnessDb != 0f || surround.balance != 0f ||
            abs(surround.width - 100f) > 0.5f
        ) count++
        if (drums.any { it.enabled && abs(it.gainDb) > 0.05f }) count++
        if (cymbals.any { it.enabled && abs(it.gainDb) > 0.05f }) count++
        if (VOCAL_CONTROLS_META.any { abs(vocalValue(it.id) - it.defaultValue) > 0.05f }) count++
        if (masterComp.enabled) count++
        if (eq32Enabled && eq32Bands.any { it.enabled && abs(it.gainDb) > 0.05f }) count++
        return count
    }

    /**
     * Computes exact PreEQ 32-band ISO array (from the Graphic EQ 32 module).
     */
    fun computePreEq32Bands(): FloatArray {
        val out = FloatArray(32)
        if (!eq32Enabled || bypassed) return out
        for (i in 0 until 32) {
            val band = eq32Bands.getOrElse(i) { DEFAULT_EQ_32_BANDS[i] }
            out[i] = if (band.enabled) band.gainDb.coerceIn(-15f, 15f) else 0f
        }
        return out
    }

    /**
     * Computes PostEQ 32-band ISO array combining Woofer (18 presets), Tone Harmonics,
     * Bass Bus, Tremor LFO, Cabinet (6 types), Surround tonal cues, 16 Drums, 12 Cymbals,
     * and all 24 Vocal parameters.
     */
    fun computePostEq32Bands(
        tremorLfoFactor: Float = 0f,
        wooferPulseFactor: Float = 0f,
        toneLfoFactor: Float = 0f
    ): FloatArray {
        val out = FloatArray(32)
        if (bypassed) return out
        val preset = WOOFER_EFFECT_PRESETS.firstOrNull { it.id == woofer.selectedEffectId }

        for (i in 0 until 32) {
            val f = EQ32_ISO_FREQS[i]
            var db = 0f

            // 1) Woofer module (with secondary harmonic + drive + pulse LFO)
            if (woofer.active && abs(woofer.gainDb) > 0.05f) {
                val qOct = (1.1f / (preset?.q ?: 2.0f).coerceIn(0.8f, 4f)).coerceIn(0.32f, 0.9f)
                val pulseMod = if (woofer.pulseHz > 0.05f) 1f + (wooferPulseFactor * 0.25f) else 1f
                db += bell(f, woofer.freqHz, qOct, woofer.gainDb * pulseMod)
                preset?.secondaryFreqHz?.let { sec ->
                    db += bell(f, sec, qOct * 1.05f, woofer.gainDb * 0.55f * pulseMod)
                }
                if (woofer.harmonics > 0.01f) {
                    db += bell(f, (woofer.freqHz * 2f).coerceAtMost(400f), 0.7f, woofer.harmonics * 4.5f)
                    db += bell(f, (woofer.freqHz * 3f).coerceAtMost(600f), 0.65f, woofer.harmonics * 2.5f)
                }
                if (woofer.drive > 0.01f && f in 50f..320f) {
                    db += woofer.drive * 2.6f * bellWeight(f, 130f, 1.1f)
                }
            }

            // 2) Tone harmonic shimmer layer (eq shaping around chosen sub frequency)
            if (toneGen.enabled && abs(toneGen.gainDb) > 0.05f) {
                val toneLfoMod = if (toneGen.lfoRateHz > 0.05f && toneGen.lfoDepth > 0.01f) {
                    1f + (toneLfoFactor * 0.35f * toneGen.lfoDepth)
                } else 1f
                db += bell(f, toneGen.freqHz, 0.45f, toneGen.gainDb.coerceIn(-6f, 12f) * 0.78f * toneLfoMod)
                if (toneGen.harmonics2 > 0.01f) db += bell(f, (toneGen.freqHz * 2f).coerceAtMost(19500f), 0.4f, toneGen.harmonics2 * 3.2f)
                if (toneGen.harmonics3 > 0.01f) db += bell(f, (toneGen.freqHz * 3f).coerceAtMost(19500f), 0.4f, toneGen.harmonics3 * 2.4f)
                if (toneGen.harmonics4 > 0.01f) db += bell(f, (toneGen.freqHz * 4f).coerceAtMost(19500f), 0.4f, toneGen.harmonics4 * 1.9f)
            }

            // 3) Bass Bus (Sub Low, Low Punch, Upper Bass, Crossover, Harmonics, Drive, Makeup)
            if (f <= bass.crossoverHz * 1.25f) {
                if (abs(bass.subLowDb) > 0.05f && f <= 80f) {
                    db += bass.subLowDb * ((80f - f) / 64f).coerceIn(0f, 1f).pow(0.75f)
                }
                if (abs(bass.lowPunchDb) > 0.05f) {
                    db += bell(f, 85f, 0.65f, bass.lowPunchDb)
                }
                if (abs(bass.upperBassDb) > 0.05f) {
                    db += bell(f, 180f, 0.65f, bass.upperBassDb)
                }
                if (abs(bass.makeupBoostDb) > 0.05f && f <= bass.crossoverHz) {
                    db += bass.makeupBoostDb * 0.75f
                }
            }
            if (bass.harmonics > 0.01f) {
                db += bell(f, (bass.crossoverHz * 1.6f).coerceIn(100f, 360f), 0.85f, bass.harmonics * 4.0f)
            }
            if (bass.wooferDrive > 0.01f) {
                db += bell(f, 140f, 0.9f, bass.wooferDrive * 2.4f)
            }

            // 4) Tremor (with real-time LFO + rumble)
            if (tremor.enabled) {
                val baseTremor = (tremor.depth * 6.5f) * (0.55f + 0.45f * tremorLfoFactor)
                if (f <= 90f) {
                    db += baseTremor * ((90f - f) / 74f).coerceIn(0f, 1f)
                }
                if (tremor.rumbleLevel > 0.01f) {
                    db += bell(f, tremor.rumbleFreqHz, 0.75f, tremor.rumbleLevel * 4.5f)
                }
            }

            // 5) Acoustic Cabinet (6 enclosure models + tuning + resonance Q + wood color + air pressure)
            if (cabinet.enabled) {
                val cabOct = (1.35f / cabinet.resonanceQ.coerceIn(0.7f, 12f)).coerceIn(0.22f, 0.95f)
                val cabBoost = when (cabinet.type) {
                    "sealed" -> 2.8f
                    "bass_reflex" -> 5.4f
                    "bandpass" -> 6.5f
                    "horn" -> 5.0f
                    "open_baffle" -> 2.2f
                    "stadium" -> 6.8f
                    else -> 4.0f
                } * (0.35f + cabinet.airPressure * 0.65f) * (1f - cabinet.damping * 0.45f)
                db += bell(f, cabinet.tuningHz, cabOct, cabBoost)
                if (cabinet.woodColor > 0.01f) {
                    db += bell(f, 220f, 0.65f, cabinet.woodColor * 3.2f)
                }
            }

            // 6) Surround tonal controls (air brightness + distance dampening + room flavor)
            if (abs(surround.airBrightnessDb) > 0.05f && f >= 3150f) {
                db += surround.airBrightnessDb * ((ln(f / 3150.0) / ln(20000.0 / 3150.0)).toFloat().coerceIn(0f, 1f))
            }
            if (surround.distance > 0.05f && f >= 5000f) {
                db -= surround.distance * 3.8f * ((ln(f / 5000.0) / ln(20000.0 / 5000.0)).toFloat().coerceIn(0f, 1f))
            }
            if (surround.reverbMix > 0.04f) {
                when (surround.roomType) {
                    "car" -> db += bell(f, 52f, 0.8f, surround.reverbMix * 3.2f)
                    "bedroom" -> db += bell(f, 160f, 0.7f, surround.reverbMix * 1.4f)
                    "hall" -> db += bell(f, 340f, 0.9f, surround.reverbMix * 1.6f)
                    "cathedral" -> db += bell(f, 260f, 1.0f, surround.reverbMix * 2.2f) + bell(f, 8000f, 0.8f, surround.reverbMix * 1.8f)
                    "garage" -> db += bell(f, 680f, 0.75f, surround.reverbMix * 2.4f)
                }
            }

            // 7) 16 Drums (pitch-scaled frequency, gainDb, Q, decay, subWeight, attack, drive)
            for (d in drums) {
                if (!d.enabled) continue
                val hasEffect = abs(d.gainDb) > 0.05f || d.subWeight > 0.02f || d.drive > 0.02f
                if (!hasEffect) continue
                val center = (d.basePitchHz * d.pitch).coerceIn(20f, 4000f)
                val decayWidth = (d.decay.coerceIn(0.1f, 3.0f) * 0.14f)
                val oct = ((1.25f / d.q.coerceIn(0.5f, 8f)) + decayWidth).coerceIn(0.22f, 1.1f)
                if (abs(d.gainDb) > 0.05f) db += bell(f, center, oct, d.gainDb)
                if (d.subWeight > 0.02f && f <= 95f) db += d.subWeight * 3.8f * bellWeight(f, 48f, 0.85f)
                if (d.attack > 0.55f && abs(d.gainDb) > 0.1f) {
                    db += bell(f, d.toneHz.coerceIn(250f, 8000f), 0.55f, d.gainDb * 0.22f * d.attack)
                }
                if (d.drive > 0.05f) {
                    db += bell(f, (center * 2f).coerceIn(80f, 3200f), 0.65f, d.drive * 2.2f)
                }
            }

            // 8) 12 Cymbals (pitch-scaled frequency, gainDb, Q, brightness, decay, attack)
            for (c in cymbals) {
                if (!c.enabled || abs(c.gainDb) < 0.05f) continue
                val center = (c.baseFreqHz * c.pitch).coerceIn(500f, 19000f)
                val oct = ((1.25f / c.q.coerceIn(0.5f, 8f)) + (c.decay.coerceIn(0.05f, 3.5f) * 0.08f)).coerceIn(0.22f, 1.05f)
                val brightScale = 0.65f + c.brightness * 0.5f
                db += bell(f, center, oct, c.gainDb * brightScale)
            }

            // 9) All 24 Vocal controls (rango + tonos + dinamica + efectos mapped cleanly)
            val hpfHz = vocalValue("hpfHz")
            if (hpfHz > 22f && f < hpfHz) {
                val roll = ((ln(hpfHz / f.toDouble())) / ln(2.0)).toFloat().coerceIn(0f, 2f)
                db -= roll * 4.5f
            }
            db += bell(f, 180f, 0.55f, vocalValue("bodyLowDb"))
            db += bell(f, 360f, 0.55f, vocalValue("warmthDb"))
            db += bell(f, 720f, 0.55f, vocalValue("nasalBoxDb"))
            db += bell(f, 1650f, 0.58f, vocalValue("clarityDb"))
            db += bell(f, 3300f, 0.55f, vocalValue("presenceDb"))
            db += bell(f, 5400f, 0.5f, vocalValue("biteDb"))
            db += bell(f, 7500f, 0.45f, vocalValue("deEsserDb"))
            if (f >= 8000f) {
                db += vocalValue("airDb") * ((ln(f / 8000.0) / ln(20000.0 / 8000.0)).toFloat().coerceIn(0f, 1f))
            }
            val masterVocal = vocalValue("masterVocalDb")
            if (abs(masterVocal) > 0.05f) db += bell(f, 2200f, 1.45f, masterVocal)
            val parallelBoost = vocalValue("parallelBoost")
            if (parallelBoost > 0.5f) db += bell(f, 2400f, 1.3f, (parallelBoost / 100f) * 4.2f)
            val midSideFocus = vocalValue("midSideFocus")
            if (midSideFocus > 0.5f) db += bell(f, 2000f, 1.1f, (midSideFocus / 100f) * 3.0f)
            val tubeWarmth = vocalValue("tubeWarmth")
            if (tubeWarmth > 0.5f) db += bell(f, 420f, 0.85f, (tubeWarmth / 100f) * 2.5f)
            val vocalExciter = vocalValue("vocalExciter")
            if (vocalExciter > 0.5f && f >= 4000f) db += (vocalExciter / 100f) * 3.6f * bellWeight(f, 9500f, 0.9f)
            val chorusDepth = vocalValue("chorusDepth")
            if (chorusDepth > 0.5f) db += bell(f, 3200f, 0.8f, (chorusDepth / 100f) * 1.4f)
            val formant = vocalValue("formantShift")
            if (abs(formant) > 1f) {
                val target = if (formant > 0) 3600f else 900f
                db += bell(f, target, 0.7f, (abs(formant) / 100f) * 2.6f)
            }

            // 10) Anti-ducking / Parallel Protected routing keeps voice crystal clear
            if (bass.antiDucking && bass.routingMode != "classic_ducking" && f in 1000f..4500f) {
                val bassLoad = (if (woofer.active) max(0f, woofer.gainDb) else 0f) +
                    max(0f, bass.subLowDb) + max(0f, bass.lowPunchDb)
                if (bassLoad > 2f) {
                    val comp = ((bassLoad - 2f) * 0.16f).coerceAtMost(3.4f)
                    db += if (bass.routingMode == "crossover_clean") comp * 0.75f else comp
                }
            } else if (bass.routingMode == "classic_ducking" && f in 800f..4000f) {
                val bassLoad = (if (woofer.active) max(0f, woofer.gainDb) else 0f) + max(0f, bass.subLowDb)
                if (bassLoad > 2f) db -= ((bassLoad - 2f) * 0.2f).coerceAtMost(4.5f)
            }

            out[i] = db.coerceIn(-18f, 18f)
        }
        return out
    }

    fun computeCombinedDisplayCurve(): FloatArray {
        val pre = computePreEq32Bands()
        val post = computePostEq32Bands()
        return FloatArray(32) { i -> (pre[i] + post[i]).coerceIn(-18f, 18f) }
    }

    private fun bellWeight(targetFreq: Float, centerFreq: Float, widthOctaves: Float): Float {
        val octDist = ln((targetFreq / centerFreq.coerceAtLeast(10f)).toDouble()) / ln(2.0)
        val sigma = widthOctaves.toDouble().coerceAtLeast(0.22)
        return exp(-(octDist * octDist) / (2.0 * sigma * sigma)).toFloat()
    }

    private fun bell(targetFreq: Float, centerFreq: Float, widthOctaves: Float, gainDb: Float): Float {
        if (abs(gainDb) < 0.03f) return 0f
        val w = bellWeight(targetFreq, centerFreq, widthOctaves)
        return if (w < 0.025f) 0f else gainDb * w
    }

    companion object {
        fun zeroBaseline(keepAutoStart: Boolean = true): DspState = DspState(
            autoStartOnBoot = keepAutoStart
        )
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
    val localSessionId: Int = -1,
    val dualEqActive: Boolean = false,
    val visualizerActive: Boolean = false,
    val dynamicsActive: Boolean = false,
    val equalizerActive: Boolean = false,
    val bassBoostActive: Boolean = false,
    val virtualizerActive: Boolean = false,
    val loudnessActive: Boolean = false,
    val dumpPermissionGranted: Boolean = false,
    val forceHwEq: Boolean = false,
    val coexistMode: Boolean = false,
    val controlYielded: Boolean = false,
    val visualizerSessionId: Int = -1,
    val engineSummary: String = "Iniciando...",
    val lastError: String? = null,
    val statusMessage: String = "Iniciando motor nativo..."
)

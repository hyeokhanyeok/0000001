package com.vibralab.dsp.audio

import org.json.JSONArray
import org.json.JSONObject

object PresetCodec {

    /**
     * Encodes full DspState using the exact same v2 JSON schema as VibraLab web
     * so bundles exported on Android import 1-to-1 on Web and vice versa.
     */
    fun encodeFullSettings(state: DspState): JSONObject {
        return JSONObject().apply {
            put("activeTab", "woofer")
            put("masterVol", state.masterVol.toDouble())
            put("bypassed", state.bypassed)
            put("autoStartOnBoot", state.autoStartOnBoot)
            put("repeatMode", "all")
            put("woofer", JSONObject().apply {
                put("selectedEffectId", state.woofer.selectedEffectId)
                put("active", state.woofer.active)
                put("freqHz", state.woofer.freqHz.toDouble())
                put("gainDb", state.woofer.gainDb.toDouble())
                put("harmonics", state.woofer.harmonics.toDouble())
                put("drive", state.woofer.drive.toDouble())
                put("pulseHz", state.woofer.pulseHz.toDouble())
            })
            put("toneGen", JSONObject().apply {
                put("enabled", state.toneGen.enabled)
                put("freqHz", state.toneGen.freqHz.toDouble())
                put("waveform", state.toneGen.waveform)
                put("gainDb", state.toneGen.gainDb.toDouble())
                put("harmonics2", state.toneGen.harmonics2.toDouble())
                put("harmonics3", state.toneGen.harmonics3.toDouble())
                put("harmonics4", state.toneGen.harmonics4.toDouble())
                put("lfoRateHz", state.toneGen.lfoRateHz.toDouble())
                put("lfoDepth", state.toneGen.lfoDepth.toDouble())
                put("stereoDetuneHz", state.toneGen.stereoDetuneHz.toDouble())
            })
            put("bass", JSONObject().apply {
                put("subLowDb", state.bass.subLowDb.toDouble())
                put("lowPunchDb", state.bass.lowPunchDb.toDouble())
                put("upperBassDb", state.bass.upperBassDb.toDouble())
                put("crossoverHz", state.bass.crossoverHz.toDouble())
                put("harmonics", state.bass.harmonics.toDouble())
                put("wooferDrive", state.bass.wooferDrive.toDouble())
                put("subCompressorDb", state.bass.subCompressorDb.toDouble())
                put("makeupBoostDb", state.bass.makeupBoostDb.toDouble())
                put("antiDucking", state.bass.antiDucking)
                put("routingMode", state.bass.routingMode)
            })
            put("tremor", JSONObject().apply {
                put("enabled", state.tremor.enabled)
                put("rateHz", state.tremor.rateHz.toDouble())
                put("depth", state.tremor.depth.toDouble())
                put("waveform", state.tremor.waveform)
                put("phaseSpreadDeg", state.tremor.phaseSpreadDeg.toDouble())
                put("rumbleLevel", state.tremor.rumbleLevel.toDouble())
                put("rumbleFreqHz", state.tremor.rumbleFreqHz.toDouble())
            })
            put("cabinet", JSONObject().apply {
                put("enabled", state.cabinet.enabled)
                put("type", state.cabinet.type)
                put("tuningHz", state.cabinet.tuningHz.toDouble())
                put("resonanceQ", state.cabinet.resonanceQ.toDouble())
                put("damping", state.cabinet.damping.toDouble())
                put("woodColor", state.cabinet.woodColor.toDouble())
                put("airPressure", state.cabinet.airPressure.toDouble())
            })
            put("surround", JSONObject().apply {
                put("width", state.surround.width.toDouble())
                put("azimuthDeg", state.surround.azimuthDeg.toDouble())
                put("elevationDeg", state.surround.elevationDeg.toDouble())
                put("distance", state.surround.distance.toDouble())
                put("orbitEnabled", state.surround.orbitEnabled)
                put("orbitRateHz", state.surround.orbitRateHz.toDouble())
                put("haasDelayMs", state.surround.haasDelayMs.toDouble())
                put("roomType", state.surround.roomType)
                put("reverbMix", state.surround.reverbMix.toDouble())
                put("crossfeed", state.surround.crossfeed.toDouble())
                put("airBrightnessDb", state.surround.airBrightnessDb.toDouble())
                put("balance", state.surround.balance.toDouble())
            })
            put("vocal", JSONObject().apply {
                VOCAL_CONTROLS_META.forEach { meta ->
                    put(meta.id, state.vocalValue(meta.id).toDouble())
                }
            })
            put("drums", JSONArray().apply {
                state.drums.forEach { d ->
                    put(JSONObject().apply {
                        put("id", d.id)
                        put("index", d.index)
                        put("name", d.name)
                        put("shortName", d.shortName)
                        put("keyBind", d.keyBind)
                        put("group", d.group)
                        put("enabled", d.enabled)
                        put("basePitchHz", d.basePitchHz.toDouble())
                        put("pitchEnvHz", d.pitchEnvHz.toDouble())
                        put("pitch", d.pitch.toDouble())
                        put("gainDb", d.gainDb.toDouble())
                        put("q", d.q.toDouble())
                        put("decay", d.decay.toDouble())
                        put("attack", d.attack.toDouble())
                        put("subWeight", d.subWeight.toDouble())
                        put("drive", d.drive.toDouble())
                        put("pan", d.pan.toDouble())
                        put("volume", d.volume.toDouble())
                        put("toneHz", d.toneHz.toDouble())
                    })
                }
            })
            put("cymbals", JSONArray().apply {
                state.cymbals.forEach { c ->
                    put(JSONObject().apply {
                        put("id", c.id)
                        put("index", c.index)
                        put("name", c.name)
                        put("shortName", c.shortName)
                        put("keyBind", c.keyBind)
                        put("group", c.group)
                        put("enabled", c.enabled)
                        put("baseFreqHz", c.baseFreqHz.toDouble())
                        put("pitch", c.pitch.toDouble())
                        put("gainDb", c.gainDb.toDouble())
                        put("q", c.q.toDouble())
                        put("brightness", c.brightness.toDouble())
                        put("decay", c.decay.toDouble())
                        put("attack", c.attack.toDouble())
                        put("pan", c.pan.toDouble())
                        put("volume", c.volume.toDouble())
                    })
                }
            })
            put("masterComp", JSONObject().apply {
                put("enabled", state.masterComp.enabled)
                put("thresholdDb", state.masterComp.thresholdDb.toDouble())
                put("ratio", state.masterComp.ratio.toDouble())
                put("kneeDb", state.masterComp.kneeDb.toDouble())
                put("attackMs", state.masterComp.attackMs.toDouble())
                put("releaseMs", state.masterComp.releaseMs.toDouble())
                put("makeupGainDb", state.masterComp.makeupGainDb.toDouble())
                put("mix", state.masterComp.mix.toDouble())
            })
            put("eq32Enabled", state.eq32Enabled)
            put("eq32Bands", JSONArray().apply {
                state.eq32Bands.forEach { b ->
                    put(JSONObject().apply {
                        put("index", b.index)
                        put("freqHz", b.freqHz.toDouble())
                        put("label", b.label)
                        put("gainDb", b.gainDb.toDouble())
                        put("q", b.q.toDouble())
                        put("enabled", b.enabled)
                    })
                }
            })
        }
    }

    fun exportBundleJson(state: DspState, presets: List<NamedDspPreset>): String {
        val root = JSONObject().apply {
            put("format", "vibralab-settings")
            put("version", 2)
            put("name", "Ajustes VibraLab Android")
            put("exportedAt", java.time.Instant.now().toString())
            put("settings", encodeFullSettings(state))
            put("presets", JSONArray().apply {
                presets.forEach { p ->
                    put(encodeSavedPreset(p))
                }
            })
        }
        return root.toString(2)
    }

    fun encodeSavedPreset(preset: NamedDspPreset): JSONObject {
        val st = preset.state
        val settingsObj = encodeFullSettings(st)
        settingsObj.put("name", preset.name)
        settingsObj.put("createdAt", java.time.Instant.now().toString())
        settingsObj.put("wooferActive", st.woofer.active)
        settingsObj.put("wooferEffectId", st.woofer.selectedEffectId)
        settingsObj.put("wooferFreqHz", st.woofer.freqHz.toDouble())
        settingsObj.put("wooferGainDb", st.woofer.gainDb.toDouble())
        settingsObj.put("wooferHarmonics", st.woofer.harmonics.toDouble())
        settingsObj.put("wooferDrive", st.woofer.drive.toDouble())
        settingsObj.put("wooferPulseHz", st.woofer.pulseHz.toDouble())
        return settingsObj
    }

    data class ImportedBundle(
        val name: String,
        val state: DspState,
        val presets: List<NamedDspPreset>
    )

    fun parseImportedJson(rawJson: String): Result<ImportedBundle> {
        return runCatching {
            val trimmed = rawJson.trim()
            if (trimmed.startsWith("[")) {
                val arr = JSONArray(trimmed)
                val list = mutableListOf<NamedDspPreset>()
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val decoded = decodeFullSettings(obj)
                    val name = obj.optString("name", "Preset ${i + 1}")
                    list.add(NamedDspPreset("imp_${System.currentTimeMillis()}_$i", name, decoded))
                }
                if (list.isEmpty()) error("El JSON no contiene presets válidos.")
                return@runCatching ImportedBundle(list.first().name, list.first().state, list)
            }

            val root = JSONObject(trimmed)
            if (root.optString("format") == "vibralab-settings" && root.optJSONObject("settings") != null) {
                val state = decodeFullSettings(root.getJSONObject("settings"))
                val presets = decodePresetsArray(root.optJSONArray("presets"))
                val name = root.optString("name", "Ajustes importados")
                return@runCatching ImportedBundle(name, state, presets)
            }

            // Legacy native v1 bundle
            if (root.optJSONObject("current") != null) {
                val cur = root.getJSONObject("current")
                return@runCatching ImportedBundle("Ajustes importados", decodeLegacyNative(cur), emptyList())
            }

            // Direct settings or SavedLabPreset object
            if (root.has("bass") || root.has("woofer") || root.has("eq32Bands") || root.has("wooferEffectId")) {
                val name = root.optString("name", "Ajustes importados")
                val state = decodeFullSettings(root)
                val presets = if (root.has("name")) {
                    listOf(NamedDspPreset("imp_${System.currentTimeMillis()}", name, state))
                } else emptyList()
                return@runCatching ImportedBundle(name, state, presets)
            }

            // Direct legacy native object
            if (root.has("eq32Db") || root.has("wooferGainDb") || root.has("masterGainDb")) {
                return@runCatching ImportedBundle("Ajustes importados", decodeLegacyNative(root), emptyList())
            }

            error("Este archivo JSON no corresponde a ajustes de VibraLab.")
        }
    }

    private fun decodePresetsArray(arr: JSONArray?): List<NamedDspPreset> {
        if (arr == null) return emptyList()
        val out = mutableListOf<NamedDspPreset>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val name = obj.optString("name", "Preset ${i + 1}")
            val st = if (obj.optJSONObject("state") != null) {
                decodeFullSettings(obj.getJSONObject("state"))
            } else {
                decodeFullSettings(obj)
            }
            out.add(NamedDspPreset("imp_${System.currentTimeMillis()}_$i", name, st))
        }
        return out
    }

    fun decodeFullSettings(obj: JSONObject): DspState {
        val rawWoofer = obj.optJSONObject("woofer")
        val rawEffectId = rawWoofer?.optString("selectedEffectId")
            ?.takeIf { it.isNotBlank() }
            ?: obj.optString("wooferEffectId").takeIf { it.isNotBlank() }
            ?: WOOFER_EFFECT_PRESETS[0].id
        val presetMeta = WOOFER_EFFECT_PRESETS.firstOrNull { it.id == rawEffectId } ?: WOOFER_EFFECT_PRESETS[0]

        val wooferGain = (rawWoofer?.optDouble("gainDb", obj.optDouble("wooferGainDb", 0.0)) ?: obj.optDouble("wooferGainDb", 0.0))
            .toFloat().coerceIn(-6f, 18f)
        val wooferHarm = (rawWoofer?.optDouble("harmonics", obj.optDouble("wooferHarmonics", 0.0)) ?: obj.optDouble("wooferHarmonics", 0.0))
            .toFloat().coerceIn(0f, 1f)
        val wooferDrive = (rawWoofer?.optDouble("drive", obj.optDouble("wooferDrive", 0.0)) ?: obj.optDouble("wooferDrive", 0.0))
            .toFloat().coerceIn(0f, 1f)
        val wooferPulse = (rawWoofer?.optDouble("pulseHz", obj.optDouble("wooferPulseHz", 0.0)) ?: obj.optDouble("wooferPulseHz", 0.0))
            .toFloat().coerceIn(0f, 14f)
        val wooferActive = when {
            rawWoofer != null && rawWoofer.has("active") -> rawWoofer.optBoolean("active", false)
            obj.has("wooferActive") -> obj.optBoolean("wooferActive", false)
            else -> wooferGain != 0f || wooferHarm > 0f || wooferDrive > 0f
        }
        val woofer = WooferState(
            selectedEffectId = presetMeta.id,
            active = wooferActive,
            freqHz = (rawWoofer?.optDouble("freqHz", obj.optDouble("wooferFreqHz", presetMeta.freqHz.toDouble()))
                ?: obj.optDouble("wooferFreqHz", presetMeta.freqHz.toDouble())).toFloat().coerceIn(16f, 140f),
            gainDb = wooferGain,
            harmonics = wooferHarm,
            drive = wooferDrive,
            pulseHz = wooferPulse
        )

        val toneObj = obj.optJSONObject("toneGen")
        val toneGen = ToneGeneratorParams(
            enabled = toneObj?.optBoolean("enabled", false) ?: false,
            freqHz = (toneObj?.optDouble("freqHz", 36.0) ?: 36.0).toFloat().coerceIn(16f, 12000f),
            waveform = toneObj?.optString("waveform", "sine")?.ifBlank { "sine" } ?: "sine",
            gainDb = (toneObj?.optDouble("gainDb", 0.0) ?: 0.0).toFloat().coerceIn(-12f, 12f),
            harmonics2 = (toneObj?.optDouble("harmonics2", 0.0) ?: 0.0).toFloat().coerceIn(0f, 1f),
            harmonics3 = (toneObj?.optDouble("harmonics3", 0.0) ?: 0.0).toFloat().coerceIn(0f, 1f),
            harmonics4 = (toneObj?.optDouble("harmonics4", 0.0) ?: 0.0).toFloat().coerceIn(0f, 1f),
            lfoRateHz = (toneObj?.optDouble("lfoRateHz", 0.0) ?: 0.0).toFloat().coerceIn(0f, 14f),
            lfoDepth = (toneObj?.optDouble("lfoDepth", 0.0) ?: 0.0).toFloat().coerceIn(0f, 1f),
            stereoDetuneHz = (toneObj?.optDouble("stereoDetuneHz", 0.0) ?: 0.0).toFloat().coerceIn(0f, 12f)
        )

        val bassObj = obj.optJSONObject("bass")
        val bass = BassBusParams(
            subLowDb = (bassObj?.optDouble("subLowDb", 0.0) ?: 0.0).toFloat().coerceIn(-12f, 18f),
            lowPunchDb = (bassObj?.optDouble("lowPunchDb", 0.0) ?: 0.0).toFloat().coerceIn(-12f, 18f),
            upperBassDb = (bassObj?.optDouble("upperBassDb", 0.0) ?: 0.0).toFloat().coerceIn(-12f, 12f),
            crossoverHz = (bassObj?.optDouble("crossoverHz", 115.0) ?: 115.0).toFloat().coerceIn(60f, 220f),
            harmonics = (bassObj?.optDouble("harmonics", 0.0) ?: 0.0).toFloat().coerceIn(0f, 1f),
            wooferDrive = (bassObj?.optDouble("wooferDrive", 0.0) ?: 0.0).toFloat().coerceIn(0f, 1f),
            subCompressorDb = (bassObj?.optDouble("subCompressorDb", 0.0) ?: 0.0).toFloat().coerceIn(0f, 18f),
            makeupBoostDb = (bassObj?.optDouble("makeupBoostDb", 0.0) ?: 0.0).toFloat().coerceIn(0f, 12f),
            antiDucking = bassObj?.optBoolean("antiDucking", true) ?: true,
            routingMode = bassObj?.optString("routingMode", "parallel_protected")?.ifBlank { "parallel_protected" } ?: "parallel_protected"
        )

        val tremorObj = obj.optJSONObject("tremor")
        val tremor = TremorParams(
            enabled = tremorObj?.optBoolean("enabled", false) ?: false,
            rateHz = (tremorObj?.optDouble("rateHz", 0.0) ?: 0.0).toFloat().coerceIn(0f, 30f),
            depth = (tremorObj?.optDouble("depth", 0.0) ?: 0.0).toFloat().coerceIn(0f, 1f),
            waveform = tremorObj?.optString("waveform", "sine")?.ifBlank { "sine" } ?: "sine",
            phaseSpreadDeg = (tremorObj?.optDouble("phaseSpreadDeg", 0.0) ?: 0.0).toFloat().coerceIn(0f, 180f),
            rumbleLevel = (tremorObj?.optDouble("rumbleLevel", 0.0) ?: 0.0).toFloat().coerceIn(0f, 1f),
            rumbleFreqHz = (tremorObj?.optDouble("rumbleFreqHz", 34.0) ?: 34.0).toFloat().coerceIn(18f, 90f)
        )

        val cabObj = obj.optJSONObject("cabinet")
        val cabinet = CabinetParams(
            enabled = cabObj?.optBoolean("enabled", false) ?: false,
            type = cabObj?.optString("type", "bass_reflex")?.ifBlank { "bass_reflex" } ?: "bass_reflex",
            tuningHz = (cabObj?.optDouble("tuningHz", 38.0) ?: 38.0).toFloat().coerceIn(24f, 110f),
            resonanceQ = (cabObj?.optDouble("resonanceQ", 0.7) ?: 0.7).toFloat().coerceIn(0.7f, 12f),
            damping = (cabObj?.optDouble("damping", 0.0) ?: 0.0).toFloat().coerceIn(0f, 1f),
            woodColor = (cabObj?.optDouble("woodColor", 0.0) ?: 0.0).toFloat().coerceIn(0f, 1f),
            airPressure = (cabObj?.optDouble("airPressure", 0.0) ?: 0.0).toFloat().coerceIn(0f, 1f)
        )

        val surObj = obj.optJSONObject("surround")
        val surround = SurroundParams(
            width = (surObj?.optDouble("width", 100.0) ?: 100.0).toFloat().coerceIn(0f, 200f),
            azimuthDeg = (surObj?.optDouble("azimuthDeg", 0.0) ?: 0.0).toFloat().coerceIn(-180f, 180f),
            elevationDeg = (surObj?.optDouble("elevationDeg", 0.0) ?: 0.0).toFloat().coerceIn(-45f, 90f),
            distance = (surObj?.optDouble("distance", 0.0) ?: 0.0).toFloat().coerceIn(0f, 1f),
            orbitEnabled = surObj?.optBoolean("orbitEnabled", false) ?: false,
            orbitRateHz = (surObj?.optDouble("orbitRateHz", 0.0) ?: 0.0).toFloat().coerceIn(0f, 2f),
            haasDelayMs = (surObj?.optDouble("haasDelayMs", 0.0) ?: 0.0).toFloat().coerceIn(0f, 35f),
            roomType = surObj?.optString("roomType", "studio")?.ifBlank { "studio" } ?: "studio",
            reverbMix = (surObj?.optDouble("reverbMix", 0.0) ?: 0.0).toFloat().coerceIn(0f, 1f),
            crossfeed = (surObj?.optDouble("crossfeed", 0.0) ?: 0.0).toFloat().coerceIn(0f, 1f),
            airBrightnessDb = (surObj?.optDouble("airBrightnessDb", 0.0) ?: 0.0).toFloat().coerceIn(-6f, 12f),
            balance = (surObj?.optDouble("balance", 0.0) ?: 0.0).toFloat().coerceIn(-1f, 1f)
        )

        val vocalObj = obj.optJSONObject("vocal")
        val vocalMap = DEFAULT_VOCAL_MAP.toMutableMap()
        if (vocalObj != null) {
            VOCAL_CONTROLS_META.forEach { meta ->
                if (vocalObj.has(meta.id)) {
                    val v = vocalObj.optDouble(meta.id, meta.defaultValue.toDouble()).toFloat()
                    if (v.isFinite()) vocalMap[meta.id] = v.coerceIn(meta.min, meta.max)
                }
            }
        }

        val drumsArr = obj.optJSONArray("drums")
        val drums = DEFAULT_DRUMS.mapIndexed { idx, def ->
            val found = findByIdOrPos(drumsArr, "id", def.id, idx) ?: return@mapIndexed def
            def.copy(
                enabled = found.optBoolean("enabled", def.enabled),
                pitch = found.optDouble("pitch", def.pitch.toDouble()).toFloat().coerceIn(0.5f, 2f),
                gainDb = found.optDouble("gainDb", def.gainDb.toDouble()).toFloat().coerceIn(-12f, 12f),
                q = found.optDouble("q", def.q.toDouble()).toFloat().coerceIn(0.5f, 8f),
                decay = found.optDouble("decay", def.decay.toDouble()).toFloat().coerceIn(0.05f, 4f),
                attack = found.optDouble("attack", def.attack.toDouble()).toFloat().coerceIn(0f, 1f),
                subWeight = found.optDouble("subWeight", def.subWeight.toDouble()).toFloat().coerceIn(0f, 1f),
                drive = found.optDouble("drive", def.drive.toDouble()).toFloat().coerceIn(0f, 1f),
                pan = found.optDouble("pan", def.pan.toDouble()).toFloat().coerceIn(-1f, 1f),
                volume = found.optDouble("volume", def.volume.toDouble()).toFloat().coerceIn(0f, 1.4f),
                toneHz = found.optDouble("toneHz", def.toneHz.toDouble()).toFloat().coerceIn(60f, 12000f)
            )
        }

        val cymArr = obj.optJSONArray("cymbals")
        val cymbals = DEFAULT_CYMBALS.mapIndexed { idx, def ->
            val found = findByIdOrPos(cymArr, "id", def.id, idx) ?: return@mapIndexed def
            def.copy(
                enabled = found.optBoolean("enabled", def.enabled),
                pitch = found.optDouble("pitch", def.pitch.toDouble()).toFloat().coerceIn(0.5f, 2f),
                gainDb = found.optDouble("gainDb", def.gainDb.toDouble()).toFloat().coerceIn(-12f, 12f),
                q = found.optDouble("q", def.q.toDouble()).toFloat().coerceIn(0.5f, 8f),
                brightness = found.optDouble("brightness", def.brightness.toDouble()).toFloat().coerceIn(0f, 1f),
                decay = found.optDouble("decay", def.decay.toDouble()).toFloat().coerceIn(0.02f, 5f),
                attack = found.optDouble("attack", def.attack.toDouble()).toFloat().coerceIn(0f, 1f),
                pan = found.optDouble("pan", def.pan.toDouble()).toFloat().coerceIn(-1f, 1f),
                volume = found.optDouble("volume", def.volume.toDouble()).toFloat().coerceIn(0f, 1.2f)
            )
        }

        val compObj = obj.optJSONObject("masterComp")
        val masterComp = MasterCompressorParams(
            enabled = compObj?.optBoolean("enabled", false) ?: false,
            thresholdDb = (compObj?.optDouble("thresholdDb", 0.0) ?: 0.0).toFloat().coerceIn(-48f, 0f),
            ratio = (compObj?.optDouble("ratio", 1.0) ?: 1.0).toFloat().coerceIn(1f, 20f),
            kneeDb = (compObj?.optDouble("kneeDb", 0.0) ?: 0.0).toFloat().coerceIn(0f, 40f),
            attackMs = (compObj?.optDouble("attackMs", 10.0) ?: 10.0).toFloat().coerceIn(0.5f, 200f),
            releaseMs = (compObj?.optDouble("releaseMs", 100.0) ?: 100.0).toFloat().coerceIn(10f, 1000f),
            makeupGainDb = (compObj?.optDouble("makeupGainDb", 0.0) ?: 0.0).toFloat().coerceIn(-12f, 24f),
            mix = (compObj?.optDouble("mix", 100.0) ?: 100.0).toFloat().coerceIn(0f, 100f)
        )

        val eqArr = obj.optJSONArray("eq32Bands")
        val eqBands = DEFAULT_EQ_32_BANDS.mapIndexed { idx, def ->
            val found = findEqBand(eqArr, def.index, idx) ?: return@mapIndexed def
            def.copy(
                freqHz = found.optDouble("freqHz", def.freqHz.toDouble()).toFloat().coerceIn(16f, 20000f),
                gainDb = found.optDouble("gainDb", def.gainDb.toDouble()).toFloat().coerceIn(-15f, 15f),
                q = found.optDouble("q", def.q.toDouble()).toFloat().coerceIn(0.5f, 12f),
                enabled = found.optBoolean("enabled", def.enabled)
            )
        }

        return DspState(
            bypassed = obj.optBoolean("bypassed", false),
            autoStartOnBoot = obj.optBoolean("autoStartOnBoot", true),
            masterVol = obj.optDouble("masterVol", 0.82).toFloat().coerceIn(0f, 1.25f),
            woofer = woofer,
            toneGen = toneGen,
            bass = bass,
            tremor = tremor,
            cabinet = cabinet,
            surround = surround,
            vocal = vocalMap,
            drums = drums,
            cymbals = cymbals,
            masterComp = masterComp,
            eq32Enabled = obj.optBoolean("eq32Enabled", false),
            eq32Bands = eqBands
        )
    }

    private fun decodeLegacyNative(obj: JSONObject): DspState {
        val wooferGain = obj.optDouble("wooferGainDb", 0.0).toFloat().coerceIn(0f, 18f)
        val eqArr = obj.optJSONArray("eq32Db")
        val eqBands = DEFAULT_EQ_32_BANDS.mapIndexed { idx, def ->
            val g = if (eqArr != null && idx < eqArr.length()) eqArr.optDouble(idx, 0.0).toFloat() else 0f
            def.copy(gainDb = g.coerceIn(-15f, 15f))
        }
        return DspState(
            bypassed = !obj.optBoolean("enabled", true),
            autoStartOnBoot = obj.optBoolean("autoStartOnBoot", true),
            woofer = WooferState(
                active = obj.optBoolean("wooferEnabled", wooferGain > 0.05f),
                freqHz = obj.optDouble("wooferFreqHz", 40.0).toFloat().coerceIn(16f, 140f),
                gainDb = wooferGain
            ),
            bass = BassBusParams(
                subLowDb = obj.optDouble("subBassDb", 0.0).toFloat().coerceIn(-12f, 18f)
            ),
            tremor = TremorParams(
                enabled = obj.optDouble("tremorDepth", 0.0) > 0.05,
                depth = (obj.optDouble("tremorDepth", 0.0) / 12.0).toFloat().coerceIn(0f, 1f)
            ),
            surround = SurroundParams(
                width = ((obj.optInt("surroundStrength", 0) / 1000f) * 100f + 100f).coerceIn(0f, 200f)
            ),
            masterComp = MasterCompressorParams(
                enabled = obj.optBoolean("compEnabled", false),
                thresholdDb = obj.optDouble("compThresholdDb", 0.0).toFloat().coerceIn(-48f, 0f),
                ratio = obj.optDouble("compRatio", 1.0).toFloat().coerceIn(1f, 20f),
                kneeDb = obj.optDouble("compKneeDb", 0.0).toFloat().coerceIn(0f, 40f),
                attackMs = obj.optDouble("compAttackMs", 10.0).toFloat().coerceIn(0.5f, 200f),
                releaseMs = obj.optDouble("compReleaseMs", 100.0).toFloat().coerceIn(10f, 1000f),
                makeupGainDb = obj.optDouble("compMakeupDb", 0.0).toFloat().coerceIn(-12f, 24f)
            ),
            eq32Enabled = obj.optBoolean("eq32Enabled", false),
            eq32Bands = eqBands
        )
    }

    private fun findByIdOrPos(arr: JSONArray?, idKey: String, targetId: String, pos: Int): JSONObject? {
        if (arr == null) return null
        for (i in 0 until arr.length()) {
            val row = arr.optJSONObject(i) ?: continue
            if (row.optString(idKey) == targetId) return row
        }
        val atPos = arr.optJSONObject(pos)
        return if (atPos != null && !atPos.has(idKey)) atPos else null
    }

    private fun findEqBand(arr: JSONArray?, targetIndex: Int, pos: Int): JSONObject? {
        if (arr == null) return null
        for (i in 0 until arr.length()) {
            val row = arr.optJSONObject(i) ?: continue
            if (row.has("index") && row.optInt("index") == targetIndex) return row
        }
        val atPos = arr.optJSONObject(pos)
        return if (atPos != null && !atPos.has("index")) atPos else null
    }
}

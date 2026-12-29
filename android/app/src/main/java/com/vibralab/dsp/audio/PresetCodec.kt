package com.vibralab.dsp.audio

import org.json.JSONArray
import org.json.JSONObject

object PresetCodec {

    fun encodeState(state: DspState, name: String = "Ajustes VibraLab"): JSONObject {
        return JSONObject().apply {
            put("format", "vibralab-native-settings")
            put("version", 1)
            put("name", name)
            put("enabled", state.enabled)
            put("autoStartOnBoot", state.autoStartOnBoot)
            put("masterGainDb", state.masterGainDb.toDouble())
            put("wooferEnabled", state.wooferEnabled)
            put("wooferEffectIndex", state.wooferEffectIndex)
            put("wooferFreqHz", state.wooferFreqHz.toDouble())
            put("wooferGainDb", state.wooferGainDb.toDouble())
            put("subBassDb", state.subBassDb.toDouble())
            put("bassBoostStrength", state.bassBoostStrength)
            put("tremorDepth", state.tremorDepth.toDouble())
            put("vocalProtection", state.vocalProtection)
            put("surroundStrength", state.surroundStrength)
            put("cajaDb", state.cajaDb.toDouble())
            put("cajaCrackDb", state.cajaCrackDb.toDouble())
            put("masterVocalDb", state.masterVocalDb.toDouble())
            put("compEnabled", state.compEnabled)
            put("compThresholdDb", state.compThresholdDb.toDouble())
            put("compRatio", state.compRatio.toDouble())
            put("compAttackMs", state.compAttackMs.toDouble())
            put("compReleaseMs", state.compReleaseMs.toDouble())
            put("compKneeDb", state.compKneeDb.toDouble())
            put("compMakeupDb", state.compMakeupDb.toDouble())
            put("limiterEnabled", state.limiterEnabled)
            put("limiterThresholdDb", state.limiterThresholdDb.toDouble())
            put("eq32Enabled", state.eq32Enabled)
            put("drumsDb", JSONArray(state.drumsDb.map { it.toDouble() }))
            put("cymbalsDb", JSONArray(state.cymbalsDb.map { it.toDouble() }))
            put("vocalsDb", JSONArray(state.vocalsDb.map { it.toDouble() }))
            put("eq32Db", JSONArray(state.eq32Db.map { it.toDouble() }))
        }
    }

    fun exportBundleJson(state: DspState, presets: List<NamedDspPreset>): String {
        val root = JSONObject()
        root.put("format", "vibralab-native-settings")
        root.put("version", 1)
        root.put("current", encodeState(state, "Actual"))
        val list = JSONArray()
        presets.forEach { preset ->
            val obj = JSONObject()
            obj.put("id", preset.id)
            obj.put("name", preset.name)
            obj.put("state", encodeState(preset.state, preset.name))
            list.put(obj)
        }
        root.put("presets", list)
        return root.toString(2)
    }

    /**
     * Parses native JSON bundles, single native presets, OR web VibraLab JSON exports.
     */
    fun parseImportedJson(rawJson: String): Result<DspState> {
        return runCatching {
            val trimmed = rawJson.trim()
            val root = JSONObject(trimmed)
            when {
                root.has("current") && root.get("current") is JSONObject -> {
                    val cur = root.getJSONObject("current")
                    if (cur.has("eq32") && cur.opt("eq32") is JSONArray) {
                        decodeWebSettings(cur)
                    } else {
                        decodeNativeState(cur)
                    }
                }
                root.has("eq32") && root.opt("eq32") is JSONArray -> {
                    decodeWebSettings(root)
                }
                root.has("eq32Db") || root.has("wooferGainDb") || root.has("masterGainDb") -> {
                    decodeNativeState(root)
                }
                root.has("state") && root.opt("state") is JSONObject -> {
                    decodeNativeState(root.getJSONObject("state"))
                }
                else -> throw IllegalArgumentException("El JSON no contiene ajustes válidos de VibraLab.")
            }
        }
    }

    fun decodeNativeState(obj: JSONObject): DspState {
        return DspState(
            enabled = obj.optBoolean("enabled", true),
            autoStartOnBoot = obj.optBoolean("autoStartOnBoot", true),
            masterGainDb = obj.optDouble("masterGainDb", 0.0).toFloat().coerceIn(-12f, 12f),
            wooferEnabled = obj.optBoolean("wooferEnabled", false),
            wooferEffectIndex = obj.optInt("wooferEffectIndex", 0).coerceIn(0, WOOFER_PRESETS.lastIndex),
            wooferFreqHz = obj.optDouble("wooferFreqHz", 40.0).toFloat().coerceIn(20f, 120f),
            wooferGainDb = obj.optDouble("wooferGainDb", 0.0).toFloat().coerceIn(0f, 16f),
            subBassDb = obj.optDouble("subBassDb", 0.0).toFloat().coerceIn(-12f, 12f),
            bassBoostStrength = obj.optInt("bassBoostStrength", 0).coerceIn(0, 1000),
            tremorDepth = obj.optDouble("tremorDepth", 0.0).toFloat().coerceIn(0f, 12f),
            vocalProtection = obj.optBoolean("vocalProtection", true),
            surroundStrength = obj.optInt("surroundStrength", 0).coerceIn(0, 1000),
            cajaDb = obj.optDouble("cajaDb", 0.0).toFloat().coerceIn(-12f, 12f),
            cajaCrackDb = obj.optDouble("cajaCrackDb", 0.0).toFloat().coerceIn(-12f, 12f),
            masterVocalDb = obj.optDouble("masterVocalDb", 0.0).toFloat().coerceIn(-12f, 12f),
            compEnabled = obj.optBoolean("compEnabled", false),
            compThresholdDb = obj.optDouble("compThresholdDb", -12.0).toFloat().coerceIn(-48f, 0f),
            compRatio = obj.optDouble("compRatio", 2.0).toFloat().coerceIn(1f, 20f),
            compAttackMs = obj.optDouble("compAttackMs", 15.0).toFloat().coerceIn(1f, 200f),
            compReleaseMs = obj.optDouble("compReleaseMs", 120.0).toFloat().coerceIn(10f, 1000f),
            compKneeDb = obj.optDouble("compKneeDb", 6.0).toFloat().coerceIn(0f, 24f),
            compMakeupDb = obj.optDouble("compMakeupDb", 0.0).toFloat().coerceIn(0f, 16f),
            limiterEnabled = obj.optBoolean("limiterEnabled", true),
            limiterThresholdDb = obj.optDouble("limiterThresholdDb", -1.0).toFloat().coerceIn(-12f, 0f),
            eq32Enabled = obj.optBoolean("eq32Enabled", false),
            drumsDb = readFloatList(obj.optJSONArray("drumsDb"), 16, -12f, 12f),
            cymbalsDb = readFloatList(obj.optJSONArray("cymbalsDb"), 12, -12f, 12f),
            vocalsDb = readFloatList(obj.optJSONArray("vocalsDb"), 24, -12f, 12f),
            eq32Db = readFloatList(obj.optJSONArray("eq32Db"), 32, -15f, 15f)
        )
    }

    private fun decodeWebSettings(obj: JSONObject): DspState {
        val bass = obj.optJSONObject("bass")
        val surround = obj.optJSONObject("surround")
        val comp = obj.optJSONObject("compressor")
        val eqArr = obj.optJSONArray("eq32")
        val eqList = MutableList(32) { 0f }
        if (eqArr != null) {
            for (i in 0 until eqArr.length()) {
                val row = eqArr.optJSONObject(i) ?: continue
                val idx = row.optInt("index", -1)
                if (idx in 0..31) {
                    eqList[idx] = row.optDouble("gainDb", 0.0).toFloat().coerceIn(-15f, 15f)
                }
            }
        }
        val wooferFreq = obj.optDouble("wooferFreq", bass?.optDouble("wooferFreq", 40.0) ?: 40.0)
            .toFloat().coerceIn(20f, 120f)
        val wooferGain = obj.optDouble("wooferGain", bass?.optDouble("wooferGain", 0.0) ?: 0.0)
            .toFloat().coerceIn(0f, 16f)
        return DspState(
            enabled = true,
            wooferEnabled = obj.optBoolean("wooferActive", wooferGain > 0.1f),
            wooferFreqHz = wooferFreq,
            wooferGainDb = wooferGain,
            subBassDb = (bass?.optDouble("subGain", 0.0) ?: 0.0).toFloat().coerceIn(-12f, 12f),
            tremorDepth = (bass?.optDouble("tremor", 0.0) ?: 0.0).toFloat().coerceIn(0f, 12f),
            surroundStrength = ((surround?.optDouble("width", 0.0) ?: 0.0) * 1000.0).toInt().coerceIn(0, 1000),
            cajaDb = (bass?.optDouble("caja", 0.0) ?: 0.0).toFloat().coerceIn(-12f, 12f),
            compEnabled = comp?.optBoolean("enabled", false) ?: false,
            compThresholdDb = (comp?.optDouble("threshold", -12.0) ?: -12.0).toFloat().coerceIn(-48f, 0f),
            compRatio = (comp?.optDouble("ratio", 2.0) ?: 2.0).toFloat().coerceIn(1f, 20f),
            compAttackMs = ((comp?.optDouble("attack", 0.015) ?: 0.015) * 1000.0).toFloat().coerceIn(1f, 200f),
            compReleaseMs = ((comp?.optDouble("release", 0.12) ?: 0.12) * 1000.0).toFloat().coerceIn(10f, 1000f),
            compMakeupDb = (comp?.optDouble("makeup", 0.0) ?: 0.0).toFloat().coerceIn(0f, 16f),
            eq32Enabled = obj.optBoolean("eq32Enabled", eqList.any { kotlin.math.abs(it) > 0.05f }),
            eq32Db = eqList
        )
    }

    private fun readFloatList(arr: JSONArray?, size: Int, minVal: Float, maxVal: Float): List<Float> {
        val out = MutableList(size) { 0f }
        if (arr != null) {
            val count = minOf(size, arr.length())
            for (i in 0 until count) {
                out[i] = arr.optDouble(i, 0.0).toFloat().coerceIn(minVal, maxVal)
            }
        }
        return out
    }
}

package com.vibralab.dsp.audio

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

class DspPreferences(context: Context) {
    private val prefs = context.getSharedPreferences("vibralab_dsp_prefs_v2", Context.MODE_PRIVATE)

    fun loadState(): DspState {
        val raw = prefs.getString(KEY_STATE, null) ?: return DspState.zeroBaseline()
        return runCatching { PresetCodec.decodeFullSettings(JSONObject(raw)) }
            .getOrDefault(DspState.zeroBaseline())
    }

    fun saveState(state: DspState) {
        prefs.edit().putString(KEY_STATE, PresetCodec.encodeFullSettings(state).toString()).apply()
    }

    fun loadPresets(): List<NamedDspPreset> {
        val raw = prefs.getString(KEY_PRESETS, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            buildList {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val id = obj.optString("id", "p_$i")
                    val name = obj.optString("name", "Preset ${i + 1}")
                    val st = if (obj.optJSONObject("state") != null) {
                        PresetCodec.decodeFullSettings(obj.getJSONObject("state"))
                    } else {
                        PresetCodec.decodeFullSettings(obj)
                    }
                    add(NamedDspPreset(id, name, st))
                }
            }
        }.getOrDefault(emptyList())
    }

    fun savePresets(presets: List<NamedDspPreset>) {
        val arr = JSONArray()
        presets.forEach { preset ->
            arr.put(JSONObject().apply {
                put("id", preset.id)
                put("name", preset.name)
                put("state", PresetCodec.encodeFullSettings(preset.state))
            })
        }
        prefs.edit().putString(KEY_PRESETS, arr.toString()).apply()
    }

    companion object {
        private const val KEY_STATE = "current_dsp_state_v2"
        private const val KEY_PRESETS = "saved_presets_v2"
    }
}

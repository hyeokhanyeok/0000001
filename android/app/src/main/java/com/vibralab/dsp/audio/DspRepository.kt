package com.vibralab.dsp.audio

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

object DspRepository {
    private var initialized = false
    private lateinit var prefs: DspPreferences

    private val _state = MutableStateFlow(DspState.zeroBaseline())
    val state: StateFlow<DspState> = _state.asStateFlow()

    private val _presets = MutableStateFlow<List<NamedDspPreset>>(emptyList())
    val presets: StateFlow<List<NamedDspPreset>> = _presets.asStateFlow()

    private val _status = MutableStateFlow(DspEngineStatus())
    val status: StateFlow<DspEngineStatus> = _status.asStateFlow()

    private val _fftBins = MutableStateFlow(FloatArray(32))
    val fftBins: StateFlow<FloatArray> = _fftBins.asStateFlow()

    fun init(context: Context) {
        if (initialized) return
        prefs = DspPreferences(context.applicationContext)
        _state.value = prefs.loadState()
        _presets.value = prefs.loadPresets()
        initialized = true
    }

    fun updateState(transform: (DspState) -> DspState) {
        val next = transform(_state.value)
        _state.value = next
        if (initialized) prefs.saveState(next)
    }

    fun replaceState(next: DspState) {
        _state.value = next
        if (initialized) prefs.saveState(next)
    }

    fun resetToZero() {
        val next = DspState.zeroBaseline(keepAutoStart = _state.value.autoStartOnBoot)
        replaceState(next)
    }

    fun savePreset(name: String) {
        val cleanName = name.trim().ifEmpty { "Preset ${_presets.value.size + 1}" }
        val newPreset = NamedDspPreset(
            id = "preset_${System.currentTimeMillis()}",
            name = cleanName,
            state = _state.value
        )
        val next = listOf(newPreset) + _presets.value
        _presets.value = next
        if (initialized) prefs.savePresets(next)
    }

    fun mergeImportedPresets(imported: List<NamedDspPreset>) {
        if (imported.isEmpty()) return
        val existingNames = _presets.value.map { it.name.lowercase() }.toSet()
        val uniqueNew = imported.filter { it.name.lowercase() !in existingNames }
        if (uniqueNew.isNotEmpty()) {
            val next = uniqueNew + _presets.value
            _presets.value = next
            if (initialized) prefs.savePresets(next)
        }
    }

    fun deletePreset(id: String) {
        val next = _presets.value.filterNot { it.id == id }
        _presets.value = next
        if (initialized) prefs.savePresets(next)
    }

    fun updateStatus(transform: (DspEngineStatus) -> DspEngineStatus) {
        _status.value = transform(_status.value)
    }

    fun publishFft(bins: FloatArray) {
        _fftBins.value = bins
    }
}

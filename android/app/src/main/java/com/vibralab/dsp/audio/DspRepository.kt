package com.vibralab.dsp.audio

import android.content.Context
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

object DspRepository {
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var saveJob: Job? = null
    private var lastFftPublishMs: Long = 0L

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

    private val _pcmPeakLevels = MutableStateFlow(FloatArray(4)) // [sub, vocal, air, peak]
    val pcmPeakLevels: StateFlow<FloatArray> = _pcmPeakLevels.asStateFlow()

    fun init(context: Context) {
        if (initialized) return
        prefs = DspPreferences(context.applicationContext)
        _state.value = prefs.loadState()
        _presets.value = prefs.loadPresets()
        initialized = true
    }

    fun updateState(transform: (DspState) -> DspState) {
        val next = transform(_state.value)
        if (next == _state.value) return
        _state.value = next
        scheduleSave(next)
    }

    fun replaceState(next: DspState) {
        _state.value = next
        scheduleSave(next)
    }

    private fun scheduleSave(snapshot: DspState) {
        if (!initialized) return
        saveJob?.cancel()
        saveJob = ioScope.launch {
            delay(320L)
            runCatching { prefs.saveState(snapshot) }
        }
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
        if (initialized) {
            ioScope.launch { runCatching { prefs.savePresets(next) } }
        }
    }

    fun mergeImportedPresets(imported: List<NamedDspPreset>) {
        if (imported.isEmpty()) return
        val existingNames = _presets.value.map { it.name.lowercase() }.toSet()
        val uniqueNew = imported.filter { it.name.lowercase() !in existingNames }
        if (uniqueNew.isNotEmpty()) {
            val next = uniqueNew + _presets.value
            _presets.value = next
            if (initialized) {
                ioScope.launch { runCatching { prefs.savePresets(next) } }
            }
        }
    }

    fun deletePreset(id: String) {
        val next = _presets.value.filterNot { it.id == id }
        _presets.value = next
        if (initialized) {
            ioScope.launch { runCatching { prefs.savePresets(next) } }
        }
    }

    fun updateStatus(transform: (DspEngineStatus) -> DspEngineStatus) {
        val prev = _status.value
        val next = transform(prev)
        if (next != prev) {
            _status.value = next
        }
    }

    fun publishFft(bins: FloatArray, sub: Float = -1f, vocal: Float = -1f, air: Float = -1f, peak: Float = -1f) {
        val now = System.currentTimeMillis()
        if (now - lastFftPublishMs < 55L) return
        lastFftPublishMs = now
        _fftBins.value = bins
        if (peak >= 0f) {
            _pcmPeakLevels.value = floatArrayOf(sub, vocal, air, peak)
        }
    }
}

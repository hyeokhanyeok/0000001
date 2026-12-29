package com.vibralab.dsp.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vibralab.dsp.audio.CABINET_TYPES
import com.vibralab.dsp.audio.DspRepository
import com.vibralab.dsp.audio.DspState
import com.vibralab.dsp.audio.ROOM_TYPES
import com.vibralab.dsp.audio.SURFACE_RESONANCE_GUIDE
import com.vibralab.dsp.audio.WOOFER_EFFECT_PRESETS
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Tab 1 — "Graves" (full web parity with generous mobile spacing).
 */
@Composable
fun WooferTabPanel(state: DspState) {
    var activeCategory by remember { mutableStateOf("super_woofer_loud") }
    val selectedPreset = WOOFER_EFFECT_PRESETS.firstOrNull { it.id == state.woofer.selectedEffectId }
        ?: WOOFER_EFFECT_PRESETS.first()
    val categoryEffects = WOOFER_EFFECT_PRESETS.filter { it.category == activeCategory }
    val rattleInfo = calculateWindowRattleZone(state.woofer.freqHz)

    Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
        // 1) 18 Procesadores Woofer para la Canción
        StudioCard(
            title = "18 Procesadores Woofer para la Canción",
            accent = StudioColors.Amber,
            badge = if (state.woofer.active) "ACTIVO" else "OFF",
            subtitle = "Los modos Super-Woofer Loud añaden armónicos para sonar potentes sin bajar la voz."
        ) {
            // Scrollable full-name category tabs (no truncation!)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .clip(RoundedCornerShape(10.dp))
                    .background(StudioColors.Bg)
                    .border(1.dp, StudioColors.Border, RoundedCornerShape(10.dp))
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf(
                    "subwoofer" to "Subwoofer (6)",
                    "super_woofer" to "Super-Woofer (6)",
                    "super_woofer_loud" to "Super-Woofer Loud (6)"
                ).forEach { (catId, label) ->
                    val sel = activeCategory == catId
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(7.dp))
                            .background(if (sel) StudioColors.Amber else Color.Transparent)
                            .clickable { activeCategory = catId }
                            .padding(horizontal = 14.dp, vertical = 9.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = label,
                            color = if (sel) Color(0xFF0B0D11) else StudioColors.Muted,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                    }
                }
            }

            Spacer(Modifier.height(14.dp))

            // Spacious 1-column preset cards
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                categoryEffects.forEach { preset ->
                    val isSel = state.woofer.active && preset.id == state.woofer.selectedEffectId
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (isSel) StudioColors.Amber.copy(alpha = 0.12f) else Color(0xFF0D1016))
                            .border(
                                1.dp,
                                if (isSel) StudioColors.Amber else StudioColors.Border,
                                RoundedCornerShape(10.dp)
                            )
                            .clickable {
                                DspRepository.updateState {
                                    it.copy(
                                        bypassed = false,
                                        woofer = it.woofer.copy(
                                            selectedEffectId = preset.id,
                                            active = true,
                                            freqHz = preset.freqHz,
                                            gainDb = preset.gainDb,
                                            harmonics = preset.harmonicRatio,
                                            drive = preset.drive,
                                            pulseHz = preset.pulseRateHz
                                        )
                                    )
                                }
                            }
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = preset.name,
                                color = if (isSel) StudioColors.Amber else StudioColors.Ink,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.weight(1f).padding(end = 8.dp)
                            )
                            Text(
                                text = "${preset.freqHz.toInt()} Hz",
                                color = if (isSel) StudioColors.Amber else StudioColors.Ink,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Text(
                            text = preset.description,
                            color = StudioColors.Muted,
                            fontSize = 11.sp,
                            lineHeight = 16.sp
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = preset.surfaceTag,
                                color = Color(0xFF9AA3B5),
                                fontFamily = FontFamily.Monospace,
                                fontSize = 10.sp
                            )
                            Text(
                                text = "Arm. ${(preset.harmonicRatio * 100).toInt()}%",
                                color = StudioColors.Amber,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 10.sp
                            )
                            if (preset.secondaryFreqHz != null) {
                                Text(
                                    text = "Sec. ${preset.secondaryFreqHz.toInt()} Hz",
                                    color = StudioColors.Cyan,
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 10.sp
                                )
                            }
                            Text(
                                text = "LP ${preset.lowpassHz.toInt()} Hz",
                                color = Color(0xFF7B8498),
                                fontFamily = FontFamily.Monospace,
                                fontSize = 10.sp
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(16.dp))

            // Selected Effect Live Deck
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xFF0D1016))
                    .border(1.dp, StudioColors.Border, RoundedCornerShape(10.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                        Text(
                            text = "${selectedPreset.name} · ${state.woofer.freqHz.toInt()} Hz (${freqToNoteLabel(state.woofer.freqHz)})",
                            color = StudioColors.Ink,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = "Zona física: ${rattleInfo.label} · ${(rattleInfo.intensity * 100).toInt()}%",
                            color = StudioColors.Muted,
                            fontSize = 11.sp
                        )
                    }
                    Button(
                        onClick = { DspRepository.updateState { it.copy(woofer = it.woofer.copy(active = !it.woofer.active)) } },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (state.woofer.active) StudioColors.Amber else Color(0xFF161A23)
                        ),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                        modifier = Modifier.height(38.dp)
                    ) {
                        Text(
                            text = if (state.woofer.active) "Activo" else "Activar",
                            color = if (state.woofer.active) Color(0xFF0B0D11) else StudioColors.Ink,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                // Technical specs row of selected preset
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    SpecChip("Onda", selectedPreset.waveform)
                    SpecChip("Q", String.format("%.1f", selectedPreset.q))
                    SpecChip("Lowpass", "${selectedPreset.lowpassHz.toInt()} Hz")
                    SpecChip("Decay", String.format("%.2fs", selectedPreset.decaySec))
                    if (selectedPreset.secondaryFreqHz != null) {
                        SpecChip("Sec.", "${selectedPreset.secondaryFreqHz.toInt()} Hz")
                    }
                }

                HorizontalDivider(color = StudioColors.Border)

                StudioNumericHzInput(
                    label = "Frecuencia exacta del Woofer (16 – 130 Hz)",
                    freqHz = state.woofer.freqHz,
                    minHz = 16f,
                    maxHz = 130f,
                    accent = StudioColors.Amber
                ) { hz ->
                    DspRepository.updateState { it.copy(woofer = it.woofer.copy(freqHz = hz, active = true)) }
                }

                StudioSliderRow(
                    label = "Frecuencia objetivo",
                    value = state.woofer.freqHz,
                    valueRange = 16f..130f,
                    readout = formatHz(state.woofer.freqHz),
                    accent = StudioColors.Amber,
                    defaultValue = selectedPreset.freqHz,
                    onReset = { DspRepository.updateState { it.copy(woofer = it.woofer.copy(freqHz = selectedPreset.freqHz)) } }
                ) { v ->
                    DspRepository.updateState { it.copy(woofer = it.woofer.copy(freqHz = v)) }
                }
                StudioSliderRow(
                    label = "Realce / Loudness",
                    value = state.woofer.gainDb,
                    valueRange = -6f..15f,
                    readout = formatSignedDb(state.woofer.gainDb),
                    accent = StudioColors.Amber,
                    defaultValue = selectedPreset.gainDb,
                    onReset = { DspRepository.updateState { it.copy(woofer = it.woofer.copy(gainDb = selectedPreset.gainDb)) } }
                ) { v ->
                    DspRepository.updateState { it.copy(woofer = it.woofer.copy(gainDb = v, active = v != 0f || it.woofer.active)) }
                }
                StudioSliderRow(
                    label = "Armónicos audibles",
                    value = state.woofer.harmonics * 100f,
                    valueRange = 0f..100f,
                    readout = "${(state.woofer.harmonics * 100f).toInt()}%",
                    accent = StudioColors.Amber,
                    defaultValue = selectedPreset.harmonicRatio * 100f,
                    onReset = { DspRepository.updateState { it.copy(woofer = it.woofer.copy(harmonics = selectedPreset.harmonicRatio)) } }
                ) { v ->
                    DspRepository.updateState { it.copy(woofer = it.woofer.copy(harmonics = v / 100f)) }
                }
                StudioSliderRow(
                    label = "Saturación / Drive",
                    value = state.woofer.drive * 100f,
                    valueRange = 0f..100f,
                    readout = "${(state.woofer.drive * 100f).toInt()}%",
                    accent = StudioColors.Amber,
                    defaultValue = selectedPreset.drive * 100f,
                    onReset = { DspRepository.updateState { it.copy(woofer = it.woofer.copy(drive = selectedPreset.drive)) } }
                ) { v ->
                    DspRepository.updateState { it.copy(woofer = it.woofer.copy(drive = v / 100f)) }
                }
                StudioSliderRow(
                    label = "Pulso dinámico LFO",
                    value = state.woofer.pulseHz,
                    valueRange = 0f..12f,
                    readout = if (state.woofer.pulseHz < 0.05f) "Fijo" else String.format("%.1f Hz", state.woofer.pulseHz),
                    accent = StudioColors.Amber,
                    defaultValue = selectedPreset.pulseRateHz,
                    onReset = { DspRepository.updateState { it.copy(woofer = it.woofer.copy(pulseHz = selectedPreset.pulseRateHz)) } }
                ) { v ->
                    DspRepository.updateState { it.copy(woofer = it.woofer.copy(pulseHz = v)) }
                }
            }
        }

        // 2) Sintonizador de Resonancia (EQ canción)
        StudioCard(
            title = "Sintonizador de Resonancia (EQ canción)",
            accent = StudioColors.Amber,
            badge = "${state.toneGen.freqHz.toInt()} Hz · ${freqToNoteLabel(state.toneGen.freqHz)}",
            subtitle = "Realza una frecuencia exacta (16 Hz – 12,000 Hz) sobre la canción para encontrar qué vibra."
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                StudioToggleRow(
                    label = "Activar Sintonizador",
                    subtitle = "Barrido logarítmico 16 Hz – 12,000 Hz con armónicos y LFO",
                    checked = state.toneGen.enabled,
                    accent = StudioColors.Amber
                ) { v ->
                    DspRepository.updateState { it.copy(toneGen = it.toneGen.copy(enabled = v)) }
                }

                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf("sine" to "Suave", "triangle" to "Media", "sawtooth" to "Agresiva", "square" to "Densa").forEach { (id, lbl) ->
                        FilterChip(
                            selected = state.toneGen.waveform == id,
                            onClick = { DspRepository.updateState { it.copy(toneGen = it.toneGen.copy(waveform = id)) } },
                            label = { Text(lbl, fontSize = 12.sp) }
                        )
                    }
                }

                StudioNumericHzInput(
                    label = "Hz exactos (16 – 12,000 Hz)",
                    freqHz = state.toneGen.freqHz,
                    minHz = 16f,
                    maxHz = 12000f,
                    accent = StudioColors.Amber
                ) { hz ->
                    DspRepository.updateState { it.copy(toneGen = it.toneGen.copy(freqHz = hz, enabled = true)) }
                }

                StudioSliderRow(
                    label = "Barrido de frecuencia en la canción",
                    value = logFreqToNorm(state.toneGen.freqHz, 16f, 12000f),
                    valueRange = 0f..1f,
                    readout = "${state.toneGen.freqHz.toInt()} Hz",
                    accent = StudioColors.Amber,
                    defaultValue = logFreqToNorm(36f, 16f, 12000f),
                    onReset = { DspRepository.updateState { it.copy(toneGen = it.toneGen.copy(freqHz = 36f)) } }
                ) { n ->
                    val hz = normToLogFreq(n, 16f, 12000f)
                    DspRepository.updateState { it.copy(toneGen = it.toneGen.copy(freqHz = hz)) }
                }

                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SURFACE_RESONANCE_GUIDE.take(6).forEach { item ->
                        FilterChip(
                            selected = abs(state.toneGen.freqHz - item.primaryHz) < 1f && state.toneGen.enabled,
                            onClick = { DspRepository.updateState { it.copy(toneGen = it.toneGen.copy(freqHz = item.primaryHz, enabled = true)) } },
                            label = { Text("${item.primaryHz.toInt()} Hz · ${item.surface.substringBefore(' ')}", fontSize = 11.sp) }
                        )
                    }
                }

                HorizontalDivider(color = StudioColors.Border)

                StudioSliderRow(
                    label = "Realce resonante",
                    value = state.toneGen.gainDb,
                    valueRange = -12f..16f,
                    readout = formatSignedDb(state.toneGen.gainDb),
                    accent = StudioColors.Amber,
                    defaultValue = 0f,
                    onReset = { DspRepository.updateState { it.copy(toneGen = it.toneGen.copy(gainDb = 0f)) } }
                ) { v -> DspRepository.updateState { it.copy(toneGen = it.toneGen.copy(gainDb = v)) } }

                StudioSliderRow(
                    label = "2do Armónico (x2)",
                    value = state.toneGen.harmonics2 * 100f,
                    valueRange = 0f..100f,
                    readout = "${(state.toneGen.harmonics2 * 100f).toInt()}%",
                    accent = StudioColors.Amber,
                    defaultValue = 0f,
                    onReset = { DspRepository.updateState { it.copy(toneGen = it.toneGen.copy(harmonics2 = 0f)) } }
                ) { v -> DspRepository.updateState { it.copy(toneGen = it.toneGen.copy(harmonics2 = v / 100f)) } }

                StudioSliderRow(
                    label = "3er Armónico (x3)",
                    value = state.toneGen.harmonics3 * 100f,
                    valueRange = 0f..100f,
                    readout = "${(state.toneGen.harmonics3 * 100f).toInt()}%",
                    accent = StudioColors.Amber,
                    defaultValue = 0f,
                    onReset = { DspRepository.updateState { it.copy(toneGen = it.toneGen.copy(harmonics3 = 0f)) } }
                ) { v -> DspRepository.updateState { it.copy(toneGen = it.toneGen.copy(harmonics3 = v / 100f)) } }

                StudioSliderRow(
                    label = "4to Armónico (x4)",
                    value = state.toneGen.harmonics4 * 100f,
                    valueRange = 0f..100f,
                    readout = "${(state.toneGen.harmonics4 * 100f).toInt()}%",
                    accent = StudioColors.Amber,
                    defaultValue = 0f,
                    onReset = { DspRepository.updateState { it.copy(toneGen = it.toneGen.copy(harmonics4 = 0f)) } }
                ) { v -> DspRepository.updateState { it.copy(toneGen = it.toneGen.copy(harmonics4 = v / 100f)) } }

                StudioSliderRow(
                    label = "Barrido LFO (Velocidad)",
                    value = state.toneGen.lfoRateHz,
                    valueRange = 0f..12f,
                    readout = String.format("%.1f Hz", state.toneGen.lfoRateHz),
                    accent = StudioColors.Amber,
                    defaultValue = 0f,
                    onReset = { DspRepository.updateState { it.copy(toneGen = it.toneGen.copy(lfoRateHz = 0f)) } }
                ) { v -> DspRepository.updateState { it.copy(toneGen = it.toneGen.copy(lfoRateHz = v)) } }

                StudioSliderRow(
                    label = "Profundidad LFO",
                    subtitle = "Intensidad de oscilación del realce resonante.",
                    value = state.toneGen.lfoDepth * 100f,
                    valueRange = 0f..100f,
                    readout = "${(state.toneGen.lfoDepth * 100f).toInt()}%",
                    accent = StudioColors.Amber,
                    defaultValue = 0f,
                    onReset = { DspRepository.updateState { it.copy(toneGen = it.toneGen.copy(lfoDepth = 0f)) } }
                ) { v -> DspRepository.updateState { it.copy(toneGen = it.toneGen.copy(lfoDepth = v / 100f)) } }

                StudioSliderRow(
                    label = "Desplazamiento x2",
                    value = state.toneGen.stereoDetuneHz,
                    valueRange = 0f..10f,
                    readout = String.format("%.1f Hz", state.toneGen.stereoDetuneHz),
                    accent = StudioColors.Amber,
                    defaultValue = 0f,
                    onReset = { DspRepository.updateState { it.copy(toneGen = it.toneGen.copy(stereoDetuneHz = 0f)) } }
                ) { v -> DspRepository.updateState { it.copy(toneGen = it.toneGen.copy(stereoDetuneHz = v)) } }
            }
        }

        // 3) Bass Maestro Anti-Bajada de Voz
        StudioCard(
            title = "Bass Maestro Anti-Bajada de Voz",
            accent = StudioColors.Cyan,
            subtitle = "Separa sub-graves, punch y voces para que el bajo pegue fuerte sin aplastar la mezcla."
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                StudioToggleRow(
                    label = "Compensar voz",
                    subtitle = "Evita que el subwoofer aplaste la voz",
                    checked = state.bass.antiDucking,
                    accent = StudioColors.Cyan
                ) { v ->
                    DspRepository.updateState { it.copy(bass = it.bass.copy(antiDucking = v)) }
                }

                // Full clear routing labels (never truncated!)
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(
                        Triple("parallel_protected", "Paralelo protegido", "La voz sigue intacta mientras el sub-grave empuja."),
                        Triple("crossover_clean", "Crossover limpio", "Separa bandas por frecuencia sin superposición."),
                        Triple("classic_ducking", "Clásico (con bombeo)", "Simula el limitador único que baja la voz al golpear el sub.")
                    ).forEach { (id, label, desc) ->
                        val sel = state.bass.routingMode == id
                        val tint = if (id == "classic_ducking") Color(0xFFFB7185) else StudioColors.Cyan
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (sel) tint.copy(alpha = 0.14f) else Color(0xFF0D1016))
                                .border(1.dp, if (sel) tint else StudioColors.Border, RoundedCornerShape(8.dp))
                                .clickable { DspRepository.updateState { it.copy(bass = it.bass.copy(routingMode = id)) } }
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(label, color = if (sel) tint else StudioColors.Ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            Text(desc, color = StudioColors.Muted, fontSize = 11.sp)
                        }
                    }
                }

                HorizontalDivider(color = StudioColors.Border)

                StudioSliderRow("Sub-Low (20–60 Hz)", state.bass.subLowDb, -12f..15f, formatSignedDb(state.bass.subLowDb), StudioColors.Amber, defaultValue = 0f, onReset = { DspRepository.updateState { it.copy(bass = it.bass.copy(subLowDb = 0f)) } }) { v ->
                    DspRepository.updateState { it.copy(bass = it.bass.copy(subLowDb = v)) }
                }
                StudioSliderRow("Low Punch (60–120 Hz)", state.bass.lowPunchDb, -12f..12f, formatSignedDb(state.bass.lowPunchDb), StudioColors.Amber, defaultValue = 0f, onReset = { DspRepository.updateState { it.copy(bass = it.bass.copy(lowPunchDb = 0f)) } }) { v ->
                    DspRepository.updateState { it.copy(bass = it.bass.copy(lowPunchDb = v)) }
                }
                StudioSliderRow("Upper Bass (120–250 Hz)", state.bass.upperBassDb, -12f..12f, formatSignedDb(state.bass.upperBassDb), StudioColors.Amber, defaultValue = 0f, onReset = { DspRepository.updateState { it.copy(bass = it.bass.copy(upperBassDb = 0f)) } }) { v ->
                    DspRepository.updateState { it.copy(bass = it.bass.copy(upperBassDb = v)) }
                }
                StudioSliderRow("Crossover separación", state.bass.crossoverHz, 60f..220f, formatHz(state.bass.crossoverHz), StudioColors.Amber, defaultValue = 115f, onReset = { DspRepository.updateState { it.copy(bass = it.bass.copy(crossoverHz = 115f)) } }) { v ->
                    DspRepository.updateState { it.copy(bass = it.bass.copy(crossoverHz = v)) }
                }
                StudioSliderRow("Exciter armónico sub", state.bass.harmonics * 100f, 0f..100f, "${(state.bass.harmonics * 100f).toInt()}%", StudioColors.Amber, defaultValue = 0f, onReset = { DspRepository.updateState { it.copy(bass = it.bass.copy(harmonics = 0f)) } }) { v ->
                    DspRepository.updateState { it.copy(bass = it.bass.copy(harmonics = v / 100f)) }
                }
                StudioSliderRow("Calor / Saturación", state.bass.wooferDrive * 100f, 0f..100f, "${(state.bass.wooferDrive * 100f).toInt()}%", StudioColors.Amber, defaultValue = 0f, onReset = { DspRepository.updateState { it.copy(bass = it.bass.copy(wooferDrive = 0f)) } }) { v ->
                    DspRepository.updateState { it.copy(bass = it.bass.copy(wooferDrive = v / 100f)) }
                }
                StudioSliderRow("Compresor solo Sub", state.bass.subCompressorDb, 0f..18f, formatSignedDb(state.bass.subCompressorDb), StudioColors.Amber, defaultValue = 0f, onReset = { DspRepository.updateState { it.copy(bass = it.bass.copy(subCompressorDb = 0f)) } }) { v ->
                    DspRepository.updateState { it.copy(bass = it.bass.copy(subCompressorDb = v)) }
                }
                StudioSliderRow("Empuje Woofer extra", state.bass.makeupBoostDb, 0f..12f, formatSignedDb(state.bass.makeupBoostDb), StudioColors.Amber, defaultValue = 0f, onReset = { DspRepository.updateState { it.copy(bass = it.bass.copy(makeupBoostDb = 0f)) } }) { v ->
                    DspRepository.updateState { it.copy(bass = it.bass.copy(makeupBoostDb = v)) }
                }
            }
        }

        // 4) Tremor (Pulso en bajos de la canción)
        StudioCard(
            title = "Tremor (Pulso en bajos de la canción)",
            accent = StudioColors.Amber,
            badge = if (state.tremor.enabled) "ACTIVO" else "OFF",
            subtitle = "Modulación LFO y retumbo estructural aplicados sobre las bajas frecuencias."
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                StudioToggleRow("Activar Tremor", "Modulación LFO en bajas frecuencias", state.tremor.enabled, StudioColors.Amber) { v ->
                    DspRepository.updateState { it.copy(tremor = it.tremor.copy(enabled = v)) }
                }
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    listOf("sine" to "Seno", "square" to "Pulso", "sawtooth" to "Rampa", "seismic" to "Sísmico").forEach { (id, lbl) ->
                        val sel = state.tremor.waveform == id
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (sel) Color(0xFF232834) else StudioColors.Bg)
                                .border(1.dp, if (sel) StudioColors.Amber else StudioColors.Border, RoundedCornerShape(8.dp))
                                .clickable { DspRepository.updateState { it.copy(tremor = it.tremor.copy(waveform = id)) } }
                                .padding(horizontal = 16.dp, vertical = 9.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(lbl, color = if (sel) StudioColors.Amber else StudioColors.Muted, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                        }
                    }
                }
                StudioSliderRow("Velocidad de temblor", state.tremor.rateHz, 0f..24f, String.format("%.1f Hz", state.tremor.rateHz), StudioColors.Amber, defaultValue = 0f, onReset = { DspRepository.updateState { it.copy(tremor = it.tremor.copy(rateHz = 0f)) } }) { v ->
                    DspRepository.updateState { it.copy(tremor = it.tremor.copy(rateHz = v)) }
                }
                StudioSliderRow("Profundidad", state.tremor.depth * 100f, 0f..100f, "${(state.tremor.depth * 100f).toInt()}%", StudioColors.Amber, defaultValue = 0f, onReset = { DspRepository.updateState { it.copy(tremor = it.tremor.copy(depth = 0f)) } }) { v ->
                    DspRepository.updateState { it.copy(tremor = it.tremor.copy(depth = v / 100f)) }
                }
                StudioSliderRow("Ondulación estéreo", state.tremor.phaseSpreadDeg, 0f..180f, "${state.tremor.phaseSpreadDeg.toInt()}°", StudioColors.Amber, defaultValue = 0f, onReset = { DspRepository.updateState { it.copy(tremor = it.tremor.copy(phaseSpreadDeg = 0f)) } }) { v ->
                    DspRepository.updateState { it.copy(tremor = it.tremor.copy(phaseSpreadDeg = v)) }
                }
                StudioSliderRow("Frecuencia de piso", state.tremor.rumbleFreqHz, 18f..90f, formatHz(state.tremor.rumbleFreqHz), StudioColors.Amber, defaultValue = 34f, onReset = { DspRepository.updateState { it.copy(tremor = it.tremor.copy(rumbleFreqHz = 34f)) } }) { v ->
                    DspRepository.updateState { it.copy(tremor = it.tremor.copy(rumbleFreqHz = v)) }
                }
                StudioSliderRow("Nivel Retumbo (Rumble)", state.tremor.rumbleLevel * 100f, 0f..100f, "${(state.tremor.rumbleLevel * 100f).toInt()}%", StudioColors.Amber, defaultValue = 0f, onReset = { DspRepository.updateState { it.copy(tremor = it.tremor.copy(rumbleLevel = 0f)) } }) { v ->
                    DspRepository.updateState { it.copy(tremor = it.tremor.copy(rumbleLevel = v / 100f)) }
                }
            }
        }

        // 5) Caja Acústica / Resonador (6 Modelos with full descriptions!)
        StudioCard(
            title = "Caja Acústica / Resonador (6 Modelos)",
            accent = StudioColors.Amber,
            badge = if (state.cabinet.enabled) "ACTIVA" else "OFF",
            subtitle = "Modela la resonancia acústica del gabinete o puerto Bass Reflex."
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                StudioToggleRow("Activar Caja Acústica", "Resonancia acústica de gabinete/puerto", state.cabinet.enabled, StudioColors.Amber) { v ->
                    DspRepository.updateState { it.copy(cabinet = it.cabinet.copy(enabled = v)) }
                }

                // Spacious 1-column cabinet model cards with descriptions
                CABINET_TYPES.forEach { ct ->
                    val sel = state.cabinet.type == ct.id
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (sel) StudioColors.Amber.copy(alpha = 0.12f) else Color(0xFF0D1016))
                            .border(1.dp, if (sel) StudioColors.Amber else StudioColors.Border, RoundedCornerShape(10.dp))
                            .clickable {
                                DspRepository.updateState {
                                    it.copy(cabinet = it.cabinet.copy(enabled = true, type = ct.id, tuningHz = ct.defaultTune, resonanceQ = ct.q))
                                }
                            }
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(ct.label, color = if (sel) StudioColors.Amber else StudioColors.Ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            Text("${ct.defaultTune.toInt()} Hz · Q ${ct.q}", color = StudioColors.Muted, fontFamily = FontFamily.Monospace, fontSize = 11.sp)
                        }
                        Text(ct.desc, color = StudioColors.Muted, fontSize = 11.sp, lineHeight = 16.sp)
                    }
                }

                HorizontalDivider(color = StudioColors.Border)

                StudioSliderRow("Sintonía de puerto", state.cabinet.tuningHz, 22f..110f, formatHz(state.cabinet.tuningHz), StudioColors.Amber, defaultValue = 38f, onReset = { DspRepository.updateState { it.copy(cabinet = it.cabinet.copy(tuningHz = 38f)) } }) { v ->
                    DspRepository.updateState { it.copy(cabinet = it.cabinet.copy(tuningHz = v)) }
                }
                StudioSliderRow("Resonancia (Q)", state.cabinet.resonanceQ, 0.7f..10f, String.format("%.1f", state.cabinet.resonanceQ), StudioColors.Amber, defaultValue = 0.7f, onReset = { DspRepository.updateState { it.copy(cabinet = it.cabinet.copy(resonanceQ = 0.7f)) } }) { v ->
                    DspRepository.updateState { it.copy(cabinet = it.cabinet.copy(resonanceQ = v)) }
                }
                StudioSliderRow("Amortiguamiento", state.cabinet.damping * 100f, 0f..100f, "${(state.cabinet.damping * 100f).toInt()}%", StudioColors.Amber, defaultValue = 0f, onReset = { DspRepository.updateState { it.copy(cabinet = it.cabinet.copy(damping = 0f)) } }) { v ->
                    DspRepository.updateState { it.copy(cabinet = it.cabinet.copy(damping = v / 100f)) }
                }
                StudioSliderRow("Resonancia madera", state.cabinet.woodColor * 100f, 0f..100f, "${(state.cabinet.woodColor * 100f).toInt()}%", StudioColors.Amber, defaultValue = 0f, onReset = { DspRepository.updateState { it.copy(cabinet = it.cabinet.copy(woodColor = 0f)) } }) { v ->
                    DspRepository.updateState { it.copy(cabinet = it.cabinet.copy(woodColor = v / 100f)) }
                }
                StudioSliderRow("Presión de aire", state.cabinet.airPressure * 100f, 0f..100f, "${(state.cabinet.airPressure * 100f).toInt()}%", StudioColors.Amber, defaultValue = 0f, onReset = { DspRepository.updateState { it.copy(cabinet = it.cabinet.copy(airPressure = 0f)) } }) { v ->
                    DspRepository.updateState { it.copy(cabinet = it.cabinet.copy(airPressure = v / 100f)) }
                }
            }
        }

        // 6) Servicio nativo persistente card
        StudioCard(title = "Servicio Nativo Android", accent = StudioColors.Emerald) {
            StudioToggleRow(
                label = "Iniciar al encender el teléfono",
                subtitle = "Mantiene el motor nativo DSP activo en segundo plano tras reiniciar.",
                checked = state.autoStartOnBoot,
                accent = StudioColors.Emerald
            ) { v ->
                DspRepository.updateState { it.copy(autoStartOnBoot = v) }
            }
        }
    }
}

@Composable
private fun SpecChip(label: String, value: String) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(Color(0xFF161A23))
            .border(1.dp, StudioColors.Border, RoundedCornerShape(6.dp))
            .padding(horizontal = 8.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, color = StudioColors.Muted, fontSize = 10.sp)
        Text(value, color = StudioColors.Ink, fontFamily = FontFamily.Monospace, fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
    }
}

/**
 * Tab 2 — "Espacio" (spacious 296dp touch radar, 10 spatial sliders, 6 acoustic room cards).
 */
@Composable
fun SurroundTabPanel(state: DspState) {
    val s = state.surround

    Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
        // 1) Interactive 3D Polar Field Radar
        StudioCard(
            title = "Campo Surround 3D",
            accent = StudioColors.Amber,
            badge = "${s.azimuthDeg.toInt()}° · ${(s.distance * 100).toInt()}%",
            subtitle = "Arrastra el punto ámbar para mover la fuente sonora alrededor de tus oídos o la habitación."
        ) {
            fun updateFromTouch(pos: Offset, size: androidx.compose.ui.unit.IntSize) {
                val cx = size.width / 2f
                val cy = size.height / 2f
                val dx = pos.x - cx
                val dy = pos.y - cy
                val maxR = min(size.width, size.height) * 0.37f
                val dist = (sqrt(dx * dx + dy * dy) / maxR).coerceIn(0f, 1f)
                val angleDeg = (atan2(dy.toDouble(), dx.toDouble()) * 180.0 / PI + 90.0).toFloat()
                val normAz = if (angleDeg > 180f) angleDeg - 360f else angleDeg
                DspRepository.updateState {
                    it.copy(surround = it.surround.copy(azimuthDeg = normAz.roundToInt().toFloat(), distance = dist))
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(296.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color(0xFF0D1016))
                    .border(1.dp, StudioColors.Border, RoundedCornerShape(12.dp))
                    .pointerInput(Unit) {
                        detectTapGestures { offset -> updateFromTouch(offset, size) }
                    }
                    .pointerInput(Unit) {
                        detectDragGestures { change, _ ->
                            change.consume()
                            updateFromTouch(change.position, size)
                        }
                    }
            ) {
                Canvas(modifier = Modifier.fillMaxWidth().height(296.dp)) {
                    val cx = size.width / 2f
                    val cy = size.height / 2f
                    val maxR = min(size.width, size.height) * 0.37f

                    for (i in 1..4) {
                        drawCircle(
                            color = Color.White.copy(alpha = 0.08f),
                            radius = maxR * i / 4f,
                            center = Offset(cx, cy),
                            style = Stroke(width = 1.dp.toPx())
                        )
                    }
                    drawLine(Color.White.copy(alpha = 0.08f), Offset(cx - maxR, cy), Offset(cx + maxR, cy), 1.dp.toPx())
                    drawLine(Color.White.copy(alpha = 0.08f), Offset(cx, cy - maxR), Offset(cx, cy + maxR), 1.dp.toPx())

                    // Listener head at center
                    drawCircle(Color(0xFF232834), 11.dp.toPx(), Offset(cx, cy))
                    drawCircle(StudioColors.Cyan, 11.dp.toPx(), Offset(cx, cy), style = Stroke(2.dp.toPx()))

                    // Source position
                    val angleRad = (s.azimuthDeg - 90f) * PI / 180.0
                    val distR = s.distance.coerceIn(0f, 1f) * maxR
                    val sx = cx + cos(angleRad).toFloat() * distR
                    val sy = cy + sin(angleRad).toFloat() * distR

                    // Beam line
                    drawLine(StudioColors.Amber.copy(alpha = 0.45f), Offset(cx, cy), Offset(sx, sy), 2.dp.toPx())

                    // Stereo width arc
                    if (distR > 8f) {
                        val spreadDeg = (s.width / 200f) * 62f
                        drawArc(
                            color = StudioColors.Cyan.copy(alpha = 0.55f),
                            startAngle = s.azimuthDeg - 90f - spreadDeg / 2f,
                            sweepAngle = spreadDeg,
                            useCenter = false,
                            topLeft = Offset(cx - distR, cy - distR),
                            size = Size(distR * 2f, distR * 2f),
                            style = Stroke(2.5.dp.toPx())
                        )
                    }

                    // Source puck
                    drawCircle(StudioColors.Amber, 10.dp.toPx(), Offset(sx, sy))
                    drawCircle(Color(0xFF0B0D11), 10.dp.toPx(), Offset(sx, sy), style = Stroke(2.dp.toPx()))
                }
                Text("FRENTE", color = StudioColors.Muted, fontFamily = FontFamily.Monospace, fontSize = 11.sp, modifier = Modifier.align(Alignment.TopCenter).padding(top = 12.dp))
                Text("ATRÁS", color = StudioColors.Muted, fontFamily = FontFamily.Monospace, fontSize = 11.sp, modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 12.dp))
                Text("I", color = StudioColors.Muted, fontFamily = FontFamily.Monospace, fontSize = 11.sp, modifier = Modifier.align(Alignment.CenterStart).padding(start = 16.dp))
                Text("D", color = StudioColors.Muted, fontFamily = FontFamily.Monospace, fontSize = 11.sp, modifier = Modifier.align(Alignment.CenterEnd).padding(end = 16.dp))
            }

            Spacer(Modifier.height(14.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedButton(
                    onClick = {
                        DspRepository.updateState {
                            it.copy(surround = it.surround.copy(azimuthDeg = 0f, distance = 0f, elevationDeg = 0f))
                        }
                    },
                    modifier = Modifier.weight(1f).height(42.dp)
                ) {
                    Text("Centrar fuente", color = StudioColors.Ink, fontSize = 12.sp)
                }
                Button(
                    onClick = { DspRepository.updateState { it.copy(surround = it.surround.copy(orbitEnabled = !it.surround.orbitEnabled)) } },
                    colors = ButtonDefaults.buttonColors(containerColor = if (s.orbitEnabled) StudioColors.Amber else Color(0xFF161A23)),
                    modifier = Modifier.weight(1f).height(42.dp)
                ) {
                    Text(
                        text = if (s.orbitEnabled) "Órbita activa" else "Órbita 360°",
                        color = if (s.orbitEnabled) Color(0xFF0B0D11) else StudioColors.Ink,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        // 2) Spatial Parameters
        StudioCard(
            title = "Ajustes Espaciales y Profundidad",
            accent = StudioColors.Cyan,
            subtitle = "Controla amplitud estéreo, giro, elevación, retardo Haas, crossfeed y brillo."
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                StudioSliderRow("Anchura estéreo (M/S)", s.width, 0f..200f, "${s.width.toInt()}%", StudioColors.Cyan, defaultValue = 100f, onReset = { DspRepository.updateState { it.copy(surround = it.surround.copy(width = 100f)) } }) { v ->
                    DspRepository.updateState { it.copy(surround = it.surround.copy(width = v)) }
                }
                StudioSliderRow("Azimut (Giro horizontal)", s.azimuthDeg, -180f..180f, "${s.azimuthDeg.toInt()}°", StudioColors.Cyan, defaultValue = 0f, onReset = { DspRepository.updateState { it.copy(surround = it.surround.copy(azimuthDeg = 0f)) } }) { v ->
                    DspRepository.updateState { it.copy(surround = it.surround.copy(azimuthDeg = v)) }
                }
                StudioSliderRow("Elevación / Altura", s.elevationDeg, -45f..90f, "${s.elevationDeg.toInt()}°", StudioColors.Cyan, defaultValue = 0f, onReset = { DspRepository.updateState { it.copy(surround = it.surround.copy(elevationDeg = 0f)) } }) { v ->
                    DspRepository.updateState { it.copy(surround = it.surround.copy(elevationDeg = v)) }
                }
                StudioSliderRow("Distancia de sala", s.distance * 100f, 0f..100f, "${(s.distance * 100f).toInt()}%", StudioColors.Cyan, defaultValue = 0f, onReset = { DspRepository.updateState { it.copy(surround = it.surround.copy(distance = 0f)) } }) { v ->
                    DspRepository.updateState { it.copy(surround = it.surround.copy(distance = v / 100f)) }
                }
                StudioSliderRow("Velocidad órbita LFO", s.orbitRateHz, 0f..2f, String.format("%.2f Hz", s.orbitRateHz), StudioColors.Cyan, defaultValue = 0f, onReset = { DspRepository.updateState { it.copy(surround = it.surround.copy(orbitRateHz = 0f)) } }) { v ->
                    DspRepository.updateState { it.copy(surround = it.surround.copy(orbitRateHz = v)) }
                }
                StudioSliderRow("Efecto Haas (Retardo L/R)", s.haasDelayMs, 0f..35f, String.format("%.1f ms", s.haasDelayMs), StudioColors.Cyan, defaultValue = 0f, onReset = { DspRepository.updateState { it.copy(surround = it.surround.copy(haasDelayMs = 0f)) } }) { v ->
                    DspRepository.updateState { it.copy(surround = it.surround.copy(haasDelayMs = v)) }
                }
                StudioSliderRow("Mezcla de Reverb", s.reverbMix * 100f, 0f..100f, "${(s.reverbMix * 100f).toInt()}%", StudioColors.Cyan, defaultValue = 0f, onReset = { DspRepository.updateState { it.copy(surround = it.surround.copy(reverbMix = 0f)) } }) { v ->
                    DspRepository.updateState { it.copy(surround = it.surround.copy(reverbMix = v / 100f)) }
                }
                StudioSliderRow("Crossfeed (Audífonos)", s.crossfeed * 100f, 0f..100f, "${(s.crossfeed * 100f).toInt()}%", StudioColors.Cyan, defaultValue = 0f, onReset = { DspRepository.updateState { it.copy(surround = it.surround.copy(crossfeed = 0f)) } }) { v ->
                    DspRepository.updateState { it.copy(surround = it.surround.copy(crossfeed = v / 100f)) }
                }
                StudioSliderRow("Brillo de aire espacial", s.airBrightnessDb, -6f..12f, formatSignedDb(s.airBrightnessDb), StudioColors.Cyan, defaultValue = 0f, onReset = { DspRepository.updateState { it.copy(surround = it.surround.copy(airBrightnessDb = 0f)) } }) { v ->
                    DspRepository.updateState { it.copy(surround = it.surround.copy(airBrightnessDb = v)) }
                }
                StudioSliderRow("Balance Izquierda / Derecha", s.balance * 100f, -100f..100f, "${(s.balance * 100f).toInt()}%", StudioColors.Cyan, defaultValue = 0f, onReset = { DspRepository.updateState { it.copy(surround = it.surround.copy(balance = 0f)) } }) { v ->
                    DspRepository.updateState { it.copy(surround = it.surround.copy(balance = v / 100f)) }
                }
            }
        }

        // 3) 6 Acoustic Rooms
        StudioCard(
            title = "Sala Acústica (Respuesta al impulso)",
            accent = StudioColors.Amber,
            subtitle = "Elige el espacio físico donde se proyecta la reverb y el timbre de sala."
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                ROOM_TYPES.chunked(2).forEach { pair ->
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        pair.forEach { room ->
                            val sel = s.roomType == room.id
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (sel) StudioColors.Amber.copy(alpha = 0.14f) else Color(0xFF0D1016))
                                    .border(1.dp, if (sel) StudioColors.Amber else StudioColors.Border, RoundedCornerShape(10.dp))
                                    .clickable { DspRepository.updateState { it.copy(surround = it.surround.copy(roomType = room.id)) } }
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(room.label, color = if (sel) StudioColors.Amber else StudioColors.Ink, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                                Text("${room.size} · ${room.decaySec}s", color = StudioColors.Muted, fontFamily = FontFamily.Monospace, fontSize = 11.sp)
                            }
                        }
                        if (pair.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }
        }
    }
}

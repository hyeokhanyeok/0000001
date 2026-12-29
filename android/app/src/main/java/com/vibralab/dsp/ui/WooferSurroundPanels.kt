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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vibralab.dsp.audio.CABINET_TYPES
import com.vibralab.dsp.audio.DspRepository
import com.vibralab.dsp.audio.DspState
import com.vibralab.dsp.audio.ROOM_TYPES
import com.vibralab.dsp.audio.SURFACE_RESONANCE_GUIDE
import com.vibralab.dsp.audio.WOOFER_EFFECT_PRESETS
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Tab 1 — "Graves" (100% parity with web WooferPanel.tsx:
 * 18 Woofer processors with 3 category tabs + 6 cards,
 * Sintonizador de Resonancia with log sweep 16–12kHz & 6 surface chips,
 * Bass Maestro Anti-Bajada de Voz,
 * Tremor,
 * Caja Acústica / Resonador).
 */
@Composable
fun WooferTabPanel(state: DspState) {
    var activeCategory by remember { mutableStateOf("super_woofer_loud") }
    val selectedPreset = WOOFER_EFFECT_PRESETS.firstOrNull { it.id == state.woofer.selectedEffectId }
        ?: WOOFER_EFFECT_PRESETS.first()
    val categoryEffects = WOOFER_EFFECT_PRESETS.filter { it.category == activeCategory }
    val rattleInfo = calculateWindowRattleZone(state.woofer.freqHz)

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // 1) 18 Procesadores Woofer para la Canción
        StudioCard(
            title = "18 Procesadores Woofer para la Canción",
            accent = StudioColors.Amber,
            badge = if (state.woofer.active) "ACTIVO" else "OFF"
        ) {
            Text(
                text = "Los modos Super-Woofer Loud añaden armónicos para sonar potentes sin bajar la voz.",
                color = StudioColors.Muted,
                fontSize = 11.sp
            )
            Spacer(Modifier.height(6.dp))

            // 3 Category tabs matching web WooferPanel
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(StudioColors.Bg)
                    .border(1.dp, StudioColors.Border, RoundedCornerShape(8.dp))
                    .padding(3.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                listOf(
                    "subwoofer" to "Subwoofer (6)",
                    "super_woofer" to "Super (6)",
                    "super_woofer_loud" to "Loud (6)"
                ).forEach { (catId, label) ->
                    val sel = activeCategory == catId
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (sel) StudioColors.Amber else Color.Transparent)
                            .clickable { activeCategory = catId }
                            .padding(vertical = 7.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = label,
                            color = if (sel) Color(0xFF0B0D11) else StudioColors.Muted,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1
                        )
                    }
                }
            }

            Spacer(Modifier.height(8.dp))

            // 6 Effect Cards in 2-column grid for phone clarity
            categoryEffects.chunked(2).forEach { pair ->
                Row(
                    modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    pair.forEach { preset ->
                        val isSel = state.woofer.active && preset.id == state.woofer.selectedEffectId
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (isSel) StudioColors.Amber.copy(alpha = 0.12f) else Color(0xFF0D1016))
                                .border(
                                    1.dp,
                                    if (isSel) StudioColors.Amber else StudioColors.Border,
                                    RoundedCornerShape(8.dp)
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
                                .padding(10.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = preset.name,
                                    color = if (isSel) StudioColors.Amber else StudioColors.Ink,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Text(
                                    text = "${preset.freqHz.toInt()} Hz",
                                    color = StudioColors.Muted,
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 10.sp
                                )
                            }
                            Text(
                                text = preset.description,
                                color = StudioColors.Muted,
                                fontSize = 9.sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = "${preset.surfaceTag} · Arm. ${(preset.harmonicRatio * 100).toInt()}%",
                                color = Color(0xFF7B8498),
                                fontFamily = FontFamily.Monospace,
                                fontSize = 9.sp,
                                maxLines = 1
                            )
                        }
                    }
                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                }
            }

            // Selected Effect Live Deck
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0xFF0D1016))
                    .border(1.dp, StudioColors.Border, RoundedCornerShape(8.dp))
                    .padding(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${selectedPreset.name} · ${state.woofer.freqHz.toInt()} Hz (${freqToNoteLabel(state.woofer.freqHz)})",
                            color = StudioColors.Ink,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Zona física: ${rattleInfo.label} · ${(rattleInfo.intensity * 100).toInt()}%",
                            color = StudioColors.Muted,
                            fontSize = 10.sp
                        )
                    }
                    Button(
                        onClick = { DspRepository.updateState { it.copy(woofer = it.woofer.copy(active = !it.woofer.active)) } },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (state.woofer.active) StudioColors.Amber else Color(0xFF161A23)
                        ),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier.height(32.dp)
                    ) {
                        Text(
                            text = if (state.woofer.active) "Activo" else "Activar",
                            color = if (state.woofer.active) Color(0xFF0B0D11) else StudioColors.Ink,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
                StudioSliderRow("Frecuencia objetivo", state.woofer.freqHz, 16f..130f, formatHz(state.woofer.freqHz), StudioColors.Amber) { v ->
                    DspRepository.updateState { it.copy(woofer = it.woofer.copy(freqHz = v)) }
                }
                StudioSliderRow("Realce / Loudness", state.woofer.gainDb, -6f..15f, formatSignedDb(state.woofer.gainDb), StudioColors.Amber) { v ->
                    DspRepository.updateState { it.copy(woofer = it.woofer.copy(gainDb = v, active = v != 0f || it.woofer.active)) }
                }
                StudioSliderRow("Armónicos audibles", state.woofer.harmonics * 100f, 0f..100f, "${(state.woofer.harmonics * 100f).toInt()}%", StudioColors.Amber) { v ->
                    DspRepository.updateState { it.copy(woofer = it.woofer.copy(harmonics = v / 100f)) }
                }
                StudioSliderRow("Saturación / Drive", state.woofer.drive * 100f, 0f..100f, "${(state.woofer.drive * 100f).toInt()}%", StudioColors.Amber) { v ->
                    DspRepository.updateState { it.copy(woofer = it.woofer.copy(drive = v / 100f)) }
                }
                StudioSliderRow(
                    "Pulso dinámico LFO",
                    state.woofer.pulseHz,
                    0f..12f,
                    if (state.woofer.pulseHz < 0.05f) "Fijo" else String.format("%.1f Hz", state.woofer.pulseHz),
                    StudioColors.Amber
                ) { v ->
                    DspRepository.updateState { it.copy(woofer = it.woofer.copy(pulseHz = v)) }
                }
            }
        }

        // 2) Sintonizador de Resonancia (EQ canción)
        StudioCard(
            title = "Sintonizador de Resonancia (EQ canción)",
            accent = StudioColors.Amber,
            badge = "${state.toneGen.freqHz.toInt()} Hz · ${freqToNoteLabel(state.toneGen.freqHz)}"
        ) {
            StudioToggleRow("Activar Sintonizador", "Barrido logarítmico 16 Hz – 12,000 Hz", state.toneGen.enabled, StudioColors.Amber) { v ->
                DspRepository.updateState { it.copy(toneGen = it.toneGen.copy(enabled = v)) }
            }
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf("sine" to "Suave", "triangle" to "Media", "sawtooth" to "Agresiva", "square" to "Densa").forEach { (id, lbl) ->
                    FilterChip(
                        selected = state.toneGen.waveform == id,
                        onClick = { DspRepository.updateState { it.copy(toneGen = it.toneGen.copy(waveform = id)) } },
                        label = { Text(lbl, fontSize = 10.sp) }
                    )
                }
            }
            StudioSliderRow(
                label = "Barrido de frecuencia en la canción",
                value = logFreqToNorm(state.toneGen.freqHz, 16f, 12000f),
                valueRange = 0f..1f,
                readout = "${state.toneGen.freqHz.toInt()} Hz",
                accent = StudioColors.Amber
            ) { n ->
                val hz = normToLogFreq(n, 16f, 12000f)
                DspRepository.updateState { it.copy(toneGen = it.toneGen.copy(freqHz = hz)) }
            }
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                SURFACE_RESONANCE_GUIDE.take(6).forEach { item ->
                    FilterChip(
                        selected = kotlin.math.abs(state.toneGen.freqHz - item.primaryHz) < 1f && state.toneGen.enabled,
                        onClick = { DspRepository.updateState { it.copy(toneGen = it.toneGen.copy(freqHz = item.primaryHz, enabled = true)) } },
                        label = { Text("${item.primaryHz.toInt()} Hz · ${item.surface.substringBefore(' ')}", fontSize = 10.sp) }
                    )
                }
            }
            Spacer(Modifier.height(4.dp))
            StudioSliderRow("Realce resonante", state.toneGen.gainDb, -12f..16f, formatSignedDb(state.toneGen.gainDb), StudioColors.Amber) { v ->
                DspRepository.updateState { it.copy(toneGen = it.toneGen.copy(gainDb = v)) }
            }
            StudioSliderRow("2do Armónico (x2)", state.toneGen.harmonics2 * 100f, 0f..100f, "${(state.toneGen.harmonics2 * 100f).toInt()}%", StudioColors.Amber) { v ->
                DspRepository.updateState { it.copy(toneGen = it.toneGen.copy(harmonics2 = v / 100f)) }
            }
            StudioSliderRow("3er Armónico (x3)", state.toneGen.harmonics3 * 100f, 0f..100f, "${(state.toneGen.harmonics3 * 100f).toInt()}%", StudioColors.Amber) { v ->
                DspRepository.updateState { it.copy(toneGen = it.toneGen.copy(harmonics3 = v / 100f)) }
            }
            StudioSliderRow("4to Armónico (x4)", state.toneGen.harmonics4 * 100f, 0f..100f, "${(state.toneGen.harmonics4 * 100f).toInt()}%", StudioColors.Amber) { v ->
                DspRepository.updateState { it.copy(toneGen = it.toneGen.copy(harmonics4 = v / 100f)) }
            }
            StudioSliderRow("Barrido LFO", state.toneGen.lfoRateHz, 0f..12f, String.format("%.1f Hz", state.toneGen.lfoRateHz), StudioColors.Amber) { v ->
                DspRepository.updateState { it.copy(toneGen = it.toneGen.copy(lfoRateHz = v)) }
            }
            StudioSliderRow("Desplazamiento x2", state.toneGen.stereoDetuneHz, 0f..10f, String.format("%.1f Hz", state.toneGen.stereoDetuneHz), StudioColors.Amber) { v ->
                DspRepository.updateState { it.copy(toneGen = it.toneGen.copy(stereoDetuneHz = v)) }
            }
        }

        // 3) Bass Maestro Anti-Bajada de Voz
        StudioCard(title = "Bass Maestro Anti-Bajada de Voz", accent = StudioColors.Cyan) {
            StudioToggleRow("Compensar voz", "Evita que el subwoofer aplaste la voz", state.bass.antiDucking, StudioColors.Cyan) { v ->
                DspRepository.updateState { it.copy(bass = it.bass.copy(antiDucking = v)) }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                listOf(
                    "parallel_protected" to "Paralelo",
                    "crossover_clean" to "Crossover",
                    "classic_ducking" to "Con bombeo"
                ).forEach { (id, label) ->
                    val sel = state.bass.routingMode == id
                    val tint = if (id == "classic_ducking") Color(0xFFFB7185) else StudioColors.Cyan
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (sel) tint.copy(alpha = 0.2f) else StudioColors.Bg)
                            .border(1.dp, if (sel) tint else StudioColors.Border, RoundedCornerShape(6.dp))
                            .clickable { DspRepository.updateState { it.copy(bass = it.bass.copy(routingMode = id)) } }
                            .padding(vertical = 7.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(label, color = if (sel) tint else StudioColors.Muted, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
            StudioSliderRow("Sub-Low (20–60 Hz)", state.bass.subLowDb, -12f..15f, formatSignedDb(state.bass.subLowDb), StudioColors.Amber) { v ->
                DspRepository.updateState { it.copy(bass = it.bass.copy(subLowDb = v)) }
            }
            StudioSliderRow("Low Punch (60–120 Hz)", state.bass.lowPunchDb, -12f..12f, formatSignedDb(state.bass.lowPunchDb), StudioColors.Amber) { v ->
                DspRepository.updateState { it.copy(bass = it.bass.copy(lowPunchDb = v)) }
            }
            StudioSliderRow("Upper Bass (120–250 Hz)", state.bass.upperBassDb, -12f..12f, formatSignedDb(state.bass.upperBassDb), StudioColors.Amber) { v ->
                DspRepository.updateState { it.copy(bass = it.bass.copy(upperBassDb = v)) }
            }
            StudioSliderRow("Crossover separación", state.bass.crossoverHz, 60f..220f, formatHz(state.bass.crossoverHz), StudioColors.Amber) { v ->
                DspRepository.updateState { it.copy(bass = it.bass.copy(crossoverHz = v)) }
            }
            StudioSliderRow("Exciter armónico sub", state.bass.harmonics * 100f, 0f..100f, "${(state.bass.harmonics * 100f).toInt()}%", StudioColors.Amber) { v ->
                DspRepository.updateState { it.copy(bass = it.bass.copy(harmonics = v / 100f)) }
            }
            StudioSliderRow("Calor / Saturación", state.bass.wooferDrive * 100f, 0f..100f, "${(state.bass.wooferDrive * 100f).toInt()}%", StudioColors.Amber) { v ->
                DspRepository.updateState { it.copy(bass = it.bass.copy(wooferDrive = v / 100f)) }
            }
            StudioSliderRow("Compresor solo Sub", state.bass.subCompressorDb, 0f..18f, formatSignedDb(state.bass.subCompressorDb), StudioColors.Amber) { v ->
                DspRepository.updateState { it.copy(bass = it.bass.copy(subCompressorDb = v)) }
            }
            StudioSliderRow("Empuje Woofer extra", state.bass.makeupBoostDb, 0f..12f, formatSignedDb(state.bass.makeupBoostDb), StudioColors.Amber) { v ->
                DspRepository.updateState { it.copy(bass = it.bass.copy(makeupBoostDb = v)) }
            }
        }

        // 4) Tremor (Pulso en bajos de la canción) — exact web placement inside Graves tab!
        StudioCard(
            title = "Tremor (Pulso en bajos de la canción)",
            accent = StudioColors.Amber,
            badge = if (state.tremor.enabled) "ACTIVO" else "OFF"
        ) {
            StudioToggleRow("Activar Tremor", "Modulación LFO en bajas frecuencias", state.tremor.enabled, StudioColors.Amber) { v ->
                DspRepository.updateState { it.copy(tremor = it.tremor.copy(enabled = v)) }
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                listOf("sine" to "Seno", "square" to "Pulso", "sawtooth" to "Rampa", "seismic" to "Sísmico").forEach { (id, lbl) ->
                    val sel = state.tremor.waveform == id
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (sel) Color(0xFF232834) else StudioColors.Bg)
                            .border(1.dp, if (sel) StudioColors.Amber else StudioColors.Border, RoundedCornerShape(6.dp))
                            .clickable { DspRepository.updateState { it.copy(tremor = it.tremor.copy(waveform = id)) } }
                            .padding(vertical = 6.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(lbl, color = if (sel) StudioColors.Amber else StudioColors.Muted, fontSize = 11.sp)
                    }
                }
            }
            Spacer(Modifier.height(6.dp))
            StudioSliderRow("Velocidad de temblor", state.tremor.rateHz, 0f..24f, String.format("%.1f Hz", state.tremor.rateHz), StudioColors.Amber) { v ->
                DspRepository.updateState { it.copy(tremor = it.tremor.copy(rateHz = v)) }
            }
            StudioSliderRow("Profundidad", state.tremor.depth * 100f, 0f..100f, "${(state.tremor.depth * 100f).toInt()}%", StudioColors.Amber) { v ->
                DspRepository.updateState { it.copy(tremor = it.tremor.copy(depth = v / 100f)) }
            }
            StudioSliderRow("Ondulación estéreo", state.tremor.phaseSpreadDeg, 0f..180f, "${state.tremor.phaseSpreadDeg.toInt()}°", StudioColors.Amber) { v ->
                DspRepository.updateState { it.copy(tremor = it.tremor.copy(phaseSpreadDeg = v)) }
            }
            StudioSliderRow("Frecuencia de piso", state.tremor.rumbleFreqHz, 18f..90f, formatHz(state.tremor.rumbleFreqHz), StudioColors.Amber) { v ->
                DspRepository.updateState { it.copy(tremor = it.tremor.copy(rumbleFreqHz = v)) }
            }
            StudioSliderRow("Nivel Retumbo (Rumble)", state.tremor.rumbleLevel * 100f, 0f..100f, "${(state.tremor.rumbleLevel * 100f).toInt()}%", StudioColors.Amber) { v ->
                DspRepository.updateState { it.copy(tremor = it.tremor.copy(rumbleLevel = v / 100f)) }
            }
        }

        // 5) Caja Acústica / Resonador — exact web placement inside Graves tab!
        StudioCard(
            title = "Caja Acústica / Resonador (6 Modelos)",
            accent = StudioColors.Amber,
            badge = if (state.cabinet.enabled) "ACTIVA" else "OFF"
        ) {
            StudioToggleRow("Activar Caja Acústica", "Resonancia acústica de gabinete/puerto", state.cabinet.enabled, StudioColors.Amber) { v ->
                DspRepository.updateState { it.copy(cabinet = it.cabinet.copy(enabled = v)) }
            }
            CABINET_TYPES.chunked(2).forEach { pair ->
                Row(modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    pair.forEach { ct ->
                        val sel = state.cabinet.type == ct.id
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (sel) StudioColors.Amber.copy(alpha = 0.12f) else Color(0xFF0D1016))
                                .border(1.dp, if (sel) StudioColors.Amber else StudioColors.Border, RoundedCornerShape(8.dp))
                                .clickable {
                                    DspRepository.updateState {
                                        it.copy(cabinet = it.cabinet.copy(enabled = true, type = ct.id, tuningHz = ct.defaultTune, resonanceQ = ct.q))
                                    }
                                }
                                .padding(8.dp)
                        ) {
                            Text(ct.label, color = if (sel) StudioColors.Amber else StudioColors.Ink, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                            Text("${ct.defaultTune.toInt()} Hz", color = StudioColors.Muted, fontFamily = FontFamily.Monospace, fontSize = 9.sp)
                        }
                    }
                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                }
            }
            StudioSliderRow("Sintonía de puerto", state.cabinet.tuningHz, 22f..110f, formatHz(state.cabinet.tuningHz), StudioColors.Amber) { v ->
                DspRepository.updateState { it.copy(cabinet = it.cabinet.copy(tuningHz = v)) }
            }
            StudioSliderRow("Resonancia (Q)", state.cabinet.resonanceQ, 0.7f..10f, String.format("%.1f", state.cabinet.resonanceQ), StudioColors.Amber) { v ->
                DspRepository.updateState { it.copy(cabinet = it.cabinet.copy(resonanceQ = v)) }
            }
            StudioSliderRow("Amortiguamiento", state.cabinet.damping * 100f, 0f..100f, "${(state.cabinet.damping * 100f).toInt()}%", StudioColors.Amber) { v ->
                DspRepository.updateState { it.copy(cabinet = it.cabinet.copy(damping = v / 100f)) }
            }
            StudioSliderRow("Resonancia madera", state.cabinet.woodColor * 100f, 0f..100f, "${(state.cabinet.woodColor * 100f).toInt()}%", StudioColors.Amber) { v ->
                DspRepository.updateState { it.copy(cabinet = it.cabinet.copy(woodColor = v / 100f)) }
            }
            StudioSliderRow("Presión de aire", state.cabinet.airPressure * 100f, 0f..100f, "${(state.cabinet.airPressure * 100f).toInt()}%", StudioColors.Amber) { v ->
                DspRepository.updateState { it.copy(cabinet = it.cabinet.copy(airPressure = v / 100f)) }
            }
            Spacer(Modifier.height(4.dp))
            StudioToggleRow("Iniciar al encender el teléfono", "Mantiene el servicio nativo Android activo", state.autoStartOnBoot, StudioColors.Emerald) { v ->
                DspRepository.updateState { it.copy(autoStartOnBoot = v) }
            }
        }
    }
}

/**
 * Tab 2 — "Espacio" (100% parity with web SurroundPanel.tsx:
 * Interactive touch 3D Polar Field radar,
 * 10 spatial sliders,
 * 6 acoustic room cards).
 */
@Composable
fun SurroundTabPanel(state: DspState) {
    val s = state.surround

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // 1) Interactive 3D Polar Field Radar
        StudioCard(
            title = "Campo Surround 3D",
            accent = StudioColors.Amber,
            badge = "${s.azimuthDeg.toInt()}° · ${(s.distance * 100).toInt()}%"
        ) {
            Text(
                text = "Arrastra el punto ámbar para mover la fuente sonora alrededor de tus oídos o la habitación.",
                color = StudioColors.Muted,
                fontSize = 11.sp
            )
            Spacer(Modifier.height(8.dp))

            fun updateFromTouch(pos: Offset, size: androidx.compose.ui.unit.IntSize) {
                val cx = size.width / 2f
                val cy = size.height / 2f
                val dx = pos.x - cx
                val dy = pos.y - cy
                val maxR = min(size.width, size.height) * 0.41f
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
                    .height(250.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xFF0D1016))
                    .border(1.dp, StudioColors.Border, RoundedCornerShape(10.dp))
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
                Canvas(modifier = Modifier.fillMaxWidth().height(250.dp)) {
                    val cx = size.width / 2f
                    val cy = size.height / 2f
                    val maxR = min(size.width, size.height) * 0.41f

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
                    drawCircle(Color(0xFF232834), 10.dp.toPx(), Offset(cx, cy))
                    drawCircle(StudioColors.Cyan, 10.dp.toPx(), Offset(cx, cy), style = Stroke(1.8.dp.toPx()))

                    // Source position
                    val angleRad = (s.azimuthDeg - 90f) * PI / 180.0
                    val distR = s.distance.coerceIn(0f, 1f) * maxR
                    val sx = cx + cos(angleRad).toFloat() * distR
                    val sy = cy + sin(angleRad).toFloat() * distR

                    // Beam line
                    drawLine(StudioColors.Amber.copy(alpha = 0.4f), Offset(cx, cy), Offset(sx, sy), 2.dp.toPx())

                    // Stereo width arc
                    if (distR > 8f) {
                        val spreadDeg = (s.width / 200f) * 62f
                        drawArc(
                            color = StudioColors.Cyan.copy(alpha = 0.5f),
                            startAngle = s.azimuthDeg - 90f - spreadDeg / 2f,
                            sweepAngle = spreadDeg,
                            useCenter = false,
                            topLeft = Offset(cx - distR, cy - distR),
                            size = Size(distR * 2f, distR * 2f),
                            style = Stroke(2.dp.toPx())
                        )
                    }

                    // Source puck
                    drawCircle(StudioColors.Amber, 9.dp.toPx(), Offset(sx, sy))
                    drawCircle(Color(0xFF0B0D11), 9.dp.toPx(), Offset(sx, sy), style = Stroke(2.dp.toPx()))
                }
                Text("FRENTE", color = StudioColors.Muted, fontFamily = FontFamily.Monospace, fontSize = 10.sp, modifier = Modifier.align(Alignment.TopCenter).padding(top = 6.dp))
                Text("ATRÁS", color = StudioColors.Muted, fontFamily = FontFamily.Monospace, fontSize = 10.sp, modifier = Modifier.align(Alignment.BottomCenter).padding(bottom = 6.dp))
                Text("I", color = StudioColors.Muted, fontFamily = FontFamily.Monospace, fontSize = 10.sp, modifier = Modifier.align(Alignment.CenterStart).padding(start = 12.dp))
                Text("D", color = StudioColors.Muted, fontFamily = FontFamily.Monospace, fontSize = 10.sp, modifier = Modifier.align(Alignment.CenterEnd).padding(end = 12.dp))
            }

            Spacer(Modifier.height(8.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = {
                        DspRepository.updateState {
                            it.copy(surround = it.surround.copy(azimuthDeg = 0f, distance = 0f, elevationDeg = 0f))
                        }
                    },
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Centrar fuente", color = StudioColors.Ink, fontSize = 11.sp)
                }
                Button(
                    onClick = { DspRepository.updateState { it.copy(surround = it.surround.copy(orbitEnabled = !it.surround.orbitEnabled)) } },
                    colors = ButtonDefaults.buttonColors(containerColor = if (s.orbitEnabled) StudioColors.Amber else Color(0xFF161A23)),
                    modifier = Modifier.weight(1f)
                ) {
                    Text(
                        text = if (s.orbitEnabled) "Órbita activa" else "Órbita 360°",
                        color = if (s.orbitEnabled) Color(0xFF0B0D11) else StudioColors.Ink,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        // 2) Spatial Parameters & Acoustic Rooms
        StudioCard(title = "Ajustes Espaciales, Profundidad y Salas Acústicas", accent = StudioColors.Cyan) {
            StudioSliderRow("Anchura estéreo (M/S)", s.width, 0f..200f, "${s.width.toInt()}%", StudioColors.Cyan) { v ->
                DspRepository.updateState { it.copy(surround = it.surround.copy(width = v)) }
            }
            StudioSliderRow("Azimut (Giro horizontal)", s.azimuthDeg, -180f..180f, "${s.azimuthDeg.toInt()}°", StudioColors.Cyan) { v ->
                DspRepository.updateState { it.copy(surround = it.surround.copy(azimuthDeg = v)) }
            }
            StudioSliderRow("Elevación / Altura", s.elevationDeg, -45f..90f, "${s.elevationDeg.toInt()}°", StudioColors.Cyan) { v ->
                DspRepository.updateState { it.copy(surround = it.surround.copy(elevationDeg = v)) }
            }
            StudioSliderRow("Distancia de sala", s.distance * 100f, 0f..100f, "${(s.distance * 100f).toInt()}%", StudioColors.Cyan) { v ->
                DspRepository.updateState { it.copy(surround = it.surround.copy(distance = v / 100f)) }
            }
            StudioSliderRow("Velocidad órbita LFO", s.orbitRateHz, 0f..2f, String.format("%.2f Hz", s.orbitRateHz), StudioColors.Cyan) { v ->
                DspRepository.updateState { it.copy(surround = it.surround.copy(orbitRateHz = v)) }
            }
            StudioSliderRow("Efecto Haas (Retardo L/R)", s.haasDelayMs, 0f..35f, String.format("%.1f ms", s.haasDelayMs), StudioColors.Cyan) { v ->
                DspRepository.updateState { it.copy(surround = it.surround.copy(haasDelayMs = v)) }
            }
            StudioSliderRow("Mezcla de Reverb", s.reverbMix * 100f, 0f..100f, "${(s.reverbMix * 100f).toInt()}%", StudioColors.Cyan) { v ->
                DspRepository.updateState { it.copy(surround = it.surround.copy(reverbMix = v / 100f)) }
            }
            StudioSliderRow("Crossfeed (Audífonos)", s.crossfeed * 100f, 0f..100f, "${(s.crossfeed * 100f).toInt()}%", StudioColors.Cyan) { v ->
                DspRepository.updateState { it.copy(surround = it.surround.copy(crossfeed = v / 100f)) }
            }
            StudioSliderRow("Brillo de aire espacial", s.airBrightnessDb, -6f..12f, formatSignedDb(s.airBrightnessDb), StudioColors.Cyan) { v ->
                DspRepository.updateState { it.copy(surround = it.surround.copy(airBrightnessDb = v)) }
            }
            StudioSliderRow("Balance Izquierda / Derecha", s.balance * 100f, -100f..100f, "${(s.balance * 100f).toInt()}%", StudioColors.Cyan) { v ->
                DspRepository.updateState { it.copy(surround = it.surround.copy(balance = v / 100f)) }
            }

            Spacer(Modifier.height(6.dp))
            Text("Sala Acústica (Respuesta al impulso)", color = StudioColors.Ink, fontSize = 11.sp, fontWeight = FontWeight.Medium)
            Spacer(Modifier.height(6.dp))
            ROOM_TYPES.chunked(2).forEach { pair ->
                Row(modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    pair.forEach { room ->
                        val sel = s.roomType == room.id
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(8.dp))
                                .background(if (sel) StudioColors.Amber.copy(alpha = 0.12f) else Color(0xFF0D1016))
                                .border(1.dp, if (sel) StudioColors.Amber else StudioColors.Border, RoundedCornerShape(8.dp))
                                .clickable { DspRepository.updateState { it.copy(surround = it.surround.copy(roomType = room.id)) } }
                                .padding(10.dp)
                        ) {
                            Text(room.label, color = if (sel) StudioColors.Amber else StudioColors.Ink, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                            Text("${room.size} · ${room.decaySec}s", color = StudioColors.Muted, fontFamily = FontFamily.Monospace, fontSize = 10.sp)
                        }
                    }
                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
    }
}

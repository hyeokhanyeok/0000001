package com.vibralab.dsp.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vibralab.dsp.audio.CABINET_TYPES
import com.vibralab.dsp.audio.DspRepository
import com.vibralab.dsp.audio.DspState
import com.vibralab.dsp.audio.ROOM_TYPES
import com.vibralab.dsp.audio.WOOFER_EFFECT_PRESETS

@Composable
fun WooferTabPanel(state: DspState) {
    val activePreset = WOOFER_EFFECT_PRESETS.firstOrNull { it.id == state.woofer.selectedEffectId }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // 1) Maestro & Routing Anti-Ducking
        StudioCard(title = "Maestro y Enrutamiento Anti-Bajada", accent = StudioColors.Emerald) {
            StudioSliderRow(
                label = "Volumen Maestro",
                value = state.masterVol * 100f,
                valueRange = 0f..125f,
                readout = "${(state.masterVol * 100f).toInt()}%",
                accent = StudioColors.Emerald
            ) { v -> DspRepository.updateState { it.copy(masterVol = v / 100f) } }

            Text("Modo de enrutamiento", color = StudioColors.Muted, fontSize = 11.sp)
            Spacer(Modifier.height(4.dp))
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf(
                    "parallel_protected" to "Paralelo Protegido",
                    "crossover_clean" to "Crossover Limpio",
                    "classic_ducking" to "Clásico (Baja voz)"
                ).forEach { (id, label) ->
                    FilterChip(
                        selected = state.bass.routingMode == id,
                        onClick = {
                            DspRepository.updateState { it.copy(bass = it.bass.copy(routingMode = id)) }
                        },
                        label = { Text(label, fontSize = 11.sp) }
                    )
                }
            }

            StudioToggleRow(
                label = "Anti-Ducking Vocal",
                subtitle = "Evita que el subwoofer baje el volumen de la voz",
                checked = state.bass.antiDucking,
                accent = StudioColors.Emerald
            ) { v -> DspRepository.updateState { it.copy(bass = it.bass.copy(antiDucking = v)) } }

            StudioToggleRow(
                label = "Iniciar al encender el teléfono",
                subtitle = "Mantiene el motor DSP activo siempre en segundo plano",
                checked = state.autoStartOnBoot,
                accent = StudioColors.Amber
            ) { v -> DspRepository.updateState { it.copy(autoStartOnBoot = v) } }
        }

        // 2) 18 Woofer / Super-Woofer / Super-Woofer Loud Presets
        StudioCard(
            title = "Woofer / Super-Woofer / Loud (18 Efectos)",
            accent = StudioColors.Amber,
            badge = if (state.woofer.active) "ACTIVO" else "APAGADO"
        ) {
            StudioToggleRow(
                label = "Activar Módulo Woofer",
                subtitle = activePreset?.description ?: "Resonancia para vidrios, pisos y autos",
                checked = state.woofer.active,
                accent = StudioColors.Amber
            ) { v -> DspRepository.updateState { it.copy(woofer = it.woofer.copy(active = v)) } }

            for ((catId, catLabel) in listOf(
                "subwoofer" to "Subwoofer (6)",
                "super_woofer" to "Super-Woofer (6)",
                "super_woofer_loud" to "Super-Woofer Loud (6)"
            )) {
                Spacer(Modifier.height(6.dp))
                Text(catLabel, color = StudioColors.Muted, fontSize = 10.sp)
                Spacer(Modifier.height(4.dp))
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    WOOFER_EFFECT_PRESETS.filter { it.category == catId }.forEach { preset ->
                        FilterChip(
                            selected = state.woofer.selectedEffectId == preset.id,
                            onClick = {
                                DspRepository.updateState {
                                    it.copy(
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
                            },
                            label = { Text("${preset.name} (${preset.surfaceTag})", fontSize = 10.sp) }
                        )
                    }
                }
            }

            Spacer(Modifier.height(8.dp))
            StudioSliderRow("Frecuencia Woofer", state.woofer.freqHz, 16f..140f, formatHz(state.woofer.freqHz), StudioColors.Amber) { v ->
                DspRepository.updateState { it.copy(woofer = it.woofer.copy(freqHz = v)) }
            }
            StudioSliderRow("Ganancia Woofer", state.woofer.gainDb, -6f..18f, formatSignedDb(state.woofer.gainDb), StudioColors.Amber) { v ->
                DspRepository.updateState { it.copy(woofer = it.woofer.copy(gainDb = v, active = v != 0f || it.woofer.active)) }
            }
            StudioSliderRow("Armónicos Psicoacústicos", state.woofer.harmonics * 100f, 0f..100f, "${(state.woofer.harmonics * 100f).toInt()}%", StudioColors.Amber) { v ->
                DspRepository.updateState { it.copy(woofer = it.woofer.copy(harmonics = v / 100f)) }
            }
            StudioSliderRow("Drive / Saturación Woofer", state.woofer.drive * 100f, 0f..100f, "${(state.woofer.drive * 100f).toInt()}%", StudioColors.Amber) { v ->
                DspRepository.updateState { it.copy(woofer = it.woofer.copy(drive = v / 100f)) }
            }
            StudioSliderRow("Pulso Dinámico", state.woofer.pulseHz, 0f..14f, String.format("%.1f Hz", state.woofer.pulseHz), StudioColors.Amber) { v ->
                DspRepository.updateState { it.copy(woofer = it.woofer.copy(pulseHz = v)) }
            }
        }

        // 3) Bus de Graves (8 controles)
        StudioCard(title = "Bus de Graves (Sub / Punch / Crossover)", accent = StudioColors.Amber) {
            StudioSliderRow("Sub-Low (20–60 Hz)", state.bass.subLowDb, -12f..18f, formatSignedDb(state.bass.subLowDb), StudioColors.Amber) { v ->
                DspRepository.updateState { it.copy(bass = it.bass.copy(subLowDb = v)) }
            }
            StudioSliderRow("Low Punch (60–120 Hz)", state.bass.lowPunchDb, -12f..18f, formatSignedDb(state.bass.lowPunchDb), StudioColors.Amber) { v ->
                DspRepository.updateState { it.copy(bass = it.bass.copy(lowPunchDb = v)) }
            }
            StudioSliderRow("Upper Bass (120–250 Hz)", state.bass.upperBassDb, -12f..12f, formatSignedDb(state.bass.upperBassDb), StudioColors.Amber) { v ->
                DspRepository.updateState { it.copy(bass = it.bass.copy(upperBassDb = v)) }
            }
            StudioSliderRow("Frecuencia Crossover", state.bass.crossoverHz, 60f..220f, formatHz(state.bass.crossoverHz), StudioColors.Amber) { v ->
                DspRepository.updateState { it.copy(bass = it.bass.copy(crossoverHz = v)) }
            }
            StudioSliderRow("Exciter Armónicos Graves", state.bass.harmonics * 100f, 0f..100f, "${(state.bass.harmonics * 100f).toInt()}%", StudioColors.Amber) { v ->
                DspRepository.updateState { it.copy(bass = it.bass.copy(harmonics = v / 100f)) }
            }
            StudioSliderRow("Saturación Cálida Graves", state.bass.wooferDrive * 100f, 0f..100f, "${(state.bass.wooferDrive * 100f).toInt()}%", StudioColors.Amber) { v ->
                DspRepository.updateState { it.copy(bass = it.bass.copy(wooferDrive = v / 100f)) }
            }
            StudioSliderRow("Compresor Solo Sub", state.bass.subCompressorDb, 0f..18f, formatSignedDb(state.bass.subCompressorDb), StudioColors.Amber) { v ->
                DspRepository.updateState { it.copy(bass = it.bass.copy(subCompressorDb = v)) }
            }
            StudioSliderRow("Makeup Boost Woofer", state.bass.makeupBoostDb, 0f..12f, formatSignedDb(state.bass.makeupBoostDb), StudioColors.Amber) { v ->
                DspRepository.updateState { it.copy(bass = it.bass.copy(makeupBoostDb = v)) }
            }
        }

        // 4) Resaltador Armónico / Tone Gen (10 controles)
        StudioCard(title = "Resaltador Armónico de Sub-Frecuencia", accent = StudioColors.Cyan, badge = if (state.toneGen.enabled) "ACTIVO" else "APAGADO") {
            StudioToggleRow("Activar Resaltador Armónico", "Realza la frecuencia y armónicos 2x/3x/4x sobre el audio", state.toneGen.enabled, StudioColors.Cyan) { v ->
                DspRepository.updateState { it.copy(toneGen = it.toneGen.copy(enabled = v)) }
            }
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf("sine" to "Senoidal", "triangle" to "Triangular", "sawtooth" to "Sierra", "square" to "Cuadrada").forEach { (id, lbl) ->
                    FilterChip(
                        selected = state.toneGen.waveform == id,
                        onClick = { DspRepository.updateState { it.copy(toneGen = it.toneGen.copy(waveform = id)) } },
                        label = { Text(lbl, fontSize = 10.sp) }
                    )
                }
            }
            StudioSliderRow("Frecuencia Base", state.toneGen.freqHz, 16f..200f, formatHz(state.toneGen.freqHz), StudioColors.Cyan) { v ->
                DspRepository.updateState { it.copy(toneGen = it.toneGen.copy(freqHz = v)) }
            }
            StudioSliderRow("Nivel", state.toneGen.gainDb, -12f..12f, formatSignedDb(state.toneGen.gainDb), StudioColors.Cyan) { v ->
                DspRepository.updateState { it.copy(toneGen = it.toneGen.copy(gainDb = v)) }
            }
            StudioSliderRow("Armónico 2x", state.toneGen.harmonics2 * 100f, 0f..100f, "${(state.toneGen.harmonics2 * 100f).toInt()}%", StudioColors.Cyan) { v ->
                DspRepository.updateState { it.copy(toneGen = it.toneGen.copy(harmonics2 = v / 100f)) }
            }
            StudioSliderRow("Armónico 3x", state.toneGen.harmonics3 * 100f, 0f..100f, "${(state.toneGen.harmonics3 * 100f).toInt()}%", StudioColors.Cyan) { v ->
                DspRepository.updateState { it.copy(toneGen = it.toneGen.copy(harmonics3 = v / 100f)) }
            }
            StudioSliderRow("Armónico 4x", state.toneGen.harmonics4 * 100f, 0f..100f, "${(state.toneGen.harmonics4 * 100f).toInt()}%", StudioColors.Cyan) { v ->
                DspRepository.updateState { it.copy(toneGen = it.toneGen.copy(harmonics4 = v / 100f)) }
            }
            StudioSliderRow("LFO Velocidad", state.toneGen.lfoRateHz, 0f..14f, String.format("%.1f Hz", state.toneGen.lfoRateHz), StudioColors.Cyan) { v ->
                DspRepository.updateState { it.copy(toneGen = it.toneGen.copy(lfoRateHz = v)) }
            }
            StudioSliderRow("LFO Profundidad", state.toneGen.lfoDepth * 100f, 0f..100f, "${(state.toneGen.lfoDepth * 100f).toInt()}%", StudioColors.Cyan) { v ->
                DspRepository.updateState { it.copy(toneGen = it.toneGen.copy(lfoDepth = v / 100f)) }
            }
            StudioSliderRow("Batimiento Estéreo", state.toneGen.stereoDetuneHz, 0f..12f, String.format("%.1f Hz", state.toneGen.stereoDetuneHz), StudioColors.Cyan) { v ->
                DspRepository.updateState { it.copy(toneGen = it.toneGen.copy(stereoDetuneHz = v)) }
            }
        }
    }
}

@Composable
fun SurroundTabPanel(state: DspState) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // 1) Surround 3D (12 controles + 6 salas)
        StudioCard(title = "Surround 3D y Sala Acústica (12 Controles)", accent = StudioColors.Cyan) {
            Text("Tipo de sala", color = StudioColors.Muted, fontSize = 11.sp)
            Spacer(Modifier.height(4.dp))
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                ROOM_TYPES.forEach { room ->
                    FilterChip(
                        selected = state.surround.roomType == room.id,
                        onClick = { DspRepository.updateState { it.copy(surround = it.surround.copy(roomType = room.id)) } },
                        label = { Text("${room.label} (${room.size})", fontSize = 10.sp) }
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            StudioSliderRow("Ancho Estéreo M/S", state.surround.width, 0f..200f, "${state.surround.width.toInt()}%", StudioColors.Cyan) { v ->
                DspRepository.updateState { it.copy(surround = it.surround.copy(width = v)) }
            }
            StudioSliderRow("Azimut 360°", state.surround.azimuthDeg, -180f..180f, "${state.surround.azimuthDeg.toInt()}°", StudioColors.Cyan) { v ->
                DspRepository.updateState { it.copy(surround = it.surround.copy(azimuthDeg = v)) }
            }
            StudioSliderRow("Elevación", state.surround.elevationDeg, -45f..90f, "${state.surround.elevationDeg.toInt()}°", StudioColors.Cyan) { v ->
                DspRepository.updateState { it.copy(surround = it.surround.copy(elevationDeg = v)) }
            }
            StudioSliderRow("Distancia", state.surround.distance * 100f, 0f..100f, "${(state.surround.distance * 100f).toInt()}%", StudioColors.Cyan) { v ->
                DspRepository.updateState { it.copy(surround = it.surround.copy(distance = v / 100f)) }
            }
            StudioToggleRow("Órbita 3D Automática", "Mueve la sensación espacial continuamente", state.surround.orbitEnabled, StudioColors.Cyan) { v ->
                DspRepository.updateState { it.copy(surround = it.surround.copy(orbitEnabled = v)) }
            }
            StudioSliderRow("Velocidad Órbita", state.surround.orbitRateHz, 0f..2f, String.format("%.2f Hz", state.surround.orbitRateHz), StudioColors.Cyan) { v ->
                DspRepository.updateState { it.copy(surround = it.surround.copy(orbitRateHz = v)) }
            }
            StudioSliderRow("Retardo Haas (Ancho)", state.surround.haasDelayMs, 0f..35f, String.format("%.1f ms", state.surround.haasDelayMs), StudioColors.Cyan) { v ->
                DspRepository.updateState { it.copy(surround = it.surround.copy(haasDelayMs = v)) }
            }
            StudioSliderRow("Mezcla Reverb / Espacio", state.surround.reverbMix * 100f, 0f..100f, "${(state.surround.reverbMix * 100f).toInt()}%", StudioColors.Cyan) { v ->
                DspRepository.updateState { it.copy(surround = it.surround.copy(reverbMix = v / 100f)) }
            }
            StudioSliderRow("Crossfeed Audífonos", state.surround.crossfeed * 100f, 0f..100f, "${(state.surround.crossfeed * 100f).toInt()}%", StudioColors.Cyan) { v ->
                DspRepository.updateState { it.copy(surround = it.surround.copy(crossfeed = v / 100f)) }
            }
            StudioSliderRow("Brillo Aire (Air)", state.surround.airBrightnessDb, -6f..12f, formatSignedDb(state.surround.airBrightnessDb), StudioColors.Cyan) { v ->
                DspRepository.updateState { it.copy(surround = it.surround.copy(airBrightnessDb = v)) }
            }
            StudioSliderRow("Balance L / R", state.surround.balance, -1f..1f, String.format("%.2f", state.surround.balance), StudioColors.Cyan) { v ->
                DspRepository.updateState { it.copy(surround = it.surround.copy(balance = v)) }
            }
        }

        // 2) Tremor Sísmico (7 controles)
        StudioCard(title = "Tremor / Vibración Estructural", accent = StudioColors.Amber, badge = if (state.tremor.enabled) "ACTIVO" else "APAGADO") {
            StudioToggleRow("Activar Tremor Sísmico", "Modulación LFO real en bajas frecuencias", state.tremor.enabled, StudioColors.Amber) { v ->
                DspRepository.updateState { it.copy(tremor = it.tremor.copy(enabled = v)) }
            }
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf("sine" to "Senoidal", "square" to "Cuadrada", "sawtooth" to "Sierra", "seismic" to "Sísmica").forEach { (id, lbl) ->
                    FilterChip(
                        selected = state.tremor.waveform == id,
                        onClick = { DspRepository.updateState { it.copy(tremor = it.tremor.copy(waveform = id)) } },
                        label = { Text(lbl, fontSize = 10.sp) }
                    )
                }
            }
            StudioSliderRow("Frecuencia Tremor (Rate)", state.tremor.rateHz, 0f..30f, String.format("%.1f Hz", state.tremor.rateHz), StudioColors.Amber) { v ->
                DspRepository.updateState { it.copy(tremor = it.tremor.copy(rateHz = v)) }
            }
            StudioSliderRow("Profundidad (Depth)", state.tremor.depth * 100f, 0f..100f, "${(state.tremor.depth * 100f).toInt()}%", StudioColors.Amber) { v ->
                DspRepository.updateState { it.copy(tremor = it.tremor.copy(depth = v / 100f)) }
            }
            StudioSliderRow("Fase Estéreo", state.tremor.phaseSpreadDeg, 0f..180f, "${state.tremor.phaseSpreadDeg.toInt()}°", StudioColors.Amber) { v ->
                DspRepository.updateState { it.copy(tremor = it.tremor.copy(phaseSpreadDeg = v)) }
            }
            StudioSliderRow("Nivel Retumbo (Rumble)", state.tremor.rumbleLevel * 100f, 0f..100f, "${(state.tremor.rumbleLevel * 100f).toInt()}%", StudioColors.Amber) { v ->
                DspRepository.updateState { it.copy(tremor = it.tremor.copy(rumbleLevel = v / 100f)) }
            }
            StudioSliderRow("Frecuencia Retumbo", state.tremor.rumbleFreqHz, 18f..90f, formatHz(state.tremor.rumbleFreqHz), StudioColors.Amber) { v ->
                DspRepository.updateState { it.copy(tremor = it.tremor.copy(rumbleFreqHz = v)) }
            }
        }

        // 3) Caja Acústica / Cabinet (6 tipos + 7 controles)
        StudioCard(title = "Caja Acústica / Recinto (6 Modelos)", accent = StudioColors.Emerald, badge = if (state.cabinet.enabled) "ACTIVO" else "APAGADO") {
            StudioToggleRow("Activar Simulación de Caja", "Resonancia acústica de gabinete/puerto", state.cabinet.enabled, StudioColors.Emerald) { v ->
                DspRepository.updateState { it.copy(cabinet = it.cabinet.copy(enabled = v)) }
            }
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                CABINET_TYPES.forEach { cab ->
                    FilterChip(
                        selected = state.cabinet.type == cab.id,
                        onClick = {
                            DspRepository.updateState {
                                it.copy(
                                    cabinet = it.cabinet.copy(
                                        enabled = true,
                                        type = cab.id,
                                        tuningHz = cab.defaultTune,
                                        resonanceQ = cab.q
                                    )
                                )
                            }
                        },
                        label = { Text(cab.label, fontSize = 10.sp) }
                    )
                }
            }
            StudioSliderRow("Sintonía Puerto (Tuning)", state.cabinet.tuningHz, 24f..110f, formatHz(state.cabinet.tuningHz), StudioColors.Emerald) { v ->
                DspRepository.updateState { it.copy(cabinet = it.cabinet.copy(tuningHz = v)) }
            }
            StudioSliderRow("Resonancia Q", state.cabinet.resonanceQ, 0.7f..12f, String.format("%.1f", state.cabinet.resonanceQ), StudioColors.Emerald) { v ->
                DspRepository.updateState { it.copy(cabinet = it.cabinet.copy(resonanceQ = v)) }
            }
            StudioSliderRow("Amortiguación (Damping)", state.cabinet.damping * 100f, 0f..100f, "${(state.cabinet.damping * 100f).toInt()}%", StudioColors.Emerald) { v ->
                DspRepository.updateState { it.copy(cabinet = it.cabinet.copy(damping = v / 100f)) }
            }
            StudioSliderRow("Color de Madera", state.cabinet.woodColor * 100f, 0f..100f, "${(state.cabinet.woodColor * 100f).toInt()}%", StudioColors.Emerald) { v ->
                DspRepository.updateState { it.copy(cabinet = it.cabinet.copy(woodColor = v / 100f)) }
            }
            StudioSliderRow("Presión de Aire", state.cabinet.airPressure * 100f, 0f..100f, "${(state.cabinet.airPressure * 100f).toInt()}%", StudioColors.Emerald) { v ->
                DspRepository.updateState { it.copy(cabinet = it.cabinet.copy(airPressure = v / 100f)) }
            }
        }
    }
}

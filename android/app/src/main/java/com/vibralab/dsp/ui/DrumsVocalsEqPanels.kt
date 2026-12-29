package com.vibralab.dsp.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vibralab.dsp.audio.COMP_PRESETS
import com.vibralab.dsp.audio.DspRepository
import com.vibralab.dsp.audio.DspState
import com.vibralab.dsp.audio.EQ_32_PRESETS
import com.vibralab.dsp.audio.NamedDspPreset
import com.vibralab.dsp.audio.SURFACE_RESONANCE_GUIDE
import com.vibralab.dsp.audio.VOCAL_CONTROLS_META
import com.vibralab.dsp.audio.WOOFER_EFFECT_PRESETS

@Composable
fun DrumsAndCymbalsTabPanel(state: DspState) {
    var expandedDrumId by remember { mutableStateOf<String?>(null) }
    var expandedCymId by remember { mutableStateOf<String?>(null) }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // 16 Tambores
        StudioCard(title = "16 Tambores (Gain / Pitch / Q / Ataque / Sub / Drive)", accent = StudioColors.Emerald) {
            state.drums.forEachIndexed { idx, drum ->
                val isExpanded = expandedDrumId == drum.id
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(StudioColors.SurfaceRaised)
                        .border(1.dp, if (drum.enabled) StudioColors.Emerald.copy(alpha = 0.6f) else StudioColors.Border, RoundedCornerShape(8.dp))
                        .padding(10.dp)
                ) {
                    StudioToggleRow(
                        label = "${drum.index}. ${drum.name}",
                        subtitle = "${drum.group.uppercase()} · Base ${formatHz(drum.basePitchHz * drum.pitch)}",
                        checked = drum.enabled,
                        accent = StudioColors.Emerald
                    ) { enabled ->
                        DspRepository.updateState { st ->
                            val next = st.drums.toMutableList()
                            next[idx] = next[idx].copy(enabled = enabled)
                            st.copy(drums = next)
                        }
                    }

                    StudioSliderRow(
                        label = "Ganancia",
                        value = drum.gainDb,
                        valueRange = -12f..12f,
                        readout = formatSignedDb(drum.gainDb),
                        accent = StudioColors.Emerald
                    ) { v ->
                        DspRepository.updateState { st ->
                            val next = st.drums.toMutableList()
                            next[idx] = next[idx].copy(gainDb = v, enabled = if (v != 0f) true else next[idx].enabled)
                            st.copy(drums = next)
                        }
                    }

                    FilterChip(
                        selected = isExpanded,
                        onClick = { expandedDrumId = if (isExpanded) null else drum.id },
                        label = { Text(if (isExpanded) "Ocultar ajustes avanzados" else "Pitch · Q · Ataque · Sub · Drive · Tono", fontSize = 10.sp) }
                    )

                    if (isExpanded) {
                        StudioSliderRow("Pitch", drum.pitch, 0.5f..2f, String.format("%.2fx", drum.pitch), StudioColors.Emerald) { v ->
                            DspRepository.updateState { st ->
                                val next = st.drums.toMutableList(); next[idx] = next[idx].copy(pitch = v); st.copy(drums = next)
                            }
                        }
                        StudioSliderRow("Ancho Q", drum.q, 0.5f..8f, String.format("%.1f", drum.q), StudioColors.Emerald) { v ->
                            DspRepository.updateState { st ->
                                val next = st.drums.toMutableList(); next[idx] = next[idx].copy(q = v); st.copy(drums = next)
                            }
                        }
                        StudioSliderRow("Ataque", drum.attack * 100f, 0f..100f, "${(drum.attack * 100f).toInt()}%", StudioColors.Emerald) { v ->
                            DspRepository.updateState { st ->
                                val next = st.drums.toMutableList(); next[idx] = next[idx].copy(attack = v / 100f); st.copy(drums = next)
                            }
                        }
                        StudioSliderRow("Sub Weight", drum.subWeight * 100f, 0f..100f, "${(drum.subWeight * 100f).toInt()}%", StudioColors.Amber) { v ->
                            DspRepository.updateState { st ->
                                val next = st.drums.toMutableList(); next[idx] = next[idx].copy(subWeight = v / 100f); st.copy(drums = next)
                            }
                        }
                        StudioSliderRow("Drive", drum.drive * 100f, 0f..100f, "${(drum.drive * 100f).toInt()}%", StudioColors.Amber) { v ->
                            DspRepository.updateState { st ->
                                val next = st.drums.toMutableList(); next[idx] = next[idx].copy(drive = v / 100f); st.copy(drums = next)
                            }
                        }
                        StudioSliderRow("Corte Tono", drum.toneHz, 60f..12000f, formatHz(drum.toneHz), StudioColors.Emerald) { v ->
                            DspRepository.updateState { st ->
                                val next = st.drums.toMutableList(); next[idx] = next[idx].copy(toneHz = v); st.copy(drums = next)
                            }
                        }
                        StudioSliderRow("Volumen", drum.volume * 100f, 0f..140f, "${(drum.volume * 100f).toInt()}%", StudioColors.Emerald) { v ->
                            DspRepository.updateState { st ->
                                val next = st.drums.toMutableList(); next[idx] = next[idx].copy(volume = v / 100f); st.copy(drums = next)
                            }
                        }
                        StudioSliderRow("Pan", drum.pan, -1f..1f, String.format("%.2f", drum.pan), StudioColors.Cyan) { v ->
                            DspRepository.updateState { st ->
                                val next = st.drums.toMutableList(); next[idx] = next[idx].copy(pan = v); st.copy(drums = next)
                            }
                        }
                    }
                }
            }
        }

        // 12 Platillos
        StudioCard(title = "12 Platillos (Gain / Pitch / Q / Brillo / Ataque)", accent = StudioColors.Cyan) {
            state.cymbals.forEachIndexed { idx, cym ->
                val isExpanded = expandedCymId == cym.id
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(StudioColors.SurfaceRaised)
                        .border(1.dp, if (cym.enabled) StudioColors.Cyan.copy(alpha = 0.6f) else StudioColors.Border, RoundedCornerShape(8.dp))
                        .padding(10.dp)
                ) {
                    StudioToggleRow(
                        label = "${cym.index}. ${cym.name}",
                        subtitle = "${cym.group.uppercase()} · Base ${formatHz(cym.baseFreqHz * cym.pitch)}",
                        checked = cym.enabled,
                        accent = StudioColors.Cyan
                    ) { enabled ->
                        DspRepository.updateState { st ->
                            val next = st.cymbals.toMutableList()
                            next[idx] = next[idx].copy(enabled = enabled)
                            st.copy(cymbals = next)
                        }
                    }

                    StudioSliderRow(
                        label = "Ganancia",
                        value = cym.gainDb,
                        valueRange = -12f..12f,
                        readout = formatSignedDb(cym.gainDb),
                        accent = StudioColors.Cyan
                    ) { v ->
                        DspRepository.updateState { st ->
                            val next = st.cymbals.toMutableList()
                            next[idx] = next[idx].copy(gainDb = v, enabled = if (v != 0f) true else next[idx].enabled)
                            st.copy(cymbals = next)
                        }
                    }

                    FilterChip(
                        selected = isExpanded,
                        onClick = { expandedCymId = if (isExpanded) null else cym.id },
                        label = { Text(if (isExpanded) "Ocultar ajustes avanzados" else "Pitch · Q · Brillo · Ataque · Volumen · Pan", fontSize = 10.sp) }
                    )

                    if (isExpanded) {
                        StudioSliderRow("Pitch", cym.pitch, 0.5f..2f, String.format("%.2fx", cym.pitch), StudioColors.Cyan) { v ->
                            DspRepository.updateState { st ->
                                val next = st.cymbals.toMutableList(); next[idx] = next[idx].copy(pitch = v); st.copy(cymbals = next)
                            }
                        }
                        StudioSliderRow("Ancho Q", cym.q, 0.5f..8f, String.format("%.1f", cym.q), StudioColors.Cyan) { v ->
                            DspRepository.updateState { st ->
                                val next = st.cymbals.toMutableList(); next[idx] = next[idx].copy(q = v); st.copy(cymbals = next)
                            }
                        }
                        StudioSliderRow("Brillo", cym.brightness * 100f, 0f..100f, "${(cym.brightness * 100f).toInt()}%", StudioColors.Cyan) { v ->
                            DspRepository.updateState { st ->
                                val next = st.cymbals.toMutableList(); next[idx] = next[idx].copy(brightness = v / 100f); st.copy(cymbals = next)
                            }
                        }
                        StudioSliderRow("Ataque", cym.attack * 100f, 0f..100f, "${(cym.attack * 100f).toInt()}%", StudioColors.Cyan) { v ->
                            DspRepository.updateState { st ->
                                val next = st.cymbals.toMutableList(); next[idx] = next[idx].copy(attack = v / 100f); st.copy(cymbals = next)
                            }
                        }
                        StudioSliderRow("Volumen", cym.volume * 100f, 0f..120f, "${(cym.volume * 100f).toInt()}%", StudioColors.Cyan) { v ->
                            DspRepository.updateState { st ->
                                val next = st.cymbals.toMutableList(); next[idx] = next[idx].copy(volume = v / 100f); st.copy(cymbals = next)
                            }
                        }
                        StudioSliderRow("Pan", cym.pan, -1f..1f, String.format("%.2f", cym.pan), StudioColors.Cyan) { v ->
                            DspRepository.updateState { st ->
                                val next = st.cymbals.toMutableList(); next[idx] = next[idx].copy(pan = v); st.copy(cymbals = next)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun VocalsTabPanel(state: DspState) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        for ((groupId, groupLabel) in listOf(
            "rango" to "1–6 · Rango y Presencia Vocal",
            "tonos" to "7–12 · Tonos, Brillo y Formantes",
            "dinamica" to "13–18 · Dinámica y Separación Anti-Pumping",
            "efectos" to "19–24 · Efectos, Espacio y Color Vocal"
        )) {
            StudioCard(title = groupLabel, accent = StudioColors.Violet) {
                VOCAL_CONTROLS_META.filter { it.group == groupId }.forEach { meta ->
                    val value = state.vocalValue(meta.id)
                    val readout = if (meta.step >= 1f) {
                        "${value.toInt()} ${meta.unit}"
                    } else {
                        String.format("%.1f %s", value, meta.unit)
                    }
                    StudioSliderRow(
                        label = "${meta.number}. ${meta.label}",
                        subtitle = meta.hint,
                        value = value,
                        valueRange = meta.min..meta.max,
                        readout = readout,
                        accent = StudioColors.Violet
                    ) { v -> DspRepository.updateState { it.updateVocal(meta.id, v) } }
                }
            }
        }
    }
}

@Composable
fun CompEq32TabPanel(state: DspState) {
    var expandedBand by remember { mutableStateOf<Int?>(null) }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        StudioCard(
            title = "Compresor Maestro (8 Controles + 4 Presets)",
            accent = StudioColors.Amber,
            badge = if (state.masterComp.enabled) "ACTIVO" else "APAGADO"
        ) {
            StudioToggleRow("Activar Compresor Maestro", "DynamicsProcessing multibanda nativo", state.masterComp.enabled, StudioColors.Amber) { v ->
                DspRepository.updateState { it.copy(masterComp = it.masterComp.copy(enabled = v)) }
            }
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                COMP_PRESETS.forEach { preset ->
                    FilterChip(
                        selected = false,
                        onClick = { DspRepository.updateState { it.copy(masterComp = preset.params) } },
                        label = { Text(preset.label, fontSize = 10.sp) }
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            StudioSliderRow("Umbral (Threshold)", state.masterComp.thresholdDb, -48f..0f, formatSignedDb(state.masterComp.thresholdDb), StudioColors.Amber) { v ->
                DspRepository.updateState { it.copy(masterComp = it.masterComp.copy(thresholdDb = v)) }
            }
            StudioSliderRow("Ratio", state.masterComp.ratio, 1f..20f, String.format("%.1f:1", state.masterComp.ratio), StudioColors.Amber) { v ->
                DspRepository.updateState { it.copy(masterComp = it.masterComp.copy(ratio = v)) }
            }
            StudioSliderRow("Knee (Codo)", state.masterComp.kneeDb, 0f..40f, formatSignedDb(state.masterComp.kneeDb), StudioColors.Amber) { v ->
                DspRepository.updateState { it.copy(masterComp = it.masterComp.copy(kneeDb = v)) }
            }
            StudioSliderRow("Ataque", state.masterComp.attackMs, 0.5f..200f, String.format("%.1f ms", state.masterComp.attackMs), StudioColors.Amber) { v ->
                DspRepository.updateState { it.copy(masterComp = it.masterComp.copy(attackMs = v)) }
            }
            StudioSliderRow("Release", state.masterComp.releaseMs, 10f..1000f, "${state.masterComp.releaseMs.toInt()} ms", StudioColors.Amber) { v ->
                DspRepository.updateState { it.copy(masterComp = it.masterComp.copy(releaseMs = v)) }
            }
            StudioSliderRow("Makeup Gain", state.masterComp.makeupGainDb, -12f..24f, formatSignedDb(state.masterComp.makeupGainDb), StudioColors.Amber) { v ->
                DspRepository.updateState { it.copy(masterComp = it.masterComp.copy(makeupGainDb = v)) }
            }
            StudioSliderRow("Mezcla Paralela (Wet)", state.masterComp.mix, 0f..100f, "${state.masterComp.mix.toInt()}%", StudioColors.Emerald) { v ->
                DspRepository.updateState { it.copy(masterComp = it.masterComp.copy(mix = v)) }
            }
        }

        StudioCard(
            title = "Ecualizador Gráfico 32 Bandas ISO (16 Hz – 20 kHz)",
            accent = StudioColors.Cyan,
            badge = if (state.eq32Enabled) "ACTIVO" else "APAGADO"
        ) {
            StudioToggleRow("Activar EQ 32 Bandas", "PreEQ nativo independiente del woofer/voces", state.eq32Enabled, StudioColors.Cyan) { v ->
                DspRepository.updateState { it.copy(eq32Enabled = v) }
            }
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                EQ_32_PRESETS.forEach { preset ->
                    FilterChip(
                        selected = false,
                        onClick = {
                            DspRepository.updateState { st ->
                                val next = st.eq32Bands.mapIndexed { i, b ->
                                    b.copy(gainDb = preset.gains.getOrElse(i) { 0f }, enabled = true)
                                }
                                st.copy(eq32Enabled = preset.id != "flat", eq32Bands = next)
                            }
                        },
                        label = { Text(preset.label, fontSize = 10.sp) }
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            state.eq32Bands.forEachIndexed { idx, band ->
                val accent = when {
                    idx < 8 -> StudioColors.Amber
                    idx < 16 -> StudioColors.Emerald
                    idx < 24 -> StudioColors.Violet
                    else -> StudioColors.Cyan
                }
                val isExp = expandedBand == idx
                Column(modifier = Modifier.fillMaxWidth()) {
                    StudioSliderRow(
                        label = "${band.index}. ${band.label} Hz" + if (!band.enabled) " (OFF)" else "",
                        value = band.gainDb,
                        valueRange = -15f..15f,
                        readout = formatSignedDb(band.gainDb),
                        accent = if (band.enabled) accent else StudioColors.Muted
                    ) { v ->
                        DspRepository.updateState { st ->
                            val next = st.eq32Bands.toMutableList()
                            next[idx] = next[idx].copy(gainDb = v, enabled = true)
                            st.copy(eq32Enabled = true, eq32Bands = next)
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(
                            selected = band.enabled,
                            onClick = {
                                DspRepository.updateState { st ->
                                    val next = st.eq32Bands.toMutableList()
                                    next[idx] = next[idx].copy(enabled = !next[idx].enabled)
                                    st.copy(eq32Bands = next)
                                }
                            },
                            label = { Text(if (band.enabled) "ON" else "OFF", fontSize = 9.sp) }
                        )
                        FilterChip(
                            selected = isExp,
                            onClick = { expandedBand = if (isExp) null else idx },
                            label = { Text("Q ${String.format("%.1f", band.q)}", fontSize = 9.sp) }
                        )
                    }
                    if (isExp) {
                        StudioSliderRow("Ancho Q (${band.label} Hz)", band.q, 0.5f..12f, String.format("%.1f", band.q), accent) { v ->
                            DspRepository.updateState { st ->
                                val next = st.eq32Bands.toMutableList()
                                next[idx] = next[idx].copy(q = v)
                                st.copy(eq32Bands = next)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun GuideAndPresetsTabPanel(state: DspState, presets: List<NamedDspPreset>) {
    var presetName by remember { mutableStateOf("") }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // Guardar Preset
        StudioCard(title = "Guardar Todos los Ajustes", accent = StudioColors.Amber) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = presetName,
                    onValueChange = { presetName = it },
                    placeholder = { Text("Nombre del preset", fontSize = 12.sp, color = StudioColors.Muted) },
                    singleLine = true,
                    modifier = Modifier.weight(1f),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = StudioColors.Amber,
                        unfocusedBorderColor = StudioColors.Border,
                        focusedTextColor = StudioColors.Ink,
                        unfocusedTextColor = StudioColors.Ink
                    )
                )
                Button(
                    onClick = {
                        DspRepository.savePreset(presetName)
                        presetName = ""
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = StudioColors.Amber)
                ) {
                    Text("Guardar", color = Color(0xFF0B0D11), fontWeight = FontWeight.Bold)
                }
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = "Guarda los ${state.countActiveModules()} módulos activos (18 woofer, tone, graves, tremor, caja, surround, 16 tambores, 12 platillos, 24 voces, compresor y 32 EQ).",
                color = StudioColors.Muted,
                fontSize = 11.sp
            )
        }

        // Presets Guardados
        StudioCard(title = "Presets Guardados (${presets.size})", accent = StudioColors.Cyan) {
            if (presets.isEmpty()) {
                Text("Aún no tienes presets guardados.", color = StudioColors.Muted, fontSize = 12.sp)
            } else {
                presets.forEach { preset ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 5.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(StudioColors.SurfaceRaised)
                            .border(1.dp, StudioColors.Border, RoundedCornerShape(8.dp))
                            .padding(10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(preset.name, color = StudioColors.Ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            Text("${preset.state.countActiveModules()} módulos · Woofer ${preset.state.woofer.freqHz.toInt()} Hz", color = StudioColors.Muted, fontSize = 10.sp)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Button(
                                onClick = { DspRepository.replaceState(preset.state.copy(bypassed = false)) },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                modifier = Modifier.height(32.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = StudioColors.Amber)
                            ) {
                                Text("Aplicar", color = Color(0xFF0B0D11), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                            OutlinedButton(
                                onClick = { DspRepository.deletePreset(preset.id) },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                modifier = Modifier.height(32.dp)
                            ) {
                                Text("×", color = StudioColors.Danger, fontSize = 13.sp)
                            }
                        }
                    }
                }
            }
        }

        // Guía de Resonancias
        StudioCard(title = "Guía de Resonancias (Vidrios, Pisos y Auto)", accent = StudioColors.Emerald) {
            SURFACE_RESONANCE_GUIDE.forEach { item ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 5.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(StudioColors.SurfaceRaised)
                        .border(1.dp, StudioColors.Border, RoundedCornerShape(8.dp))
                        .padding(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(item.surface, color = StudioColors.Ink, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            Text("${item.freqRange} · Principal ${item.primaryHz.toInt()} Hz / Armónico ${item.harmonicHz.toInt()} Hz", color = StudioColors.Amber, fontSize = 10.sp)
                        }
                        Button(
                            onClick = {
                                val preset = WOOFER_EFFECT_PRESETS.firstOrNull { it.id == item.bestEffectId }
                                if (preset != null) {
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
                            },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            modifier = Modifier.height(30.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = StudioColors.Emerald)
                        ) {
                            Text("Probar", color = Color(0xFF0B0D11), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(item.physicalExplanation, color = StudioColors.Muted, fontSize = 10.sp)
                }
            }
        }
    }
}

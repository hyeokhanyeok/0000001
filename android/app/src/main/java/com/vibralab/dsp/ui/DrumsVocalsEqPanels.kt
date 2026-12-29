package com.vibralab.dsp.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vibralab.dsp.audio.COMP_PRESETS
import com.vibralab.dsp.audio.DEFAULT_CYMBALS
import com.vibralab.dsp.audio.DEFAULT_DRUMS
import com.vibralab.dsp.audio.DEFAULT_EQ_32_BANDS
import com.vibralab.dsp.audio.DEFAULT_VOCAL_MAP
import com.vibralab.dsp.audio.DspRepository
import com.vibralab.dsp.audio.DspState
import com.vibralab.dsp.audio.EQ_32_PRESETS
import com.vibralab.dsp.audio.MasterCompressorParams
import com.vibralab.dsp.audio.NamedDspPreset
import com.vibralab.dsp.audio.SURFACE_RESONANCE_GUIDE
import com.vibralab.dsp.audio.VOCAL_CONTROLS_META
import com.vibralab.dsp.audio.WOOFER_EFFECT_PRESETS
import com.vibralab.dsp.audio.formatEqLabel
import kotlin.math.abs

private data class VocalPresetMeta(val id: String, val label: String, val patch: Map<String, Float>)

private val VOCAL_QUICK_PRESETS = listOf(
    VocalPresetMeta(
        "anti-sub", "Anti-Sub Clara",
        mapOf("hpfHz" to 120f, "clarityDb" to 3.5f, "presenceDb" to 4f, "parallelBoost" to 55f, "midSideFocus" to 78f, "masterVocalDb" to 4f)
    ),
    VocalPresetMeta(
        "broadcast", "Radio / Broadcast",
        mapOf("hpfHz" to 85f, "bodyLowDb" to 3f, "warmthDb" to 2f, "clarityDb" to 3f, "compThresholdDb" to -26f, "compRatio" to 5.5f, "tubeWarmth" to 40f, "microDelayMs" to 12f)
    ),
    VocalPresetMeta(
        "estudio", "Estudio Brillante",
        mapOf("hpfHz" to 100f, "nasalBoxDb" to -2f, "presenceDb" to 3f, "airDb" to 5f, "deEsserDb" to -4f, "vocalExciter" to 45f, "reverbWet" to 28f)
    ),
    VocalPresetMeta(
        "profunda", "Voz Grave",
        mapOf("bodyLowDb" to 4.5f, "warmthDb" to 3f, "pitchSemi" to -3f, "formantShift" to -28f, "tubeWarmth" to 35f, "reverbWet" to 22f)
    )
)

/**
 * Tab 3 — "Batería" (exact parity with web DrumsPanel.tsx:
 * 4x4 drum pad grid + selected drum inspector card with all controls,
 * 4x3 cymbal pad grid + selected cymbal inspector card with all controls).
 */
@Composable
fun DrumsAndCymbalsTabPanel(state: DspState) {
    var selectedDrumIdx by remember { mutableIntStateOf(0) }
    var selectedCymIdx by remember { mutableIntStateOf(0) }
    var showDrumAdvanced by remember { mutableStateOf(false) }
    var showCymAdvanced by remember { mutableStateOf(false) }

    val drum = state.drums.getOrElse(selectedDrumIdx) { state.drums.first() }
    val cym = state.cymbals.getOrElse(selectedCymIdx) { state.cymbals.first() }
    val activeDrums = state.drums.count { it.enabled }
    val activeCymbals = state.cymbals.count { it.enabled }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // 16 Tambores
        StudioCard(
            title = "16 Ajustes de Tambores (sobre la canción)",
            accent = StudioColors.Amber,
            badge = "$activeDrums / ${state.drums.size} activos"
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Toca un pad para esculpir esa banda.", color = StudioColors.Muted, fontSize = 11.sp)
                OutlinedButton(
                    onClick = { DspRepository.updateState { it.copy(drums = DEFAULT_DRUMS) } },
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                    modifier = Modifier.height(28.dp)
                ) {
                    Text("Reset", color = StudioColors.Ink, fontSize = 10.sp)
                }
            }
            Spacer(Modifier.height(8.dp))

            // 4x4 Drum Pad Grid
            state.drums.chunked(4).forEachIndexed { rowIdx, row ->
                Row(modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    row.forEachIndexed { colIdx, item ->
                        val flatIdx = rowIdx * 4 + colIdx
                        val isSel = flatIdx == selectedDrumIdx
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(7.dp))
                                .background(
                                    when {
                                        isSel -> StudioColors.Amber.copy(alpha = 0.16f)
                                        item.enabled -> Color(0xFF151A24)
                                        else -> Color(0xFF0D1016)
                                    }
                                )
                                .border(
                                    1.dp,
                                    when {
                                        isSel -> StudioColors.Amber
                                        item.enabled -> StudioColors.Amber.copy(alpha = 0.45f)
                                        else -> StudioColors.Border
                                    },
                                    RoundedCornerShape(7.dp)
                                )
                                .clickable { selectedDrumIdx = flatIdx }
                                .padding(horizontal = 6.dp, vertical = 7.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("T${String.format("%02d", item.index)}", color = StudioColors.Muted, fontFamily = FontFamily.Monospace, fontSize = 8.sp)
                                Text(if (item.enabled) "ON" else "OFF", color = if (item.enabled) StudioColors.Amber else Color(0xFF5F6778), fontFamily = FontFamily.Monospace, fontSize = 8.sp, fontWeight = FontWeight.Bold)
                            }
                            Text(item.shortName, color = StudioColors.Ink, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                text = "${(item.basePitchHz * item.pitch).toInt()}Hz · ${if (item.gainDb >= 0) "+" else ""}${String.format("%.1f", item.gainDb)}",
                                color = if (item.enabled) StudioColors.Amber else Color(0xFF7B8498),
                                fontFamily = FontFamily.Monospace,
                                fontSize = 8.sp,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(6.dp))

            // Selected Drum Inspector
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0xFF0D1016))
                    .border(1.dp, StudioColors.Border, RoundedCornerShape(8.dp))
                    .padding(10.dp)
            ) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Banda Tambor ${String.format("%02d", drum.index)} / 16", color = StudioColors.Amber, fontFamily = FontFamily.Monospace, fontSize = 10.sp)
                        Text(drum.name, color = StudioColors.Ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    }
                    Button(
                        onClick = {
                            DspRepository.updateState { st ->
                                val next = st.drums.toMutableList()
                                next[selectedDrumIdx] = next[selectedDrumIdx].copy(enabled = !drum.enabled)
                                st.copy(drums = next)
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = if (drum.enabled) StudioColors.Amber else Color(0xFF161A23)),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                        modifier = Modifier.height(30.dp)
                    ) {
                        Text(if (drum.enabled) "Activo" else "Apagado", color = if (drum.enabled) Color(0xFF0B0D11) else StudioColors.Ink, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
                Spacer(Modifier.height(6.dp))
                StudioSliderRow("Realce en la canción", drum.gainDb, -12f..12f, formatSignedDb(drum.gainDb), StudioColors.Amber) { v ->
                    DspRepository.updateState { st ->
                        val next = st.drums.toMutableList(); next[selectedDrumIdx] = next[selectedDrumIdx].copy(gainDb = v, enabled = true); st.copy(drums = next)
                    }
                }
                StudioSliderRow("Frecuencia objetivo", drum.pitch, 0.5f..2f, formatHz(drum.basePitchHz * drum.pitch), StudioColors.Amber) { v ->
                    DspRepository.updateState { st ->
                        val next = st.drums.toMutableList(); next[selectedDrumIdx] = next[selectedDrumIdx].copy(pitch = v); st.copy(drums = next)
                    }
                }
                StudioSliderRow("Ancho de banda (Q)", drum.q, 0.5f..8f, String.format("%.1f", drum.q), StudioColors.Amber) { v ->
                    DspRepository.updateState { st ->
                        val next = st.drums.toMutableList(); next[selectedDrumIdx] = next[selectedDrumIdx].copy(q = v); st.copy(drums = next)
                    }
                }
                StudioSliderRow("Peso sub-grave", drum.subWeight * 100f, 0f..100f, "${(drum.subWeight * 100f).toInt()}%", StudioColors.Amber) { v ->
                    DspRepository.updateState { st ->
                        val next = st.drums.toMutableList(); next[selectedDrumIdx] = next[selectedDrumIdx].copy(subWeight = v / 100f); st.copy(drums = next)
                    }
                }
                FilterChip(
                    selected = showDrumAdvanced,
                    onClick = { showDrumAdvanced = !showDrumAdvanced },
                    label = { Text(if (showDrumAdvanced) "Ocultar extras" else "Ataque · Drive · Corte tono · Vol · Pan", fontSize = 10.sp) }
                )
                if (showDrumAdvanced) {
                    StudioSliderRow("Ataque", drum.attack * 100f, 0f..100f, "${(drum.attack * 100f).toInt()}%", StudioColors.Amber) { v ->
                        DspRepository.updateState { st ->
                            val next = st.drums.toMutableList(); next[selectedDrumIdx] = next[selectedDrumIdx].copy(attack = v / 100f); st.copy(drums = next)
                        }
                    }
                    StudioSliderRow("Drive", drum.drive * 100f, 0f..100f, "${(drum.drive * 100f).toInt()}%", StudioColors.Amber) { v ->
                        DspRepository.updateState { st ->
                            val next = st.drums.toMutableList(); next[selectedDrumIdx] = next[selectedDrumIdx].copy(drive = v / 100f); st.copy(drums = next)
                        }
                    }
                    StudioSliderRow("Corte tono", drum.toneHz, 60f..12000f, formatHz(drum.toneHz), StudioColors.Amber) { v ->
                        DspRepository.updateState { st ->
                            val next = st.drums.toMutableList(); next[selectedDrumIdx] = next[selectedDrumIdx].copy(toneHz = v); st.copy(drums = next)
                        }
                    }
                    StudioSliderRow("Volumen", drum.volume * 100f, 0f..140f, "${(drum.volume * 100f).toInt()}%", StudioColors.Amber) { v ->
                        DspRepository.updateState { st ->
                            val next = st.drums.toMutableList(); next[selectedDrumIdx] = next[selectedDrumIdx].copy(volume = v / 100f); st.copy(drums = next)
                        }
                    }
                    StudioSliderRow("Pan", drum.pan, -1f..1f, String.format("%.2f", drum.pan), StudioColors.Cyan) { v ->
                        DspRepository.updateState { st ->
                            val next = st.drums.toMutableList(); next[selectedDrumIdx] = next[selectedDrumIdx].copy(pan = v); st.copy(drums = next)
                        }
                    }
                }
            }
        }

        // 12 Platillos
        StudioCard(
            title = "12 Ajustes de Platillos (sobre la canción)",
            accent = StudioColors.Cyan,
            badge = "$activeCymbals / ${state.cymbals.size} activos"
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Controla brillo de hi-hats, crashes, rides y gong.", color = StudioColors.Muted, fontSize = 11.sp)
                OutlinedButton(
                    onClick = { DspRepository.updateState { it.copy(cymbals = DEFAULT_CYMBALS) } },
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                    modifier = Modifier.height(28.dp)
                ) {
                    Text("Reset", color = StudioColors.Ink, fontSize = 10.sp)
                }
            }
            Spacer(Modifier.height(8.dp))

            // 4x3 Cymbal Pad Grid
            state.cymbals.chunked(4).forEachIndexed { rowIdx, row ->
                Row(modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    row.forEachIndexed { colIdx, item ->
                        val flatIdx = rowIdx * 4 + colIdx
                        val isSel = flatIdx == selectedCymIdx
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(7.dp))
                                .background(
                                    when {
                                        isSel -> StudioColors.Cyan.copy(alpha = 0.16f)
                                        item.enabled -> Color(0xFF151A24)
                                        else -> Color(0xFF0D1016)
                                    }
                                )
                                .border(
                                    1.dp,
                                    when {
                                        isSel -> StudioColors.Cyan
                                        item.enabled -> StudioColors.Cyan.copy(alpha = 0.45f)
                                        else -> StudioColors.Border
                                    },
                                    RoundedCornerShape(7.dp)
                                )
                                .clickable { selectedCymIdx = flatIdx }
                                .padding(horizontal = 6.dp, vertical = 7.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("P${String.format("%02d", item.index)}", color = StudioColors.Muted, fontFamily = FontFamily.Monospace, fontSize = 8.sp)
                                Text(if (item.enabled) "ON" else "OFF", color = if (item.enabled) StudioColors.Cyan else Color(0xFF5F6778), fontFamily = FontFamily.Monospace, fontSize = 8.sp, fontWeight = FontWeight.Bold)
                            }
                            Text(item.shortName, color = StudioColors.Ink, fontSize = 10.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                text = "${if (item.gainDb >= 0) "+" else ""}${String.format("%.1f", item.gainDb)} dB",
                                color = if (item.enabled) StudioColors.Cyan else Color(0xFF7B8498),
                                fontFamily = FontFamily.Monospace,
                                fontSize = 8.sp,
                                maxLines = 1
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(6.dp))

            // Selected Cymbal Inspector
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0xFF0D1016))
                    .border(1.dp, StudioColors.Border, RoundedCornerShape(8.dp))
                    .padding(10.dp)
            ) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Banda Platillo ${String.format("%02d", cym.index)} / 12", color = StudioColors.Cyan, fontFamily = FontFamily.Monospace, fontSize = 10.sp)
                        Text(cym.name, color = StudioColors.Ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    }
                    Button(
                        onClick = {
                            DspRepository.updateState { st ->
                                val next = st.cymbals.toMutableList()
                                next[selectedCymIdx] = next[selectedCymIdx].copy(enabled = !cym.enabled)
                                st.copy(cymbals = next)
                            }
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = if (cym.enabled) StudioColors.Cyan else Color(0xFF161A23)),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                        modifier = Modifier.height(30.dp)
                    ) {
                        Text(if (cym.enabled) "Activo" else "Apagado", color = if (cym.enabled) Color(0xFF0B0D11) else StudioColors.Ink, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
                Spacer(Modifier.height(6.dp))
                StudioSliderRow("Realce en la canción", cym.gainDb, -12f..12f, formatSignedDb(cym.gainDb), StudioColors.Cyan) { v ->
                    DspRepository.updateState { st ->
                        val next = st.cymbals.toMutableList(); next[selectedCymIdx] = next[selectedCymIdx].copy(gainDb = v, enabled = true); st.copy(cymbals = next)
                    }
                }
                StudioSliderRow("Frecuencia objetivo", cym.pitch, 0.5f..2f, formatHz(cym.baseFreqHz * cym.pitch), StudioColors.Cyan) { v ->
                    DspRepository.updateState { st ->
                        val next = st.cymbals.toMutableList(); next[selectedCymIdx] = next[selectedCymIdx].copy(pitch = v); st.copy(cymbals = next)
                    }
                }
                StudioSliderRow("Ancho de banda (Q)", cym.q, 0.5f..8f, String.format("%.1f", cym.q), StudioColors.Cyan) { v ->
                    DspRepository.updateState { st ->
                        val next = st.cymbals.toMutableList(); next[selectedCymIdx] = next[selectedCymIdx].copy(q = v); st.copy(cymbals = next)
                    }
                }
                FilterChip(
                    selected = showCymAdvanced,
                    onClick = { showCymAdvanced = !showCymAdvanced },
                    label = { Text(if (showCymAdvanced) "Ocultar extras" else "Brillo · Ataque · Volumen · Pan", fontSize = 10.sp) }
                )
                if (showCymAdvanced) {
                    StudioSliderRow("Brillo", cym.brightness * 100f, 0f..100f, "${(cym.brightness * 100f).toInt()}%", StudioColors.Cyan) { v ->
                        DspRepository.updateState { st ->
                            val next = st.cymbals.toMutableList(); next[selectedCymIdx] = next[selectedCymIdx].copy(brightness = v / 100f); st.copy(cymbals = next)
                        }
                    }
                    StudioSliderRow("Ataque", cym.attack * 100f, 0f..100f, "${(cym.attack * 100f).toInt()}%", StudioColors.Cyan) { v ->
                        DspRepository.updateState { st ->
                            val next = st.cymbals.toMutableList(); next[selectedCymIdx] = next[selectedCymIdx].copy(attack = v / 100f); st.copy(cymbals = next)
                        }
                    }
                    StudioSliderRow("Volumen", cym.volume * 100f, 0f..120f, "${(cym.volume * 100f).toInt()}%", StudioColors.Cyan) { v ->
                        DspRepository.updateState { st ->
                            val next = st.cymbals.toMutableList(); next[selectedCymIdx] = next[selectedCymIdx].copy(volume = v / 100f); st.copy(cymbals = next)
                        }
                    }
                    StudioSliderRow("Pan", cym.pan, -1f..1f, String.format("%.2f", cym.pan), StudioColors.Cyan) { v ->
                        DspRepository.updateState { st ->
                            val next = st.cymbals.toMutableList(); next[selectedCymIdx] = next[selectedCymIdx].copy(pan = v); st.copy(cymbals = next)
                        }
                    }
                }
            }
        }
    }
}

/**
 * Tab 4 — "Voces 24" (exact parity with web VoicesPanel.tsx:
 * 4 quick vocal presets + Restablecer 24 + 4 numbered groups in sky-blue accent).
 */
@Composable
fun VocalsTabPanel(state: DspState) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        StudioCard(title = "24 Ajustes de Voces, Tonos y Frecuencias", accent = StudioColors.Cyan) {
            Text(
                text = "Procesa la voz en paralelo al subwoofer: puedes subir los graves sin aplastar la voz.",
                color = StudioColors.Muted,
                fontSize = 11.sp
            )
            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                VOCAL_QUICK_PRESETS.forEach { preset ->
                    FilterChip(
                        selected = false,
                        onClick = {
                            DspRepository.updateState { st ->
                                val merged = DEFAULT_VOCAL_MAP.toMutableMap().apply { putAll(preset.patch) }
                                st.copy(vocal = merged)
                            }
                        },
                        label = { Text(preset.label, fontSize = 10.sp) }
                    )
                }
                OutlinedButton(
                    onClick = { DspRepository.updateState { it.copy(vocal = DEFAULT_VOCAL_MAP) } },
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                    modifier = Modifier.height(32.dp)
                ) {
                    Text("Restablecer 24", color = StudioColors.Ink, fontSize = 10.sp)
                }
            }
        }

        for ((groupId, groupLabel) in listOf(
            "rango" to "Grupo 1 — Rango y Presencia Vocal (01–06)",
            "tonos" to "Grupo 2 — Tonos, Brillo y Formantes (07–12)",
            "dinamica" to "Grupo 3 — Dinámica y Separación Anti-Bajada (13–18)",
            "efectos" to "Grupo 4 — Efectos, Espacio y Color Vocal (19–24)"
        )) {
            StudioCard(title = groupLabel, accent = StudioColors.Cyan) {
                VOCAL_CONTROLS_META.filter { it.group == groupId }.forEach { meta ->
                    val value = state.vocalValue(meta.id)
                    val readout = if (meta.step >= 1f) "${value.toInt()} ${meta.unit}" else String.format("%.1f %s", value, meta.unit)
                    StudioSliderRow(
                        label = "${String.format("%02d", meta.number)}. ${meta.label}",
                        subtitle = meta.hint,
                        value = value,
                        valueRange = meta.min..meta.max,
                        readout = readout,
                        accent = StudioColors.Cyan
                    ) { v -> DspRepository.updateState { it.updateVocal(meta.id, v) } }
                }
            }
        }
    }
}

/**
 * Tab 5 — "Comp / 32 EQ" (exact parity with web CompressorEqPanel.tsx:
 * Compresor Maestro with 4 presets + GR bar meter + 7 sliders,
 * 32-Band EQ with response curve canvas + 32 interactive bar faders + selected-band inspector with exact Hz slider).
 */
@Composable
fun CompEq32TabPanel(state: DspState) {
    var selectedBandIdx by remember { mutableIntStateOf(0) }
    val selectedBand = state.eq32Bands.getOrElse(selectedBandIdx) { state.eq32Bands.first() }
    val activeModifiedCount = state.eq32Bands.count { it.enabled && abs(it.gainDb) > 0.05f }

    // Approximate visual gain-reduction readout from compressor parameters when active
    val estGrDb = if (state.masterComp.enabled && state.masterComp.ratio > 1.05f && state.masterComp.thresholdDb < -1f) {
        val over = ((-state.masterComp.thresholdDb - 6f).coerceAtLeast(0f))
        val wet = (state.masterComp.mix / 100f)
        -((over * (1f - 1f / state.masterComp.ratio) * wet * 0.45f).coerceIn(0f, 24f))
    } else 0f

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // 1) Compresor Maestro
        StudioCard(
            title = "Compresor Maestro (sobre toda la canción)",
            accent = StudioColors.Amber,
            badge = if (state.masterComp.enabled) "ACTIVO" else "OFF"
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { DspRepository.updateState { it.copy(masterComp = MasterCompressorParams()) } },
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    modifier = Modifier.height(32.dp)
                ) {
                    Text("Reset", color = StudioColors.Ink, fontSize = 11.sp)
                }
                Button(
                    onClick = { DspRepository.updateState { it.copy(masterComp = it.masterComp.copy(enabled = !it.masterComp.enabled)) } },
                    colors = ButtonDefaults.buttonColors(containerColor = if (state.masterComp.enabled) StudioColors.Amber else Color(0xFF161A23)),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                    modifier = Modifier.height(32.dp)
                ) {
                    Text(
                        if (state.masterComp.enabled) "Compresor activo" else "Activar",
                        color = if (state.masterComp.enabled) Color(0xFF0B0D11) else StudioColors.Ink,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
            Spacer(Modifier.height(6.dp))
            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                COMP_PRESETS.forEach { preset ->
                    FilterChip(
                        selected = false,
                        onClick = { DspRepository.updateState { it.copy(masterComp = preset.params.copy(enabled = true)) } },
                        label = { Text(preset.label, fontSize = 10.sp) }
                    )
                }
            }
            Spacer(Modifier.height(6.dp))

            // Gain Reduction Meter
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(6.dp))
                    .background(Color(0xFF0D1016))
                    .border(1.dp, StudioColors.Border, RoundedCornerShape(6.dp))
                    .padding(horizontal = 10.dp, vertical = 7.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text("Reducción (GR)", color = StudioColors.Muted, fontSize = 10.sp)
                Text(
                    String.format("%.1f dB", estGrDb),
                    color = if (estGrDb < -0.5f) StudioColors.Amber else StudioColors.Muted,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Box(modifier = Modifier.weight(1f).height(6.dp).clip(RoundedCornerShape(3.dp)).background(Color(0xFF1C212C))) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth((abs(estGrDb) / 24f).coerceIn(0f, 1f))
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(3.dp))
                            .background(StudioColors.Amber)
                    )
                }
            }

            Spacer(Modifier.height(6.dp))
            StudioSliderRow("Umbral (Threshold)", state.masterComp.thresholdDb, -48f..0f, formatSignedDb(state.masterComp.thresholdDb), StudioColors.Amber) { v ->
                DspRepository.updateState { it.copy(masterComp = it.masterComp.copy(thresholdDb = v, enabled = true)) }
            }
            StudioSliderRow("Ratio", state.masterComp.ratio, 1f..20f, String.format("%.1f:1", state.masterComp.ratio), StudioColors.Amber) { v ->
                DspRepository.updateState { it.copy(masterComp = it.masterComp.copy(ratio = v, enabled = true)) }
            }
            StudioSliderRow("Rodilla (Knee)", state.masterComp.kneeDb, 0f..40f, formatSignedDb(state.masterComp.kneeDb), StudioColors.Amber) { v ->
                DspRepository.updateState { it.copy(masterComp = it.masterComp.copy(kneeDb = v, enabled = true)) }
            }
            StudioSliderRow("Ataque (Attack)", state.masterComp.attackMs, 0.5f..200f, String.format("%.1f ms", state.masterComp.attackMs), StudioColors.Amber) { v ->
                DspRepository.updateState { it.copy(masterComp = it.masterComp.copy(attackMs = v, enabled = true)) }
            }
            StudioSliderRow("Liberación (Release)", state.masterComp.releaseMs, 10f..1000f, "${state.masterComp.releaseMs.toInt()} ms", StudioColors.Amber) { v ->
                DspRepository.updateState { it.copy(masterComp = it.masterComp.copy(releaseMs = v, enabled = true)) }
            }
            StudioSliderRow("Ganancia (Makeup)", state.masterComp.makeupGainDb, -12f..24f, formatSignedDb(state.masterComp.makeupGainDb), StudioColors.Amber) { v ->
                DspRepository.updateState { it.copy(masterComp = it.masterComp.copy(makeupGainDb = v, enabled = true)) }
            }
            StudioSliderRow("Mezcla paralela (Wet)", state.masterComp.mix, 0f..100f, "${state.masterComp.mix.toInt()}%", StudioColors.Cyan) { v ->
                DspRepository.updateState { it.copy(masterComp = it.masterComp.copy(mix = v, enabled = true)) }
            }
        }

        // 2) Ecualizador de 32 Bandas (16 Hz – 20 kHz)
        StudioCard(
            title = "Ecualizador de 32 Bandas (16 Hz – 20 kHz)",
            accent = StudioColors.Amber,
            badge = "$activeModifiedCount / 32 movidas"
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = { DspRepository.updateState { it.copy(eq32Enabled = false, eq32Bands = DEFAULT_EQ_32_BANDS) } },
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    modifier = Modifier.height(32.dp)
                ) {
                    Text("Plana 0 dB", color = StudioColors.Ink, fontSize = 11.sp)
                }
                Button(
                    onClick = { DspRepository.updateState { it.copy(eq32Enabled = !it.eq32Enabled) } },
                    colors = ButtonDefaults.buttonColors(containerColor = if (state.eq32Enabled) StudioColors.Amber else Color(0xFF161A23)),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                    modifier = Modifier.height(32.dp)
                ) {
                    Text(
                        if (state.eq32Enabled) "EQ 32 activo" else "Activar EQ",
                        color = if (state.eq32Enabled) Color(0xFF0B0D11) else StudioColors.Ink,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
            Spacer(Modifier.height(6.dp))

            // 6 Presets
            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                EQ_32_PRESETS.forEach { preset ->
                    FilterChip(
                        selected = false,
                        onClick = {
                            DspRepository.updateState { st ->
                                val next = DEFAULT_EQ_32_BANDS.mapIndexed { i, b ->
                                    b.copy(gainDb = preset.gains.getOrElse(i) { 0f }, enabled = true)
                                }
                                st.copy(eq32Enabled = preset.id != "flat", eq32Bands = next)
                            }
                        },
                        label = { Text(preset.label, fontSize = 10.sp) }
                    )
                }
            }
            Spacer(Modifier.height(8.dp))

            // Response Curve Preview Canvas
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(82.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0xFF0D1016))
                    .border(1.dp, StudioColors.Border, RoundedCornerShape(8.dp))
                    .padding(horizontal = 6.dp, vertical = 4.dp)
            ) {
                Canvas(modifier = Modifier.fillMaxWidth().height(74.dp)) {
                    val w = size.width
                    val h = size.height
                    val midY = h / 2f
                    drawLine(
                        Color.White.copy(alpha = 0.14f), Offset(0f, midY), Offset(w, midY), 1.dp.toPx(),
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
                    )
                    val path = Path()
                    val fill = Path()
                    state.eq32Bands.forEachIndexed { i, band ->
                        val x = (i.toFloat() / 31f) * w
                        val eff = if (state.eq32Enabled && band.enabled) band.gainDb else 0f
                        val y = midY - (eff.coerceIn(-15f, 15f) / 15f) * (h * 0.42f)
                        if (i == 0) {
                            path.moveTo(x, y)
                            fill.moveTo(x, midY)
                            fill.lineTo(x, y)
                        } else {
                            path.lineTo(x, y)
                            fill.lineTo(x, y)
                        }
                    }
                    fill.lineTo(w, midY)
                    fill.close()
                    drawPath(fill, color = (if (state.eq32Enabled) StudioColors.Amber else StudioColors.Muted).copy(alpha = 0.18f))
                    drawPath(path, color = if (state.eq32Enabled) StudioColors.Amber else StudioColors.Muted, style = Stroke(2.dp.toPx()))
                }
            }

            Spacer(Modifier.height(8.dp))

            // Scrollable 32 Interactive Mini-Fader Bars (tap any bar to inspect & edit!)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                state.eq32Bands.forEachIndexed { idx, band ->
                    val isSel = idx == selectedBandIdx
                    val isSub = band.freqHz <= 63f
                    val isVocal = band.freqHz in 315f..4000f
                    val accent = when {
                        !band.enabled -> Color(0xFF4B5563)
                        isSub -> StudioColors.Amber
                        isVocal -> StudioColors.Cyan
                        else -> Color(0xFFCBD5E1)
                    }
                    Column(
                        modifier = Modifier
                            .width(34.dp)
                            .clip(RoundedCornerShape(6.dp))
                            .background(if (isSel) StudioColors.Amber.copy(alpha = 0.14f) else Color(0xFF0D1016))
                            .border(1.dp, if (isSel) StudioColors.Amber else StudioColors.Border, RoundedCornerShape(6.dp))
                            .clickable { selectedBandIdx = idx }
                            .padding(vertical = 5.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Text(
                            text = if (band.gainDb > 0f) "+${band.gainDb.toInt()}" else "${band.gainDb.toInt()}",
                            color = accent,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 8.sp
                        )
                        Box(
                            modifier = Modifier
                                .width(6.dp)
                                .height(46.dp)
                                .clip(RoundedCornerShape(3.dp))
                                .background(Color(0xFF1C212C))
                        ) {
                            val norm = (band.gainDb.coerceIn(-15f, 15f) / 15f)
                            val frac = (abs(norm) * 0.5f).coerceAtLeast(0.04f)
                            Box(
                                modifier = Modifier
                                    .align(if (norm >= 0f) Alignment.TopCenter else Alignment.BottomCenter)
                                    .padding(top = if (norm >= 0f) ((0.5f - frac) * 46f).dp else 0.dp, bottom = if (norm < 0f) ((0.5f - frac) * 46f).dp else 0.dp)
                                    .width(6.dp)
                                    .height((frac * 46f).dp)
                                    .clip(RoundedCornerShape(3.dp))
                                    .background(accent)
                            )
                        }
                        Text(
                            text = band.label,
                            color = if (isSub) StudioColors.Amber else if (isVocal) StudioColors.Cyan else StudioColors.Muted,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 8.sp,
                            maxLines = 1
                        )
                    }
                }
            }

            Spacer(Modifier.height(8.dp))

            // Selected Band Fine Parametric Inspector (EXACTLY matching web: Gain, Exact Frequency, Q!)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0xFF0D1016))
                    .border(1.dp, StudioColors.Border, RoundedCornerShape(8.dp))
                    .padding(10.dp)
            ) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Banda ${String.format("%02d", selectedBand.index)} / 32", color = StudioColors.Amber, fontFamily = FontFamily.Monospace, fontSize = 10.sp)
                        Text(
                            "${formatHz(selectedBand.freqHz)} (${freqToNoteLabel(selectedBand.freqHz)})",
                            color = StudioColors.Ink,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedButton(
                            onClick = {
                                val def = DEFAULT_EQ_32_BANDS[selectedBandIdx]
                                DspRepository.updateState { st ->
                                    val next = st.eq32Bands.toMutableList()
                                    next[selectedBandIdx] = next[selectedBandIdx].copy(gainDb = 0f, q = 4.3f, freqHz = def.freqHz, label = def.label)
                                    st.copy(eq32Bands = next)
                                }
                            },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                            modifier = Modifier.height(28.dp)
                        ) {
                            Text("Reset", color = StudioColors.Ink, fontSize = 10.sp)
                        }
                        Button(
                            onClick = {
                                DspRepository.updateState { st ->
                                    val next = st.eq32Bands.toMutableList()
                                    next[selectedBandIdx] = next[selectedBandIdx].copy(enabled = !selectedBand.enabled)
                                    st.copy(eq32Bands = next)
                                }
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = if (selectedBand.enabled) StudioColors.Amber else Color(0xFF161A23)),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                            modifier = Modifier.height(28.dp)
                        ) {
                            Text(if (selectedBand.enabled) "Activa" else "Silenciada", color = if (selectedBand.enabled) Color(0xFF0B0D11) else StudioColors.Ink, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
                Spacer(Modifier.height(6.dp))
                StudioSliderRow("Ganancia de banda", selectedBand.gainDb, -15f..15f, formatSignedDb(selectedBand.gainDb), StudioColors.Amber) { v ->
                    DspRepository.updateState { st ->
                        val next = st.eq32Bands.toMutableList()
                        next[selectedBandIdx] = next[selectedBandIdx].copy(gainDb = v, enabled = true)
                        st.copy(eq32Enabled = true, eq32Bands = next)
                    }
                }
                StudioSliderRow(
                    label = "Frecuencia exacta",
                    value = logFreqToNorm(selectedBand.freqHz, 16f, 20000f),
                    valueRange = 0f..1f,
                    readout = formatHz(selectedBand.freqHz),
                    accent = StudioColors.Cyan
                ) { norm ->
                    val hz = normToLogFreq(norm, 16f, 20000f)
                    DspRepository.updateState { st ->
                        val next = st.eq32Bands.toMutableList()
                        next[selectedBandIdx] = next[selectedBandIdx].copy(freqHz = hz, label = formatEqLabel(hz))
                        st.copy(eq32Bands = next)
                    }
                }
                StudioSliderRow("Ancho de banda (Q)", selectedBand.q, 0.5f..12f, String.format("%.1f", selectedBand.q), StudioColors.Amber) { v ->
                    DspRepository.updateState { st ->
                        val next = st.eq32Bands.toMutableList()
                        next[selectedBandIdx] = next[selectedBandIdx].copy(q = v)
                        st.copy(eq32Bands = next)
                    }
                }
            }
        }
    }
}

/**
 * Tab 6 — "Guía" (exact parity with web GuidePanel.tsx:
 * Anti-ducking explanation & toggle,
 * Resonance table with 1-tap "Aplicar XX Hz" jumping back to Graves,
 * 3 physical explanation cards,
 * Saved presets list).
 */
@Composable
fun GuideAndPresetsTabPanel(
    state: DspState,
    presets: List<NamedDspPreset>,
    onApplySurfaceAndGoGraves: (Float, String) -> Unit
) {
    val ducking = state.bass.routingMode == "classic_ducking"

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        // 1) Anti-ducking explanation
        StudioCard(title = "¿Por qué al subir el subwoofer baja el volumen de la voz?", accent = StudioColors.Cyan) {
            Text(
                text = "Cuando un ecualizador común envía todo junto a un solo limitador final, los sub-graves disparan el limitador y aplastan toda la canción. VibraLab separa Sub-Woofer, Voz y Brillo en rutas paralelas.",
                color = StudioColors.Muted,
                fontSize = 11.sp
            )
            Spacer(Modifier.height(8.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Button(
                    onClick = { DspRepository.updateState { it.copy(bass = it.bass.copy(routingMode = "parallel_protected")) } },
                    colors = ButtonDefaults.buttonColors(containerColor = if (!ducking) StudioColors.Cyan else Color(0xFF161A23)),
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 6.dp)
                ) {
                    Text("Paralelo arreglado", color = if (!ducking) Color(0xFF0B0D11) else StudioColors.Ink, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                }
                Button(
                    onClick = { DspRepository.updateState { it.copy(bass = it.bass.copy(routingMode = "classic_ducking")) } },
                    colors = ButtonDefaults.buttonColors(containerColor = if (ducking) Color(0xFFFB7185) else Color(0xFF161A23)),
                    modifier = Modifier.weight(1f),
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 6.dp)
                ) {
                    Text("Simular fallo clásico", color = if (ducking) Color.White else StudioColors.Ink, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                }
            }
        }

        // 2) Surface Resonance Table
        StudioCard(title = "Qué frecuencias vibran vidrios, pisos y paredes", accent = StudioColors.Amber) {
            SURFACE_RESONANCE_GUIDE.forEach { item ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 4.dp)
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
                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                            Text(item.surface, color = StudioColors.Ink, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            Text("${item.freqRange} · ${item.primaryHz.toInt()} / ${item.harmonicHz.toInt()} Hz · ${item.effectName}", color = StudioColors.Amber, fontFamily = FontFamily.Monospace, fontSize = 10.sp)
                        }
                        Button(
                            onClick = {
                                val preset = WOOFER_EFFECT_PRESETS.firstOrNull { it.id == item.bestEffectId }
                                if (preset != null) {
                                    onApplySurfaceAndGoGraves(item.primaryHz, preset.id)
                                }
                            },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            modifier = Modifier.height(30.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = StudioColors.Amber)
                        ) {
                            Text("Aplicar ${item.primaryHz.toInt()} Hz", color = Color(0xFF0B0D11), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                    Text(item.physicalExplanation, color = StudioColors.Muted, fontSize = 10.sp)
                }
            }
        }

        // 3) 3 Explanation cards
        StudioCard(title = "Por qué funcionan los modos Super-Woofer Loud", accent = StudioColors.Emerald) {
            Text("• Sub-graves puros: una onda senoidal pura de 25 Hz casi no la reproducen bocinas pequeñas. Al sumar armónicos x2 y x3 (50/75 Hz) se escucha fuerte en cualquier equipo.", color = StudioColors.Muted, fontSize = 11.sp)
            Spacer(Modifier.height(4.dp))
            Text("• Super-Woofer Loud: mantiene la onda sub-grave real y en paralelo agrega saturación armónica limpia para sonar el doble de potente.", color = StudioColors.Muted, fontSize = 11.sp)
            Spacer(Modifier.height(4.dp))
            Text("• Prueba segura: empieza con el volumen maestro al 40–60% cuando pruebes ondas continuas debajo de 30 Hz.", color = StudioColors.Muted, fontSize = 11.sp)
        }

        // 4) Presets Guardados management
        if (presets.isNotEmpty()) {
            StudioCard(title = "Presets Guardados (${presets.size})", accent = StudioColors.Cyan) {
                presets.forEach { preset ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 4.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(Color(0xFF0D1016))
                            .border(1.dp, StudioColors.Border, RoundedCornerShape(8.dp))
                            .padding(10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(preset.name, color = StudioColors.Ink, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            Text("${preset.state.countActiveModules()} módulos · Woofer ${preset.state.woofer.freqHz.toInt()} Hz", color = StudioColors.Muted, fontSize = 10.sp)
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Button(
                                onClick = { DspRepository.replaceState(preset.state.copy(bypassed = false)) },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                modifier = Modifier.height(30.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = StudioColors.Amber)
                            ) {
                                Text("Aplicar", color = Color(0xFF0B0D11), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            }
                            OutlinedButton(
                                onClick = { DspRepository.deletePreset(preset.id) },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                                modifier = Modifier.height(30.dp)
                            ) {
                                Text("×", color = StudioColors.Danger, fontSize = 13.sp)
                            }
                        }
                    }
                }
            }
        }
    }
}

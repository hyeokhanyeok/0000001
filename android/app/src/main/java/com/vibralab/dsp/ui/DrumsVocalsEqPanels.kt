package com.vibralab.dsp.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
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
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.ui.input.pointer.pointerInput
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
import com.vibralab.dsp.audio.SEQUENCER_PATTERNS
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
 * Tab 3 — "Batería" (2-column spacious pad grids, 4 SEQUENCER_PATTERNS presets,
 * full Drum & Cymbal inspectors with Decay & all controls always accessible).
 */
@Composable
fun DrumsAndCymbalsTabPanel(state: DspState) {
    var selectedDrumIdx by remember { mutableIntStateOf(0) }
    var selectedCymIdx by remember { mutableIntStateOf(0) }
    var activePatternId by remember { mutableStateOf<String?>(null) }

    val drum = state.drums.getOrElse(selectedDrumIdx) { state.drums.first() }
    val cym = state.cymbals.getOrElse(selectedCymIdx) { state.cymbals.first() }
    val defDrum = DEFAULT_DRUMS.getOrElse(selectedDrumIdx) { DEFAULT_DRUMS.first() }
    val defCym = DEFAULT_CYMBALS.getOrElse(selectedCymIdx) { DEFAULT_CYMBALS.first() }
    val activeDrums = state.drums.count { it.enabled }
    val activeCymbals = state.cymbals.count { it.enabled }

    Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
        // 0) 4 Patrones de pegada rápida (matching web SEQUENCER_PATTERNS)
        StudioCard(
            title = "Patrones de Percusión Rápida (4)",
            accent = StudioColors.Amber,
            subtitle = "Activa al instante combinaciones clásicas de bombos, cajas y platillos sobre la canción."
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SEQUENCER_PATTERNS.chunked(2).forEach { pair ->
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        pair.forEach { pat ->
                            val sel = activePatternId == pat.id
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(if (sel) StudioColors.Amber.copy(alpha = 0.14f) else Color(0xFF0D1016))
                                    .border(1.dp, if (sel) StudioColors.Amber else StudioColors.Border, RoundedCornerShape(10.dp))
                                    .clickable {
                                        activePatternId = pat.id
                                        DspRepository.updateState { st ->
                                            val nextDrums = st.drums.map { d ->
                                                val boost = pat.drumBoosts[d.id]
                                                if (boost != null) d.copy(enabled = true, gainDb = boost)
                                                else d.copy(enabled = false, gainDb = 0f)
                                            }
                                            val nextCymbals = st.cymbals.map { c ->
                                                val boost = pat.cymbalBoosts[c.id]
                                                if (boost != null) c.copy(enabled = true, gainDb = boost)
                                                else c.copy(enabled = false, gainDb = 0f)
                                            }
                                            st.copy(bypassed = false, drums = nextDrums, cymbals = nextCymbals)
                                        }
                                    }
                                    .padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Text(pat.name, color = if (sel) StudioColors.Amber else StudioColors.Ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                Text("${pat.bpm} BPM · ${pat.drumBoosts.size} tamb. / ${pat.cymbalBoosts.size} plat.", color = StudioColors.Muted, fontFamily = FontFamily.Monospace, fontSize = 10.sp)
                            }
                        }
                        if (pair.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }
        }

        // 1) 16 Tambores (2-column spacious grid matching web mobile layout)
        StudioCard(
            title = "16 Ajustes de Tambores (sobre la canción)",
            accent = StudioColors.Amber,
            badge = "$activeDrums / ${state.drums.size} activos",
            subtitle = "Toca un pad para esculpir esa banda de percusión con todos sus controles."
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                OutlinedButton(
                    onClick = {
                        activePatternId = null
                        DspRepository.updateState { it.copy(drums = DEFAULT_DRUMS) }
                    },
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                    modifier = Modifier.height(36.dp)
                ) {
                    Text("Reset 16 tambores", color = StudioColors.Ink, fontSize = 12.sp)
                }
            }
            Spacer(Modifier.height(12.dp))

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                state.drums.chunked(2).forEachIndexed { rowIdx, row ->
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        row.forEachIndexed { colIdx, item ->
                            val flatIdx = rowIdx * 2 + colIdx
                            val isSel = flatIdx == selectedDrumIdx
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(82.dp)
                                    .clip(RoundedCornerShape(10.dp))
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
                                        RoundedCornerShape(10.dp)
                                    )
                                    .clickable { selectedDrumIdx = flatIdx }
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("T${String.format("%02d", item.index)}", color = StudioColors.Muted, fontFamily = FontFamily.Monospace, fontSize = 10.sp)
                                    Text(if (item.enabled) "ON" else "OFF", color = if (item.enabled) StudioColors.Amber else Color(0xFF6B7385), fontFamily = FontFamily.Monospace, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                }
                                Text(item.shortName, color = StudioColors.Ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    text = "${(item.basePitchHz * item.pitch).toInt()} Hz · ${if (item.gainDb >= 0) "+" else ""}${String.format("%.1f", item.gainDb)} dB",
                                    color = if (item.enabled) StudioColors.Amber else Color(0xFF8B95A7),
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 10.sp,
                                    maxLines = 1
                                )
                            }
                        }
                        if (row.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }

            Spacer(Modifier.height(16.dp))

            // Selected Drum Inspector — ALL 10 sliders visible & spacious
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xFF0D1016))
                    .border(1.dp, StudioColors.Border, RoundedCornerShape(10.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                        Text("Banda Tambor ${String.format("%02d", drum.index)} / 16", color = StudioColors.Amber, fontFamily = FontFamily.Monospace, fontSize = 11.sp)
                        Text(drum.name, color = StudioColors.Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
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
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                        modifier = Modifier.height(38.dp)
                    ) {
                        Text(if (drum.enabled) "Activo" else "Apagado", color = if (drum.enabled) Color(0xFF0B0D11) else StudioColors.Ink, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }

                HorizontalDivider(color = StudioColors.Border)

                StudioSliderRow("Realce en la canción", drum.gainDb, -12f..12f, formatSignedDb(drum.gainDb), StudioColors.Amber, defaultValue = defDrum.gainDb, onReset = { DspRepository.updateState { st -> val n = st.drums.toMutableList(); n[selectedDrumIdx] = n[selectedDrumIdx].copy(gainDb = defDrum.gainDb); st.copy(drums = n) } }) { v ->
                    DspRepository.updateState { st -> val n = st.drums.toMutableList(); n[selectedDrumIdx] = n[selectedDrumIdx].copy(gainDb = v, enabled = true); st.copy(drums = n) }
                }
                StudioSliderRow("Frecuencia objetivo", drum.pitch, 0.5f..2f, formatHz(drum.basePitchHz * drum.pitch), StudioColors.Amber, defaultValue = defDrum.pitch, onReset = { DspRepository.updateState { st -> val n = st.drums.toMutableList(); n[selectedDrumIdx] = n[selectedDrumIdx].copy(pitch = defDrum.pitch); st.copy(drums = n) } }) { v ->
                    DspRepository.updateState { st -> val n = st.drums.toMutableList(); n[selectedDrumIdx] = n[selectedDrumIdx].copy(pitch = v); st.copy(drums = n) }
                }
                StudioSliderRow("Ancho de banda (Q)", drum.q, 0.5f..8f, String.format("%.1f", drum.q), StudioColors.Amber, defaultValue = defDrum.q, onReset = { DspRepository.updateState { st -> val n = st.drums.toMutableList(); n[selectedDrumIdx] = n[selectedDrumIdx].copy(q = defDrum.q); st.copy(drums = n) } }) { v ->
                    DspRepository.updateState { st -> val n = st.drums.toMutableList(); n[selectedDrumIdx] = n[selectedDrumIdx].copy(q = v); st.copy(drums = n) }
                }
                StudioSliderRow("Peso sub-grave", drum.subWeight * 100f, 0f..100f, "${(drum.subWeight * 100f).toInt()}%", StudioColors.Amber, defaultValue = defDrum.subWeight * 100f, onReset = { DspRepository.updateState { st -> val n = st.drums.toMutableList(); n[selectedDrumIdx] = n[selectedDrumIdx].copy(subWeight = defDrum.subWeight); st.copy(drums = n) } }) { v ->
                    DspRepository.updateState { st -> val n = st.drums.toMutableList(); n[selectedDrumIdx] = n[selectedDrumIdx].copy(subWeight = v / 100f); st.copy(drums = n) }
                }
                StudioSliderRow("Decay (Cola)", drum.decay, 0.1f..3.0f, String.format("%.2f s", drum.decay), StudioColors.Amber, defaultValue = defDrum.decay, onReset = { DspRepository.updateState { st -> val n = st.drums.toMutableList(); n[selectedDrumIdx] = n[selectedDrumIdx].copy(decay = defDrum.decay); st.copy(drums = n) } }) { v ->
                    DspRepository.updateState { st -> val n = st.drums.toMutableList(); n[selectedDrumIdx] = n[selectedDrumIdx].copy(decay = v); st.copy(drums = n) }
                }

                HorizontalDivider(color = StudioColors.Border.copy(alpha = 0.6f))
                Text("Dinámica y timbre del tambor", color = StudioColors.Muted, fontSize = 11.sp, fontWeight = FontWeight.Medium)

                StudioSliderRow("Ataque", drum.attack * 100f, 0f..100f, "${(drum.attack * 100f).toInt()}%", StudioColors.Amber, defaultValue = defDrum.attack * 100f, onReset = { DspRepository.updateState { st -> val n = st.drums.toMutableList(); n[selectedDrumIdx] = n[selectedDrumIdx].copy(attack = defDrum.attack); st.copy(drums = n) } }) { v ->
                    DspRepository.updateState { st -> val n = st.drums.toMutableList(); n[selectedDrumIdx] = n[selectedDrumIdx].copy(attack = v / 100f); st.copy(drums = n) }
                }
                StudioSliderRow("Drive", drum.drive * 100f, 0f..100f, "${(drum.drive * 100f).toInt()}%", StudioColors.Amber, defaultValue = defDrum.drive * 100f, onReset = { DspRepository.updateState { st -> val n = st.drums.toMutableList(); n[selectedDrumIdx] = n[selectedDrumIdx].copy(drive = defDrum.drive); st.copy(drums = n) } }) { v ->
                    DspRepository.updateState { st -> val n = st.drums.toMutableList(); n[selectedDrumIdx] = n[selectedDrumIdx].copy(drive = v / 100f); st.copy(drums = n) }
                }
                StudioSliderRow("Corte tono", drum.toneHz, 60f..12000f, formatHz(drum.toneHz), StudioColors.Amber, defaultValue = defDrum.toneHz, onReset = { DspRepository.updateState { st -> val n = st.drums.toMutableList(); n[selectedDrumIdx] = n[selectedDrumIdx].copy(toneHz = defDrum.toneHz); st.copy(drums = n) } }) { v ->
                    DspRepository.updateState { st -> val n = st.drums.toMutableList(); n[selectedDrumIdx] = n[selectedDrumIdx].copy(toneHz = v); st.copy(drums = n) }
                }
                StudioSliderRow("Volumen", drum.volume * 100f, 0f..140f, "${(drum.volume * 100f).toInt()}%", StudioColors.Amber, defaultValue = defDrum.volume * 100f, onReset = { DspRepository.updateState { st -> val n = st.drums.toMutableList(); n[selectedDrumIdx] = n[selectedDrumIdx].copy(volume = defDrum.volume); st.copy(drums = n) } }) { v ->
                    DspRepository.updateState { st -> val n = st.drums.toMutableList(); n[selectedDrumIdx] = n[selectedDrumIdx].copy(volume = v / 100f); st.copy(drums = n) }
                }
                StudioSliderRow("Pan", drum.pan, -1f..1f, String.format("%.2f", drum.pan), StudioColors.Cyan, defaultValue = defDrum.pan, onReset = { DspRepository.updateState { st -> val n = st.drums.toMutableList(); n[selectedDrumIdx] = n[selectedDrumIdx].copy(pan = defDrum.pan); st.copy(drums = n) } }) { v ->
                    DspRepository.updateState { st -> val n = st.drums.toMutableList(); n[selectedDrumIdx] = n[selectedDrumIdx].copy(pan = v); st.copy(drums = n) }
                }
            }
        }

        // 2) 12 Platillos (2-column spacious grid showing Hz AND dB!)
        StudioCard(
            title = "12 Ajustes de Platillos (sobre la canción)",
            accent = StudioColors.Cyan,
            badge = "$activeCymbals / ${state.cymbals.size} activos",
            subtitle = "Controla brillo, cola y frecuencia de hi-hats, crashes, rides y gong."
        ) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                OutlinedButton(
                    onClick = {
                        activePatternId = null
                        DspRepository.updateState { it.copy(cymbals = DEFAULT_CYMBALS) }
                    },
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                    modifier = Modifier.height(36.dp)
                ) {
                    Text("Reset 12 platillos", color = StudioColors.Ink, fontSize = 12.sp)
                }
            }
            Spacer(Modifier.height(12.dp))

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                state.cymbals.chunked(2).forEachIndexed { rowIdx, row ->
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        row.forEachIndexed { colIdx, item ->
                            val flatIdx = rowIdx * 2 + colIdx
                            val isSel = flatIdx == selectedCymIdx
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(82.dp)
                                    .clip(RoundedCornerShape(10.dp))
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
                                        RoundedCornerShape(10.dp)
                                    )
                                    .clickable { selectedCymIdx = flatIdx }
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("P${String.format("%02d", item.index)}", color = StudioColors.Muted, fontFamily = FontFamily.Monospace, fontSize = 10.sp)
                                    Text(if (item.enabled) "ON" else "OFF", color = if (item.enabled) StudioColors.Cyan else Color(0xFF6B7385), fontFamily = FontFamily.Monospace, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                }
                                Text(item.shortName, color = StudioColors.Ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    text = "${formatHz(item.baseFreqHz * item.pitch)} · ${if (item.gainDb >= 0) "+" else ""}${String.format("%.1f", item.gainDb)} dB",
                                    color = if (item.enabled) StudioColors.Cyan else Color(0xFF8B95A7),
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 10.sp,
                                    maxLines = 1
                                )
                            }
                        }
                        if (row.size == 1) Spacer(Modifier.weight(1f))
                    }
                }
            }

            Spacer(Modifier.height(16.dp))

            // Selected Cymbal Inspector — ALL 8 sliders visible & spacious
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xFF0D1016))
                    .border(1.dp, StudioColors.Border, RoundedCornerShape(10.dp))
                    .padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                        Text("Banda Platillo ${String.format("%02d", cym.index)} / 12", color = StudioColors.Cyan, fontFamily = FontFamily.Monospace, fontSize = 11.sp)
                        Text(cym.name, color = StudioColors.Ink, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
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
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                        modifier = Modifier.height(38.dp)
                    ) {
                        Text(if (cym.enabled) "Activo" else "Apagado", color = if (cym.enabled) Color(0xFF0B0D11) else StudioColors.Ink, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }

                HorizontalDivider(color = StudioColors.Border)

                StudioSliderRow("Realce en la canción", cym.gainDb, -12f..12f, formatSignedDb(cym.gainDb), StudioColors.Cyan, defaultValue = defCym.gainDb, onReset = { DspRepository.updateState { st -> val n = st.cymbals.toMutableList(); n[selectedCymIdx] = n[selectedCymIdx].copy(gainDb = defCym.gainDb); st.copy(cymbals = n) } }) { v ->
                    DspRepository.updateState { st -> val n = st.cymbals.toMutableList(); n[selectedCymIdx] = n[selectedCymIdx].copy(gainDb = v, enabled = true); st.copy(cymbals = n) }
                }
                StudioSliderRow("Frecuencia objetivo", cym.pitch, 0.5f..2f, formatHz(cym.baseFreqHz * cym.pitch), StudioColors.Cyan, defaultValue = defCym.pitch, onReset = { DspRepository.updateState { st -> val n = st.cymbals.toMutableList(); n[selectedCymIdx] = n[selectedCymIdx].copy(pitch = defCym.pitch); st.copy(cymbals = n) } }) { v ->
                    DspRepository.updateState { st -> val n = st.cymbals.toMutableList(); n[selectedCymIdx] = n[selectedCymIdx].copy(pitch = v); st.copy(cymbals = n) }
                }
                StudioSliderRow("Ancho de banda (Q)", cym.q, 0.5f..8f, String.format("%.1f", cym.q), StudioColors.Cyan, defaultValue = defCym.q, onReset = { DspRepository.updateState { st -> val n = st.cymbals.toMutableList(); n[selectedCymIdx] = n[selectedCymIdx].copy(q = defCym.q); st.copy(cymbals = n) } }) { v ->
                    DspRepository.updateState { st -> val n = st.cymbals.toMutableList(); n[selectedCymIdx] = n[selectedCymIdx].copy(q = v); st.copy(cymbals = n) }
                }
                StudioSliderRow("Brillo", cym.brightness * 100f, 0f..100f, "${(cym.brightness * 100f).toInt()}%", StudioColors.Cyan, defaultValue = defCym.brightness * 100f, onReset = { DspRepository.updateState { st -> val n = st.cymbals.toMutableList(); n[selectedCymIdx] = n[selectedCymIdx].copy(brightness = defCym.brightness); st.copy(cymbals = n) } }) { v ->
                    DspRepository.updateState { st -> val n = st.cymbals.toMutableList(); n[selectedCymIdx] = n[selectedCymIdx].copy(brightness = v / 100f); st.copy(cymbals = n) }
                }
                StudioSliderRow("Decay (Cola)", cym.decay, 0.05f..3.5f, String.format("%.2f s", cym.decay), StudioColors.Cyan, defaultValue = defCym.decay, onReset = { DspRepository.updateState { st -> val n = st.cymbals.toMutableList(); n[selectedCymIdx] = n[selectedCymIdx].copy(decay = defCym.decay); st.copy(cymbals = n) } }) { v ->
                    DspRepository.updateState { st -> val n = st.cymbals.toMutableList(); n[selectedCymIdx] = n[selectedCymIdx].copy(decay = v); st.copy(cymbals = n) }
                }
                StudioSliderRow("Ataque", cym.attack * 100f, 0f..100f, "${(cym.attack * 100f).toInt()}%", StudioColors.Cyan, defaultValue = defCym.attack * 100f, onReset = { DspRepository.updateState { st -> val n = st.cymbals.toMutableList(); n[selectedCymIdx] = n[selectedCymIdx].copy(attack = defCym.attack); st.copy(cymbals = n) } }) { v ->
                    DspRepository.updateState { st -> val n = st.cymbals.toMutableList(); n[selectedCymIdx] = n[selectedCymIdx].copy(attack = v / 100f); st.copy(cymbals = n) }
                }
                StudioSliderRow("Volumen", cym.volume * 100f, 0f..120f, "${(cym.volume * 100f).toInt()}%", StudioColors.Cyan, defaultValue = defCym.volume * 100f, onReset = { DspRepository.updateState { st -> val n = st.cymbals.toMutableList(); n[selectedCymIdx] = n[selectedCymIdx].copy(volume = defCym.volume); st.copy(cymbals = n) } }) { v ->
                    DspRepository.updateState { st -> val n = st.cymbals.toMutableList(); n[selectedCymIdx] = n[selectedCymIdx].copy(volume = v / 100f); st.copy(cymbals = n) }
                }
                StudioSliderRow("Pan", cym.pan, -1f..1f, String.format("%.2f", cym.pan), StudioColors.Cyan, defaultValue = defCym.pan, onReset = { DspRepository.updateState { st -> val n = st.cymbals.toMutableList(); n[selectedCymIdx] = n[selectedCymIdx].copy(pan = defCym.pan); st.copy(cymbals = n) } }) { v ->
                    DspRepository.updateState { st -> val n = st.cymbals.toMutableList(); n[selectedCymIdx] = n[selectedCymIdx].copy(pan = v); st.copy(cymbals = n) }
                }
            }
        }
    }
}

/**
 * Tab 4 — "Voces 24" (exact parity with web VoicesPanel.tsx group subtitles & spacious layout).
 */
@Composable
fun VocalsTabPanel(state: DspState) {
    Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
        StudioCard(
            title = "24 Ajustes de Voces, Tonos y Frecuencias",
            accent = StudioColors.Cyan,
            subtitle = "Procesa la voz en paralelo al subwoofer: puedes subir los graves sin aplastar la voz."
        ) {
            Row(
                modifier = Modifier.horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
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
                        label = { Text(preset.label, fontSize = 12.sp) }
                    )
                }
                OutlinedButton(
                    onClick = { DspRepository.updateState { it.copy(vocal = DEFAULT_VOCAL_MAP) } },
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                    modifier = Modifier.height(34.dp)
                ) {
                    Text("Restablecer 24", color = StudioColors.Ink, fontSize = 12.sp)
                }
            }
        }

        for ((groupId, groupLabel, groupSubtitle) in listOf(
            Triple(
                "rango",
                "Grupo 1 — Rango y Presencia Vocal (01–06)",
                "Limpia el lodo grave y coloca la voz al frente sin pelear con el subwoofer."
            ),
            Triple(
                "tonos",
                "Grupo 2 — Tonos, Brillo y Formantes (07–12)",
                "Articulación, de-esser, aire y matiz tonal sobre la canción."
            ),
            Triple(
                "dinamica",
                "Grupo 3 — Dinámica y Separación Anti-Bajada (13–18)",
                "Compresión independiente del canal vocal y refuerzo paralelo."
            ),
            Triple(
                "efectos",
                "Grupo 4 — Efectos, Espacio y Color Vocal (19–24)",
                "Calor analógico, doblaje, profundidad espacial y nivel maestro."
            )
        )) {
            StudioCard(title = groupLabel, accent = StudioColors.Cyan, subtitle = groupSubtitle) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    VOCAL_CONTROLS_META.filter { it.group == groupId }.forEach { meta ->
                        val value = state.vocalValue(meta.id)
                        val readout = if (meta.step >= 1f) "${value.toInt()} ${meta.unit}" else String.format("%.1f %s", value, meta.unit)
                        StudioSliderRow(
                            label = "${String.format("%02d", meta.number)}. ${meta.label}",
                            subtitle = meta.hint,
                            value = value,
                            valueRange = meta.min..meta.max,
                            readout = readout,
                            accent = StudioColors.Cyan,
                            defaultValue = meta.defaultValue,
                            onReset = { DspRepository.updateState { it.updateVocal(meta.id, meta.defaultValue) } }
                        ) { v -> DspRepository.updateState { it.updateVocal(meta.id, v) } }
                    }
                }
            }
        }
    }
}

/**
 * Tab 5 — "Comp / 32 EQ" (full descriptions, GR scale, zone labels,
 * 32 tall touch-draggable vertical faders, and exact numeric Hz input).
 */
@Composable
fun CompEq32TabPanel(state: DspState) {
    var selectedBandIdx by remember { mutableIntStateOf(0) }
    val selectedBand = state.eq32Bands.getOrElse(selectedBandIdx) { state.eq32Bands.first() }
    val activeModifiedCount = state.eq32Bands.count { it.enabled && abs(it.gainDb) > 0.05f }

    val estGrDb = if (state.masterComp.enabled && state.masterComp.ratio > 1.05f && state.masterComp.thresholdDb < -1f) {
        val over = ((-state.masterComp.thresholdDb - 6f).coerceAtLeast(0f))
        val wet = (state.masterComp.mix / 100f)
        -((over * (1f - 1f / state.masterComp.ratio) * wet * 0.45f).coerceIn(0f, 24f))
    } else 0f

    Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
        // 1) Compresor Maestro
        StudioCard(
            title = "Compresor Maestro (sobre toda la canción)",
            accent = StudioColors.Amber,
            badge = if (state.masterComp.enabled) "ACTIVO" else "OFF",
            subtitle = "Cohesiona el balance entre subwoofer, batería, voz y platillos con compresión paralela opcional."
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(
                        onClick = { DspRepository.updateState { it.copy(masterComp = MasterCompressorParams()) } },
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                        modifier = Modifier.height(38.dp)
                    ) {
                        Text("Reset", color = StudioColors.Ink, fontSize = 12.sp)
                    }
                    Button(
                        onClick = { DspRepository.updateState { it.copy(masterComp = it.masterComp.copy(enabled = !it.masterComp.enabled)) } },
                        colors = ButtonDefaults.buttonColors(containerColor = if (state.masterComp.enabled) StudioColors.Amber else Color(0xFF161A23)),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                        modifier = Modifier.height(38.dp)
                    ) {
                        Text(
                            if (state.masterComp.enabled) "Compresor activo" else "Activar",
                            color = if (state.masterComp.enabled) Color(0xFF0B0D11) else StudioColors.Ink,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                // 4 spacious preset cards WITH descriptions
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    COMP_PRESETS.forEach { preset ->
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color(0xFF0D1016))
                                .border(1.dp, StudioColors.Border, RoundedCornerShape(10.dp))
                                .clickable { DspRepository.updateState { it.copy(masterComp = preset.params.copy(enabled = true)) } }
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Text(preset.label, color = StudioColors.Amber, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                            Text(preset.desc, color = StudioColors.Muted, fontSize = 11.sp, lineHeight = 16.sp)
                        }
                    }
                }

                // Gain Reduction Meter WITH scale labels (-24 / -12 / -6 / 0 dB)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFF0D1016))
                        .border(1.dp, StudioColors.Border, RoundedCornerShape(10.dp))
                        .padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Reducción de ganancia (GR)", color = StudioColors.Muted, fontSize = 11.sp)
                        Text(
                            String.format("%.1f dB", estGrDb),
                            color = if (estGrDb < -0.5f) StudioColors.Amber else StudioColors.Muted,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Box(modifier = Modifier.fillMaxWidth().height(10.dp).clip(RoundedCornerShape(5.dp)).background(Color(0xFF1C212C))) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth((abs(estGrDb) / 24f).coerceIn(0f, 1f))
                                .fillMaxHeight()
                                .clip(RoundedCornerShape(5.dp))
                                .background(StudioColors.Amber)
                        )
                    }
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        listOf("-24", "-12", "-6", "0 dB").forEach { lbl ->
                            Text(lbl, color = Color(0xFF7B8498), fontFamily = FontFamily.Monospace, fontSize = 10.sp)
                        }
                    }
                }

                // ALL 7 Master Compressor sliders with exact web hints & reset
                StudioSliderRow("Umbral (Threshold)", state.masterComp.thresholdDb, -48f..0f, formatSignedDb(state.masterComp.thresholdDb), StudioColors.Amber, subtitle = "Nivel a partir del cual empieza a comprimir.", defaultValue = 0f, onReset = { DspRepository.updateState { it.copy(masterComp = it.masterComp.copy(thresholdDb = 0f)) } }) { v ->
                    DspRepository.updateState { it.copy(masterComp = it.masterComp.copy(thresholdDb = v, enabled = true)) }
                }
                StudioSliderRow("Ratio", state.masterComp.ratio, 1f..20f, String.format("%.1f:1", state.masterComp.ratio), StudioColors.Amber, subtitle = "Intensidad de compresión (1:1 = sin efecto).", defaultValue = 1f, onReset = { DspRepository.updateState { it.copy(masterComp = it.masterComp.copy(ratio = 1f)) } }) { v ->
                    DspRepository.updateState { it.copy(masterComp = it.masterComp.copy(ratio = v, enabled = true)) }
                }
                StudioSliderRow("Rodilla (Knee)", state.masterComp.kneeDb, 0f..40f, formatSignedDb(state.masterComp.kneeDb), StudioColors.Amber, subtitle = "0 dB = transición dura; alto = más suave.", defaultValue = 0f, onReset = { DspRepository.updateState { it.copy(masterComp = it.masterComp.copy(kneeDb = 0f)) } }) { v ->
                    DspRepository.updateState { it.copy(masterComp = it.masterComp.copy(kneeDb = v, enabled = true)) }
                }
                StudioSliderRow("Ataque (Attack)", state.masterComp.attackMs, 0.5f..200f, String.format("%.1f ms", state.masterComp.attackMs), StudioColors.Amber, subtitle = "Rápido controla picos; lento deja pasar pegada.", defaultValue = 10f, onReset = { DspRepository.updateState { it.copy(masterComp = it.masterComp.copy(attackMs = 10f)) } }) { v ->
                    DspRepository.updateState { it.copy(masterComp = it.masterComp.copy(attackMs = v, enabled = true)) }
                }
                StudioSliderRow("Liberación (Release)", state.masterComp.releaseMs, 10f..1000f, "${state.masterComp.releaseMs.toInt()} ms", StudioColors.Amber, subtitle = "Tiempo en recuperar el volumen original.", defaultValue = 100f, onReset = { DspRepository.updateState { it.copy(masterComp = it.masterComp.copy(releaseMs = 100f)) } }) { v ->
                    DspRepository.updateState { it.copy(masterComp = it.masterComp.copy(releaseMs = v, enabled = true)) }
                }
                StudioSliderRow("Ganancia (Makeup)", state.masterComp.makeupGainDb, -12f..24f, formatSignedDb(state.masterComp.makeupGainDb), StudioColors.Amber, subtitle = "Recupera o eleva el volumen tras comprimir.", defaultValue = 0f, onReset = { DspRepository.updateState { it.copy(masterComp = it.masterComp.copy(makeupGainDb = 0f)) } }) { v ->
                    DspRepository.updateState { it.copy(masterComp = it.masterComp.copy(makeupGainDb = v, enabled = true)) }
                }
                StudioSliderRow("Mezcla paralela (Wet)", state.masterComp.mix, 0f..100f, "${state.masterComp.mix.toInt()}%", StudioColors.Cyan, subtitle = "Combina la señal comprimida con la señal directa.", defaultValue = 100f, onReset = { DspRepository.updateState { it.copy(masterComp = it.masterComp.copy(mix = 100f)) } }) { v ->
                    DspRepository.updateState { it.copy(masterComp = it.masterComp.copy(mix = v, enabled = true)) }
                }
            }
        }

        // 2) Ecualizador de 32 Bandas (16 Hz – 20 kHz)
        StudioCard(
            title = "Ecualizador de 32 Bandas (16 Hz – 20 kHz)",
            accent = StudioColors.Amber,
            badge = "$activeModifiedCount / 32 movidas",
            subtitle = "Arrastra verticalmente cualquiera de los 32 faders para subir o bajar esa banda, o tócalo para editar Hz exactos y Q."
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(
                        onClick = { DspRepository.updateState { it.copy(eq32Enabled = false, eq32Bands = DEFAULT_EQ_32_BANDS) } },
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp),
                        modifier = Modifier.height(38.dp)
                    ) {
                        Text("Plana 0 dB", color = StudioColors.Ink, fontSize = 12.sp)
                    }
                    Button(
                        onClick = { DspRepository.updateState { it.copy(eq32Enabled = !it.eq32Enabled) } },
                        colors = ButtonDefaults.buttonColors(containerColor = if (state.eq32Enabled) StudioColors.Amber else Color(0xFF161A23)),
                        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                        modifier = Modifier.height(38.dp)
                    ) {
                        Text(
                            if (state.eq32Enabled) "EQ 32 activo" else "Activar EQ",
                            color = if (state.eq32Enabled) Color(0xFF0B0D11) else StudioColors.Ink,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                // 6 Presets
                Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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
                            label = { Text(preset.label, fontSize = 11.sp) }
                        )
                    }
                }

                // Response Curve Preview Canvas WITH 4 zone labels
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFF0D1016))
                        .border(1.dp, StudioColors.Border, RoundedCornerShape(10.dp))
                        .padding(horizontal = 10.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Sub 16–63", color = StudioColors.Amber, fontFamily = FontFamily.Monospace, fontSize = 10.sp)
                        Text("Graves 80–250", color = Color(0xFFC79238), fontFamily = FontFamily.Monospace, fontSize = 10.sp)
                        Text("Voz 315–4k", color = StudioColors.Cyan, fontFamily = FontFamily.Monospace, fontSize = 10.sp)
                        Text("Aire 5k–20k", color = Color(0xFF94A3B8), fontFamily = FontFamily.Monospace, fontSize = 10.sp)
                    }
                    Canvas(modifier = Modifier.fillMaxWidth().height(92.dp)) {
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
                            val y = midY - (eff.coerceIn(-15f, 15f) / 15f) * (h * 0.44f)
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
                        drawPath(path, color = if (state.eq32Enabled) StudioColors.Amber else StudioColors.Muted, style = Stroke(2.2.dp.toPx()))
                    }
                }

                // 32 Tall, Wide, Touch-Draggable Vertical Faders (50dp × 136dp track!)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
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
                        val trackHeightDp = 136f
                        val norm = (band.gainDb.coerceIn(-15f, 15f) / 15f) // -1..1
                        val thumbOffsetDp = ((1f - norm) * 0.5f * trackHeightDp).coerceIn(0f, trackHeightDp)

                        Column(
                            modifier = Modifier
                                .width(50.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(if (isSel) accent.copy(alpha = 0.12f) else Color(0xFF0D1016))
                                .border(1.dp, if (isSel) accent else StudioColors.Border, RoundedCornerShape(10.dp))
                                .clickable { selectedBandIdx = idx }
                                .padding(vertical = 8.dp, horizontal = 4.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Text(
                                text = if (band.gainDb > 0.05f) "+${band.gainDb.toInt()}" else "${band.gainDb.toInt()}",
                                color = accent,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Box(
                                modifier = Modifier
                                    .width(34.dp)
                                    .height(trackHeightDp.dp)
                                    .pointerInput(idx) {
                                        detectTapGestures { offset ->
                                            selectedBandIdx = idx
                                            val ratio = (1f - (offset.y / size.height.toFloat()).coerceIn(0f, 1f))
                                            val nextDb = (ratio * 30f - 15f).coerceIn(-15f, 15f)
                                            DspRepository.updateState { st ->
                                                val next = st.eq32Bands.toMutableList()
                                                next[idx] = next[idx].copy(gainDb = nextDb, enabled = true)
                                                st.copy(eq32Enabled = true, eq32Bands = next)
                                            }
                                        }
                                    }
                                    .pointerInput(idx) {
                                        detectVerticalDragGestures(
                                            onDragStart = { selectedBandIdx = idx }
                                        ) { change, _ ->
                                            change.consume()
                                            val ratio = (1f - (change.position.y / size.height.toFloat()).coerceIn(0f, 1f))
                                            val nextDb = (ratio * 30f - 15f).coerceIn(-15f, 15f)
                                            DspRepository.updateState { st ->
                                                val next = st.eq32Bands.toMutableList()
                                                next[idx] = next[idx].copy(gainDb = nextDb, enabled = true)
                                                st.copy(eq32Enabled = true, eq32Bands = next)
                                            }
                                        }
                                    },
                                contentAlignment = Alignment.Center
                            ) {
                                // Center rail
                                Box(
                                    modifier = Modifier
                                        .width(6.dp)
                                        .fillMaxHeight()
                                        .clip(RoundedCornerShape(3.dp))
                                        .background(Color(0xFF1C212C))
                                )
                                // 0 dB center tick
                                Box(
                                    modifier = Modifier
                                        .width(22.dp)
                                        .height(1.dp)
                                        .background(Color.White.copy(alpha = 0.25f))
                                )
                                // Active fill segment
                                val frac = (abs(norm) * 0.5f).coerceAtLeast(0.02f)
                                Box(
                                    modifier = Modifier
                                        .align(if (norm >= 0f) Alignment.TopCenter else Alignment.BottomCenter)
                                        .padding(
                                            top = if (norm >= 0f) ((0.5f - frac) * trackHeightDp).dp else 0.dp,
                                            bottom = if (norm < 0f) ((0.5f - frac) * trackHeightDp).dp else 0.dp
                                        )
                                        .width(6.dp)
                                        .height((frac * trackHeightDp).dp)
                                        .clip(RoundedCornerShape(3.dp))
                                        .background(accent)
                                )
                                // Draggable thumb cap
                                Box(
                                    modifier = Modifier
                                        .align(Alignment.TopCenter)
                                        .padding(top = (thumbOffsetDp - 5f).coerceIn(0f, trackHeightDp - 10f).dp)
                                        .width(22.dp)
                                        .height(10.dp)
                                        .clip(RoundedCornerShape(3.dp))
                                        .background(accent)
                                        .border(1.dp, Color(0xFF0B0D11), RoundedCornerShape(3.dp))
                                )
                            }
                            Text(
                                text = band.label,
                                color = if (isSub) StudioColors.Amber else if (isVocal) StudioColors.Cyan else StudioColors.Muted,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 10.sp,
                                maxLines = 1
                            )
                        }
                    }
                }

                // Selected Band Fine Parametric Inspector WITH exact numeric Hz input
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFF0D1016))
                        .border(1.dp, StudioColors.Border, RoundedCornerShape(10.dp))
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                            Text("Banda ${String.format("%02d", selectedBand.index)} / 32", color = StudioColors.Amber, fontFamily = FontFamily.Monospace, fontSize = 11.sp)
                            Text(
                                "${formatHz(selectedBand.freqHz)} (${freqToNoteLabel(selectedBand.freqHz)})",
                                color = StudioColors.Ink,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = {
                                    val def = DEFAULT_EQ_32_BANDS[selectedBandIdx]
                                    DspRepository.updateState { st ->
                                        val next = st.eq32Bands.toMutableList()
                                        next[selectedBandIdx] = next[selectedBandIdx].copy(gainDb = 0f, q = 4.3f, freqHz = def.freqHz, label = def.label)
                                        st.copy(eq32Bands = next)
                                    }
                                },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                modifier = Modifier.height(36.dp)
                            ) {
                                Text("Reset", color = StudioColors.Ink, fontSize = 11.sp)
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
                                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                modifier = Modifier.height(36.dp)
                            ) {
                                Text(if (selectedBand.enabled) "Activa" else "Silenciada", color = if (selectedBand.enabled) Color(0xFF0B0D11) else StudioColors.Ink, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }

                    HorizontalDivider(color = StudioColors.Border)

                    StudioSliderRow(
                        label = "Ganancia de banda",
                        value = selectedBand.gainDb,
                        valueRange = -15f..15f,
                        readout = formatSignedDb(selectedBand.gainDb),
                        accent = StudioColors.Amber,
                        defaultValue = 0f,
                        onReset = {
                            DspRepository.updateState { st ->
                                val next = st.eq32Bands.toMutableList()
                                next[selectedBandIdx] = next[selectedBandIdx].copy(gainDb = 0f)
                                st.copy(eq32Bands = next)
                            }
                        }
                    ) { v ->
                        DspRepository.updateState { st ->
                            val next = st.eq32Bands.toMutableList()
                            next[selectedBandIdx] = next[selectedBandIdx].copy(gainDb = v, enabled = true)
                            st.copy(eq32Enabled = true, eq32Bands = next)
                        }
                    }

                    StudioNumericHzInput(
                        label = "Hz exactos de la banda (16 – 20,000 Hz)",
                        freqHz = selectedBand.freqHz,
                        minHz = 16f,
                        maxHz = 20000f,
                        accent = StudioColors.Cyan
                    ) { hz ->
                        DspRepository.updateState { st ->
                            val next = st.eq32Bands.toMutableList()
                            next[selectedBandIdx] = next[selectedBandIdx].copy(freqHz = hz, label = formatEqLabel(hz))
                            st.copy(eq32Bands = next)
                        }
                    }

                    StudioSliderRow(
                        label = "Frecuencia exacta (barrido logarítmico)",
                        value = logFreqToNorm(selectedBand.freqHz, 16f, 20000f),
                        valueRange = 0f..1f,
                        readout = formatHz(selectedBand.freqHz),
                        accent = StudioColors.Cyan,
                        defaultValue = logFreqToNorm(DEFAULT_EQ_32_BANDS[selectedBandIdx].freqHz, 16f, 20000f),
                        onReset = {
                            val def = DEFAULT_EQ_32_BANDS[selectedBandIdx]
                            DspRepository.updateState { st ->
                                val next = st.eq32Bands.toMutableList()
                                next[selectedBandIdx] = next[selectedBandIdx].copy(freqHz = def.freqHz, label = def.label)
                                st.copy(eq32Bands = next)
                            }
                        }
                    ) { norm ->
                        val hz = normToLogFreq(norm, 16f, 20000f)
                        DspRepository.updateState { st ->
                            val next = st.eq32Bands.toMutableList()
                            next[selectedBandIdx] = next[selectedBandIdx].copy(freqHz = hz, label = formatEqLabel(hz))
                            st.copy(eq32Bands = next)
                        }
                    }

                    StudioSliderRow(
                        label = "Ancho de banda (Q)",
                        value = selectedBand.q,
                        valueRange = 0.5f..12f,
                        readout = String.format("%.1f", selectedBand.q),
                        accent = StudioColors.Amber,
                        defaultValue = 4.3f,
                        onReset = {
                            DspRepository.updateState { st ->
                                val next = st.eq32Bands.toMutableList()
                                next[selectedBandIdx] = next[selectedBandIdx].copy(q = 4.3f)
                                st.copy(eq32Bands = next)
                            }
                        }
                    ) { v ->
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
}

/**
 * Tab 6 — "Guía" (exact parity with web GuidePanel.tsx comparison cards,
 * spacious surface resonance list, 3 separate educational cards, and saved presets).
 */
@Composable
fun GuideAndPresetsTabPanel(
    state: DspState,
    presets: List<NamedDspPreset>,
    onApplySurfaceAndGoGraves: (Float, String) -> Unit
) {
    val ducking = state.bass.routingMode == "classic_ducking"

    Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
        // 1) Anti-ducking explanation WITH both comparison cards
        StudioCard(
            title = "¿Por qué al subir el subwoofer baja el volumen de la voz?",
            accent = StudioColors.Cyan,
            subtitle = "Las frecuencias graves (20–60 Hz) tienen mucha más energía física que las voces. Cuando un ecualizador común envía todo junto a un solo limitador, aplasta toda la canción."
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = { DspRepository.updateState { it.copy(bass = it.bass.copy(routingMode = "parallel_protected")) } },
                        colors = ButtonDefaults.buttonColors(containerColor = if (!ducking) StudioColors.Cyan else Color(0xFF161A23)),
                        modifier = Modifier.weight(1f).height(42.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                    ) {
                        Text("Paralelo arreglado", color = if (!ducking) Color(0xFF0B0D11) else StudioColors.Ink, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                    Button(
                        onClick = { DspRepository.updateState { it.copy(bass = it.bass.copy(routingMode = "classic_ducking")) } },
                        colors = ButtonDefaults.buttonColors(containerColor = if (ducking) Color(0xFFFB7185) else Color(0xFF161A23)),
                        modifier = Modifier.weight(1f).height(42.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
                    ) {
                        Text("Simular fallo clásico", color = if (ducking) Color.White else StudioColors.Ink, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }

                // Rose comparison card
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFF0D1016))
                        .border(1.dp, Color(0xFFFB7185).copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text("Cómo fallan los ecualizadores simples", color = Color(0xFFFDA4AF), fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    Text(
                        "Subes +10 dB al subwoofer → la señal supera 0 dB → el limitador global baja TODA la música -8 dB → la voz y los platillos suenan apagados y lejanos cada vez que entra un bombo.",
                        color = StudioColors.Muted,
                        fontSize = 12.sp,
                        lineHeight = 18.sp
                    )
                }

                // Cyan comparison card
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(10.dp))
                        .background(Color(0xFF0D1016))
                        .border(1.dp, StudioColors.Cyan.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                        .padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text("Cómo lo arregla VibraLab", color = StudioColors.Cyan, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    Text(
                        "La señal se divide en 3 rutas paralelas: Sub-Woofer (con su propio compresor y saturación armónica), Voz (24 controles) y Brillo. Así el subwoofer puede retumbar fuerte sin bajar nunca la voz.",
                        color = StudioColors.Muted,
                        fontSize = 12.sp,
                        lineHeight = 18.sp
                    )
                }
            }
        }

        // 2) Surface Resonance Cards
        StudioCard(
            title = "Qué frecuencias vibran vidrios, ventanas, pisos y paredes",
            accent = StudioColors.Amber,
            subtitle = "Cada objeto físico tiene una frecuencia de resonancia natural. Pulsa Aplicar para enfocarla en la canción."
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                SURFACE_RESONANCE_GUIDE.forEach { item ->
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(Color(0xFF0D1016))
                            .border(1.dp, StudioColors.Border, RoundedCornerShape(10.dp))
                            .padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(item.surface, color = StudioColors.Ink, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                        Text(
                            "${item.freqRange} · ${item.primaryHz.toInt()} / ${item.harmonicHz.toInt()} Hz · ${item.effectName}",
                            color = StudioColors.Amber,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 11.sp
                        )
                        Text(item.physicalExplanation, color = StudioColors.Muted, fontSize = 12.sp, lineHeight = 17.sp)
                        Button(
                            onClick = {
                                val preset = WOOFER_EFFECT_PRESETS.firstOrNull { it.id == item.bestEffectId }
                                if (preset != null) {
                                    onApplySurfaceAndGoGraves(item.primaryHz, preset.id)
                                }
                            },
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                            modifier = Modifier.height(38.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = StudioColors.Amber)
                        ) {
                            Text("Aplicar ${item.primaryHz.toInt()} Hz", color = Color(0xFF0B0D11), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        // 3) 3 Separate Educational Cards (exact parity with web GuidePanel.tsx:139-164)
        StudioCard(title = "Por qué casi no se escuchan los sub-graves puros", accent = StudioColors.Emerald) {
            Text(
                "Una onda senoidal pura de 25 Hz casi no la pueden reproducir las bocinas de teléfono, laptop o audífonos pequeños. Para escucharla fuerte, el oído necesita sus armónicos (x2 y x3): 50 Hz y 75 Hz.",
                color = StudioColors.Muted,
                fontSize = 12.sp,
                lineHeight = 18.sp
            )
        }
        StudioCard(title = "Qué hacen los modos Super-Woofer Loud", accent = StudioColors.Amber) {
            Text(
                "Mantienen la onda sub-grave real para hacer vibrar el subwoofer físico y, en paralelo, suman armónicos controlados mediante saturación suave para que el retumbe se escuche potente en cualquier equipo.",
                color = StudioColors.Muted,
                fontSize = 12.sp,
                lineHeight = 18.sp
            )
        }
        StudioCard(title = "Recomendación segura de prueba", accent = StudioColors.Cyan) {
            Text(
                "Empieza con el volumen maestro al 40–60% cuando pruebes ondas continuas debajo de 30 Hz. Los tonos puros prolongados a máxima excursión pueden recalentar bobinas de altavoces pequeños.",
                color = StudioColors.Muted,
                fontSize = 12.sp,
                lineHeight = 18.sp
            )
        }

        // 4) Presets Guardados management
        if (presets.isNotEmpty()) {
            StudioCard(title = "Presets Guardados (${presets.size})", accent = StudioColors.Cyan) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    presets.forEach { preset ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(Color(0xFF0D1016))
                                .border(1.dp, StudioColors.Border, RoundedCornerShape(10.dp))
                                .padding(14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                                Text(preset.name, color = StudioColors.Ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                Text("${preset.state.countActiveModules()} módulos · Woofer ${preset.state.woofer.freqHz.toInt()} Hz", color = StudioColors.Muted, fontSize = 11.sp)
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Button(
                                    onClick = { DspRepository.replaceState(preset.state.copy(bypassed = false)) },
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                    modifier = Modifier.height(36.dp),
                                    colors = ButtonDefaults.buttonColors(containerColor = StudioColors.Amber)
                                ) {
                                    Text("Aplicar", color = Color(0xFF0B0D11), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                }
                                OutlinedButton(
                                    onClick = { DspRepository.deletePreset(preset.id) },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                    modifier = Modifier.height(36.dp)
                                ) {
                                    Text("×", color = StudioColors.Danger, fontSize = 15.sp)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

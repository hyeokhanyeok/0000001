package com.vibralab.dsp.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vibralab.dsp.audio.DspEngineStatus
import com.vibralab.dsp.audio.DspRepository
import com.vibralab.dsp.audio.DspState
import com.vibralab.dsp.audio.NamedDspPreset
import com.vibralab.dsp.audio.NativeAudioPlayer
import com.vibralab.dsp.audio.PlayerUiState

private fun formatTrackMs(ms: Int): String {
    val totalSec = (ms / 1000).coerceAtLeast(0)
    val m = totalSec / 60
    val s = totalSec % 60
    return String.format("%d:%02d", m, s)
}

@Composable
fun SongTransportBar(
    state: DspState,
    presets: List<NamedDspPreset>,
    playerState: PlayerUiState,
    onUploadClick: () -> Unit,
    onOpenTransferModal: () -> Unit,
    onNotice: (String) -> Unit
) {
    var playlistOpen by remember { mutableStateOf(false) }
    var presetInput by remember { mutableStateOf("") }
    var showPresetsPicker by remember { mutableStateOf(false) }

    val hasTracks = playerState.tracks.isNotEmpty()
    val playingAny = playerState.isPlaying || playerState.isTestLoopPlaying

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color(0xFF0F1218))
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Row 1: Primary transport buttons
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (hasTracks) {
                TransportOutlineButton(label = "⏮") { NativeAudioPlayer.prev() }
            }
            Button(
                onClick = {
                    if (playerState.isTestLoopPlaying) {
                        NativeAudioPlayer.toggleTestLoop()
                    } else if (hasTracks) {
                        NativeAudioPlayer.togglePlayPause()
                    } else {
                        NativeAudioPlayer.toggleTestLoop()
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = StudioColors.Amber),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 6.dp),
                modifier = Modifier.height(38.dp),
                shape = RoundedCornerShape(8.dp)
            ) {
                Text(
                    text = when {
                        playingAny -> "❚❚ Pausar"
                        !hasTracks -> "▶ Escuchar demo"
                        else -> "▶ Reproducir"
                    },
                    color = Color(0xFF0B0D11),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
            }
            if (hasTracks) {
                TransportOutlineButton(label = "⏭") { NativeAudioPlayer.next() }
                TransportOutlineButton(
                    label = if (playerState.repeatOne) "1↻" else "↻",
                    active = playerState.repeatOne
                ) { NativeAudioPlayer.toggleRepeatOne() }
                TransportOutlineButton(
                    label = "Lista (${playerState.tracks.size})",
                    active = playlistOpen
                ) { playlistOpen = !playlistOpen }
            }
            TransportOutlineButton(
                label = "Pista demo",
                active = playerState.isTestLoopPlaying
            ) {
                NativeAudioPlayer.toggleTestLoop()
                onNotice(if (playerState.isTestLoopPlaying) "Pista demo detenida" else "Pista demo activa con todos los efectos")
            }
            TransportOutlineButton(
                label = if (state.bypassed) "Original (sin efectos)" else "Con efectos",
                active = state.bypassed,
                activeAccent = StudioColors.Cyan
            ) {
                DspRepository.updateState { it.copy(bypassed = !it.bypassed) }
            }
            TransportOutlineButton(label = "Todo en 0") {
                DspRepository.resetToZero()
                onNotice("Todos los efectos restablecidos en 0")
            }
        }

        // Row 2: Active track label
        val trackText = when {
            playerState.error != null -> playerState.error
            playerState.isTestLoopPlaying -> "Pista demo estéreo (sub 38 Hz + batería + voz) · Sesión #${playerState.audioSessionId}"
            playerState.currentTrack != null -> "${playerState.currentTrack!!.title} · Sesión #${playerState.audioSessionId}"
            else -> "Sube tus canciones o pulsa Pista demo para escuchar los efectos"
        }
        Text(
            text = trackText,
            color = when {
                playerState.error != null -> StudioColors.Danger
                playerState.isTestLoopPlaying || playerState.currentTrack != null -> StudioColors.Ink
                else -> StudioColors.Muted
            },
            fontFamily = FontFamily.Monospace,
            fontSize = 11.sp,
            lineHeight = 16.sp,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )

        // Seek bar when playing a local file
        if (playerState.currentTrack != null && !playerState.isTestLoopPlaying && playerState.durationMs > 0) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = formatTrackMs(playerState.positionMs),
                    color = StudioColors.Muted,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp
                )
                Slider(
                    value = playerState.positionMs.toFloat().coerceIn(0f, playerState.durationMs.toFloat()),
                    onValueChange = { NativeAudioPlayer.seekTo(it.toInt()) },
                    valueRange = 0f..playerState.durationMs.toFloat().coerceAtLeast(1f),
                    colors = SliderDefaults.colors(
                        thumbColor = StudioColors.Amber,
                        activeTrackColor = StudioColors.Amber,
                        inactiveTrackColor = Color(0xFF262E3B)
                    ),
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = formatTrackMs(playerState.durationMs),
                    color = StudioColors.Muted,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp
                )
            }
        }

        // Row 3: Maestro volume
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text("Maestro", color = StudioColors.Muted, fontSize = 12.sp, fontWeight = FontWeight.Medium)
            Slider(
                value = state.masterVol.coerceIn(0f, 1.25f),
                onValueChange = { v -> DspRepository.updateState { it.copy(masterVol = v) } },
                valueRange = 0f..1.25f,
                colors = SliderDefaults.colors(
                    thumbColor = StudioColors.Amber,
                    activeTrackColor = StudioColors.Amber,
                    inactiveTrackColor = Color(0xFF262E3B)
                ),
                modifier = Modifier.weight(1f)
            )
            Text(
                text = "${(state.masterVol * 100f).toInt()}%",
                color = StudioColors.Ink,
                fontFamily = FontFamily.Monospace,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.width(42.dp)
            )
        }

        // Row 4: Unclipped Guardar preset + Guardar / Cargar / Exportar
        OutlinedTextField(
            value = presetInput,
            onValueChange = { presetInput = it },
            placeholder = { Text("Nombre para guardar preset...", fontSize = 12.sp, color = StudioColors.Muted) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().height(52.dp),
            textStyle = TextStyle(color = StudioColors.Ink, fontSize = 13.sp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = StudioColors.Amber,
                unfocusedBorderColor = StudioColors.Border,
                focusedContainerColor = StudioColors.Bg,
                unfocusedContainerColor = StudioColors.Bg
            )
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            TransportOutlineButton(label = "Guardar preset", active = false) {
                val name = presetInput.trim()
                if (name.isEmpty()) {
                    onNotice("Escribe un nombre para guardar")
                } else {
                    DspRepository.savePreset(name)
                    presetInput = ""
                    onNotice("Preset \"$name\" guardado con todos los ajustes")
                }
            }
            if (presets.isNotEmpty()) {
                TransportOutlineButton(label = "Cargar (${presets.size})") {
                    showPresetsPicker = true
                }
            }
            Box(
                modifier = Modifier
                    .height(38.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(StudioColors.Amber.copy(alpha = 0.14f))
                    .border(1.dp, StudioColors.Amber.copy(alpha = 0.45f), RoundedCornerShape(8.dp))
                    .clickable { onOpenTransferModal() }
                    .padding(horizontal = 14.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "Exportar / Importar",
                    color = StudioColors.Amber,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        // Collapsible playlist drawer
        if (playlistOpen && hasTracks) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(StudioColors.Bg)
                    .border(1.dp, StudioColors.Border, RoundedCornerShape(10.dp))
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Canciones guardadas en este dispositivo", color = StudioColors.Muted, fontSize = 11.sp)
                    Text(
                        text = "+ Agregar más",
                        color = StudioColors.Amber,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.clickable { onUploadClick() }
                    )
                }
                HorizontalDivider(color = StudioColors.Border)
                playerState.tracks.forEachIndexed { idx, track ->
                    val isCurrent = !playerState.isTestLoopPlaying && idx == playerState.currentIndex
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(if (isCurrent) StudioColors.Amber.copy(alpha = 0.12f) else Color.Transparent)
                            .clickable { NativeAudioPlayer.playIndex(idx) }
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text(
                                text = String.format("%02d", idx + 1),
                                color = StudioColors.Muted,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 11.sp
                            )
                            Text(
                                text = track.title,
                                color = if (isCurrent) StudioColors.Amber else StudioColors.Ink,
                                fontSize = 13.sp,
                                fontWeight = if (isCurrent) FontWeight.SemiBold else FontWeight.Normal,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Text(
                            text = "×",
                            color = StudioColors.Muted,
                            fontSize = 18.sp,
                            modifier = Modifier
                                .clickable { NativeAudioPlayer.removeTrack(idx) }
                                .padding(horizontal = 8.dp)
                        )
                    }
                    if (idx < playerState.tracks.lastIndex) {
                        HorizontalDivider(color = StudioColors.Border.copy(alpha = 0.5f))
                    }
                }
            }
        }
    }

    if (showPresetsPicker) {
        AlertDialog(
            onDismissRequest = { showPresetsPicker = false },
            containerColor = StudioColors.Panel,
            titleContentColor = StudioColors.Ink,
            title = { Text("Cargar Preset Guardado", fontWeight = FontWeight.Bold) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    presets.forEach { preset ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(10.dp))
                                .background(StudioColors.SurfaceRaised)
                                .border(1.dp, StudioColors.Border, RoundedCornerShape(10.dp))
                                .clickable {
                                    DspRepository.replaceState(preset.state.copy(bypassed = false))
                                    showPresetsPicker = false
                                    onNotice("Preset aplicado: ${preset.name}")
                                }
                                .padding(12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                                Text(preset.name, color = StudioColors.Ink, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                                Text(
                                    "${preset.state.countActiveModules()} módulos · ${preset.state.woofer.freqHz.toInt()} Hz",
                                    color = StudioColors.Muted,
                                    fontSize = 11.sp
                                )
                            }
                            Text(
                                text = "Borrar",
                                color = StudioColors.Danger,
                                fontSize = 12.sp,
                                modifier = Modifier
                                    .clickable { DspRepository.deletePreset(preset.id) }
                                    .padding(horizontal = 8.dp, vertical = 6.dp)
                            )
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showPresetsPicker = false }) {
                    Text("Cerrar", color = StudioColors.Amber)
                }
            }
        )
    }
}

@Composable
private fun TransportOutlineButton(
    label: String,
    active: Boolean = false,
    activeAccent: Color = StudioColors.Amber,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .height(38.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(if (active) activeAccent.copy(alpha = 0.16f) else Color(0xFF161A23))
            .border(
                1.dp,
                if (active) activeAccent.copy(alpha = 0.7f) else StudioColors.Border,
                RoundedCornerShape(8.dp)
            )
            .clickable { onClick() }
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (active) activeAccent else StudioColors.Ink,
            fontSize = 12.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1
        )
    }
}

@Composable
fun DiagnosticsDialog(
    status: DspEngineStatus,
    onReattach: () -> Unit,
    onToggleHwEq: () -> Unit,
    onToggleCoexist: () -> Unit,
    onCopyAdb: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = StudioColors.Panel,
        titleContentColor = StudioColors.Ink,
        title = { Text("Diagnóstico Motor Nativo Android", fontWeight = FontWeight.Bold, fontSize = 16.sp) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = status.statusMessage,
                    color = if (status.dspActive) StudioColors.Emerald else StudioColors.Amber,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    lineHeight = 17.sp
                )
                DiagRow("DynamicsProcessing (32/MBC/Lim)", status.dynamicsActive)
                DiagRow("HW Equalizer (fallback/OEM)", status.equalizerActive)
                DiagRow("BassBoost hardware", status.bassBoostActive)
                DiagRow("Virtualizer 3D hardware", status.virtualizerActive)
                DiagRow("LoudnessEnhancer (boost mB)", status.loudnessActive)
                DiagRow("Sesión Global (0) enlazada", status.globalAttached)
                DiagRow(
                    "Reproductor local directo",
                    status.localSessionId > 0,
                    if (status.localSessionId > 0) "#${status.localSessionId}" else "Inactivo"
                )
                DiagRow("Permiso DUMP (ADB)", status.dumpPermissionGranted)

                if (status.lastError != null) {
                    Text(
                        text = "Error HAL: ${status.lastError}",
                        color = StudioColors.Danger,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp
                    )
                }

                HorizontalDivider(color = StudioColors.Border)

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                        Text("Forzar HW Equalizer (OEM)", color = StudioColors.Ink, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                        Text("Actívalo si Xiaomi/Samsung ignora DynamicsProcessing", color = StudioColors.Muted, fontSize = 11.sp, lineHeight = 15.sp)
                    }
                    Switch(
                        checked = status.forceHwEq,
                        onCheckedChange = { onToggleHwEq() },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color(0xFF0B0D11),
                            checkedTrackColor = StudioColors.Amber
                        )
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                        Text("Modo compatible (otros EQ/estudios)", color = StudioColors.Ink, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                        Text("Usa prioridad segura para coexistir con Wavelet, Poweramp, Dolby o apps de estudio sin bloquearse.", color = StudioColors.Muted, fontSize = 11.sp, lineHeight = 15.sp)
                    }
                    Switch(
                        checked = status.coexistMode,
                        onCheckedChange = { onToggleCoexist() },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color(0xFF0B0D11),
                            checkedTrackColor = StudioColors.Cyan
                        )
                    )
                }

                if (status.controlYielded) {
                    Text(
                        text = "Otra app de ecualizador o estudio tomó el control de este slot. VibraLab sigue activo sin fallar y recuperará el control al cerrarla o pulsar 'Re-enganchar motor'.",
                        color = StudioColors.Amber,
                        fontSize = 11.sp,
                        lineHeight = 16.sp
                    )
                }

                Text(
                    text = "Nota Android 12–15 sin root: algunas apps (Spotify/YouTube) bloquean la sesión global 0. Para garantizar 100% de potencia usa 'Pista demo' o 'Subir canción' dentro de VibraLab. Para ampliar compatibilidad global desde PC:",
                    color = StudioColors.Muted,
                    fontSize = 11.sp,
                    lineHeight = 16.sp
                )
                OutlinedButton(onClick = onCopyAdb, modifier = Modifier.fillMaxWidth()) {
                    Text("Copiar comando ADB DUMP", color = StudioColors.Cyan, fontSize = 12.sp)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = onReattach,
                colors = ButtonDefaults.buttonColors(containerColor = StudioColors.Amber)
            ) {
                Text("Re-enganchar motor", color = Color(0xFF0B0D11), fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cerrar", color = StudioColors.Muted)
            }
        }
    )
}

@Composable
private fun DiagRow(label: String, ok: Boolean, detail: String? = null) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier.weight(1f).padding(end = 8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(if (ok) StudioColors.Emerald else StudioColors.Muted.copy(alpha = 0.5f))
            )
            Text(label, color = StudioColors.Ink, fontSize = 12.sp)
        }
        Text(
            text = detail ?: if (ok) "ON" else "OFF",
            color = if (ok) StudioColors.Emerald else StudioColors.Muted,
            fontFamily = FontFamily.Monospace,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold
        )
    }
}

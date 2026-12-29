package com.vibralab.dsp.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs

@Composable
fun StudioCard(
    title: String,
    accent: Color = StudioColors.Amber,
    badge: String? = null,
    subtitle: String? = null,
    content: @Composable () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .background(StudioColors.Panel)
            .border(1.dp, StudioColors.Border, RoundedCornerShape(14.dp))
            .padding(18.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = title.uppercase(),
                color = accent,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.7.sp,
                modifier = Modifier.weight(1f).padding(end = 8.dp)
            )
            if (badge != null) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(accent.copy(alpha = 0.12f))
                        .border(1.dp, accent.copy(alpha = 0.35f), RoundedCornerShape(6.dp))
                        .padding(horizontal = 8.dp, vertical = 3.dp)
                ) {
                    Text(
                        text = badge,
                        color = accent,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
        if (subtitle != null) {
            Spacer(Modifier.height(6.dp))
            Text(
                text = subtitle,
                color = StudioColors.Muted,
                fontSize = 12.sp,
                lineHeight = 17.sp
            )
        }
        Spacer(Modifier.height(14.dp))
        content()
    }
}

@Composable
fun StudioSliderRow(
    label: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    readout: String,
    accent: Color = StudioColors.Amber,
    subtitle: String? = null,
    defaultValue: Float? = null,
    onReset: (() -> Unit)? = null,
    onValueChange: (Float) -> Unit
) {
    val canReset = onReset != null && defaultValue != null && abs(value - defaultValue) > 0.04f

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 10.dp)) {
                Text(
                    text = label,
                    color = StudioColors.Ink,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    lineHeight = 18.sp
                )
                if (subtitle != null) {
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = subtitle,
                        color = StudioColors.Muted,
                        fontSize = 11.sp,
                        lineHeight = 15.sp
                    )
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = readout,
                    color = accent,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
                if (canReset) {
                    Text(
                        text = "↺",
                        color = StudioColors.Muted,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(5.dp))
                            .background(StudioColors.Bg)
                            .border(1.dp, StudioColors.Border, RoundedCornerShape(5.dp))
                            .clickable { onReset?.invoke() }
                            .padding(horizontal = 6.dp, vertical = 2.dp)
                    )
                }
            }
        }
        Spacer(Modifier.height(2.dp))
        Slider(
            value = value.coerceIn(valueRange.start, valueRange.endInclusive),
            onValueChange = onValueChange,
            valueRange = valueRange,
            colors = SliderDefaults.colors(
                thumbColor = accent,
                activeTrackColor = accent,
                inactiveTrackColor = Color(0xFF262E3B)
            ),
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
fun StudioNumericHzInput(
    label: String,
    freqHz: Float,
    minHz: Float,
    maxHz: Float,
    accent: Color = StudioColors.Amber,
    onApplyHz: (Float) -> Unit
) {
    var text by remember { mutableStateOf(String.format("%.1f", freqHz).trimEnd('0').trimEnd('.')) }

    LaunchedEffect(freqHz) {
        val currentParsed = text.replace(',', '.').toFloatOrNull()
        if (currentParsed == null || abs(currentParsed - freqHz) >= 0.5f) {
            text = if (freqHz >= 100f) freqHz.toInt().toString()
            else String.format("%.1f", freqHz).trimEnd('0').trimEnd('.')
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                color = StudioColors.Ink,
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = "${formatHz(freqHz)} · ${freqToNoteLabel(freqHz)}",
                color = accent,
                fontFamily = FontFamily.Monospace,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                singleLine = true,
                placeholder = {
                    Text(
                        "${minHz.toInt()} – ${maxHz.toInt()} Hz",
                        color = StudioColors.Muted,
                        fontSize = 12.sp
                    )
                },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                textStyle = TextStyle(
                    color = StudioColors.Ink,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 13.sp
                ),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = accent,
                    unfocusedBorderColor = StudioColors.Border,
                    focusedContainerColor = StudioColors.Bg,
                    unfocusedContainerColor = StudioColors.Bg
                ),
                modifier = Modifier.weight(1f).height(52.dp)
            )
            Spacer(Modifier.width(2.dp))
            Button(
                onClick = {
                    val parsed = text.replace(',', '.').toFloatOrNull()
                    if (parsed != null) {
                        onApplyHz(parsed.coerceIn(minHz, maxHz))
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = accent),
                shape = RoundedCornerShape(8.dp),
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
                modifier = Modifier.height(48.dp)
            ) {
                Text(
                    text = "Aplicar Hz",
                    color = Color(0xFF0B0D11),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}

@Composable
fun StudioToggleRow(
    label: String,
    subtitle: String? = null,
    checked: Boolean,
    accent: Color = StudioColors.Amber,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 14.dp)) {
            Text(
                text = label,
                color = StudioColors.Ink,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                lineHeight = 18.sp
            )
            if (subtitle != null) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    color = StudioColors.Muted,
                    fontSize = 11.sp,
                    lineHeight = 15.sp
                )
            }
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Color(0xFF0B0D11),
                checkedTrackColor = accent,
                uncheckedThumbColor = StudioColors.Muted,
                uncheckedTrackColor = StudioColors.SurfaceRaised
            )
        )
    }
}

fun formatSignedDb(db: Float): String {
    val rounded = if (abs(db) < 0.05f) 0f else db
    return if (rounded > 0f) String.format("+%.1f dB", rounded) else String.format("%.1f dB", rounded)
}

fun formatHz(hz: Float): String {
    return if (hz >= 1000f) String.format("%.2f kHz", hz / 1000f) else String.format("%.0f Hz", hz)
}

private val NOTE_NAMES = arrayOf("C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B")

fun freqToNoteLabel(hz: Float): String {
    val safeHz = hz.coerceAtLeast(16f)
    val midi = kotlin.math.round(69.0 + 12.0 * kotlin.math.log2(safeHz / 440.0)).toInt()
    val name = NOTE_NAMES[((midi % 12) + 12) % 12]
    val octave = midi / 12 - 1
    return "$name$octave"
}

data class RattleZoneInfo(val label: String, val intensity: Float)

fun calculateWindowRattleZone(hz: Float): RattleZoneInfo = when {
    hz <= 25f -> RattleZoneInfo("Ventanales / Cristal grande", 0.92f)
    hz <= 38f -> RattleZoneInfo("Ventanas corredizas / Pisos madera", 0.85f)
    hz <= 55f -> RattleZoneInfo("Pisos concreto / Puertas / Auto", 0.78f)
    hz <= 90f -> RattleZoneInfo("Pecho / Diafragma / Muebles", 0.70f)
    else -> RattleZoneInfo("Punch medio-grave", 0.55f)
}

fun logFreqToNorm(hz: Float, minHz: Float, maxHz: Float): Float {
    val safe = hz.coerceIn(minHz, maxHz).toDouble()
    return ((kotlin.math.ln(safe / minHz) / kotlin.math.ln((maxHz / minHz).toDouble())).toFloat()).coerceIn(0f, 1f)
}

fun normToLogFreq(norm: Float, minHz: Float, maxHz: Float): Float {
    val n = norm.coerceIn(0f, 1f).toDouble()
    return (minHz * Math.pow((maxHz / minHz).toDouble(), n)).toFloat().coerceIn(minHz, maxHz)
}

package com.vibralab.dsp.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs

@Composable
fun StudioCard(
    title: String,
    accent: Color = StudioColors.Amber,
    badge: String? = null,
    content: @Composable () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(StudioColors.Panel)
            .border(1.dp, StudioColors.Border, RoundedCornerShape(12.dp))
            .padding(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = title.uppercase(),
                color = accent,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.8.sp
            )
            if (badge != null) {
                Text(
                    text = badge,
                    color = StudioColors.Muted,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.sp
                )
            }
        }
        Spacer(Modifier.height(10.dp))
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
    onValueChange: (Float) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = label,
                    color = StudioColors.Ink,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium
                )
                if (subtitle != null) {
                    Text(
                        text = subtitle,
                        color = StudioColors.Muted,
                        fontSize = 10.sp
                    )
                }
            }
            Text(
                text = readout,
                color = accent,
                fontFamily = FontFamily.Monospace,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold
            )
        }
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
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(
                text = label,
                color = StudioColors.Ink,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    color = StudioColors.Muted,
                    fontSize = 10.sp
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


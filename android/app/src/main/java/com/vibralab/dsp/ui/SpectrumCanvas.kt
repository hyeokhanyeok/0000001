package com.vibralab.dsp.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vibralab.dsp.audio.DspRepository
import com.vibralab.dsp.audio.DspState
import kotlin.math.log10
import kotlin.math.max
import kotlin.math.sin

private val BAND_MARKERS = listOf(
    24f to "Vidrio",
    40f to "Piso",
    80f to "Sub",
    220f to "Grave",
    1000f to "Voz",
    3500f to "Pres.",
    10000f to "Plat."
)

private fun hzToXNorm(hz: Float): Float {
    val minLog = log10(16.0)
    val maxLog = log10(18000.0)
    return ((log10(hz.coerceIn(16f, 18000f).toDouble()) - minLog) / (maxLog - minLog)).toFloat()
}

private fun levelToDb(level: Float): Float {
    if (level <= 0.025f) return -60f
    return (20.0 * log10(level.coerceIn(0.001f, 1f).toDouble())).toFloat().coerceIn(-60f, 0f)
}

@Composable
fun SpectrumCanvas(
    state: DspState,
    visualizerActive: Boolean,
    audioPlaying: Boolean,
    onToggleRouting: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val fftBins by DspRepository.fftBins.collectAsState()
    val pcmLevels by DspRepository.pcmPeakLevels.collectAsState()
    val activeFocusHz = if (state.toneGen.enabled) state.toneGen.freqHz else state.woofer.freqHz
    val combinedCurve = state.computeCombinedDisplayCurve()
    val duckingWarning = state.bass.routingMode == "classic_ducking"
    val hasPcmMeters = audioPlaying && pcmLevels.size >= 4 && pcmLevels[3] > 0.005f

    val subLevel = when {
        hasPcmMeters -> pcmLevels[0].coerceIn(0f, 1f)
        fftBins.size >= 8 && visualizerActive -> fftBins.slice(0..7).maxOrNull() ?: 0f
        audioPlaying -> (0.28f + (if (state.woofer.active) max(0f, state.woofer.gainDb) / 36f else 0f) + max(0f, state.bass.subLowDb) / 36f).coerceIn(0f, 1f)
        else -> 0.01f
    }

    val vocalLevel = when {
        hasPcmMeters -> pcmLevels[1].coerceIn(0f, 1f)
        fftBins.size >= 24 && visualizerActive -> fftBins.slice(12..23).maxOrNull() ?: 0f
        audioPlaying -> {
            val duckDrop = if (duckingWarning) 0.16f else 0f
            (0.24f - duckDrop + (state.vocalValue("parallelBoost") / 400f) + max(0f, state.vocalValue("masterVocalDb")) / 36f).coerceIn(0.05f, 1f)
        }
        else -> 0.01f
    }

    val airLevel = when {
        hasPcmMeters -> pcmLevels[2].coerceIn(0f, 1f)
        fftBins.size >= 32 && visualizerActive -> fftBins.slice(24..31).maxOrNull() ?: 0f
        audioPlaying -> (0.18f + max(0f, state.surround.airBrightnessDb) / 30f + max(0f, state.vocalValue("airDb")) / 36f).coerceIn(0.04f, 1f)
        else -> 0.01f
    }

    val peakLevel = if (hasPcmMeters) pcmLevels[3].coerceIn(0f, 1f) else max(subLevel, max(vocalLevel, airLevel))
    val peakDb = levelToDb(peakLevel)
    val subDb = levelToDb(subLevel)
    val vocalDb = levelToDb(vocalLevel)
    val airDb = levelToDb(airLevel)

    val duckingLossDb = if (duckingWarning) {
        val bassLoad = (if (state.woofer.active) max(0f, state.woofer.gainDb) else 0f) + max(0f, state.bass.subLowDb)
        -((bassLoad * 0.45f).coerceIn(0f, 8.5f))
    } else 0f

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(StudioColors.Panel)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1) Spectrum Analyzer (16 Hz - 18 kHz) — generous 136dp height with legible 10sp labels
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(136.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(Color(0xFF0D1016))
                .border(1.dp, StudioColors.Border, RoundedCornerShape(10.dp))
        ) {
            Canvas(modifier = Modifier.fillMaxWidth().height(136.dp)) {
                val w = size.width
                val h = size.height
                val topPad = 26.dp.toPx()
                val bottomPad = 22.dp.toPx()
                val usableH = h - bottomPad - topPad
                val midY = topPad + usableH / 2f

                // Resonance highlight zone (16 - 48 Hz: Vidrios & Pisos)
                val rx1 = hzToXNorm(16f) * w
                val rx2 = hzToXNorm(48f) * w
                drawRect(
                    color = StudioColors.Amber.copy(alpha = 0.08f),
                    topLeft = Offset(rx1, 0f),
                    size = Size(rx2 - rx1, h)
                )

                // Vocal protection zone (400 - 4000 Hz)
                val vx1 = hzToXNorm(400f) * w
                val vx2 = hzToXNorm(4000f) * w
                drawRect(
                    color = StudioColors.Cyan.copy(alpha = 0.05f),
                    topLeft = Offset(vx1, 0f),
                    size = Size(vx2 - vx1, h)
                )

                // Horizontal grid lines
                for (i in 1..3) {
                    val gy = topPad + usableH * i / 4f
                    drawLine(
                        color = Color.White.copy(alpha = 0.06f),
                        start = Offset(0f, gy),
                        end = Offset(w, gy),
                        strokeWidth = 1f
                    )
                }

                // Vertical frequency marker grid lines
                for ((hz, _) in BAND_MARKERS) {
                    val mx = hzToXNorm(hz) * w
                    drawLine(
                        color = Color.White.copy(alpha = 0.07f),
                        start = Offset(mx, topPad),
                        end = Offset(mx, h - bottomPad),
                        strokeWidth = 1f
                    )
                }

                // Live FFT bars
                val barCount = 32
                val barW = w / barCount
                for (i in 0 until barCount) {
                    val bin = if (i < fftBins.size) fftBins[i].coerceIn(0f, 1f) else 0f
                    if (bin > 0.01f) {
                        val bh = bin * usableH
                        val barColor = when {
                            i < 8 -> StudioColors.Amber.copy(alpha = 0.36f)
                            i < 22 -> StudioColors.Cyan.copy(alpha = 0.28f)
                            else -> Color(0xFF94A3B8).copy(alpha = 0.25f)
                        }
                        drawRect(
                            color = barColor,
                            topLeft = Offset(i * barW + 1f, h - bottomPad - bh),
                            size = Size((barW - 2f).coerceAtLeast(1f), bh)
                        )
                    }
                }

                // Active combined EQ + DSP response curve
                val curvePath = Path()
                val fillPath = Path()
                val steps = combinedCurve.size
                for (i in 0 until steps) {
                    val x = (i.toFloat() / (steps - 1)) * w
                    val y = midY - (combinedCurve[i] / 18f) * (usableH * 0.46f)
                    if (i == 0) {
                        curvePath.moveTo(x, y)
                        fillPath.moveTo(x, h - bottomPad)
                        fillPath.lineTo(x, y)
                    } else {
                        curvePath.lineTo(x, y)
                        fillPath.lineTo(x, y)
                    }
                }
                fillPath.lineTo(w, h - bottomPad)
                fillPath.close()

                drawPath(
                    path = fillPath,
                    brush = Brush.horizontalGradient(
                        colors = listOf(
                            StudioColors.Amber.copy(alpha = if (state.bypassed) 0.06f else 0.28f),
                            StudioColors.Cyan.copy(alpha = if (state.bypassed) 0.05f else 0.18f),
                            Color(0xFF94A3B8).copy(alpha = 0.12f)
                        )
                    )
                )
                drawPath(
                    path = curvePath,
                    color = if (state.bypassed) StudioColors.Muted else StudioColors.Amber,
                    style = Stroke(width = 2.2.dp.toPx())
                )

                // Active target frequency cursor
                val fx = hzToXNorm(activeFocusHz) * w
                drawLine(
                    color = StudioColors.Amber.copy(alpha = 0.9f),
                    start = Offset(fx, topPad),
                    end = Offset(fx, h - bottomPad),
                    strokeWidth = 1.5.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
                )
            }

            // Top overlay readout
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 7.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f).padding(end = 8.dp)
                ) {
                    Text(
                        text = "Espectro 16–18k · ",
                        color = StudioColors.Muted,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "Foco ${activeFocusHz.toInt()} Hz",
                        color = StudioColors.Amber,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                }
                Text(
                    text = when {
                        state.bypassed -> "Original"
                        visualizerActive -> "Audio en vivo"
                        audioPlaying -> "Reproduciendo"
                        else -> "En espera"
                    },
                    color = if (state.bypassed) StudioColors.Cyan else StudioColors.Muted,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.sp,
                    maxLines = 1
                )
            }

            // Bottom frequency markers
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 5.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                BAND_MARKERS.forEach { (hz, lbl) ->
                    Text(
                        text = lbl,
                        color = when {
                            hz <= 80f -> Color(0xFFC79238)
                            hz <= 3500f -> Color(0xFF5FA8CC)
                            else -> Color(0xFF8B95A7)
                        },
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }

        // 2) Full-width Wave Excursion Oscilloscope (never squeezed next to meters!)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(74.dp)
                .clip(RoundedCornerShape(10.dp))
                .background(Color(0xFF0D1016))
                .border(1.dp, StudioColors.Border, RoundedCornerShape(10.dp))
        ) {
            Canvas(modifier = Modifier.fillMaxWidth().height(74.dp)) {
                val w = size.width
                val h = size.height
                val midY = h / 2f + 6.dp.toPx()
                drawLine(
                    color = Color.White.copy(alpha = 0.08f),
                    start = Offset(0f, midY),
                    end = Offset(w, midY),
                    strokeWidth = 1f
                )
                val path = Path()
                val amp = if (audioPlaying || visualizerActive) {
                    (subLevel * 0.42f + vocalLevel * 0.3f + 0.12f).coerceIn(0.1f, 0.38f) * h
                } else 2.5f
                val pts = 84
                for (i in 0 until pts) {
                    val t = i.toFloat() / (pts - 1)
                    val x = t * w
                    val mod = if (i / 3 < fftBins.size) fftBins[i / 3] * 0.35f else 0f
                    val y = midY - (sin(t * 20.0) * 0.65 + sin(t * 46.0) * 0.35).toFloat() * amp * (1f + mod)
                    if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                }
                drawPath(
                    path = path,
                    color = if (duckingWarning) Color(0xFFFB7185) else StudioColors.Cyan,
                    style = Stroke(width = 1.8.dp.toPx())
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Excursión de onda",
                    color = StudioColors.Muted,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.sp
                )
                Text(
                    text = if (peakDb <= -59f) "-∞ dB" else "${peakDb.toInt()} dB",
                    color = if (duckingWarning) Color(0xFFFB7185) else StudioColors.Cyan,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }

        // 3) Full-width Vocal Protection Meters (comfortable breathing room + numeric dB readouts)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(Color(0xFF0D1016))
                .border(1.dp, StudioColors.Border, RoundedCornerShape(10.dp))
                .padding(horizontal = 12.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Protección vocal",
                    color = StudioColors.Ink,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(Color(0xFF161A23))
                        .border(1.dp, StudioColors.Border, RoundedCornerShape(6.dp))
                        .padding(3.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "Paralelo",
                        color = if (!duckingWarning) StudioColors.Cyan else StudioColors.Muted,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(if (!duckingWarning) StudioColors.Cyan.copy(alpha = 0.2f) else Color.Transparent)
                            .clickable { onToggleRouting("parallel_protected") }
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                    Text(
                        text = "Bombeo",
                        color = if (duckingWarning) Color(0xFFFB7185) else StudioColors.Muted,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(if (duckingWarning) Color(0xFFFB7185).copy(alpha = 0.2f) else Color.Transparent)
                            .clickable { onToggleRouting("classic_ducking") }
                            .padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            MeterRow("Sub / Woofer", subLevel, subDb, StudioColors.Amber)
            MeterRow("Voz / Medios", vocalLevel, vocalDb, if (duckingWarning) Color(0xFFFB7185) else StudioColors.Cyan)
            MeterRow("Brillo / Plat.", airLevel, airDb, Color(0xFFCBD5E1))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (duckingWarning) "Voz aplastada por el sub-grave" else if (state.bass.antiDucking) "Sin bajada de voz (bandas protegidas)" else "Bandas separadas",
                    color = StudioColors.Muted,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.sp
                )
                Text(
                    text = if (duckingLossDb < -0.1f) String.format("%.1f dB", duckingLossDb) else "+0.0 dB",
                    color = if (duckingWarning) Color(0xFFFB7185) else StudioColors.Cyan,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }
}

@Composable
private fun MeterRow(label: String, level: Float, db: Float, color: Color) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Text(
            text = label,
            color = StudioColors.Muted,
            fontFamily = FontFamily.Monospace,
            fontSize = 11.sp,
            modifier = Modifier.width(96.dp),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Box(
            modifier = Modifier
                .weight(1f)
                .height(8.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(Color(0xFF1C212C))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(level.coerceIn(0.02f, 1f))
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(4.dp))
                    .background(color)
            )
        }
        Text(
            text = if (db <= -59f) "-∞" else "${db.toInt()} dB",
            color = Color(0xFFC5CBD6),
            fontFamily = FontFamily.Monospace,
            fontSize = 11.sp,
            modifier = Modifier.width(44.dp),
            maxLines = 1
        )
    }
}

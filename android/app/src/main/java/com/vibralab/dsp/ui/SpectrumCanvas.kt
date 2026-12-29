package com.vibralab.dsp.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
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
import com.vibralab.dsp.audio.DspState
import kotlin.math.abs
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

@Composable
fun SpectrumCanvas(
    state: DspState,
    fftBins: FloatArray,
    visualizerActive: Boolean,
    audioPlaying: Boolean,
    onToggleRouting: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val activeFocusHz = if (state.toneGen.enabled) state.toneGen.freqHz else state.woofer.freqHz
    val combinedCurve = state.computeCombinedDisplayCurve()
    val duckingWarning = state.bass.routingMode == "classic_ducking"

    // Derive band levels cleanly from live FFT or gentle EQ curve fallback
    val subLevel = if (fftBins.size >= 8 && visualizerActive) {
        fftBins.slice(0..7).maxOrNull() ?: 0f
    } else if (audioPlaying) {
        (0.28f + (if (state.woofer.active) max(0f, state.woofer.gainDb) / 36f else 0f) + max(0f, state.bass.subLowDb) / 36f).coerceIn(0f, 1f)
    } else 0.02f

    val vocalLevel = if (fftBins.size >= 24 && visualizerActive) {
        fftBins.slice(12..23).maxOrNull() ?: 0f
    } else if (audioPlaying) {
        val duckDrop = if (duckingWarning) 0.16f else 0f
        (0.24f - duckDrop + (state.vocalValue("parallelBoost") / 400f) + max(0f, state.vocalValue("masterVocalDb")) / 36f).coerceIn(0.05f, 1f)
    } else 0.02f

    val airLevel = if (fftBins.size >= 32 && visualizerActive) {
        fftBins.slice(24..31).maxOrNull() ?: 0f
    } else if (audioPlaying) {
        (0.18f + max(0f, state.surround.airBrightnessDb) / 30f + max(0f, state.vocalValue("airDb")) / 36f).coerceIn(0.04f, 1f)
    } else 0.02f

    val duckingLossDb = if (duckingWarning) {
        val bassLoad = (if (state.woofer.active) max(0f, state.woofer.gainDb) else 0f) + max(0f, state.bass.subLowDb)
        -((bassLoad * 0.45f).coerceIn(0f, 8.5f))
    } else 0f

    Column(
        modifier = modifier
            .fillMaxWidth()
            .background(StudioColors.Panel)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // 1) Spectrum Analyzer (16 Hz - 18 kHz)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(98.dp)
                .clip(RoundedCornerShape(8.dp))
                .background(Color(0xFF0D1016))
                .border(1.dp, StudioColors.Border, RoundedCornerShape(8.dp))
        ) {
            Canvas(modifier = Modifier.fillMaxWidth().height(98.dp)) {
                val w = size.width
                val h = size.height
                val bottomPad = 16.dp.toPx()
                val usableH = h - bottomPad - 18.dp.toPx()
                val midY = 18.dp.toPx() + usableH / 2f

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
                    val gy = h * i / 4f
                    drawLine(
                        color = Color.White.copy(alpha = 0.05f),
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
                        start = Offset(mx, 0f),
                        end = Offset(mx, h - bottomPad),
                        strokeWidth = 1f
                    )
                }

                // Live FFT bars (if visualizer active)
                val barCount = 32
                val barW = w / barCount
                for (i in 0 until barCount) {
                    val bin = if (i < fftBins.size) fftBins[i].coerceIn(0f, 1f) else 0f
                    if (bin > 0.01f) {
                        val bh = bin * (h - bottomPad - 18.dp.toPx())
                        val barColor = when {
                            i < 8 -> StudioColors.Amber.copy(alpha = 0.34f)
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
                    val y = midY - (combinedCurve[i] / 18f) * (usableH * 0.48f)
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
                            StudioColors.Amber.copy(alpha = if (state.bypassed) 0.06f else 0.26f),
                            StudioColors.Cyan.copy(alpha = if (state.bypassed) 0.05f else 0.16f),
                            Color(0xFF94A3B8).copy(alpha = 0.12f)
                        )
                    )
                )
                drawPath(
                    path = curvePath,
                    color = if (state.bypassed) StudioColors.Muted else StudioColors.Amber,
                    style = Stroke(width = 2.dp.toPx())
                )

                // Active target frequency cursor
                val fx = hzToXNorm(activeFocusHz) * w
                drawLine(
                    color = StudioColors.Amber.copy(alpha = 0.85f),
                    start = Offset(fx, 18.dp.toPx()),
                    end = Offset(fx, h - bottomPad),
                    strokeWidth = 1.3.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
                )
            }

            // Top overlay readout matching web SpectrumDeck
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "Espectro 16 Hz – 18 kHz · ",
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
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Text(
                    text = when {
                        state.bypassed -> "Original (sin efectos)"
                        visualizerActive -> "Audio en vivo"
                        audioPlaying -> "Reproduciendo"
                        else -> "Sin canción"
                    },
                    color = if (state.bypassed) StudioColors.Cyan else StudioColors.Muted,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.sp
                )
            }

            // Bottom markers matching web SpectrumDeck
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                BAND_MARKERS.forEach { (hz, lbl) ->
                    Text(
                        text = lbl,
                        color = when {
                            hz <= 80f -> Color(0xFFC79238)
                            hz <= 3500f -> Color(0xFF5FA8CC)
                            else -> Color(0xFF7B8498)
                        },
                        fontFamily = FontFamily.Monospace,
                        fontSize = 8.sp
                    )
                }
            }
        }

        // 2) Bottom row: Compact Oscilloscope + Vocal Protection Meters (exact web SpectrumDeck layout)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // Oscilloscope
            Box(
                modifier = Modifier
                    .weight(0.42f)
                    .height(74.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0xFF0D1016))
                    .border(1.dp, StudioColors.Border, RoundedCornerShape(8.dp))
            ) {
                Canvas(modifier = Modifier.fillMaxWidth().height(74.dp)) {
                    val w = size.width
                    val h = size.height
                    val midY = h / 2f + 4.dp.toPx()
                    drawLine(
                        color = Color.White.copy(alpha = 0.08f),
                        start = Offset(0f, midY),
                        end = Offset(w, midY),
                        strokeWidth = 1f
                    )
                    val path = Path()
                    val amp = if (audioPlaying || visualizerActive) {
                        (subLevel * 0.4f + vocalLevel * 0.35f + 0.12f).coerceIn(0.1f, 0.42f) * h
                    } else 3f
                    val pts = 64
                    for (i in 0 until pts) {
                        val t = i.toFloat() / (pts - 1)
                        val x = t * w
                        val mod = if (i < fftBins.size / 2) fftBins[i] * 0.4f else 0f
                        val y = midY - (sin(t * 18.0) * 0.65 + sin(t * 42.0) * 0.35).toFloat() * amp * (1f + mod)
                        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                    }
                    drawPath(
                        path = path,
                        color = if (duckingWarning) Color(0xFFFB7185) else StudioColors.Cyan,
                        style = Stroke(width = 1.6.dp.toPx())
                    )
                }
                Text(
                    text = "Excursión",
                    color = StudioColors.Muted,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 9.sp,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                )
            }

            // Protección vocal meters
            Column(
                modifier = Modifier
                    .weight(0.58f)
                    .height(74.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0xFF0D1016))
                    .border(1.dp, StudioColors.Border, RoundedCornerShape(8.dp))
                    .padding(horizontal = 8.dp, vertical = 5.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Protección vocal", color = StudioColors.Ink, fontSize = 9.sp, fontWeight = FontWeight.Medium)
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(4.dp))
                            .background(Color(0xFF161A23))
                            .padding(2.dp),
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Text(
                            text = "Paralelo",
                            color = if (!duckingWarning) StudioColors.Cyan else StudioColors.Muted,
                            fontSize = 8.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier
                                .clip(RoundedCornerShape(3.dp))
                                .background(if (!duckingWarning) StudioColors.Cyan.copy(alpha = 0.2f) else Color.Transparent)
                                .clickable { onToggleRouting("parallel_protected") }
                                .padding(horizontal = 5.dp, vertical = 1.dp)
                        )
                        Text(
                            text = "Bombeo",
                            color = if (duckingWarning) Color(0xFFFB7185) else StudioColors.Muted,
                            fontSize = 8.sp,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier
                                .clip(RoundedCornerShape(3.dp))
                                .background(if (duckingWarning) Color(0xFFFB7185).copy(alpha = 0.2f) else Color.Transparent)
                                .clickable { onToggleRouting("classic_ducking") }
                                .padding(horizontal = 5.dp, vertical = 1.dp)
                        )
                    }
                }

                MeterRow("Sub / Woofer", subLevel, StudioColors.Amber)
                MeterRow("Voz / Medios", vocalLevel, if (duckingWarning) Color(0xFFFB7185) else StudioColors.Cyan)
                MeterRow("Brillo / Plat.", airLevel, Color(0xFFCBD5E1))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = if (duckingWarning) "Voz aplastada" else if (state.bass.antiDucking) "Sin bajada de voz" else "Bandas separadas",
                        color = StudioColors.Muted,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 8.sp
                    )
                    Text(
                        text = if (duckingLossDb < -0.1f) String.format("%.1f dB", duckingLossDb) else "+0.0 dB",
                        color = if (duckingWarning) Color(0xFFFB7185) else StudioColors.Cyan,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 8.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    }
}

@Composable
private fun MeterRow(label: String, level: Float, color: Color) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Text(
            text = label,
            color = StudioColors.Muted,
            fontFamily = FontFamily.Monospace,
            fontSize = 8.sp,
            modifier = Modifier.width(68.dp),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Box(
            modifier = Modifier
                .weight(1f)
                .height(4.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(Color(0xFF1C212C))
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(level.coerceIn(0.02f, 1f))
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(2.dp))
                    .background(color)
            )
        }
    }
}

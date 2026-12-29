package com.vibralab.dsp.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.vibralab.dsp.audio.DspState
import com.vibralab.dsp.audio.EQ32_FREQS
import kotlin.math.ln

@Composable
fun SpectrumCanvas(
    state: DspState,
    fftBins: FloatArray,
    visualizerActive: Boolean,
    modifier: Modifier = Modifier
) {
    val curve = remember(state) {
        if (state.enabled) state.computeCombinedEq32Bands() else FloatArray(32)
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(StudioColors.Panel)
            .border(1.dp, StudioColors.Border, RoundedCornerShape(12.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (visualizerActive) "ESPECTRO EN VIVO + CURVA 32 BANDAS" else "CURVA DE RESPUESTA 32 BANDAS",
                color = StudioColors.Muted,
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 0.8.sp
            )
            Text(
                text = "±18 dB",
                color = StudioColors.Amber,
                fontFamily = FontFamily.Monospace,
                fontSize = 10.sp,
                fontWeight = FontWeight.Medium
            )
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(126.dp)
                .padding(top = 6.dp)
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                val midY = h / 2f

                // Horizontal dB grid lines (-12, -6, 0, +6, +12)
                for (db in listOf(-12f, -6f, 0f, 6f, 12f)) {
                    val y = midY - (db / 18f) * (h * 0.45f)
                    drawLine(
                        color = if (db == 0f) Color(0xFF3A4454) else Color(0xFF1D232E),
                        start = Offset(0f, y),
                        end = Offset(w, y),
                        strokeWidth = if (db == 0f) 1.5f else 1f
                    )
                }

                // Vertical log grid markers
                val minLog = ln(20.0)
                val maxLog = ln(20000.0)
                for (f in listOf(31.5f, 63f, 125f, 250f, 500f, 1000f, 2000f, 4000f, 8000f, 16000f)) {
                    val x = ((ln(f.toDouble()) - minLog) / (maxLog - minLog)).toFloat() * w
                    drawLine(
                        color = Color(0xFF1B202A),
                        start = Offset(x, 0f),
                        end = Offset(x, h),
                        strokeWidth = 1f
                    )
                }

                // Live FFT bars (if Visualizer permission granted)
                val barCount = 32
                val slotW = w / barCount
                val barW = (slotW * 0.62f).coerceAtLeast(2f)
                for (i in 0 until barCount) {
                    val amp = if (visualizerActive) fftBins.getOrElse(i) { 0f } else 0.03f
                    val barH = (amp * h * 0.9f).coerceAtLeast(2f)
                    val x = i * slotW + (slotW - barW) / 2f
                    val tint = when {
                        i < 8 -> StudioColors.Amber.copy(alpha = if (visualizerActive) 0.42f else 0.14f)
                        i < 16 -> StudioColors.Emerald.copy(alpha = if (visualizerActive) 0.36f else 0.12f)
                        i < 24 -> StudioColors.Violet.copy(alpha = if (visualizerActive) 0.36f else 0.12f)
                        else -> StudioColors.Cyan.copy(alpha = if (visualizerActive) 0.36f else 0.12f)
                    }
                    drawRoundRect(
                        color = tint,
                        topLeft = Offset(x, h - barH),
                        size = Size(barW, barH),
                        cornerRadius = CornerRadius(2f, 2f)
                    )
                }

                // Woofer focus vertical indicator
                if (state.enabled && state.wooferEnabled) {
                    val wx = ((ln(state.wooferFreqHz.toDouble()) - minLog) / (maxLog - minLog))
                        .toFloat().coerceIn(0f, 1f) * w
                    drawLine(
                        color = StudioColors.Amber.copy(alpha = 0.45f),
                        start = Offset(wx, 0f),
                        end = Offset(wx, h),
                        strokeWidth = 2f
                    )
                }

                // Smooth 32-band EQ curve
                val linePath = Path()
                val fillPath = Path()
                for (i in 0 until 32) {
                    val x = ((ln(EQ32_FREQS[i].toDouble()) - minLog) / (maxLog - minLog))
                        .toFloat().coerceIn(0f, 1f) * w
                    val y = midY - (curve[i] / 18f) * (h * 0.45f)
                    if (i == 0) {
                        linePath.moveTo(x, y)
                        fillPath.moveTo(x, midY)
                        fillPath.lineTo(x, y)
                    } else {
                        val prevX = ((ln(EQ32_FREQS[i - 1].toDouble()) - minLog) / (maxLog - minLog))
                            .toFloat().coerceIn(0f, 1f) * w
                        val prevY = midY - (curve[i - 1] / 18f) * (h * 0.45f)
                        val cx = (prevX + x) / 2f
                        linePath.cubicTo(cx, prevY, cx, y, x, y)
                        fillPath.cubicTo(cx, prevY, cx, y, x, y)
                    }
                    if (i == 31) {
                        fillPath.lineTo(x, midY)
                        fillPath.close()
                    }
                }

                val activeColor = if (state.enabled) StudioColors.Amber else StudioColors.Muted
                drawPath(
                    path = fillPath,
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            activeColor.copy(alpha = 0.28f),
                            activeColor.copy(alpha = 0.03f)
                        )
                    )
                )
                drawPath(
                    path = linePath,
                    color = activeColor,
                    style = Stroke(width = 3f, cap = StrokeCap.Round)
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            listOf("20Hz", "63Hz", "250Hz", "1kHz", "4kHz", "10kHz", "20kHz").forEach { lbl ->
                Text(
                    text = lbl,
                    color = StudioColors.Muted,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 9.sp
                )
            }
        }
    }
}

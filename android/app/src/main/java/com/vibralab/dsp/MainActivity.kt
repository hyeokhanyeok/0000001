package com.vibralab.dsp

import android.Manifest
import android.annotation.SuppressLint
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRowDefaults.SecondaryIndicator
import androidx.compose.material3.TabRowDefaults.tabIndicatorOffset
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.vibralab.dsp.audio.CYMBAL_SPECS
import com.vibralab.dsp.audio.DRUM_SPECS
import com.vibralab.dsp.audio.DspForegroundService
import com.vibralab.dsp.audio.DspRepository
import com.vibralab.dsp.audio.DspState
import com.vibralab.dsp.audio.EQ32_LABELS
import com.vibralab.dsp.audio.PresetCodec
import com.vibralab.dsp.audio.VOCAL_SPECS
import com.vibralab.dsp.audio.WOOFER_PRESETS
import com.vibralab.dsp.ui.SpectrumCanvas
import com.vibralab.dsp.ui.StudioCard
import com.vibralab.dsp.ui.StudioColors
import com.vibralab.dsp.ui.StudioSliderRow
import com.vibralab.dsp.ui.StudioToggleRow
import com.vibralab.dsp.ui.VibraLabTheme
import com.vibralab.dsp.ui.formatHz
import com.vibralab.dsp.ui.formatSignedDb

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        DspRepository.init(this)
        DspForegroundService.start(this)

        setContent {
            VibraLabTheme {
                VibraLabAppScreen()
            }
        }
    }
}

private val TABS = listOf(
    "Graves / Woofer",
    "Surround / Caja",
    "16 Tambores",
    "12 Platillos",
    "24 Voces",
    "Comp / 32 EQ",
    "Presets"
)

@SuppressLint("BatteryLife")
@Composable
fun VibraLabAppScreen() {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val state by DspRepository.state.collectAsState()
    val presets by DspRepository.presets.collectAsState()
    val status by DspRepository.status.collectAsState()
    val fftBins by DspRepository.fftBins.collectAsState()

    var selectedTab by remember { mutableIntStateOf(0) }
    var showTransferDialog by remember { mutableStateOf(false) }
    var transferText by remember { mutableStateOf("") }
    var transferFeedback by remember { mutableStateOf<String?>(null) }

    val audioPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            DspForegroundService.start(context, DspForegroundService.ACTION_REFRESH_VISUALIZER)
        }
    }

    val notifPermLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { _ -> }

    val exportDocLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                val json = PresetCodec.exportBundleJson(DspRepository.state.value, DspRepository.presets.value)
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(json.toByteArray(Charsets.UTF_8))
                }
                transferFeedback = "Archivo JSON exportado correctamente."
            }.onFailure {
                transferFeedback = "Error al guardar JSON: ${it.message}"
            }
        }
    }

    val importDocLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                val json = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                    ?: error("Archivo vacío")
                val parsed = PresetCodec.parseImportedJson(json).getOrThrow()
                DspRepository.replaceState(parsed)
                transferFeedback = "Ajustes importados y aplicados (${parsed.countActiveControls()} activos)."
            }.onFailure {
                transferFeedback = "Error al importar: ${it.message}"
            }
        }
    }

    val powerManager = remember(context) { context.getSystemService(PowerManager::class.java) }
    val ignoringBattery = powerManager?.isIgnoringBatteryOptimizations(context.packageName) == true
    val hasRecordPerm = ContextCompat.checkSelfPermission(
        context, Manifest.permission.RECORD_AUDIO
    ) == PackageManager.PERMISSION_GRANTED
    val needsNotifPerm = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED

    Surface(
        modifier = Modifier
            .fillMaxSize()
            .background(StudioColors.Bg)
            .safeDrawingPadding(),
        color = StudioColors.Bg
    ) {
        Column(modifier = Modifier.fillMaxSize()) {

            // Sticky dark studio header
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(StudioColors.Panel)
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(if (state.enabled) StudioColors.Emerald else StudioColors.Muted)
                    )
                    Spacer(Modifier.width(8.dp))
                    Column {
                        Text(
                            text = "VibraLab DSP",
                            color = StudioColors.Ink,
                            fontSize = 16.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (state.enabled) "Sistema Android · ${state.countActiveControls()} activos" else "Bypass / En pausa",
                            color = StudioColors.Muted,
                            fontSize = 10.sp
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    OutlinedButton(
                        onClick = { DspRepository.resetToZero() },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier.height(32.dp)
                    ) {
                        Text("0", color = StudioColors.Ink, fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                    Spacer(Modifier.width(6.dp))
                    OutlinedButton(
                        onClick = {
                            transferFeedback = null
                            transferText = PresetCodec.exportBundleJson(state, presets)
                            showTransferDialog = true
                        },
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                        modifier = Modifier.height(32.dp)
                    ) {
                        Text("JSON", color = StudioColors.Amber, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                    Spacer(Modifier.width(6.dp))
                    Switch(
                        checked = state.enabled,
                        onCheckedChange = { enabled -> DspRepository.updateState { it.copy(enabled = enabled) } },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color(0xFF0B0D11),
                            checkedTrackColor = StudioColors.Amber
                        )
                    )
                }
            }

            HorizontalDivider(color = StudioColors.Border)

            // Compact native system status & permission strip
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF0E1218))
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = status.statusMessage,
                    color = if (status.dspActive) StudioColors.Emerald else StudioColors.Amber,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium
                )

                if (!ignoringBattery) {
                    FilterChip(
                        selected = false,
                        onClick = {
                            runCatching {
                                val intent = Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                                    data = Uri.parse("package:${context.packageName}")
                                }
                                context.startActivity(intent)
                            }
                        },
                        label = { Text("Sin límite batería", fontSize = 10.sp) },
                        colors = FilterChipDefaults.filterChipColors(
                            labelColor = StudioColors.Amber
                        )
                    )
                }

                if (!hasRecordPerm) {
                    FilterChip(
                        selected = false,
                        onClick = { audioPermLauncher.launch(Manifest.permission.RECORD_AUDIO) },
                        label = { Text("Activar espectro vivo", fontSize = 10.sp) },
                        colors = FilterChipDefaults.filterChipColors(
                            labelColor = StudioColors.Cyan
                        )
                    )
                }

                if (needsNotifPerm) {
                    FilterChip(
                        selected = false,
                        onClick = { notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) },
                        label = { Text("Notificación fija", fontSize = 10.sp) },
                        colors = FilterChipDefaults.filterChipColors(
                            labelColor = StudioColors.Violet
                        )
                    )
                }
            }

            // Native Canvas Spectrum + 32-band response graph
            SpectrumCanvas(
                state = state,
                fftBins = fftBins,
                visualizerActive = status.visualizerActive,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)
            )

            // Studio scrollable tabs
            ScrollableTabRow(
                selectedTabIndex = selectedTab,
                containerColor = StudioColors.Panel,
                contentColor = StudioColors.Amber,
                edgePadding = 8.dp,
                indicator = { positions ->
                    if (selectedTab < positions.size) {
                        SecondaryIndicator(
                            modifier = Modifier.tabIndicatorOffset(positions[selectedTab]),
                            color = StudioColors.Amber,
                            height = 2.dp
                        )
                    }
                }
            ) {
                TABS.forEachIndexed { idx, title ->
                    Tab(
                        selected = selectedTab == idx,
                        onClick = { selectedTab = idx },
                        text = {
                            Text(
                                text = title,
                                fontSize = 12.sp,
                                fontWeight = if (selectedTab == idx) FontWeight.Bold else FontWeight.Normal,
                                color = if (selectedTab == idx) StudioColors.Amber else StudioColors.Muted
                            )
                        }
                    )
                }
            }

            // Tab content
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                when (selectedTab) {
                    0 -> item { BassWooferTab(state) }
                    1 -> item { SurroundCajaTab(state) }
                    2 -> item { DrumsTab(state) }
                    3 -> item { CymbalsTab(state) }
                    4 -> item { VocalsTab(state) }
                    5 -> item { CompEq32Tab(state) }
                    6 -> item { PresetsTab(state, presets) }
                }
                item { Spacer(Modifier.height(24.dp)) }
            }
        }
    }

    if (showTransferDialog) {
        AlertDialog(
            onDismissRequest = { showTransferDialog = false },
            containerColor = StudioColors.Panel,
            titleContentColor = StudioColors.Ink,
            title = { Text("Exportar / Importar JSON", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "Exporta todos los ajustes o pega un JSON (nativo o de VibraLab web) para aplicarlo al instante.",
                        color = StudioColors.Muted,
                        fontSize = 12.sp
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { exportDocLauncher.launch("vibralab-android-ajustes.json") },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Guardar .json", fontSize = 11.sp, color = StudioColors.Amber)
                        }
                        OutlinedButton(
                            onClick = { importDocLauncher.launch(arrayOf("application/json", "text/*")) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Abrir .json", fontSize = 11.sp, color = StudioColors.Cyan)
                        }
                    }
                    OutlinedTextField(
                        value = transferText,
                        onValueChange = { transferText = it },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(150.dp),
                        textStyle = androidx.compose.ui.text.TextStyle(
                            fontFamily = FontFamily.Monospace,
                            fontSize = 10.sp,
                            color = StudioColors.Ink
                        ),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = StudioColors.Amber,
                            unfocusedBorderColor = StudioColors.Border
                        )
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        TextButton(onClick = {
                            clipboard.setText(AnnotatedString(transferText))
                            transferFeedback = "JSON copiado al portapapeles."
                        }) {
                            Text("Copiar", color = StudioColors.Muted)
                        }
                        TextButton(onClick = {
                            val pasted = clipboard.getText()?.text
                            if (!pasted.isNullOrBlank()) {
                                transferText = pasted
                                transferFeedback = "Texto pegado. Pulsa Aplicar."
                            }
                        }) {
                            Text("Pegar", color = StudioColors.Muted)
                        }
                    }
                    if (transferFeedback != null) {
                        Text(
                            text = transferFeedback!!,
                            color = if (transferFeedback!!.startsWith("Error")) StudioColors.Danger else StudioColors.Emerald,
                            fontSize = 11.sp
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        PresetCodec.parseImportedJson(transferText)
                            .onSuccess { imported ->
                                DspRepository.replaceState(imported)
                                transferFeedback = "Aplicado (${imported.countActiveControls()} ajustes activos)."
                            }
                            .onFailure {
                                transferFeedback = "Error: ${it.message}"
                            }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = StudioColors.Amber)
                ) {
                    Text("Aplicar", color = Color(0xFF0B0D11), fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showTransferDialog = false }) {
                    Text("Cerrar", color = StudioColors.Muted)
                }
            }
        )
    }
}

@Composable
private fun BassWooferTab(state: DspState) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        StudioCard(title = "Maestro y Protección Vocal", accent = StudioColors.Emerald) {
            StudioSliderRow(
                label = "Ganancia Maestra",
                value = state.masterGainDb,
                valueRange = -12f..12f,
                readout = formatSignedDb(state.masterGainDb),
                accent = StudioColors.Emerald
            ) { v -> DspRepository.updateState { it.copy(masterGainDb = v) } }

            StudioToggleRow(
                label = "Protección de Voz (anti-bajada)",
                subtitle = "Compensa automáticamente las medias cuando subes sub-bass/woofer",
                checked = state.vocalProtection,
                accent = StudioColors.Emerald
            ) { checked -> DspRepository.updateState { it.copy(vocalProtection = checked) } }

            StudioToggleRow(
                label = "Iniciar solo al encender el teléfono",
                subtitle = "Mantiene el servicio DSP activo siempre en segundo plano",
                checked = state.autoStartOnBoot,
                accent = StudioColors.Amber
            ) { checked -> DspRepository.updateState { it.copy(autoStartOnBoot = checked) } }
        }

        StudioCard(
            title = "Super-Woofer / Subwoofer (18 Efectos)",
            accent = StudioColors.Amber,
            badge = if (state.wooferEnabled) "ACTIVO" else "APAGADO"
        ) {
            StudioToggleRow(
                label = "Activar módulo Woofer",
                subtitle = "Resonancia focalizada para vidrios, pisos, puertas y bombos",
                checked = state.wooferEnabled,
                accent = StudioColors.Amber
            ) { checked -> DspRepository.updateState { it.copy(wooferEnabled = checked) } }

            Spacer(Modifier.height(6.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                WOOFER_PRESETS.forEachIndexed { idx, (label, freq) ->
                    FilterChip(
                        selected = state.wooferEffectIndex == idx,
                        onClick = {
                            DspRepository.updateState {
                                it.copy(
                                    wooferEnabled = true,
                                    wooferEffectIndex = idx,
                                    wooferFreqHz = freq
                                )
                            }
                        },
                        label = { Text("$label · ${freq.toInt()}Hz", fontSize = 11.sp) }
                    )
                }
            }

            Spacer(Modifier.height(6.dp))
            StudioSliderRow(
                label = "Frecuencia de Resonancia",
                value = state.wooferFreqHz,
                valueRange = 20f..120f,
                readout = formatHz(state.wooferFreqHz),
                accent = StudioColors.Amber
            ) { v -> DspRepository.updateState { it.copy(wooferFreqHz = v) } }

            StudioSliderRow(
                label = "Ganancia Woofer",
                value = state.wooferGainDb,
                valueRange = 0f..16f,
                readout = formatSignedDb(state.wooferGainDb),
                accent = StudioColors.Amber
            ) { v -> DspRepository.updateState { it.copy(wooferGainDb = v, wooferEnabled = v > 0.05f || it.wooferEnabled) } }

            StudioSliderRow(
                label = "Sub-Bass Profundo (20–120 Hz)",
                value = state.subBassDb,
                valueRange = -12f..12f,
                readout = formatSignedDb(state.subBassDb),
                accent = StudioColors.Amber
            ) { v -> DspRepository.updateState { it.copy(subBassDb = v) } }

            StudioSliderRow(
                label = "BassBoost Hardware Android",
                value = state.bassBoostStrength.toFloat(),
                valueRange = 0f..1000f,
                readout = "${state.bassBoostStrength / 10}%",
                accent = StudioColors.Amber
            ) { v -> DspRepository.updateState { it.copy(bassBoostStrength = v.toInt()) } }

            StudioSliderRow(
                label = "Tremor / Vibración de Piso",
                value = state.tremorDepth,
                valueRange = 0f..12f,
                readout = formatSignedDb(state.tremorDepth),
                accent = StudioColors.Amber
            ) { v -> DspRepository.updateState { it.copy(tremorDepth = v) } }
        }
    }
}

@Composable
private fun SurroundCajaTab(state: DspState) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        StudioCard(title = "Surround Espacial (Virtualizer)", accent = StudioColors.Cyan) {
            StudioSliderRow(
                label = "Amplitud Surround",
                value = state.surroundStrength.toFloat(),
                valueRange = 0f..1000f,
                readout = "${state.surroundStrength / 10}%",
                accent = StudioColors.Cyan,
                subtitle = "Expansión estéreo nativa del sistema Android"
            ) { v -> DspRepository.updateState { it.copy(surroundStrength = v.toInt()) } }
        }

        StudioCard(title = "Caja / Snare", accent = StudioColors.Emerald) {
            StudioSliderRow(
                label = "Cuerpo de Caja (210 Hz)",
                value = state.cajaDb,
                valueRange = -12f..12f,
                readout = formatSignedDb(state.cajaDb),
                accent = StudioColors.Emerald
            ) { v -> DspRepository.updateState { it.copy(cajaDb = v) } }

            StudioSliderRow(
                label = "Ataque / Bordonera (4 kHz)",
                value = state.cajaCrackDb,
                valueRange = -12f..12f,
                readout = formatSignedDb(state.cajaCrackDb),
                accent = StudioColors.Emerald
            ) { v -> DspRepository.updateState { it.copy(cajaCrackDb = v) } }
        }
    }
}

@Composable
private fun DrumsTab(state: DspState) {
    StudioCard(title = "16 Bandas de Tambores / Percusión", accent = StudioColors.Emerald, badge = "±12 dB") {
        DRUM_SPECS.forEachIndexed { idx, spec ->
            val value = state.drumsDb.getOrElse(idx) { 0f }
            StudioSliderRow(
                label = "${idx + 1}. ${spec.name}",
                subtitle = formatHz(spec.freqHz),
                value = value,
                valueRange = -12f..12f,
                readout = formatSignedDb(value),
                accent = StudioColors.Emerald
            ) { v ->
                DspRepository.updateState { st ->
                    val next = st.drumsDb.toMutableList()
                    next[idx] = v
                    st.copy(drumsDb = next)
                }
            }
        }
    }
}

@Composable
private fun CymbalsTab(state: DspState) {
    StudioCard(title = "12 Bandas de Platillos / Brillo", accent = StudioColors.Cyan, badge = "±12 dB") {
        CYMBAL_SPECS.forEachIndexed { idx, spec ->
            val value = state.cymbalsDb.getOrElse(idx) { 0f }
            StudioSliderRow(
                label = "${idx + 1}. ${spec.name}",
                subtitle = formatHz(spec.freqHz),
                value = value,
                valueRange = -12f..12f,
                readout = formatSignedDb(value),
                accent = StudioColors.Cyan
            ) { v ->
                DspRepository.updateState { st ->
                    val next = st.cymbalsDb.toMutableList()
                    next[idx] = v
                    st.copy(cymbalsDb = next)
                }
            }
        }
    }
}

@Composable
private fun VocalsTab(state: DspState) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        StudioCard(title = "Presencia Vocal Maestra", accent = StudioColors.Violet) {
            StudioSliderRow(
                label = "Nivel General de Voz",
                value = state.masterVocalDb,
                valueRange = -12f..12f,
                readout = formatSignedDb(state.masterVocalDb),
                accent = StudioColors.Violet
            ) { v -> DspRepository.updateState { it.copy(masterVocalDb = v) } }
        }

        StudioCard(title = "24 Controles Vocales", accent = StudioColors.Violet, badge = "±12 dB") {
            VOCAL_SPECS.forEachIndexed { idx, spec ->
                val value = state.vocalsDb.getOrElse(idx) { 0f }
                StudioSliderRow(
                    label = "${idx + 1}. ${spec.name}",
                    subtitle = formatHz(spec.freqHz),
                    value = value,
                    valueRange = -12f..12f,
                    readout = formatSignedDb(value),
                    accent = StudioColors.Violet
                ) { v ->
                    DspRepository.updateState { st ->
                        val next = st.vocalsDb.toMutableList()
                        next[idx] = v
                        st.copy(vocalsDb = next)
                    }
                }
            }
        }
    }
}

@Composable
private fun CompEq32Tab(state: DspState) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        StudioCard(
            title = "Compresor Multibanda + Limitador",
            accent = StudioColors.Amber,
            badge = if (state.compEnabled) "ACTIVO" else "APAGADO"
        ) {
            StudioToggleRow(
                label = "Activar Compresor (4 bandas)",
                subtitle = "DynamicsProcessing nativo de Android",
                checked = state.compEnabled,
                accent = StudioColors.Amber
            ) { checked -> DspRepository.updateState { it.copy(compEnabled = checked) } }

            StudioSliderRow(
                label = "Umbral (Threshold)",
                value = state.compThresholdDb,
                valueRange = -48f..0f,
                readout = formatSignedDb(state.compThresholdDb),
                accent = StudioColors.Amber
            ) { v -> DspRepository.updateState { it.copy(compThresholdDb = v) } }

            StudioSliderRow(
                label = "Relación (Ratio)",
                value = state.compRatio,
                valueRange = 1f..20f,
                readout = String.format("%.1f:1", state.compRatio),
                accent = StudioColors.Amber
            ) { v -> DspRepository.updateState { it.copy(compRatio = v) } }

            StudioSliderRow(
                label = "Ataque",
                value = state.compAttackMs,
                valueRange = 1f..200f,
                readout = "${state.compAttackMs.toInt()} ms",
                accent = StudioColors.Amber
            ) { v -> DspRepository.updateState { it.copy(compAttackMs = v) } }

            StudioSliderRow(
                label = "Liberación (Release)",
                value = state.compReleaseMs,
                valueRange = 10f..1000f,
                readout = "${state.compReleaseMs.toInt()} ms",
                accent = StudioColors.Amber
            ) { v -> DspRepository.updateState { it.copy(compReleaseMs = v) } }

            StudioSliderRow(
                label = "Makeup Gain",
                value = state.compMakeupDb,
                valueRange = 0f..16f,
                readout = formatSignedDb(state.compMakeupDb),
                accent = StudioColors.Amber
            ) { v -> DspRepository.updateState { it.copy(compMakeupDb = v) } }

            StudioToggleRow(
                label = "Limitador Anti-Recorte",
                subtitle = "Protege bocinas y audífonos contra distorsión",
                checked = state.limiterEnabled,
                accent = StudioColors.Emerald
            ) { checked -> DspRepository.updateState { it.copy(limiterEnabled = checked) } }

            StudioSliderRow(
                label = "Techo Limitador",
                value = state.limiterThresholdDb,
                valueRange = -12f..0f,
                readout = formatSignedDb(state.limiterThresholdDb),
                accent = StudioColors.Emerald
            ) { v -> DspRepository.updateState { it.copy(limiterThresholdDb = v) } }
        }

        StudioCard(
            title = "Ecualizador Gráfico 32 Bandas ISO",
            accent = StudioColors.Cyan,
            badge = if (state.eq32Enabled) "ACTIVO" else "APAGADO"
        ) {
            StudioToggleRow(
                label = "Activar EQ de 32 bandas",
                subtitle = "De 20 Hz a 20 kHz con precisión nativa",
                checked = state.eq32Enabled,
                accent = StudioColors.Cyan
            ) { checked -> DspRepository.updateState { it.copy(eq32Enabled = checked) } }

            EQ32_LABELS.forEachIndexed { idx, label ->
                val value = state.eq32Db.getOrElse(idx) { 0f }
                StudioSliderRow(
                    label = "$label Hz",
                    value = value,
                    valueRange = -15f..15f,
                    readout = formatSignedDb(value),
                    accent = if (idx < 8) StudioColors.Amber else if (idx < 16) StudioColors.Emerald else if (idx < 24) StudioColors.Violet else StudioColors.Cyan
                ) { v ->
                    DspRepository.updateState { st ->
                        val next = st.eq32Db.toMutableList()
                        next[idx] = v
                        st.copy(eq32Db = next, eq32Enabled = true)
                    }
                }
            }
        }
    }
}

@Composable
private fun PresetsTab(state: DspState, presets: List<com.vibralab.dsp.audio.NamedDspPreset>) {
    var presetName by remember { mutableStateOf("") }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        StudioCard(title = "Guardar Ajustes Actuales", accent = StudioColors.Amber) {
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
            Spacer(Modifier.height(8.dp))
            Text(
                text = "Se guardan los ${state.countActiveControls()} ajustes activos (woofer, surround, caja, 16 tambores, 12 platillos, 24 voces, compresor y 32 bandas).",
                color = StudioColors.Muted,
                fontSize = 11.sp
            )
        }

        StudioCard(title = "Presets Guardados (${presets.size})", accent = StudioColors.Cyan) {
            if (presets.isEmpty()) {
                Text(
                    text = "Aún no tienes presets guardados.",
                    color = StudioColors.Muted,
                    fontSize = 12.sp
                )
            } else {
                presets.forEach { preset ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 6.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(StudioColors.SurfaceRaised)
                            .border(1.dp, StudioColors.Border, RoundedCornerShape(8.dp))
                            .padding(10.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = preset.name,
                                color = StudioColors.Ink,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "${preset.state.countActiveControls()} ajustes · Woofer ${preset.state.wooferFreqHz.toInt()} Hz",
                                color = StudioColors.Muted,
                                fontSize = 10.sp
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Button(
                                onClick = { DspRepository.replaceState(preset.state.copy(enabled = true)) },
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
    }
}

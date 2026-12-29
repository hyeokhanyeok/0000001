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
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.vibralab.dsp.audio.DspForegroundService
import com.vibralab.dsp.audio.DspRepository
import com.vibralab.dsp.audio.NativeAudioPlayer
import com.vibralab.dsp.audio.PresetCodec
import com.vibralab.dsp.audio.WOOFER_EFFECT_PRESETS
import com.vibralab.dsp.ui.CompEq32TabPanel
import com.vibralab.dsp.ui.DiagnosticsDialog
import com.vibralab.dsp.ui.DrumsAndCymbalsTabPanel
import com.vibralab.dsp.ui.GuideAndPresetsTabPanel
import com.vibralab.dsp.ui.SongTransportBar
import com.vibralab.dsp.ui.SpectrumCanvas
import com.vibralab.dsp.ui.StudioColors
import com.vibralab.dsp.ui.SurroundTabPanel
import com.vibralab.dsp.ui.VibraLabTheme
import com.vibralab.dsp.ui.VocalsTabPanel
import com.vibralab.dsp.ui.WooferTabPanel
import kotlinx.coroutines.delay

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        DspRepository.init(this)
        NativeAudioPlayer.init(this)
        DspForegroundService.start(this)

        setContent {
            VibraLabTheme {
                VibraLabAppScreen()
            }
        }
    }
}

private val TABS = listOf(
    "Graves",
    "Espacio",
    "Batería",
    "Voces 24",
    "Comp / 32 EQ",
    "Guía"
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
    val playerState by NativeAudioPlayer.ui.collectAsState()

    var selectedTab by remember { mutableIntStateOf(0) }
    var showTransferDialog by remember { mutableStateOf(false) }
    var showDiagnosticsDialog by remember { mutableStateOf(false) }
    var transferText by remember { mutableStateOf("") }
    var transferFeedback by remember { mutableStateOf<String?>(null) }
    var notice by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(notice) {
        if (notice != null) {
            delay(2800L)
            notice = null
        }
    }

    val audioPickerLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments()
    ) { uris: List<Uri> ->
        if (uris.isNotEmpty()) {
            NativeAudioPlayer.addTracks(uris, autoPlayFirstNew = true)
            notice = "${uris.size} canción(es) cargada(s) con motor DSP directo"
        }
    }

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
                transferFeedback = "Archivo JSON exportado (formato v2 compatible con la web)."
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
                val imported = PresetCodec.parseImportedJson(json).getOrThrow()
                DspRepository.replaceState(imported.state)
                DspRepository.mergeImportedPresets(imported.presets)
                transferFeedback = "Aplicado: ${imported.name} (${imported.state.countActiveModules()} módulos activos)."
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

    val openUploadPicker = { audioPickerLauncher.launch(arrayOf("audio/*")) }
    val playingAny = playerState.isPlaying || playerState.isTestLoopPlaying

    Surface(
        modifier = Modifier
            .fillMaxSize()
            .background(StudioColors.Bg)
            .safeDrawingPadding(),
        color = StudioColors.Bg
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Exact Web Top Bar (#0B0D11)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(StudioColors.Bg)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.clickable { selectedTab = 0 }
                ) {
                    Text(
                        text = "VibraLab",
                        color = Color(0xFFF5F7FA),
                        fontSize = 18.sp,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(Modifier.width(8.dp))
                    // Compact live native Android DSP status trigger
                    Row(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(Color(0xFF161A23))
                            .border(1.dp, StudioColors.Border, RoundedCornerShape(6.dp))
                            .clickable { showDiagnosticsDialog = true }
                            .padding(horizontal = 7.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .clip(CircleShape)
                                .background(if (status.dspActive) StudioColors.Emerald else StudioColors.Amber)
                        )
                        Text(
                            text = if (status.localSessionId > 0) "DSP #${status.localSessionId}" else "DSP",
                            color = StudioColors.Muted,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 10.sp
                        )
                    }
                }

                Button(
                    onClick = openUploadPicker,
                    colors = ButtonDefaults.buttonColors(containerColor = StudioColors.Amber),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                    modifier = Modifier.height(34.dp),
                    shape = RoundedCornerShape(6.dp)
                ) {
                    Text(
                        text = "Subir canción",
                        color = Color(0xFF0B0D11),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            // Exact Web Mobile 6-Tab Strip (Graves / Espacio / Batería / Voces 24 / Comp / 32 EQ / Guía)
            HorizontalDivider(color = Color.White.copy(alpha = 0.06f))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(StudioColors.Bg)
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                TABS.forEachIndexed { idx, title ->
                    val sel = selectedTab == idx
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (sel) StudioColors.Amber else Color.Transparent)
                            .clickable { selectedTab = idx }
                            .padding(horizontal = 14.dp, vertical = 8.dp)
                    ) {
                        Text(
                            text = title,
                            color = if (sel) Color(0xFF0B0D11) else Color(0xFF9AA3B5),
                            fontSize = 13.sp,
                            fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium
                        )
                    }
                }
            }
            HorizontalDivider(color = Color.White.copy(alpha = 0.08f))

            // Main scrollable workspace (SpectrumDeck + TransportBar + Active Tab Panel)
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 44.dp)
            ) {
                // Transient notice or needed Android permission chips
                if (notice != null || !ignoringBattery || !hasRecordPerm || needsNotifPerm) {
                    item {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(Color(0xFF0E1218))
                                .horizontalScroll(rememberScrollState())
                                .padding(horizontal = 16.dp, vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            if (notice != null) {
                                Text(
                                    text = notice!!,
                                    color = StudioColors.Amber,
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 10.sp
                                )
                            }
                            if (!ignoringBattery) {
                                FilterChip(
                                    selected = false,
                                    onClick = {
                                        runCatching {
                                            context.startActivity(Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS).apply {
                                                data = Uri.parse("package:${context.packageName}")
                                            })
                                        }
                                    },
                                    label = { Text("Sin límite batería", fontSize = 10.sp) },
                                    colors = FilterChipDefaults.filterChipColors(labelColor = StudioColors.Amber)
                                )
                            }
                            if (!hasRecordPerm) {
                                FilterChip(
                                    selected = false,
                                    onClick = { audioPermLauncher.launch(Manifest.permission.RECORD_AUDIO) },
                                    label = { Text("Activar espectro vivo", fontSize = 10.sp) },
                                    colors = FilterChipDefaults.filterChipColors(labelColor = StudioColors.Cyan)
                                )
                            }
                            if (needsNotifPerm) {
                                FilterChip(
                                    selected = false,
                                    onClick = { notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) },
                                    label = { Text("Notificación fija", fontSize = 10.sp) },
                                    colors = FilterChipDefaults.filterChipColors(labelColor = StudioColors.Violet)
                                )
                            }
                        }
                        HorizontalDivider(color = Color.White.copy(alpha = 0.05f))
                    }
                }

                // Dual Spectrum / Oscilloscope / Vocal Protection Deck
                item {
                    SpectrumCanvas(
                        state = state,
                        fftBins = fftBins,
                        visualizerActive = status.visualizerActive,
                        audioPlaying = playingAny,
                        onToggleRouting = { mode ->
                            DspRepository.updateState { it.copy(bass = it.bass.copy(routingMode = mode)) }
                            notice = if (mode == "classic_ducking") {
                                "Modo clásico: observa cómo el grave baja la voz"
                            } else {
                                "Modo paralelo: voz protegida del subwoofer"
                            }
                        }
                    )
                    HorizontalDivider(color = Color.White.copy(alpha = 0.07f))
                }

                // Song Transport Bar & Persistent Library
                item {
                    SongTransportBar(
                        state = state,
                        presets = presets,
                        playerState = playerState,
                        onUploadClick = openUploadPicker,
                        onOpenTransferModal = {
                            transferFeedback = null
                            transferText = PresetCodec.exportBundleJson(state, presets)
                            showTransferDialog = true
                        },
                        onNotice = { notice = it }
                    )
                    HorizontalDivider(color = Color.White.copy(alpha = 0.08f))
                    Spacer(Modifier.height(16.dp))
                }

                // Active Tab Panel
                item {
                    Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                        when (selectedTab) {
                            0 -> WooferTabPanel(state)
                            1 -> SurroundTabPanel(state)
                            2 -> DrumsAndCymbalsTabPanel(state)
                            3 -> VocalsTabPanel(state)
                            4 -> CompEq32TabPanel(state)
                            5 -> GuideAndPresetsTabPanel(
                                state = state,
                                presets = presets,
                                onApplySurfaceAndGoGraves = { freqHz, effectId ->
                                    val preset = WOOFER_EFFECT_PRESETS.firstOrNull { it.id == effectId }
                                        ?: WOOFER_EFFECT_PRESETS.first()
                                    DspRepository.updateState {
                                        it.copy(
                                            bypassed = false,
                                            woofer = it.woofer.copy(
                                                selectedEffectId = preset.id,
                                                active = true,
                                                freqHz = freqHz,
                                                gainDb = preset.gainDb,
                                                harmonics = preset.harmonicRatio,
                                                drive = preset.drive,
                                                pulseHz = preset.pulseRateHz
                                            ),
                                            toneGen = it.toneGen.copy(freqHz = freqHz, enabled = true)
                                        )
                                    }
                                    selectedTab = 0
                                    notice = "Aplicado ${freqHz.toInt()} Hz (${preset.name})"
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    if (showDiagnosticsDialog) {
        DiagnosticsDialog(
            status = status,
            onReattach = {
                DspForegroundService.start(context, DspForegroundService.ACTION_REATTACH_ALL)
                notice = "Motor DSP re-enganchado"
            },
            onToggleHwEq = {
                DspForegroundService.start(context, DspForegroundService.ACTION_TOGGLE_HW_EQ)
                notice = if (status.forceHwEq) "Modo automático restaurado" else "HW Equalizer forzado (modo OEM)"
            },
            onToggleCoexist = {
                DspForegroundService.start(context, DspForegroundService.ACTION_TOGGLE_COEXIST_MODE)
                notice = if (status.coexistMode) "Prioridad normal restaurada" else "Modo compatible activado para otros EQ/estudios"
            },
            onCopyAdb = {
                val cmd = "adb shell pm grant com.vibralab.dsp android.permission.DUMP"
                clipboard.setText(AnnotatedString(cmd))
                notice = "Comando ADB copiado al portapapeles"
            },
            onDismiss = { showDiagnosticsDialog = false }
        )
    }

    if (showTransferDialog) {
        AlertDialog(
            onDismissRequest = { showTransferDialog = false },
            containerColor = StudioColors.Panel,
            titleContentColor = StudioColors.Ink,
            title = { Text("Exportar / Importar JSON v2", fontWeight = FontWeight.Bold) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Text(
                        text = "100% compatible con VibraLab Web y Nativo: exporta o importa todos los 18 woofer, tone, graves, tremor, caja, surround, 16 tambores, 12 platillos, 24 voces, compresor, 32 EQ y presets.",
                        color = StudioColors.Muted,
                        fontSize = 11.sp
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { exportDocLauncher.launch("vibralab-ajustes-v2.json") },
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
                        textStyle = TextStyle(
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
                            transferFeedback = "JSON copiado."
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
                                DspRepository.replaceState(imported.state)
                                DspRepository.mergeImportedPresets(imported.presets)
                                transferFeedback = "Aplicado: ${imported.name} (${imported.state.countActiveModules()} módulos activos)."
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

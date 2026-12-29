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
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.vibralab.dsp.audio.DspForegroundService
import com.vibralab.dsp.audio.DspRepository
import com.vibralab.dsp.audio.PresetCodec
import com.vibralab.dsp.ui.CompEq32TabPanel
import com.vibralab.dsp.ui.DrumsAndCymbalsTabPanel
import com.vibralab.dsp.ui.GuideAndPresetsTabPanel
import com.vibralab.dsp.ui.SpectrumCanvas
import com.vibralab.dsp.ui.StudioColors
import com.vibralab.dsp.ui.SurroundTabPanel
import com.vibralab.dsp.ui.VibraLabTheme
import com.vibralab.dsp.ui.VocalsTabPanel
import com.vibralab.dsp.ui.WooferTabPanel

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
    "Woofer / Graves",
    "Surround / Tremor / Caja",
    "16 Tambores / 12 Platillos",
    "24 Voces",
    "Comp / 32 EQ",
    "Presets / Guía"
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

    Surface(
        modifier = Modifier
            .fillMaxSize()
            .background(StudioColors.Bg)
            .safeDrawingPadding(),
        color = StudioColors.Bg
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Header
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
                            .background(if (!state.bypassed) StudioColors.Emerald else StudioColors.Muted)
                    )
                    Spacer(Modifier.width(8.dp))
                    Column {
                        Text("VibraLab DSP", color = StudioColors.Ink, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                        Text(
                            text = if (!state.bypassed) "Android Nativo · ${state.countActiveModules()} módulos activos" else "Bypass / En pausa",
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
                        checked = !state.bypassed,
                        onCheckedChange = { active -> DspRepository.updateState { it.copy(bypassed = !active) } },
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = Color(0xFF0B0D11),
                            checkedTrackColor = StudioColors.Amber
                        )
                    )
                }
            }

            HorizontalDivider(color = StudioColors.Border)

            // Status & Permissions Bar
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

            // Native Spectrum + 32-band EQ graph
            SpectrumCanvas(
                state = state,
                fftBins = fftBins,
                visualizerActive = status.visualizerActive,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
            )

            // Tabs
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

            // Full Feature Panels
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                when (selectedTab) {
                    0 -> item { WooferTabPanel(state) }
                    1 -> item { SurroundTabPanel(state) }
                    2 -> item { DrumsAndCymbalsTabPanel(state) }
                    3 -> item { VocalsTabPanel(state) }
                    4 -> item { CompEq32TabPanel(state) }
                    5 -> item { GuideAndPresetsTabPanel(state, presets) }
                }
                item { Spacer(Modifier.height(28.dp)) }
            }
        }
    }

    if (showTransferDialog) {
        AlertDialog(
            onDismissRequest = { showTransferDialog = false },
            containerColor = StudioColors.Panel,
            titleContentColor = StudioColors.Ink,
            title = { Text("Exportar / Importar JSON v2", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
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

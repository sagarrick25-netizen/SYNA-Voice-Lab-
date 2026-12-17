package com.syna.voicelab.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.syna.voicelab.core.storage.AppSettings
import com.syna.voicelab.domain.model.LanguageRouting
import com.syna.voicelab.engine.DeviceMemorySnapshot
import com.syna.voicelab.engine.EngineMemoryEstimator
import com.syna.voicelab.engine.EngineStatus
import com.syna.voicelab.ui.components.SectionTitle
import com.syna.voicelab.ui.components.StatusPill
import com.syna.voicelab.ui.components.SynaCard
import com.syna.voicelab.ui.theme.SynaColors

@Composable
fun SettingsScreen(
    settings: AppSettings,
    diagnostics: String,
    engineStatus: EngineStatus,
    memory: DeviceMemorySnapshot,
    onHaptics: (Boolean) -> Unit,
    onAutoSave: (Boolean) -> Unit,
    onReduceMotion: (Boolean) -> Unit,
    onInferenceThreads: (Int) -> Unit,
    onLowMemoryMode: (Boolean) -> Unit,
    onDhvaaniSteps: (Int) -> Unit,
    onUnloadEngine: () -> Unit,
    onLoadDiagnostics: () -> Unit,
    onClearDiagnostics: () -> Unit,
    onClearHistory: () -> Unit,
    onClearCache: () -> Unit,
) {
    var showDiagnostics by remember { mutableStateOf(false) }
    var confirmAction by remember { mutableStateOf<String?>(null) }
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item { SectionTitle("Settings", "Private, offline-first preferences for this device.") }
        item {
            SynaCard {
                Text("Experience", color = SynaColors.Text, fontWeight = FontWeight.SemiBold)
                SettingSwitch("Haptic feedback", "Use device vibration for supported interactions.", settings.hapticsEnabled, onHaptics)
                SettingSwitch("Reduce motion", "Reduce non-essential screen and orb animation.", settings.reduceMotion, onReduceMotion)
                SettingSwitch("Save generation history", "Keep generated WAV files and metadata locally.", settings.autoSaveHistory, onAutoSave)
            }
        }
        item {
            SynaCard {
                Text("Hybrid language routing", color = SynaColors.Text, fontWeight = FontWeight.SemiBold)
                Text(
                    "${LanguageRouting.LABEL_ENGLISH}: English only, reference audio required (no transcript).\n" +
                        "${LanguageRouting.LABEL_DHVAANI}: Hindi and Bengali, 3–10 s reference audio plus exact non-empty transcript.\n" +
                        "${LanguageRouting.LABEL_HINGLISH}: explicit experimental opt-in only, routed to DhVaani, no automatic transliteration.",
                    color = SynaColors.Muted, style = MaterialTheme.typography.bodySmall,
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    "The selected language is a manual override. Unsupported requests are rejected instead of silently switching engines, and PocketTTS and DhVaani are never loaded at the same time.",
                    color = SynaColors.Muted, style = MaterialTheme.typography.labelSmall,
                )
            }
        }
        item {
            SynaCard {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Inference performance", color = SynaColors.Text, fontWeight = FontWeight.SemiBold)
                    StatusPill(if (engineStatus.loaded) "ENGINE LOADED" else "ENGINE UNLOADED", good = engineStatus.loaded)
                }
                Text(
                    "CPU threads: ${settings.inferenceThreads}. Two threads is the default for the 4 GB target phone. " +
                        "Higher values may increase speed, memory use and heat; the engine reloads on the next generation.",
                    color = SynaColors.Muted, style = MaterialTheme.typography.bodySmall,
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    (1..4).forEach { count ->
                        TextButton(onClick = { onInferenceThreads(count) }, modifier = Modifier.weight(1f)) {
                            Text(
                                "$count",
                                color = if (settings.inferenceThreads == count) SynaColors.Cyan else SynaColors.Text,
                                fontWeight = if (settings.inferenceThreads == count) FontWeight.Bold else FontWeight.Normal,
                            )
                        }
                    }
                }
                SettingSwitch(
                    "Low-memory DhVaani mode",
                    "Default ON: avoids MNN weight rearrangement and loads/frees the 119 MB fm_decoder per synthesis to reduce peak RAM at some speed cost. Uses an engine-specific estimate, not a generic model-size estimate.",
                    settings.lowMemoryMode,
                    onLowMemoryMode,
                )
                Text("DhVaani inference steps · ${settings.dhvaaniSteps} (default 8; 4 rough, 8 balanced, 16 higher quality)", color = SynaColors.Muted, style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(top = 12.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf(4, 6, 8, 12, 16).forEach { steps ->
                        TextButton(onClick = { onDhvaaniSteps(steps) }, modifier = Modifier.weight(1f)) {
                            Text(
                                "$steps",
                                color = if (settings.dhvaaniSteps == steps) SynaColors.Cyan else SynaColors.Text,
                                fontWeight = if (settings.dhvaaniSteps == steps) FontWeight.Bold else FontWeight.Normal,
                            )
                        }
                    }
                }
                Text(engineStatus.description, color = if (engineStatus.loaded) SynaColors.Success else SynaColors.Muted, style = MaterialTheme.typography.labelSmall)
                Text(
                    "Planning estimates (published upstream Linux x86 CPU reference for a 4 s utterance, not Android measurements): " +
                        "DhVaani ~${EngineMemoryEstimator.DHVAANI_LOW_MEMORY_PEAK_MB} MB peak with low-memory mode, " +
                        "~${EngineMemoryEstimator.DHVAANI_DEFAULT_PEAK_MB} MB default. " +
                        "Device RAM: ${memory.totalRamMb} MB total, ${memory.availableRamMb} MB available, app heap limit ${memory.appHeapLimitMb} MB.",
                    color = SynaColors.Warning, style = MaterialTheme.typography.labelSmall,
                )
                if (memory.lowMemory) {
                    Text("Android reports memory pressure right now. Unload the engine and close other apps.", color = SynaColors.Warning, style = MaterialTheme.typography.labelSmall)
                }
                Spacer(Modifier.height(8.dp))
                OutlinedButton(onClick = onUnloadEngine, enabled = engineStatus.loaded, modifier = Modifier.fillMaxWidth()) {
                    Text("Unload loaded engine", color = SynaColors.Text)
                }
                Text(
                    "Unloading frees native model memory; installed models and voice profiles remain on this device. The engine also unloads on Android memory-pressure callbacks, view-model release and OOM recovery.",
                    color = SynaColors.Muted, style = MaterialTheme.typography.labelSmall,
                )
            }
        }
        item {
            SynaCard {
                Text("Data safety", color = SynaColors.Text, fontWeight = FontWeight.SemiBold)
                Text(
                    "Voice samples, profiles, imported models and generated audio are stored in app-private storage. No cloud inference, background upload, model download, or automatic transliteration is implemented. The app has no INTERNET permission and does not request a large heap.",
                    color = SynaColors.Muted, style = MaterialTheme.typography.bodySmall,
                )
                Spacer(Modifier.height(10.dp))
                OutlinedButton(onClick = { confirmAction = "history" }, modifier = Modifier.fillMaxWidth()) { Text("Clear generation history", color = SynaColors.Text) }
                OutlinedButton(onClick = { confirmAction = "cache" }, modifier = Modifier.fillMaxWidth()) { Text("Clear temporary cache", color = SynaColors.Text) }
            }
        }
        item {
            SynaCard {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    Column(Modifier.weight(1f)) {
                        Text("Diagnostics", color = SynaColors.Text, fontWeight = FontWeight.SemiBold)
                        Text("Local app errors and technical traces. Private scripts and audio are not logged.", color = SynaColors.Muted, style = MaterialTheme.typography.bodySmall)
                    }
                    TextButton(onClick = { onLoadDiagnostics(); showDiagnostics = true }) { Text("View", color = SynaColors.Cyan) }
                }
            }
        }
        item {
            SynaCard {
                Text("About SYNA Voice Lab", color = SynaColors.Text, fontWeight = FontWeight.SemiBold)
                Text("Version 0.1.0 · Kotlin · Jetpack Compose · sherpa-onnx · MNN 3.6.1 · local-first", color = SynaColors.Muted, style = MaterialTheme.typography.bodySmall)
                Text(
                    "Voice cloning must only be used with your own voice or a voice for which you have explicit, lawful permission. Generated audio should not be represented as a genuine recording of another person.",
                    color = SynaColors.Muted, style = MaterialTheme.typography.bodySmall,
                )
                Text(
                    "Upstream DhVaani-0.5 weights are CC-BY-NC-4.0 non-commercial and experimental. Do not bundle DhVaani weights in a commercial release. See THIRD_PARTY_NOTICES.md and MODEL_LICENSES.md.",
                    color = SynaColors.Warning, style = MaterialTheme.typography.labelSmall,
                )
            }
        }
    }

    if (showDiagnostics) {
        AlertDialog(
            onDismissRequest = { showDiagnostics = false },
            title = { Text("Diagnostics log") },
            text = {
                Column(Modifier.heightIn(max = 420.dp).verticalScroll(androidx.compose.foundation.rememberScrollState())) {
                    Text(diagnostics.takeLast(8_000), color = SynaColors.Text, style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = { TextButton(onClick = { onClearDiagnostics() }) { Text("Clear log", color = SynaColors.Danger) } },
            dismissButton = { TextButton(onClick = { showDiagnostics = false }) { Text("Close") } },
        )
    }
    confirmAction?.let { action ->
        AlertDialog(
            onDismissRequest = { confirmAction = null },
            title = { Text(if (action == "history") "Clear generation history?" else "Clear temporary cache?") },
            text = {
                Text(
                    if (action == "history") "Generated WAV files and history records will be deleted. Voice samples and installed models will remain."
                    else "Only temporary processing cache will be deleted. Voice profiles, models and exports are unaffected.",
                )
            },
            confirmButton = {
                TextButton(onClick = { if (action == "history") onClearHistory() else onClearCache(); confirmAction = null }) {
                    Text("Confirm", color = SynaColors.Danger)
                }
            },
            dismissButton = { TextButton(onClick = { confirmAction = null }) { Text("Cancel") } },
        )
    }
}

@Composable
private fun SettingSwitch(title: String, description: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(top = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, color = SynaColors.Text, fontWeight = FontWeight.Medium)
            Text(description, color = SynaColors.Muted, style = MaterialTheme.typography.bodySmall)
        }
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

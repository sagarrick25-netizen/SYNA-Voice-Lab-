package com.syna.voicelab.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Pause
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.syna.voicelab.core.model.ModelPackageContract
import com.syna.voicelab.data.db.GenerationEntity
import com.syna.voicelab.domain.model.GeneratedSpeech
import com.syna.voicelab.domain.model.InstalledModel
import com.syna.voicelab.domain.model.TtsEngineType
import com.syna.voicelab.domain.model.VoiceProfile
import com.syna.voicelab.ui.components.PrimaryAction
import com.syna.voicelab.ui.components.RealWaveform
import com.syna.voicelab.ui.components.SectionTitle
import com.syna.voicelab.ui.components.SecondaryAction
import com.syna.voicelab.ui.components.StatusPill
import com.syna.voicelab.ui.components.SynaCard
import com.syna.voicelab.ui.components.VoiceOrb
import com.syna.voicelab.ui.theme.SynaColors
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun VoiceLabScreen(
    models: List<InstalledModel>, profiles: List<VoiceProfile>, history: List<GenerationEntity>, generated: GeneratedSpeech?,
    busy: Boolean, selectedVoiceId: String?, selectedLanguage: String, speed: Float,
    onVoiceSelected: (String?) -> Unit, onLanguageSelected: (String) -> Unit,
    onGenerate: (String, String) -> Unit, onPlay: () -> Unit, onPause: () -> Unit, onStop: () -> Unit,
    onSpeedChange: (Float) -> Unit, onExport: (android.net.Uri) -> Unit,
    onGoToStudio: () -> Unit, onGoToModels: () -> Unit,
) {
    var script by remember { mutableStateOf("") }
    var referenceTranscript by remember { mutableStateOf("") }
    var voiceMenu by remember { mutableStateOf(false) }
    var languageMenu by remember { mutableStateOf(false) }
    val activeModel = models.firstOrNull { it.isActive }
    val activeVoice = profiles.firstOrNull { it.id == selectedVoiceId } ?: profiles.firstOrNull()
    val modelReady = activeModel?.let { model ->
        runCatching {
            ModelPackageContract.requiredPaths(model.manifest).all { relative ->
                File(model.directoryPath, relative).let { it.isFile && it.length() > 0 }
            }
        }.getOrDefault(false)
    } == true
    val referenceReady = activeVoice?.let { File(it.samplePath).isFile } == true
    val pocketReferenceTooLong = activeModel?.manifest?.engine == TtsEngineType.POCKET &&
        (activeVoice?.durationMs ?: 0L) > 10_000L
    val referenceUsable = referenceReady && !pocketReferenceTooLong
    val referenceStatus = when {
        !referenceReady -> "Reference audio: MISSING"
        pocketReferenceTooLong -> "Reference audio: TOO LONG (${(activeVoice?.durationMs ?: 0L) / 1000}s)"
        else -> "Reference audio: READY"
    }
    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("audio/wav")) { uri -> if (uri != null) onExport(uri) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(start = 18.dp, end = 18.dp, top = 16.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Your voice. Your device.", color = SynaColors.Text, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text("Reference-conditioned speech generation", color = SynaColors.Muted, style = MaterialTheme.typography.bodySmall)
                }
                StatusPill(if (modelReady) "MODEL READY" else "SETUP REQUIRED", good = modelReady)
            }
        }
        item {
            SynaCard {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("ACTIVE VOICE", color = SynaColors.Muted, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.1.sp)
                        Text(activeVoice?.displayName ?: "No voice profile", color = SynaColors.Text, fontWeight = FontWeight.SemiBold)
                        Text(activeVoice?.let { "${it.languageCode.uppercase()} · ${it.durationMs / 1000}s reference" } ?: "Import a reference sample to begin", color = SynaColors.Muted, style = MaterialTheme.typography.bodySmall)
                        Text(
                            referenceStatus,
                            color = if (referenceUsable) SynaColors.Success else SynaColors.Warning,
                            style = MaterialTheme.typography.labelSmall,
                        )
                        if (referenceReady) {
                            Text(
                                if (pocketReferenceTooLong) {
                                    "PocketTTS accepts at most 10 seconds of reference audio. This clip will be rejected; import a shorter English sample."
                                } else {
                                    "Use clear English reference audio. PocketTTS accepts clips of 10 seconds or less."
                                },
                                color = if (pocketReferenceTooLong) SynaColors.Warning else SynaColors.Muted,
                                style = MaterialTheme.typography.labelSmall,
                            )
                        }
                    }
                    TextButton(onClick = onGoToStudio) { Text("Manage", color = SynaColors.Cyan) }
                }
                Spacer(Modifier.height(12.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("ACTIVE MODEL", color = SynaColors.Muted, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.1.sp)
                        Text(activeModel?.manifest?.displayName ?: "No model installed", color = SynaColors.Text, fontWeight = FontWeight.SemiBold)
                        Text(activeModel?.manifest?.engine?.name?.lowercase()?.replaceFirstChar(Char::uppercase) ?: "Import a compatible model package", color = SynaColors.Muted, style = MaterialTheme.typography.bodySmall)
                        Text(
                            if (modelReady) "Model files: VALIDATED" else "Model files: NOT READY",
                            color = if (modelReady) SynaColors.Success else SynaColors.Warning,
                            style = MaterialTheme.typography.labelSmall,
                        )
                        activeModel?.manifest?.notes?.let { Text(it, color = SynaColors.Muted, style = MaterialTheme.typography.labelSmall) }
                    }
                    TextButton(onClick = onGoToModels) { Text("Models", color = SynaColors.Cyan) }
                }
            }
        }
        item {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                VoiceOrb(active = busy)
                Spacer(Modifier.height(2.dp))
                StatusPill(
                    when {
                        busy -> "GENERATING ON DEVICE"
                        !modelReady -> "WAITING FOR SETUP"
                        pocketReferenceTooLong -> "REFERENCE TOO LONG"
                        referenceUsable -> "READY FOR LOCAL INFERENCE"
                        else -> "WAITING FOR SETUP"
                    },
                    good = !busy && modelReady && referenceUsable,
                )
                Text("No audio leaves this device during inference.", color = SynaColors.Muted, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(top = 8.dp))
            }
        }
        item {
            SynaCard {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    SectionTitle("Enter your script", "The original text is kept separately from pronunciation-normalized text.")
                    Text("${script.length}/5,000", color = SynaColors.Muted, fontSize = 11.sp)
                }
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = script,
                    onValueChange = { if (it.length <= 5_000) script = it },
                    modifier = Modifier.fillMaxWidth().imePadding(),
                    minLines = 4,
                    maxLines = 7,
                    placeholder = { Text("Write the words you want to speak…", color = SynaColors.Muted) },
                    shape = RoundedCornerShape(16.dp),
                    colors = TextFieldDefaults.colors(
                        focusedContainerColor = Color(0xFF0B1420), unfocusedContainerColor = Color(0xFF0B1420),
                        focusedTextColor = SynaColors.Text, unfocusedTextColor = SynaColors.Text,
                        focusedIndicatorColor = SynaColors.Cyan, unfocusedIndicatorColor = SynaColors.Border,
                        cursorColor = SynaColors.Cyan,
                    ),
                )
                Spacer(Modifier.height(12.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    androidx.compose.foundation.layout.Box(Modifier.clip(RoundedCornerShape(12.dp)).background(SynaColors.SurfaceElevated).clickable { languageMenu = true }) {
                        Text("${selectedLanguage.uppercase()}  ▾", color = SynaColors.CyanSoft, modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp), fontWeight = FontWeight.SemiBold)
                    }
                    DropdownMenu(expanded = languageMenu, onDismissRequest = { languageMenu = false }) {
                        (activeModel?.manifest?.supportedLanguages ?: listOf("en")).forEach { language ->
                            DropdownMenuItem(text = { Text(language.uppercase()) }, onClick = { onLanguageSelected(language); languageMenu = false })
                        }
                    }
                    Spacer(Modifier.weight(1f))
                    androidx.compose.foundation.layout.Box(Modifier.clip(RoundedCornerShape(12.dp)).background(SynaColors.SurfaceElevated).clickable { voiceMenu = true }) {
                        Text("${activeVoice?.displayName?.take(14) ?: "Choose voice"}  ▾", color = SynaColors.Text, modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp), fontSize = 12.sp)
                    }
                    DropdownMenu(expanded = voiceMenu, onDismissRequest = { voiceMenu = false }) {
                        profiles.forEach { profile ->
                            DropdownMenuItem(text = { Text(profile.displayName) }, onClick = { onVoiceSelected(profile.id); voiceMenu = false })
                        }
                    }
                }
                if (activeModel?.manifest?.requiresReferenceTranscript == true) {
                    Spacer(Modifier.height(12.dp))
                    Text("REFERENCE TRANSCRIPT REQUIRED", color = SynaColors.Warning, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp)
                    OutlinedTextField(
                        value = referenceTranscript,
                        onValueChange = { referenceTranscript = it },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("Exact words spoken in the sample") },
                        minLines = 2,
                        colors = TextFieldDefaults.colors(focusedTextColor = SynaColors.Text, unfocusedTextColor = SynaColors.Text),
                    )
                }
                Spacer(Modifier.height(14.dp))
                PrimaryAction(
                    text = if (busy) "Generating…" else "Generate voice",
                    onClick = { onGenerate(script, referenceTranscript) },
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !busy && modelReady && referenceUsable && script.isNotBlank(),
                )
                if (busy) {
                    Spacer(Modifier.height(10.dp))
                    LinearProgressIndicator(Modifier.fillMaxWidth(), color = SynaColors.Cyan, trackColor = SynaColors.SurfaceElevated)
                    Text("Generating locally in the background. Cancelling the screen or leaving the app stops the request.", color = SynaColors.Muted, style = MaterialTheme.typography.labelSmall)
                }
                if (!modelReady || !referenceReady) {
                    Text("Setup required: install and activate the English PocketTTS package, then import a consented reference voice.", color = SynaColors.Warning, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 10.dp))
                } else if (pocketReferenceTooLong) {
                    Text("This reference clip is longer than 10 seconds. Import a shorter English sample in Voice Studio; the app rejects the clip instead of silently trimming it.", color = SynaColors.Warning, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 10.dp))
                } else if (generated == null) {
                    Text("First run: generate one short sentence, listen to the output, then try a longer script on this 4 GB device.", color = SynaColors.Muted, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 10.dp))
                }
            }
        }
        if (generated != null) {
            item {
                SynaCard {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        SectionTitle("Generated output", "${generated.durationMs / 1000.0}s · ${generated.sampleRateHz} Hz · PCM")
                        StatusPill("LOCAL AUDIO", good = true)
                    }
                    Spacer(Modifier.height(12.dp))
                    RealWaveform(generated.samples)
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        SecondaryAction("Play", onPlay, modifier = Modifier.weight(1f))
                        SecondaryAction("Pause", onPause, modifier = Modifier.weight(1f))
                        SecondaryAction("Stop", onStop, modifier = Modifier.weight(1f))
                    }
                    Spacer(Modifier.height(8.dp))
                    Text("Playback speed · ${"%.1f".format(Locale.US, speed)}×", color = SynaColors.Muted, style = MaterialTheme.typography.labelMedium)
                    Slider(value = speed, onValueChange = onSpeedChange, valueRange = 0.7f..1.4f)
                    SecondaryAction("Export WAV", { exportLauncher.launch("syna-voice-${System.currentTimeMillis()}.wav") }, modifier = Modifier.fillMaxWidth())
                }
            }
        }
        item { SectionTitle("Recent generations", "Stored locally · latest 100 items") }
        if (history.isEmpty()) {
            item { Text("Your generated audio will appear here after the first successful inference.", color = SynaColors.Muted, style = MaterialTheme.typography.bodySmall) }
        } else {
            items(history.take(8), key = { it.id }) { item ->
                SynaCard {
                    Text(item.text.take(110), color = SynaColors.Text, fontWeight = FontWeight.Medium)
                    Spacer(Modifier.height(5.dp))
                    Text("${item.languageCode.uppercase()} · ${item.durationMs / 1000}s · ${SimpleDateFormat("dd MMM, HH:mm", Locale.getDefault()).format(Date(item.createdAtEpochMs))}", color = SynaColors.Muted, style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
}

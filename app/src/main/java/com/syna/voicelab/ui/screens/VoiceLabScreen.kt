package com.syna.voicelab.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextFieldDefaults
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
import com.syna.voicelab.core.model.DhvaaniModelSpec
import com.syna.voicelab.core.model.ModelPackageContract
import com.syna.voicelab.data.db.GenerationEntity
import com.syna.voicelab.domain.model.AppLanguageRoute
import com.syna.voicelab.domain.model.GeneratedSpeech
import com.syna.voicelab.domain.model.InstalledModel
import com.syna.voicelab.domain.model.LanguageRouting
import com.syna.voicelab.domain.model.TtsEngineType
import com.syna.voicelab.domain.model.VoiceProfile
import com.syna.voicelab.engine.DeviceMemorySnapshot
import com.syna.voicelab.engine.EngineMemoryEstimator
import com.syna.voicelab.engine.EngineStatus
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
    busy: Boolean, progress: String?, selectedVoiceId: String?, selectedLanguage: String, hinglishOptIn: Boolean, speed: Float,
    engineStatus: EngineStatus, memory: DeviceMemorySnapshot,
    onVoiceSelected: (String?) -> Unit, onLanguageSelected: (String) -> Unit, onHinglishOptIn: (Boolean) -> Unit,
    onGenerate: (String, String) -> Unit, onCancel: () -> Unit, onPlay: () -> Unit, onPause: () -> Unit, onStop: () -> Unit,
    onSpeedChange: (Float) -> Unit, onExport: (android.net.Uri) -> Unit,
    onGoToStudio: () -> Unit, onGoToModels: () -> Unit,
) {
    var script by remember { mutableStateOf("") }
    var voiceMenu by remember { mutableStateOf(false) }
    var languageMenu by remember { mutableStateOf(false) }
    val route = LanguageRouting.routeFor(selectedLanguage) ?: AppLanguageRoute.ENGLISH
    val engineLabel = LanguageRouting.engineLabel(route)
    val activeModel = LanguageRouting.resolveModel(models, route.code)
    val compatibleProfiles = LanguageRouting.profilesFor(profiles, route.code)
    val activeVoice = compatibleProfiles.firstOrNull { it.id == selectedVoiceId } ?: compatibleProfiles.firstOrNull()
    var referenceTranscript by remember(activeVoice?.id) { mutableStateOf(activeVoice?.transcript.orEmpty()) }
    val hinglishOptInRequired = route == AppLanguageRoute.HINGLISH && !hinglishOptIn
    val modelFilesReady = activeModel?.let { model ->
        runCatching {
            ModelPackageContract.validateMetadata(model.manifest)
            LanguageRouting.validateEngineRequest(model.manifest, route.code, experimentalHinglish = true) == null &&
                ModelPackageContract.requiredPaths(model.manifest).all { relative ->
                    File(model.directoryPath, relative).let { it.isFile && it.length() > 0 }
                } &&
                (model.manifest.engine != TtsEngineType.DHVAANI ||
                    (model.manifest.modelVersion == DhvaaniModelSpec.PINNED_MODEL_VERSION &&
                        ModelPackageContract.totalBytes(model.manifest, File(model.directoryPath)) ==
                            DhvaaniModelSpec.REQUIRED_TOTAL_BYTES))
        }.getOrDefault(false)
    } == true
    // Hinglish is never presented as model-ready before the explicit experimental opt-in.
    val modelReady = modelFilesReady && !hinglishOptInRequired
    val durationRange = LanguageRouting.referenceDurationRangeMs(route.code)
    val referenceFileReady = activeVoice?.let {
        File(it.samplePath).isFile && it.sampleRateHz == 24_000 && it.samplePath.endsWith(".wav")
    } == true
    val referenceDuration = activeVoice?.durationMs ?: 0L
    val referenceDurationOk = referenceFileReady && referenceDuration in durationRange
    val requiresTranscript = activeModel?.manifest?.requiresReferenceTranscript == true ||
        route.engine == TtsEngineType.DHVAANI || LanguageRouting.requiresReferenceTranscript(route.code)
    val transcriptReady = !requiresTranscript || referenceTranscript.isNotBlank()
    val referenceUsable = referenceFileReady && referenceDurationOk && transcriptReady
    val referenceStatus = when {
        activeVoice == null -> "Reference audio: NO PROFILE FOR ${route.shortLabel.uppercase()}"
        !referenceFileReady -> "Reference audio: MISSING OR UNSUPPORTED (24 kHz mono PCM16 WAV required)"
        referenceDuration < durationRange.first -> "Reference audio: TOO SHORT (${"%.1f".format(Locale.US, referenceDuration / 1000.0)}s; 3–10s required)"
        referenceDuration > durationRange.last -> "Reference audio: TOO LONG (${"%.1f".format(Locale.US, referenceDuration / 1000.0)}s; 3–10s required)"
        !transcriptReady -> "Reference transcript: REQUIRED (exact non-empty words spoken)"
        else -> "Reference audio: READY"
    }
    val memoryNotice = when {
        memory.lowMemory -> "Android reports memory pressure. Unload or close other apps before generating."
        activeModel?.manifest?.engine == TtsEngineType.DHVAANI -> {
            val estimate = EngineMemoryEstimator.estimatedPeakMb(activeModel.manifest, 0L, lowMemory = true)
            "DhVaani planning estimate: ~$estimate MB peak in low-memory mode on 4 GB phones (published upstream Linux x86 reference, not an Android measurement)."
        }
        memory.availableRamMb < 512 -> "Only ${memory.availableRamMb} MB RAM is currently free. Close other apps before loading a model."
        else -> null
    }
    val canGenerate = !busy && modelReady && referenceUsable && script.isNotBlank() &&
        (route != AppLanguageRoute.HINGLISH || hinglishOptIn)
    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("audio/wav")) { uri -> if (uri != null) onExport(uri) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 18.dp, end = 18.dp, top = 16.dp, bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Your voice. Your device.", color = SynaColors.Text, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                    Text("Reference-conditioned speech generation · manual language routing", color = SynaColors.Muted, style = MaterialTheme.typography.bodySmall)
                }
                StatusPill(
                    when {
                        modelReady -> "MODEL READY"
                        hinglishOptInRequired && modelFilesReady -> "HINGLISH OPT-IN REQUIRED"
                        else -> "SETUP REQUIRED"
                    },
                    good = modelReady,
                )
            }
        }
        item {
            SynaCard {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("ACTIVE ENGINE", color = SynaColors.Muted, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.1.sp)
                        Text(engineLabel, color = SynaColors.Cyan, fontWeight = FontWeight.SemiBold)
                        Text(LanguageRouting.engineLabelForCode(route.code), color = SynaColors.Muted, style = MaterialTheme.typography.bodySmall)
                        Text(engineStatus.description, color = if (engineStatus.loaded) SynaColors.Success else SynaColors.Muted, style = MaterialTheme.typography.labelSmall)
                    }
                    StatusPill(if (engineStatus.loaded) "ENGINE LOADED" else "ENGINE UNLOADED", good = engineStatus.loaded)
                }
                Spacer(Modifier.height(12.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("ACTIVE MODEL FOR ${route.shortLabel.uppercase()}", color = SynaColors.Muted, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.1.sp)
                        Text(activeModel?.manifest?.displayName ?: "No compatible model installed", color = SynaColors.Text, fontWeight = FontWeight.SemiBold)
                        Text(
                            activeModel?.manifest?.modelVersion ?: "Import a compatible model package",
                            color = SynaColors.Muted, style = MaterialTheme.typography.bodySmall,
                        )
                        Text(
                            if (modelFilesReady) "Model files: PRESENT (validated at import; SHA-256 rechecked at load)" else "Model files: NOT READY",
                            color = if (modelFilesReady) SynaColors.Success else SynaColors.Warning,
                            style = MaterialTheme.typography.labelSmall,
                        )
                        activeModel?.manifest?.notes?.let { Text(it, color = SynaColors.Muted, style = MaterialTheme.typography.labelSmall) }
                    }
                    TextButton(onClick = onGoToModels) { Text("Models", color = SynaColors.Cyan) }
                }
            }
        }
        item {
            SynaCard {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("ACTIVE VOICE FOR ${route.shortLabel.uppercase()}", color = SynaColors.Muted, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.1.sp)
                        Text(activeVoice?.displayName ?: "No matching voice profile", color = SynaColors.Text, fontWeight = FontWeight.SemiBold)
                        Text(
                            activeVoice?.let {
                                "${it.languageCode.uppercase()} · ${LanguageRouting.engineLabelForCode(it.languageCode)} · ${"%.1f".format(Locale.US, it.durationMs / 1000.0)}s reference"
                            } ?: "Profiles are language- and engine-specific; create one in Voice Studio",
                            color = SynaColors.Muted, style = MaterialTheme.typography.bodySmall,
                        )
                        Text(
                            referenceStatus,
                            color = if (referenceUsable) SynaColors.Success else SynaColors.Warning,
                            style = MaterialTheme.typography.labelSmall,
                        )
                    }
                    TextButton(onClick = onGoToStudio) { Text("Manage", color = SynaColors.Cyan) }
                }
                Spacer(Modifier.height(10.dp))
                Text(
                    when (route) {
                        AppLanguageRoute.ENGLISH -> "PocketTTS English accepts a clean single-speaker reference clip up to 10 seconds; no reference transcript is required."
                        AppLanguageRoute.HINDI, AppLanguageRoute.BENGALI ->
                            "DhVaani requires clean single-speaker reference audio of 3–10 seconds and the exact non-empty transcript. Reference conditioning is not training and is not a speaker-identity guarantee."
                        AppLanguageRoute.HINGLISH ->
                            "Hinglish is explicit and experimental, using DhVaani with 3–10 seconds of clean single-speaker audio plus an exact transcript. No automatic transliteration is performed; quality is not natively supported."
                    },
                    color = SynaColors.Muted, style = MaterialTheme.typography.labelSmall,
                )
            }
        }
        item {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                VoiceOrb(active = busy)
                Spacer(Modifier.height(2.dp))
                StatusPill(
                    when {
                        busy -> "GENERATING ON DEVICE"
                        hinglishOptInRequired && modelFilesReady -> "HINGLISH OPT-IN REQUIRED"
                        !modelReady -> "WAITING FOR MODEL"
                        activeVoice == null -> "WAITING FOR VOICE PROFILE"
                        !referenceDurationOk -> "CHECK 3–10s REFERENCE"
                        !transcriptReady -> "TRANSCRIPT REQUIRED"
                        referenceUsable -> "READY FOR LOCAL INFERENCE"
                        else -> "WAITING FOR SETUP"
                    },
                    good = !busy && modelReady && referenceUsable,
                )
                progress?.let { Text(it, color = SynaColors.CyanSoft, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(top = 6.dp)) }
                Text("No audio leaves this device during inference.", color = SynaColors.Muted, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(top = 8.dp))
                memoryNotice?.let { Text(it, color = SynaColors.Warning, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(top = 6.dp)) }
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
                    Box(Modifier.clip(RoundedCornerShape(12.dp)).background(SynaColors.SurfaceElevated).clickable { languageMenu = true }) {
                        Text("${route.shortLabel}  ▾", color = SynaColors.CyanSoft, modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp), fontWeight = FontWeight.SemiBold)
                    }
                    DropdownMenu(expanded = languageMenu, onDismissRequest = { languageMenu = false }) {
                        LanguageRouting.routes.forEach { option ->
                            DropdownMenuItem(
                                text = {
                                    Column {
                                        Text(option.shortLabel)
                                        Text(LanguageRouting.engineLabel(option), color = SynaColors.Muted, style = MaterialTheme.typography.labelSmall)
                                    }
                                },
                                onClick = { onLanguageSelected(option.code); languageMenu = false },
                            )
                        }
                    }
                    Spacer(Modifier.weight(1f))
                    Box(Modifier.clip(RoundedCornerShape(12.dp)).background(SynaColors.SurfaceElevated).clickable { voiceMenu = true }) {
                        Text("${activeVoice?.displayName?.take(14) ?: "Choose voice"}  ▾", color = SynaColors.Text, modifier = Modifier.padding(horizontal = 12.dp, vertical = 12.dp), fontSize = 12.sp)
                    }
                    DropdownMenu(expanded = voiceMenu, onDismissRequest = { voiceMenu = false }) {
                        if (compatibleProfiles.isEmpty()) {
                            DropdownMenuItem(text = { Text("No matching profiles") }, onClick = { voiceMenu = false })
                        } else {
                            compatibleProfiles.forEach { profile ->
                                DropdownMenuItem(
                                    text = { Text("${profile.displayName} · ${profile.durationMs / 1000}s") },
                                    onClick = { onVoiceSelected(profile.id); voiceMenu = false },
                                )
                            }
                        }
                    }
                }
                if (route == AppLanguageRoute.HINGLISH) {
                    Spacer(Modifier.height(12.dp))
                    Text(
                        "EXPERIMENTAL HINGLISH — not natively trained or silently routed. No automatic transliteration is applied. Output quality is not guaranteed.",
                        color = SynaColors.Warning, style = MaterialTheme.typography.labelSmall,
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = hinglishOptIn, onCheckedChange = onHinglishOptIn)
                        Text("I explicitly opt in to experimental Hinglish generation using DhVaani.", color = SynaColors.Text, style = MaterialTheme.typography.bodySmall)
                    }
                }
                if (requiresTranscript) {
                    Spacer(Modifier.height(12.dp))
                    Text("REFERENCE TRANSCRIPT REQUIRED (EXACT WORDS SPOKEN)", color = SynaColors.Warning, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.8.sp)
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
                    enabled = canGenerate,
                )
                if (busy) {
                    Spacer(Modifier.height(10.dp))
                    LinearProgressIndicator(Modifier.fillMaxWidth(), color = SynaColors.Cyan, trackColor = SynaColors.SurfaceElevated)
                    SecondaryAction("Cancel operation", onCancel, Modifier.fillMaxWidth())
                    Text("Generation runs locally. Cancel stops the native engine through its progress callback; the model is not invalidated.", color = SynaColors.Muted, style = MaterialTheme.typography.labelSmall)
                }
                when {
                    hinglishOptInRequired && modelFilesReady -> Text(
                        "Enable the explicit experimental Hinglish opt-in above before generating. Hinglish is not natively supported by any bundled engine.",
                        color = SynaColors.Warning, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 10.dp),
                    )
                    !modelReady -> Text(
                        LanguageRouting.missingModelMessage(route.code),
                        color = SynaColors.Warning, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 10.dp),
                    )
                    activeVoice == null -> Text(
                        "Setup required: import a consented ${route.shortLabel} reference sample of 3–10 seconds in Voice Studio" +
                            if (requiresTranscript) ", with its exact non-empty transcript." else ".",
                        color = SynaColors.Warning, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 10.dp),
                    )
                    !referenceDurationOk -> Text(
                        "This reference clip is outside the accepted 3–10 second range. Import a shorter sample in Voice Studio; the app rejects it instead of silently trimming.",
                        color = SynaColors.Warning, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 10.dp),
                    )
                    !transcriptReady -> Text(
                        "Enter the exact words spoken in the reference audio. Blank or placeholder transcripts are rejected for DhVaani/Hinglish.",
                        color = SynaColors.Warning, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 10.dp),
                    )
                    generated == null -> Text(
                        "First run: generate one short sentence, listen to the output, then try a longer script on this 4 GB device. Use two CPU threads and low-memory mode.",
                        color = SynaColors.Muted, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 10.dp),
                    )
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
                    Text("${item.languageCode.uppercase()} · ${LanguageRouting.engineLabelForCode(item.languageCode)} · ${item.durationMs / 1000}s · ${SimpleDateFormat("dd MMM, HH:mm", Locale.getDefault()).format(Date(item.createdAtEpochMs))}", color = SynaColors.Muted, style = MaterialTheme.typography.labelSmall)
                }
            }
        }
    }
}

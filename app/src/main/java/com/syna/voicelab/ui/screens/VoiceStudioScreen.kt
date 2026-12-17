package com.syna.voicelab.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.syna.voicelab.domain.model.AppLanguageRoute
import com.syna.voicelab.domain.model.LanguageRouting
import com.syna.voicelab.domain.model.VoiceProfile
import com.syna.voicelab.engine.DeviceMemorySnapshot
import com.syna.voicelab.engine.EngineStatus
import com.syna.voicelab.ui.components.PrimaryAction
import com.syna.voicelab.ui.components.SectionTitle
import com.syna.voicelab.ui.components.StatusPill
import com.syna.voicelab.ui.components.SynaCard
import com.syna.voicelab.ui.theme.SynaColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun VoiceStudioScreen(
    profiles: List<VoiceProfile>,
    selectedLanguage: String,
    activeVoiceId: String?,
    recording: Boolean,
    recordedUri: android.net.Uri?,
    engineStatus: EngineStatus,
    memory: DeviceMemorySnapshot,
    onLanguageSelected: (String) -> Unit,
    onImport: (android.net.Uri, String, String, Boolean) -> Unit,
    onSetActive: (String?) -> Unit,
    onRename: (VoiceProfile, String) -> Unit,
    onDelete: (VoiceProfile) -> Unit,
    onStartRecording: () -> Unit,
    onStopRecording: () -> Unit,
    onConsumeRecordedUri: () -> Unit,
) {
    var pendingUri by remember { mutableStateOf<android.net.Uri?>(null) }
    var showCreateDialog by remember { mutableStateOf(false) }
    var displayName by remember { mutableStateOf("") }
    var transcript by remember { mutableStateOf("") }
    var consent by remember { mutableStateOf(false) }
    var languageMenu by remember { mutableStateOf(false) }
    var deleteTarget by remember { mutableStateOf<VoiceProfile?>(null) }
    var renameTarget by remember { mutableStateOf<VoiceProfile?>(null) }
    var renameValue by remember { mutableStateOf("") }
    val context = LocalContext.current
    val route = LanguageRouting.routeFor(selectedLanguage) ?: AppLanguageRoute.ENGLISH
    val engineLabel = LanguageRouting.engineLabel(route)
    val requiresTranscript = route.engine == com.syna.voicelab.domain.model.TtsEngineType.DHVAANI ||
        route == AppLanguageRoute.HINGLISH ||
        LanguageRouting.requiresReferenceTranscript(route.code)
    val visibleProfiles = LanguageRouting.profilesFor(profiles, route.code)
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
        if (granted) onStartRecording()
    }
    LaunchedEffect(recordedUri) {
        if (recordedUri != null) {
            pendingUri = recordedUri
            showCreateDialog = true
            onConsumeRecordedUri()
        }
    }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            pendingUri = uri
            displayName = ""
            transcript = ""
            consent = false
            showCreateDialog = true
        }
    }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            SectionTitle(
                "Voice Studio",
                "Create language- and engine-specific speaker profiles from reference audio you own or are authorized to use. Reference conditioning is not training.",
            )
        }
        item {
            SynaCard {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("PROFILE LANGUAGE", color = SynaColors.Muted, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.1.sp)
                        Text(route.shortLabel, color = SynaColors.Cyan, fontWeight = FontWeight.SemiBold)
                        Text(engineLabel, color = SynaColors.Muted, style = MaterialTheme.typography.bodySmall)
                        Text(
                            if (route.experimental) "Experimental route: DhVaani is not natively trained for Hinglish; no transliteration is applied."
                            else "Manual override: profiles are validated only for the selected language route.",
                            color = if (route.experimental) SynaColors.Warning else SynaColors.Muted,
                            style = MaterialTheme.typography.labelSmall,
                        )
                    }
                    Box(Modifier.clip(RoundedCornerShape(12.dp)).clickable { languageMenu = true }) {
                        Text("Change ▾", color = SynaColors.Cyan, modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp), fontWeight = FontWeight.SemiBold)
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
                }
                Spacer(Modifier.height(10.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        if (engineStatus.loaded) "Engine loaded: ${engineStatus.description}" else "Engine unloaded — loads lazily on the first generation.",
                        color = if (engineStatus.loaded) SynaColors.Success else SynaColors.Muted,
                        style = MaterialTheme.typography.labelSmall,
                        modifier = Modifier.weight(1f),
                    )
                    StatusPill(if (engineStatus.loaded) "LOADED" else "UNLOADED", good = engineStatus.loaded)
                }
                if (route.engine == com.syna.voicelab.domain.model.TtsEngineType.DHVAANI &&
                    (memory.lowMemory || memory.availableRamMb < 512)
                ) {
                    Text(
                        if (memory.lowMemory) "Android reports memory pressure. Unload the engine or close other apps before generating."
                        else "Only ${memory.availableRamMb} MB RAM is currently free. DhVaani needs substantial free memory; close other apps before loading.",
                        color = SynaColors.Warning, style = MaterialTheme.typography.labelSmall,
                    )
                }
            }
        }
        item {
            SynaCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Reference sample", color = SynaColors.Text, fontWeight = FontWeight.SemiBold)
                        Text(
                            if (requiresTranscript) {
                                "Clean single-speaker audio, 3–10 seconds. The app keeps the original file and writes a normalized 24 kHz mono PCM16 WAV copy; 24 kHz mono PCM16 is required at inference."
                            } else {
                                "Clean single-speaker audio, 3–10 seconds for inference. PocketTTS import accepts up to 30 seconds (preserving the original rule) but blocks clips longer than 10 seconds at generation instead of silently trimming them."
                            },
                            color = SynaColors.Muted, style = MaterialTheme.typography.bodySmall,
                        )
                        Text(
                            if (requiresTranscript) {
                                "Exact non-empty transcript required for ${route.shortLabel}: model conditioning uses the words spoken in the reference clip."
                            } else {
                                "PocketTTS English uses reference audio only; a transcript is optional and not sent as prompt text."
                            },
                            color = if (requiresTranscript) SynaColors.Warning else SynaColors.Muted,
                            style = MaterialTheme.typography.labelSmall,
                        )
                    }
                    StatusPill("ON DEVICE", good = true)
                }
                Spacer(Modifier.height(14.dp))
                PrimaryAction("Import audio sample", { picker.launch(arrayOf("audio/*")) }, Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                if (recording) {
                    PrimaryAction("Stop recording", onStopRecording, Modifier.fillMaxWidth())
                } else {
                    OutlinedButton(
                        onClick = {
                            if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                                onStartRecording()
                            } else {
                                permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                            }
                        },
                        modifier = Modifier.fillMaxWidth().height(48.dp),
                    ) { Text("Record a reference sample", color = SynaColors.Cyan) }
                }
                Text(
                    "Original and normalized copies stay in app-private storage under unique profile IDs; existing samples are never overwritten.",
                    color = SynaColors.Muted, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(top = 10.dp),
                )
            }
        }
        item {
            SectionTitle(
                "${route.shortLabel} profiles",
                "${visibleProfiles.size} matching profile${if (visibleProfiles.size == 1) "" else "s"} · all ${profiles.size} stored locally",
            )
        }
        if (visibleProfiles.isEmpty()) {
            item {
                SynaCard {
                    Text("No ${route.shortLabel} voice profiles yet", color = SynaColors.Text, fontWeight = FontWeight.SemiBold)
                    Text(
                        "Import a clear reference recording for ${route.shortLabel}. Confirm ownership or explicit permission before saving the profile.",
                        color = SynaColors.Muted, style = MaterialTheme.typography.bodySmall,
                    )
                    Text(
                        "Profiles for other languages or engines are not silently reused. Reference conditioning is not training and does not guarantee identical speaker identity across engines.",
                        color = SynaColors.Muted, style = MaterialTheme.typography.labelSmall,
                    )
                }
            }
        } else {
            items(visibleProfiles, key = { it.id }) { profile ->
                SynaCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(Modifier.padding(end = 12.dp).size(44.dp), contentAlignment = Alignment.Center) {
                            Icon(Icons.Outlined.Person, contentDescription = null, tint = SynaColors.Cyan)
                        }
                        Column(Modifier.weight(1f)) {
                            Text(profile.displayName, color = SynaColors.Text, fontWeight = FontWeight.SemiBold)
                            Text(
                                "${profile.languageCode.uppercase()} · ${LanguageRouting.engineLabelForCode(profile.languageCode)} · ${"%.1f".format(Locale.US, profile.durationMs / 1000.0)}s · ${profile.sampleRateHz / 1000} kHz mono",
                                color = SynaColors.Muted, style = MaterialTheme.typography.bodySmall,
                            )
                            Text(
                                "Engine: ${profile.ttsEngine?.name ?: "legacy profile (not recorded)"} · Model: ${profile.modelVersion ?: "not recorded"}",
                                color = SynaColors.Muted, style = MaterialTheme.typography.labelSmall,
                            )
                            Text(
                                "Validation: ${profile.validationState.replace('_', ' ')} · Profile ID: ${profile.id.take(8)}",
                                color = if (profile.validationState == VoiceProfile.VALIDATION_VALIDATED) SynaColors.Success else SynaColors.Warning,
                                style = MaterialTheme.typography.labelSmall,
                            )
                            Text(
                                "Created ${SimpleDateFormat("dd MMM yyyy, HH:mm", Locale.getDefault()).format(Date(profile.createdAtEpochMs))} · " +
                                    if (profile.transcript.isNullOrBlank()) "No transcript recorded" else "Reference transcript recorded",
                                color = SynaColors.Muted, style = MaterialTheme.typography.labelSmall,
                            )
                            Text(
                                if (profile.consentConfirmed) "Consent confirmed" else "Consent not recorded",
                                color = if (profile.consentConfirmed) SynaColors.Success else SynaColors.Warning,
                                style = MaterialTheme.typography.labelSmall,
                            )
                            if (profile.id == activeVoiceId) StatusPill("ACTIVE", good = true)
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            if (profile.id != activeVoiceId) TextButton(onClick = { onSetActive(profile.id) }) { Text("Set active", color = SynaColors.Cyan) }
                            TextButton(onClick = { renameTarget = profile; renameValue = profile.displayName }) { Text("Rename", color = SynaColors.Text) }
                            TextButton(onClick = { deleteTarget = profile }) { Text("Delete", color = SynaColors.Danger) }
                        }
                    }
                }
            }
        }
    }

    if (showCreateDialog && pendingUri != null) {
        AlertDialog(
            onDismissRequest = { showCreateDialog = false; pendingUri = null },
            title = { Text("Create ${route.shortLabel} voice profile") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Engine: $engineLabel", color = SynaColors.Cyan, style = MaterialTheme.typography.bodySmall)
                    Text(
                        "3–30 seconds, clean single speaker, imported as a normalized 24 kHz mono PCM16 WAV copy; clips over 10 seconds are marked too long at generation for PocketTTS, while DhVaani requires 3–10 seconds.",
                        color = SynaColors.Muted, style = MaterialTheme.typography.labelSmall,
                    )
                    OutlinedTextField(value = displayName, onValueChange = { displayName = it }, label = { Text("Profile name") }, singleLine = true)
                    OutlinedTextField(
                        value = transcript,
                        onValueChange = { transcript = it },
                        label = {
                            Text(if (requiresTranscript) "Exact transcript (required)" else "Reference transcript (optional)")
                        },
                        minLines = 2,
                        colors = TextFieldDefaults.colors(focusedTextColor = SynaColors.Text, unfocusedTextColor = SynaColors.Text),
                    )
                    if (requiresTranscript) {
                        Text(
                            "Enter the exact words spoken in the reference clip. Blank or placeholder transcripts are rejected for $engineLabel.",
                            color = SynaColors.Warning, style = MaterialTheme.typography.labelSmall,
                        )
                    }
                    if (route == AppLanguageRoute.HINGLISH) {
                        Text(
                            "Hinglish is experimental: no automatic transliteration is performed and ${LanguageRouting.engineLabel(route)} is not natively trained for Hinglish.",
                            color = SynaColors.Warning, style = MaterialTheme.typography.labelSmall,
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = consent, onCheckedChange = { consent = it })
                        Text("I own this voice sample or have explicit permission to use it.", color = SynaColors.Text, style = MaterialTheme.typography.bodySmall)
                    }
                }
            },
            confirmButton = {
                val canSave = displayName.isNotBlank() && consent && (!requiresTranscript || transcript.isNotBlank())
                TextButton(enabled = canSave, onClick = {
                    onImport(pendingUri!!, displayName, transcript, consent)
                    showCreateDialog = false
                    pendingUri = null
                    displayName = ""
                    transcript = ""
                    consent = false
                }) { Text("Save profile") }
            },
            dismissButton = {
                TextButton(onClick = {
                    showCreateDialog = false
                    pendingUri = null
                }) { Text("Cancel") }
            },
        )
    }
    renameTarget?.let { profile ->
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            title = { Text("Rename voice profile") },
            text = { OutlinedTextField(value = renameValue, onValueChange = { renameValue = it }, label = { Text("Profile name") }, singleLine = true) },
            confirmButton = {
                TextButton(enabled = renameValue.isNotBlank(), onClick = { onRename(profile, renameValue); renameTarget = null }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { renameTarget = null }) { Text("Cancel") } },
        )
    }
    deleteTarget?.let { profile ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text("Delete ${profile.displayName}?") },
            text = { Text("This removes the profile, its stored original and normalized sample files, and derived audio for this profile from this device.") },
            confirmButton = { TextButton(onClick = { onDelete(profile); deleteTarget = null }) { Text("Delete", color = SynaColors.Danger) } },
            dismissButton = { TextButton(onClick = { deleteTarget = null }) { Text("Cancel") } },
        )
    }
}

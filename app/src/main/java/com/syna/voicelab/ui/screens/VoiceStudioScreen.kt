package com.syna.voicelab.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import android.Manifest
import android.content.pm.PackageManager
import androidx.core.content.ContextCompat
import androidx.compose.ui.platform.LocalContext
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.outlined.DeleteOutline
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.syna.voicelab.domain.model.VoiceProfile
import com.syna.voicelab.ui.components.PrimaryAction
import com.syna.voicelab.ui.components.SectionTitle
import com.syna.voicelab.ui.components.StatusPill
import com.syna.voicelab.ui.components.SynaCard
import com.syna.voicelab.ui.theme.SynaColors

@Composable
fun VoiceStudioScreen(
    profiles: List<VoiceProfile>, selectedLanguage: String, activeVoiceId: String?, recording: Boolean, recordedUri: android.net.Uri?,
    onLanguageSelected: (String) -> Unit,
    onImport: (android.net.Uri, String, String, Boolean) -> Unit, onSetActive: (String?) -> Unit,
    onRename: (VoiceProfile, String) -> Unit, onDelete: (VoiceProfile) -> Unit,
    onStartRecording: () -> Unit, onStopRecording: () -> Unit, onConsumeRecordedUri: () -> Unit,
) {
    var pendingUri by remember { mutableStateOf<android.net.Uri?>(null) }
    var showCreateDialog by remember { mutableStateOf(false) }
    var displayName by remember { mutableStateOf("") }
    var transcript by remember { mutableStateOf("") }
    var consent by remember { mutableStateOf(false) }
    var deleteTarget by remember { mutableStateOf<VoiceProfile?>(null) }
    var renameTarget by remember { mutableStateOf<VoiceProfile?>(null) }
    var renameValue by remember { mutableStateOf("") }
    val context = LocalContext.current
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted -> if (granted) onStartRecording() }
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
            showCreateDialog = true
        }
    }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            SectionTitle("Voice Studio", "Build private speaker profiles from reference audio you are authorized to use.")
        }
        item {
            SynaCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("Reference sample", color = SynaColors.Text, fontWeight = FontWeight.SemiBold)
                        Text("WAV, MP3, OGG or FLAC where the Android decoder supports it. 3–30 seconds (PocketTTS requires 10 seconds or less).", color = SynaColors.Muted, style = MaterialTheme.typography.bodySmall)
                    }
                    StatusPill("ON DEVICE", good = true)
                }
                Spacer(Modifier.height(14.dp))
                PrimaryAction("Import audio sample", { picker.launch(arrayOf("audio/*")) }, Modifier.fillMaxWidth())
                Spacer(Modifier.height(8.dp))
                if (recording) {
                    PrimaryAction("Stop recording", onStopRecording, Modifier.fillMaxWidth())
                } else {
                    androidx.compose.material3.OutlinedButton(
                        onClick = {
                            if (ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) onStartRecording()
                            else permissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                        }, modifier = Modifier.fillMaxWidth().height(48.dp),
                    ) { Text("Record a reference sample", color = SynaColors.Cyan) }
                }
                Text("Original and normalized sample copies stay in app-private storage.", color = SynaColors.Muted, style = MaterialTheme.typography.labelSmall, modifier = Modifier.padding(top = 10.dp))
            }
        }
        item { SectionTitle("Your profiles", "${profiles.size} local profile${if (profiles.size == 1) "" else "s"}") }
        if (profiles.isEmpty()) {
            item {
                SynaCard {
                    Text("No voice profiles yet", color = SynaColors.Text, fontWeight = FontWeight.SemiBold)
                    Text("Import a clear reference recording. Confirm ownership or explicit permission before saving the profile.", color = SynaColors.Muted, style = MaterialTheme.typography.bodySmall)
                }
            }
        } else {
            items(profiles, key = { it.id }) { profile ->
                SynaCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        androidx.compose.foundation.layout.Box(
                            Modifier.padding(end = 12.dp).size(44.dp),
                            contentAlignment = Alignment.Center,
                        ) { androidx.compose.material3.Icon(Icons.Outlined.Person, contentDescription = null, tint = SynaColors.Cyan) }
                        Column(Modifier.weight(1f)) {
                            Text(profile.displayName, color = SynaColors.Text, fontWeight = FontWeight.SemiBold)
                            Text("${profile.languageCode.uppercase()} · ${profile.durationMs / 1000}s · ${profile.sampleRateHz / 1000} kHz mono", color = SynaColors.Muted, style = MaterialTheme.typography.bodySmall)
                            Text(if (profile.consentConfirmed) "Consent confirmed" else "Consent not recorded", color = if (profile.consentConfirmed) SynaColors.Success else SynaColors.Warning, style = MaterialTheme.typography.labelSmall)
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
            title = { Text("Create voice profile") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(value = displayName, onValueChange = { displayName = it }, label = { Text("Profile name") }, singleLine = true)
                    OutlinedTextField(value = selectedLanguage, onValueChange = onLanguageSelected, label = { Text("Sample language code (e.g. en)") }, singleLine = true)
                    OutlinedTextField(value = transcript, onValueChange = { transcript = it }, label = { Text("Reference transcript (required by ZipVoice)") }, minLines = 2)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = consent, onCheckedChange = { consent = it })
                        Text("I own this voice sample or have explicit permission to clone it.", color = SynaColors.Text, style = MaterialTheme.typography.bodySmall)
                    }
                }
            },
            confirmButton = {
                TextButton(enabled = displayName.isNotBlank() && consent, onClick = {
                    onImport(pendingUri!!, displayName, transcript, consent)
                    showCreateDialog = false; pendingUri = null; displayName = ""; transcript = ""; consent = false
                }) { Text("Save profile") }
            },
            dismissButton = { TextButton(onClick = { showCreateDialog = false; pendingUri = null }) { Text("Cancel") } },
        )
    }
    renameTarget?.let { profile ->
        AlertDialog(
            onDismissRequest = { renameTarget = null },
            title = { Text("Rename voice profile") },
            text = { OutlinedTextField(value = renameValue, onValueChange = { renameValue = it }, label = { Text("Profile name") }, singleLine = true) },
            confirmButton = { TextButton(enabled = renameValue.isNotBlank(), onClick = { onRename(profile, renameValue); renameTarget = null }) { Text("Save") } },
            dismissButton = { TextButton(onClick = { renameTarget = null }) { Text("Cancel") } },
        )
    }
    deleteTarget?.let { profile ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text("Delete ${profile.displayName}?") },
            text = { Text("This removes the profile and its stored original and normalized sample files from this device.") },
            confirmButton = { TextButton(onClick = { onDelete(profile); deleteTarget = null }) { Text("Delete", color = SynaColors.Danger) } },
            dismissButton = { TextButton(onClick = { deleteTarget = null }) { Text("Cancel") } },
        )
    }
}

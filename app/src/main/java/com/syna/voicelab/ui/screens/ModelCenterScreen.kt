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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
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
import com.syna.voicelab.domain.model.InstalledModel
import com.syna.voicelab.domain.model.TtsEngineType
import com.syna.voicelab.ui.components.PrimaryAction
import com.syna.voicelab.ui.components.SectionTitle
import com.syna.voicelab.ui.components.StatusPill
import com.syna.voicelab.ui.components.SynaCard
import com.syna.voicelab.ui.theme.SynaColors

@Composable
fun ModelCenterScreen(
    models: List<InstalledModel>, busy: Boolean, onImport: (android.net.Uri) -> Unit,
    onActivate: (InstalledModel) -> Unit, onDelete: (InstalledModel) -> Unit,
) {
    var deleteTarget by remember { mutableStateOf<InstalledModel?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) onImport(uri) }
    LazyColumn(
        Modifier.fillMaxSize(), contentPadding = androidx.compose.foundation.layout.PaddingValues(18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item { SectionTitle("Model Center", "Install, inspect and activate local reference-conditioned TTS models.") }
        item {
            SynaCard {
                Text("Model package import", color = SynaColors.Text, fontWeight = FontWeight.SemiBold)
                Text("Choose a ZIP containing syna-model.json at its root and all declared ONNX files. Import is explicit; no model is downloaded in the background.", color = SynaColors.Muted, style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.height(14.dp))
                PrimaryAction(if (busy) "Working…" else "Import model package (.zip)", { picker.launch(arrayOf("application/zip", "application/x-zip-compressed", "application/octet-stream")) }, Modifier.fillMaxWidth(), enabled = !busy)
            }
        }
        item { SectionTitle("Installed models", "${models.size} installed on this device") }
        if (models.isEmpty()) {
            item {
                SynaCard {
                    StatusPill("NO MODEL INSTALLED")
                    Spacer(Modifier.height(8.dp))
                    Text("Inference is unavailable until a compatible model package is imported.", color = SynaColors.Text, fontWeight = FontWeight.Medium)
                    Text("Candidate runtimes: PocketTTS (reference audio only) and ZipVoice (reference audio + exact transcript). Language support depends on the model package and its verified documentation.", color = SynaColors.Muted, style = MaterialTheme.typography.bodySmall)
                }
            }
        } else {
            items(models, key = { it.manifest.id }) { model ->
                SynaCard {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(model.manifest.displayName, color = SynaColors.Text, fontWeight = FontWeight.SemiBold)
                            Text("${model.manifest.engine.name} · ${model.manifest.modelVersion}", color = SynaColors.Muted, style = MaterialTheme.typography.labelSmall)
                        }
                        StatusPill(if (model.isActive) "ACTIVE" else "INSTALLED", good = model.isActive)
                    }
                    Spacer(Modifier.height(8.dp))
                    Text("Languages: ${model.manifest.supportedLanguages.joinToString { it.uppercase() }}", color = SynaColors.Text, style = MaterialTheme.typography.bodySmall)
                    Text("License: ${model.manifest.license}", color = SynaColors.Muted, style = MaterialTheme.typography.bodySmall)
                    Text(if (model.manifest.requiresReferenceTranscript) "Reference transcript required" else "Reference audio required · transcript not required", color = if (model.manifest.requiresReferenceTranscript) SynaColors.Warning else SynaColors.Success, style = MaterialTheme.typography.labelSmall)
                    model.manifest.notes?.let { Text(it, color = SynaColors.Muted, style = MaterialTheme.typography.bodySmall) }
                    Spacer(Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        if (!model.isActive) TextButton(onClick = { onActivate(model) }) { Text("Activate", color = SynaColors.Cyan) }
                        TextButton(onClick = { deleteTarget = model }) { Text("Remove", color = SynaColors.Danger) }
                    }
                }
            }
        }
        item {
            SynaCard {
                Text("Package contract", color = SynaColors.Text, fontWeight = FontWeight.SemiBold)
                Text("PocketTTS: seven ONNX/JSON files in the manifest; reference audio only. ZipVoice: encoder, decoder, vocoder, tokens and lexicon; exact reference transcript is mandatory. A model package must accurately declare its language support and license.", color = SynaColors.Muted, style = MaterialTheme.typography.bodySmall)
                Text("Do not place model weights in Git. Keep them in app-private storage.", color = SynaColors.Warning, style = MaterialTheme.typography.labelSmall)
            }
        }
    }
    deleteTarget?.let { model ->
        AlertDialog(
            onDismissRequest = { deleteTarget = null },
            title = { Text("Remove ${model.manifest.displayName}?") },
            text = { Text("This deletes the model files stored on this device. The model must be imported again to use it.") },
            confirmButton = { TextButton(onClick = { onDelete(model); deleteTarget = null }) { Text("Remove", color = SynaColors.Danger) } },
            dismissButton = { TextButton(onClick = { deleteTarget = null }) { Text("Cancel") } },
        )
    }
}

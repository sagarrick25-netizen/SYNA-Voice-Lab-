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
import androidx.compose.material3.LinearProgressIndicator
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
import com.syna.voicelab.core.model.ModelImportPreview
import com.syna.voicelab.core.model.ModelPackageContract
import com.syna.voicelab.domain.model.InstalledModel
import com.syna.voicelab.domain.model.TtsEngineType
import com.syna.voicelab.engine.DeviceMemorySnapshot
import com.syna.voicelab.ui.components.PrimaryAction
import com.syna.voicelab.ui.components.SectionTitle
import com.syna.voicelab.ui.components.StatusPill
import com.syna.voicelab.ui.components.SynaCard
import com.syna.voicelab.ui.theme.SynaColors
import java.io.File

@Composable
fun ModelCenterScreen(
    models: List<InstalledModel>, busy: Boolean, importPreview: ModelImportPreview?,
    memory: DeviceMemorySnapshot, inferenceThreads: Int,
    onInspectModel: (android.net.Uri) -> Unit, onConfirmImport: () -> Unit, onCancelImport: () -> Unit,
    onActivate: (InstalledModel) -> Unit, onDelete: (InstalledModel) -> Unit,
) {
    var deleteTarget by remember { mutableStateOf<InstalledModel?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) onInspectModel(uri)
    }
    val memoryWarning = memoryWarning(memory)
    LazyColumn(
        Modifier.fillMaxSize(), contentPadding = androidx.compose.foundation.layout.PaddingValues(18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item { SectionTitle("Model Center", "Install, inspect and activate local English PocketTTS models.") }
        item {
            SynaCard {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text("PocketTTS English INT8", color = SynaColors.Text, fontWeight = FontWeight.SemiBold)
                        Text("Reference-audio voice cloning · English only · fully offline", color = SynaColors.Muted, style = MaterialTheme.typography.bodySmall)
                    }
                    StatusPill(if (models.any { it.manifest.engine == TtsEngineType.POCKET }) "SUPPORTED" else "READY", good = true)
                }
                Text("Choose syna-pockettts-english.zip. The ZIP may live on internal storage or an SD card, but validated model files are copied into app-private internal storage for runtime. No model is downloaded in the background.", color = SynaColors.Muted, style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.height(14.dp))
                PrimaryAction(
                    if (busy) "Importing and validating…" else "Import model package (.zip)",
                    { picker.launch(arrayOf("application/zip", "application/x-zip-compressed", "application/octet-stream")) },
                    Modifier.fillMaxWidth(), enabled = !busy,
                )
                if (busy) {
                    Spacer(Modifier.height(10.dp))
                    LinearProgressIndicator(Modifier.fillMaxWidth(), color = SynaColors.Cyan, trackColor = SynaColors.SurfaceElevated)
                    Text("Reading archive, checking path safety, extracting, then verifying declared SHA-256 values. Keep the app open.", color = SynaColors.Muted, style = MaterialTheme.typography.labelSmall)
                }
            }
        }
        item {
            SynaCard {
                Text("Device memory and performance", color = SynaColors.Text, fontWeight = FontWeight.SemiBold)
                Text(
                    "${memory.totalRamMb} MB RAM · ${memory.availableRamMb} MB currently free · app heap limit ${memory.appHeapLimitMb} MB",
                    color = SynaColors.Muted, style = MaterialTheme.typography.bodySmall,
                )
                Text(
                    "CPU threads: $inferenceThreads (1–4). Two threads is the recommended starting point for 4 GB phones. " +
                        "The first run should use one short sentence before longer scripts.",
                    color = SynaColors.Muted, style = MaterialTheme.typography.bodySmall,
                )
                Text(
                    "PocketTTS English INT8 model files are about 199 MB on disk. Loading them also needs native working memory; storage fit alone does not guarantee smooth inference.",
                    color = SynaColors.Muted, style = MaterialTheme.typography.bodySmall,
                )
                memoryWarning?.let {
                    Text(it, color = SynaColors.Warning, style = MaterialTheme.typography.labelSmall)
                }
            }
        }
        item { SectionTitle("Installed models", "${models.size} installed on this device") }
        if (models.isEmpty()) {
            item {
                SynaCard {
                    StatusPill("NO MODEL INSTALLED")
                    Spacer(Modifier.height(8.dp))
                    Text("Inference is unavailable until the English PocketTTS package is imported.", color = SynaColors.Text, fontWeight = FontWeight.Medium)
                    Text("Expected files: lm_flow.int8.onnx, lm_main.int8.onnx, encoder.onnx, decoder.int8.onnx, text_conditioner.onnx, vocab.json and token_scores.json. Reference audio is required; no reference transcript is required.", color = SynaColors.Muted, style = MaterialTheme.typography.bodySmall)
                }
            }
        } else {
            items(models, key = { it.manifest.id }) { model ->
                SynaCard {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                if (model.manifest.engine == TtsEngineType.POCKET) "PocketTTS English INT8" else model.manifest.displayName,
                                color = SynaColors.Text, fontWeight = FontWeight.SemiBold,
                            )
                            Text("${model.manifest.engine.name} · ${model.manifest.modelVersion}", color = SynaColors.Muted, style = MaterialTheme.typography.labelSmall)
                        }
                        StatusPill(if (model.isActive) "ACTIVE" else "INSTALLED", good = model.isActive)
                    }
                    Spacer(Modifier.height(8.dp))
                    Text("Languages: ${model.manifest.supportedLanguages.joinToString { it.uppercase() }}", color = SynaColors.Text, style = MaterialTheme.typography.bodySmall)
                    Text("License: ${model.manifest.license}", color = SynaColors.Muted, style = MaterialTheme.typography.bodySmall)
                    if (modelFilesPresent(model)) {
                        Text(
                            "File validation: passed at import · ${formatMb(modelSizeBytes(model))} on disk",
                            color = SynaColors.Success, style = MaterialTheme.typography.labelSmall,
                        )
                    } else {
                        Text(
                            "Model files are missing or incomplete. Remove and re-import the package.",
                            color = SynaColors.Danger, style = MaterialTheme.typography.labelSmall,
                        )
                    }
                    if (model.manifest.checksums.isNotEmpty()) {
                        Text("SHA-256: ${model.manifest.checksums.size} declared file checksums verified at import", color = SynaColors.Success, style = MaterialTheme.typography.labelSmall)
                    } else {
                        Text("SHA-256: package did not declare per-file checksums", color = SynaColors.Warning, style = MaterialTheme.typography.labelSmall)
                    }
                    model.manifest.attribution?.let { Text("Attribution: $it", color = SynaColors.Muted, style = MaterialTheme.typography.bodySmall) }
                    Text(if (model.manifest.requiresReferenceTranscript) "Reference transcript required" else "Reference audio required · transcript not required", color = if (model.manifest.requiresReferenceTranscript) SynaColors.Warning else SynaColors.Success, style = MaterialTheme.typography.labelSmall)
                    model.manifest.notes?.let { Text(it, color = SynaColors.Muted, style = MaterialTheme.typography.bodySmall) }
                    memoryWarning(memory, model.manifest)?.let {
                        Text(it, color = SynaColors.Warning, style = MaterialTheme.typography.labelSmall)
                    }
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
                Text("PocketTTS stores seven ONNX/JSON files and uses reference audio only. Packages are rejected for path traversal, duplicate entries, excessive size, missing files, invalid manifests or declared SHA-256 mismatches. Do not place model weights in Git.", color = SynaColors.Muted, style = MaterialTheme.typography.bodySmall)
                Text("License note: the official archive contains a CC-BY-4.0 LICENSE and README. Commercial redistribution has not been independently cleared; review the preserved license files before distribution.", color = SynaColors.Warning, style = MaterialTheme.typography.labelSmall)
            }
        }
    }

    importPreview?.let { preview ->
        AlertDialog(
            onDismissRequest = onCancelImport,
            title = { Text("Import ${preview.sourceName}?") },
            text = {
                Column {
                    Text("Source archive: ${formatMb(preview.sourceBytes)}", color = SynaColors.Text)
                    Text("Estimated internal storage needed: ${formatMb(preview.estimatedInternalBytes)}", color = SynaColors.Text)
                    Text("Internal storage available: ${formatMb(preview.availableInternalBytes)}", color = if (preview.hasEnoughSpace) SynaColors.Success else SynaColors.Danger)
                    Text("The SD card is only the import source. Model files are copied into app-private internal storage and never uploaded.", color = SynaColors.Muted, style = MaterialTheme.typography.bodySmall)
                    Text("Import re-checks ZIP safety, required files and declared SHA-256 values.", color = SynaColors.Muted, style = MaterialTheme.typography.bodySmall)
                    if (!preview.hasEnoughSpace) {
                        Text("Not enough internal storage. Free space before importing.", color = SynaColors.Danger, style = MaterialTheme.typography.labelSmall)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = onConfirmImport, enabled = preview.hasEnoughSpace) { Text("Import", color = SynaColors.Cyan) }
            },
            dismissButton = { TextButton(onClick = onCancelImport) { Text("Cancel") } },
        )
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

private fun memoryWarning(memory: DeviceMemorySnapshot): String? = when {
    memory.lowMemory -> "Memory pressure is high right now. Close other apps before importing or generating."
    memory.lowRamDevice -> "Android classifies this as a low-RAM device. Use two threads or fewer and short scripts."
    memory.availableRamMb < 512 -> "Only ${memory.availableRamMb} MB RAM is currently free. Close other apps before loading a model."
    else -> null
}

private fun memoryWarning(memory: DeviceMemorySnapshot, manifest: com.syna.voicelab.domain.model.ModelManifest): String? {
    memoryWarning(memory)?.let { return it }
    manifest.minimumRamMb?.let { minimum ->
        if (memory.totalRamMb < minimum) {
            return "This model declares ${minimum} MB minimum RAM; the device reports ${memory.totalRamMb} MB."
        }
    }
    return null
}

private fun modelFilesPresent(model: InstalledModel): Boolean = runCatching {
    ModelPackageContract.requiredPaths(model.manifest).all { relative ->
        File(model.directoryPath, relative).let { it.isFile && it.length() > 0 }
    }
}.getOrDefault(false)

private fun modelSizeBytes(model: InstalledModel): Long = runCatching {
    ModelPackageContract.requiredPaths(model.manifest).sumOf { relative ->
        File(model.directoryPath, relative).length()
    }
}.getOrDefault(0L)

private fun formatMb(bytes: Long): String = if (bytes <= 0) "unknown size" else "${bytes / (1024 * 1024)} MB"

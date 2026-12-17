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
import com.syna.voicelab.core.model.DhvaaniModelSpec
import com.syna.voicelab.core.model.ModelImportPreview
import com.syna.voicelab.core.model.ModelPackageContract
import com.syna.voicelab.domain.model.InstalledModel
import com.syna.voicelab.domain.model.LanguageRouting
import com.syna.voicelab.domain.model.ModelManifest
import com.syna.voicelab.domain.model.TtsEngineType
import com.syna.voicelab.engine.DeviceMemorySnapshot
import com.syna.voicelab.engine.EngineMemoryEstimator
import com.syna.voicelab.engine.EngineStatus
import com.syna.voicelab.ui.components.PrimaryAction
import com.syna.voicelab.ui.components.SecondaryAction
import com.syna.voicelab.ui.components.SectionTitle
import com.syna.voicelab.ui.components.StatusPill
import com.syna.voicelab.ui.components.SynaCard
import com.syna.voicelab.ui.theme.SynaColors
import java.io.File

@Composable
fun ModelCenterScreen(
    models: List<InstalledModel>, busy: Boolean, importPreview: ModelImportPreview?,
    memory: DeviceMemorySnapshot, inferenceThreads: Int, lowMemoryMode: Boolean, dhvaaniSteps: Int,
    engineStatus: EngineStatus,
    onInspectModel: (android.net.Uri) -> Unit, onConfirmImport: () -> Unit, onCancelImport: () -> Unit,
    onActivate: (InstalledModel) -> Unit, onDelete: (InstalledModel) -> Unit, onUnloadEngine: () -> Unit,
) {
    var deleteTarget by remember { mutableStateOf<InstalledModel?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) onInspectModel(uri)
    }
    val deviceWarning = memoryWarning(memory)
    val hasPocket = models.any { it.manifest.engine == TtsEngineType.POCKET }
    val hasDhvaani = models.any { it.manifest.engine == TtsEngineType.DHVAANI }
    LazyColumn(
        Modifier.fillMaxSize(), contentPadding = androidx.compose.foundation.layout.PaddingValues(18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item { SectionTitle("Model Center", "Install, inspect and activate local models. Language selection manually routes English to PocketTTS and Hindi/Bengali to DhVaani; nothing is silently substituted.") }
        item {
            SynaCard {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(LanguageRouting.LABEL_ENGLISH, color = SynaColors.Text, fontWeight = FontWeight.SemiBold)
                        Text("PocketTTS INT8 · reference-audio voice cloning · English only · fully offline", color = SynaColors.Muted, style = MaterialTheme.typography.bodySmall)
                    }
                    StatusPill(if (hasPocket) "INSTALLED" else "NOT INSTALLED", good = hasPocket)
                }
                Text("Choose syna-pockettts-english.zip. The ZIP may live on internal storage or an SD card, but validated model files are copied into app-private internal storage for runtime. No model is downloaded in the background.", color = SynaColors.Muted, style = MaterialTheme.typography.bodySmall)
            }
        }
        item {
            SynaCard {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(LanguageRouting.LABEL_DHVAANI, color = SynaColors.Text, fontWeight = FontWeight.SemiBold)
                        Text("DhVaani-0.5 MNN · experimental · non-commercial license · 3–10 s reference audio + exact transcript", color = SynaColors.Muted, style = MaterialTheme.typography.bodySmall)
                    }
                    StatusPill(if (hasDhvaani) "INSTALLED" else "NOT INSTALLED", good = hasDhvaani)
                }
                Text(
                    "Pinned package: DhVaani-0.5 MNN ${DhvaaniModelSpec.PINNED_MODEL_VERSION} from ${DhvaaniModelSpec.SOURCE_REPO} at revision ${DhvaaniModelSpec.SOURCE_REVISION}. " +
                        "Pinned MNN runtime: ${DhvaaniModelSpec.MNN_VERSION} (ARM64 CPU, low-memory mode default, two CPU threads default).",
                    color = SynaColors.Muted, style = MaterialTheme.typography.bodySmall,
                )
                Text(
                    "Package import: this app has no INTERNET permission and never downloads weights. Obtain the verified v1.1 package ZIP (or create one with scripts/prepare-dhvaani-model.sh), then use Import model package below. " +
                        "The ZIP must contain syna-model.json at its root and the six required files must total exactly ${DhvaaniModelSpec.REQUIRED_TOTAL_BYTES} bytes.",
                    color = SynaColors.Muted, style = MaterialTheme.typography.bodySmall,
                )
                Text(
                    "${LanguageRouting.LABEL_HINGLISH} is an explicit opt-in path on top of DhVaani only; no automatic transliteration is applied and Hinglish is not natively trained or supported.",
                    color = SynaColors.Warning, style = MaterialTheme.typography.labelSmall,
                )
                Spacer(Modifier.height(8.dp))
                Text("Pinned SHA-256 checksums (verified at import)", color = SynaColors.Text, fontWeight = FontWeight.Medium, style = MaterialTheme.typography.bodySmall)
                DhvaaniModelSpec.PINNED_CHECKSUMS.forEach { (name, sha) ->
                    Text(
                        "$name (${DhvaaniModelSpec.APPROX_DISPLAY_SIZES_MB[name] ?: "?"})\n$sha",
                        color = SynaColors.Muted, style = MaterialTheme.typography.labelSmall,
                    )
                }
                Text("Required ZIP-root manifest: syna-model.json (schemaVersion 1, engine \"dhvaani\", modelVersion \"1.1-mnn-3.6.1\", CC-BY-NC license, hi/bn languages, requiresReferenceTranscript=true, 24 kHz, 8 steps, pinned checksums). " +
                    "Optional pinned conversion metadata: model.json, SHA-256 ${DhvaaniModelSpec.OPTIONAL_MODEL_JSON_SHA256}; when declared, its checksum must match. " +
                    "v1.0 conversions are rejected because that conversion produced silence. Upstream weights are CC-BY-NC-4.0 non-commercial; do not bundle them in a commercial release.",
                    color = SynaColors.Warning, style = MaterialTheme.typography.labelSmall,
                )
                Spacer(Modifier.height(12.dp))
                PrimaryAction(
                    if (busy) "Importing and validating…" else "Import model package (.zip)",
                    { picker.launch(arrayOf("application/zip", "application/x-zip-compressed", "application/octet-stream")) },
                    Modifier.fillMaxWidth(), enabled = !busy,
                )
                if (busy) {
                    Spacer(Modifier.height(10.dp))
                    LinearProgressIndicator(Modifier.fillMaxWidth(), color = SynaColors.Cyan, trackColor = SynaColors.SurfaceElevated)
                    Text("Reading archive, checking path safety, extracting, then verifying metadata, required files and SHA-256 values. Keep the app open.", color = SynaColors.Muted, style = MaterialTheme.typography.labelSmall)
                }
            }
        }
        item {
            SynaCard {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Device memory and engine status", color = SynaColors.Text, fontWeight = FontWeight.SemiBold)
                    StatusPill(if (engineStatus.loaded) "LOADED" else "UNLOADED", good = engineStatus.loaded)
                }
                Text(engineStatus.description, color = if (engineStatus.loaded) SynaColors.Success else SynaColors.Muted, style = MaterialTheme.typography.bodySmall)
                Text(
                    "${memory.totalRamMb} MB RAM · ${memory.availableRamMb} MB currently free · app heap limit ${memory.appHeapLimitMb} MB",
                    color = SynaColors.Muted, style = MaterialTheme.typography.bodySmall,
                )
                Text(
                    "CPU threads: $inferenceThreads (1–4; two is the 4 GB default) · DhVaani steps: $dhvaaniSteps (default 8) · " +
                        "Low-memory mode: ${if (lowMemoryMode) "ON (recommended)" else "OFF"}.",
                    color = SynaColors.Muted, style = MaterialTheme.typography.bodySmall,
                )
                Text(
                    "PocketTTS English INT8 weights are about 199 MB on disk; DhVaani required files total 145,643,949 bytes. " +
                        "Load one model at a time; PocketTTS and DhVaani are never kept loaded together.",
                    color = SynaColors.Muted, style = MaterialTheme.typography.bodySmall,
                )
                Text(
                    "DhVaani planning estimate: ~${EngineMemoryEstimator.DHVAANI_LOW_MEMORY_PEAK_MB} MB peak RSS in low-memory mode or " +
                        "~${EngineMemoryEstimator.DHVAANI_DEFAULT_PEAK_MB} MB in default mode. These are published upstream Linux x86 reference measurements for a 4 s utterance, " +
                        "not Android measurements; a 4 GB phone is at risk and must be measured physically before claiming support.",
                    color = SynaColors.Warning, style = MaterialTheme.typography.labelSmall,
                )
                deviceWarning?.let {
                    Text(it, color = SynaColors.Warning, style = MaterialTheme.typography.labelSmall)
                }
                Spacer(Modifier.height(8.dp))
                SecondaryAction(
                    if (busy) "Working…" else "Unload loaded engine",
                    onUnloadEngine,
                    Modifier.fillMaxWidth(),
                    enabled = engineStatus.loaded && !busy,
                )
            }
        }
        item { SectionTitle("Installed models", "${models.size} installed on this device") }
        if (models.isEmpty()) {
            item {
                SynaCard {
                    StatusPill("NO MODEL INSTALLED")
                    Spacer(Modifier.height(8.dp))
                    Text("Inference is unavailable until a compatible package is imported.", color = SynaColors.Text, fontWeight = FontWeight.Medium)
                    Text("PocketTTS expected files: lm_flow.int8.onnx, lm_main.int8.onnx, encoder.onnx, decoder.int8.onnx, text_conditioner.onnx, vocab.json and token_scores.json. Reference audio is required; no reference transcript is required.", color = SynaColors.Muted, style = MaterialTheme.typography.bodySmall)
                    Text("DhVaani ZIP requirements: syna-model.json at the ZIP root, then text_encoder_int8.mnn, fm_decoder_int8.mnn, vocoder_backbone.mnn, mel_fb.bin, vocos_head.bin and tokens.txt (optional pinned model.json). Reference audio of 3–10 s and its exact non-empty transcript are required.", color = SynaColors.Muted, style = MaterialTheme.typography.bodySmall)
                }
            }
        } else {
            items(models, key = { it.manifest.id }) { model ->
                val engineLabel = LanguageRouting.engineLabelForCode(
                    when (model.manifest.engine) {
                        TtsEngineType.POCKET, TtsEngineType.ZIPVOICE -> "en"
                        TtsEngineType.DHVAANI -> "hi"
                    },
                )
                SynaCard {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                if (model.manifest.engine == TtsEngineType.POCKET) "PocketTTS English INT8" else model.manifest.displayName,
                                color = SynaColors.Text, fontWeight = FontWeight.SemiBold,
                            )
                            Text("${engineLabel} · ${model.manifest.engine.name} · ${model.manifest.modelVersion}", color = SynaColors.Muted, style = MaterialTheme.typography.labelSmall)
                        }
                        StatusPill(if (model.isActive) "ACTIVE" else "INSTALLED", good = model.isActive)
                    }
                    Spacer(Modifier.height(8.dp))
                    Text("Languages: ${model.manifest.supportedLanguages.joinToString { it.uppercase() }}", color = SynaColors.Text, style = MaterialTheme.typography.bodySmall)
                    Text("License: ${model.manifest.license}", color = SynaColors.Muted, style = MaterialTheme.typography.bodySmall)
                    if (model.manifest.engine == TtsEngineType.DHVAANI) {
                        Text(
                            "NON-COMMERCIAL / EXPERIMENTAL: upstream DhVaani-0.5 weights are CC-BY-NC-4.0. Do not bundle this model in a commercial release.",
                            color = SynaColors.Warning, style = MaterialTheme.typography.labelSmall,
                        )
                    }
                    if (modelFilesPresent(model)) {
                        Text(
                            "File validation: passed at import · ${formatMb(modelSizeBytes(model))} on disk" +
                                if (model.manifest.engine == TtsEngineType.DHVAANI) " · pinned v1.1 files present" else "",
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
                    Text(if (model.manifest.requiresReferenceTranscript) "Reference audio of 3–10 s and exact transcript required" else "Reference audio of 3–10 s required · transcript not required", color = if (model.manifest.requiresReferenceTranscript) SynaColors.Warning else SynaColors.Success, style = MaterialTheme.typography.labelSmall)
                    model.manifest.notes?.let { Text(it, color = SynaColors.Muted, style = MaterialTheme.typography.bodySmall) }
                    memoryWarning(memory, model.manifest, lowMemoryMode)?.let {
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
                Text("Every model ZIP must contain syna-model.json at its root; a manifest only inside a nested folder is rejected. PocketTTS stores seven ONNX/JSON files and uses reference audio only. DhVaani stores the six pinned v1.1 MNN/asset files plus optional model.json conversion metadata, requires 24 kHz mono PCM16 reference audio of 3–10 s and a non-empty exact transcript, and rejects v1.0 conversions. Packages are rejected for path traversal, duplicate entries, excessive size, missing files, invalid manifests or declared SHA-256 mismatches. Installing requires at least 512 MB free internal storage. Do not place model weights in Git.", color = SynaColors.Muted, style = MaterialTheme.typography.bodySmall)
                Text("License note: PocketTTS archive contains a CC-BY-4.0 LICENSE and README; commercial redistribution has not been independently cleared. DhVaani-0.5 upstream weights are CC-BY-NC-4.0 non-commercial and experimental only. Review THIRD_PARTY_NOTICES.md and MODEL_LICENSES.md before distribution.", color = SynaColors.Warning, style = MaterialTheme.typography.labelSmall)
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
                    Text("At least 512 MB free internal storage is required before installing. The SD card is only the import source; model files are copied into app-private internal storage and never uploaded.", color = SynaColors.Muted, style = MaterialTheme.typography.bodySmall)
                    Text("Import re-checks ZIP safety, required files, pinned metadata and declared SHA-256 values.", color = SynaColors.Muted, style = MaterialTheme.typography.bodySmall)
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
    memory.lowRamDevice -> "Android classifies this as a low-RAM device. Use two CPU threads or fewer, keep low-memory mode on, and use short scripts."
    memory.availableRamMb < 512 -> "Only ${memory.availableRamMb} MB RAM is currently free. Close other apps before loading a model."
    else -> null
}

private fun memoryWarning(memory: DeviceMemorySnapshot, manifest: ModelManifest, lowMemoryMode: Boolean): String? {
    memoryWarning(memory)?.let { return it }
    manifest.minimumRamMb?.let { minimum ->
        if (memory.totalRamMb < minimum) {
            return "This model declares $minimum MB minimum RAM; the device reports ${memory.totalRamMb} MB."
        }
    }
    val estimate = EngineMemoryEstimator.estimatedPeakMb(manifest, 0L, lowMemoryMode)
    if (manifest.engine == TtsEngineType.DHVAANI) {
        if (memory.availableRamMb < estimate) {
            return "DhVaani planning estimate is ~$estimate MB peak RSS (upstream Linux x86 reference for a 4 s utterance; lowMemory=$lowMemoryMode). " +
                "This device reports ${memory.availableRamMb} MB free. This is not an Android measurement; close other apps and keep scripts short."
        }
        if (estimate > memory.totalRamMb) {
            return "Estimated DhVaani working set (~$estimate MB) exceeds this device's reported ${memory.totalRamMb} MB RAM. Loading may fail."
        }
    } else if (memory.availableRamMb < 512) {
        return "Only ${memory.availableRamMb} MB RAM is currently free. Close other apps before loading the model."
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

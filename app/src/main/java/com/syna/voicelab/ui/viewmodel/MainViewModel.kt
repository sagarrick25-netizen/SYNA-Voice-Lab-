package com.syna.voicelab.ui.viewmodel

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.syna.voicelab.app.SynaApplication
import com.syna.voicelab.core.audio.WaveFile
import com.syna.voicelab.core.model.ModelImportPreview
import com.syna.voicelab.data.db.GenerationEntity
import com.syna.voicelab.data.db.PronunciationRuleEntity
import com.syna.voicelab.domain.model.AppLanguageRoute
import com.syna.voicelab.domain.model.GeneratedSpeech
import com.syna.voicelab.domain.model.GenerationRequest
import com.syna.voicelab.domain.model.InstalledModel
import com.syna.voicelab.domain.model.LanguageRouting
import com.syna.voicelab.domain.model.TtsEngineType
import com.syna.voicelab.domain.model.VoiceProfile
import com.syna.voicelab.domain.usecase.PronunciationReplacement
import com.syna.voicelab.domain.usecase.TextProcessing
import com.syna.voicelab.engine.DeviceMemorySnapshot
import java.io.File
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val container = (application as SynaApplication).container
    val profiles = container.repository.observeProfiles().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val models = container.repository.observeModels().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val history = container.repository.observeHistory().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val rules = container.repository.observeRules().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val settings = container.settings.settings.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), com.syna.voicelab.core.storage.AppSettings())
    val engineStatus = container.engine.status

    private val _generated = MutableStateFlow<GeneratedSpeech?>(null)
    val generated: StateFlow<GeneratedSpeech?> = _generated.asStateFlow()
    private val _busy = MutableStateFlow(false)
    val busy: StateFlow<Boolean> = _busy.asStateFlow()
    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()
    private val _error = MutableStateFlow<String?>(null)
    val error: StateFlow<String?> = _error.asStateFlow()
    private val _progress = MutableStateFlow<String?>(null)
    val progress: StateFlow<String?> = _progress.asStateFlow()
    private val _diagnostics = MutableStateFlow("")
    val diagnostics: StateFlow<String> = _diagnostics.asStateFlow()
    private val _recording = MutableStateFlow(false)
    val recording: StateFlow<Boolean> = _recording.asStateFlow()
    private val _recordedUri = MutableStateFlow<Uri?>(null)
    val recordedUri: StateFlow<Uri?> = _recordedUri.asStateFlow()
    private val _selectedVoiceId = MutableStateFlow<String?>(null)
    val selectedVoiceId: StateFlow<String?> = _selectedVoiceId.asStateFlow()
    private val _selectedLanguage = MutableStateFlow("en")
    val selectedLanguage: StateFlow<String> = _selectedLanguage.asStateFlow()
    private val _hinglishOptIn = MutableStateFlow(false)
    val hinglishOptIn: StateFlow<Boolean> = _hinglishOptIn.asStateFlow()
    private val _speed = MutableStateFlow(1f)
    val speed: StateFlow<Float> = _speed.asStateFlow()
    private val _importPreview = MutableStateFlow<ModelImportPreview?>(null)
    val importPreview: StateFlow<ModelImportPreview?> = _importPreview.asStateFlow()
    private val _memory = MutableStateFlow(container.memoryGuard.snapshot())
    val memory: StateFlow<DeviceMemorySnapshot> = _memory.asStateFlow()
    private var pendingImportUri: Uri? = null
    private var currentJob: Job? = null

    init {
        viewModelScope.launch {
            container.settings.settings.collect { stored ->
                _selectedVoiceId.value = stored.activeVoiceId
                val route = LanguageRouting.routeFor(stored.appLanguage)
                if (route != null && !_busy.value) _selectedLanguage.value = route.code
            }
        }
    }

    fun selectVoice(id: String?) { _selectedVoiceId.value = id; viewModelScope.launch { container.settings.setActiveVoiceId(id) } }
    fun consumeRecordedUri() { _recordedUri.value = null }
    fun startRecording() = launchOperation("Starting microphone recording…") {
        withContext(Dispatchers.IO) { container.voiceRecorder.start() }
        _recording.value = true
        _message.value = "Recording started. Keep the sample clear and stop within 10 seconds."
    }
    fun stopRecording() = launchOperation("Finalizing recording…") {
        _recordedUri.value = withContext(Dispatchers.IO) { container.voiceRecorder.stop() }
        _recording.value = false
        _message.value = "Recording ready. Confirm consent and save it as a profile."
    }
    fun selectLanguage(code: String) {
        val route = LanguageRouting.routeFor(code) ?: return
        _selectedLanguage.value = route.code
        if (route != AppLanguageRoute.HINGLISH) _hinglishOptIn.value = false
        viewModelScope.launch { container.settings.setLanguage(route.code) }
    }
    fun setHinglishOptIn(enabled: Boolean) { _hinglishOptIn.value = enabled }
    fun setSpeed(value: Float) { _speed.value = value.coerceIn(0.7f, 1.4f); container.player.setSpeed(_speed.value) }
    fun dismissMessage() { _message.value = null; _error.value = null }
    fun cancelOperation() {
        currentJob?.cancel()
        _message.value = "Cancelling current operation…"
    }

    fun inspectModel(uri: Uri) {
        viewModelScope.launch {
            if (_busy.value) return@launch
            _busy.value = true
            _error.value = null
            try {
                val preview = withContext(Dispatchers.IO) { container.modelInstaller.preview(uri) }
                pendingImportUri = uri
                _importPreview.value = preview
                _memory.value = container.memoryGuard.snapshot()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Throwable) {
                container.diagnostics.record("MODEL", error.message ?: "Model package inspection failed", error)
                _error.value = error.message ?: "Unable to inspect the selected model package."
            } finally {
                _busy.value = false
            }
        }
    }

    fun confirmImport() {
        val uri = pendingImportUri
        pendingImportUri = null
        _importPreview.value = null
        if (uri != null) importModel(uri)
    }

    fun cancelImport() {
        pendingImportUri = null
        _importPreview.value = null
    }

    fun importModel(uri: Uri) = launchOperation("Importing and validating model package…") {
        _importPreview.value = null
        val model = withContext(Dispatchers.IO) { container.modelInstaller.install(uri) }
        container.repository.saveModel(model)
        if (container.repository.activeModel() == null) container.repository.activateModel(model.manifest.id)
        _memory.value = container.memoryGuard.snapshot()
        _message.value = "${model.manifest.displayName} installed and file-validated locally."
    }

    fun activateModel(model: InstalledModel) = launchOperation("Activating model…") {
        withContext(Dispatchers.IO) { container.engine.unload() }
        container.repository.activateModel(model.manifest.id)
        _message.value = "${model.manifest.displayName} is now active."
    }

    fun deleteModel(model: InstalledModel) = launchOperation("Removing model…") {
        if (model.isActive) {
            withContext(Dispatchers.IO) { container.engine.unload() }
            _generated.value = null
            container.player.stop()
        }
        container.repository.deleteModel(model.manifest.id)
        withContext(Dispatchers.IO) { File(model.directoryPath).deleteRecursively() }
        if (model.isActive) models.value.firstOrNull { it.manifest.id != model.manifest.id }?.let { container.repository.activateModel(it.manifest.id) }
        _message.value = "Model removed from this device."
    }

    fun importVoice(uri: Uri, name: String, transcript: String, consentConfirmed: Boolean) = launchOperation("Processing reference audio…") {
        val route = LanguageRouting.routeFor(_selectedLanguage.value)
            ?: error("Choose a supported language before importing a voice sample.")
        val model = LanguageRouting.resolveModel(models.value, route.code)
        val profile = withContext(Dispatchers.IO) {
            container.voiceSamples.import(
                uri = uri,
                displayName = name,
                languageCode = route.code,
                transcript = transcript,
                consentConfirmed = consentConfirmed,
                ttsEngine = route.engine,
                modelVersion = model?.manifest?.modelVersion,
            )
        }
        container.repository.saveProfile(profile)
        _selectedVoiceId.value = profile.id
        container.settings.setActiveVoiceId(profile.id)
        _message.value = "Voice profile '${profile.displayName}' saved privately on this device for ${LanguageRouting.engineLabel(route)}."
    }

    fun renameVoice(profile: VoiceProfile, newName: String) = launchOperation("Renaming voice profile…") {
        require(newName.isNotBlank()) { "Enter a profile name." }
        container.repository.renameProfile(profile.id, newName.trim())
        _message.value = "Voice profile renamed."
    }

    fun deleteVoice(profile: VoiceProfile) = launchOperation("Deleting voice profile…") {
        val derivedOutputs = container.repository.historyForProfile(profile.id)
        withContext(Dispatchers.IO) { derivedOutputs.forEach { File(it.outputPath).delete() }; container.voiceSamples.delete(profile) }
        container.repository.deleteHistoryForProfile(profile.id)
        container.repository.deleteProfile(profile.id)
        if (_selectedVoiceId.value == profile.id) {
            _selectedVoiceId.value = null
            container.settings.setActiveVoiceId(null)
        }
        _generated.value = null
        container.player.stop()
        _message.value = "Voice profile and its local sample files were deleted."
    }

    fun generate(text: String, referenceTranscript: String) = launchOperation("Generating locally…") {
        _memory.value = container.memoryGuard.snapshot()
        val route = LanguageRouting.routeFor(_selectedLanguage.value)
            ?: error("Choose English, Hindi, Bengali or explicit experimental Hinglish.")
        if (route == AppLanguageRoute.HINGLISH && !_hinglishOptIn.value) {
            error("Hinglish is experimental and not natively supported. Enable the explicit Hinglish opt-in before generating.")
        }
        // Never silently fall back to a model for a different engine or language.
        val model = LanguageRouting.resolveModel(models.value, route.code)
            ?: error(LanguageRouting.missingModelMessage(route.code))
        val compatibleProfiles = LanguageRouting.profilesFor(profiles.value, route.code)
        val voice = compatibleProfiles.firstOrNull { it.id == _selectedVoiceId.value }
            ?: compatibleProfiles.firstOrNull()
            ?: error("Import and validate a ${route.shortLabel} voice profile in Voice Studio first.")

        val normalized = if (route == AppLanguageRoute.HINGLISH) {
            TextProcessing.normalizeHinglish(text)
        } else {
            TextProcessing.normalize(text)
        }
        require(normalized.isNotBlank()) { "Enter text before generating speech." }
        val applicableRules = rules.value
            .filter { it.enabled && LanguageRouting.ruleLanguageMatches(it.languageCode, route.code) }
            .map {
                PronunciationReplacement(
                    source = it.source,
                    replacement = it.replacement,
                    enabled = it.enabled,
                    caseInsensitive = it.caseInsensitive,
                    languageCode = it.languageCode,
                )
            }
        val spokenText = TextProcessing.applyPronunciationRules(normalized, applicableRules, route.code)
        require(spokenText.isNotBlank()) {
            "The script became empty after pronunciation rules. Check the saved rules for this language."
        }
        val requiresTranscript = model.manifest.requiresReferenceTranscript || route.engine == TtsEngineType.DHVAANI
        val transcript = referenceTranscript.trim().takeIf { it.isNotEmpty() }
            ?: voice.transcript?.trim()?.takeIf { it.isNotEmpty() }
        if (requiresTranscript) {
            require(transcript != null) {
                "${LanguageRouting.engineLabel(route)} requires the exact non-empty transcript of the reference audio."
            }
        }
        _progress.value = "Preparing local engine…"
        val speech = container.engine.generate(
            GenerationRequest(
                text = spokenText,
                languageCode = route.code,
                model = model,
                voice = voice,
                referenceTranscript = transcript,
                // Playback speed is applied by PcmAudioPlayer; generation stays at 1.0x
                // so the saved WAV and history are independent of the playback slider.
                speed = 1.0f,
                threadCount = settings.value.inferenceThreads,
                experimentalHinglish = route == AppLanguageRoute.HINGLISH && _hinglishOptIn.value,
                numSteps = if (route.engine == TtsEngineType.DHVAANI) settings.value.dhvaaniSteps else null,
                lowMemoryMode = settings.value.lowMemoryMode,
            ),
            onProgress = { progress -> _progress.value = progress },
        )
        _generated.value = speech
        val id = UUID.randomUUID().toString()
        if (settings.value.autoSaveHistory) {
            val output = File(getApplication<Application>().filesDir, "generated_audio/$id.wav").apply { parentFile?.mkdirs() }
            withContext(Dispatchers.IO) { output.writeBytes(WaveFile.writePcm16(speech.samples, speech.sampleRateHz)) }
            container.repository.saveHistory(
                GenerationEntity(id, text, spokenText, route.code, model.manifest.id, voice.id, output.absolutePath, speech.durationMs, System.currentTimeMillis()),
            )
        }
        _message.value = "Generation complete with ${LanguageRouting.engineLabel(route)}. Audio remains on this device."
    }

    fun unloadEngine() = launchOperation("Unloading engine…") {
        withContext(Dispatchers.IO) { container.engine.unload() }
        _message.value = "Engine unloaded. Installed models and voice profiles remain on this device."
    }

    fun playGenerated() { _generated.value?.let { runCatching { container.player.play(it, _speed.value) }.onFailure { error -> _error.value = error.message } } }
    fun pausePlayback() { container.player.pause() }
    fun resumePlayback() { container.player.resume() }
    fun stopPlayback() { container.player.stop() }

    fun exportGenerated(uri: Uri) = launchOperation("Exporting WAV…") {
        val speech = _generated.value ?: error("Generate audio before exporting.")
        withContext(Dispatchers.IO) {
            getApplication<Application>().contentResolver.openOutputStream(uri)?.use { it.write(WaveFile.writePcm16(speech.samples, speech.sampleRateHz)) }
                ?: error("Unable to open the selected export destination.")
        }
        _message.value = "WAV exported to the destination you selected."
    }

    fun addPronunciationRule(language: String, source: String, replacement: String) = launchOperation("Saving pronunciation rule…") {
        require(source.isNotBlank() && replacement.isNotBlank()) { "Both the original phrase and pronunciation are required." }
        val canonicalLanguage = LanguageRouting.canonicalLanguageTag(language)
        require(LanguageRouting.routeFor(canonicalLanguage) != null) {
            "Use a supported language tag: en, en-US, hi, hi-IN, bn, bn-IN or hinglish."
        }
        container.repository.saveRule(
            PronunciationRuleEntity(
                id = UUID.randomUUID().toString(),
                languageCode = canonicalLanguage,
                source = source.trim(),
                replacement = replacement.trim(),
                enabled = true,
                caseInsensitive = true,
            ),
        )
        _message.value = "Pronunciation rule saved for $canonicalLanguage."
    }

    fun togglePronunciationRule(rule: PronunciationRuleEntity, enabled: Boolean) = launchOperation("Updating rule…") {
        container.repository.saveRule(rule.copy(enabled = enabled))
    }

    fun deletePronunciationRule(rule: PronunciationRuleEntity) = launchOperation("Deleting rule…") { container.repository.deleteRule(rule.id) }

    fun setHaptics(enabled: Boolean) = viewModelScope.launch { container.settings.setHaptics(enabled) }
    fun setAutoSaveHistory(enabled: Boolean) = viewModelScope.launch { container.settings.setAutoSaveHistory(enabled) }
    fun setReduceMotion(enabled: Boolean) = viewModelScope.launch { container.settings.setReduceMotion(enabled) }
    fun setInferenceThreads(count: Int) = viewModelScope.launch {
        container.settings.setInferenceThreads(count)
        _message.value = "CPU thread count set to ${count.coerceIn(1, 4)}. The engine reloads on the next generation."
    }
    fun setLowMemoryMode(enabled: Boolean) = viewModelScope.launch {
        container.settings.setLowMemoryMode(enabled)
        _memory.value = container.memoryGuard.snapshot()
        _message.value = if (enabled) "Low-memory DhVaani mode enabled; the engine reloads on the next generation."
            else "Standard-memory DhVaani mode enabled; more RAM is required and the engine reloads on the next generation."
    }
    fun setDhvaaniSteps(steps: Int) = viewModelScope.launch {
        container.settings.setDhvaaniSteps(steps)
        _message.value = "DhVaani inference steps set to ${steps.coerceIn(1, 50)}."
    }

    fun loadDiagnostics() { _diagnostics.value = container.diagnostics.readRecent().ifBlank { "No diagnostic events recorded." } }
    fun clearDiagnostics() { container.diagnostics.clear(); loadDiagnostics(); _message.value = "Diagnostic log cleared." }

    fun clearHistory() = launchOperation("Clearing local history…") {
        history.value.forEach { row -> withContext(Dispatchers.IO) { File(row.outputPath).delete() } }
        container.repository.clearHistory()
        _message.value = "Generation history and its local audio files were cleared."
    }

    fun clearCache() = launchOperation("Clearing temporary files…") {
        val cache = File(getApplication<Application>().cacheDir, "syna")
        withContext(Dispatchers.IO) { cache.deleteRecursively() }
        _message.value = "Temporary cache cleared."
    }

    private fun launchOperation(message: String, block: suspend () -> Unit) {
        if (_busy.value) return
        _busy.value = true
        _message.value = message
        _error.value = null
        currentJob = viewModelScope.launch {
            try {
                block()
            } catch (cancelled: CancellationException) {
                _message.value = "Operation cancelled. The engine was left in a safe state."
                throw cancelled
            } catch (outOfMemory: OutOfMemoryError) {
                _memory.value = container.memoryGuard.snapshot()
                container.diagnostics.record("MEMORY", "Out of memory during operation", outOfMemory)
                _error.value = "Not enough memory. Close other apps, lower the CPU thread count, keep low-memory mode on, and retry with a short sentence."
                withContext(Dispatchers.IO) { runCatching { container.engine.unload() } }
            } catch (error: Throwable) {
                container.diagnostics.record("APP", error.message ?: "Operation failed", error)
                _error.value = error.message ?: "The operation failed."
            } finally {
                _progress.value = null
                _busy.value = false
                currentJob = null
            }
        }
    }

    override fun onCleared() {
        container.player.stop()
        container.voiceRecorder.cancel()
        // Do not block the main thread waiting for a long native synthesis.
        container.applicationScope.launch {
            runCatching { container.engine.unload() }
        }
        super.onCleared()
    }
}

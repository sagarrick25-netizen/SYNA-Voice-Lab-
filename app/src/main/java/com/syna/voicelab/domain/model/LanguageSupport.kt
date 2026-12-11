package com.syna.voicelab.domain.model

/** Model capabilities are authoritative. The app must not infer TTS support from UI locale. */
object LanguageSupport {
    fun canGenerate(manifest: ModelManifest, requestedLanguage: String): Boolean =
        manifest.supportedLanguages.any { it.equals(requestedLanguage, ignoreCase = true) }

    fun validateRequest(manifest: ModelManifest, languageCode: String, transcript: String?): String? {
        if (!canGenerate(manifest, languageCode)) {
            return "${manifest.displayName} does not declare support for '$languageCode'."
        }
        if (manifest.requiresReferenceTranscript && transcript.isNullOrBlank()) {
            return "This model requires the exact transcript of the reference audio."
        }
        return null
    }
}

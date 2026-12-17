package com.syna.voicelab.domain.model

/** Model capabilities are authoritative. The app must not infer TTS support from UI locale. */
object LanguageSupport {
    fun canGenerate(manifest: ModelManifest, requestedLanguage: String): Boolean {
        val requested = LanguageRouting.canonicalLanguageTag(requestedLanguage)
        return manifest.supportedLanguages.any {
            val declared = LanguageRouting.canonicalLanguageTag(it)
            declared == requested ||
                (!LanguageRouting.isHinglishTag(declared) &&
                    !LanguageRouting.isHinglishTag(requested) &&
                    declared.substringBefore('-') == requested.substringBefore('-'))
        }
    }

    fun validateRequest(
        manifest: ModelManifest,
        languageCode: String,
        transcript: String?,
        experimentalHinglish: Boolean = false,
    ): String? {
        LanguageRouting.validateEngineRequest(manifest, languageCode, experimentalHinglish)?.let { return it }
        val isExplicitHinglish = LanguageRouting.routeFor(languageCode) == AppLanguageRoute.HINGLISH &&
            experimentalHinglish && manifest.engine == TtsEngineType.DHVAANI
        if (!isExplicitHinglish && !canGenerate(manifest, languageCode)) {
            return "${manifest.displayName} does not declare support for '$languageCode'."
        }
        if (manifest.requiresReferenceTranscript && transcript.isNullOrBlank()) {
            return "This model requires the exact non-empty transcript of the reference audio."
        }
        return null
    }
}

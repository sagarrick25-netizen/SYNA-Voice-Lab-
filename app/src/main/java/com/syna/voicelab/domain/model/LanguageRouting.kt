package com.syna.voicelab.domain.model

import java.text.Normalizer
import java.util.Locale

/**
 * Single source of truth for the app's hybrid language → engine routes.
 *
 * The selector is always a manual override: the app never guesses a language
 * from the script and never silently falls back to a different engine.
 */
enum class AppLanguageRoute(
    val code: String,
    val shortLabel: String,
    val engine: TtsEngineType,
    val experimental: Boolean,
) {
    ENGLISH("en", "English", TtsEngineType.POCKET, experimental = false),
    HINDI("hi", "Hindi", TtsEngineType.DHVAANI, experimental = false),
    BENGALI("bn", "Bengali", TtsEngineType.DHVAANI, experimental = false),
    HINGLISH("hinglish", "Hinglish", TtsEngineType.DHVAANI, experimental = true),
}

object LanguageRouting {
    const val LABEL_ENGLISH = "PocketTTS — English"
    const val LABEL_DHVAANI = "DhVaani — Hindi / Bengali (Experimental)"
    const val LABEL_HINGLISH = "Hinglish — Experimental"

    val routes: List<AppLanguageRoute> = AppLanguageRoute.entries

    fun canonicalLanguageTag(value: String): String =
        Normalizer.normalize(value.trim(), Normalizer.Form.NFC)
            .replace('_', '-')
            .lowercase(Locale.ROOT)

    fun isHinglishTag(value: String): Boolean {
        val canonical = canonicalLanguageTag(value)
        return canonical == "hinglish" || canonical == "hi-en" || canonical == "hien"
    }

    fun routeFor(code: String): AppLanguageRoute? {
        val canonical = canonicalLanguageTag(code)
        if (isHinglishTag(canonical)) return AppLanguageRoute.HINGLISH
        routes.firstOrNull { it.code == canonical }?.let { return it }
        // Language variants such as en-US, hi-IN and bn-IN keep the same route.
        return when (canonical.substringBefore('-')) {
            "en" -> AppLanguageRoute.ENGLISH
            "hi" -> AppLanguageRoute.HINDI
            "bn" -> AppLanguageRoute.BENGALI
            else -> null
        }
    }

    fun engineLabel(route: AppLanguageRoute): String = when (route) {
        AppLanguageRoute.ENGLISH -> LABEL_ENGLISH
        AppLanguageRoute.HINDI, AppLanguageRoute.BENGALI -> LABEL_DHVAANI
        AppLanguageRoute.HINGLISH -> LABEL_HINGLISH
    }

    fun engineLabelForCode(code: String): String =
        routeFor(code)?.let(::engineLabel) ?: "Unsupported language"

    fun requiresReferenceTranscript(code: String): Boolean {
        val route = routeFor(code)
        if (route != null) {
            return route.engine == TtsEngineType.DHVAANI || route == AppLanguageRoute.HINGLISH
        }
        val tag = canonicalLanguageTag(code)
        return isHinglishTag(tag) || tag.substringBefore('-') in setOf("hi", "bn")
    }

    fun referenceDurationRangeMs(code: String): LongRange = 3_000L..10_000L

    /** Resolve an installed model for the manually selected language without cross-engine fallback. */
    fun resolveModel(models: List<InstalledModel>, languageCode: String): InstalledModel? {
        val route = routeFor(languageCode) ?: return null
        val matching = models.filter { model ->
            val manifest = model.manifest
            when (route) {
                AppLanguageRoute.ENGLISH ->
                    manifest.engine == TtsEngineType.POCKET &&
                        manifest.supportedLanguages.any { canonicalLanguageTag(it).substringBefore('-') == "en" }
                AppLanguageRoute.HINDI ->
                    manifest.engine == TtsEngineType.DHVAANI &&
                        manifest.supportedLanguages.any { canonicalLanguageTag(it).substringBefore('-') == "hi" }
                AppLanguageRoute.BENGALI ->
                    manifest.engine == TtsEngineType.DHVAANI &&
                        manifest.supportedLanguages.any { canonicalLanguageTag(it).substringBefore('-') == "bn" }
                AppLanguageRoute.HINGLISH ->
                    manifest.engine == TtsEngineType.DHVAANI
            }
        }
        return matching.firstOrNull { it.isActive } ?: matching.firstOrNull()
    }

    fun missingModelMessage(languageCode: String): String = when (routeFor(languageCode)) {
        AppLanguageRoute.ENGLISH ->
            "English routes to PocketTTS. Import and validate the English PocketTTS package in Model Center."
        AppLanguageRoute.HINDI ->
            "Hindi routes to DhVaani. Import and validate a DhVaani package that declares Hindi support in Model Center."
        AppLanguageRoute.BENGALI ->
            "Bengali routes to DhVaani. Import and validate a DhVaani package that declares Bengali support in Model Center."
        AppLanguageRoute.HINGLISH ->
            "Experimental Hinglish uses DhVaani. Import and validate a DhVaani package in Model Center; Hinglish is not natively supported."
        null -> "Unsupported language selection. Choose English, Hindi, Bengali or the explicit experimental Hinglish mode."
    }

    fun profileMatches(profile: VoiceProfile, languageCode: String): Boolean {
        val route = routeFor(languageCode) ?: return false
        val profileTag = canonicalLanguageTag(profile.languageCode)
        val engineMatches = profile.ttsEngine == null || profile.ttsEngine == route.engine
        if (!engineMatches) return false
        return when (route) {
            AppLanguageRoute.ENGLISH -> profileTag.substringBefore('-') == "en"
            AppLanguageRoute.HINDI -> profileTag.substringBefore('-') == "hi" && !isHinglishTag(profileTag)
            AppLanguageRoute.BENGALI -> profileTag.substringBefore('-') == "bn"
            AppLanguageRoute.HINGLISH -> isHinglishTag(profileTag)
        }
    }

    fun profilesFor(profiles: List<VoiceProfile>, languageCode: String): List<VoiceProfile> =
        profiles.filter { profileMatches(it, languageCode) }

    /**
     * Validates that the selected engine is allowed for the selected language.
     * Hinglish is accepted only for explicit experimental requests against DhVaani.
     */
    fun validateEngineRequest(
        manifest: ModelManifest,
        languageCode: String,
        experimentalHinglish: Boolean,
    ): String? {
        val route = routeFor(languageCode)
        if (route == null) {
            if (experimentalHinglish && isHinglishTag(languageCode) && manifest.engine == TtsEngineType.DHVAANI) {
                return null
            }
            return "Unsupported language '$languageCode'. Choose English, Hindi, Bengali or explicit experimental Hinglish."
        }
        if (route == AppLanguageRoute.HINGLISH) {
            if (!experimentalHinglish) {
                return "Hinglish is experimental and requires explicit opt-in. It is not natively supported by any bundled engine."
            }
            if (manifest.engine != TtsEngineType.DHVAANI) {
                return "Experimental Hinglish uses DhVaani only; it will not be routed to ${manifest.displayName}."
            }
            return null
        }
        if (manifest.engine != route.engine) {
            return "${route.shortLabel} routes to ${engineLabel(route)}, not ${manifest.displayName}. " +
                "Select a compatible model instead of silently switching engines."
        }
        if (!LanguageSupport.canGenerate(manifest, languageCode)) {
            return "${manifest.displayName} does not declare support for '$languageCode'."
        }
        return null
    }

    /** Pronunciation rules match normalized language variants such as en/en-US, hi/hi-IN, bn/bn-IN. */
    fun ruleLanguageMatches(ruleLanguage: String, targetLanguage: String?): Boolean {
        if (ruleLanguage.isBlank()) return true
        if (targetLanguage.isNullOrBlank()) return true
        val rule = canonicalLanguageTag(ruleLanguage)
        val target = canonicalLanguageTag(targetLanguage)
        if (rule == target) return true
        if (isHinglishTag(target)) return isHinglishTag(rule) || rule.substringBefore('-') in setOf("en", "hi")
        if (isHinglishTag(rule)) return false
        val ruleBase = rule.substringBefore('-')
        val targetBase = target.substringBefore('-')
        return ruleBase == targetBase
    }
}

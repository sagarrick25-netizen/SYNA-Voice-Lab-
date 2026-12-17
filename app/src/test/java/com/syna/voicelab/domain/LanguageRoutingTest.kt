package com.syna.voicelab.domain

import com.syna.voicelab.core.model.DhvaaniModelSpec
import com.syna.voicelab.domain.model.AppLanguageRoute
import com.syna.voicelab.domain.model.InstalledModel
import com.syna.voicelab.domain.model.LanguageRouting
import com.syna.voicelab.domain.model.ModelFiles
import com.syna.voicelab.domain.model.ModelManifest
import com.syna.voicelab.domain.model.TtsEngineType
import com.syna.voicelab.domain.model.VoiceProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LanguageRoutingTest {
    @Test fun canonicalizesLanguageTagsAndVariants() {
        assertEquals("en-us", LanguageRouting.canonicalLanguageTag(" EN_us "))
        assertEquals("hi-in", LanguageRouting.canonicalLanguageTag("hi_IN"))
        assertEquals(AppLanguageRoute.ENGLISH, LanguageRouting.routeFor("en"))
        assertEquals(AppLanguageRoute.ENGLISH, LanguageRouting.routeFor("en-US"))
        assertEquals(AppLanguageRoute.HINDI, LanguageRouting.routeFor("hi"))
        assertEquals(AppLanguageRoute.HINDI, LanguageRouting.routeFor("hi-IN"))
        assertEquals(AppLanguageRoute.BENGALI, LanguageRouting.routeFor("bn"))
        assertEquals(AppLanguageRoute.BENGALI, LanguageRouting.routeFor("bn-IN"))
        assertEquals(AppLanguageRoute.HINGLISH, LanguageRouting.routeFor("hinglish"))
        assertEquals(AppLanguageRoute.HINGLISH, LanguageRouting.routeFor("hi-en"))
        assertNull(LanguageRouting.routeFor("ta"))
        assertNull(LanguageRouting.routeFor("fr-FR"))
    }

    @Test fun requiresExactTranscriptForDhvaaniAndHinglishOnly() {
        assertFalse(LanguageRouting.requiresReferenceTranscript("en"))
        assertTrue(LanguageRouting.requiresReferenceTranscript("hi"))
        assertTrue(LanguageRouting.requiresReferenceTranscript("hi-IN"))
        assertTrue(LanguageRouting.requiresReferenceTranscript("bn"))
        assertTrue(LanguageRouting.requiresReferenceTranscript("hinglish"))
        assertFalse(LanguageRouting.requiresReferenceTranscript("ta"))
    }

    @Test fun labelsMatchTheDocumentedUiCopy() {
        assertEquals("PocketTTS — English", LanguageRouting.LABEL_ENGLISH)
        assertEquals("DhVaani — Hindi / Bengali (Experimental)", LanguageRouting.LABEL_DHVAANI)
        assertEquals("Hinglish — Experimental", LanguageRouting.LABEL_HINGLISH)
        assertEquals(LanguageRouting.LABEL_ENGLISH, LanguageRouting.engineLabel(AppLanguageRoute.ENGLISH))
        assertEquals(LanguageRouting.LABEL_DHVAANI, LanguageRouting.engineLabel(AppLanguageRoute.HINDI))
        assertEquals(LanguageRouting.LABEL_DHVAANI, LanguageRouting.engineLabel(AppLanguageRoute.BENGALI))
        assertEquals(LanguageRouting.LABEL_HINGLISH, LanguageRouting.engineLabel(AppLanguageRoute.HINGLISH))
        assertEquals(LanguageRouting.LABEL_DHVAANI, LanguageRouting.engineLabelForCode("hi-IN"))
        assertEquals(LanguageRouting.LABEL_ENGLISH, LanguageRouting.engineLabelForCode("en-US"))
        assertEquals("Unsupported language", LanguageRouting.engineLabelForCode("ta"))
    }

    @Test fun routesEnglishOnlyToPocketAndHindiBengaliToDhvaaniWithoutSilentFallback() {
        val pocket = pocketManifest()
        val dhvaani = dhvaaniManifest()

        assertNull(LanguageRouting.validateEngineRequest(pocket, "en", experimentalHinglish = false))
        assertNull(LanguageRouting.validateEngineRequest(dhvaani, "hi", experimentalHinglish = false))
        assertNull(LanguageRouting.validateEngineRequest(dhvaani, "hi-IN", experimentalHinglish = false))
        assertNull(LanguageRouting.validateEngineRequest(dhvaani, "bn", experimentalHinglish = false))

        assertTrue(
            LanguageRouting.validateEngineRequest(dhvaani, "en", experimentalHinglish = false)
                .orEmpty().contains("routes to"),
        )
        assertTrue(
            LanguageRouting.validateEngineRequest(pocket, "hi", experimentalHinglish = false)
                .orEmpty().contains("routes to"),
        )
        assertTrue(
            LanguageRouting.validateEngineRequest(pocket, "bn", experimentalHinglish = false)
                .orEmpty().contains("routes to"),
        )
        assertTrue(
            LanguageRouting.validateEngineRequest(pocket, "ta", experimentalHinglish = false)
                .orEmpty().contains("Unsupported language"),
        )
    }

    @Test fun hinglishRequiresExplicitOptInAndNeverRoutesToPocket() {
        val pocket = pocketManifest()
        val dhvaani = dhvaaniManifest()

        assertTrue(
            LanguageRouting.validateEngineRequest(dhvaani, "hinglish", experimentalHinglish = false)
                .orEmpty().contains("requires explicit opt-in"),
        )
        assertNull(LanguageRouting.validateEngineRequest(dhvaani, "hinglish", experimentalHinglish = true))
        assertTrue(
            LanguageRouting.validateEngineRequest(pocket, "hinglish", experimentalHinglish = true)
                .orEmpty().contains("uses DhVaani only"),
        )
    }

    @Test fun rejectsADhvaaniManifestThatDoesNotDeclareTheRequestedLanguage() {
        val onlyHindi = dhvaaniManifest().copy(supportedLanguages = listOf("hi"))
        assertNull(LanguageRouting.validateEngineRequest(onlyHindi, "hi", experimentalHinglish = false))
        assertTrue(
            LanguageRouting.validateEngineRequest(onlyHindi, "bn", experimentalHinglish = false)
                ?.contains("does not declare support") == true,
        )
    }

    @Test fun resolvesModelsStrictlyWithinTheLanguageRoute() {
        val pocket = installed("pocket", TtsEngineType.POCKET, listOf("en"))
        val dhvaani = installed("dhvaani", TtsEngineType.DHVAANI, listOf("hi", "bn"))

        assertEquals(pocket.manifest.id, LanguageRouting.resolveModel(listOf(dhvaani, pocket), "en")?.manifest?.id)
        assertEquals(pocket.manifest.id, LanguageRouting.resolveModel(listOf(dhvaani, pocket), "en-US")?.manifest?.id)
        assertEquals(dhvaani.manifest.id, LanguageRouting.resolveModel(listOf(pocket, dhvaani), "hi")?.manifest?.id)
        assertEquals(dhvaani.manifest.id, LanguageRouting.resolveModel(listOf(pocket, dhvaani), "bn-IN")?.manifest?.id)
        assertEquals(dhvaani.manifest.id, LanguageRouting.resolveModel(listOf(pocket, dhvaani), "hinglish")?.manifest?.id)
        assertNull(LanguageRouting.resolveModel(listOf(dhvaani), "en"))
        assertNull(LanguageRouting.resolveModel(listOf(pocket), "hi"))
        assertNull(LanguageRouting.resolveModel(listOf(pocket), "ta"))
    }

    @Test fun prefersTheActiveCompatibleModel() {
        val firstPocket = installed("pocket-1", TtsEngineType.POCKET, listOf("en"), active = false)
        val activePocket = installed("pocket-2", TtsEngineType.POCKET, listOf("en"), active = true)
        assertEquals(
            activePocket.manifest.id,
            LanguageRouting.resolveModel(listOf(firstPocket, activePocket), "en")?.manifest?.id,
        )
    }

    @Test fun profilesAreLanguageAndEngineSpecificAndLegacyProfilesStayLanguageScoped() {
        val pocketProfile = profile("en", TtsEngineType.POCKET)
        val dhvaaniHindi = profile("hi", TtsEngineType.DHVAANI)
        val dhvaaniBengali = profile("bn", TtsEngineType.DHVAANI)
        val legacyEnglish = profile("en", null)
        val hinglish = profile("hinglish", TtsEngineType.DHVAANI)

        assertTrue(LanguageRouting.profileMatches(pocketProfile, "en-US"))
        assertFalse(LanguageRouting.profileMatches(pocketProfile, "hi"))
        assertFalse(LanguageRouting.profileMatches(dhvaaniHindi, "en"))
        assertTrue(LanguageRouting.profileMatches(dhvaaniHindi, "hi-IN"))
        assertTrue(LanguageRouting.profileMatches(dhvaaniBengali, "bn-IN"))
        assertTrue(LanguageRouting.profileMatches(legacyEnglish, "en"))
        assertFalse(LanguageRouting.profileMatches(legacyEnglish, "hi"))
        assertTrue(LanguageRouting.profileMatches(hinglish, "hinglish"))
        assertFalse(LanguageRouting.profileMatches(hinglish, "hi"))
        assertFalse(LanguageRouting.profileMatches(pocketProfile, "hinglish"))

        val profiles = listOf(pocketProfile, dhvaaniHindi, dhvaaniBengali, hinglish)
        assertEquals(listOf(pocketProfile.id), LanguageRouting.profilesFor(profiles, "en").map { it.id })
        assertEquals(listOf(dhvaaniHindi.id), LanguageRouting.profilesFor(profiles, "hi").map { it.id })
        assertEquals(listOf(dhvaaniBengali.id), LanguageRouting.profilesFor(profiles, "bn").map { it.id })
        assertEquals(listOf(hinglish.id), LanguageRouting.profilesFor(profiles, "hinglish").map { it.id })
    }

    @Test fun pronunciationRuleLanguagesFollowVariantsAndExplicitHinglish() {
        assertTrue(LanguageRouting.ruleLanguageMatches("en", "en-US"))
        assertTrue(LanguageRouting.ruleLanguageMatches("en-US", "en"))
        assertTrue(LanguageRouting.ruleLanguageMatches("hi-IN", "hi"))
        assertTrue(LanguageRouting.ruleLanguageMatches("bn", "bn-IN"))
        assertFalse(LanguageRouting.ruleLanguageMatches("en", "hi"))
        assertFalse(LanguageRouting.ruleLanguageMatches("hi", "bn"))

        assertTrue(LanguageRouting.ruleLanguageMatches("en", "hinglish"))
        assertTrue(LanguageRouting.ruleLanguageMatches("hi-IN", "hinglish"))
        assertTrue(LanguageRouting.ruleLanguageMatches("hinglish", "hinglish"))
        assertFalse(LanguageRouting.ruleLanguageMatches("bn", "hinglish"))
        assertFalse(LanguageRouting.ruleLanguageMatches("hinglish", "hi"))
        assertFalse(LanguageRouting.ruleLanguageMatches("hinglish", "en"))
    }

    private fun pocketManifest() = ModelManifest(
        id = "pocket-test",
        displayName = "PocketTTS Test",
        engine = TtsEngineType.POCKET,
        modelVersion = "int8-test",
        license = "CC-BY-4.0",
        supportedLanguages = listOf("en"),
        requiresReferenceTranscript = false,
        sampleRateHz = 24_000,
        numSteps = 5,
        files = ModelFiles(
            pocketLmFlow = "lm_flow.int8.onnx",
            pocketLmMain = "lm_main.int8.onnx",
            pocketEncoder = "encoder.onnx",
            pocketDecoder = "decoder.int8.onnx",
            pocketTextConditioner = "text_conditioner.onnx",
            pocketVocabJson = "vocab.json",
            pocketTokenScoresJson = "token_scores.json",
        ),
    )

    private fun dhvaaniManifest() = ModelManifest(
        id = "dhvaani-test",
        displayName = "DhVaani Test",
        engine = TtsEngineType.DHVAANI,
        modelVersion = DhvaaniModelSpec.PINNED_MODEL_VERSION,
        license = "CC-BY-NC-4.0",
        supportedLanguages = listOf("hi", "bn"),
        requiresReferenceTranscript = true,
        sampleRateHz = 24_000,
        numSteps = 8,
        files = ModelFiles(
            dhvaaniTextEncoder = "text_encoder_int8.mnn",
            dhvaaniFmDecoder = "fm_decoder_int8.mnn",
            dhvaaniVocoderBackbone = "vocoder_backbone.mnn",
            dhvaaniMelFb = "mel_fb.bin",
            dhvaaniVocosHead = "vocos_head.bin",
            dhvaaniTokens = "tokens.txt",
        ),
        checksums = DhvaaniModelSpec.PINNED_CHECKSUMS,
    )

    private fun installed(
        id: String,
        engine: TtsEngineType,
        languages: List<String>,
        active: Boolean = false,
    ) = InstalledModel(
        manifest = if (engine == TtsEngineType.POCKET) {
            pocketManifest().copy(id = id, supportedLanguages = languages)
        } else {
            dhvaaniManifest().copy(id = id, supportedLanguages = languages)
        },
        directoryPath = "/tmp/unused-$id",
        installedAtEpochMs = 0L,
        isActive = active,
    )

    private fun profile(language: String, engine: TtsEngineType?) = VoiceProfile(
        id = "profile-$language-${engine?.name ?: "legacy"}",
        displayName = "Test",
        samplePath = "/tmp/unused.wav",
        originalSamplePath = null,
        sampleRateHz = 24_000,
        durationMs = 4_000L,
        transcript = "transcript",
        languageCode = language,
        consentConfirmed = true,
        createdAtEpochMs = 0L,
        ttsEngine = engine,
    )
}

package com.syna.voicelab.domain

import com.syna.voicelab.domain.usecase.PronunciationReplacement
import com.syna.voicelab.domain.usecase.TextProcessing
import java.text.Normalizer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TextProcessingTest {
    @Test fun normalizesUnicodeAndWhitespaceWithoutDroppingIndicMarks() {
        assertEquals("नमस्ते दुनिया", TextProcessing.normalize("  नमस्ते\n\tदुनिया  "))
        val decomposedLatin = Normalizer.normalize("café", Normalizer.Form.NFD)
        assertEquals("café", TextProcessing.normalize(decomposedLatin))
        val bengali = "আমি বাংলায় গান গাই"
        assertEquals(bengali, TextProcessing.normalize(Normalizer.normalize(bengali, Normalizer.Form.NFD)))
        assertNotEquals(decomposedLatin, TextProcessing.normalize(decomposedLatin))
    }

    @Test fun splitsCommonLatinAndDevanagariSentenceTerminators() {
        assertEquals(
            listOf("Hello.", "How are you?", "ठीक है।"),
            TextProcessing.splitSentences("Hello. How are you? ठीक है।"),
        )
        assertEquals(
            listOf("Dr. Rao is here.", "Welcome!"),
            TextProcessing.splitSentences("Dr. Rao is here. Welcome!"),
        )
    }

    @Test fun emptyInputProducesNoSentences() {
        assertTrue(TextProcessing.splitSentences("  ").isEmpty())
        assertTrue(TextProcessing.splitForInference("  ").isEmpty())
    }

    @Test fun longerPronunciationMatchesRunBeforeShorterMatches() {
        val result = TextProcessing.applyPronunciationRules(
            "SYNA Voice Lab",
            listOf(
                PronunciationReplacement("SYNA", "Sigh-na"),
                PronunciationReplacement("SYNA Voice", "Sigh-na Voice"),
            ),
        )
        assertEquals("Sigh-na Voice Lab", result)
    }

    @Test fun replacesWholeWordsWithoutTouchingUnrelatedWords() {
        val rules = listOf(PronunciationReplacement("Hello", "Helo", languageCode = "en"))
        assertEquals("Helo, world! Helo?", TextProcessing.applyPronunciationRules("Hello, world! HELLO?", rules, "en"))
        assertEquals("Sometimes", TextProcessing.applyPronunciationRules("Sometimes", rules, "en"))
        assertEquals("HelloWorld", TextProcessing.applyPronunciationRules("HelloWorld", rules, "en"))
        assertEquals("Some", TextProcessing.applyPronunciationRules("Some", listOf(PronunciationReplacement("some", "sum")), "en"))
        assertEquals("Something", TextProcessing.applyPronunciationRules("Something", listOf(PronunciationReplacement("some", "sum")), "en"))
    }

    @Test fun caseInsensitiveEnglishDefaultsOnAndCanBeDisabledPerRule() {
        val insensitive = listOf(PronunciationReplacement("Hello", "Helo", languageCode = "en"))
        assertEquals("Helo Helo Helo", TextProcessing.applyPronunciationRules("HELLO hello Hello", insensitive, "en-US"))
        val sensitive = listOf(PronunciationReplacement("Hello", "Helo", caseInsensitive = false, languageCode = "en"))
        assertEquals("HELLO Helo Hello", TextProcessing.applyPronunciationRules("HELLO Hello Hello", sensitive, "en"))
    }

    @Test fun performsASinglePassWithNoCascadingReplacements() {
        val rules = listOf(
            PronunciationReplacement("cat", "dog"),
            PronunciationReplacement("dog", "fox"),
            PronunciationReplacement("A", "AA"),
        )
        assertEquals("dog fox", TextProcessing.applyPronunciationRules("cat dog", rules))
        assertEquals("AA", TextProcessing.applyPronunciationRules("A", rules))
        assertEquals("AA dog", TextProcessing.applyPronunciationRules("A cat", rules))
    }

    @Test fun normalizesNfdAndNfcRulesAndInputConsistently() {
        val nfdSource = Normalizer.normalize("café", Normalizer.Form.NFD)
        val nfdInput = Normalizer.normalize("café", Normalizer.Form.NFD)
        val rules = listOf(PronunciationReplacement(nfdSource, "coffee", languageCode = "en"))
        assertEquals("coffee", TextProcessing.applyPronunciationRules(nfdInput, rules, "en"))
        assertEquals("café", TextProcessing.normalize(nfdInput))
    }

    @Test fun preservesPunctuationAndSpacingAroundReplacements() {
        val rules = listOf(PronunciationReplacement("Hello", "Helo"))
        assertEquals("Helo, world! (Helo) — Helo.", TextProcessing.applyPronunciationRules("Hello, world! (Hello) — Hello.", rules))
        assertEquals("he said \"Helo\" then left.", TextProcessing.applyPronunciationRules("he said \"Hello\" then left.", rules))
    }

    @Test fun appliesDevanagariRulesAtWholeWordBoundariesAndKeepsCombiningMarks() {
        val rules = listOf(PronunciationReplacement("है", "है जी", languageCode = "hi"))
        assertEquals("वह है जी।", TextProcessing.applyPronunciationRules("वह है।", rules, "hi"))
        assertEquals("वे हैं।", TextProcessing.applyPronunciationRules("वे हैं।", rules, "hi-IN"))
        val namaste = listOf(PronunciationReplacement("नमस्ते", "नमस्ते जी", languageCode = "hi-IN"))
        assertEquals("नमस्ते जी दुनिया!", TextProcessing.applyPronunciationRules("नमस्ते दुनिया!", namaste, "hi"))
    }

    @Test fun appliesBengaliRulesAtWordBoundariesWithoutDroppingMarks() {
        val rules = listOf(PronunciationReplacement("বাংলায়", "বাংলা", languageCode = "bn"))
        assertEquals("আমি বাংলা গান গাই।", TextProcessing.applyPronunciationRules("আমি বাংলায় গান গাই।", rules, "bn-IN"))
        val inside = listOf(PronunciationReplacement("বাংলা", "Bangla", languageCode = "bn"))
        assertEquals("বাংলাদেশ", TextProcessing.applyPronunciationRules("বাংলাদেশ", inside, "bn"))
    }

    @Test fun scopesPronunciationRulesByLanguageVariant() {
        val rules = listOf(
            PronunciationReplacement("Hello", "Helo", languageCode = "en-US"),
            PronunciationReplacement("दोस्त", "दोस्त", languageCode = "hi-in"),
            PronunciationReplacement("বন্ধু", "বন্ধু", languageCode = "bn"),
        )
        assertEquals("Helo", TextProcessing.applyPronunciationRules("Hello", rules, "en"))
        assertEquals("दोस्त", TextProcessing.applyPronunciationRules("दोस्त", rules, "hi"))
        assertEquals("বন্ধু", TextProcessing.applyPronunciationRules("বন্ধু", rules, "bn-IN"))
        assertEquals("Hello", TextProcessing.applyPronunciationRules("Hello", rules, "hi"))
        assertEquals("Hello दोस्त", TextProcessing.applyPronunciationRules("Hello दोस्त", rules, "hinglish"))
        val hinglishOnly = listOf(PronunciationReplacement("Hello", "Helo", languageCode = "hinglish"))
        assertEquals("Hello", TextProcessing.applyPronunciationRules("Hello", hinglishOnly, "en"))
        assertEquals("Hello", TextProcessing.applyPronunciationRules("Hello", hinglishOnly, "hi"))
        assertEquals("Helo", TextProcessing.applyPronunciationRules("Hello", hinglishOnly, "hinglish"))
    }

    @Test fun hinglishNormalizationDoesNotTransliterate() {
        val mixed = "Hello दोस्त, कैसे हो?"
        assertEquals(mixed, TextProcessing.normalizeHinglish(mixed))
        val rules = listOf(
            PronunciationReplacement("Hello", "Helo", languageCode = "en"),
            PronunciationReplacement("दोस्त", "मित्र", languageCode = "hi"),
            PronunciationReplacement("বন্ধু", "সঙ্গী", languageCode = "bn"),
        )
        assertEquals(
            "Helo मित्र, कैसे हो?",
            TextProcessing.applyPronunciationRules(mixed, rules, "hinglish"),
        )
    }

    @Test fun splitsLongTextIntoBoundedChunksWithoutSplittingMarksFromTheirBase() {
        val long = (1..60).joinToString(" ") { "नमस्ते" }
        val chunks = TextProcessing.splitForInference("$long।")
        assertTrue(chunks.size > 1)
        assertTrue(chunks.all { it.isNotBlank() })
        assertTrue(chunks.none { it.startsWith(" ") || it.endsWith(" ") })
        assertEquals(chunks.joinToString(" "), "$long।")
        assertEquals(long.length + 1 - (chunks.size - 1), chunks.sumOf { it.length })
    }
}

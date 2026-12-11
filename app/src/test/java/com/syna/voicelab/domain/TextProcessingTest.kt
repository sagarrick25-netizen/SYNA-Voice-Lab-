package com.syna.voicelab.domain

import com.syna.voicelab.domain.usecase.PronunciationReplacement
import com.syna.voicelab.domain.usecase.TextProcessing
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TextProcessingTest {
    @Test fun normalizesUnicodeAndWhitespaceWithoutDroppingIndicMarks() {
        assertEquals("नमस्ते दुनिया", TextProcessing.normalize("  नमस्ते\n\tदुनिया  "))
    }

    @Test fun splitsCommonLatinAndDevanagariSentenceTerminators() {
        assertEquals(listOf("Hello.", "How are you?", "ठीक है।"), TextProcessing.splitSentences("Hello. How are you? ठीक है।"))
    }

    @Test fun emptyInputProducesNoSentences() {
        assertTrue(TextProcessing.splitSentences("  ").isEmpty())
    }

    @Test fun longerPronunciationMatchesRunBeforeShorterMatches() {
        val result = TextProcessing.applyPronunciationRules(
            "SYNA Voice Lab",
            listOf(PronunciationReplacement("SYNA", "Sigh-na"), PronunciationReplacement("SYNA Voice", "Sigh-na Voice")),
        )
        assertEquals("Sigh-na Voice Lab", result)
    }
}

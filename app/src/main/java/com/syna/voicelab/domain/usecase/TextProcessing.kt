package com.syna.voicelab.domain.usecase

import com.syna.voicelab.domain.model.LanguageRouting
import java.text.Normalizer

object TextProcessing {
    const val MAX_CHUNK_CHARS = 240

    /**
     * NFC-normalize and collapse horizontal/vertical whitespace without
     * dropping combining marks, ZWJ/ZWNJ or Indic script characters. Applies
     * equally to scripts, rules and replacements; performs no transliteration.
     */
    fun normalize(input: String): String {
        val nfc = Normalizer.normalize(input, Normalizer.Form.NFC)
        val output = StringBuilder(nfc.length)
        var pendingSpace = false
        for (char in nfc) {
            if (isCollapsibleWhitespace(char)) {
                if (output.isNotEmpty()) pendingSpace = true
            } else {
                if (pendingSpace) output.append(' ')
                pendingSpace = false
                output.append(char)
            }
        }
        return output.toString()
    }

    /** Explicit Hinglish normalization: Unicode/whitespace only, never transliteration. */
    fun normalizeHinglish(input: String): String = normalize(input)

    fun splitSentences(input: String): List<String> {
        val text = normalize(input)
        if (text.isEmpty()) return emptyList()
        val result = mutableListOf<String>()
        val current = StringBuilder()
        var index = 0
        while (index < text.length) {
            val char = text[index]
            current.append(char)
            val isTerminal = char in TERMINAL_PUNCTUATION
            if (isTerminal) {
                var boundary = index + 1
                // Keep closing quotes/brackets attached to the sentence.
                while (boundary < text.length && text[boundary] in CLOSING_QUOTES) {
                    current.append(text[boundary])
                    boundary += 1
                }
                val next = text.getOrNull(boundary)
                val endOfSentence = next == null || next.isWhitespace()
                if (endOfSentence && !isProtectedPeriod(text, index)) {
                    val sentence = current.toString().trim()
                    if (sentence.isNotEmpty()) result += sentence
                    current.clear()
                }
                index = boundary
                continue
            }
            index += 1
        }
        current.toString().trim().takeIf(String::isNotEmpty)?.let(result::add)
        return result
    }

    /**
     * Split normalized long sentences at whitespace/safe character-cluster
     * boundaries so each inference call stays bounded. Combining marks and
     * joiners stay attached to their base character.
     */
    fun splitLongSentence(sentence: String, maxChars: Int = MAX_CHUNK_CHARS): List<String> {
        val text = normalize(sentence)
        if (text.isEmpty()) return emptyList()
        require(maxChars >= 16) { "Chunk size is too small." }
        if (text.length <= maxChars) return listOf(text)
        val result = mutableListOf<String>()
        var start = 0
        while (start < text.length) {
            if (text.length - start <= maxChars) {
                text.substring(start).trim().takeIf(String::isNotEmpty)?.let(result::add)
                break
            }
            var hardEnd = start
            var count = 0
            while (hardEnd < text.length && count < maxChars) {
                val cp = text.codePointAt(hardEnd)
                hardEnd += Character.charCount(cp)
                count += 1
            }
            // Prefer the last whitespace boundary inside the limit.
            var splitAt = -1
            var scan = hardEnd
            while (scan > start) {
                val cp = text.codePointBefore(scan)
                if (Character.isWhitespace(cp)) {
                    splitAt = scan - Character.charCount(cp)
                    break
                }
                scan -= Character.charCount(cp)
            }
            val end = if (splitAt > start) splitAt else safeClusterBoundary(text, hardEnd, start)
            val piece = text.substring(start, end).trim()
            if (piece.isNotEmpty()) result += piece
            start = end
            while (start < text.length && Character.isWhitespace(text.codePointAt(start))) {
                start += Character.charCount(text.codePointAt(start))
            }
        }
        return result
    }

    fun splitForInference(input: String, maxChars: Int = MAX_CHUNK_CHARS): List<String> =
        splitSentences(input).flatMap { splitLongSentence(it, maxChars) }

    /**
     * Apply pronunciation substitutions in a single left-to-right pass over
     * the normalized input:
     * - longest matching source wins at each position;
     * - replacements are never re-scanned (no cascading rules);
     * - word-edge rules do not match inside unrelated words;
     * - sources and replacements are normalized with the same NFC/whitespace
     *   normalization as the input;
     * - language-scoped rules match canonical variants (en/en-US, hi/hi-IN,
     *   bn/bn-IN), and Hinglish matches explicit Hinglish rules or en/hi rules.
     */
    fun applyPronunciationRules(
        text: String,
        rules: List<PronunciationReplacement>,
        languageCode: String? = null,
    ): String {
        val normalized = normalize(text)
        if (normalized.isEmpty()) return normalized
        val prepared = rules.asSequence()
            .filter { it.enabled && it.source.isNotBlank() }
            .filter { LanguageRouting.ruleLanguageMatches(it.languageCode.orEmpty(), languageCode) }
            .mapNotNull { rule ->
                val source = normalize(rule.source)
                if (source.isEmpty()) return@mapNotNull null
                PreparedRule(
                    source = source,
                    replacement = normalize(rule.replacement),
                    caseInsensitive = rule.caseInsensitive,
                    sourceFirstCodePoint = source.codePointAt(0),
                    sourceLastCodePoint = source.codePointBefore(source.length),
                )
            }
            .sortedWith(
                compareByDescending<PreparedRule> { it.source.codePointCount(0, it.source.length) }
                    .thenByDescending { it.source.length },
            )
            .toList()
        if (prepared.isEmpty()) return normalized

        val output = StringBuilder(normalized.length)
        var index = 0
        while (index < normalized.length) {
            var matched: PreparedRule? = null
            if (prepared.isNotEmpty()) {
                for (rule in prepared) {
                    val end = index + rule.source.length
                    if (end > normalized.length) continue
                    if (!normalized.regionMatches(index, rule.source, 0, rule.source.length, ignoreCase = rule.caseInsensitive)) continue
                    if (!boundariesAllow(normalized, index, end, rule.sourceFirstCodePoint, rule.sourceLastCodePoint)) continue
                    matched = rule
                    break
                }
            }
            if (matched != null) {
                output.append(matched.replacement)
                index += matched.source.length
            } else {
                val codePoint = normalized.codePointAt(index)
                output.appendCodePoint(codePoint)
                index += Character.charCount(codePoint)
            }
        }
        return output.toString()
    }

    private data class PreparedRule(
        val source: String,
        val replacement: String,
        val caseInsensitive: Boolean,
        val sourceFirstCodePoint: Int,
        val sourceLastCodePoint: Int,
    )

    private fun boundariesAllow(
        text: String,
        start: Int,
        end: Int,
        sourceFirst: Int,
        sourceLast: Int,
    ): Boolean {
        if (isWordCodePoint(sourceFirst) && start > 0) {
            val previous = text.codePointBefore(start)
            if (isWordCodePoint(previous)) return false
        }
        if (isWordCodePoint(sourceLast) && end < text.length) {
            val next = text.codePointAt(end)
            if (isWordCodePoint(next)) return false
        }
        return true
    }

    private fun isWordCodePoint(codePoint: Int): Boolean {
        if (codePoint == '_'.code || codePoint == '\u200C'.code || codePoint == '\u200D'.code) return true
        if (Character.isLetterOrDigit(codePoint)) return true
        return when (Character.getType(codePoint)) {
            Character.NON_SPACING_MARK.toInt(),
            Character.COMBINING_SPACING_MARK.toInt(),
            Character.ENCLOSING_MARK.toInt() -> true
            else -> false
        }
    }

    private fun isCollapsibleWhitespace(char: Char): Boolean =
        char == ' ' || char == '\t' || char == '\n' || char == '\r' ||
            char == '\u000B' || char == '\u000C' || char == '\u00A0' ||
            char == '\u2007' || char == '\u202F' || char == '\u3000'

    private fun isProtectedPeriod(text: String, index: Int): Boolean {
        if (text[index] != '.') return false
        var start = index - 1
        while (start >= 0 && !text[start].isWhitespace()) start -= 1
        val token = text.substring(start + 1, index).trimEnd('"', '\'', '”', '’', ')')
        if (token.isEmpty()) return false
        if (token.length == 1 && token[0].isUpperCase()) return true
        return token.lowercase() in ABBREVIATIONS
    }

    private fun safeClusterBoundary(text: String, hardEnd: Int, start: Int): Int {
        if (hardEnd >= text.length) return text.length
        var end = hardEnd
        while (end < text.length) {
            val cp = text.codePointAt(end)
            val isExtend = when (Character.getType(cp)) {
                Character.NON_SPACING_MARK.toInt(),
                Character.COMBINING_SPACING_MARK.toInt(),
                Character.ENCLOSING_MARK.toInt() -> true
                else -> cp == '\u200C'.code || cp == '\u200D'.code
            }
            if (!isExtend) break
            end += Character.charCount(cp)
        }
        if (end > start) return end
        return if (start < text.length) start + Character.charCount(text.codePointAt(start)) else text.length
    }

    private val TERMINAL_PUNCTUATION = setOf('.', '!', '?', '।', '؟', '。', '！', '？')
    private val CLOSING_QUOTES = setOf('"', '\'', '”', '’', ')', '»')
    private val ABBREVIATIONS = setOf(
        "mr", "mrs", "ms", "dr", "prof", "sr", "jr", "st", "vs", "etc", "shri", "smt",
    )
}

/**
 * A text substitution, not a phoneme/training operation. [languageCode] is
 * optional for backwards compatibility; when provided it accepts language
 * variants such as en/en-US, hi/hi-IN and bn/bn-IN.
 */
data class PronunciationReplacement(
    val source: String,
    val replacement: String,
    val enabled: Boolean = true,
    val caseInsensitive: Boolean = true,
    val languageCode: String? = null,
)

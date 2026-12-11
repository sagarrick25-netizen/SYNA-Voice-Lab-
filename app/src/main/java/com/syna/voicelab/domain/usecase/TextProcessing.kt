package com.syna.voicelab.domain.usecase

import java.text.Normalizer

object TextProcessing {
    fun normalize(input: String): String = Normalizer.normalize(input, Normalizer.Form.NFC)
        .replace('\u00A0', ' ')
        .replace(Regex("[\\t\\r\\n ]+"), " ")
        .trim()

    fun splitSentences(input: String): List<String> {
        val text = normalize(input)
        if (text.isEmpty()) return emptyList()
        val result = mutableListOf<String>()
        val current = StringBuilder()
        text.forEachIndexed { index, char ->
            current.append(char)
            val isTerminal = char in charArrayOf('.', '!', '?', '।', '؟', '。', '！', '？')
            val next = text.getOrNull(index + 1)
            if (isTerminal && (next == null || next.isWhitespace() || next == '"' || next == '\'')) {
                val sentence = current.toString().trim()
                if (sentence.isNotEmpty()) result += sentence
                current.clear()
            }
        }
        current.toString().trim().takeIf(String::isNotEmpty)?.let(result::add)
        return result
    }

    fun applyPronunciationRules(text: String, rules: List<PronunciationReplacement>): String {
        return rules.filter { it.enabled && it.source.isNotBlank() }
            .sortedByDescending { it.source.length }
            .fold(normalize(text)) { current, rule ->
                current.replace(rule.source, rule.replacement, ignoreCase = rule.caseInsensitive)
            }
    }
}

data class PronunciationReplacement(
    val source: String,
    val replacement: String,
    val enabled: Boolean = true,
    val caseInsensitive: Boolean = true,
)

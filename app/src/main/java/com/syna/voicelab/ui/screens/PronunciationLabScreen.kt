package com.syna.voicelab.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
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
import com.syna.voicelab.data.db.PronunciationRuleEntity
import com.syna.voicelab.domain.model.LanguageRouting
import com.syna.voicelab.ui.components.PrimaryAction
import com.syna.voicelab.ui.components.SectionTitle
import com.syna.voicelab.ui.components.SynaCard
import com.syna.voicelab.ui.theme.SynaColors

@Composable
fun PronunciationLabScreen(
    rules: List<PronunciationRuleEntity>,
    selectedLanguage: String,
    onAdd: (String, String, String) -> Unit,
    onToggle: (PronunciationRuleEntity, Boolean) -> Unit,
    onDelete: (PronunciationRuleEntity) -> Unit,
) {
    var showAdd by remember { mutableStateOf(false) }
    var source by remember { mutableStateOf("") }
    var replacement by remember { mutableStateOf("") }
    var language by remember(selectedLanguage) { mutableStateOf(LanguageRouting.canonicalLanguageTag(selectedLanguage)) }
    val route = LanguageRouting.routeFor(selectedLanguage)
    val routeLabel = route?.let(LanguageRouting::engineLabel) ?: "Unsupported language"
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(18.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            SectionTitle(
                "Pronunciation Lab",
                "Apply local text substitutions before the selected TTS model receives the script. This is text rewriting, not a phoneme editor or model training.",
            )
        }
        item {
            SynaCard {
                Text("Active language route", color = SynaColors.Text, fontWeight = FontWeight.SemiBold)
                Text("${route?.shortLabel ?: selectedLanguage.uppercase()} · $routeLabel", color = SynaColors.Cyan, style = MaterialTheme.typography.bodySmall)
                Text(
                    "Rules match normalized language tags and their variants: en / en-US, hi / hi-IN, bn / bn-IN, plus explicit hinglish (which also accepts en and hi rules). " +
                        "Source and replacement text are Unicode NFC-normalized and whitespace-collapsed consistently with the input. " +
                        "Matching is a single left-to-right pass over the original text, longest source first, case-insensitive, with no cascading replacements and no matching inside unrelated words. " +
                        "Punctuation, spacing, Devanagari/Bengali combining marks and joiners are preserved. No automatic transliteration is performed.",
                    color = SynaColors.Muted, style = MaterialTheme.typography.bodySmall,
                )
                if (route?.experimental == true) {
                    Text(
                        "Hinglish is experimental: rules may help pronunciation, but no natively supported Hinglish model quality is claimed.",
                        color = SynaColors.Warning, style = MaterialTheme.typography.labelSmall,
                    )
                }
                Spacer(Modifier.height(12.dp))
                PrimaryAction("Add pronunciation rule", { showAdd = true }, Modifier.fillMaxWidth())
            }
        }
        item { SectionTitle("Saved rules", "${rules.size} rules") }
        if (rules.isEmpty()) {
            item { Text("No custom pronunciation rules yet.", color = SynaColors.Muted, style = MaterialTheme.typography.bodySmall) }
        }
        items(rules, key = { it.id }) { rule ->
            SynaCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(rule.source, color = SynaColors.Text, fontWeight = FontWeight.SemiBold)
                        Text("Pronounce as: ${rule.replacement}", color = SynaColors.CyanSoft, style = MaterialTheme.typography.bodySmall)
                        Text(
                            "${rule.languageCode.uppercase()} · ${if (rule.caseInsensitive) "case-insensitive" else "case-sensitive"}",
                            color = SynaColors.Muted, style = MaterialTheme.typography.labelSmall,
                        )
                    }
                    Switch(checked = rule.enabled, onCheckedChange = { onToggle(rule, it) })
                    TextButton(onClick = { onDelete(rule) }) { Text("Delete", color = SynaColors.Danger) }
                }
            }
        }
    }
    if (showAdd) {
        AlertDialog(
            onDismissRequest = { showAdd = false },
            title = { Text("New pronunciation rule") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = language,
                        onValueChange = { language = it },
                        label = { Text("Language tag (en, en-US, hi, hi-IN, bn, bn-IN, hinglish)") },
                        singleLine = true,
                    )
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("en", "en-US", "hi", "hi-IN", "bn", "bn-IN").forEach { tag ->
                            TextButton(
                                onClick = { language = LanguageRouting.canonicalLanguageTag(tag) },
                                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 6.dp),
                            ) { Text(tag, color = SynaColors.Cyan, style = MaterialTheme.typography.labelSmall) }
                        }
                    }
                    Text(
                        "Use a language tag that matches the intended route (en/en-US for English, hi/hi-IN for Hindi, bn/bn-IN for Bengali) or hinglish for explicit experimental Hinglish. Rules are language-scoped and only applied to matching route requests.",
                        color = SynaColors.Muted, style = MaterialTheme.typography.labelSmall,
                    )
                    OutlinedTextField(value = source, onValueChange = { source = it }, label = { Text("Original text") }, singleLine = true)
                    OutlinedTextField(value = replacement, onValueChange = { replacement = it }, label = { Text("Pronunciation replacement") }, singleLine = true)
                    Text(
                        "Example: original 'Hello' → 'Helo' replaces whole words only, so 'Sometimes' is untouched unless 'some' is explicitly intended as a full word. A replacement is never re-scanned by another rule. This is a text substitution, not a phoneme editor; model-specific phonemization remains the engine's responsibility.",
                        color = SynaColors.Muted, style = MaterialTheme.typography.bodySmall,
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = language.isNotBlank() && source.isNotBlank() && replacement.isNotBlank(),
                    onClick = {
                        onAdd(language.trim(), source.trim(), replacement.trim())
                        showAdd = false
                        source = ""
                        replacement = ""
                    },
                ) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showAdd = false }) { Text("Cancel") } },
        )
    }
}

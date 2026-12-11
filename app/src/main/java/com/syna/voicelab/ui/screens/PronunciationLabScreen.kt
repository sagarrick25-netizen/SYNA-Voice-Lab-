package com.syna.voicelab.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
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
import com.syna.voicelab.ui.components.PrimaryAction
import com.syna.voicelab.ui.components.SectionTitle
import com.syna.voicelab.ui.components.SynaCard
import com.syna.voicelab.ui.theme.SynaColors

@Composable
fun PronunciationLabScreen(
    rules: List<PronunciationRuleEntity>, selectedLanguage: String,
    onAdd: (String, String, String) -> Unit,
    onToggle: (PronunciationRuleEntity, Boolean) -> Unit,
    onDelete: (PronunciationRuleEntity) -> Unit,
) {
    var showAdd by remember { mutableStateOf(false) }
    var source by remember { mutableStateOf("") }
    var replacement by remember { mutableStateOf("") }
    var language by remember(selectedLanguage) { mutableStateOf(selectedLanguage) }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = androidx.compose.foundation.layout.PaddingValues(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        item { SectionTitle("Pronunciation Lab", "Apply local text substitutions before the selected TTS model receives the script.") }
        item {
            SynaCard {
                Text("Active language", color = SynaColors.Text, fontWeight = FontWeight.SemiBold)
                Text("${selectedLanguage.uppercase()} · Rules are applied only to matching language codes.", color = SynaColors.Muted, style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.height(12.dp))
                PrimaryAction("Add pronunciation rule", { showAdd = true }, Modifier.fillMaxWidth())
            }
        }
        item { SectionTitle("Saved rules", "${rules.size} rules") }
        if (rules.isEmpty()) item { Text("No custom pronunciation rules yet.", color = SynaColors.Muted, style = MaterialTheme.typography.bodySmall) }
        items(rules, key = { it.id }) { rule ->
            SynaCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(rule.source, color = SynaColors.Text, fontWeight = FontWeight.SemiBold)
                        Text("Pronounce as: ${rule.replacement}", color = SynaColors.CyanSoft, style = MaterialTheme.typography.bodySmall)
                        Text(rule.languageCode.uppercase(), color = SynaColors.Muted, style = MaterialTheme.typography.labelSmall)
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
                    OutlinedTextField(value = language, onValueChange = { language = it }, label = { Text("Language code") }, singleLine = true)
                    OutlinedTextField(value = source, onValueChange = { source = it }, label = { Text("Original text") }, singleLine = true)
                    OutlinedTextField(value = replacement, onValueChange = { replacement = it }, label = { Text("Pronunciation replacement") }, singleLine = true)
                    Text("This is a text substitution, not a phoneme editor. Model-specific phonemization remains the engine's responsibility.", color = SynaColors.Muted, style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = { TextButton(enabled = language.isNotBlank() && source.isNotBlank() && replacement.isNotBlank(), onClick = { onAdd(language.trim(), source.trim(), replacement.trim()); showAdd = false; source = ""; replacement = "" }) { Text("Save") } },
            dismissButton = { TextButton(onClick = { showAdd = false }) { Text("Cancel") } },
        )
    }
}

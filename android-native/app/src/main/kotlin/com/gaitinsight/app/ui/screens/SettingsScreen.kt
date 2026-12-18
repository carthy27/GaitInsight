package com.gaitinsight.app.ui.screens

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType

@Composable
fun SettingsScreen(heightCm: Int?, onHeight: (Int?) -> Unit, onDeleteEverything: () -> Unit, onBack: () -> Unit) {
    var text by remember(heightCm) { mutableStateOf(heightCm?.toString() ?: "") }
    var confirm by remember { mutableStateOf(false) }
    Page("Settings", onBack = onBack) {
        InfoCard {
            SectionTitle("Your height")
            Text("Optional. Lets GaitInsight show bounce in centimetres.")
            OutlinedTextField(
                value = text,
                onValueChange = { v ->
                    text = v.filter(Char::isDigit).take(3)
                    onHeight(text.toIntOrNull()?.takeIf { it in 100..230 })
                },
                label = { Text("Height (cm)") },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        }
        InfoCard {
            SectionTitle("Your data")
            Text("All checks are stored only on this phone. Videos are deleted straight after analysis.")
            OutlinedButton(onClick = { confirm = true }, modifier = Modifier.fillMaxWidth()) { Text("Delete all my data") }
        }
        InfoCard {
            SectionTitle("About")
            Text("GaitInsight 0.1 · Final-year project by Thomas McCarthy.")
            Text(NOT_MEDICAL, style = MaterialTheme.typography.bodySmall)
        }
    }
    if (confirm) {
        AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text("Delete everything?") },
            text = { Text("This removes every check, your baseline and your settings. It can't be undone.") },
            confirmButton = { TextButton(onClick = { onDeleteEverything(); confirm = false }) { Text("Delete") } },
            dismissButton = { TextButton(onClick = { confirm = false }) { Text("Cancel") } },
        )
    }
}

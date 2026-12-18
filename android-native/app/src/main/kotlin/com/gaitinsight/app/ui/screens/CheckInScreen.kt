package com.gaitinsight.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.gaitinsight.core.CheckIn

@Composable
fun CheckInScreen(onBack: () -> Unit, onContinue: (CheckIn) -> Unit) {
    var sleep by rememberSaveable { mutableIntStateOf(0) }
    var soreness by rememberSaveable { mutableIntStateOf(0) }
    var energy by rememberSaveable { mutableIntStateOf(0) }

    Page("How do you feel?", onBack = onBack) {
        Question("How did you sleep?", "Badly", "Great", sleep) { sleep = it }
        Question("How sore are your legs?", "Not at all", "Very", soreness) { soreness = it }
        Question("How is your energy?", "Exhausted", "Full", energy) { energy = it }
        Button(
            onClick = { onContinue(CheckIn(sleep, soreness, energy)) },
            enabled = sleep > 0 && soreness > 0 && energy > 0,
            modifier = Modifier.fillMaxWidth().height(56.dp),
        ) { Text("Next: film your run") }
    }
}

@Composable
private fun Question(title: String, low: String, high: String, value: Int, onChange: (Int) -> Unit) {
    InfoCard {
        SectionTitle(title)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (n in 1..5) {
                FilterChip(
                    selected = value == n,
                    onClick = { onChange(n) },
                    label = { Text("$n") },
                    modifier = Modifier.semantics { contentDescription = "$title $n of 5" },
                )
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("1 = $low", style = MaterialTheme.typography.bodySmall)
            Text("5 = $high", style = MaterialTheme.typography.bodySmall)
        }
    }
}

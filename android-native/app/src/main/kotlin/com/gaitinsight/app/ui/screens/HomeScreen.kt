package com.gaitinsight.app.ui.screens

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.gaitinsight.app.data.SessionRecord
import com.gaitinsight.app.ui.color
import com.gaitinsight.core.Baseline
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

@Composable
fun HomeScreen(
    history: List<SessionRecord>,
    onStartCheck: () -> Unit,
    onHistory: () -> Unit,
    onSettings: () -> Unit,
) {
    val zone = ZoneId.systemDefault()
    val today = LocalDate.now(zone)
    val todays = history.lastOrNull()?.takeIf { Instant.ofEpochMilli(it.timestampMs).atZone(zone).toLocalDate() == today }
    val freshCount = Baseline.freshSessionsSoFar(history.map { it.summary })

    Page("GaitInsight", actions = { TextButton(onClick = onSettings) { Text("Settings") } }) {
        if (todays != null) {
            InfoCard {
                Text("Today", style = MaterialTheme.typography.labelLarge)
                Text(todays.readiness.label, style = MaterialTheme.typography.headlineMedium, color = todays.readiness.color(), fontWeight = FontWeight.Bold)
                Text("Form score ${todays.summary.formScore} / 100", style = MaterialTheme.typography.titleLarge)
            }
        } else {
            InfoCard {
                Text("No check yet today", style = MaterialTheme.typography.titleLarge)
                Text("Takes about 2 minutes: 3 quick questions and a 20 second clip.")
            }
        }

        if (freshCount < Baseline.REQUIRED_SESSIONS) {
            InfoCard {
                SectionTitle("Building your baseline")
                Text("$freshCount of ${Baseline.REQUIRED_SESSIONS} fresh-day checks done. Until then, readiness is based on your check-in answers.")
                LinearProgressIndicator(
                    progress = { freshCount / Baseline.REQUIRED_SESSIONS.toFloat() },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        Button(onClick = onStartCheck, modifier = Modifier.fillMaxWidth().height(56.dp)) {
            Text(if (todays == null) "Start today's check" else "Check again")
        }

        if (history.isNotEmpty()) {
            InfoCard {
                SectionTitle("Recent form")
                ScoreChart(history.takeLast(14), Modifier.fillMaxWidth().height(140.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("${history.size} checks so far", style = MaterialTheme.typography.bodySmall)
                    Spacer(Modifier.width(8.dp).weight(1f))
                    OutlinedButton(onClick = onHistory) { Text("History") }
                }
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

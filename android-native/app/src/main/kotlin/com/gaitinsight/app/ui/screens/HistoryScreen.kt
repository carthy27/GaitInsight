package com.gaitinsight.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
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
import com.gaitinsight.app.data.SessionRecord
import com.gaitinsight.app.ui.color
import com.gaitinsight.core.FormMetric
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.roundToInt

@Composable
fun HistoryScreen(history: List<SessionRecord>, onBack: () -> Unit, onDelete: (Long) -> Unit) {
    var toDelete by remember { mutableStateOf<SessionRecord?>(null) }
    val fmt = remember { DateTimeFormatter.ofPattern("EEE d MMM, HH:mm") }
    Page("History", onBack = onBack) {
        if (history.isEmpty()) {
            Text("No checks yet.")
            return@Page
        }
        InfoCard {
            SectionTitle("Form score")
            ScoreChart(history.takeLast(60), Modifier.fillMaxWidth().height(180.dp))
            val recent = history.takeLast(7).map { it.summary.formScore }
            val earlier = history.dropLast(7).takeLast(7).map { it.summary.formScore }
            if (earlier.isNotEmpty()) {
                val change = recent.average() - earlier.average()
                Text(
                    "Last 7 checks average ${recent.average().roundToInt()}, " +
                        (if (change >= 0) "up " else "down ") + "${kotlin.math.abs(change).roundToInt()} on the 7 before.",
                )
            }
        }
        for (r in history.reversed()) {
            InfoCard {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Column {
                        Text(Instant.ofEpochMilli(r.timestampMs).atZone(ZoneId.systemDefault()).format(fmt), style = MaterialTheme.typography.labelMedium)
                        Text("${r.summary.formScore} / 100", style = MaterialTheme.typography.titleLarge)
                        Text(r.readiness.label, color = r.readiness.color(), fontWeight = FontWeight.SemiBold)
                    }
                    TextButton(onClick = { toDelete = r }) { Text("Delete") }
                }
                Text("Cadence ${r.summary.cadenceSpm.roundToInt()} · lean ${r.summary.trunkLeanDeg.roundToInt()}°", style = MaterialTheme.typography.bodySmall)
                r.topPenalties.firstOrNull()?.let { name ->
                    runCatching { FormMetric.valueOf(name) }.getOrNull()?.let {
                        Text("Main thing to work on: ${it.label.lowercase()}", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }
    toDelete?.let { r ->
        AlertDialog(
            onDismissRequest = { toDelete = null },
            title = { Text("Delete this check?") },
            text = { Text("It will also be removed from your baseline.") },
            confirmButton = { TextButton(onClick = { onDelete(r.id); toDelete = null }) { Text("Delete") } },
            dismissButton = { TextButton(onClick = { toDelete = null }) { Text("Keep") } },
        )
    }
}

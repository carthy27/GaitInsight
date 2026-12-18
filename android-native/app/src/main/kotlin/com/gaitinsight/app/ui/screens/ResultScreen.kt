package com.gaitinsight.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.gaitinsight.app.data.CheckOutcome
import com.gaitinsight.app.ui.color
import com.gaitinsight.core.Baseline
import com.gaitinsight.core.FootStrike
import kotlin.math.roundToInt

@Composable
fun ResultScreen(outcome: CheckOutcome, heightCm: Int?, onDone: () -> Unit) {
    val m = outcome.metrics
    val r = outcome.readiness
    Page("Today's check") {
        InfoCard {
            Text("Readiness", style = MaterialTheme.typography.labelLarge)
            Text(r.level.label, style = MaterialTheme.typography.headlineLarge, color = r.level.color(), fontWeight = FontWeight.Bold)
            if (!r.baselineReady) {
                Text(
                    "Based on your check-in for now. ${r.baselineProgress} of ${Baseline.REQUIRED_SESSIONS} baseline checks done.",
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            for (d in r.drivers.take(3)) {
                Text("• ${d.signal.label}: ${fmt(d.today)} today vs ${fmt(d.usual)} usually")
            }
        }

        InfoCard {
            Text("Form score", style = MaterialTheme.typography.labelLarge)
            Text("${outcome.form.score} / 100 · ${outcome.form.band.label}", style = MaterialTheme.typography.headlineSmall)
            for (p in outcome.form.penalties.take(3)) {
                Text("−${p.points.roundToInt()}  ${p.metric.label} (${fmt(p.value)} ${p.metric.unit})")
            }
        }

        SectionTitle("What to do today")
        for (s in outcome.suggestions) {
            InfoCard {
                Text(s.title, style = MaterialTheme.typography.titleMedium)
                Text(s.detail)
            }
        }

        InfoCard {
            SectionTitle("Your numbers")
            Metric("Cadence", "${m.cadenceSpm.roundToInt()} steps/min")
            val bounce = heightCm?.let { "${fmt(m.verticalOscillationCm(it * LEG_TO_HEIGHT))} cm" } ?: "${fmt(m.verticalOscillationPct)}% of leg length"
            Metric("Bounce", bounce)
            Metric("Trunk lean", "${fmt(m.trunkLeanDeg)}°")
            Metric("Rhythm variation", "${fmt(m.stepTimeVariabilityPct)}%")
            m.stepTimeAsymmetryPct?.let { Metric("Left/right step timing difference", "${fmt(it)}%") }
            m.left.kneeFlexionAtContactDeg?.let { l ->
                m.right.kneeFlexionAtContactDeg?.let { rr -> Metric("Knee bend at landing (L / R)", "${l.roundToInt()}° / ${rr.roundToInt()}°") }
            }
            m.left.dominantFootStrike?.let { Metric("Foot strike", it.label()) }
            Metric("Steps analysed", "${m.stepCount}")
        }
        HorizontalDivider()
        Text(NOT_MEDICAL, style = MaterialTheme.typography.bodySmall)
        Button(onClick = onDone, modifier = Modifier.fillMaxWidth()) { Text("Done") }
        Spacer(Modifier.height(24.dp))
    }
}

/** Hip-to-ankle length is roughly 0.48 of standing height. */
private const val LEG_TO_HEIGHT = 0.48

@Composable
private fun Metric(name: String, value: String) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(name)
        Text(value, fontWeight = FontWeight.SemiBold)
    }
}

private fun FootStrike.label() = when (this) {
    FootStrike.HEEL -> "Heel"
    FootStrike.MIDFOOT -> "Midfoot"
    FootStrike.FOREFOOT -> "Forefoot"
}

internal fun fmt(v: Double) = if (kotlin.math.abs(v) >= 100) v.roundToInt().toString() else "%.1f".format(v)

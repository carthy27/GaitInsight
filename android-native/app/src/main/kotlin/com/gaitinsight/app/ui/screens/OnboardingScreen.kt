package com.gaitinsight.app.ui.screens

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
fun OnboardingScreen(onDone: () -> Unit) {
    Page("Welcome to GaitInsight") {
        Text(
            "Film 20 seconds of easy running each day. GaitInsight scores your form, tells you how rested you look, and suggests what to do today.",
            style = MaterialTheme.typography.bodyLarge,
        )
        InfoCard {
            SectionTitle("How it learns your normal")
            Text("Your first 5 checks on days you feel fresh become your baseline. After that, each day is compared with your own normal, not with other runners.")
        }
        InfoCard {
            SectionTitle("Filming tips")
            Text("• Film from the side, 3 to 4 metres away, phone at hip height.")
            Text("• Whole body in frame, head to feet, for the whole clip.")
            Text("• A treadmill is ideal. Outside, run past on a flat straight path.")
            Text("• Same place, pace and shoes each day so days compare fairly.")
        }
        InfoCard {
            SectionTitle("Your privacy")
            Text("Videos are analysed on your phone and deleted straight after. Nothing is uploaded; the app has no internet access.")
        }
        Text(NOT_MEDICAL, style = MaterialTheme.typography.bodySmall)
        Button(onClick = onDone, modifier = Modifier.fillMaxWidth()) { Text("Get started") }
        Spacer(Modifier.height(24.dp))
    }
}

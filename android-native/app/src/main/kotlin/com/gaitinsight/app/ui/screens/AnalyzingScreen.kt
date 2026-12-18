package com.gaitinsight.app.ui.screens

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Modifier
import com.gaitinsight.app.ui.AnalysisState

@Composable
fun AnalyzingScreen(state: AnalysisState, onFinished: () -> Unit, onTryAgain: () -> Unit, onCancel: () -> Unit) {
    LaunchedEffect(state) { if (state is AnalysisState.Finished) onFinished() }
    when (state) {
        is AnalysisState.Failed -> Page("Let's try that again") {
            Text(state.message)
            Button(onClick = onTryAgain, modifier = Modifier.fillMaxWidth()) { Text("Film again") }
            OutlinedButton(onClick = onCancel, modifier = Modifier.fillMaxWidth()) { Text("Not now") }
        }
        is AnalysisState.Running -> Page("Analysing your run") {
            Text("Finding your joints in each frame. This happens on your phone and takes under a minute.")
            LinearProgressIndicator(progress = { state.progress }, modifier = Modifier.fillMaxWidth())
        }
        else -> Page("Analysing your run") {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }
    }
}

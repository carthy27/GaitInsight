package com.gaitinsight.app.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

@Composable
fun CaptureScreen(onBack: () -> Unit, onRecord: () -> Unit, onPicked: (Uri) -> Unit) {
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) onPicked(uri)
    }
    Page("Film your run", onBack = onBack) {
        InfoCard {
            SectionTitle("Set up")
            Text("• Prop the phone sideways-on, 3 to 4 metres away, at hip height, or ask a friend to hold it.")
            Text("• Check your whole body, head to feet, fits in the frame.")
            Text("• Run at your easy pace. Recording starts after a 10 second countdown and stops itself after 20 seconds.")
        }
        Button(onClick = onRecord, modifier = Modifier.fillMaxWidth().height(56.dp)) { Text("Record now") }
        OutlinedButton(
            onClick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.VideoOnly)) },
            modifier = Modifier.fillMaxWidth(),
        ) { Text("Use a video I already have") }
    }
}

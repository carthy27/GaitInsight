package com.gaitinsight.app.ui.screens

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.video.FileOutputOptions
import androidx.camera.video.Quality
import androidx.camera.video.QualitySelector
import androidx.camera.video.Recorder
import androidx.camera.video.Recording
import androidx.camera.video.VideoCapture
import androidx.camera.video.VideoRecordEvent
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import kotlinx.coroutines.delay
import java.io.File

private const val COUNTDOWN_SEC = 10
private const val RECORD_SEC = 20

private enum class Phase { READY, COUNTDOWN, RECORDING, SAVING }

@Composable
fun RecordScreen(onBack: () -> Unit, onRecorded: (File) -> Unit) {
    val context = LocalContext.current
    var hasPermission by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
    }
    val askPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { hasPermission = it }
    LaunchedEffect(Unit) { if (!hasPermission) askPermission.launch(Manifest.permission.CAMERA) }

    if (!hasPermission) {
        Page("Camera needed", onBack = onBack) {
            Text("GaitInsight needs the camera to film your run. The video stays on your phone and is deleted after analysis.")
            Button(onClick = { askPermission.launch(Manifest.permission.CAMERA) }) { Text("Allow camera") }
            Text("Or go back and choose a video you already have.", style = MaterialTheme.typography.bodySmall)
        }
        return
    }
    Recorder(onBack, onRecorded)
}

@Composable
private fun Recorder(onBack: () -> Unit, onRecorded: (File) -> Unit) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val previewView = remember { PreviewView(context) }
    val videoCapture = remember {
        VideoCapture.withOutput(
            Recorder.Builder().setQualitySelector(QualitySelector.from(Quality.HD)).build(),
        )
    }
    var useFront by remember { mutableStateOf(false) }
    var phase by remember { mutableStateOf(Phase.READY) }
    var secondsLeft by remember { mutableIntStateOf(COUNTDOWN_SEC) }
    var recording by remember { mutableStateOf<Recording?>(null) }
    var cancelled by remember { mutableStateOf(false) }

    DisposableEffect(useFront) {
        val providerFuture = ProcessCameraProvider.getInstance(context)
        providerFuture.addListener({
            val provider = providerFuture.get()
            val preview = Preview.Builder().build().also { it.surfaceProvider = previewView.surfaceProvider }
            val selector = if (useFront) CameraSelector.DEFAULT_FRONT_CAMERA else CameraSelector.DEFAULT_BACK_CAMERA
            provider.unbindAll()
            provider.bindToLifecycle(lifecycleOwner, selector, preview, videoCapture)
        }, ContextCompat.getMainExecutor(context))
        onDispose {
            recording?.stop()
            runCatching { providerFuture.get().unbindAll() }
        }
    }

    LaunchedEffect(phase) {
        when (phase) {
            Phase.COUNTDOWN -> {
                for (s in COUNTDOWN_SEC downTo 1) { secondsLeft = s; delay(1000) }
                cancelled = false
                val file = File(context.cacheDir, "check_${System.currentTimeMillis()}.mp4")
                recording = videoCapture.output
                    .prepareRecording(context, FileOutputOptions.Builder(file).build())
                    .start(ContextCompat.getMainExecutor(context)) { event ->
                        if (event is VideoRecordEvent.Finalize) {
                            if (!cancelled && !event.hasError()) onRecorded(file)
                            else { file.delete(); phase = Phase.READY }
                        }
                    }
                phase = Phase.RECORDING
            }
            Phase.RECORDING -> {
                for (s in RECORD_SEC downTo 1) { secondsLeft = s; delay(1000) }
                phase = Phase.SAVING
                recording?.stop()
                recording = null
            }
            else -> Unit
        }
    }

    Box(Modifier.fillMaxSize().background(Color.Black)) {
        AndroidView({ previewView }, Modifier.fillMaxSize())
        Column(
            Modifier.align(Alignment.Center),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            val big = when (phase) {
                Phase.COUNTDOWN -> "$secondsLeft"
                Phase.RECORDING -> "● $secondsLeft"
                Phase.SAVING -> "Saving…"
                Phase.READY -> ""
            }
            if (big.isNotEmpty()) {
                Text(big, color = if (phase == Phase.RECORDING) Color.Red else Color.White, fontSize = 64.sp, fontWeight = FontWeight.Bold)
            }
            if (phase == Phase.COUNTDOWN) Text("Get running…", color = Color.White, fontSize = 20.sp)
        }
        Row(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(Color(0x99000000)).padding(20.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            when (phase) {
                Phase.READY -> {
                    OutlinedButton(onClick = onBack) { Text("Back", color = Color.White) }
                    OutlinedButton(onClick = { useFront = !useFront }) { Text("Flip", color = Color.White) }
                    Button(onClick = { phase = Phase.COUNTDOWN }, modifier = Modifier.weight(1f)) { Text("Start") }
                }
                Phase.COUNTDOWN, Phase.RECORDING -> Button(
                    onClick = { cancelled = true; recording?.stop(); recording = null; phase = Phase.READY },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text("Cancel") }
                Phase.SAVING -> Unit
            }
        }
        Text(
            "Whole body in frame, side-on",
            color = Color.White,
            modifier = Modifier.align(Alignment.TopCenter).padding(top = 48.dp).background(Color(0x99000000)).padding(8.dp),
        )
    }
}

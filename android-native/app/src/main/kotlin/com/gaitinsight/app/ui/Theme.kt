package com.gaitinsight.app.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.gaitinsight.core.ReadinessLevel

private val Teal = Color(0xFF0B5563)
private val TealLight = Color(0xFF5FB3C2)
private val Pink = Color(0xFFE0457B)

private val LightColors = lightColorScheme(primary = Teal, secondary = Pink, tertiary = TealLight)
private val DarkColors = darkColorScheme(primary = TealLight, secondary = Pink, tertiary = Teal)

@Composable
fun GaitInsightTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = if (isSystemInDarkTheme()) DarkColors else LightColors, content = content)
}

/** Colours for the readiness verdict. Each is paired with its text label, never shown alone. */
fun ReadinessLevel.color(): Color = when (this) {
    ReadinessLevel.FRESH -> Color(0xFF2E9E5B)
    ReadinessLevel.SOME_FATIGUE -> Color(0xFFE0A100)
    ReadinessLevel.FATIGUED -> Color(0xFFD64545)
}

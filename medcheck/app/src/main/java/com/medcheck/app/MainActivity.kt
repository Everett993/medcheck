package com.medcheck.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.medcheck.app.ui.HomeScreen

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            MedCheckTheme {
                HomeScreen()
            }
        }
    }
}

private val LightColors = lightColorScheme(
    primary = Color(0xFF2E7D6B),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFB2DFD2),
    onPrimaryContainer = Color(0xFF00211A),
    secondary = Color(0xFF4F635C),
    surface = Color(0xFFFBFDF9),
    background = Color(0xFFFBFDF9),
    surfaceVariant = Color(0xFFDBE5E0),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF7CE0B9),
    onPrimary = Color(0xFF00382C),
    primaryContainer = Color(0xFF0B5043),
    onPrimaryContainer = Color(0xFF9CFDDA),
    secondary = Color(0xFFB3CCC3),
    surface = Color(0xFF101411),
    background = Color(0xFF101411),
    surfaceVariant = Color(0xFF3F4945),
)

@Composable
fun MedCheckTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    MaterialTheme(
        colorScheme = if (dark) DarkColors else LightColors,
        content = content
    )
}

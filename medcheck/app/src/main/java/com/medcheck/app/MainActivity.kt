package com.medcheck.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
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

// 清爽 iOS 风浅色配色（背景近似 #F2F2F7，主色为清爽薄荷绿）
private val LightColors = lightColorScheme(
    primary = Color(0xFF2E7D6B),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFCDE9DF),
    onPrimaryContainer = Color(0xFF0B3D31),
    secondary = Color(0xFF4F635C),
    onSecondary = Color.White,
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF1C1C1E),
    background = Color(0xFFF2F2F7),
    onBackground = Color(0xFF1C1C1E),
    surfaceVariant = Color(0xFFE9EFEB),
    onSurfaceVariant = Color(0xFF4A5650),
    errorContainer = Color(0xFFFFE3E0),
    onErrorContainer = Color(0xFF7A2E25),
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

// 全局中等偏大字号（适老化友好）
private val MedCheckTypography = Typography(
    titleLarge = TextStyle(fontSize = 24.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.sp),
    titleMedium = TextStyle(fontSize = 20.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.sp),
    titleSmall = TextStyle(fontSize = 17.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.sp),
    headlineLarge = TextStyle(fontSize = 30.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.sp),
    bodyLarge = TextStyle(fontSize = 18.sp, letterSpacing = 0.sp),
    bodyMedium = TextStyle(fontSize = 16.sp, letterSpacing = 0.1.sp),
    bodySmall = TextStyle(fontSize = 14.sp, letterSpacing = 0.1.sp),
    labelLarge = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.sp),
    labelMedium = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.sp),
    labelSmall = TextStyle(fontSize = 13.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.sp),
)

@Composable
fun MedCheckTheme(content: @Composable () -> Unit) {
    val dark = isSystemInDarkTheme()
    MaterialTheme(
        colorScheme = if (dark) DarkColors else LightColors,
        typography = MedCheckTypography,
        content = content
    )
}

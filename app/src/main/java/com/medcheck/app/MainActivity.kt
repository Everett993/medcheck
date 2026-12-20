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
    primary = Color(0xFFEA6A2F),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFFE3D3),
    onPrimaryContainer = Color(0xFF5C2A10),
    secondary = Color(0xFF0F766E),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFD2F0EC),
    onSecondaryContainer = Color(0xFF0B3D39),
    tertiary = Color(0xFFB45309),
    onTertiary = Color.White,
    surface = Color(0xFFFFFFFF),
    onSurface = Color(0xFF1C1C1E),
    background = Color(0xFFFDF6EF),
    onBackground = Color(0xFF1C1C1E),
    surfaceVariant = Color(0xFFF7E8DC),
    onSurfaceVariant = Color(0xFF6B5B4E),
    outline = Color(0xFFE5D5C8),
    errorContainer = Color(0xFFFFE3E0),
    onErrorContainer = Color(0xFF7A2E25),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFFFFB68A),
    onPrimary = Color(0xFF4A1D05),
    primaryContainer = Color(0xFF6E3413),
    onPrimaryContainer = Color(0xFFFFDCC7),
    secondary = Color(0xFF8AD5CD),
    secondaryContainer = Color(0xFF0B4F49),
    surface = Color(0xFF171210),
    onSurface = Color(0xFFF0E8E1),
    background = Color(0xFF171210),
    onBackground = Color(0xFFF0E8E1),
    surfaceVariant = Color(0xFF3F3229),
    onSurfaceVariant = Color(0xFFD6C6B9),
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

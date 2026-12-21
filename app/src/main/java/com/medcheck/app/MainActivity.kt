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

// v2.8「药盒抽屉 · 暖米纸感」：暖米纸底 #FAF6EE + 墨褐文字 + 陶土橙主行动 + 深松绿已完成
private val LightColors = lightColorScheme(
    primary = Color(0xFFC2410C),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFFFE3D3),
    onPrimaryContainer = Color(0xFF5A3410),
    secondary = Color(0xFF0F5B4F),
    onSecondary = Color(0xFFF3FBF7),
    secondaryContainer = Color(0xFFD5EDE3),
    onSecondaryContainer = Color(0xFF0B3D33),
    tertiary = Color(0xFF9A3412),
    onTertiary = Color.White,
    surface = Color(0xFFFFFDF8),
    onSurface = Color(0xFF2A2018),
    background = Color(0xFFFAF6EE),
    onBackground = Color(0xFF2A2018),
    surfaceVariant = Color(0xFFF7E8DC),
    onSurfaceVariant = Color(0xFF6B5B4E),
    outline = Color(0xFFE5D5C8),
    outlineVariant = Color(0xFFEADBCB),
    error = Color(0xFFB3261E),
    onError = Color.White,
    errorContainer = Color(0xFFFFE3E0),
    onErrorContainer = Color(0xFF7A1F12),
    surfaceContainerHighest = Color(0xFFFFFDF8),
    surfaceContainerHigh = Color(0xFFFFFDF8),
    surfaceContainer = Color(0xFFFFFDF8),
)

// 暗色模式同样保持暖调（深墨褐底 + 暖纸白字 + 陶土橙主色），不落入纯黑
private val DarkColors = darkColorScheme(
    primary = Color(0xFFFFB68A),
    onPrimary = Color(0xFF4A1D05),
    primaryContainer = Color(0xFF6E3413),
    onPrimaryContainer = Color(0xFFFFDCC7),
    secondary = Color(0xFF8AD5CD),
    onSecondary = Color(0xFF06251D),
    secondaryContainer = Color(0xFF0B4F49),
    onSecondaryContainer = Color(0xFFD5EDE3),
    tertiary = Color(0xFFFFB68A),
    onTertiary = Color(0xFF4A1D05),
    surface = Color(0xFF241C16),
    onSurface = Color(0xFFF0E8E1),
    background = Color(0xFF1B1511),
    onBackground = Color(0xFFF0E8E1),
    surfaceVariant = Color(0xFF3F3229),
    onSurfaceVariant = Color(0xFFD6C6B9),
    outline = Color(0xFF5A4A3E),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF5C1A14),
    onErrorContainer = Color(0xFFFFDAD6),
    surfaceContainerHighest = Color(0xFF2E241D),
    surfaceContainerHigh = Color(0xFF2E241D),
    surfaceContainer = Color(0xFF2E241D),
)

// 适老化偏大字号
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

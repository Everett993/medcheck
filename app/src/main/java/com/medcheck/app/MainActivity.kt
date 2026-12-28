package com.medcheck.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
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
        // The app has one deliberate light, pastel home surface. Keep the clock and gesture pill dark
        // on that surface, even when the handset itself is set to dark mode.
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        setContent {
            MedCheckTheme {
                HomeScreen()
            }
        }
    }
}

// v2.85「淡紫奶油 · 粉彩卡片」：淡紫白底 #F1EFFA + 墨蓝文字 + 深墨主按钮 + 薄荷绿已完成
private val LightColors = lightColorScheme(
    primary = Color(0xFF1E2230),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFECE8FD),
    onPrimaryContainer = Color(0xFF2D2352),
    secondary = Color(0xFF1FA463),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFC9EFDD),
    onSecondaryContainer = Color(0xFF0F4A32),
    tertiary = Color(0xFF6A4CE8),
    onTertiary = Color.White,
    surface = Color(0xFFFDFCFF),
    onSurface = Color(0xFF1E2230),
    background = Color(0xFFF1EFFA),
    onBackground = Color(0xFF1E2230),
    surfaceVariant = Color(0xFFF0EEF6),
    onSurfaceVariant = Color(0xFF5F6678),
    outline = Color(0xFFD8DCE8),
    outlineVariant = Color(0xFFE4E7F0),
    error = Color(0xFFD6453A),
    onError = Color.White,
    errorContainer = Color(0xFFFFE1DC),
    onErrorContainer = Color(0xFF7A1F12),
    surfaceContainerHighest = Color(0xFFFDFCFF),
    surfaceContainerHigh = Color(0xFFFDFCFF),
    surfaceContainer = Color(0xFFFDFCFF),
)

// 暗色模式保持冷紫调：深墨蓝紫底 + 淡紫白字 + 薄荷强调
private val DarkColors = darkColorScheme(
    primary = Color(0xFFF4F5F9),
    onPrimary = Color(0xFF1E2230),
    primaryContainer = Color(0xFF3C3268),
    onPrimaryContainer = Color(0xFFECE8FD),
    secondary = Color(0xFF7DDDB1),
    onSecondary = Color(0xFF06251D),
    secondaryContainer = Color(0xFF214A35),
    onSecondaryContainer = Color(0xFFC9EFDD),
    tertiary = Color(0xFFB9A8FF),
    onTertiary = Color(0xFF22174F),
    surface = Color(0xFF1B1E2A),
    onSurface = Color(0xFFF4F5F9),
    background = Color(0xFF12141C),
    onBackground = Color(0xFFF4F5F9),
    surfaceVariant = Color(0xFF242837),
    onSurfaceVariant = Color(0xFFA8AEC0),
    outline = Color(0xFF3B4052),
    outlineVariant = Color(0xFF2D3142),
    error = Color(0xFFFFB4AB),
    onError = Color(0xFF690005),
    errorContainer = Color(0xFF5C1A14),
    onErrorContainer = Color(0xFFFFDAD6),
    surfaceContainerHighest = Color(0xFF1B1E2A),
    surfaceContainerHigh = Color(0xFF1B1E2A),
    surfaceContainer = Color(0xFF1B1E2A),
)

// 适老化偏大字号
private val MedCheckTypography = Typography(
    titleLarge = TextStyle(fontSize = 28.sp, fontWeight = FontWeight.Bold, letterSpacing = 0.sp),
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

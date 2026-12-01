package com.vigo.photostudio.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

object VigoColors {
    val Background = Color(0xFFFAF3F0)
    val Primary = Color(0xFFE8834F)
    val PrimaryDark = Color(0xFFC9662F)
    val Text = Color(0xFF1E1A18)
    val TextMuted = Color(0xFF7A6E68)
    val Surface = Color(0xFFFFFFFF)
    val Secondary = Color(0xFFF2E7E1)
    val Success = Color(0xFF2E9E5B)
    val Warning = Color(0xFFD99A1E)
    val Error = Color(0xFFD64545)
    val Canvas = Color(0xFF2A2421)
}

private val scheme = lightColorScheme(
    primary = VigoColors.Primary,
    onPrimary = Color.White,
    primaryContainer = VigoColors.Secondary,
    onPrimaryContainer = VigoColors.Text,
    secondary = VigoColors.PrimaryDark,
    onSecondary = Color.White,
    secondaryContainer = VigoColors.Secondary,
    onSecondaryContainer = VigoColors.Text,
    background = VigoColors.Background,
    onBackground = VigoColors.Text,
    surface = VigoColors.Surface,
    onSurface = VigoColors.Text,
    surfaceVariant = VigoColors.Secondary,
    onSurfaceVariant = VigoColors.TextMuted,
    outline = Color(0xFFE2D3CB),
    // Hộp thoại, menu, thẻ dùng các tông surfaceContainer — đặt theo bảng màu VIGO thay cho tím mặc định
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFFDF8F6),
    surfaceContainer = Color(0xFFFBF5F2),
    surfaceContainerHigh = Color(0xFFFAF3F0),
    surfaceContainerHighest = Color(0xFFF2E7E1),
    surfaceTint = VigoColors.Primary,
    error = VigoColors.Error,
)

private val typography = Typography(
    headlineMedium = TextStyle(fontSize = 26.sp, fontWeight = FontWeight.SemiBold, letterSpacing = (-0.3).sp),
    titleLarge = TextStyle(fontSize = 20.sp, fontWeight = FontWeight.SemiBold),
    titleMedium = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.SemiBold),
    bodyLarge = TextStyle(fontSize = 15.sp, lineHeight = 22.sp),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 20.sp),
    labelLarge = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Medium),
    labelMedium = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Medium),
)

private val shapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(24.dp),
)

@Composable
fun VigoTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = scheme, typography = typography, shapes = shapes, content = content)
}

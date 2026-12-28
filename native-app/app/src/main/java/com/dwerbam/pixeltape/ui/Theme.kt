package com.dwerbam.pixeltape.ui

import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

val PixelBg = Color(0xFF0B0218)
val PixelPanel = Color(0xFF170A33)
val PixelCyan = Color(0xFF00E5FF)
val PixelMagenta = Color(0xFFFF2E88)
val PixelYellow = Color(0xFFFFE600)
val PixelGreen = Color(0xFF3DFF7A)
val PixelMuted = Color(0xFF8F86C9)

private val PixelColors = darkColorScheme(
    primary = PixelCyan,
    onPrimary = Color.Black,
    secondary = PixelMagenta,
    tertiary = PixelYellow,
    background = PixelBg,
    onBackground = Color(0xFFE8E6FF),
    surface = PixelPanel,
    onSurface = Color(0xFFE8E6FF),
    surfaceVariant = Color(0xFF2B1260),
    onSurfaceVariant = PixelMuted,
    outline = PixelCyan,
    error = Color(0xFFFF5D5D)
)

@Composable
fun PixelTapeTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = PixelColors,
        typography = Typography(
            bodyLarge = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 16.sp),
            bodyMedium = TextStyle(fontFamily = FontFamily.Monospace, fontSize = 14.sp),
            titleLarge = TextStyle(fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 20.sp),
            labelLarge = TextStyle(fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold, fontSize = 13.sp)
        ),
        content = content
    )
}

package com.meig.link.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

val BrandBlue = Color(0xFF0052D9)
val BrandBlueSoft = Color(0xFFEAF2FF)
val SurfaceBg = Color(0xFFF5F6FA)
val CardWhite = Color(0xFFFFFFFF)
val TextPrimary = Color(0xFF14181F)
val TextSecondary = Color(0xFF6B7280)
val HairlineBorder = Color(0xFFE6E9F0)
val StatusGreen = Color(0xFF10B981)
val StatusGreenSoft = Color(0xFFECFDF5)
val StatusAmber = Color(0xFFF59E0B)
val StatusAmberSoft = Color(0xFFFFFBEB)
val StatusRed = Color(0xFFEF4444)
val StatusRedSoft = Color(0xFFFEF2F2)

private val LightColors = lightColorScheme(
    primary = BrandBlue,
    onPrimary = Color.White,
    primaryContainer = BrandBlueSoft,
    onPrimaryContainer = BrandBlue,
    background = SurfaceBg,
    onBackground = TextPrimary,
    surface = CardWhite,
    onSurface = TextPrimary,
    surfaceVariant = SurfaceBg,
    onSurfaceVariant = TextSecondary,
    outline = HairlineBorder,
    error = StatusRed
)

private val AppTypography = Typography(
    headlineSmall = TextStyle(fontSize = 22.sp, fontWeight = FontWeight.SemiBold, color = TextPrimary),
    titleMedium = TextStyle(fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = TextPrimary),
    titleSmall = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Medium, color = TextPrimary),
    bodyMedium = TextStyle(fontSize = 14.sp, fontWeight = FontWeight.Normal, color = TextPrimary),
    bodySmall = TextStyle(fontSize = 12.sp, fontWeight = FontWeight.Normal, color = TextSecondary),
    labelSmall = TextStyle(fontSize = 11.sp, fontWeight = FontWeight.Medium, color = TextSecondary)
)

@Composable
fun MeiGLinkTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = LightColors,
        typography = AppTypography,
        content = content
    )
}

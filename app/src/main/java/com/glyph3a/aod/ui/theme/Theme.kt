package com.glyph3a.aod.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

val NothingBlack = Color(0xFF000000)
val NothingSurface = Color(0xFF0E0E11)
val NothingCard = Color(0xFF151519)
val NothingBorder = Color(0xFF26262D)
val NothingRed = Color(0xFFD71921)
val NothingWhite = Color(0xFFFFFFFF)
val NothingMuted = Color(0xFF9494A0)
val NothingGreen = Color(0xFF4ADE80)
val NothingAmber = Color(0xFFFBBF24)

private val NothingDarkColors = darkColorScheme(
    primary = NothingRed,
    onPrimary = NothingWhite,
    secondary = Color(0xFFE5E5EC),
    onSecondary = NothingBlack,
    background = NothingBlack,
    onBackground = NothingWhite,
    surface = NothingSurface,
    onSurface = NothingWhite,
    surfaceVariant = NothingCard,
    onSurfaceVariant = NothingMuted,
    outline = NothingBorder
)

private val NothingTypography = Typography(
    headlineSmall = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        letterSpacing = 1.2.sp
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 14.sp
    ),
    labelSmall = TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Medium,
        fontSize = 11.sp,
        letterSpacing = 1.sp
    )
)

@Composable
fun GlyphPulseTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = NothingDarkColors,
        typography = NothingTypography,
        content = content
    )
}

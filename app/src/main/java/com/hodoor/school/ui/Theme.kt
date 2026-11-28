package com.hodoor.school.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.hodoor.school.R

object AppColors {
    val PrimaryDark = Color(0xFF6FD6E8)
    val PrimaryLight = Color(0xFF12809A)
    val Gold = Color(0xFFD8B56D)
    val Success = Color(0xFF7CE3A8)
    val Danger = Color(0xFFF09292)
    val Warning = Color(0xFFF0C987)
    val DarkBg1 = Color(0xFF0B1220)
    val DarkBg2 = Color(0xFF14253E)
    val LightBg1 = Color(0xFFF2F6FA)
    val LightBg2 = Color(0xFFDDE9F3)
    val DarkText = Color(0xFFEAF2F8)
    val LightText = Color(0xFF13222E)
}

val Plex = FontFamily(
    Font(R.font.plex_regular, FontWeight.Normal),
    Font(R.font.plex_medium, FontWeight.Medium),
    Font(R.font.plex_bold, FontWeight.Bold)
)

private fun plexTypography() = Typography(
    headlineLarge = TextStyle(fontFamily = Plex, fontWeight = FontWeight.Bold, fontSize = 28.sp),
    headlineMedium = TextStyle(fontFamily = Plex, fontWeight = FontWeight.Bold, fontSize = 24.sp),
    titleLarge = TextStyle(fontFamily = Plex, fontWeight = FontWeight.Bold, fontSize = 20.sp),
    titleMedium = TextStyle(fontFamily = Plex, fontWeight = FontWeight.Medium, fontSize = 17.sp),
    bodyLarge = TextStyle(fontFamily = Plex, fontWeight = FontWeight.Normal, fontSize = 16.sp),
    bodyMedium = TextStyle(fontFamily = Plex, fontWeight = FontWeight.Normal, fontSize = 14.sp),
    labelLarge = TextStyle(fontFamily = Plex, fontWeight = FontWeight.Medium, fontSize = 15.sp),
    labelMedium = TextStyle(fontFamily = Plex, fontWeight = FontWeight.Medium, fontSize = 13.sp)
)

@Composable
fun HodoorTheme(dark: Boolean, content: @Composable () -> Unit) {
    val scheme = if (dark) darkColorScheme(
        primary = AppColors.PrimaryDark,
        onPrimary = Color(0xFF06222B),
        secondary = AppColors.Gold,
        background = AppColors.DarkBg1,
        onBackground = AppColors.DarkText,
        surface = Color(0xFF101C2E),
        onSurface = AppColors.DarkText,
        error = AppColors.Danger
    ) else lightColorScheme(
        primary = AppColors.PrimaryLight,
        onPrimary = Color.White,
        secondary = AppColors.Gold,
        background = AppColors.LightBg1,
        onBackground = AppColors.LightText,
        surface = Color.White,
        onSurface = AppColors.LightText,
        error = Color(0xFFC24545)
    )
    MaterialTheme(colorScheme = scheme, typography = plexTypography(), content = content)
}

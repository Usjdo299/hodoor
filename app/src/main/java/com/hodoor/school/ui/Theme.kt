package com.hodoor.school.ui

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
    // Muted petrol accent: calm and formal in both themes, no neon, no gold.
    val PrimaryDark = Color(0xFF8FB9CE)
    val PrimaryLight = Color(0xFF33647E)
    val Neutral = Color(0xFF98A2AB)
    // Muted semantics: soft enough for dark glass, legible in light.
    val Success = Color(0xFF7DBB95)
    val Danger = Color(0xFFD98B8B)
    val Warning = Color(0xFFD4A964)
    // Neutral graphite backgrounds with a faint cool cast.
    val DarkBg1 = Color(0xFF0B0E12)
    val DarkBg2 = Color(0xFF151A20)
    val LightBg1 = Color(0xFFF5F7F9)
    val LightBg2 = Color(0xFFE7ECF0)
    val DarkText = Color(0xFFEBEFF2)
    val LightText = Color(0xFF1A222A)
    val DarkSurface = Color(0xFF141A21)
}

val Plex = FontFamily(
    Font(R.font.plex_regular, FontWeight.Normal),
    Font(R.font.plex_medium, FontWeight.Medium),
    Font(R.font.plex_bold, FontWeight.Bold)
)

private fun plexTypography() = Typography(
    headlineLarge = TextStyle(fontFamily = Plex, fontWeight = FontWeight.Bold, fontSize = 28.sp),
    headlineMedium = TextStyle(fontFamily = Plex, fontWeight = FontWeight.Bold, fontSize = 24.sp),
    titleLarge = TextStyle(fontFamily = Plex, fontWeight = FontWeight.Bold, fontSize = 21.sp),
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
        onPrimary = Color(0xFF0E1A21),
        secondary = AppColors.Neutral,
        background = AppColors.DarkBg1,
        onBackground = AppColors.DarkText,
        surface = AppColors.DarkSurface,
        onSurface = AppColors.DarkText,
        error = AppColors.Danger
    ) else lightColorScheme(
        primary = AppColors.PrimaryLight,
        onPrimary = Color.White,
        secondary = Color(0xFF66727C),
        background = AppColors.LightBg1,
        onBackground = AppColors.LightText,
        surface = Color.White,
        onSurface = AppColors.LightText,
        error = Color(0xFFB45454)
    )
    MaterialTheme(colorScheme = scheme, typography = plexTypography(), content = content)
}

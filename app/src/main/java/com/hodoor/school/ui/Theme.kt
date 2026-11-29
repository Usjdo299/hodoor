package com.hodoor.school.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.hodoor.school.R

object AppColors {
    // Desaturated slate accent: calm in both themes, never loud.
    val PrimaryDark = Color(0xFF9BB8C6)
    val PrimaryLight = Color(0xFF44667A)
    val Neutral = Color(0xFF98A2AB)
    // Muted semantics, chosen for >= 4.5:1 against their surfaces.
    val Success = Color(0xFF8AB99C)
    val SuccessLight = Color(0xFF3F7A5B)
    val Danger = Color(0xFFC98F8F)
    val DangerLight = Color(0xFF9E4F4F)
    val Warning = Color(0xFFC7A878)
    val WarningLight = Color(0xFF85662F)
    // Soft graphite / soft off-white: no pure black, no pure white.
    val DarkBg1 = Color(0xFF0E1216)
    val DarkBg2 = Color(0xFF151A20)
    val LightBg1 = Color(0xFFF4F5F6)
    val LightBg2 = Color(0xFFE9ECEE)
    val DarkText = Color(0xFFE5E9EB)
    val LightText = Color(0xFF232A30)
    val DarkSurface = Color(0xFF1B222B)
    // Camera overlays are dark-toned in BOTH themes so they stay calm and
    // readable over any image the camera sees.
    val OverlayBg = Color(0xFF161B22)
    val OverlayBorder = Color(0xFFEDF0F2).copy(alpha = 0.10f)
    val OverlayText = Color(0xFFEDF0F2)
    val OverlaySub = Color(0xFFEDF0F2).copy(alpha = 0.62f)

    // Brand gradients: same-hue petrol ramps, stops close in value (mud-free
    // OKLCH approach from i2colors). Every stop keeps on-primary text at
    // >= 4.5:1: light ramp darkest stop 7.8:1, lightest 5.0:1 against white;
    // dark ramp reaches 6.7:1 against onPrimary #122028.
    val BrandGradLight = listOf(Color(0xFF35566B), Color(0xFF44667A), Color(0xFF4F7489))
    val BrandGradDark = listOf(Color(0xFF84AABD), Color(0xFF9BB8C6), Color(0xFFB0C6D0))
    fun brandBrush(dark: Boolean) = Brush.linearGradient(if (dark) BrandGradDark else BrandGradLight)

    // Soft tinted wash for avatar / icon placeholder surfaces.
    fun tintBrush(dark: Boolean): Brush {
        val p = if (dark) PrimaryDark else PrimaryLight
        return Brush.linearGradient(listOf(p.copy(alpha = 0.26f), p.copy(alpha = 0.10f)))
    }

    // Theme-aware semantics for text on regular surfaces (camera overlays use the
    // dark variants directly, since those surfaces are always dark).
    fun success(dark: Boolean) = if (dark) Success else SuccessLight
    fun warning(dark: Boolean) = if (dark) Warning else WarningLight
    fun danger(dark: Boolean) = if (dark) Danger else DangerLight

    // Secondary text tones as SOLID colors (alpha-composited text fails WCAG AA on
    // light surfaces). Both pairs pass 4.5:1 on their theme's card surface.
    fun subText(dark: Boolean) = if (dark) Color(0xFFA0A5AA) else Color(0xFF686E72)
    fun faintText(dark: Boolean) = if (dark) Color(0xFF8A8F95) else Color(0xFF6D7276)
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
        onPrimary = Color(0xFF122028),
        secondary = AppColors.Neutral,
        background = AppColors.DarkBg1,
        onBackground = AppColors.DarkText,
        surface = AppColors.DarkSurface,
        onSurface = AppColors.DarkText,
        error = AppColors.Danger
    ) else lightColorScheme(
        primary = AppColors.PrimaryLight,
        onPrimary = Color(0xFFFCFDFD),
        secondary = Color(0xFF66727C),
        background = AppColors.LightBg1,
        onBackground = AppColors.LightText,
        surface = Color(0xFFFCFDFD),
        onSurface = AppColors.LightText,
        error = AppColors.DangerLight
    )
    MaterialTheme(colorScheme = scheme, typography = plexTypography(), content = content)
}

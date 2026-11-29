package com.hodoor.school.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Placeholder kept so screen signatures stay stable. There is no backdrop
 *  blur anywhere in the app anymore; every surface below is solid. */
class HazeState

private fun cardBg(dark: Boolean, solid: Boolean) = when {
    solid -> AppColors.OverlayBg
    dark -> AppColors.DarkSurface
    else -> Color(0xFFFCFDFD)
}

private fun cardBorder(dark: Boolean, solid: Boolean) = when {
    solid -> AppColors.OverlayBorder
    dark -> Color.White.copy(alpha = 0.06f)
    else -> Color(0xFF232A30).copy(alpha = 0.07f)
}

/**
 * Solid professional surface. [solid] marks overlays that float over the live
 * camera: dark-toned and opaque in BOTH themes so they stay calm and readable
 * over any camera image.
 */
fun Modifier.glass(haze: HazeState?, shape: Shape, dark: Boolean, solid: Boolean = false): Modifier {
    return this
        .shadow(if (solid) 12.dp else 2.dp, shape, clip = false)
        .clip(shape)
        .background(cardBg(dark, solid))
        .border(1.dp, cardBorder(dark, solid), shape)
}

/** Camera-overlay surface without needing a theme flag. */
fun Modifier.glassOverlay(shape: Shape): Modifier = glass(null, shape, dark = true, solid = true)

@Composable
fun GlassCard(
    haze: HazeState?,
    dark: Boolean,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(20.dp),
    solid: Boolean = false,
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    var m = modifier.glass(haze, shape, dark, solid)
    if (onClick != null) m = m.clip(shape).clickable(onClick = onClick)
    Column(modifier = m, content = content)
}

@Composable
fun GlassTopBar(
    haze: HazeState?,
    dark: Boolean,
    title: String,
    modifier: Modifier = Modifier,
    navigationIcon: ImageVector? = null,
    onNavigateBack: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {}
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .glass(haze, RoundedCornerShape(18.dp), dark)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (navigationIcon != null && onNavigateBack != null) {
            IconButton(onClick = onNavigateBack) {
                Icon(navigationIcon, contentDescription = null, tint = MaterialTheme.colorScheme.onBackground)
            }
            Spacer(Modifier.width(2.dp))
        }
        Text(title, style = MaterialTheme.typography.titleLarge, modifier = Modifier.weight(1f))
        actions()
    }
}

@Composable
fun GlassButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    haze: HazeState? = null,
    dark: Boolean = true,
    icon: ImageVector? = null,
    accent: Boolean = true,
    enabled: Boolean = true
) {
    val shape = RoundedCornerShape(14.dp)
    Row(
        modifier = modifier
            .clip(shape)
            .then(
                when {
                    accent -> Modifier.then(
                        if (enabled) Modifier.background(AppColors.brandBrush(dark))
                        else Modifier.background(MaterialTheme.colorScheme.onBackground.copy(alpha = 0.10f))
                    )
                    else -> Modifier
                        .background(if (dark) Color(0xFF232B35) else Color(0xFFF1F3F4))
                        .border(1.dp, cardBorder(dark, false), shape)
                }
            )
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 18.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        if (icon != null) {
            Icon(
                icon, contentDescription = null,
                tint = if (accent) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp)
            )
            Spacer(Modifier.width(8.dp))
        }
        Text(
            text,
            style = MaterialTheme.typography.labelLarge,
            color = when {
                accent && enabled -> MaterialTheme.colorScheme.onPrimary
                accent -> MaterialTheme.colorScheme.onBackground.copy(alpha = 0.4f)
                else -> MaterialTheme.colorScheme.onBackground
            }
        )
    }
}

@Composable
fun GlassChip(
    text: String,
    selected: Boolean,
    onClick: () -> Unit,
    haze: HazeState?,
    dark: Boolean,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.primary
) {
    val shape = RoundedCornerShape(12.dp)
    Box(
        modifier = modifier
            .clip(shape)
            .then(
                if (selected) Modifier.background(color)
                else Modifier
                    .background(if (dark) Color(0xFF232B35) else Color(0xFFF1F3F4))
                    .border(1.dp, cardBorder(dark, false), shape)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp)
    ) {
        Text(
            text,
            style = MaterialTheme.typography.labelMedium,
            color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onBackground
        )
    }
}

@Composable
fun GlassField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    haze: HazeState?,
    dark: Boolean,
    modifier: Modifier = Modifier,
    singleLine: Boolean = true
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        singleLine = singleLine,
        shape = RoundedCornerShape(14.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = MaterialTheme.colorScheme.primary,
            unfocusedBorderColor = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.18f),
            focusedContainerColor = Color.Transparent,
            unfocusedContainerColor = if (dark) Color(0xFF222A33) else Color(0xFFF3F5F6)
        ),
        modifier = modifier.fillMaxWidth()
    )
}

@Composable
fun GlassSwitch(checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Switch(
        checked = checked,
        onCheckedChange = onCheckedChange,
        colors = SwitchDefaults.colors(
            checkedTrackColor = MaterialTheme.colorScheme.primary,
            checkedThumbColor = Color.White,
            uncheckedTrackColor = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.15f),
            uncheckedBorderColor = Color.Transparent
        )
    )
}

@Composable
fun StatCard(
    haze: HazeState?,
    dark: Boolean,
    value: String,
    label: String,
    color: Color,
    modifier: Modifier = Modifier
) {
    GlassCard(haze, dark, modifier = modifier) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(value, style = MaterialTheme.typography.headlineMedium, color = color)
            Spacer(Modifier.height(4.dp))
            Text(label, style = MaterialTheme.typography.labelMedium,
                color = AppColors.subText(dark),
                textAlign = TextAlign.Center)
        }
    }
}

@Composable
fun CircleIconButton(
    icon: ImageVector,
    onClick: () -> Unit,
    haze: HazeState?,
    dark: Boolean,
    modifier: Modifier = Modifier,
    tint: Color = MaterialTheme.colorScheme.onBackground,
    size: Dp = 42.dp
) {
    Box(
        modifier = modifier
            .size(size)
            .glass(haze, CircleShape, dark)
            .clip(CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(20.dp))
    }
}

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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.chrisbanes.haze.HazeState
import dev.chrisbanes.haze.HazeStyle
import dev.chrisbanes.haze.HazeTint
import dev.chrisbanes.haze.hazeChild

fun Modifier.glass(haze: HazeState?, shape: Shape, dark: Boolean): Modifier {
    // iPhone-style liquid glass: real backdrop blur (haze), milky tint, fine grain,
    // and a light-at-top edge highlight that reads as refraction.
    val tint = if (dark) Color.White.copy(alpha = 0.13f) else Color.White.copy(alpha = 0.60f)
    val base = if (haze != null)
        this.clip(shape).hazeChild(
            haze,
            HazeStyle(
                backgroundColor = if (dark) Color(0xFF0A1020).copy(alpha = 0.30f) else Color.White.copy(alpha = 0.20f),
                tints = listOf(HazeTint(tint)),
                blurRadius = 26.dp,
                noiseFactor = 0.12f
            )
        )
    else this.clip(shape).background(tint)
    return base
        .border(
            width = 1.dp,
            brush = Brush.verticalGradient(
                listOf(
                    Color.White.copy(alpha = if (dark) 0.38f else 0.85f),
                    Color.White.copy(alpha = if (dark) 0.12f else 0.35f),
                    Color.White.copy(alpha = if (dark) 0.05f else 0.20f)
                )
            ),
            shape = shape
        )
}

@Composable
fun GlassCard(
    haze: HazeState?,
    dark: Boolean,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(22.dp),
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    var m = modifier.glass(haze, shape, dark)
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
            .glass(haze, RoundedCornerShape(20.dp), dark)
            .padding(horizontal = 10.dp, vertical = 10.dp),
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
    val shape = RoundedCornerShape(16.dp)
    val bg = when {
        !enabled -> MaterialTheme.colorScheme.onBackground.copy(alpha = 0.08f)
        accent -> MaterialTheme.colorScheme.primary
        else -> Color.Transparent
    }
    Row(
        modifier = modifier
            .clip(shape)
            .then(if (accent) Modifier.background(bg) else Modifier.glass(haze, shape, dark))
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
            color = if (accent) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onBackground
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
    val shape = RoundedCornerShape(14.dp)
    Box(
        modifier = modifier
            .clip(shape)
            .then(if (selected) Modifier.background(color) else Modifier.glass(haze, shape, dark))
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
    val shape = RoundedCornerShape(16.dp)
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        singleLine = singleLine,
        shape = shape,
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = MaterialTheme.colorScheme.primary,
            unfocusedBorderColor = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.2f),
            focusedContainerColor = Color.Transparent,
            unfocusedContainerColor = if (dark) Color.White.copy(alpha = 0.05f) else Color.White.copy(alpha = 0.5f)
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
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.65f),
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

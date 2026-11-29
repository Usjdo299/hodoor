package com.hodoor.school.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.hodoor.school.data.SettingsRepo
import com.hodoor.school.ui.AppColors
import com.hodoor.school.ui.HazeState
import com.hodoor.school.ui.glass

@Composable
fun PinScreen(
    haze: HazeState,
    dark: Boolean,
    settingsRepo: SettingsRepo,
    onSuccess: () -> Unit,
    onCancel: () -> Unit
) {
    val settings by settingsRepo.settings.collectAsState(initial = null)
    var entered by remember { mutableStateOf("") }
    var error by remember { mutableStateOf(false) }
    val correct = settings?.adminPin ?: "1234"

    fun submit() {
        if (entered == correct) onSuccess()
        else { error = true; entered = "" }
    }

    Column(
        Modifier.fillMaxWidth().padding(top = 40.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("رمز دخول الإدارة", style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(6.dp))
        Text(
            if (error) "الرمز غير صحيح" else "أدخل الرمز للمتابعة",
            style = MaterialTheme.typography.bodyMedium,
            color = if (error) AppColors.Danger else MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f)
        )
        Spacer(Modifier.height(18.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            repeat(correct.length.coerceAtLeast(4)) { i ->
                Box(
                    Modifier
                        .size(16.dp)
                        .clip(CircleShape)
                        .background(
                            if (i < entered.length) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onBackground.copy(alpha = 0.2f)
                        )
                )
            }
        }
        Spacer(Modifier.height(26.dp))
        val rows = listOf(listOf("1", "2", "3"), listOf("4", "5", "6"), listOf("7", "8", "9"), listOf("حذف", "0", "دخول"))
        rows.forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                row.forEach { key ->
                    Box(
                        Modifier
                            .padding(vertical = 8.dp)
                            .size(72.dp)
                            .glass(haze, CircleShape, dark)
                            .clip(CircleShape)
                            .clickable {
                                when (key) {
                                    "حذف" -> if (entered.isNotEmpty()) entered = entered.dropLast(1)
                                    "دخول" -> submit()
                                    else -> {
                                        if (entered.length < correct.length) {
                                            entered += key
                                            if (entered.length == correct.length) submit()
                                        }
                                    }
                                }
                            },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            if (key == "دخول") "✓" else key,
                            style = MaterialTheme.typography.titleMedium,
                            color = if (key == "دخول") AppColors.Success else MaterialTheme.colorScheme.onBackground
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        TextButton(onClick = onCancel) { Text("رجوع") }
    }
}

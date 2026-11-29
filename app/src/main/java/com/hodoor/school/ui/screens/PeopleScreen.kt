package com.hodoor.school.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.hodoor.school.App
import com.hodoor.school.data.Person
import com.hodoor.school.data.TYPE_STAFF
import com.hodoor.school.data.TYPE_STUDENT
import com.hodoor.school.ui.*
import dev.chrisbanes.haze.HazeState
import java.io.File

@Composable
fun PeopleScreen(
    haze: HazeState,
    dark: Boolean,
    type: String,
    onTypeChange: (String) -> Unit,
    onAdd: () -> Unit,
    onEdit: (Long) -> Unit,
    onEnroll: (Long) -> Unit
) {
    val context = LocalContext.current
    val app = context.applicationContext as App
    val persons by app.db.dao().personsByType(type).collectAsState(initial = emptyList())
    var query by remember { mutableStateOf("") }

    val filtered = remember(persons, query) {
        if (query.isBlank()) persons
        else persons.filter { it.name.contains(query, true) || it.grade.contains(query, true) || it.roleTitle.contains(query, true) }
    }

    Column(Modifier.fillMaxWidth()) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            GlassChip("الطلاب", type == TYPE_STUDENT, { onTypeChange(TYPE_STUDENT) }, haze, dark)
            GlassChip("المعلمون والموظفون", type == TYPE_STAFF, { onTypeChange(TYPE_STAFF) }, haze, dark)
        }
        Spacer(Modifier.height(10.dp))
        GlassField(query, { query = it }, "بحث بالاسم", haze, dark)
        Spacer(Modifier.height(12.dp))

        if (filtered.isEmpty()) {
            GlassCard(haze, dark, Modifier.fillMaxWidth()) {
                Column(
                    Modifier.fillMaxWidth().padding(28.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Icon(AppIcons.Users, contentDescription = null,
                        tint = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.4f),
                        modifier = Modifier.size(40.dp))
                    Spacer(Modifier.height(10.dp))
                    Text(
                        if (type == TYPE_STUDENT) "لا يوجد طلاب بعد" else "لا يوجد موظفون بعد",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f)
                    )
                    Text("أضف أول شخص وسجّل بصمة وجهه", style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.5f))
                }
            }
        } else {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                items(filtered, key = { it.id }) { p ->
                    PersonRow(p, haze, dark, onEdit = { onEdit(p.id) }, onEnroll = { onEnroll(p.id) })
                }
                item { Spacer(Modifier.height(90.dp)) }
            }
        }
    }

    Box(Modifier.fillMaxSize()) {
        GlassButton(
            text = if (type == TYPE_STUDENT) "إضافة طالب" else "إضافة موظف",
            onClick = onAdd,
            haze = haze, dark = dark,
            icon = AppIcons.Plus,
            modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 116.dp)
        )
    }
}

@Composable
fun PersonRow(p: Person, haze: HazeState, dark: Boolean, onEdit: () -> Unit, onEnroll: () -> Unit) {
    GlassCard(haze, dark, Modifier.fillMaxWidth()) {
        Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
            if (p.photoPath != null && File(p.photoPath).exists()) {
                AsyncImage(
                    model = File(p.photoPath), contentDescription = null,
                    modifier = Modifier.size(52.dp).clip(CircleShape), contentScale = ContentScale.Crop
                )
            } else {
                Box(
                    Modifier.size(52.dp).clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.15f)),
                    contentAlignment = Alignment.Center
                ) {
                    Text(p.name.take(1), style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.primary)
                }
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(p.name, style = MaterialTheme.typography.titleMedium)
                val sub = if (p.type == TYPE_STUDENT)
                    listOf(p.grade, p.section).filter { it.isNotBlank() }.joinToString(" - ")
                else p.roleTitle
                if (sub.isNotBlank()) Text(sub, style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f))
            }
            val enrolledBadge = p.embedding != null
            Box(
                Modifier.clip(RoundedCornerShape(10.dp))
                    .background((if (enrolledBadge) AppColors.Success else AppColors.Warning).copy(alpha = 0.15f))
                    .padding(horizontal = 8.dp, vertical = 5.dp)
            ) {
                Text(
                    if (enrolledBadge) "بصمة مسجلة" else "بدون بصمة",
                    style = MaterialTheme.typography.labelMedium,
                    color = if (enrolledBadge) AppColors.Success else AppColors.Warning
                )
            }
            Spacer(Modifier.width(6.dp))
            IconButton(onClick = onEnroll) {
                Icon(AppIcons.ScanFace, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
            }
            IconButton(onClick = onEdit) {
                Icon(AppIcons.Pencil, contentDescription = null, tint = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f), modifier = Modifier.size(18.dp))
            }
        }
    }
}

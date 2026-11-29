package com.hodoor.school.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.hodoor.school.App
import com.hodoor.school.data.*
import com.hodoor.school.ui.*
import com.hodoor.school.util.Dates
import dev.chrisbanes.haze.HazeState
import kotlinx.coroutines.launch
import java.io.File

@Composable
fun RecordsScreen(
    haze: HazeState,
    dark: Boolean,
    settingsRepo: SettingsRepo
) {
    val context = LocalContext.current
    val app = context.applicationContext as App
    val scope = rememberCoroutineScope()
    val dao = app.db.dao()

    var tab by remember { mutableStateOf(0) } // 0 حضور 1 غياب 2 إجازات
    var date by remember { mutableStateOf(Dates.today()) }
    var typeFilter by remember { mutableStateOf("all") }
    var query by remember { mutableStateOf("") }

    val persons by dao.activePersons().collectAsState(initial = emptyList())
    val attendance by dao.attendanceOn(date).collectAsState(initial = emptyList())
    val leaves by dao.allLeaves().collectAsState(initial = emptyList())
    val settings by settingsRepo.settings.collectAsState(initial = null)

    val personMap = remember(persons) { persons.associateBy { it.id } }

    var absences by remember { mutableStateOf<List<Pair<Person, Boolean>>>(emptyList()) } // person, onLeave
    LaunchedEffect(date, persons, attendance, leaves, typeFilter, query) {
        val attIds = attendance.map { it.personId }.toSet()
        val list = ArrayList<Pair<Person, Boolean>>()
        for (p in persons) {
            if (typeFilter != "all" && p.type != typeFilter) continue
            if (query.isNotBlank() && !p.name.contains(query.trim(), ignoreCase = true)) continue
            if (p.id in attIds) continue
            val onLeave = dao.leaveFor(p.id, date) != null
            list.add(p to onLeave)
        }
        absences = list
    }

    val isWorkday = settings?.workdays?.contains(Dates.dayOfWeek(date)) ?: true

    Column(Modifier.fillMaxWidth()) {
        // date selector
        GlassCard(haze, dark, Modifier.fillMaxWidth()) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = { date = Dates.addDays(date, 1) }) {
                    Icon(AppIcons.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onBackground)
                }
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("${Dates.weekdayAr(date)}  $date", style = MaterialTheme.typography.titleMedium)
                    if (!isWorkday) Text("يوم عطلة", style = MaterialTheme.typography.labelMedium, color = AppColors.Warning)
                }
                IconButton(onClick = { date = Dates.addDays(date, -1) }) {
                    Icon(AppIcons.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.rotate(180f))
                }
            }
        }
        Spacer(Modifier.height(10.dp))

        GlassField(query, { query = it }, "بحث بالاسم في السجل", haze, dark)
        Spacer(Modifier.height(10.dp))

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            GlassChip("الحضور", tab == 0, { tab = 0 }, haze, dark)
            GlassChip("الغياب", tab == 1, { tab = 1 }, haze, dark)
            GlassChip("الإجازات", tab == 2, { tab = 2 }, haze, dark)
        }
        Spacer(Modifier.height(10.dp))

        if (tab != 2) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GlassChip("الكل", typeFilter == "all", { typeFilter = "all" }, haze, dark)
                GlassChip("الطلاب", typeFilter == TYPE_STUDENT, { typeFilter = TYPE_STUDENT }, haze, dark)
                GlassChip("الموظفون", typeFilter == TYPE_STAFF, { typeFilter = TYPE_STAFF }, haze, dark)
            }
            Spacer(Modifier.height(10.dp))
        }

        when (tab) {
            0 -> {
                val rows = attendance.filter { a ->
                    (typeFilter == "all" || personMap[a.personId]?.type == typeFilter) &&
                        (query.isBlank() || personMap[a.personId]?.name?.contains(query.trim(), ignoreCase = true) == true)
                }.sortedBy { it.timeMillis }
                if (rows.isEmpty()) EmptyNote(haze, dark, "لا يوجد حضور مسجل لهذا اليوم")
                else LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(rows, key = { it.id }) { a ->
                        val p = personMap[a.personId] ?: return@items
                        GlassCard(haze, dark, Modifier.fillMaxWidth()) {
                            Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                Avatar(p)
                                Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(p.name, style = MaterialTheme.typography.titleMedium)
                                    Text(Dates.timeOf(a.timeMillis), style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f))
                                }
                                StatusPill(if (a.status == "late") "متأخر" else "حاضر",
                                    if (a.status == "late") AppColors.Warning else AppColors.Success)
                            }
                        }
                    }
                    item { Spacer(Modifier.height(90.dp)) }
                }
            }
            1 -> {
                if (!isWorkday) EmptyNote(haze, dark, "هذا اليوم عطلة، لا يُحسب غياب")
                else if (absences.isEmpty()) EmptyNote(haze, dark, "لا يوجد غياب، الكل حاضر")
                else LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(absences, key = { it.first.id }) { (p, onLeave) ->
                        GlassCard(haze, dark, Modifier.fillMaxWidth()) {
                            Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                Avatar(p)
                                Spacer(Modifier.width(12.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(p.name, style = MaterialTheme.typography.titleMedium)
                                    val sub = if (p.type == TYPE_STUDENT)
                                        listOf(p.grade, p.section).filter { it.isNotBlank() }.joinToString(" - ")
                                    else p.roleTitle
                                    if (sub.isNotBlank()) Text(sub, style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f))
                                }
                                StatusPill(if (onLeave) "مجاز" else "غائب",
                                    if (onLeave) MaterialTheme.colorScheme.primary else AppColors.Danger)
                            }
                        }
                    }
                    item { Spacer(Modifier.height(90.dp)) }
                }
            }
            else -> LeavesTab(haze, dark, persons, leaves, personMap, onDelete = { l ->
                scope.launch { dao.deleteLeave(l) }
            })
        }
    }
}

@Composable
private fun LeavesTab(
    haze: HazeState,
    dark: Boolean,
    persons: List<Person>,
    leaves: List<Leave>,
    personMap: Map<Long, Person>,
    onDelete: (Leave) -> Unit
) {
    val context = LocalContext.current
    val app = context.applicationContext as App
    val scope = rememberCoroutineScope()
    var showAdd by remember { mutableStateOf(false) }

    Box(Modifier.fillMaxSize()) {
        if (leaves.isEmpty()) EmptyNote(haze, dark, "لا توجد إجازات مسجلة")
        else LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            items(leaves, key = { it.id }) { l ->
                val p = personMap[l.personId]
                GlassCard(haze, dark, Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            Modifier.size(44.dp).clip(CircleShape),
                            contentAlignment = Alignment.Center
                        ) { Icon(AppIcons.CalendarDays, contentDescription = null, tint = MaterialTheme.colorScheme.primary) }
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(p?.name ?: "محذوف", style = MaterialTheme.typography.titleMedium)
                            Text("من ${l.fromDate} إلى ${l.toDate}", style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f))
                            if (l.reason.isNotBlank()) Text(l.reason, style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f))
                        }
                        IconButton(onClick = { onDelete(l) }) {
                            Icon(AppIcons.Trash, contentDescription = null, tint = AppColors.Danger, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(90.dp)) }
        }
        GlassButton(
            text = "إضافة إجازة", onClick = { showAdd = true },
            haze = haze, dark = dark, icon = AppIcons.Plus,
            modifier = Modifier.align(Alignment.BottomCenter).navigationBarsPadding().padding(bottom = 116.dp)
        )
    }

    if (showAdd) {
        AddLeaveDialog(haze, dark, persons, onDismiss = { showAdd = false }, onSave = { pid, from, to, reason ->
            scope.launch {
                app.db.dao().insertLeave(Leave(personId = pid, fromDate = from, toDate = to, reason = reason))
                showAdd = false
            }
        })
    }
}

@Composable
private fun AddLeaveDialog(
    haze: HazeState,
    dark: Boolean,
    persons: List<Person>,
    onDismiss: () -> Unit,
    onSave: (Long, String, String, String) -> Unit
) {
    var selected by remember { mutableStateOf(persons.firstOrNull()) }
    var days by remember { mutableStateOf(1) }
    var reason by remember { mutableStateOf("") }
    val from = Dates.today()

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        title = { Text("إضافة إجازة", style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("الشخص", style = MaterialTheme.typography.labelMedium)
                var expanded by remember { mutableStateOf(false) }
                Box {
                    GlassButton(
                        text = selected?.name ?: "اختر", onClick = { expanded = true },
                        haze = null, dark = dark, accent = false, modifier = Modifier.fillMaxWidth()
                    )
                    DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                        persons.forEach { p ->
                            DropdownMenuItem(text = { Text(p.name) }, onClick = { selected = p; expanded = false })
                        }
                    }
                }
                Text("المدة: من اليوم ($from)", style = MaterialTheme.typography.labelMedium)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    GlassButton("-", { if (days > 1) days-- }, haze = null, dark = dark, accent = false)
                    Text("$days ${if (days == 1) "يوم" else "أيام"}", style = MaterialTheme.typography.titleMedium)
                    GlassButton("+", { if (days < 30) days++ }, haze = null, dark = dark, accent = false)
                }
                GlassField(reason, { reason = it }, "السبب (اختياري)", null, dark)
            }
        },
        confirmButton = {
            TextButton(onClick = {
                selected?.let { onSave(it.id, from, Dates.addDays(from, days - 1), reason.trim()) }
            }) { Text("حفظ", color = MaterialTheme.colorScheme.primary) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء") } }
    )
}

@Composable
fun Avatar(p: Person) {
    if (p.photoPath != null && File(p.photoPath).exists()) {
        AsyncImage(model = File(p.photoPath), contentDescription = null,
            modifier = Modifier.size(44.dp).clip(CircleShape), contentScale = ContentScale.Crop)
    } else {
        Box(
            Modifier.size(44.dp).clip(CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Text(p.name.take(1), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
        }
    }
}

@Composable
fun StatusPill(text: String, color: androidx.compose.ui.graphics.Color) {
    Box(
        Modifier.clip(androidx.compose.foundation.shape.RoundedCornerShape(10.dp))
            .background(color.copy(alpha = 0.15f))
            .padding(horizontal = 10.dp, vertical = 6.dp)
    ) {
        Text(text, color = color, style = MaterialTheme.typography.labelLarge)
    }
}

@Composable
fun EmptyNote(haze: HazeState, dark: Boolean, text: String) {
    GlassCard(haze, dark, Modifier.fillMaxWidth()) {
        Box(Modifier.fillMaxWidth().padding(26.dp), contentAlignment = Alignment.Center) {
            Text(text, style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f))
        }
    }
}

package com.hodoor.school.ui.screens

import android.content.Intent
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.hodoor.school.App
import com.hodoor.school.data.*
import com.hodoor.school.ui.*
import com.hodoor.school.util.Dates
import dev.chrisbanes.haze.HazeState
import kotlinx.coroutines.launch

private data class DaySummary(
    val presentStudents: Int, val lateStudents: Int, val absentStudents: Int, val leaveStudents: Int,
    val presentStaff: Int, val lateStaff: Int, val absentStaff: Int, val leaveStaff: Int
)

@Composable
fun ReportsScreen(
    haze: HazeState,
    dark: Boolean,
    settingsRepo: SettingsRepo
) {
    val context = LocalContext.current
    val app = context.applicationContext as App
    val scope = rememberCoroutineScope()
    val dao = app.db.dao()

    val persons by dao.activePersons().collectAsState(initial = emptyList())
    val settings by settingsRepo.settings.collectAsState(initial = null)
    var summary by remember { mutableStateOf<DaySummary?>(null) }
    var monthRows by remember { mutableStateOf<List<Triple<Person, Int, Int>>>(emptyList()) } // person, attendedDays, absentDays

    LaunchedEffect(persons, settings) {
        val today = Dates.today()
        val att = dao.attendanceOnSync(today)
        val attMap = att.associateBy { it.personId }
        var ps = 0; var ls = 0; var as_ = 0; var vs = 0
        var pt = 0; var lt = 0; var at = 0; var vt = 0
        for (p in persons) {
            val a = attMap[p.id]
            val onLeave = dao.leaveFor(p.id, today) != null
            if (p.type == TYPE_STUDENT) {
                when {
                    a?.status == "late" -> ls++
                    a != null -> ps++
                    onLeave -> vs++
                    else -> as_++
                }
            } else {
                when {
                    a?.status == "late" -> lt++
                    a != null -> pt++
                    onLeave -> vt++
                    else -> at++
                }
            }
        }
        summary = DaySummary(ps, ls, as_, vs, pt, lt, at, vt)

        // month stats
        val monthStart = today.substring(0, 8) + "01"
        val monthAtt = dao.attendanceBetween(monthStart, today)
        val byPerson = monthAtt.groupBy { it.personId }
        val rows = ArrayList<Triple<Person, Int, Int>>()
        for (p in persons) {
            val days = byPerson[p.id]?.size ?: 0
            // rough absence count: workdays so far minus attended (skip leave math here)
            var workdays = 0
            var d = monthStart
            while (d <= today) {
                if (settings?.workdays?.contains(Dates.dayOfWeek(d)) != false) workdays++
                d = Dates.addDays(d, 1)
            }
            rows.add(Triple(p, days, (workdays - days).coerceAtLeast(0)))
        }
        monthRows = rows.sortedBy { it.first.name }
    }

    val s = summary
    Column(
        Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
    ) {
        Text("ملخص اليوم", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(10.dp))
        if (s != null) {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatCard(haze, dark, "${s.presentStudents}", "طلاب حاضر", AppColors.Success, Modifier.weight(1f))
                StatCard(haze, dark, "${s.lateStudents}", "متأخر", AppColors.Warning, Modifier.weight(1f))
                StatCard(haze, dark, "${s.absentStudents}", "غائب", AppColors.Danger, Modifier.weight(1f))
                StatCard(haze, dark, "${s.leaveStudents}", "مجاز", MaterialTheme.colorScheme.primary, Modifier.weight(1f))
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                StatCard(haze, dark, "${s.presentStaff}", "موظفون حاضر", AppColors.Success, Modifier.weight(1f))
                StatCard(haze, dark, "${s.lateStaff}", "متأخر", AppColors.Warning, Modifier.weight(1f))
                StatCard(haze, dark, "${s.absentStaff}", "غائب", AppColors.Danger, Modifier.weight(1f))
                StatCard(haze, dark, "${s.leaveStaff}", "مجاز", MaterialTheme.colorScheme.primary, Modifier.weight(1f))
            }
        }
        Spacer(Modifier.height(14.dp))

        GlassButton(
            text = "مشاركة ملخص اليوم",
            onClick = {
                val cur = summary ?: return@GlassButton
                val st = settings
                val text = buildString {
                    appendLine("تقرير الحضور - ${st?.schoolName ?: "المدرسة"}")
                    appendLine("${Dates.weekdayAr(Dates.today())} ${Dates.today()}")
                    appendLine("")
                    appendLine("الطلاب: حاضر ${cur.presentStudents}، متأخر ${cur.lateStudents}، غائب ${cur.absentStudents}، مجاز ${cur.leaveStudents}")
                    appendLine("الموظفون: حاضر ${cur.presentStaff}، متأخر ${cur.lateStaff}، غائب ${cur.absentStaff}، مجاز ${cur.leaveStaff}")
                }
                val intent = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TEXT, text)
                }
                context.startActivity(Intent.createChooser(intent, null))
            },
            haze = haze, dark = dark, icon = AppIcons.Share2, accent = false,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(16.dp))

        Text("سجل الشهر الحالي", style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(10.dp))
        GlassCard(haze, dark, Modifier.fillMaxWidth()) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (monthRows.isEmpty()) {
                    Text("لا توجد بيانات بعد", color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f))
                }
                monthRows.forEach { (p, attended, absent) ->
                    Row(Modifier.fillMaxWidth()) {
                        Column(Modifier.weight(1f)) {
                            Text(p.name, style = MaterialTheme.typography.bodyLarge)
                            Text(
                                if (p.type == TYPE_STUDENT) "طالب" else p.roleTitle.ifBlank { "موظف" },
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.55f)
                            )
                        }
                        Text("حضور $attended", style = MaterialTheme.typography.labelMedium, color = AppColors.Success)
                        Spacer(Modifier.width(10.dp))
                        Text("غياب $absent", style = MaterialTheme.typography.labelMedium, color = AppColors.Danger)
                    }
                    Divider(color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.08f))
                }
            }
        }
        Spacer(Modifier.height(110.dp))
    }
}

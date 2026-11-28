package com.hodoor.school.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.hodoor.school.App
import com.hodoor.school.data.Person
import com.hodoor.school.data.TYPE_STAFF
import com.hodoor.school.data.TYPE_STUDENT
import com.hodoor.school.ui.*
import dev.chrisbanes.haze.HazeState
import kotlinx.coroutines.launch

@Composable
fun PersonEditScreen(
    haze: HazeState,
    dark: Boolean,
    type: String,
    personId: Long,
    onDone: () -> Unit,
    onEnroll: (Long) -> Unit,
    onDeleted: () -> Unit
) {
    val context = LocalContext.current
    val app = context.applicationContext as App
    val scope = rememberCoroutineScope()

    var name by remember { mutableStateOf("") }
    var grade by remember { mutableStateOf("") }
    var section by remember { mutableStateOf("") }
    var roleTitle by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var loaded by remember { mutableStateOf(personId == 0L) }
    var hasFace by remember { mutableStateOf(false) }

    LaunchedEffect(personId) {
        if (personId != 0L) {
            app.db.dao().personById(personId)?.let { p ->
                name = p.name; grade = p.grade; section = p.section
                roleTitle = p.roleTitle; phone = p.phone
                hasFace = p.embedding != null
                loaded = true
            }
        }
    }

    if (!loaded) return

    Column(
        Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
    ) {
        GlassCard(haze, dark, Modifier.fillMaxWidth()) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                GlassField(name, { name = it }, if (type == TYPE_STUDENT) "اسم الطالب" else "الاسم", haze, dark)
                if (type == TYPE_STUDENT) {
                    GlassField(grade, { grade = it }, "الصف (مثال: الأول متوسط)", haze, dark)
                    GlassField(section, { section = it }, "الشعبة (مثال: أ)", haze, dark)
                } else {
                    GlassField(roleTitle, { roleTitle = it }, "المسمى (مثال: معلم رياضيات)", haze, dark)
                }
                GlassField(phone, { phone = it }, if (type == TYPE_STUDENT) "هاتف ولي الأمر (اختياري)" else "الهاتف (اختياري)", haze, dark)
            }
        }
        Spacer(Modifier.height(14.dp))

        GlassButton(
            text = if (personId == 0L) "حفظ" else "حفظ التعديلات",
            onClick = {
                scope.launch {
                    val dao = app.db.dao()
                    if (personId == 0L) {
                        val id = dao.insertPerson(Person(type = type, name = name.trim(), grade = grade.trim(),
                            section = section.trim(), roleTitle = roleTitle.trim(), phone = phone.trim()))
                        onEnroll(id)
                    } else {
                        dao.personById(personId)?.let {
                            dao.updatePerson(it.copy(name = name.trim(), grade = grade.trim(),
                                section = section.trim(), roleTitle = roleTitle.trim(), phone = phone.trim()))
                        }
                        onDone()
                    }
                }
            },
            haze = haze, dark = dark, icon = AppIcons.Check,
            enabled = name.isNotBlank(),
            modifier = Modifier.fillMaxWidth()
        )

        if (personId != 0L) {
            Spacer(Modifier.height(10.dp))
            GlassButton(
                text = if (hasFace) "إعادة تسجيل البصمة" else "تسجيل بصمة الوجه",
                onClick = { onEnroll(personId) },
                haze = haze, dark = dark, icon = AppIcons.ScanFace, accent = false,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(Modifier.height(10.dp))
            GlassButton(
                text = "حذف",
                onClick = { scope.launch { app.db.dao().deletePerson(personId); onDeleted() } },
                haze = haze, dark = dark, icon = AppIcons.Trash, accent = false,
                modifier = Modifier.fillMaxWidth()
            )
        }
        Spacer(Modifier.height(110.dp))
    }
}

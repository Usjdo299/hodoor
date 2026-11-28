package com.hodoor.school.ui.screens

import android.graphics.Bitmap
import androidx.camera.core.CameraSelector
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import coil.compose.AsyncImage
import com.hodoor.school.App
import com.hodoor.school.camera.CameraPreview
import com.hodoor.school.data.Attendance
import com.hodoor.school.data.Person
import com.hodoor.school.data.SettingsRepo
import com.hodoor.school.ml.FaceEngine
import com.hodoor.school.ui.*
import com.hodoor.school.util.Dates
import dev.chrisbanes.haze.HazeState
import kotlinx.coroutines.*
import java.io.File

sealed class GateResult {
    data class Known(val person: Person, val status: String, val similarity: Float) : GateResult()
    object Unknown : GateResult()
}

@Composable
fun GateScreen(
    haze: HazeState,
    dark: Boolean,
    settingsRepo: SettingsRepo,
    engine: FaceEngine,
    onToggleTheme: () -> Unit,
    onAdmin: () -> Unit
) {
    val context = LocalContext.current
    val app = context.applicationContext as App
    val scope = rememberCoroutineScope()
    val settings by settingsRepo.settings.collectAsState(initial = null)

    var lensFacing by remember { mutableStateOf(CameraSelector.LENS_FACING_FRONT) }
    var enrolled by remember { mutableStateOf<List<Pair<Long, FloatArray>>>(emptyList()) }
    var facePresent by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<GateResult?>(null) }
    var busy by remember { mutableStateOf(false) }
    var unknownStrikes by remember { mutableStateOf(0) }
    var lastAttempt by remember { mutableStateOf(0L) }

    LaunchedEffect(Unit) {
        try {
            val dao = app.db.dao()
            enrolled = dao.enrolledPersons().mapNotNull { p ->
                p.embedding?.let { p.id to engine.fromBytes(it) }
            }
        } catch (_: Exception) { }
    }

    // auto-clear result card
    LaunchedEffect(result) {
        if (result != null) {
            delay(4000)
            result = null
            unknownStrikes = 0
        }
    }

    Box(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        CameraPreview(lensFacing = lensFacing, onFrame = { proxy ->
            try {
                val now = System.currentTimeMillis()
                if (result != null || busy) { proxy.close(); return@CameraPreview }
                val bmp = engine.frameToBitmap(proxy)
                proxy.close()
                val faces = engine.detect(bmp)
                val face = faces.maxByOrNull { it.box.width() }
                facePresent = face != null
                if (face == null || now - lastAttempt < 700) { bmp.recycle(); return@CameraPreview }
                lastAttempt = now
                busy = true
                scope.launch(Dispatchers.Default) {
                    try {
                        val crop = engine.alignAndCrop(bmp, face)
                        bmp.recycle()
                        if (crop == null || enrolled.isEmpty()) {
                            bmp.recycle()
                            busy = false; return@launch
                        }
                        val emb = engine.embed(crop)
                        crop.recycle()
                        val dao = app.db.dao()
                        val m = engine.matchWithMargin(emb, enrolled, settings?.threshold ?: 0.75f, 0.05f)
                        if (m != null) {
                            unknownStrikes = 0
                            val person = dao.personById(m.personId)
                            if (person != null) {
                                val today = Dates.today()
                                val existing = dao.attendanceFor(person.id, today)
                                val status = if (existing != null) "recorded"
                                else {
                                    val cur = settings
                                    val limit = (cur?.startHour ?: 8) * 60 + (cur?.startMinute ?: 0) + (cur?.graceMinutes ?: 10)
                                    val late = Dates.minutesNow() > limit
                                    dao.insertAttendance(
                                        Attendance(personId = person.id, date = today,
                                            timeMillis = Dates.nowMillis(), status = if (late) "late" else "present")
                                    )
                                    if (late) "late" else "present"
                                }
                                result = GateResult.Known(person, status, m.similarity)
                            }
                        } else {
                            unknownStrikes++
                            if (unknownStrikes >= 3) {
                                result = GateResult.Unknown
                                unknownStrikes = 0
                            }
                        }
                    } catch (_: Exception) {
                    } finally {
                        busy = false
                    }
                }
            } catch (e: Exception) {
                try { proxy.close() } catch (_: Exception) {}
            }
        }, modifier = Modifier.fillMaxSize())

        // top bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(14.dp)
                .glass(haze, RoundedCornerShape(20.dp), dark)
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(AppIcons.ScanFace, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(26.dp))
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(settings?.schoolName ?: "حضور", style = MaterialTheme.typography.titleMedium)
                Text(
                    if (enrolled.isEmpty()) "لا توجد بصمات مسجلة" else "المسجلون: ${enrolled.size}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f)
                )
            }
            IconButton(onClick = onToggleTheme) {
                Icon(if (dark) AppIcons.Sun else AppIcons.Moon, contentDescription = null, tint = MaterialTheme.colorScheme.onBackground)
            }
            IconButton(onClick = { lensFacing = if (lensFacing == CameraSelector.LENS_FACING_FRONT) CameraSelector.LENS_FACING_BACK else CameraSelector.LENS_FACING_FRONT }) {
                Icon(AppIcons.RefreshCcw, contentDescription = null, tint = MaterialTheme.colorScheme.onBackground)
            }
            IconButton(onClick = onAdmin) {
                Icon(AppIcons.ShieldCheck, contentDescription = null, tint = AppColors.Gold)
            }
        }

        // scan frame + guidance, centered as one block
        Column(
            modifier = Modifier.align(Alignment.Center).padding(bottom = 70.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
        Box(modifier = Modifier.size(250.dp)) {
            val c = when {
                result is GateResult.Known -> AppColors.Success
                result is GateResult.Unknown -> AppColors.Danger
                facePresent -> MaterialTheme.colorScheme.primary
                else -> MaterialTheme.colorScheme.onBackground.copy(alpha = 0.5f)
            }
            androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
                val l = 48f; val t = 9f
                drawLine(c, androidx.compose.ui.geometry.Offset(0f, 0f), androidx.compose.ui.geometry.Offset(l, 0f), t)
                drawLine(c, androidx.compose.ui.geometry.Offset(0f, 0f), androidx.compose.ui.geometry.Offset(0f, l), t)
                drawLine(c, androidx.compose.ui.geometry.Offset(size.width, 0f), androidx.compose.ui.geometry.Offset(size.width - l, 0f), t)
                drawLine(c, androidx.compose.ui.geometry.Offset(size.width, 0f), androidx.compose.ui.geometry.Offset(size.width, l), t)
                drawLine(c, androidx.compose.ui.geometry.Offset(0f, size.height), androidx.compose.ui.geometry.Offset(l, size.height), t)
                drawLine(c, androidx.compose.ui.geometry.Offset(0f, size.height), androidx.compose.ui.geometry.Offset(0f, size.height - l), t)
                drawLine(c, androidx.compose.ui.geometry.Offset(size.width, size.height), androidx.compose.ui.geometry.Offset(size.width - l, size.height), t)
                drawLine(c, androidx.compose.ui.geometry.Offset(size.width, size.height), androidx.compose.ui.geometry.Offset(size.width, size.height - l), t)
            }
        }

        Spacer(Modifier.height(20.dp))
        Box(
            Modifier
                .glass(haze, RoundedCornerShape(50), dark)
                .padding(horizontal = 20.dp, vertical = 10.dp)
        ) {
            Text(
                if (facePresent) "ثبّت وجهك أمام الكاميرا" else "ضع وجهك داخل الإطار",
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White.copy(alpha = 0.92f)
            )
        }
        }

        // result card
        result?.let { r ->
            GlassCard(
                haze, dark,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(start = 16.dp, end = 16.dp, bottom = 128.dp)
                    .fillMaxWidth()
            ) {
                when (r) {
                    is GateResult.Known -> Row(
                        Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (r.person.photoPath != null && File(r.person.photoPath).exists()) {
                            AsyncImage(
                                model = File(r.person.photoPath),
                                contentDescription = null,
                                modifier = Modifier.size(64.dp).clip(CircleShape),
                                contentScale = ContentScale.Crop
                            )
                        } else {
                            Box(
                                Modifier.size(64.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary.copy(alpha = 0.2f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(AppIcons.Users, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            }
                        }
                        Spacer(Modifier.width(14.dp))
                        Column(Modifier.weight(1f)) {
                            Text("أهلاً ${r.person.name}", style = MaterialTheme.typography.titleMedium)
                            val sub = if (r.person.type == "student")
                                "${r.person.grade} - ${r.person.section}".trim(' ', '-')
                            else r.person.roleTitle
                            if (sub.isNotBlank()) Text(sub, style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.65f))
                            Text(Dates.timeOf(Dates.nowMillis()), style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.5f))
                        }
                        val (txt, col) = when (r.status) {
                            "present" -> "حاضر" to AppColors.Success
                            "late" -> "متأخر" to AppColors.Warning
                            else -> "مسجل مسبقاً" to MaterialTheme.colorScheme.primary
                        }
                        Box(
                            Modifier.clip(RoundedCornerShape(12.dp)).background(col.copy(alpha = 0.18f)).padding(horizontal = 12.dp, vertical = 8.dp)
                        ) { Text(txt, color = col, style = MaterialTheme.typography.labelLarge) }
                    }
                    GateResult.Unknown -> Row(
                        Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            Modifier.size(64.dp).clip(CircleShape).background(AppColors.Danger.copy(alpha = 0.15f)),
                            contentAlignment = Alignment.Center
                        ) { Icon(AppIcons.UserX, contentDescription = null, tint = AppColors.Danger) }
                        Spacer(Modifier.width(14.dp))
                        Column {
                            Text("غير مسجل", style = MaterialTheme.typography.titleMedium, color = AppColors.Danger)
                            Text("راجع إدارة المدرسة لتسجيل بصمتك", style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.65f))
                        }
                    }
                }
            }
        }
    }
}

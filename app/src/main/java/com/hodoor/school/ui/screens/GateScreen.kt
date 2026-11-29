package com.hodoor.school.ui.screens

import android.graphics.Bitmap
import androidx.camera.core.CameraSelector
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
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
    var confirmCandidates by remember { mutableStateOf<List<Person>?>(null) }
    val votes = remember { mutableStateListOf<Long?>() }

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
            votes.clear()
        }
    }
    LaunchedEffect(confirmCandidates) {
        if (confirmCandidates != null) {
            delay(8000)
            confirmCandidates = null
            votes.clear()
        }
    }

    suspend fun recordAttendance(person: Person, sim: Float) {
        val dao = app.db.dao()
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
        result = GateResult.Known(person, status, sim)
        votes.clear()
    }

    Box(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        CameraPreview(lensFacing = lensFacing, onFrame = { proxy ->
            try {
                val now = System.currentTimeMillis()
                if (result != null || confirmCandidates != null || busy) { proxy.close(); return@CameraPreview }
                val bmp = engine.frameToBitmap(proxy)
                proxy.close()
                val faces = engine.detect(bmp)
                val face = faces.maxByOrNull { it.box.width() }
                facePresent = face != null
                if (face == null || now - lastAttempt < 700) { bmp.recycle(); return@CameraPreview }
                // too small / too far: not a usable sample, ignore the frame entirely
                if (face.box.width() < bmp.width * 0.15f) { bmp.recycle(); return@CameraPreview }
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
                        val thr = settings?.threshold ?: 0.72f
                        val (top, second) = engine.topTwo(emb, enrolled)

                        // very strong match: accept in a single frame (no need to wait for voting)
                        if (top != null && top.similarity >= thr + 0.08f &&
                            (second == null || top.similarity - second.similarity >= 0.06f)
                        ) {
                            val person = dao.personById(top.personId)
                            if (person != null) {
                                unknownStrikes = 0
                                votes.clear()
                                recordAttendance(person, top.similarity)
                            }
                        } else if (top != null && second != null && top.personId != second.personId &&
                            top.similarity >= thr && second.similarity >= thr - 0.05f &&
                            top.similarity - second.similarity < 0.06f
                        ) {
                            // two enrolled people too close: never guess, ask for a tap
                            val p1 = dao.personById(top.personId)
                            val p2 = dao.personById(second.personId)
                            if (p1 != null && p2 != null && confirmCandidates == null) {
                                confirmCandidates = listOf(p1, p2)
                            }
                        } else {
                            // multi-frame voting: same person in 3 of the last 5 usable frames wins
                            votes.add(if (top != null && top.similarity >= thr) top.personId else null)
                            if (votes.size > 5) votes.removeAt(0)
                            val counts = votes.groupingBy { it }.eachCount()
                            val winner = counts.filterKeys { it != null }.maxByOrNull { it.value }
                            if (winner != null && winner.value >= 3) {
                                unknownStrikes = 0
                                val person = dao.personById(winner.key!!)
                                if (person != null) recordAttendance(person, top?.similarity ?: 0f)
                            } else if ((counts[null] ?: 0) >= 4) {
                                votes.clear()
                                unknownStrikes++
                                if (unknownStrikes >= 2) {
                                    result = GateResult.Unknown
                                    unknownStrikes = 0
                                }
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
                .glass(haze, RoundedCornerShape(20.dp), dark, solid = true)
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                Modifier.size(38.dp).clip(RoundedCornerShape(12.dp)).background(AppColors.brandBrush(true)),
                contentAlignment = Alignment.Center
            ) {
                Icon(AppIcons.ScanFace, contentDescription = null, tint = Color(0xFF122028), modifier = Modifier.size(22.dp))
            }
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(settings?.schoolName ?: "حضور", style = MaterialTheme.typography.titleMedium, color = AppColors.OverlayText)
                Text(
                    if (enrolled.isEmpty()) "لا توجد بصمات مسجلة" else "المسجلون: ${enrolled.size}",
                    style = MaterialTheme.typography.labelMedium,
                    color = AppColors.OverlaySub
                )
            }
            IconButton(onClick = onToggleTheme) {
                Icon(if (dark) AppIcons.Sun else AppIcons.Moon, contentDescription = null, tint = AppColors.OverlayText)
            }
            IconButton(onClick = { lensFacing = if (lensFacing == CameraSelector.LENS_FACING_FRONT) CameraSelector.LENS_FACING_BACK else CameraSelector.LENS_FACING_FRONT }) {
                Icon(AppIcons.RefreshCcw, contentDescription = null, tint = AppColors.OverlayText)
            }
            IconButton(onClick = onAdmin) {
                Icon(AppIcons.ShieldCheck, contentDescription = null, tint = AppColors.PrimaryDark)
            }
        }

        // scan frame + guidance, centered as one block
        Column(
            modifier = Modifier.align(Alignment.Center).padding(bottom = 70.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
        Box(modifier = Modifier.size(250.dp)) {
            // Brand gradient frame while scanning; solid semantics for results.
            val frameBrush: Brush = when {
                result is GateResult.Known -> SolidColor(AppColors.Success)
                result is GateResult.Unknown -> SolidColor(AppColors.Danger)
                facePresent -> Brush.linearGradient(AppColors.BrandGradDark)
                else -> SolidColor(AppColors.OverlayText.copy(alpha = 0.45f))
            }
            androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
                val l = 48f; val t = 9f
                drawLine(frameBrush, androidx.compose.ui.geometry.Offset(0f, 0f), androidx.compose.ui.geometry.Offset(l, 0f), t)
                drawLine(frameBrush, androidx.compose.ui.geometry.Offset(0f, 0f), androidx.compose.ui.geometry.Offset(0f, l), t)
                drawLine(frameBrush, androidx.compose.ui.geometry.Offset(size.width, 0f), androidx.compose.ui.geometry.Offset(size.width - l, 0f), t)
                drawLine(frameBrush, androidx.compose.ui.geometry.Offset(size.width, 0f), androidx.compose.ui.geometry.Offset(size.width, l), t)
                drawLine(frameBrush, androidx.compose.ui.geometry.Offset(0f, size.height), androidx.compose.ui.geometry.Offset(l, size.height), t)
                drawLine(frameBrush, androidx.compose.ui.geometry.Offset(0f, size.height), androidx.compose.ui.geometry.Offset(0f, size.height - l), t)
                drawLine(frameBrush, androidx.compose.ui.geometry.Offset(size.width, size.height), androidx.compose.ui.geometry.Offset(size.width - l, size.height), t)
                drawLine(frameBrush, androidx.compose.ui.geometry.Offset(size.width, size.height), androidx.compose.ui.geometry.Offset(size.width, size.height - l), t)
            }
        }

        Spacer(Modifier.height(20.dp))
        Box(
            Modifier
                .glass(haze, RoundedCornerShape(50), dark, solid = true)
                .padding(horizontal = 20.dp, vertical = 10.dp)
        ) {
            Text(
                if (facePresent) "ثبّت وجهك أمام الكاميرا" else "ضع وجهك داخل الإطار",
                style = MaterialTheme.typography.bodyMedium,
                color = AppColors.OverlayText
            )
        }
        }

        // result card: solid glass so text stays readable over the live camera
        AnimatedVisibility(
            visible = result != null,
            modifier = Modifier.align(Alignment.BottomCenter),
            enter = slideInVertically(initialOffsetY = { it / 3 }) + fadeIn(),
            exit = slideOutVertically(targetOffsetY = { it / 3 }) + fadeOut()
        ) {
        result?.let { r ->
            GlassCard(
                haze, dark,
                modifier = Modifier
                    .padding(start = 16.dp, end = 16.dp, bottom = 128.dp)
                    .fillMaxWidth(),
                solid = true
            ) {
                when (r) {
                    is GateResult.Known -> {
                        val (txt, col) = when (r.status) {
                            "present" -> "حاضر" to AppColors.Success
                            "late" -> "متأخر" to AppColors.Warning
                            else -> "مسجل مسبقاً" to MaterialTheme.colorScheme.primary
                        }
                        Row(
                            Modifier.padding(18.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            // avatar with a status ring
                            Box(contentAlignment = Alignment.Center) {
                                Box(
                                    Modifier.size(76.dp).clip(CircleShape)
                                        .border(2.dp, col.copy(alpha = 0.7f), CircleShape)
                                )
                                if (r.person.photoPath != null && File(r.person.photoPath).exists()) {
                                    AsyncImage(
                                        model = File(r.person.photoPath),
                                        contentDescription = null,
                                        modifier = Modifier.size(66.dp).clip(CircleShape),
                                        contentScale = ContentScale.Crop
                                    )
                                } else {
                                    Box(
                                        Modifier.size(66.dp).clip(CircleShape).background(AppColors.tintBrush(true)),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(AppIcons.Users, contentDescription = null, tint = AppColors.PrimaryDark)
                                    }
                                }
                            }
                            Spacer(Modifier.width(16.dp))
                            Column(Modifier.weight(1f)) {
                                Text("أهلاً ${r.person.name}", style = MaterialTheme.typography.titleLarge, color = AppColors.OverlayText)
                                val sub = if (r.person.type == "student")
                                    "${r.person.grade} - ${r.person.section}".trim(' ', '-')
                                else r.person.roleTitle
                                if (sub.isNotBlank()) Text(sub, style = MaterialTheme.typography.bodyMedium,
                                    color = AppColors.OverlaySub)
                                Spacer(Modifier.height(2.dp))
                                Text(Dates.timeOf(Dates.nowMillis()), style = MaterialTheme.typography.labelMedium,
                                    color = AppColors.OverlaySub.copy(alpha = 0.75f))
                            }
                            Box(
                                Modifier.clip(RoundedCornerShape(12.dp))
                                    .background(col.copy(alpha = 0.14f))
                                    .border(1.dp, col.copy(alpha = 0.45f), RoundedCornerShape(12.dp))
                                    .padding(horizontal = 12.dp, vertical = 8.dp)
                            ) { Text(txt, color = col, style = MaterialTheme.typography.labelLarge) }
                        }
                    }
                    GateResult.Unknown -> Row(
                        Modifier.padding(18.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            Modifier.size(64.dp).clip(CircleShape).background(AppColors.Danger.copy(alpha = 0.13f))
                                .border(1.dp, AppColors.Danger.copy(alpha = 0.4f), CircleShape),
                            contentAlignment = Alignment.Center
                        ) { Icon(AppIcons.UserX, contentDescription = null, tint = AppColors.Danger) }
                        Spacer(Modifier.width(16.dp))
                        Column {
                            Text("غير مسجل", style = MaterialTheme.typography.titleMedium, color = AppColors.Danger)
                            Text("راجع إدارة المدرسة لتسجيل بصمتك", style = MaterialTheme.typography.bodyMedium,
                                color = AppColors.OverlaySub)
                            Text("إن كنت مسجلاً مسبقاً: اقترب من الكاميرا، أو أعد تسجيل بصمتك من صفحتك لتحديثها", style = MaterialTheme.typography.bodySmall,
                                color = AppColors.OverlaySub.copy(alpha = 0.75f))
                        }
                    }
                }
            }
        }
        }

        // ambiguity card: two people too similar, never guess
        confirmCandidates?.let { cands ->
            GlassCard(
                haze, dark,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(start = 16.dp, end = 16.dp, bottom = 128.dp)
                    .fillMaxWidth(),
                solid = true
            ) {
                Column(Modifier.padding(18.dp)) {
                    Text("التشابه عالٍ بين شخصين، أكّد من بالكاميرا:",
                        style = MaterialTheme.typography.titleMedium, color = AppColors.Warning)
                    Spacer(Modifier.height(12.dp))
                    cands.forEach { person ->
                        Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(vertical = 4.dp)) {
                            if (person.photoPath != null && File(person.photoPath).exists()) {
                                AsyncImage(
                                    model = File(person.photoPath), contentDescription = null,
                                    modifier = Modifier.size(44.dp).clip(CircleShape), contentScale = ContentScale.Crop
                                )
                            } else {
                                Box(
                                    Modifier.size(44.dp).clip(CircleShape).background(AppColors.tintBrush(true)),
                                    contentAlignment = Alignment.Center
                                ) { Icon(AppIcons.Users, contentDescription = null, tint = AppColors.PrimaryDark) }
                            }
                            Spacer(Modifier.width(12.dp))
                            Text(person.name, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, color = AppColors.OverlayText)
                            GlassButton("هذا هو", {
                                scope.launch(Dispatchers.Default) {
                                    confirmCandidates = null
                                    recordAttendance(person, 0f)
                                }
                            }, haze = haze, dark = dark)
                        }
                    }
                }
            }
        }
    }
}

package com.hodoor.school.ui.screens

import android.graphics.Bitmap
import androidx.camera.core.CameraSelector
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.hodoor.school.App
import com.hodoor.school.camera.CameraPreview
import com.hodoor.school.ml.FaceEngine
import com.hodoor.school.ui.*
import dev.chrisbanes.haze.HazeState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.io.File
import java.io.FileOutputStream

private val POSES = listOf(
    "انظر إلى الكاميرا مباشرة",
    "أدر وجهك ببطء إلى اليمين",
    "أدر وجهك ببطء إلى اليسار",
    "ارفع رأسك قليلاً للأعلى",
    "أخفض رأسك قليلاً للأسفل",
    "أمِل رأسك قليلاً نحو كتفك الأيمن",
    "أمِل رأسك قليلاً نحو كتفك الأيسر",
    "ابتسم ابتسامة خفيفة",
    "ارجع لوضعك الطبيعي وانظر للكاميرا"
)
private const val SAMPLES_PER_POSE = 2
private const val MIN_GAP_MS = 600L
private const val VERIFY_MIN_SIM = 0.80f
private const val VERIFY_FRAME_LIMIT = 250
private const val DUPLICATE_SIM = 0.70f

@Composable
fun EnrollScreen(
    haze: HazeState,
    dark: Boolean,
    personId: Long,
    engine: FaceEngine,
    onDone: () -> Unit
) {
    val context = LocalContext.current
    val app = context.applicationContext as App
    val scope = rememberCoroutineScope()

    // 0 capturing, 1 verifying, 2 checking duplicates/saving, 3 verify failed, 4 duplicate warning, 5 done
    var phase by remember { mutableStateOf(0) }
    val samples = remember { mutableStateListOf<FloatArray>() }
    var bestPhoto by remember { mutableStateOf<Bitmap?>(null) }
    var hint by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var avgEmb by remember { mutableStateOf<FloatArray?>(null) }
    var verifyFrames by remember { mutableStateOf(0) }
    var lastCapture by remember { mutableStateOf(0L) }
    var duplicateName by remember { mutableStateOf<String?>(null) }

    val totalSamples = POSES.size * SAMPLES_PER_POSE
    val currentPose = (samples.size / SAMPLES_PER_POSE).coerceAtMost(POSES.size - 1)

    fun restart() {
        samples.clear()
        bestPhoto = null
        avgEmb = null
        verifyFrames = 0
        lastCapture = 0L
        hint = null
        duplicateName = null
        phase = 0
    }

    fun save(onFinished: () -> Unit) {
        scope.launch(Dispatchers.IO) {
            try {
                val avg = avgEmb
                if (avg != null) {
                    val photo = bestPhoto
                    var path: String? = null
                    if (photo != null) {
                        val dir = File(context.filesDir, "photos")
                        dir.mkdirs()
                        val f = File(dir, "person_$personId.jpg")
                        FileOutputStream(f).use { photo.compress(Bitmap.CompressFormat.JPEG, 90, it) }
                        path = f.absolutePath
                        photo.recycle()
                    }
                    val dao = app.db.dao()
                    dao.personById(personId)?.let { p ->
                        dao.updatePerson(p.copy(embedding = engine.toBytes(avg), photoPath = path ?: p.photoPath))
                    }
                }
            } catch (_: Exception) {
            } finally {
                launch(Dispatchers.Main) { onFinished() }
            }
        }
    }

    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        if (phase < 2) {
            CameraPreview(lensFacing = CameraSelector.LENS_FACING_FRONT, onFrame = { proxy ->
                try {
                    if (busy || phase >= 2) { proxy.close(); return@CameraPreview }
                    busy = true
                    val bmp = engine.frameToBitmap(proxy)
                    proxy.close()
                    scope.launch(Dispatchers.Default) {
                        try {
                            val faces = engine.detect(bmp)
                            val face = faces.maxByOrNull { it.box.width() }
                            if (phase == 0) {
                                when {
                                    face == null -> hint = "ضع وجهك داخل الدائرة"
                                    System.currentTimeMillis() - lastCapture < MIN_GAP_MS -> { }
                                    else -> {
                                        val q = engine.enrollQuality(bmp, face)
                                        if (!q.ok) {
                                            if (q.reason != null) hint = q.reason
                                        } else {
                                            val crop = engine.alignAndCrop(bmp, face)
                                            if (crop == null) {
                                                hint = "ثبّت وجهك أمام الكاميرا"
                                            } else {
                                                samples.add(engine.embed(crop))
                                                lastCapture = System.currentTimeMillis()
                                                if (bestPhoto == null) bestPhoto = crop.copy(Bitmap.Config.ARGB_8888, false)
                                                crop.recycle()
                                                hint = null
                                                if (samples.size >= totalSamples) {
                                                    avgEmb = engine.average(samples.toList())
                                                    phase = 1
                                                    verifyFrames = 0
                                                }
                                            }
                                        }
                                    }
                                }
                            } else if (phase == 1) {
                                verifyFrames++
                                val avg = avgEmb
                                if (avg != null && face != null) {
                                    val q = engine.enrollQuality(bmp, face)
                                    if (q.ok) {
                                        val crop = engine.alignAndCrop(bmp, face)
                                        if (crop != null) {
                                            val sim = engine.cosine(engine.embed(crop), avg)
                                            crop.recycle()
                                            if (sim >= VERIFY_MIN_SIM) phase = 2
                                        }
                                    }
                                }
                                if (phase == 1 && verifyFrames > VERIFY_FRAME_LIMIT) phase = 3
                            }
                        } catch (_: Exception) {
                        } finally {
                            bmp.recycle()
                            busy = false
                        }
                    }
                } catch (e: Exception) {
                    try { proxy.close() } catch (_: Exception) {}
                }
            }, modifier = Modifier.fillMaxSize())
        }

        // face guide oval
        if (phase < 2) {
            Box(
                Modifier
                    .align(Alignment.Center)
                    .padding(bottom = 90.dp)
                    .size(240.dp, 300.dp)
            ) {
                androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
                    drawOval(
                        color = androidx.compose.ui.graphics.Color.White.copy(alpha = 0.55f),
                        style = androidx.compose.ui.graphics.drawscope.Stroke(width = 5f)
                    )
                }
            }
        }

        // top card
        if (phase < 2) {
            Column(
                Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(16.dp)
                    .glass(haze, RoundedCornerShape(24.dp), dark)
                    .padding(18.dp)
            ) {
                Text(
                    if (phase == 0) "تسجيل بصمة الوجه" else "التحقق من البصمة",
                    style = MaterialTheme.typography.titleMedium
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    when {
                        phase == 1 -> "انظر إلى الكاميرا مباشرة للتأكد من البصمة"
                        hint != null -> hint!!
                        else -> POSES[currentPose]
                    },
                    style = MaterialTheme.typography.bodyLarge,
                    color = if (hint != null) AppColors.Warning else MaterialTheme.colorScheme.onBackground.copy(alpha = 0.85f)
                )
                Spacer(Modifier.height(14.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                    repeat(POSES.size) { i ->
                        Box(
                            Modifier
                                .size(9.dp)
                                .clip(CircleShape)
                                .background(
                                    when {
                                        phase == 1 -> MaterialTheme.colorScheme.primary
                                        i < samples.size / SAMPLES_PER_POSE -> MaterialTheme.colorScheme.primary
                                        else -> MaterialTheme.colorScheme.onBackground.copy(alpha = 0.18f)
                                    }
                                )
                        )
                    }
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    when {
                        phase == 1 -> "جاري التحقق..."
                        samples.size >= totalSamples -> "اكتمل الالتقاط"
                        else -> "الوضعية ${currentPose + 1} من ${POSES.size} — لقطة ${samples.size % SAMPLES_PER_POSE + 1} من $SAMPLES_PER_POSE"
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.55f)
                )
            }
        }

        // duplicate check + save
        if (phase == 2) {
            LaunchedEffect(Unit) {
                launch(Dispatchers.IO) {
                    try {
                        val avg = avgEmb
                        val dao = app.db.dao()
                        if (avg != null) {
                            val others = dao.enrolledPersons().filter { it.id != personId }
                            var dup: String? = null
                            for (o in others) {
                                val e = o.embedding ?: continue
                                if (engine.cosine(avg, engine.fromBytes(e)) >= DUPLICATE_SIM) { dup = o.name; break }
                            }
                            if (dup != null) {
                                launch(Dispatchers.Main) { duplicateName = dup; phase = 4 }
                            } else {
                                launch(Dispatchers.Main) { phase = 5 }
                            }
                        } else {
                            launch(Dispatchers.Main) { phase = 5 }
                        }
                    } catch (_: Exception) {
                        launch(Dispatchers.Main) { phase = 5 }
                    }
                }
            }
            Box(Modifier.align(Alignment.Center)) { CircularProgressIndicator(color = MaterialTheme.colorScheme.primary) }
        }

        // duplicate warning
        if (phase == 4) {
            Column(
                Modifier
                    .align(Alignment.Center)
                    .padding(24.dp)
                    .glass(haze, RoundedCornerShape(26.dp), dark)
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(AppIcons.UserX, contentDescription = null, tint = AppColors.Warning, modifier = Modifier.size(44.dp))
                Spacer(Modifier.height(12.dp))
                Text("بصمة مشابهة موجودة", style = MaterialTheme.typography.titleMedium, color = AppColors.Warning)
                Spacer(Modifier.height(6.dp))
                Text(
                    "هذه البصمة قريبة جداً من بصمة «${duplicateName ?: ""}». إن كان نفس الشخص فعدّل بصمته من ملفه، وإلا أعد الالتقاط بإضاءة أفضل.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f)
                )
                Spacer(Modifier.height(18.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    GlassButton("إعادة التسجيل", onClick = { restart() }, haze = haze, dark = dark)
                    GlassButton("حفظ رغم ذلك", onClick = { save { phase = 5 } }, haze = haze, dark = dark, accent = false)
                }
            }
        }

        // verify failed
        if (phase == 3) {
            Column(
                Modifier
                    .align(Alignment.Center)
                    .padding(24.dp)
                    .glass(haze, RoundedCornerShape(26.dp), dark)
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(AppIcons.UserX, contentDescription = null, tint = AppColors.Danger, modifier = Modifier.size(44.dp))
                Spacer(Modifier.height(12.dp))
                Text("فشل التحقق من البصمة", style = MaterialTheme.typography.titleMedium, color = AppColors.Danger)
                Spacer(Modifier.height(6.dp))
                Text(
                    "لم نتمكن من التعرف عليك بعد الالتقاط. أعد التسجيل في إضاءة جيدة ووجه ثابت.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f)
                )
                Spacer(Modifier.height(18.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    GlassButton("إعادة التسجيل", onClick = { restart() }, haze = haze, dark = dark)
                    GlassButton("إلغاء", onClick = onDone, haze = haze, dark = dark, accent = false)
                }
            }
        }

        // done
        if (phase == 5) {
            LaunchedEffect(Unit) {
                if (duplicateName == null) save { }
            }
            Column(
                Modifier
                    .align(Alignment.Center)
                    .padding(24.dp)
                    .glass(haze, RoundedCornerShape(26.dp), dark)
                    .padding(28.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(AppIcons.ShieldCheck, contentDescription = null, tint = AppColors.Success, modifier = Modifier.size(52.dp))
                Spacer(Modifier.height(14.dp))
                Text("تم تسجيل البصمة بنجاح", style = MaterialTheme.typography.titleLarge, color = AppColors.Success)
                Spacer(Modifier.height(6.dp))
                Text(
                    "تم حفظ $totalSamples لقطة من ${POSES.size} وضعيات مختلفة والتحقق منها.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f)
                )
                Spacer(Modifier.height(20.dp))
                GlassButton("تم", onClick = onDone, haze = haze, dark = dark)
            }
        }

        // cancel while capturing
        if (phase == 0) {
            Box(
                Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(bottom = 22.dp)
            ) {
                GlassButton("إلغاء", onClick = onDone, haze = haze, dark = dark, accent = false)
            }
        }
    }
}

package com.hodoor.school.ui.screens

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
import com.hodoor.school.data.SettingsRepo
import com.hodoor.school.ml.FaceEngine
import com.hodoor.school.ui.*
import dev.chrisbanes.haze.HazeState
import kotlinx.coroutines.*

/** Live calibration overlay: shows the current similarity score against each
 *  enrolled person so the admin can pick a threshold that fits this device. */
@Composable
fun CalibrateOverlay(haze: HazeState, dark: Boolean, engine: FaceEngine, settingsRepo: SettingsRepo, onClose: () -> Unit) {
    val context = LocalContext.current
    val app = context.applicationContext as App
    val scope = rememberCoroutineScope()
    val settings by settingsRepo.settings.collectAsState(initial = null)

    var enrolled by remember { mutableStateOf<List<Pair<Long, FloatArray>>>(emptyList()) }
    var names by remember { mutableStateOf<Map<Long, String>>(emptyMap()) }
    var busy by remember { mutableStateOf(false) }
    var lastRun by remember { mutableStateOf(0L) }
    var scores by remember { mutableStateOf<List<Triple<String, Long, Float>>>(emptyList()) }
    var faceSeen by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        val dao = app.db.dao()
        enrolled = dao.enrolledPersons().mapNotNull { p ->
            p.embedding?.let { names = names + (p.id to p.name); p.id to engine.fromBytes(it) }
        }
    }

    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        CameraPreview(lensFacing = CameraSelector.LENS_FACING_FRONT, onFrame = { proxy ->
            try {
                val now = System.currentTimeMillis()
                if (busy || now - lastRun < 600) { proxy.close(); return@CameraPreview }
                val bmp = engine.frameToBitmap(proxy)
                proxy.close()
                val face = engine.detect(bmp).maxByOrNull { it.box.width() }
                faceSeen = face != null
                if (face == null || face.box.width() < bmp.width * 0.15f) { bmp.recycle(); return@CameraPreview }
                lastRun = now
                busy = true
                scope.launch(Dispatchers.Default) {
                    try {
                        val crop = engine.alignAndCrop(bmp, face)
                        bmp.recycle()
                        if (crop != null && enrolled.isNotEmpty()) {
                            val emb = engine.embed(crop)
                            crop.recycle()
                            scores = enrolled.map { (id, ref) ->
                                Triple(names[id] ?: "#$id", id, engine.cosine(emb, ref))
                            }.sortedByDescending { it.third }.take(4)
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

        val thr = settings?.threshold ?: 0.72f
        GlassCard(
            haze, dark,
            Modifier.align(Alignment.BottomCenter).padding(start = 16.dp, end = 16.dp, bottom = 32.dp).fillMaxWidth()
        ) {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("معايرة التعرف", style = MaterialTheme.typography.titleMedium)
                Text(
                    if (enrolled.isEmpty()) "لا يوجد أي بصمة مسجلة بعد"
                    else if (!faceSeen) "انظر إلى الكاميرا عن قرب"
                    else "العمود الأخضر يجب أن يتجاوز الحساسية (${"%.2f".format(thr)}) بفارق مريح",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f)
                )
                scores.forEachIndexed { i, (name, _, sim) ->
                    val pass = sim >= thr
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            Modifier.size(10.dp).clip(CircleShape)
                                .background(if (pass) AppColors.Success else AppColors.Danger)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(name, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                        Text(
                            "%.3f".format(sim),
                            style = MaterialTheme.typography.titleSmall,
                            color = if (i == 0) (if (pass) AppColors.Success else AppColors.Danger)
                            else MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f)
                        )
                    }
                }
                if (scores.size >= 2) {
                    val gap = scores[0].third - scores[1].third
                    Text(
                        "الفارق بين الأول والثاني: ${"%.3f".format(gap)}" +
                                if (gap < 0.06f) " (قليل، قد يطلب التأكيد)" else " (جيد)",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.55f)
                    )
                }
                GlassButton("إغلاق", onClose, haze = haze, dark = dark, accent = false)
            }
        }
    }
}

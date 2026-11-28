package com.hodoor.school.ui.screens

import android.graphics.Bitmap
import androidx.camera.core.CameraSelector
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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

    val samples = remember { mutableStateListOf<FloatArray>() }
    var bestPhoto by remember { mutableStateOf<Bitmap?>(null) }
    var status by remember { mutableStateOf("ضع وجهك داخل الإطار وانظر للكاميرا") }
    var saving by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }

    val needed = 5

    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        if (!saving) {
            CameraPreview(lensFacing = CameraSelector.LENS_FACING_FRONT, onFrame = { proxy ->
                try {
                    if (busy || samples.size >= needed) { proxy.close(); return@CameraPreview }
                    busy = true
                    val bmp = engine.frameToBitmap(proxy)
                    proxy.close()
                    scope.launch(Dispatchers.Default) {
                        try {
                            val faces = engine.detect(bmp)
                            val face = faces.maxByOrNull { it.box.width() }
                            if (face != null && face.box.width() > bmp.width * 0.18f) {
                                val crop = engine.alignAndCrop(bmp, face)
                                if (crop != null) {
                                    samples.add(engine.embed(crop))
                                    if (bestPhoto == null) bestPhoto = crop.copy(Bitmap.Config.ARGB_8888, false)
                                    crop.recycle()
                                    status = "تم التقاط ${samples.size} من $needed"
                                } else {
                                    status = "اقترب قليلاً من الكاميرا"
                                }
                            } else {
                                status = "ضع وجهك داخل الإطار وانظر للكاميرا"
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

        // overlay
        Column(
            Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(14.dp)
                .glass(haze, RoundedCornerShape(20.dp), dark)
                .padding(14.dp)
        ) {
            Text("تسجيل بصمة الوجه", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(4.dp))
            Text(status, style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f))
            Spacer(Modifier.height(10.dp))
            LinearProgressIndicator(
                progress = { samples.size / needed.toFloat() },
                modifier = Modifier.fillMaxWidth(),
                color = MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.12f)
            )
        }

        if (samples.size >= needed && !saving) {
            saving = true
            scope.launch(Dispatchers.IO) {
                try {
                    val avg = engine.average(samples.toList())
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
                } catch (_: Exception) {
                } finally {
                    launch(Dispatchers.Main) { onDone() }
                }
            }
        }
    }
}

package com.hodoor.school.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.hodoor.school.App
import com.hodoor.school.BuildConfig
import com.hodoor.school.backup.Backup
import com.hodoor.school.data.SettingsRepo
import com.hodoor.school.ml.FaceEngine
import com.hodoor.school.ui.*
import com.hodoor.school.update.UpdateChecker
import dev.chrisbanes.haze.HazeState
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(
    haze: HazeState,
    dark: Boolean,
    settingsRepo: SettingsRepo,
    engine: FaceEngine,
    onToggleTheme: () -> Unit
) {
    val context = LocalContext.current
    val app = context.applicationContext as App
    val scope = rememberCoroutineScope()
    val settings by settingsRepo.settings.collectAsState(initial = null)
    val s = settings ?: return

    var schoolName by remember(s.schoolName) { mutableStateOf(s.schoolName) }
    var pin by remember { mutableStateOf("") }
    var msg by remember { mutableStateOf<String?>(null) }
    var updateInfo by remember { mutableStateOf<com.hodoor.school.update.UpdateInfo?>(null) }
    var checking by remember { mutableStateOf(false) }

    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            scope.launch {
                msg = if (Backup.import(context, app.db, engine, uri)) "تم استيراد النسخة الاحتياطية" else "فشل الاستيراد، الملف غير صالح"
            }
        }
    }

    LaunchedEffect(Unit) {
        checking = true
        updateInfo = UpdateChecker.check(BuildConfig.VERSION_NAME)
        checking = false
    }

    Column(
        Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // update card
        updateInfo?.let { u ->
            GlassCard(haze, dark, Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp)) {
                    Text("يتوفر تحديث جديد: ${u.version}", style = MaterialTheme.typography.titleMedium, color = AppColors.Gold)
                    Spacer(Modifier.height(8.dp))
                    GlassButton("تحديث الآن", {
                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(u.apkUrl)))
                    }, haze = haze, dark = dark, icon = AppIcons.Download)
                }
            }
        }

        GlassCard(haze, dark, Modifier.fillMaxWidth()) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("المدرسة", style = MaterialTheme.typography.titleMedium)
                GlassField(schoolName, { schoolName = it }, "اسم المدرسة", haze, dark)
                GlassButton("حفظ الاسم", {
                    scope.launch { settingsRepo.update { it.copy(schoolName = schoolName.trim()) }; msg = "تم الحفظ" }
                }, haze = haze, dark = dark, icon = AppIcons.Check, accent = false,
                    enabled = schoolName.isNotBlank() && schoolName != s.schoolName)
            }
        }

        GlassCard(haze, dark, Modifier.fillMaxWidth()) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("الوضع الليلي", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                    GlassSwitch(dark) { onToggleTheme() }
                }
            }
        }

        GlassCard(haze, dark, Modifier.fillMaxWidth()) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("أيام الدوام", style = MaterialTheme.typography.titleMedium)
                val days = listOf(7 to "الأحد", 1 to "الاثنين", 2 to "الثلاثاء", 3 to "الأربعاء", 4 to "الخميس", 5 to "الجمعة", 6 to "السبت")
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    days.take(4).forEach { (d, label) ->
                        GlassChip(label, s.workdays.contains(d), {
                            scope.launch {
                                settingsRepo.update { cur ->
                                    cur.copy(workdays = if (cur.workdays.contains(d)) cur.workdays - d else cur.workdays + d)
                                }
                            }
                        }, haze, dark)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    days.drop(4).forEach { (d, label) ->
                        GlassChip(label, s.workdays.contains(d), {
                            scope.launch {
                                settingsRepo.update { cur ->
                                    cur.copy(workdays = if (cur.workdays.contains(d)) cur.workdays - d else cur.workdays + d)
                                }
                            }
                        }, haze, dark)
                    }
                }
                Spacer(Modifier.height(2.dp))
                Text("بداية الدوام: ${"%02d".format(s.startHour)}:${"%02d".format(s.startMinute)}  (سماحية التأخير ${s.graceMinutes} دقائق)",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("الساعة", style = MaterialTheme.typography.labelMedium)
                    GlassButton("-", { scope.launch { settingsRepo.update { it.copy(startHour = (it.startHour + 23) % 24) } } }, haze = haze, dark = dark, accent = false)
                    Text("${s.startHour}", style = MaterialTheme.typography.titleMedium)
                    GlassButton("+", { scope.launch { settingsRepo.update { it.copy(startHour = (it.startHour + 1) % 24) } } }, haze = haze, dark = dark, accent = false)
                    Spacer(Modifier.width(8.dp))
                    Text("سماحية", style = MaterialTheme.typography.labelMedium)
                    GlassButton("-", { scope.launch { settingsRepo.update { it.copy(graceMinutes = (it.graceMinutes - 5).coerceAtLeast(0)) } } }, haze = haze, dark = dark, accent = false)
                    Text("${s.graceMinutes}", style = MaterialTheme.typography.titleMedium)
                    GlassButton("+", { scope.launch { settingsRepo.update { it.copy(graceMinutes = (it.graceMinutes + 5).coerceAtMost(60)) } } }, haze = haze, dark = dark, accent = false)
                }
            }
        }

        GlassCard(haze, dark, Modifier.fillMaxWidth()) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("حساسية التعرف: ${"%.2f".format(s.threshold)}", style = MaterialTheme.typography.titleMedium)
                Text("ارفعها إذا حصل تشابه بين شخصين، وانزِلها إذا لم يتعرف على المسجلين",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f))
                Slider(
                    value = s.threshold,
                    onValueChange = { v -> scope.launch { settingsRepo.update { it.copy(threshold = (v * 100).toInt() / 100f) } } },
                    valueRange = 0.6f..0.9f,
                    colors = SliderDefaults.colors(thumbColor = MaterialTheme.colorScheme.primary, activeTrackColor = MaterialTheme.colorScheme.primary)
                )
            }
        }

        GlassCard(haze, dark, Modifier.fillMaxWidth()) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("رمز الدخول للإدارة", style = MaterialTheme.typography.titleMedium)
                GlassField(pin, { if (it.all { c -> c.isDigit() } && it.length <= 8) pin = it }, "رمز جديد (أرقام)", haze, dark)
                GlassButton("تغيير الرمز", {
                    scope.launch { settingsRepo.update { it.copy(adminPin = pin) }; pin = ""; msg = "تم تغيير الرمز" }
                }, haze = haze, dark = dark, icon = AppIcons.ShieldCheck, accent = false,
                    enabled = pin.length >= 4)
            }
        }

        GlassCard(haze, dark, Modifier.fillMaxWidth()) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("النسخ الاحتياطي", style = MaterialTheme.typography.titleMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GlassButton("تصدير", {
                        scope.launch {
                            val uri = Backup.export(context, app.db, engine)
                            if (uri != null) {
                                val intent = Intent(Intent.ACTION_SEND).apply {
                                    type = "application/json"
                                    putExtra(Intent.EXTRA_STREAM, uri)
                                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                                }
                                context.startActivity(Intent.createChooser(intent, null))
                            } else msg = "فشل التصدير"
                        }
                    }, haze = haze, dark = dark, icon = AppIcons.Share2, accent = false)
                    GlassButton("استيراد", {
                        importLauncher.launch(arrayOf("application/json", "text/plain", "*/*"))
                    }, haze = haze, dark = dark, icon = AppIcons.Download, accent = false)
                }
            }
        }

        GlassCard(haze, dark, Modifier.fillMaxWidth()) {
            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("خصوصية البيانات", style = MaterialTheme.typography.titleMedium)
                Text(
                    "بصمات الوجوه تُخزن مشفرة داخل هذا الجهاز فقط ولا تُرسل لأي خادم. استخدام بصمة الوجه للطلاب يتطلب موافقة إدارة المدرسة وأولياء الأمور.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f)
                )
            }
        }

        msg?.let {
            Text(it, color = AppColors.Success, style = MaterialTheme.typography.bodyMedium)
        }

        // footer credit
        Column(
            Modifier.fillMaxWidth().padding(top = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("برمجة وتصميم: علي كاظم", style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f))
                Spacer(Modifier.width(8.dp))
                IconButton(onClick = {
                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/9647772561651")))
                }, modifier = Modifier.size(28.dp)) {
                    Icon(AppIcons.Whatsapp, contentDescription = null, tint = AppColors.Success, modifier = Modifier.size(20.dp))
                }
            }
            Text("حضور v${BuildConfig.VERSION_NAME} • جميع الحقوق محفوظة",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.45f))
        }
        Spacer(Modifier.height(110.dp))
    }
}

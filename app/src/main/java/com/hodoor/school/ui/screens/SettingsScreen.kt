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
import com.hodoor.school.report.ReportBuilder
import com.hodoor.school.report.ReportScheduler
import com.hodoor.school.report.Telegram
import com.hodoor.school.update.UpdateChecker
import com.hodoor.school.util.Dates
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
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
    var calibrating by remember { mutableStateOf(false) }

    if (calibrating) {
        CalibrateOverlay(haze, dark, engine, settingsRepo) { calibrating = false }
        return
    }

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
                    Text("يتوفر تحديث جديد: ${u.version}", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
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
                GlassButton("معايرة التعرف (قياس مباشر)", { calibrating = true }, haze = haze, dark = dark, icon = AppIcons.ScanFace)
            }
        }

        // ---- daily Telegram report ----
        run {
            var token by remember(s.telegramToken) { mutableStateOf(s.telegramToken) }
            var hourText by remember(s.reportHour) { mutableStateOf(s.reportHour.toString()) }
            var minText by remember(s.reportMinute) { mutableStateOf(s.reportMinute.toString().padStart(2, '0')) }
            var tgStatus by remember { mutableStateOf<String?>(null) }
            var sending by remember { mutableStateOf(false) }
            var chatChoices by remember { mutableStateOf<List<Telegram.Chat>?>(null) }

            GlassCard(haze, dark, Modifier.fillMaxWidth()) {
                Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text("التقرير اليومي على تيليجرام", style = MaterialTheme.typography.titleMedium)
                            Text("يُرسل تلقائياً: ملخص نصي + صور التقرير + ملف PDF",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.6f))
                        }
                        GlassSwitch(s.telegramEnabled) { on ->
                            scope.launch {
                                settingsRepo.update { it.copy(telegramEnabled = on) }
                                ReportScheduler.reschedule(context, on, s.reportHour, s.reportMinute)
                            }
                        }
                    }

                    GlassField(token, { token = it }, "رمز البوت (من BotFather)", haze, dark)
                    GlassButton("حفظ الرمز", {
                        scope.launch {
                            settingsRepo.update { it.copy(telegramToken = token.trim()) }
                            msg = "تم حفظ رمز البوت"
                        }
                    }, haze = haze, dark = dark, icon = AppIcons.Check, accent = false,
                        enabled = token.trim() != s.telegramToken)

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        GlassField(hourText, { hourText = it.filter { c -> c.isDigit() }.take(2) }, "ساعة", haze, dark,
                            modifier = Modifier.weight(1f))
                        GlassField(minText, { minText = it.filter { c -> c.isDigit() }.take(2) }, "دقيقة", haze, dark,
                            modifier = Modifier.weight(1f))
                        GlassButton("حفظ الوقت", {
                            val h = hourText.toIntOrNull()?.coerceIn(0, 23) ?: 13
                            val m = minText.toIntOrNull()?.coerceIn(0, 59) ?: 30
                            scope.launch {
                                settingsRepo.update { it.copy(reportHour = h, reportMinute = m) }
                                ReportScheduler.reschedule(context, s.telegramEnabled, h, m)
                                msg = "سيُرسل التقرير يومياً الساعة %02d:%02d".format(h, m)
                            }
                        }, haze = haze, dark = dark, accent = false, modifier = Modifier.weight(1.4f))
                    }

                    Text(
                        if (s.telegramChatId.isBlank()) "لم يُحدد حساب المدير بعد"
                        else "حساب المدير: ${s.telegramChatId}",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onBackground.copy(alpha = 0.7f)
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        GlassButton("جلب المحادثات", {
                            scope.launch {
                                tgStatus = "جاري الجلب... أرسل أي رسالة للبوت من تيليجرام المدير أولاً"
                                val chats = withContext(Dispatchers.IO) { Telegram.recentChats(s.telegramToken) }
                                if (chats.isEmpty()) tgStatus = "لا توجد رسائل. افتح البوت في تيليجرام المدير وأرسل له أي رسالة ثم أعد المحاولة"
                                else { chatChoices = chats; tgStatus = null }
                            }
                        }, haze = haze, dark = dark, accent = false, enabled = s.telegramToken.isNotBlank())
                        GlassButton(if (sending) "جاري الإرسال..." else "إرسال تقرير تجريبي الآن", {
                            scope.launch {
                                sending = true
                                tgStatus = "جاري تجهيز التقرير وإرساله..."
                                val err = withContext(Dispatchers.IO) {
                                    ReportBuilder.sendDaily(context, app.db.dao(), s, Dates.today())
                                }
                                tgStatus = err ?: "تم إرسال التقرير التجريبي بنجاح"
                                sending = false
                            }
                        }, haze = haze, dark = dark, icon = AppIcons.Share2,
                            enabled = !sending && s.telegramToken.isNotBlank() && s.telegramChatId.isNotBlank())
                    }
                    tgStatus?.let {
                        Text(it, style = MaterialTheme.typography.bodyMedium,
                            color = if (it.startsWith("تم")) AppColors.Success else AppColors.Warning)
                    }
                }
            }

            chatChoices?.let { choices ->
                AlertDialog(
                    onDismissRequest = { chatChoices = null },
                    containerColor = MaterialTheme.colorScheme.surface,
                    title = { Text("اختر حساب المدير", style = MaterialTheme.typography.titleLarge) },
                    text = {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            choices.forEach { c ->
                                GlassButton(c.title, {
                                    scope.launch {
                                        settingsRepo.update { it.copy(telegramChatId = c.id) }
                                        chatChoices = null
                                        msg = "تم ربط حساب المدير"
                                    }
                                }, haze = null, dark = dark, accent = false, modifier = Modifier.fillMaxWidth())
                            }
                        }
                    },
                    confirmButton = { TextButton(onClick = { chatChoices = null }) { Text("إلغاء") } }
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

package com.hodoor.school

import android.Manifest
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.hodoor.school.data.SettingsRepo
import com.hodoor.school.data.TYPE_STUDENT
import com.hodoor.school.ml.FaceEngine
import com.hodoor.school.report.ReportScheduler
import com.hodoor.school.ui.*
import com.hodoor.school.ui.screens.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { HodoorApp() }
    }
}

@Composable
fun HodoorApp() {
    val context = LocalContext.current
    val settingsRepo = remember { SettingsRepo(context) }
    val settings by settingsRepo.settings.collectAsState(initial = null)
    val dark = settings?.darkMode ?: true

    // re-arm the daily Telegram report alarm whenever the app starts
    LaunchedEffect(settings?.telegramEnabled, settings?.reportHour, settings?.reportMinute) {
        val st = settings ?: return@LaunchedEffect
        if (st.telegramEnabled) ReportScheduler.reschedule(context, true, st.reportHour, st.reportMinute)
    }

    var engine by remember { mutableStateOf<FaceEngine?>(null) }
    var engineError by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) {
        try {
            engine = withContext(Dispatchers.Default) { FaceEngine(context.applicationContext) }
        } catch (t: Throwable) {
            engineError = (t.javaClass.simpleName ?: "Error") + ": " + (t.message ?: "")
        }
    }

    var hasCamera by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
    }
    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted -> hasCamera = granted }
    LaunchedEffect(Unit) {
        if (!hasCamera) permLauncher.launch(Manifest.permission.CAMERA)
    }

    HodoorTheme(dark = dark) {
        CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
            val s = settings
            val e = engine
            val err = engineError
            if (err != null) {
                Box(
                    Modifier.fillMaxSize().background(
                        Brush.verticalGradient(
                            if (dark) listOf(AppColors.DarkBg2, AppColors.DarkBg1)
                            else listOf(AppColors.LightBg1, AppColors.LightBg2)
                        )
                    ),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(24.dp)) {
                        Text("تعذر تشغيل محرك التعرف على الوجه", color = MaterialTheme.colorScheme.onBackground, style = MaterialTheme.typography.titleMedium)
                        Spacer(Modifier.height(8.dp))
                        Text(err, color = AppColors.subText(dark), style = MaterialTheme.typography.bodyMedium)
                    }
                }
            } else if (s == null || e == null) {
                Box(
                    Modifier.fillMaxSize().background(
                        Brush.verticalGradient(
                            if (dark) listOf(AppColors.DarkBg2, AppColors.DarkBg1)
                            else listOf(AppColors.LightBg1, AppColors.LightBg2)
                        )
                    ),
                    contentAlignment = Alignment.Center
                ) { CircularProgressIndicator(color = MaterialTheme.colorScheme.primary) }
            } else {
                MainNav(dark = dark, engine = e, settingsRepo = settingsRepo, hasCamera = hasCamera)
            }
        }
    }
}

@Composable
fun MainNav(
    dark: Boolean,
    engine: FaceEngine,
    settingsRepo: SettingsRepo,
    hasCamera: Boolean
) {
    val nav: NavHostController = rememberNavController()
    val haze = remember { HazeState() }
    val scope = rememberCoroutineScope()
    val backStackEntry by nav.currentBackStackEntryAsState()
    val route = backStackEntry?.destination?.route ?: "gate"
    var unlocked by remember { mutableStateOf(false) }

    val toggleTheme: () -> Unit = {
        scope.launch(Dispatchers.IO) { settingsRepo.update { it.copy(darkMode = !it.darkMode) } }
    }
    val goAdmin: (String) -> Unit = { dest ->
        if (unlocked) nav.navigate(dest) else nav.navigate("pin")
    }

    Box(Modifier.fillMaxSize()) {
        // Background layer (no backdrop blur anywhere; all surfaces are solid)
        Box(
            Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        if (dark) listOf(AppColors.DarkBg2, AppColors.DarkBg1)
                        else listOf(AppColors.LightBg1, AppColors.LightBg2)
                    )
                )
        )
        Column(Modifier.fillMaxSize()) {
            if (route != "gate" && !route.startsWith("enroll") && route != "pin") {
                GlassTopBar(
                    haze = haze, dark = dark,
                    title = when {
                        route.startsWith("people") -> "الأشخاص"
                        route == "records" -> "سجل الحضور"
                        route == "reports" -> "التقارير"
                        route == "settings" -> "الإعدادات"
                        route.startsWith("personEdit") -> "بيانات الشخص"
                        else -> "حضور"
                    },
                    modifier = Modifier.statusBarsPadding().padding(horizontal = 14.dp, vertical = 10.dp),
                    navigationIcon = if (route.startsWith("personEdit")) AppIcons.ChevronRight else null,
                    onNavigateBack = if (route.startsWith("personEdit")) ({ nav.popBackStack() }) else null
                )
            }
            Box(Modifier.weight(1f)) {
                NavHost(
                    navController = nav,
                    startDestination = "gate",
                    modifier = Modifier.padding(
                        horizontal = if (route == "gate" || route.startsWith("enroll")) 0.dp else 14.dp
                    ),
                    enterTransition = { fadeIn(animationSpec = tween(180)) },
                    exitTransition = { fadeOut(animationSpec = tween(150)) },
                    popEnterTransition = { fadeIn(animationSpec = tween(180)) },
                    popExitTransition = { fadeOut(animationSpec = tween(150)) }
                ) {
                    composable("gate") {
                        if (hasCamera) GateScreen(
                            haze = haze, dark = dark, settingsRepo = settingsRepo, engine = engine,
                            onToggleTheme = toggleTheme,
                            onAdmin = { goAdmin("people") }
                        ) else PermissionNote()
                    }
                    composable("pin") {
                        PinScreen(haze, dark, settingsRepo,
                            onSuccess = { unlocked = true; nav.navigate("people") { popUpTo("gate") } },
                            onCancel = { nav.popBackStack() })
                    }
                    composable(
                        "people?type={type}",
                        arguments = listOf(navArgument("type") { defaultValue = TYPE_STUDENT })
                    ) { entry ->
                        val type = entry.arguments?.getString("type") ?: TYPE_STUDENT
                        PeopleScreen(
                            haze = haze, dark = dark, type = type,
                            onTypeChange = { t -> nav.navigate("people?type=$t") },
                            onAdd = { nav.navigate("personEdit?type=$type&id=0") },
                            onEdit = { id -> nav.navigate("personEdit?type=$type&id=$id") },
                            onEnroll = { id -> nav.navigate("enroll/$id") }
                        )
                    }
                    composable(
                        "personEdit?type={type}&id={id}",
                        arguments = listOf(
                            navArgument("type") { defaultValue = TYPE_STUDENT },
                            navArgument("id") { defaultValue = "0" }
                        )
                    ) { entry ->
                        val type = entry.arguments?.getString("type") ?: TYPE_STUDENT
                        val id = entry.arguments?.getString("id")?.toLongOrNull() ?: 0L
                        PersonEditScreen(
                            haze = haze, dark = dark, type = type, personId = id,
                            onDone = { nav.popBackStack() },
                            onEnroll = { pid -> nav.navigate("enroll/$pid") },
                            onDeleted = { nav.popBackStack() }
                        )
                    }
                    composable(
                        "enroll/{id}",
                        arguments = listOf(navArgument("id") { type = NavType.LongType })
                    ) { entry ->
                        val id = entry.arguments?.getLong("id") ?: 0L
                        EnrollScreen(haze = haze, dark = dark, personId = id, engine = engine,
                            onDone = { nav.popBackStack() })
                    }
                    composable("records") { RecordsScreen(haze = haze, dark = dark, settingsRepo = settingsRepo) }
                    composable("reports") { ReportsScreen(haze = haze, dark = dark, settingsRepo = settingsRepo) }
                    composable("settings") {
                        SettingsScreen(haze = haze, dark = dark, settingsRepo = settingsRepo, engine = engine,
                            onToggleTheme = toggleTheme)
                    }
                }
            }
        }

        val currentTop = when {
            route == "gate" -> "gate"
            route.startsWith("people") || route.startsWith("personEdit") || route.startsWith("enroll") -> "people"
            route == "records" -> "records"
            route == "reports" -> "reports"
            route == "settings" -> "settings"
            else -> ""
        }
        if (route != "pin") {
            // dark-toned bar over the camera screens, theme surface elsewhere
            val onCamera = route == "gate" || route.startsWith("enroll")
            Row(
                Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(horizontal = 16.dp, vertical = 12.dp)
                    .fillMaxWidth()
                    .glass(haze, RoundedCornerShape(28.dp), dark, solid = onCamera)
                    .padding(horizontal = 8.dp, vertical = 8.dp),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                BottomNavItem(AppIcons.ScanFace, "البوابة", currentTop == "gate", onCamera, dark) {
                    nav.navigate("gate") { popUpTo("gate") { inclusive = true } }
                }
                BottomNavItem(AppIcons.Users, "الأشخاص", currentTop == "people", onCamera, dark) { goAdmin("people") }
                BottomNavItem(AppIcons.ClipboardList, "السجل", currentTop == "records", onCamera, dark) { goAdmin("records") }
                BottomNavItem(AppIcons.ChartColumn, "التقارير", currentTop == "reports", onCamera, dark) { goAdmin("reports") }
                BottomNavItem(AppIcons.Settings, "الإعدادات", currentTop == "settings", onCamera, dark) { goAdmin("settings") }
            }
        }
    }
}

@Composable
fun BottomNavItem(icon: ImageVector, label: String, selected: Boolean, onCamera: Boolean, dark: Boolean, onClick: () -> Unit) {
    val accent = if (onCamera) AppColors.PrimaryDark else MaterialTheme.colorScheme.primary
    val idle = if (onCamera) AppColors.OverlaySub else AppColors.subText(dark)
    val labelTint by animateColorAsState(if (selected) accent else idle, animationSpec = tween(200), label = "navTint")
    // Selected icon sits on the brand gradient: onPrimary is dark text on the
    // light ramp, white on the petrol ramp. Both pass AA on every stop.
    val onGradient = if (onCamera || dark) Color(0xFF122028) else Color(0xFFFCFDFD)
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp)
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(RoundedCornerShape(14.dp))
                .then(
                    if (selected) Modifier.background(AppColors.brandBrush(if (onCamera) true else dark))
                    else Modifier
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = null, tint = if (selected) onGradient else idle, modifier = Modifier.size(22.dp))
        }
        Spacer(Modifier.height(3.dp))
        Text(label, style = MaterialTheme.typography.labelMedium, color = labelTint)
    }
}

@Composable
fun PermissionNote() {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text("التطبيق يحتاج إذن الكاميرا ليعمل", color = MaterialTheme.colorScheme.onBackground)
    }
}

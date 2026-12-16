package com.familycontrol

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.media.projection.MediaProjectionManager
import android.Manifest
import android.content.pm.PackageManager
import android.app.AppOpsManager
import android.app.usage.UsageStats
import android.app.usage.UsageStatsManager
import android.provider.Settings
import android.net.Uri
import android.os.PowerManager
import android.os.Build
import java.util.Calendar
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat

private val Ink = Color(0xFF101820)
private val Panel = Color(0xFF1B2933)
private val Cyan = Color(0xFF35D0D0)
private val Muted = Color(0xFF9FB0BA)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val projectionManager =
            getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager

        val micPermissionLauncher = registerForActivityResult(
            ActivityResultContracts.RequestPermission()
        ) { granted ->
            getSharedPreferences("family_control", MODE_PRIVATE)
                .edit().putBoolean("mic_permission_granted", granted).apply()
        }

        val locationPermissionLauncher = registerForActivityResult(
            ActivityResultContracts.RequestMultiplePermissions()
        ) { grants ->
            getSharedPreferences("family_control", MODE_PRIVATE)
                .edit().putBoolean(
                    "location_permission_granted",
                    grants[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
                        grants[Manifest.permission.ACCESS_COARSE_LOCATION] == true
                ).apply()
        }

        val captureLauncher = registerForActivityResult(
            ActivityResultContracts.StartActivityForResult()
        ) { result ->
            if (result.resultCode == Activity.RESULT_OK && result.data != null) {
                val serviceIntent = Intent(this, ScreenShareCaptureService::class.java).apply {
                    action = ScreenShareCaptureService.ACTION_START
                    putExtra(ScreenShareCaptureService.EXTRA_RESULT_CODE, result.resultCode)
                    putExtra(ScreenShareCaptureService.EXTRA_RESULT_DATA, result.data)
                }
                ContextCompat.startForegroundService(this, serviceIntent)
            }
        }

        setContent {
            FamilyControlApp(
                onRequestScreenShare = {
                    // Android displays its own system consent dialog on the child's device.
                    captureLauncher.launch(projectionManager.createScreenCaptureIntent())
                },
                onRequestMicrophone = {
                    micPermissionLauncher.launch(Manifest.permission.RECORD_AUDIO)
                },
                onRequestLocation = {
                    locationPermissionLauncher.launch(arrayOf(
                        Manifest.permission.ACCESS_FINE_LOCATION,
                        Manifest.permission.ACCESS_COARSE_LOCATION
                    ))
                },
                onOpenUsageSettings = {
                    startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS))
                },
                onStopScreenShare = {
                    startService(
                        Intent(this, ScreenShareCaptureService::class.java).apply {
                            action = ScreenShareCaptureService.ACTION_STOP
                        }
                    )
                },
                onOpenXiaomiAutostart = { openXiaomiAutostartSettings() },
                onOpenBatterySettings = { openBatteryOptimizationSettings() },
                onOpenAppSettings = { openAppDetailsSettings() }
            )
        }
    }
}

@Composable
fun FamilyControlApp(
    onRequestScreenShare: () -> Unit,
    onRequestMicrophone: () -> Unit,
    onRequestLocation: () -> Unit,
    onOpenUsageSettings: () -> Unit,
    onStopScreenShare: () -> Unit,
    onOpenXiaomiAutostart: () -> Unit,
    onOpenBatterySettings: () -> Unit,
    onOpenAppSettings: () -> Unit
) {
    var role by remember { mutableStateOf<String?>(null) }
    MaterialTheme(colorScheme = darkColorScheme(
        primary = Cyan, background = Ink, surface = Panel,
        onBackground = Color.White, onSurface = Color.White
    )) {
        Surface(Modifier.fillMaxSize(), color = Ink) {
            if (role == null) RolePicker(
                onParent = { role = "parent" },
                onChild = { role = "child" }
            ) else if (role == "parent") ParentHome() else ChildHome(
                onRequestScreenShare = onRequestScreenShare,
                onRequestMicrophone = onRequestMicrophone,
                onRequestLocation = onRequestLocation,
                onOpenUsageSettings = onOpenUsageSettings,
                onStopScreenShare = onStopScreenShare,
                onOpenXiaomiAutostart = onOpenXiaomiAutostart,
                onOpenBatterySettings = onOpenBatterySettings,
                onOpenAppSettings = onOpenAppSettings
            )
        }
    }
}

private fun Activity.openXiaomiAutostartSettings() {
    val intent = Intent("miui.intent.action.OP_AUTO_START").apply {
        addCategory(Intent.CATEGORY_DEFAULT)
        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
    try {
        startActivity(intent)
    } catch (_: Exception) {
        openAppDetailsSettings()
    }
}

private fun Activity.openBatteryOptimizationSettings() {
    val intent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
    try {
        startActivity(intent)
    } catch (_: Exception) {
        openAppDetailsSettings()
    }
}

private fun Activity.openAppDetailsSettings() {
    val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
        data = Uri.parse("package:$packageName")
    }
    startActivity(intent)
}

private fun isXiaomiFamily(): Boolean {
    val maker = Build.MANUFACTURER.lowercase()
    val brand = Build.BRAND.lowercase()
    return maker.contains("xiaomi") || maker.contains("redmi") || maker.contains("poco") ||
        brand.contains("xiaomi") || brand.contains("redmi") || brand.contains("poco")
}

private fun deviceCompatibilitySummary(): String = when {
    Build.VERSION.SDK_INT < 23 -> "إصدار Android أقدم من الحد الأدنى المدعوم (6.0)."
    Build.VERSION.SDK_INT < 26 -> "النظام مدعوم للميزات الأساسية. مشاركة الشاشة تعمل عبر مسار الخدمة المتوافق مع هذا الإصدار؛ اختبرها على الجهاز."
    Build.VERSION.SDK_INT < 29 -> "النظام يدعم الميزات الأساسية ومشاركة الشاشة. بعض صلاحيات الموقع والإشعارات تختلف حسب الإصدار."
    Build.VERSION.SDK_INT < 33 -> "النظام يدعم الميزات الأساسية ومشاركة الشاشة وخدمات الموقع؛ قد تقيّد الشركة عمل الخلفية."
    else -> "النظام يدعم الميزات الأساسية. يلزم منح إذن الإشعارات والموقع والاستخدام كلٌّ على حدة عند الحاجة."
}

private fun backgroundGuidance(): String {
    val maker = Build.MANUFACTURER.lowercase()
    return when {
        maker.contains("xiaomi") || maker.contains("redmi") || maker.contains("poco") ->
            "على MIUI/HyperOS: اسمح بالتشغيل التلقائي إن توفر، واضبط البطارية على بلا قيود."
        maker.contains("samsung") ->
            "على Samsung: راجع حدود استخدام الخلفية والتطبيقات النائمة، وأخرج Family Control من التطبيقات النائمة إذا لزم."
        maker.contains("oppo") || maker.contains("realme") || maker.contains("oneplus") ->
            "على OPPO/Realme/OnePlus: راجع التشغيل التلقائي وإدارة البطارية والسماح بالنشاط في الخلفية إن توفرت."
        maker.contains("vivo") || maker.contains("iqoo") ->
            "على Vivo/iQOO: راجع التشغيل التلقائي وإدارة استهلاك الطاقة والسماح بالنشاط في الخلفية."
        maker.contains("huawei") || maker.contains("honor") ->
            "على Huawei/Honor: راجع تشغيل التطبيقات وإدارة بدء التشغيل وحماية التطبيقات من الإغلاق."
        else ->
            "على هذا الجهاز: افتح معلومات التطبيق ثم البطارية، واسمح بالنشاط في الخلفية إن كان الخيار متاحاً. لا يلزم تعطيل حماية النظام."
    }
}

@Composable
private fun RolePicker(onParent: () -> Unit, onChild: () -> Unit) {
    Column(
        Modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text("FAMILY CONTROL", color = Cyan, fontSize = 27.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(8.dp))
        Text("إدارة عائلية آمنة وواضحة", color = Muted)
        Spacer(Modifier.height(32.dp))
        ActionCard("هاتف الأب", "لوحة التحكم وإدارة إعدادات العائلة", onParent)
        Spacer(Modifier.height(14.dp))
        ActionCard("هاتف الابن", "عرض القواعد ومشاركة الشاشة بإذن ظاهر", onChild)
        Spacer(Modifier.height(24.dp))
        Text("يستهدف Family Control أجهزة Android 6.0 فأحدث؛ قد تختلف الميزات حسب الجهاز وإصدار النظام.", color = Muted, fontSize = 12.sp)
    }
}

@Composable
private fun ParentHome() {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp)) {
        Text("لوحة تحكم الأب", color = Color.White, fontSize = 25.sp, fontWeight = FontWeight.Bold)
        Text("نظرة عامة على جهاز الطفل", color = Muted)
        Spacer(Modifier.height(20.dp))
        InfoCard("حالة الجهاز", "بانتظار ربط هاتف الابن")
        InfoCard("وقت الشاشة", "سيظهر بعد منح إذن إحصاءات الاستخدام")
        InfoCard("الموقع", "المشاركة غير مفعّلة")
        Text("مشاركة الشاشة المباشرة", color = Cyan, fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(vertical = 12.dp))
        InfoCard("حالة المشاركة", "غير متصل — يجب أن يبدأ الابن المشاركة ويوافق من هاتفه")
        InfoCard("المعاينة المباشرة", "سيتم عرض الصورة هنا بعد تنفيذ ربط WebRTC الآمن بين الهاتفين")
        Text("أدوات الإدارة", color = Cyan, fontWeight = FontWeight.Bold, modifier = Modifier.padding(vertical = 12.dp))
        listOf(
            "التطبيقات وحدود الاستخدام",
            "جدول النوم والدراسة",
            "الموقع الجغرافي",
            "التقارير والتنبيهات",
            "طلبات تثبيت التطبيقات"
        ).forEach { InfoCard(it, "غير مفعّل — ينتظر إعداد وربط الجهاز") }
    }
}

@Composable
private fun ChildHome(
    onRequestScreenShare: () -> Unit,
    onRequestMicrophone: () -> Unit,
    onRequestLocation: () -> Unit,
    onOpenUsageSettings: () -> Unit,
    onStopScreenShare: () -> Unit,
    onOpenXiaomiAutostart: () -> Unit,
    onOpenBatterySettings: () -> Unit,
    onOpenAppSettings: () -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var usageRows by remember { mutableStateOf<List<Pair<String, Long>>>(emptyList()) }
    var usageAccess by remember { mutableStateOf(hasUsageAccess(context)) }

    fun refreshUsage() {
        usageAccess = hasUsageAccess(context)
        usageRows = if (usageAccess) loadTodayUsage(context) else emptyList()
    }

    androidx.compose.runtime.LaunchedEffect(Unit) { refreshUsage() }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp)) {
        Text("هاتف الابن", color = Color.White, fontSize = 25.sp, fontWeight = FontWeight.Bold)
        Text("حالة الرقابة والمشاركة", color = Muted)
        Spacer(Modifier.height(12.dp))
        InfoCard("توافق الجهاز", deviceCompatibilitySummary())
        InfoCard("الشركة المصنّعة", "${Build.MANUFACTURER} — ${Build.MODEL}")
        InfoCard("إصدار Android", "${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
        Spacer(Modifier.height(8.dp))
        InfoCard("الاقتران", "لم يتم ربط الهاتف بحساب ولي الأمر")
        InfoCard("قواعد الاستخدام", "ستظهر هنا بعد المزامنة")
        InfoCard("الموقع", "لا تتم مشاركة الموقع قبل منح الإذن")

        Text("إعدادات التوافق حسب الشركة", color = Cyan, fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(vertical = 12.dp))
        InfoCard("إعداد الخلفية", backgroundGuidance())
        if (isXiaomiFamily()) {
            OutlinedButton(onClick = onOpenXiaomiAutostart, modifier = Modifier.fillMaxWidth()) {
                Text("فتح إعداد التشغيل التلقائي لـ Xiaomi", color = Color.White)
            }
        }
        InfoCard("توفير البطارية", "إذا توقفت التحديثات في الخلفية، افتح إعدادات البطارية واجعل التطبيق غير مقيّد إن كان الخيار متاحاً. تختلف الخطوات حسب الشركة وإصدار النظام.")
        OutlinedButton(onClick = onOpenBatterySettings, modifier = Modifier.fillMaxWidth()) {
            Text("فتح إعدادات البطارية", color = Color.White)
        }
        OutlinedButton(onClick = onOpenAppSettings, modifier = Modifier.fillMaxWidth()) {
            Text("فتح معلومات التطبيق والصلاحيات", color = Color.White)
        }
        Spacer(Modifier.height(12.dp))

        Button(
            onClick = onRequestLocation,
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(containerColor = Cyan, contentColor = Ink)
        ) { Text("طلب إذن الموقع") }
        Spacer(Modifier.height(12.dp))

        Text("إحصاءات وقت الشاشة", color = Cyan, fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(vertical = 12.dp))
        InfoCard(
            "صلاحية إحصاءات الاستخدام",
            if (usageAccess) "مفعّلة على هذا الهاتف" else "غير مفعّلة — افتح إعدادات Android وفعّل Family Control"
        )
        Button(
            onClick = onOpenUsageSettings,
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(containerColor = Cyan, contentColor = Ink)
        ) { Text("فتح إعدادات صلاحية الاستخدام") }
        Spacer(Modifier.height(8.dp))
        OutlinedButton(onClick = { refreshUsage() }, modifier = Modifier.fillMaxWidth()) {
            Text("تحديث إحصاءات اليوم", color = Color.White)
        }
        if (usageRows.isNotEmpty()) {
            usageRows.take(8).forEach { (appName, millis) ->
                InfoCard(appName, formatDuration(millis))
            }
        } else {
            InfoCard("ملخص الاستخدام", if (usageAccess) "لا توجد بيانات متاحة بعد؛ جرّب استخدام التطبيقات ثم حدّث." else "فعّل صلاحية الوصول إلى بيانات الاستخدام أولاً.")
        }

        Text("مشاركة الشاشة", color = Cyan, fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(vertical = 12.dp))
        InfoCard("كيف تعمل؟", "عند الضغط على بدء المشاركة سيظهر مربع Android الرسمي. يمكنك رفضه أو إيقاف المشاركة في أي وقت.")
        Button(
            onClick = onRequestScreenShare,
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(containerColor = Cyan, contentColor = Ink)
        ) { Text("بدء مشاركة الشاشة") }
        Spacer(Modifier.height(10.dp))
        OutlinedButton(
            onClick = onStopScreenShare,
            modifier = Modifier.fillMaxWidth()
        ) { Text("إيقاف مشاركة الشاشة", color = Color.White) }
        Spacer(Modifier.height(12.dp))
        Text("الميكروفون والصوت المباشر", color = Cyan, fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(vertical = 12.dp))
        InfoCard("الصوت", "طلب إذن الميكروفون عند بدء جلسة صوتية واضحة.")
        Button(
            onClick = onRequestMicrophone,
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.buttonColors(containerColor = Cyan, contentColor = Ink)
        ) { Text("السماح باستخدام الميكروفون") }
        Spacer(Modifier.height(12.dp))
        Text("هذا الزر يطلب إذن Android فقط. لم يتم بعد تنفيذ نقل الصوت بين الهاتفين. لن يعمل الميكروفون في الخلفية أو بصورة خفية.",
            color = Muted, fontSize = 12.sp)
        Spacer(Modifier.height(10.dp))
        Text("ستظهر إشعارات Android أثناء مشاركة الشاشة. لا تعمل المشاركة خفية ولا يمكن تشغيلها من هاتف الأب دون موافقة على هاتف الابن.",
            color = Muted, fontSize = 12.sp)
    }
}

/** Returns true only after the user grants Android's special Usage Access permission. */
private fun hasUsageAccess(context: Context): Boolean {
    val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
    return try {
        appOps.checkOpNoThrow(
            AppOpsManager.OPSTR_GET_USAGE_STATS,
            android.os.Process.myUid(),
            context.packageName
        ) == AppOpsManager.MODE_ALLOWED
    } catch (_: Exception) {
        false
    }
}

/** Reads today's foreground usage locally; no usage data is uploaded in this starter. */
private fun loadTodayUsage(context: Context): List<Pair<String, Long>> {
    val calendar = Calendar.getInstance().apply {
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }
    val startOfDay = calendar.timeInMillis
    val now = System.currentTimeMillis()
    val manager = context.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager

    return try {
        manager.queryUsageStats(UsageStatsManager.INTERVAL_DAILY, startOfDay, now)
            .orEmpty()
            .asSequence()
            .filter { it.totalTimeInForeground > 0L && it.packageName != context.packageName }
            .groupBy { it.packageName }
            .map { (packageName, entries) ->
                val duration = entries.sumOf { it.totalTimeInForeground }
                val label = try {
                    val appInfo = context.packageManager.getApplicationInfo(packageName, 0)
                    context.packageManager.getApplicationLabel(appInfo).toString()
                } catch (_: PackageManager.NameNotFoundException) {
                    packageName
                } catch (_: Exception) {
                    packageName
                }
                label to duration
            }
            .sortedByDescending { it.second }
            .toList()
    } catch (_: Exception) {
        emptyList()
    }
}

private fun formatDuration(durationMillis: Long): String {
    val totalMinutes = (durationMillis / 60_000L).coerceAtLeast(0L)
    val hours = totalMinutes / 60L
    val minutes = totalMinutes % 60L
    return if (hours > 0L) "${hours} ساعة و${minutes} دقيقة" else "${minutes} دقيقة"
}

@Composable
private fun ActionCard(title: String, subtitle: String, onClick: () -> Unit) {
    Card(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = Panel),
        shape = RoundedCornerShape(18.dp)
    ) {
        Column(Modifier.padding(20.dp)) {
            Text(title, color = Cyan, fontSize = 19.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(5.dp))
            Text(subtitle, color = Muted, fontSize = 13.sp)
        }
    }
}

@Composable
private fun InfoCard(title: String, value: String) {
    Card(
        modifier = Modifier.fillMaxWidth().padding(bottom = 10.dp),
        colors = CardDefaults.cardColors(containerColor = Panel),
        shape = RoundedCornerShape(16.dp)
    ) {
        Column(Modifier.padding(16.dp)) {
            Text(title, color = Cyan, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(5.dp))
            Text(value, color = Muted, fontSize = 13.sp)
        }
    }
}

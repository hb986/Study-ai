package com.tasklock.app

import android.app.AppOpsManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.os.Process
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import org.json.JSONArray
import org.json.JSONObject

private val Black = Color(0xFF000000)
private val CardColor = Color(0xFF111111)
private val Raised = Color(0xFF181818)
private val Border = Color(0xFF2B2B2B)
private val White = Color(0xFFFFFFFF)
private val Muted = Color(0xFFAAAAAA)

data class TaskItem(
    val id: Long,
    val title: String,
    val details: String,
    val targetPages: Int,
    val expectedMinutes: Int,
    val evidence: List<String> = emptyList(),
    val state: String = "لم تبدأ"
)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = android.graphics.Color.BLACK
        window.navigationBarColor = android.graphics.Color.BLACK
        setContent { TaskLockApp() }
    }
}

@Composable
private fun TaskLockApp() {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("tasklock_local", Context.MODE_PRIVATE) }
    var tasks by remember { mutableStateOf(loadTasks(prefs)) }
    var selectedTab by remember { mutableStateOf("الرئيسية") }
    var activeId by remember { mutableStateOf(prefs.getLong("active_task", -1L).takeIf { it > 0 }) }
    var showAdd by remember { mutableStateOf(false) }
    var activeSeconds by remember { mutableIntStateOf(prefs.getInt("elapsed_seconds", 0)) }

    fun persist(updated: List<TaskItem>) {
        tasks = updated
        prefs.edit().putString("tasks", encodeTasks(updated)).apply()
    }

    val evidencePicker = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        val id = activeId
        if (id != null && uris.isNotEmpty()) {
            uris.forEach { uri ->
                try { context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) } catch (_: Exception) {}
            }
            persist(tasks.map { if (it.id == id) it.copy(evidence = it.evidence + uris.map(Uri::toString), state = "الأدلة جاهزة للمراجعة") else it })
        }
    }

    LaunchedEffect(activeId) {
        while (activeId != null) {
            delay(1000)
            activeSeconds += 1
            prefs.edit().putInt("elapsed_seconds", activeSeconds).apply()
        }
    }

    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = White, onPrimary = Black, background = Black,
            surface = CardColor, onSurface = White, secondary = Muted
        )
    ) {
        CompositionLocalProviderCompat {
            Scaffold(
                containerColor = Black,
                topBar = {
                    Column(Modifier.fillMaxWidth().background(Black).padding(horizontal = 20.dp, vertical = 16.dp)) {
                        Text("TASKLOCK", color = White, fontSize = 12.sp, letterSpacing = 3.sp, fontWeight = FontWeight.Bold)
                        Text("أنجز مهمتك", color = White, fontSize = 25.sp, fontWeight = FontWeight.Bold)
                        Text("لا تقل إنك أنجزت، أثبت إنجازك.", color = Muted, fontSize = 12.sp)
                    }
                },
                bottomBar = {
                    NavigationBar(containerColor = CardColor, contentColor = White) {
                        listOf("الرئيسية", "مهامي", "التركيز", "الإعدادات").forEach { tab ->
                            NavigationBarItem(
                                selected = selectedTab == tab,
                                onClick = { selectedTab = tab },
                                icon = {
                                    Icon(
                                        when (tab) {
                                            "الرئيسية" -> Icons.Default.Home
                                            "مهامي" -> Icons.Default.Checklist
                                            "التركيز" -> Icons.Default.Timer
                                            else -> Icons.Default.Settings
                                        }, contentDescription = tab
                                    )
                                },
                                label = { Text(tab, fontSize = 10.sp) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = White, selectedTextColor = White,
                                    unselectedIconColor = Muted, unselectedTextColor = Muted,
                                    indicatorColor = Raised
                                )
                            )
                        }
                    }
                },
                floatingActionButton = {
                    if (selectedTab == "الرئيسية" || selectedTab == "مهامي") {
                        FloatingActionButton(onClick = { showAdd = true }, containerColor = White, contentColor = Black) {
                            Icon(Icons.Default.Add, contentDescription = "إضافة مهمة")
                        }
                    }
                }
            ) { padding ->
                when (selectedTab) {
                    "الرئيسية" -> Dashboard(
                        Modifier.padding(padding), tasks, activeId,
                        onAdd = { showAdd = true },
                        onStart = { task ->
                            activeId = task.id
                            activeSeconds = 0
                            prefs.edit().putLong("active_task", task.id).putInt("elapsed_seconds", 0).apply()
                            persist(tasks.map { if (it.id == task.id) it.copy(state = "قيد التنفيذ") else it })
                            selectedTab = "التركيز"
                        }
                    )
                    "مهامي" -> TaskList(
                        Modifier.padding(padding), tasks,
                        onStart = { task ->
                            activeId = task.id
                            activeSeconds = 0
                            prefs.edit().putLong("active_task", task.id).putInt("elapsed_seconds", 0).apply()
                            persist(tasks.map { if (it.id == task.id) it.copy(state = "قيد التنفيذ") else it })
                            selectedTab = "التركيز"
                        },
                        onDelete = { id -> persist(tasks.filterNot { it.id == id }) }
                    )
                    "التركيز" -> FocusScreen(
                        Modifier.padding(padding),
                        task = tasks.firstOrNull { it.id == activeId },
                        seconds = activeSeconds,
                        onAddEvidence = { evidencePicker.launch(arrayOf("image/*", "application/pdf")) },
                        onClearSession = {
                            activeId = null
                            prefs.edit().remove("active_task").putInt("elapsed_seconds", 0).apply()
                            selectedTab = "مهامي"
                        },
                        onSubmit = {
                            val id = activeId
                            if (id != null) {
                                persist(tasks.map { if (it.id == id) it.copy(state = "بانتظار التحقق") else it })
                            }
                        }
                    )
                    else -> SettingsScreen(Modifier.padding(padding), context)
                }
            }

            if (showAdd) {
                AddTaskDialog(
                    onDismiss = { showAdd = false },
                    onSave = { title, details, pages, minutes ->
                        val task = TaskItem(System.currentTimeMillis(), title, details, pages, minutes)
                        persist(tasks + task)
                        showAdd = false
                    }
                )
            }
        }
    }
}

@Composable
private fun CompositionLocalProviderCompat(content: @Composable () -> Unit) {
    androidx.compose.runtime.CompositionLocalProvider(
        androidx.compose.ui.platform.LocalLayoutDirection provides androidx.compose.ui.unit.LayoutDirection.Rtl,
        content = content
    )
}

@Composable
private fun Dashboard(
    modifier: Modifier, tasks: List<TaskItem>, activeId: Long?,
    onAdd: () -> Unit, onStart: (TaskItem) -> Unit
) {
    val completed = tasks.count { it.state == "مكتملة" }
    Column(modifier.fillMaxSize().padding(horizontal = 18.dp).padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            StatCard("كل المهام", tasks.size.toString(), Modifier.weight(1f))
            StatCard("المكتملة", completed.toString(), Modifier.weight(1f))
            StatCard("المتبقية", (tasks.size - completed).coerceAtLeast(0).toString(), Modifier.weight(1f))
        }
        CardBox {
            Text("ابدأ بخطوة صغيرة", color = White, fontSize = 19.sp, fontWeight = FontWeight.Bold)
            Text("اختر مهمة واحدة وركّز عليها حتى تنتهي.", color = Muted, fontSize = 12.sp)
            Button(onClick = onAdd, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = White, contentColor = Black)) {
                Icon(Icons.Default.Add, null)
                Spacer(Modifier.width(6.dp))
                Text("إضافة مهمة جديدة")
            }
        }
        Text("مهامك", color = White, fontSize = 18.sp, fontWeight = FontWeight.Bold)
        if (tasks.isEmpty()) EmptyState("لسه مفيش مهام", "اضغط إضافة مهمة لإنشاء أول مهمة ليك.")
        else LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(bottom = 90.dp)) {
            items(tasks.takeLast(5).reversed(), key = { it.id }) { task ->
                TaskCard(task, onStart = { onStart(task) })
            }
        }
    }
}

@Composable
private fun TaskList(modifier: Modifier, tasks: List<TaskItem>, onStart: (TaskItem) -> Unit, onDelete: (Long) -> Unit) {
    Column(modifier.fillMaxSize().padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("كل المهام", color = White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        Text("يتم حفظ مهامك محليًا على الجهاز.", color = Muted, fontSize = 12.sp)
        if (tasks.isEmpty()) EmptyState("لا توجد مهام بعد", "أنشئ مهمة جديدة من زر +.")
        else LazyColumn(verticalArrangement = Arrangement.spacedBy(10.dp), contentPadding = PaddingValues(bottom = 24.dp)) {
            items(tasks.reversed(), key = { it.id }) { task ->
                CardBox {
                    Text(task.title, color = White, fontWeight = FontWeight.Bold, fontSize = 16.sp)
                    Text(task.details.ifBlank { "بدون وصف إضافي" }, color = Muted, fontSize = 12.sp)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(task.state, color = Muted, fontSize = 11.sp)
                        Row {
                            TextButton(onClick = { onDelete(task.id) }) { Text("حذف", color = Muted) }
                            Button(onClick = { onStart(task) }, colors = ButtonDefaults.buttonColors(containerColor = White, contentColor = Black)) {
                                Text(if (task.state == "قيد التنفيذ") "متابعة" else "ابدأ")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FocusScreen(
    modifier: Modifier, task: TaskItem?, seconds: Int,
    onAddEvidence: () -> Unit, onClearSession: () -> Unit, onSubmit: () -> Unit
) {
    Column(modifier.fillMaxSize().padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text("وضع التركيز", color = White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        if (task == null) {
            EmptyState("لا توجد مهمة نشطة", "اختر مهمة من قائمة مهامي واضغط ابدأ.")
        } else {
            CardBox {
                Text("المهمة الحالية", color = Muted, fontSize = 11.sp)
                Text(task.title, color = White, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Text(task.details, color = Muted, fontSize = 12.sp)
                Text(formatTime(seconds), color = White, fontSize = 38.sp, fontWeight = FontWeight.Bold)
                Text("الوقت المستغرق", color = Muted, fontSize = 11.sp)
                HorizontalDivider(color = Border)
                Text("متطلبات الإنجاز", color = White, fontWeight = FontWeight.Bold)
                if (task.targetPages > 0) Text("عدد الصفحات المستهدف: ${task.targetPages}", color = Muted, fontSize = 12.sp)
                Text("الملفات المرفقة: ${task.evidence.size}", color = Muted, fontSize = 12.sp)
                Button(onClick = onAddEvidence, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = White, contentColor = Black)) {
                    Icon(Icons.Default.AddAPhoto, null)
                    Spacer(Modifier.width(8.dp))
                    Text("إضافة صور أو ملفات إثبات")
                }
                OutlinedButton(onClick = onSubmit, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.outlinedButtonColors(contentColor = White)) {
                    Text("إرسال الأدلة للمراجعة")
                }
                OutlinedButton(onClick = onClearSession, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.outlinedButtonColors(contentColor = Muted)) {
                    Text("إنهاء جلسة التركيز")
                }
                Text(
                    if (task.state == "بانتظار التحقق") "تم حفظ الأدلة كطلب مراجعة. لم يتم اعتماد الإنجاز تلقائيًا." else "رفع الملفات لا يعني قبول المهمة؛ يلزم تفعيل خدمة التحقق وربطها قبل اعتماد الإنجاز.",
                    color = Muted, fontSize = 11.sp
                )
            }
        }
    }
}

@Composable
private fun SettingsScreen(modifier: Modifier, context: Context) {
    Column(modifier.fillMaxSize().padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("الإعدادات", color = White, fontSize = 22.sp, fontWeight = FontWeight.Bold)
        CardBox {
            Text("إدارة التطبيقات", color = White, fontWeight = FontWeight.Bold)
            Text("حالة إذن إحصاءات الاستخدام: ${if (hasUsageAccess(context)) "مُفعّل" else "غير مُفعّل"}", color = if (hasUsageAccess(context)) White else Muted, fontSize = 12.sp)
            Text("الإذن يسمح بقراءة إحصاءات الاستخدام فقط. هذا الإصدار لا يمنع فتح التطبيقات ولا يقفل الهاتف.", color = Muted, fontSize = 12.sp)
            Button(
                onClick = {
                    try { context.startActivity(Intent(android.provider.Settings.ACTION_USAGE_ACCESS_SETTINGS)) } catch (_: Exception) {}
                },
                colors = ButtonDefaults.buttonColors(containerColor = White, contentColor = Black)
            ) { Text("فتح صلاحية إحصاءات الاستخدام") }
        }
        CardBox {
            Text("حالة التكاملات", color = White, fontWeight = FontWeight.Bold)
            Text("التخزين المحلي: يعمل", color = Muted, fontSize = 12.sp)
            Text("Gemini: يحتاج إعداد مفتاح آمن وخدمة وسيطة", color = Muted, fontSize = 12.sp)
            Text("حظر التطبيقات: يحتاج تهيئة Android مخصصة واختبار صلاحيات", color = Muted, fontSize = 12.sp)
        }
        Text("يحتفظ TASKLOCK ببيانات المهام على هذا الجهاز في هذا الإصدار.", color = Muted, fontSize = 11.sp)
    }
}

@Composable
private fun AddTaskDialog(onDismiss: () -> Unit, onSave: (String, String, Int, Int) -> Unit) {
    var title by remember { mutableStateOf("") }
    var details by remember { mutableStateOf("") }
    var pages by remember { mutableStateOf("0") }
    var minutes by remember { mutableStateOf("30") }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CardColor,
        title = { Text("مهمة جديدة", color = White, fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(title, { title = it }, label = { Text("عنوان المهمة") }, singleLine = true)
                OutlinedTextField(details, { details = it }, label = { Text("وصف المهمة") }, minLines = 2)
                OutlinedTextField(pages, { pages = it.filter(Char::isDigit) }, label = { Text("عدد الصفحات (اختياري)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true)
                OutlinedTextField(minutes, { minutes = it.filter(Char::isDigit) }, label = { Text("المدة المتوقعة بالدقائق") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true)
            }
        },
        confirmButton = {
            Button(
                onClick = { if (title.isNotBlank()) onSave(title.trim(), details.trim(), pages.toIntOrNull() ?: 0, (minutes.toIntOrNull() ?: 30).coerceAtLeast(1)) },
                enabled = title.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = White, contentColor = Black)
            ) { Text("حفظ المهمة") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("إلغاء", color = Muted) } }
    )
}

@Composable
private fun TaskCard(task: TaskItem, onStart: () -> Unit) {
    CardBox {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Text(task.title, color = White, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                Text(task.state, color = Muted, fontSize = 11.sp)
            }
            Button(onClick = onStart, colors = ButtonDefaults.buttonColors(containerColor = White, contentColor = Black)) {
                Text(if (task.state == "قيد التنفيذ") "متابعة" else "ابدأ")
            }
        }
    }
}

@Composable
private fun StatCard(label: String, value: String, modifier: Modifier = Modifier) {
    Card(modifier, shape = RoundedCornerShape(18.dp), colors = CardDefaults.cardColors(containerColor = CardColor)) {
        Column(Modifier.padding(13.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text(value, color = White, fontSize = 23.sp, fontWeight = FontWeight.Bold)
            Text(label, color = Muted, fontSize = 10.sp)
        }
    }
}

@Composable
private fun CardBox(content: @Composable ColumnScope.() -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(containerColor = CardColor),
        border = androidx.compose.foundation.BorderStroke(1.dp, Border)
    ) {
        Column(Modifier.padding(17.dp), verticalArrangement = Arrangement.spacedBy(11.dp), content = content)
    }
}

@Composable
private fun EmptyState(title: String, subtitle: String) {
    CardBox {
        Icon(Icons.Default.TaskAlt, null, tint = White, modifier = Modifier.size(34.dp))
        Text(title, color = White, fontWeight = FontWeight.Bold)
        Text(subtitle, color = Muted, fontSize = 12.sp)
    }
}

private fun formatTime(seconds: Int): String = "%02d:%02d:%02d".format(seconds / 3600, (seconds / 60) % 60, seconds % 60)

private fun loadTasks(prefs: android.content.SharedPreferences): List<TaskItem> {
    return try {
        val array = JSONArray(prefs.getString("tasks", "[]"))
        (0 until array.length()).map { i ->
            val o = array.getJSONObject(i)
            val evidenceArray = o.optJSONArray("evidence") ?: JSONArray()
            TaskItem(
                o.getLong("id"), o.getString("title"), o.optString("details"),
                o.optInt("pages"), o.optInt("minutes"),
                (0 until evidenceArray.length()).map { evidenceArray.getString(it) },
                o.optString("state", "لم تبدأ")
            )
        }
    } catch (_: Exception) { emptyList() }
}

private fun encodeTasks(tasks: List<TaskItem>): String {
    val array = JSONArray()
    tasks.forEach { task ->
        val evidence = JSONArray()
        task.evidence.forEach(evidence::put)
        array.put(JSONObject().apply {
            put("id", task.id); put("title", task.title); put("details", task.details)
            put("pages", task.targetPages); put("minutes", task.expectedMinutes)
            put("evidence", evidence); put("state", task.state)
        })
    }
    return array.toString()
}


private fun hasUsageAccess(context: Context): Boolean {
    return try {
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        appOps.checkOpNoThrow(
            AppOpsManager.OPSTR_GET_USAGE_STATS,
            Process.myUid(),
            context.packageName
        ) == AppOpsManager.MODE_ALLOWED
    } catch (_: Exception) {
        false
    }
}

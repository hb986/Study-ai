package com.studyai.app.focus

import android.content.Intent
import android.provider.Settings
import android.content.pm.PackageManager
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.graphics.Color

private data class LimitApp(val label: String, val packageName: String)

@Composable
fun AppLimitsScreen() {
    val context = LocalContext.current
    val apps = remember {
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        context.packageManager.queryIntentActivities(intent, PackageManager.MATCH_ALL)
            .mapNotNull { info ->
                val pkg = info.activityInfo?.packageName ?: return@mapNotNull null
                if (pkg == context.packageName) null else LimitApp(info.loadLabel(context.packageManager).toString(), pkg)
            }.distinctBy { it.packageName }.sortedBy { it.label.lowercase() }
    }
    var pin by remember { mutableStateOf("2468") }
    var status by remember { mutableStateOf<String?>(null) }
    var refresh by remember { mutableIntStateOf(0) }
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("حدود استخدام التطبيقات", style = MaterialTheme.typography.headlineSmall, color = Color.White)
        Text("حدد عدد الدقائق اليومية لكل تطبيق. عند انتهاء الوقت تظهر شاشة قفل داخل Study AI.", color = Color.LightGray, fontSize = 13.sp)
        OutlinedTextField(value = pin, onValueChange = { pin = it.filter(Char::isDigit).take(8) }, label = { Text("رمز السماح (4 إلى 8 أرقام)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.fillMaxWidth())
        Button(onClick = {
            if (pin.length in 4..8) { AppLimitStore.setPin(context, pin); status = "تم حفظ رمز السماح." }
            else status = "اكتب من 4 إلى 8 أرقام."
        }, modifier = Modifier.fillMaxWidth()) { Text("حفظ الرمز") }
        OutlinedButton(onClick = { context.startActivity(Intent(Settings.ACTION_USAGE_ACCESS_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }, modifier = Modifier.fillMaxWidth()) { Text("1) تفعيل صلاحية الوصول للاستخدام") }
        OutlinedButton(onClick = { context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }, modifier = Modifier.fillMaxWidth()) { Text("2) تفعيل خدمة Study AI من إمكانية الوصول") }
        Text("وقت يومي بالدقائق — اكتب 0 لإلغاء الحد", color = Color.White, style = MaterialTheme.typography.titleMedium)
        apps.forEach { app ->
            var minutes by remember(app.packageName, refresh) { mutableStateOf(AppLimitStore.limit(context, app.packageName).toString()) }
            Card(colors = CardDefaults.cardColors(containerColor = Color(0xFF202020)), shape = RoundedCornerShape(14.dp)) {
                Row(Modifier.fillMaxWidth().padding(12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Column(Modifier.weight(1f)) {
                        Text(app.label, color = Color.White)
                        Text(app.packageName, color = Color.LightGray, fontSize = 9.sp)
                    }
                    OutlinedTextField(value = minutes, onValueChange = { minutes = it.filter(Char::isDigit).take(4) }, modifier = Modifier.width(92.dp), singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), label = { Text("دقائق") })
                    Button(onClick = {
                        AppLimitStore.setLimit(context, app.packageName, minutes.toIntOrNull() ?: 0)
                        status = "تم حفظ حد " + app.label
                        refresh++
                    }) { Text("حفظ") }
                }
            }
        }
        status?.let { Text(it, color = Color.White, fontSize = 12.sp) }
        Text("مهم: يلزم تفعيل الصلاحيتين يدويًا. الخدمة لا تقرأ محتوى الشاشة أو الرسائل. يمكنك إيقافها من إعدادات إمكانية الوصول. قد يتأخر احتساب الوقت قليلًا حسب تحديثات Android.", color = Color.LightGray, fontSize = 11.sp)
    }
}

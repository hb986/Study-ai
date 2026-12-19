package com.studyai.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

private val Ink = Color(0xFF101010)
private val Paper = Color(0xFFF5F5F5)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent { StudyAiApp() }
    }
}

@Composable
fun StudyAiApp() {
    var page by remember { mutableStateOf("الرئيسية") }
    var question by remember { mutableStateOf("") }
    MaterialTheme(colorScheme = darkColorScheme(
        background = Ink, surface = Color(0xFF202020),
        primary = Color.White, onPrimary = Ink,
        onBackground = Color.White, onSurface = Color.White
    )) {
        Scaffold(containerColor = Ink, bottomBar = {
            NavigationBar(containerColor = Color(0xFF191919)) {
                listOf("الرئيسية", "مدرس AI", "اختبارات", "تركيز").forEach {
                    NavigationBarItem(selected = page == it, onClick = { page = it },
                        icon = {}, label = { Text(it, fontSize = 11.sp) })
                }
            }
        }) { padding ->
            LazyColumn(Modifier.fillMaxSize().padding(padding).padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                item {
                    Text("STUDY AI", fontSize = 13.sp, letterSpacing = 3.sp, color = Color.LightGray)
                    Text("أهلاً بيك 👋", fontSize = 30.sp, fontWeight = FontWeight.Bold)
                    Text("خطوة صغيرة كل يوم تصنع فرقاً كبيراً.", color = Color.LightGray)
                }
                item {
                    Card(colors = CardDefaults.cardColors(containerColor = Paper), shape = RoundedCornerShape(24.dp)) {
                        Column(Modifier.padding(20.dp)) {
                            Text("خطتك تبدأ من هنا", color = Ink, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                            Text("نظّم مذاكرتك، راجع أخطاءك، واختبر مستواك.", color = Color.DarkGray)
                            Spacer(Modifier.height(14.dp))
                            Button(onClick = { page = "مدرس AI" }, colors = ButtonDefaults.buttonColors(containerColor = Ink)) {
                                Text("ابدأ المذاكرة")
                            }
                        }
                    }
                }
                item {
                    Text(page, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                    when (page) {
                        "مدرس AI" -> {
                            OutlinedTextField(value = question, onValueChange = { question = it },
                                modifier = Modifier.fillMaxWidth(), label = { Text("اكتب سؤالك الدراسي") })
                            Text("سيتم تفعيل مدرس Gemini بعد إعداد Firebase AI Logic.", color = Color.LightGray)
                        }
                        "اختبارات" -> Text("قريباً: اختبارات حسب مستواك ومراجعة الأخطاء.", color = Color.LightGray)
                        "تركيز" -> Text("وضع التركيز اختياري، ويحتاج إذن واضح منك لمتابعة وقت استخدام التطبيقات.", color = Color.LightGray)
                        else -> Text("تابع تقدمك ومهامك الدراسية من هنا.", color = Color.LightGray)
                    }
                }
            }
        }
    }
}

package com.studyai.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.runtime.CompositionLocalProvider
import com.google.firebase.auth.FirebaseUser
import com.studyai.app.data.AiTutorRepository
import com.studyai.app.data.AuthRepository
import com.studyai.app.data.StudentRepository
import com.studyai.app.data.StudentSummary
import com.studyai.app.focus.AppLimitsScreen
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val AppBg = Color(0xFF0B0B0B)
private val Panel = Color(0xFF181818)
private val PanelRaised = Color(0xFF242424)
private val MainText = Color(0xFFF6F6F6)
private val SecondaryText = Color(0xFFA5A5A5)
private val Lime = Color(0xFFE5E5E5)
private val Blue = Color(0xFFB4B4B4)
private val Border = Color(0xFF333333)

private enum class AppPage(val label: String) {
    HOME("الرئيسية"), TUTOR("مدرس AI"), QUIZ("اختبارات"), FOCUS("تركيز"), PROFILE("حسابي"), APP_LIMITS("حدود التطبيقات")
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = android.graphics.Color.rgb(9, 11, 14)
        window.navigationBarColor = android.graphics.Color.rgb(9, 11, 14)
        setContent { StudyAiTheme { StudyAiRoot() } }
    }
}

@Composable
private fun StudyAiTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            primary = Lime,
            onPrimary = Color(0xFF131313),
            secondary = Blue,
            background = AppBg,
            onBackground = MainText,
            surface = Panel,
            onSurface = MainText,
            error = Color(0xFFA4A4A4)
        ),
        content = content
    )
}

@Composable
private fun StudyAiRoot() {
    val authRepository = remember { AuthRepository() }
    val studentRepository = remember { StudentRepository() }
    val aiRepository = remember { AiTutorRepository() }
    var user by remember { mutableStateOf(authRepository.currentUser) }
    var guestMode by rememberSaveable { mutableStateOf(false) }
    var page by rememberSaveable { mutableStateOf(AppPage.HOME) }
    var summary by remember { mutableStateOf(StudentSummary()) }
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()

    DisposableEffect(user?.uid) {
        val registration = user?.uid?.let { uid ->
            studentRepository.listenSummary(uid) { summary = it }
        }
        onDispose { registration?.remove() }
    }

    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl) {
        if (user == null && !guestMode) {
            AuthScreen(
                onSubmit = { register, name, email, password, finish ->
                    if (register) {
                        authRepository.createAccount(name, email, password) { resultUser, error ->
                            if (resultUser != null) {
                                user = resultUser
                                guestMode = false
                                page = AppPage.HOME
                            }
                            finish(error)
                        }
                    } else {
                        authRepository.signIn(email, password) { resultUser, error ->
                            if (resultUser != null) {
                                user = resultUser
                                guestMode = false
                                page = AppPage.HOME
                            }
                            finish(error)
                        }
                    }
                },
                onReset = { email, finish ->
                    authRepository.sendPasswordReset(email, finish)
                },
                onGuest = { guestMode = true }
            )
        } else {
            Scaffold(
                containerColor = AppBg,
                snackbarHost = { SnackbarHost(snackbarHostState) },
                bottomBar = {
                    NavigationBar(
                        containerColor = Color(0xFF141414),
                        tonalElevation = 0.dp
                    ) {
                        AppPage.entries.forEach { destination ->
                            val icon = when (destination) {
                                AppPage.HOME -> Icons.Filled.Home
                                AppPage.TUTOR -> Icons.Filled.AutoAwesome
                                AppPage.QUIZ -> Icons.Filled.Quiz
                                AppPage.FOCUS -> Icons.Filled.Timer
                                AppPage.PROFILE -> Icons.Filled.Person
                                AppPage.APP_LIMITS -> Icons.Filled.Apps
                            }
                            NavigationBarItem(
                                selected = page == destination,
                                onClick = { page = destination },
                                icon = { Icon(icon, contentDescription = destination.label, modifier = Modifier.size(21.dp)) },
                                label = { Text(destination.label, fontSize = 10.sp, maxLines = 1) },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = Lime,
                                    selectedTextColor = Lime,
                                    unselectedIconColor = SecondaryText,
                                    unselectedTextColor = SecondaryText,
                                    indicatorColor = Color(0xFF2F2F2F)
                                )
                            )
                        }
                    }
                }
            ) { inset ->
                Column(
                    Modifier.fillMaxSize()
                        .padding(inset)
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 18.dp, vertical = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(17.dp)
                ) {
                    when (page) {
                        AppPage.HOME -> HomeScreen(
                            user = user,
                            summary = summary,
                            guestMode = guestMode,
                            onNavigate = { page = it }
                        )
                        AppPage.TUTOR -> TutorScreen(
                            repository = aiRepository,
                            onMessage = { message ->
                                scope.launch { snackbarHostState.showSnackbar(message) }
                            }
                        )
                        AppPage.QUIZ -> QuizScreen(
                            onFinish = { topic, correct, total ->
                                user?.uid?.let { studentRepository.saveQuizResult(it, topic, correct, total) }
                                scope.launch { snackbarHostState.showSnackbar("تم حفظ نتيجتك. أحسنت!") }
                            }
                        )
                        AppPage.FOCUS -> FocusScreen(
                            onManageLimits = { page = AppPage.APP_LIMITS },
                            onSessionComplete = { minutes ->
                                user?.uid?.let { studentRepository.saveStudySession(it, minutes.toLong()) }
                                scope.launch { snackbarHostState.showSnackbar("انتهت الجلسة! تم تسجيل وقت المذاكرة.") }
                            }
                        )
                        AppPage.APP_LIMITS -> AppLimitsScreen()
                        AppPage.PROFILE -> ProfileScreen(
                            user = user,
                            guestMode = guestMode,
                            onSignOut = {
                                authRepository.signOut()
                                user = null
                                guestMode = false
                                page = AppPage.HOME
                            },
                            onSignIn = { guestMode = false }
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                }
            }
        }
    }
}

@Composable
private fun AuthScreen(
    onSubmit: (Boolean, String, String, String, (String?) -> Unit) -> Unit,
    onReset: (String, (String?) -> Unit) -> Unit,
    onGuest: () -> Unit
) {
    var register by rememberSaveable { mutableStateOf(false) }
    var name by rememberSaveable { mutableStateOf("") }
    var email by rememberSaveable { mutableStateOf("") }
    var password by rememberSaveable { mutableStateOf("") }
    var passwordVisible by rememberSaveable { mutableStateOf(false) }
    var loading by rememberSaveable { mutableStateOf(false) }
    var message by rememberSaveable { mutableStateOf<String?>(null) }
    var messageSuccess by rememberSaveable { mutableStateOf(false) }

    Box(
        Modifier.fillMaxSize().background(AppBg).imePadding(),
        contentAlignment = Alignment.Center
    ) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Box(
                Modifier.size(74.dp).background(Color(0xFF2E2E2E), RoundedCornerShape(24.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(Icons.Filled.AutoAwesome, contentDescription = null, tint = Lime, modifier = Modifier.size(37.dp))
            }
            Text("STUDY AI", color = Lime, fontSize = 13.sp, letterSpacing = 4.sp, fontWeight = FontWeight.Bold)
            Text(
                if (register) "ابدأ رحلتك الدراسية" else "ذاكر بذكاء، مش بمجهود أكتر",
                color = MainText,
                fontSize = 25.sp,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center
            )
            Text(
                if (register) "أنشئ حسابك واحفظ تقدمك ونتائجك في مكان واحد." else "سجّل دخولك عشان تتابع تقدمك وتستخدم أدوات Study AI.",
                color = SecondaryText,
                fontSize = 13.sp,
                textAlign = TextAlign.Center,
                lineHeight = 20.sp
            )

            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(26.dp),
                colors = CardDefaults.cardColors(containerColor = Panel)
            ) {
                Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(13.dp)) {
                    Text(if (register) "إنشاء حساب جديد" else "تسجيل الدخول", color = MainText, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                    if (register) {
                        AuthField(value = name, onValueChange = { name = it }, label = "الاسم", leading = { Icon(Icons.Filled.Person, null) })
                    }
                    AuthField(
                        value = email,
                        onValueChange = { email = it },
                        label = "البريد الإلكتروني",
                        keyboardType = KeyboardType.Email,
                        leading = { Icon(Icons.Filled.MailOutline, null) }
                    )
                    OutlinedTextField(
                        value = password,
                        onValueChange = { password = it },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        label = { Text("كلمة المرور") },
                        leadingIcon = { Icon(Icons.Filled.Lock, null) },
                        trailingIcon = {
                            IconButton(onClick = { passwordVisible = !passwordVisible }) {
                                Icon(if (passwordVisible) Icons.Filled.VisibilityOff else Icons.Filled.Visibility, contentDescription = "إظهار كلمة المرور")
                            }
                        },
                        visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
                        shape = RoundedCornerShape(14.dp),
                        colors = authFieldColors()
                    )
                    if (message != null) {
                        Text(message.orEmpty(), color = if (messageSuccess) Lime else MaterialTheme.colorScheme.error, fontSize = 12.sp)
                    }
                    Button(
                        onClick = {
                            message = null
                            messageSuccess = false
                            when {
                                register && name.trim().length < 2 -> message = "اكتب اسمك بشكل صحيح."
                                !email.contains("@") -> message = "اكتب بريدًا إلكترونيًا صحيحًا."
                                password.length < 6 -> message = "كلمة المرور لازم تكون 6 أحرف على الأقل."
                                else -> {
                                    loading = true
                                    onSubmit(register, name, email, password) { error ->
                                        loading = false
                                        message = error
                                        messageSuccess = false
                                    }
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth().height(52.dp),
                        enabled = !loading,
                        shape = RoundedCornerShape(15.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = Lime, contentColor = Color(0xFF151515))
                    ) {
                        if (loading) CircularProgressIndicator(modifier = Modifier.size(20.dp), color = Color(0xFF151515), strokeWidth = 2.dp)
                        else Text(if (register) "إنشاء الحساب" else "دخول", fontWeight = FontWeight.Bold)
                    }
                    if (!register) {
                        TextButton(
                            onClick = {
                                if (!email.contains("@")) {
                                    message = "اكتب بريدك الإلكتروني الأول."
                                    messageSuccess = false
                                } else {
                                    loading = true
                                    message = null
                                    messageSuccess = false
                                    onReset(email) { error ->
                                        loading = false
                                        message = error ?: "تم إرسال رابط إعادة تعيين كلمة المرور إلى بريدك."
                                        messageSuccess = error == null
                                    }
                                }
                            },
                            modifier = Modifier.align(Alignment.CenterHorizontally)
                        ) { Text("نسيت كلمة المرور؟", color = Blue) }
                    }
                    HorizontalDivider(color = Border)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                        Text(if (register) "عندك حساب بالفعل؟" else "لسه معندكش حساب؟", color = SecondaryText, fontSize = 12.sp)
                        TextButton(onClick = { register = !register; message = null; messageSuccess = false }) {
                            Text(if (register) "سجّل دخولك" else "أنشئ حساب", color = Lime, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
            OutlinedButton(
                onClick = onGuest,
                modifier = Modifier.fillMaxWidth().height(50.dp),
                shape = RoundedCornerShape(15.dp),
                colors = ButtonDefaults.outlinedButtonColors(contentColor = MainText)
            ) {
                Text("استكشف التطبيق كضيف")
                Spacer(Modifier.width(8.dp))
                Icon(Icons.Filled.ArrowBack, contentDescription = null)
            }
            Text("بتسجيلك، أنت توافق على استخدام بيانات الحساب لتشغيل خدمات الدراسة وحفظ تقدمك.", color = SecondaryText, fontSize = 10.sp, textAlign = TextAlign.Center, lineHeight = 16.sp)
        }
    }
}

@Composable
private fun AuthField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    keyboardType: KeyboardType = KeyboardType.Text,
    leading: @Composable () -> Unit
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = Modifier.fillMaxWidth(),
        singleLine = true,
        label = { Text(label) },
        leadingIcon = leading,
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
        shape = RoundedCornerShape(14.dp),
        colors = authFieldColors()
    )
}

@Composable
private fun authFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = Lime,
    unfocusedBorderColor = Border,
    focusedLabelColor = Lime,
    unfocusedLabelColor = SecondaryText,
    focusedTextColor = MainText,
    unfocusedTextColor = MainText,
    cursorColor = Lime,
    focusedLeadingIconColor = Lime,
    unfocusedLeadingIconColor = SecondaryText
)

@Composable
private fun PageHeading(kicker: String, title: String, description: String) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(kicker, color = Lime, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
        Text(title, color = MainText, fontSize = 27.sp, fontWeight = FontWeight.Bold)
        Text(description, color = SecondaryText, fontSize = 12.sp, lineHeight = 19.sp)
    }
}

@Composable
private fun HomeScreen(
    user: FirebaseUser?,
    summary: StudentSummary,
    guestMode: Boolean,
    onNavigate: (AppPage) -> Unit
) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text("STUDY AI", color = Lime, fontSize = 11.sp, letterSpacing = 3.sp, fontWeight = FontWeight.Bold)
            Text("أهلاً " + (user?.displayName?.takeIf { it.isNotBlank() } ?: "بيك") + " 👋", color = MainText, fontSize = 25.sp, fontWeight = FontWeight.Bold)
            Text("جاهز تحقق إنجاز جديد النهارده؟", color = SecondaryText, fontSize = 12.sp)
        }
        Box(Modifier.size(46.dp).background(PanelRaised, CircleShape), contentAlignment = Alignment.Center) {
            Icon(Icons.Filled.NotificationsNone, contentDescription = "الإشعارات", tint = MainText)
        }
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(26.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF262626))
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Surface(color = Color(0xFF3F3F3F), shape = RoundedCornerShape(40.dp)) {
                    Text("خطوة بخطوة", color = Lime, modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp), fontSize = 10.sp, fontWeight = FontWeight.Bold)
                }
                Spacer(Modifier.weight(1f))
                Icon(Icons.Filled.AutoAwesome, contentDescription = null, tint = Lime)
            }
            Text("مستقبلك بيتبني من مذاكرتك النهارده.", color = MainText, fontSize = 22.sp, fontWeight = FontWeight.Bold, lineHeight = 30.sp)
            Text("اسأل مدرسك الذكي، اختبر فهمك، وخصص وقت للتركيز.", color = Color(0xFFC8C8C8), fontSize = 12.sp, lineHeight = 19.sp)
            Button(
                onClick = { onNavigate(AppPage.TUTOR) },
                colors = ButtonDefaults.buttonColors(containerColor = Lime, contentColor = Color(0xFF181818)),
                shape = RoundedCornerShape(13.dp)
            ) {
                Text("ابدأ جلسة مذاكرة", fontWeight = FontWeight.Bold)
                Spacer(Modifier.width(7.dp))
                Icon(Icons.Filled.ArrowBack, contentDescription = null)
            }
        }
    }

    Text("ملخص تقدمك", color = MainText, fontSize = 18.sp, fontWeight = FontWeight.Bold)
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        MetricTile("وقت المذاكرة", summary.studyMinutes.toString() + " د", Icons.Filled.Schedule, Modifier.weight(1f))
        MetricTile("الاختبارات", summary.quizCount.toString(), Icons.Filled.Quiz, Modifier.weight(1f))
    }
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        MetricTile("إجابات صحيحة", summary.correctAnswers.toString(), Icons.Filled.CheckCircle, Modifier.weight(1f))
        MetricTile("الحالة", if (guestMode) "ضيف" else "متصل", Icons.Filled.VerifiedUser, Modifier.weight(1f))
    }

    Text("أدواتك الدراسية", color = MainText, fontSize = 18.sp, fontWeight = FontWeight.Bold)
    FeatureTile(Icons.Filled.AutoAwesome, "مدرس الذكاء الاصطناعي", "شرح وحل أسئلة ومراجعة الدروس.", "افتح المدرس") { onNavigate(AppPage.TUTOR) }
    FeatureTile(Icons.Filled.Quiz, "اختبر مستواك", "أسئلة تدريبية مع نتيجة وتفسير.", "ابدأ اختبار") { onNavigate(AppPage.QUIZ) }
    FeatureTile(Icons.Filled.Timer, "جلسة تركيز", "مؤقت مذاكرة مع تسجيل وقت الجلسة.", "ابدأ التركيز") { onNavigate(AppPage.FOCUS) }

    if (guestMode) {
        Text("أنت بتستخدم وضع الضيف. سجّل الدخول لحفظ تقدمك ونتائجك على حسابك.", color = Blue, fontSize = 11.sp, lineHeight = 17.sp)
    }
}

@Composable
private fun MetricTile(title: String, value: String, icon: androidx.compose.ui.graphics.vector.ImageVector, modifier: Modifier = Modifier) {
    Card(modifier, shape = RoundedCornerShape(19.dp), colors = CardDefaults.cardColors(containerColor = Panel)) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
            Icon(icon, contentDescription = null, tint = Lime, modifier = Modifier.size(20.dp))
            Text(value, color = MainText, fontSize = 21.sp, fontWeight = FontWeight.Bold)
            Text(title, color = SecondaryText, fontSize = 10.sp)
        }
    }
}

@Composable
private fun FeatureTile(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    detail: String,
    action: String,
    onClick: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth().clickable(onClick = onClick),
        shape = RoundedCornerShape(19.dp),
        colors = CardDefaults.cardColors(containerColor = Panel)
    ) {
        Row(Modifier.padding(15.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(44.dp).background(PanelRaised, RoundedCornerShape(14.dp)), contentAlignment = Alignment.Center) {
                Icon(icon, contentDescription = null, tint = Lime)
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(title, color = MainText, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                Text(detail, color = SecondaryText, fontSize = 10.sp, lineHeight = 16.sp)
                Text(action, color = Lime, fontSize = 10.sp, fontWeight = FontWeight.Bold)
            }
            Icon(Icons.Filled.ChevronLeft, contentDescription = null, tint = SecondaryText)
        }
    }
}

@Composable
private fun TutorScreen(
    repository: AiTutorRepository,
    onMessage: (String) -> Unit
) {
    var question by rememberSaveable { mutableStateOf("") }
    var answer by rememberSaveable { mutableStateOf("") }
    var grade by rememberSaveable { mutableStateOf("الثانوي") }
    var subject by rememberSaveable { mutableStateOf("عام") }
    var loading by rememberSaveable { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    PageHeading("YOUR AI STUDY PARTNER", "مدرسك الذكي", "اسأل عن درس أو مفهوم، وخد شرحًا منظمًا باللغة العربية.")
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("إعدادي", "الثانوي").forEach { level ->
                FilterChip(selected = grade == level, onClick = { grade = level }, label = { Text(level) })
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf("عام", "رياضيات", "علوم").forEach { item ->
                FilterChip(selected = subject == item, onClick = { subject = item }, label = { Text(item) })
            }
        }
    }
    Card(shape = RoundedCornerShape(22.dp), colors = CardDefaults.cardColors(containerColor = Panel)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("اكتب سؤالك هنا", color = MainText, fontWeight = FontWeight.Bold)
            OutlinedTextField(
                value = question,
                onValueChange = { question = it },
                modifier = Modifier.fillMaxWidth(),
                minLines = 4,
                placeholder = { Text("مثلاً: اشرحلي قانون نيوتن الثاني بمثال...", color = SecondaryText) },
                shape = RoundedCornerShape(15.dp),
                colors = authFieldColors()
            )
            Button(
                onClick = {
                    if (question.isNotBlank() && !loading) {
                        loading = true
                        answer = ""
                        scope.launch {
                            try {
                                answer = repository.ask(question.trim(), grade, subject)
                            } catch (error: Exception) {
                                answer = "حصلت مشكلة أثناء الاتصال بالمدرس الذكي. تأكد من تفعيل Firebase AI Logic وربط التطبيق بالمشروع، ثم حاول مرة أخرى."
                                onMessage(error.localizedMessage ?: "تعذر الاتصال بخدمة الذكاء الاصطناعي.")
                            } finally {
                                loading = false
                            }
                        }
                    }
                },
                enabled = question.isNotBlank() && !loading,
                modifier = Modifier.fillMaxWidth().height(49.dp),
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(containerColor = Lime, contentColor = AppBg)
            ) {
                if (loading) CircularProgressIndicator(modifier = Modifier.size(19.dp), color = AppBg, strokeWidth = 2.dp)
                else {
                    Icon(Icons.Filled.Send, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text("اسأل المدرس", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
    if (answer.isNotBlank()) {
        Card(shape = RoundedCornerShape(20.dp), colors = CardDefaults.cardColors(containerColor = PanelRaised)) {
            Column(Modifier.padding(17.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Filled.AutoAwesome, contentDescription = null, tint = Lime)
                    Spacer(Modifier.width(8.dp))
                    Text("إجابة Study AI", color = Lime, fontWeight = FontWeight.Bold)
                }
                Text(answer, color = MainText, fontSize = 13.sp, lineHeight = 22.sp)
            }
        }
    }
    Text("مناسب للمذاكرة", color = MainText, fontSize = 17.sp, fontWeight = FontWeight.Bold)
    FeatureTile(Icons.Filled.MenuBook, "شرح الدروس", "شرح واضح مع أمثلة تدريجية.", "اكتب سؤالك") { question = "اشرح لي أهم أفكار الدرس مع مثال." }
    FeatureTile(Icons.Filled.Lightbulb, "تبسيط المفاهيم", "حوّل المعلومة الصعبة لخطوات سهلة.", "جرّب الآن") { question = "بسّط لي هذا المفهوم خطوة بخطوة." }
}

private data class PracticeQuestion(
    val prompt: String,
    val options: List<String>,
    val correctIndex: Int,
    val explanation: String
)

@Composable
private fun QuizScreen(onFinish: (String, Int, Int) -> Unit) {
    val questions = remember {
        listOf(
            PracticeQuestion(
                "ما ناتج 7 × 8؟",
                listOf("54", "56", "64", "48"),
                1,
                "لأن 7 × 8 = 56."
            ),
            PracticeQuestion(
                "ما وحدة قياس القوة في النظام الدولي؟",
                listOf("الجول", "الواط", "النيوتن", "المتر"),
                2,
                "تقاس القوة بوحدة النيوتن ويرمز لها بالحرف N."
            ),
            PracticeQuestion(
                "أي مما يلي يُعد من حالات المادة الأساسية؟",
                listOf("الضوء", "الصوت", "الصلبة", "الطاقة"),
                2,
                "الحالة الصلبة إحدى حالات المادة الأساسية."
            )
        )
    }
    var index by rememberSaveable { mutableIntStateOf(0) }
    var selected by rememberSaveable { mutableIntStateOf(-1) }
    var score by rememberSaveable { mutableIntStateOf(0) }
    var finished by rememberSaveable { mutableStateOf(false) }

    PageHeading("SMART PRACTICE", "اختبر فهمك", "تدريب قصير تجريبي. نتيجتك هتتحفظ في حسابك بعد الانتهاء.")
    if (finished) {
        Card(shape = RoundedCornerShape(23.dp), colors = CardDefaults.cardColors(containerColor = Panel)) {
            Column(Modifier.fillMaxWidth().padding(22.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Icon(Icons.Filled.EmojiEvents, contentDescription = null, tint = Lime, modifier = Modifier.size(44.dp))
                Text("خلصت الاختبار!", color = MainText, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                Text(score.toString() + " من " + questions.size, color = Lime, fontSize = 32.sp, fontWeight = FontWeight.Bold)
                Text("راجع شرح الأسئلة واستمر في التدريب.", color = SecondaryText, fontSize = 12.sp)
                Button(onClick = { index = 0; selected = -1; score = 0; finished = false }, colors = ButtonDefaults.buttonColors(containerColor = Lime, contentColor = AppBg)) {
                    Text("إعادة الاختبار")
                }
            }
        }
    } else {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("السؤال " + (index + 1) + " / " + questions.size, color = SecondaryText, fontSize = 12.sp)
            Text("النتيجة: " + score, color = Lime, fontSize = 12.sp, fontWeight = FontWeight.Bold)
        }
        LinearProgressIndicator(
            progress = { (index + 1).toFloat() / questions.size.toFloat() },
            modifier = Modifier.fillMaxWidth().height(6.dp),
            color = Lime,
            trackColor = Border
        )
        val current = questions[index]
        Card(shape = RoundedCornerShape(22.dp), colors = CardDefaults.cardColors(containerColor = Panel)) {
            Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(current.prompt, color = MainText, fontSize = 18.sp, fontWeight = FontWeight.Bold, lineHeight = 27.sp)
                current.options.forEachIndexed { optionIndex, option ->
                    val isCorrect = optionIndex == current.correctIndex
                    val isSelected = selected == optionIndex
                    val background = when {
                        selected != -1 && isCorrect -> Color(0xFF333333)
                        selected == optionIndex && !isCorrect -> Color(0xFF292929)
                        else -> PanelRaised
                    }
                    Row(
                        Modifier.fillMaxWidth().background(background, RoundedCornerShape(13.dp))
                            .clickable(enabled = selected == -1) { selected = optionIndex }
                            .padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(selected = isSelected, onClick = { if (selected == -1) selected = optionIndex }, enabled = selected == -1, colors = RadioButtonDefaults.colors(selectedColor = Lime))
                        Spacer(Modifier.width(8.dp))
                        Text(option, color = MainText, fontSize = 13.sp)
                    }
                }
                if (selected != -1) {
                    Text(if (selected == current.correctIndex) "إجابة صحيحة! ممتاز." else "مش مشكلة، راجع الإجابة الصحيحة.", color = if (selected == current.correctIndex) Lime else Color(0xFFBCBCBC), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    Text(current.explanation, color = SecondaryText, fontSize = 12.sp, lineHeight = 19.sp)
                }
                Button(
                    onClick = {
                        val updatedScore = score + if (selected == current.correctIndex) 1 else 0
                        score = updatedScore
                        if (index == questions.lastIndex) {
                            finished = true
                            onFinish("تدريب عام", updatedScore, questions.size)
                        } else {
                            index++
                            selected = -1
                        }
                    },
                    enabled = selected != -1,
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(13.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = Lime, contentColor = AppBg)
                ) { Text(if (index == questions.lastIndex) "إنهاء الاختبار" else "السؤال التالي", fontWeight = FontWeight.Bold) }
            }
        }
    }
    Text("بنك الأسئلة الحالي تجريبي وموجود داخل التطبيق. إضافة المناهج والامتحانات المخصصة هتحتاج بنك محتوى معتمد.", color = SecondaryText, fontSize = 10.sp, lineHeight = 16.sp)
}

@Composable
private fun FocusScreen(onManageLimits: () -> Unit, onSessionComplete: (Int) -> Unit) {
    var remaining by rememberSaveable { mutableIntStateOf(25 * 60) }
    var running by rememberSaveable { mutableStateOf(false) }
    var saved by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(running, remaining) {
        if (running && remaining > 0) {
            delay(1000)
            remaining -= 1
        } else if (running && remaining == 0) {
            running = false
        }
    }
    LaunchedEffect(remaining, running) {
        if (remaining == 0 && !running && !saved) {
            saved = true
            onSessionComplete(25)
        }
    }

    PageHeading("DEEP FOCUS", "وقت التركيز", "جلسة منظمة تساعدك تركز في مهمة واحدة وتاخد استراحة بعدها.")
    Card(shape = RoundedCornerShape(26.dp), colors = CardDefaults.cardColors(containerColor = Panel)) {
        Column(Modifier.fillMaxWidth().padding(22.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Box(Modifier.size(118.dp).background(Color(0xFF2E2E2E), CircleShape), contentAlignment = Alignment.Center) {
                Icon(Icons.Filled.Timer, contentDescription = null, tint = Lime, modifier = Modifier.size(54.dp))
            }
            Text(String.format("%02d:%02d", remaining / 60, remaining % 60), color = MainText, fontSize = 42.sp, fontWeight = FontWeight.Bold)
            Text(if (remaining == 0) "أحسنت! انتهت الجلسة." else if (running) "أنت في جلسة تركيز" else "جاهز تبدأ؟", color = SecondaryText, fontSize = 12.sp)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(
                    onClick = { if (remaining == 0) { remaining = 25 * 60; saved = false } else running = !running },
                    colors = ButtonDefaults.buttonColors(containerColor = Lime, contentColor = AppBg),
                    shape = RoundedCornerShape(14.dp)
                ) {
                    Icon(if (running) Icons.Filled.Pause else Icons.Filled.PlayArrow, contentDescription = null)
                    Spacer(Modifier.width(6.dp))
                    Text(if (running) "إيقاف مؤقت" else if (remaining == 0) "جلسة جديدة" else "ابدأ")
                }
                OutlinedButton(
                    onClick = { running = false; remaining = 25 * 60; saved = false },
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = MainText)
                ) {
                    Icon(Icons.Filled.Refresh, contentDescription = null)
                    Spacer(Modifier.width(5.dp))
                    Text("إعادة")
                }
            }
        }
    }
    Button(onClick = onManageLimits, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = Lime, contentColor = AppBg)) {
        Icon(Icons.Filled.Apps, contentDescription = null); Spacer(Modifier.width(8.dp)); Text("إدارة وقت التطبيقات")
    }
    FeatureTile(Icons.Filled.SelfImprovement, "استراحة قصيرة", "بعد الجلسة، خذ استراحة بعيدًا عن الشاشة.", "نصيحة") {}
    Text("المؤقت يعمل داخل التطبيق فقط. لا يراقب التطبيقات الأخرى ولا يمنعها.", color = SecondaryText, fontSize = 10.sp, lineHeight = 16.sp)
}

@Composable
private fun ProfileScreen(
    user: FirebaseUser?,
    guestMode: Boolean,
    onSignOut: () -> Unit,
    onSignIn: () -> Unit
) {
    PageHeading("YOUR ACCOUNT", "حسابك", "إدارة ملفك الشخصي وتسجيل الخروج.")
    Card(shape = RoundedCornerShape(22.dp), colors = CardDefaults.cardColors(containerColor = Panel)) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(54.dp).background(PanelRaised, CircleShape), contentAlignment = Alignment.Center) {
                    Icon(Icons.Filled.Person, contentDescription = null, tint = Lime, modifier = Modifier.size(28.dp))
                }
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(user?.displayName?.takeIf { it.isNotBlank() } ?: if (guestMode) "مستخدم ضيف" else "طالب Study AI", color = MainText, fontWeight = FontWeight.Bold)
                    Text(user?.email ?: if (guestMode) "التصفح كضيف" else "لم يتم تسجيل الدخول", color = SecondaryText, fontSize = 11.sp)
                }
            }
            HorizontalDivider(color = Border)
            ProfileInfoRow(Icons.Filled.School, "المرحلة الدراسية", "يمكن تخصيصها بعد إعداد ملف الطالب")
            ProfileInfoRow(Icons.Filled.CloudDone, "مزامنة البيانات", if (user != null) "متاحة عبر Firestore" else "تحتاج تسجيل الدخول")
            ProfileInfoRow(Icons.Filled.Security, "حماية الحساب", "مصادقة Firebase")
        }
    }
    if (guestMode) {
        Button(onClick = onSignIn, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.buttonColors(containerColor = Lime, contentColor = AppBg)) {
            Text("تسجيل الدخول أو إنشاء حساب")
        }
    } else if (user != null) {
        OutlinedButton(onClick = onSignOut, modifier = Modifier.fillMaxWidth(), colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFFB4B4B4))) {
            Icon(Icons.Filled.Logout, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("تسجيل الخروج")
        }
    }
    Text("بيانات حسابك محفوظة في مشروع Firebase المرتبط بالتطبيق. لا تشارك كلمة المرور أو رموز التحقق مع أي شخص.", color = SecondaryText, fontSize = 10.sp, lineHeight = 17.sp)
}

@Composable
private fun ProfileInfoRow(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, subtitle: String) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, contentDescription = null, tint = Lime)
        Spacer(Modifier.width(12.dp))
        Column {
            Text(title, color = MainText, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            Text(subtitle, color = SecondaryText, fontSize = 10.sp)
        }
    }
}

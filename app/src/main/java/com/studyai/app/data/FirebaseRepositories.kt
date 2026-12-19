package com.studyai.app.data

import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeBackend
import com.google.firebase.ai.ai
import com.google.firebase.ai.generativeModel
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.UserProfileChangeRequest
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.SetOptions

class AuthRepository(
    private val auth: FirebaseAuth = FirebaseAuth.getInstance(),
    private val db: FirebaseFirestore = FirebaseFirestore.getInstance()
) {
    val currentUser: FirebaseUser?
        get() = auth.currentUser

    fun signIn(email: String, password: String, callback: (FirebaseUser?, String?) -> Unit) {
        auth.signInWithEmailAndPassword(email.trim(), password)
            .addOnCompleteListener { task ->
                if (task.isSuccessful) callback(task.result.user, null)
                else callback(null, task.exception?.localizedMessage ?: "تعذر تسجيل الدخول. راجع البيانات وحاول مرة أخرى.")
            }
    }

    fun createAccount(
        name: String,
        email: String,
        password: String,
        callback: (FirebaseUser?, String?) -> Unit
    ) {
        auth.createUserWithEmailAndPassword(email.trim(), password)
            .addOnCompleteListener { task ->
                if (!task.isSuccessful) {
                    callback(null, task.exception?.localizedMessage ?: "تعذر إنشاء الحساب.")
                    return@addOnCompleteListener
                }

                val user = task.result.user
                if (user == null) {
                    callback(null, "تم إنشاء الحساب لكن تعذر قراءة بيانات المستخدم.")
                    return@addOnCompleteListener
                }

                val profile = UserProfileChangeRequest.Builder()
                    .setDisplayName(name.trim())
                    .build()

                user.updateProfile(profile).addOnCompleteListener {
                    val userData = mapOf(
                        "uid" to user.uid,
                        "displayName" to name.trim(),
                        "email" to email.trim(),
                        "createdAt" to FieldValue.serverTimestamp(),
                        "accountType" to "student"
                    )
                    db.collection("users").document(user.uid)
                        .set(userData, SetOptions.merge())
                    callback(user, null)
                }
            }
    }

    fun sendPasswordReset(email: String, callback: (String?) -> Unit) {
        auth.sendPasswordResetEmail(email.trim())
            .addOnCompleteListener { task ->
                callback(
                    if (task.isSuccessful) null
                    else task.exception?.localizedMessage ?: "تعذر إرسال رسالة الاستعادة."
                )
            }
    }

    fun signOut() = auth.signOut()
}

data class StudentSummary(
    val studyMinutes: Long = 0,
    val quizCount: Long = 0,
    val correctAnswers: Long = 0
)

class StudentRepository(
    private val db: FirebaseFirestore = FirebaseFirestore.getInstance()
) {
    fun listenSummary(uid: String, onChange: (StudentSummary) -> Unit): ListenerRegistration {
        return db.collection("users").document(uid)
            .collection("stats").document("summary")
            .addSnapshotListener { snapshot, _ ->
                if (snapshot == null || !snapshot.exists()) {
                    onChange(StudentSummary())
                } else {
                    onChange(
                        StudentSummary(
                            studyMinutes = snapshot.getLong("studyMinutes") ?: 0,
                            quizCount = snapshot.getLong("quizCount") ?: 0,
                            correctAnswers = snapshot.getLong("correctAnswers") ?: 0
                        )
                    )
                }
            }
    }

    fun saveQuizResult(uid: String, topic: String, correct: Int, total: Int) {
        val userRef = db.collection("users").document(uid)
        val result = mapOf(
            "topic" to topic,
            "correct" to correct,
            "total" to total,
            "createdAt" to FieldValue.serverTimestamp()
        )
        userRef.collection("quizResults").add(result)
        userRef.collection("stats").document("summary").set(
            mapOf(
                "quizCount" to FieldValue.increment(1),
                "correctAnswers" to FieldValue.increment(correct.toLong())
            ),
            SetOptions.merge()
        )
    }

    fun saveStudySession(uid: String, minutes: Long) {
        if (minutes <= 0) return
        val userRef = db.collection("users").document(uid)
        userRef.collection("studySessions").add(
            mapOf(
                "minutes" to minutes,
                "createdAt" to FieldValue.serverTimestamp()
            )
        )
        userRef.collection("stats").document("summary").set(
            mapOf("studyMinutes" to FieldValue.increment(minutes)),
            SetOptions.merge()
        )
    }

    fun saveTaskState(uid: String, taskId: String, completed: Boolean) {
        db.collection("users").document(uid)
            .collection("tasks").document(taskId)
            .set(
                mapOf(
                    "completed" to completed,
                    "updatedAt" to FieldValue.serverTimestamp()
                ),
                SetOptions.merge()
            )
    }
}

class AiTutorRepository {
    private val model = Firebase.ai(backend = GenerativeBackend.googleAI())
        .generativeModel("gemini-3.6-flash")

    suspend fun ask(question: String, grade: String, subject: String): String {
        val prompt = """
            أنت مدرس Study AI لطلاب المرحلة الإعدادية والثانوية.
            اشرح باللغة العربية البسيطة وبأسلوب مناسب للطالب.
            الصف الدراسي: $grade
            المادة: $subject
            سؤال الطالب: $question

            قواعد الإجابة:
            1. ابدأ بإجابة مباشرة وواضحة.
            2. اشرح الفكرة خطوة بخطوة عند الحاجة.
            3. استخدم مثالاً تعليمياً قصيراً.
            4. لا تخترع معلومة إذا لم تكن متأكداً؛ وضّح ما يحتاج إلى تحقق.
            5. لا تعطِ إجابة مختصرة فقط عندما يطلب الطالب شرحاً.
        """.trimIndent()
        return model.generateContent(prompt).text
            ?.takeIf { it.isNotBlank() }
            ?: "لم يصل رد نصي من المدرس. جرّب صياغة السؤال بطريقة أخرى."
    }
}

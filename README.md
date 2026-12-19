# Study AI
تطبيق أندرويد تعليمي عربي باستخدام Kotlin وJetpack Compose.

## بناء APK
شغّل GitHub Actions يدوياً بعد إضافة Secret باسم `FIREBASE_CONFIG_JSON_BASE64` يحتوي محتوى ملف `google-services.json` بعد تحويله إلى Base64. لا ترفع ملف Firebase مباشرة إلى مستودع عام.

## الحالة
هذه نسخة تأسيسية للواجهة والبناء. تسجيل الدخول ومزامنة Firestore وربط Gemini واختبارات الذكاء الاصطناعي تحتاج استكمال الإعداد والتنفيذ والاختبار قبل اعتبارها جاهزة.

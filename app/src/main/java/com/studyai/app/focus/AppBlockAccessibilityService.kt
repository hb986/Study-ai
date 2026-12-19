package com.studyai.app.focus

import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.view.accessibility.AccessibilityEvent
import android.accessibilityservice.AccessibilityService
import android.view.WindowManager
import android.view.Gravity
import android.graphics.PixelFormat
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.EditText
import android.widget.Button
import android.view.View
import java.security.MessageDigest
import java.util.Calendar

object AppLimitStore {
    private const val PREFS = "study_ai_app_limits"
    private const val PIN_HASH = "pin_hash"
    private const val ALLOWED_UNTIL = "allowed_until"
    fun prefs(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    fun limit(context: Context, pkg: String) = prefs(context).getInt("limit_$pkg", 0)
    fun setLimit(context: Context, pkg: String, minutes: Int) {
        prefs(context).edit().putInt("limit_$pkg", minutes.coerceIn(0, 1440)).apply()
    }
    fun packages(context: Context): Set<String> = prefs(context).all.keys
        .filter { it.startsWith("limit_") && prefs(context).getInt(it, 0) > 0 }
        .map { it.removePrefix("limit_") }.toSet()
    fun setPin(context: Context, pin: String) {
        prefs(context).edit().putString(PIN_HASH, hash(pin)).apply()
    }
    fun checkPin(context: Context, pin: String): Boolean {
        val stored = prefs(context).getString(PIN_HASH, null) ?: return false
        return stored == hash(pin)
    }
    private fun hash(value: String): String = MessageDigest.getInstance("SHA-256")
        .digest(value.toByteArray()).joinToString("") { "%02x".format(it) }
    fun allowForSession(context: Context) {
        prefs(context).edit().putLong(ALLOWED_UNTIL, System.currentTimeMillis() + 15 * 60 * 1000L).apply()
    }
    fun isAllowed(context: Context) = prefs(context).getLong(ALLOWED_UNTIL, 0L) > System.currentTimeMillis()
    fun usedMinutes(context: Context, pkg: String): Long {
        val cal = Calendar.getInstance()
        cal.set(Calendar.HOUR_OF_DAY, 0); cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0); cal.set(Calendar.MILLISECOND, 0)
        val manager = context.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
        return (manager.queryAndAggregateUsageStats(cal.timeInMillis, System.currentTimeMillis())
            ?.get(pkg)?.totalTimeInForeground ?: 0L) / 60000L
    }
}

class AppBlockAccessibilityService : AccessibilityService() {
    private var lockView: View? = null
    private var lockedPackage: String? = null

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event?.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val pkg = event.packageName?.toString() ?: return
        if (pkg == packageName || pkg == "com.android.settings") return
        val limit = AppLimitStore.limit(this, pkg)
        if (limit <= 0 || AppLimitStore.isAllowed(this)) {
            removeLock()
            return
        }
        if (AppLimitStore.usedMinutes(this, pkg) >= limit) showLock(pkg)
        else removeLock()
    }

    private fun showLock(pkg: String) {
        if (lockedPackage == pkg && lockView != null) return
        removeLock()
        lockedPackage = pkg
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(36, 36, 36, 36)
            background = GradientDrawable().apply {
                setColor(Color.rgb(12, 12, 12)); cornerRadius = 42f
                setStroke(2, Color.DKGRAY)
            }
        }
        panel.addView(TextView(this).apply {
            text = "انتهى وقت الاستخدام"; textSize = 23f
            setTextColor(Color.WHITE); typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
        }, LinearLayout.LayoutParams(-1, -2))
        panel.addView(TextView(this).apply {
            text = "اكتب رمز السماح للمتابعة لمدة 15 دقيقة."
            textSize = 14f; setTextColor(Color.LTGRAY); gravity = Gravity.CENTER
            setPadding(0, 18, 0, 18)
        })
        val pin = EditText(this).apply {
            hint = "رمز الدخول"; setTextColor(Color.WHITE); setHintTextColor(Color.GRAY)
            inputType = 2; gravity = Gravity.CENTER
        }
        panel.addView(pin, LinearLayout.LayoutParams(-1, -2))
        val error = TextView(this).apply {
            setTextColor(Color.RED); gravity = Gravity.CENTER; textSize = 12f
        }
        panel.addView(error)
        panel.addView(Button(this).apply {
            text = "فتح لمدة 15 دقيقة"
            setOnClickListener {
                if (AppLimitStore.checkPin(this@AppBlockAccessibilityService, pin.text.toString())) {
                    AppLimitStore.allowForSession(this@AppBlockAccessibilityService)
                    removeLock()
                } else error.text = "الرمز غير صحيح"
            }
        }, LinearLayout.LayoutParams(-1, -2))
        panel.addView(Button(this).apply {
            text = "العودة إلى الشاشة الرئيسية"
            setOnClickListener {
                removeLock()
                startActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
        }, LinearLayout.LayoutParams(-1, -2))
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT
        )
        try {
            (getSystemService(WINDOW_SERVICE) as WindowManager).addView(panel, params)
            lockView = panel
        } catch (_: Exception) { lockView = null }
    }

    private fun removeLock() {
        lockView?.let { try { (getSystemService(WINDOW_SERVICE) as WindowManager).removeView(it) } catch (_: Exception) {} }
        lockView = null
        lockedPackage = null
    }

    override fun onInterrupt() { removeLock() }
    override fun onDestroy() { removeLock(); super.onDestroy() }
}

package com.amine.nialauncher

import android.accessibilityservice.AccessibilityService
import android.app.Application
import android.content.Context
import android.view.accessibility.AccessibilityEvent
import java.io.PrintWriter
import java.io.StringWriter

/** Saves any crash so it is shown on next start instead of silently closing. */
class NiaApp : Application() {
    override fun onCreate() {
        super.onCreate()
        val def = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { t, e ->
            val sw = StringWriter(); e.printStackTrace(PrintWriter(sw))
            getSharedPreferences("nia", Context.MODE_PRIVATE).edit().putString("crash", sw.toString().take(4000)).commit()
            def?.uncaughtException(t, e)
        }
    }
}

/** Accessibility service used only to lock the screen (double-tap on home). */
class LockService : AccessibilityService() {
    override fun onServiceConnected() { instance = this }
    override fun onUnbind(intent: android.content.Intent?): Boolean { instance = null; return super.onUnbind(intent) }
    override fun onAccessibilityEvent(event: AccessibilityEvent?) {}
    override fun onInterrupt() {}
    companion object {
        var instance: LockService? = null
        fun lock(): Boolean = instance?.performGlobalAction(GLOBAL_ACTION_LOCK_SCREEN) ?: false
        fun notifications(): Boolean = instance?.performGlobalAction(GLOBAL_ACTION_NOTIFICATIONS) ?: false
    }
}

package com.focusguard

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.content.SharedPreferences
import android.view.accessibility.AccessibilityEvent

class AppWatcherService : AccessibilityService() {

    companion object {
        // 监控的 App 包名
        val DEFAULT_PACKAGES = mapOf(
            "com.xingin.xhs" to "小红书",
            "tv.danmaku.bili" to "哔哩哔哩",
            "com.max.xiaoheihe" to "小黑盒"
        )

        const val ACTION_SESSION_START = "com.focusguard.SESSION_START"
        const val ACTION_SESSION_END = "com.focusguard.SESSION_END"
        const val EXTRA_TARGET_PACKAGE = "target_package"
        const val EXTRA_DURATION_MINUTES = "duration_minutes"
        const val EXTRA_PURPOSE = "purpose"

        @Volatile
        var isRunning = false
    }

    private val prefs: SharedPreferences by lazy {
        getSharedPreferences("focusguard_prefs", MODE_PRIVATE)
    }

    private var lastDetectedPackage = ""
    private var lastDetectedTime = 0L

    override fun onServiceConnected() {
        super.onServiceConnected()
        isRunning = true
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        if (event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return

        val packageName = event.packageName?.toString() ?: return

        // 防抖：同一包名 2 秒内只处理一次
        val now = System.currentTimeMillis()
        if (packageName == lastDetectedPackage && now - lastDetectedTime < 2000) return

        // 检查是否是监控的 App
        val monitoredPackages = getMonitoredPackages()
        if (packageName !in monitoredPackages) {
            if (packageName != "com.focusguard" && packageName != "com.focusguard.debug") {
                lastDetectedPackage = packageName
                lastDetectedTime = now
            }
            return
        }

        lastDetectedPackage = packageName
        lastDetectedTime = now

        // 检查是否已有活跃会话
        val sessionApp = prefs.getString("active_session_app", "")
        val sessionEnd = prefs.getLong("active_session_end", 0L)

        if (sessionApp == packageName && sessionEnd > now) {
            // 有有效会话，直接放行
            return
        }

        // 清除过期会话
        if (sessionEnd <= now && sessionApp?.isNotEmpty() == true) {
            prefs.edit()
                .remove("active_session_app")
                .remove("active_session_end")
                .apply()
        }

        // 弹出意图设置界面
        val intent = Intent(this, IntentDialogActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_SINGLE_TOP or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_TARGET_PACKAGE, packageName)
        }
        startActivity(intent)
    }

    private fun getMonitoredPackages(): Set<String> {
        val saved = prefs.getStringSet("monitored_packages", null)
        return saved ?: DEFAULT_PACKAGES.keys
    }

    override fun onInterrupt() {
        isRunning = false
    }

    override fun onDestroy() {
        super.onDestroy()
        isRunning = false
    }
}

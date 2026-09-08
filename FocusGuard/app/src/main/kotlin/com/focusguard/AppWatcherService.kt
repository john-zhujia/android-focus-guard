package com.focusguard

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.content.SharedPreferences
import android.util.Log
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

        // 防止对话框重复弹出的保护标记
        @Volatile
        var isDialogShowing = false

        // 当前处于前台的应用包名（用于精确判断用户是否还在目标软件中）
        @Volatile
        var currentForegroundPackage = ""
    }

    private val prefs: SharedPreferences by lazy {
        getSharedPreferences("focusguard_prefs", MODE_PRIVATE)
    }

    private var lastDetectedPackage = ""
    private var lastDetectedTime = 0L

    override fun onServiceConnected() {
        try {
            super.onServiceConnected()
            isRunning = true
            Log.d("AppWatcherService", "Service connected successfully")
            // 启动常驻前台保活服务，防止 ColorOS 杀进程导致无障碍服务崩溃掉线
            val keeperIntent = Intent(this, KeeperService::class.java)
            androidx.core.content.ContextCompat.startForegroundService(this, keeperIntent)
        } catch (t: Throwable) {
            Log.e("AppWatcherService", "Error in onServiceConnected", t)
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        isRunning = true
        try {
            val keeperIntent = Intent(this, KeeperService::class.java)
            androidx.core.content.ContextCompat.startForegroundService(this, keeperIntent)
        } catch (e: Exception) { }
        return START_STICKY
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        try {
            if (event == null) return
            if (event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return

            val targetPkg = event.packageName?.toString() ?: return
            currentForegroundPackage = targetPkg

            // 如果当前拦截弹窗已经在显示，或者属于自己的界面，直接放行不处理
            if (isDialogShowing || targetPkg == packageName || targetPkg == "$packageName.debug") {
                return
            }

            val now = System.currentTimeMillis()

            // 检查是否在监控列表
            val monitoredPackages = getMonitoredPackages()
            if (targetPkg !in monitoredPackages) {
                lastDetectedPackage = targetPkg
                lastDetectedTime = now
                return
            }

            // 防抖：同一应用短时间内不重复触发
            if (targetPkg == lastDetectedPackage && now - lastDetectedTime < 1500) {
                return
            }

            // 检查是否已有合法活跃会话
            val sessionApp = prefs.getString("active_session_app", "")
            val sessionEnd = prefs.getLong("active_session_end", 0L)

            if (sessionApp == targetPkg && sessionEnd > now) {
                // 会话未过期，允许正常使用
                return
            }

            // 清除过期会话
            if (sessionEnd <= now && !sessionApp.isNullOrEmpty()) {
                prefs.edit()
                    .remove("active_session_app")
                    .remove("active_session_end")
                    .apply()
            }

            lastDetectedPackage = targetPkg
            lastDetectedTime = now

            // 弹出意图设置界面
            val intent = Intent(this, IntentDialogActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP or
                        Intent.FLAG_ACTIVITY_CLEAR_TOP
                putExtra(EXTRA_TARGET_PACKAGE, targetPkg)
            }
            startActivity(intent)
        } catch (t: Throwable) {
            Log.e("AppWatcherService", "Exception in onAccessibilityEvent", t)
        }
    }

    private fun getMonitoredPackages(): Set<String> {
        return try {
            val saved = prefs.getStringSet("monitored_packages", null)
            saved ?: DEFAULT_PACKAGES.keys
        } catch (e: Exception) {
            DEFAULT_PACKAGES.keys
        }
    }

    override fun onInterrupt() {
        isRunning = false
        Log.w("AppWatcherService", "Service onInterrupt called")
    }

    override fun onDestroy() {
        super.onDestroy()
        isRunning = false
        isDialogShowing = false
        Log.w("AppWatcherService", "Service onDestroy called")
    }
}

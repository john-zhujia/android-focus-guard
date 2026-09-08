package com.focusguard

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.util.Log
import androidx.lifecycle.LifecycleService
import androidx.core.app.NotificationCompat
import com.focusguard.AppWatcherService.Companion.EXTRA_DURATION_MINUTES
import com.focusguard.AppWatcherService.Companion.EXTRA_PURPOSE
import com.focusguard.AppWatcherService.Companion.EXTRA_TARGET_PACKAGE

class CountdownService : LifecycleService() {

    companion object {
        const val CHANNEL_ID = "focusguard_countdown"
        const val NOTIFICATION_ID = 1001
        const val ACTION_STOP = "com.focusguard.STOP_COUNTDOWN"
    }

    private var targetPackage = ""
    private var durationMinutes = 0
    private var purpose = ""
    private var finishRunnable: Runnable? = null
    private val handler = Handler(Looper.getMainLooper())

    private val prefs: SharedPreferences by lazy {
        getSharedPreferences("focusguard_prefs", MODE_PRIVATE)
    }

    private val notificationManager by lazy {
        getSystemService(NotificationManager::class.java)
    }

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        super.onStartCommand(intent, flags, startId)

        if (intent?.action == ACTION_STOP) {
            stopSession()
            return START_NOT_STICKY
        }

        targetPackage = intent?.getStringExtra(EXTRA_TARGET_PACKAGE) ?: ""
        durationMinutes = intent?.getIntExtra(EXTRA_DURATION_MINUTES, 0) ?: 0
        purpose = intent?.getStringExtra(EXTRA_PURPOSE) ?: ""

        val purposeText = if (purpose == "research") "搜资料" else "放松"
        val appName = AppWatcherService.DEFAULT_PACKAGES[targetPackage] ?: targetPackage
        val totalMs = durationMinutes * 60 * 1000L
        val endTimeMs = System.currentTimeMillis() + totalMs

        // 必须立即调用 startForeground，避免 Android 14 抛出 ForegroundServiceDidNotStartInTimeException
        try {
            val initialNotification = buildNotification(appName, purposeText, endTimeMs)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) { // Android 14+ 必须指定 specialUse
                startForeground(NOTIFICATION_ID, initialNotification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
            } else {
                startForeground(NOTIFICATION_ID, initialNotification)
            }
        } catch (t: Throwable) {
            Log.e("CountdownService", "startForeground failed", t)
        }

        if (targetPackage.isEmpty() || durationMinutes <= 0) {
            stopSelf()
            return START_NOT_STICKY
        }

        // 开始倒计时（采用系统原生 Chronometer + 单次定时调度，绝不每秒唤醒 CPU 导致 ColorOS 异常耗电杀进程）
        startCountdown(totalMs, appName, purposeText)

        return START_REDELIVER_INTENT
    }

    private fun startCountdown(totalMs: Long, appName: String, purposeText: String) {
        finishRunnable?.let { handler.removeCallbacks(it) }
        val runnable = Runnable {
            onSessionFinished(appName, purposeText)
        }
        finishRunnable = runnable
        handler.postDelayed(runnable, totalMs)
    }

    private fun onSessionFinished(appName: String, purposeText: String) {
        // 清除会话
        prefs.edit()
            .remove("active_session_app")
            .remove("active_session_end")
            .remove("active_session_purpose")
            .apply()

        // 记录统计
        val todayKey = "stat_${java.text.SimpleDateFormat("yyyyMMdd").format(java.util.Date())}_${targetPackage}"
        val existing = prefs.getInt(todayKey, 0)
        prefs.edit().putInt(todayKey, existing + durationMinutes).apply()

        // 只有当用户还停留在被监控的 App 里，才踢回桌面
        if (isTargetAppInForeground()) {
            try {
                val homeIntent = Intent(Intent.ACTION_MAIN).apply {
                    addCategory(Intent.CATEGORY_HOME)
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK
                }
                startActivity(homeIntent)
            } catch (t: Throwable) {
                Log.e("CountdownService", "Error returning to home", t)
            }
        }

        // 显示完成通知
        try {
            val doneNotification = NotificationCompat.Builder(this, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_timer)
                .setContentTitle("⏰ 时间到！")
                .setContentText("$appName 使用时间 ${durationMinutes} 分钟已结束，已将其拦截")
                .setAutoCancel(true)
                .setPriority(NotificationCompat.PRIORITY_HIGH)
                .build()
            notificationManager.notify(NOTIFICATION_ID + 1, doneNotification)
        } catch (t: Throwable) {
            Log.e("CountdownService", "Error posting done notification", t)
        }

        stopSelf()
    }

    private fun isTargetAppInForeground(): Boolean {
        return try {
            // 优先通过无障碍服务实时获取前台运行的包名（准确率 100%）
            if (AppWatcherService.currentForegroundPackage.isNotEmpty()) {
                return AppWatcherService.currentForegroundPackage == targetPackage
            }
            val am = getSystemService(android.app.ActivityManager::class.java)
            val tasks = am.getRunningTasks(1)
            val topPackage = tasks?.firstOrNull()?.topActivity?.packageName
            topPackage == targetPackage
        } catch (e: Exception) {
            // 无法判断时，保守处理：不踢出
            false
        }
    }

    private fun stopSession() {
        finishRunnable?.let { handler.removeCallbacks(it) }
        finishRunnable = null
        prefs.edit()
            .remove("active_session_app")
            .remove("active_session_end")
            .remove("active_session_purpose")
            .apply()
        try {
            stopForeground(STOP_FOREGROUND_REMOVE)
        } catch (t: Throwable) {
            Log.e("CountdownService", "stopForeground error", t)
        }
        stopSelf()
    }

    private fun buildNotification(appName: String, purposeText: String, endTimeMs: Long): Notification {
        val stopIntent = Intent(this, CountdownService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPending = PendingIntent.getService(
            this, 0, stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val emoji = if (purposeText == "搜资料") "📚" else "😌"

        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_timer)
            .setContentTitle("$emoji $appName · $purposeText")
            .setContentText("正在倒计时，点击可提前结束")
            .setWhen(endTimeMs)
            .setUsesChronometer(true)
            .setOngoing(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .addAction(R.drawable.ic_stop, "提前结束", stopPending)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            builder.setChronometerCountDown(true)
        }

        return builder.build()
    }

    private fun createNotificationChannel() {
        val channel = NotificationChannel(
            CHANNEL_ID,
            "专注倒计时",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "显示当前 App 使用倒计时"
            setShowBadge(false)
        }
        notificationManager.createNotificationChannel(channel)
    }

    override fun onBind(intent: Intent): IBinder? {
        super.onBind(intent)
        return null
    }

    override fun onDestroy() {
        super.onDestroy()
        finishRunnable?.let { handler.removeCallbacks(it) }
        finishRunnable = null
        // 倒计时结束后，确保常驻保活服务继续运行，防止被系统清理杀死无障碍服务
        try {
            val keeperIntent = Intent(this, KeeperService::class.java)
            androidx.core.content.ContextCompat.startForegroundService(this, keeperIntent)
        } catch (e: Exception) { }
    }
}

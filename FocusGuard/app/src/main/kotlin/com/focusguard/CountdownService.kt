package com.focusguard

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.content.SharedPreferences
import android.os.CountDownTimer
import android.os.IBinder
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

    private var countDownTimer: CountDownTimer? = null
    private var targetPackage = ""
    private var durationMinutes = 0
    private var purpose = ""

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

        if (targetPackage.isEmpty() || durationMinutes <= 0) {
            stopSelf()
            return START_NOT_STICKY
        }

        val purposeText = if (purpose == "research") "搜资料" else "放松"
        val appName = AppWatcherService.DEFAULT_PACKAGES[targetPackage] ?: targetPackage

        // 启动前台服务，显示通知
        startForeground(NOTIFICATION_ID, buildNotification(
            appName, purposeText, durationMinutes * 60L
        ))

        // 开始倒计时
        startCountdown(durationMinutes * 60 * 1000L, appName, purposeText)

        return START_REDELIVER_INTENT
    }

    private fun startCountdown(totalMs: Long, appName: String, purposeText: String) {
        countDownTimer?.cancel()
        countDownTimer = object : CountDownTimer(totalMs, 1000L) {
            override fun onTick(millisUntilFinished: Long) {
                val secondsLeft = millisUntilFinished / 1000
                notificationManager.notify(
                    NOTIFICATION_ID,
                    buildNotification(appName, purposeText, secondsLeft)
                )
            }

            override fun onFinish() {
                onSessionFinished(appName, purposeText)
            }
        }.start()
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
        // 如果用户已经切到微信/其他 App，不要打扰他
        if (isTargetAppInForeground()) {
            val homeIntent = Intent(Intent.ACTION_MAIN).apply {
                addCategory(Intent.CATEGORY_HOME)
                flags = Intent.FLAG_ACTIVITY_NEW_TASK
            }
            startActivity(homeIntent)
        }

        // 显示完成通知
        val doneNotification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_timer)
            .setContentTitle("⏰ 时间到！")
            .setContentText("$appName 使用时间 ${durationMinutes} 分钟已结束，已将其拦截")
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .build()
        notificationManager.notify(NOTIFICATION_ID + 1, doneNotification)

        stopSelf()
    }

    private fun isTargetAppInForeground(): Boolean {
        return try {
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
        countDownTimer?.cancel()
        prefs.edit()
            .remove("active_session_app")
            .remove("active_session_end")
            .remove("active_session_purpose")
            .apply()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun buildNotification(appName: String, purposeText: String, secondsLeft: Long): Notification {
        val hours = secondsLeft / 3600
        val minutes = (secondsLeft % 3600) / 60
        val seconds = secondsLeft % 60

        val timeStr = if (hours > 0) {
            String.format("%d:%02d:%02d", hours, minutes, seconds)
        } else {
            String.format("%d:%02d", minutes, seconds)
        }

        val stopIntent = Intent(this, CountdownService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPending = PendingIntent.getService(
            this, 0, stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val emoji = if (purposeText == "搜资料") "📚" else "😌"

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_timer)
            .setContentTitle("$emoji $appName · $purposeText")
            .setContentText("剩余时间 $timeStr")
            .setOngoing(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .addAction(R.drawable.ic_stop, "提前结束", stopPending)
            .build()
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
        countDownTimer?.cancel()
    }
}

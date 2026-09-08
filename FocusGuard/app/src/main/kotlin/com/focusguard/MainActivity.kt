package com.focusguard

import android.app.AppOpsManager
import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import com.google.android.material.snackbar.Snackbar

class MainActivity : AppCompatActivity() {

    private val prefs: SharedPreferences by lazy {
        getSharedPreferences("focusguard_prefs", MODE_PRIVATE)
    }

    private lateinit var cardAccessibility: MaterialCardView
    private lateinit var cardOverlay: MaterialCardView
    private lateinit var cardBattery: MaterialCardView
    private lateinit var tvAccessibilityStatus: TextView
    private lateinit var tvOverlayStatus: TextView
    private lateinit var tvBatteryStatus: TextView
    private lateinit var btnOpenAccessibility: MaterialButton
    private lateinit var btnOpenOverlay: MaterialButton
    private lateinit var btnOpenBattery: MaterialButton
    private lateinit var tvStatusSummary: TextView
    private lateinit var tvTodayStats: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        initViews()
        setupClickListeners()
    }

    override fun onResume() {
        super.onResume()
        refreshStatus()
        updateStats()
    }

    private fun initViews() {
        cardAccessibility = findViewById(R.id.card_accessibility)
        cardOverlay = findViewById(R.id.card_overlay)
        cardBattery = findViewById(R.id.card_battery)
        tvAccessibilityStatus = findViewById(R.id.tv_accessibility_status)
        tvOverlayStatus = findViewById(R.id.tv_overlay_status)
        tvBatteryStatus = findViewById(R.id.tv_battery_status)
        btnOpenAccessibility = findViewById(R.id.btn_open_accessibility)
        btnOpenOverlay = findViewById(R.id.btn_open_overlay)
        btnOpenBattery = findViewById(R.id.btn_open_battery)
        tvStatusSummary = findViewById(R.id.tv_status_summary)
        tvTodayStats = findViewById(R.id.tv_today_stats)
    }

    private fun refreshStatus() {
        val accEnabled = isAccessibilityEnabled()
        val overlayEnabled = Settings.canDrawOverlays(this)

        // 无障碍状态
        if (accEnabled) {
            tvAccessibilityStatus.text = "✅ 已开启"
            tvAccessibilityStatus.setTextColor(getColor(R.color.success_green))
            btnOpenAccessibility.text = "重新设置"
            try {
                val keeperIntent = Intent(this, KeeperService::class.java)
                androidx.core.content.ContextCompat.startForegroundService(this, keeperIntent)
            } catch (e: Exception) { }
        } else {
            tvAccessibilityStatus.text = "❌ 未开启"
            tvAccessibilityStatus.setTextColor(getColor(R.color.error_red))
            btnOpenAccessibility.text = "去开启"
        }

        // 悬浮窗状态（主要用于旧版兼容）
        if (overlayEnabled) {
            tvOverlayStatus.text = "✅ 已授权"
            tvOverlayStatus.setTextColor(getColor(R.color.success_green))
            btnOpenOverlay.text = "查看设置"
        } else {
            tvOverlayStatus.text = "⚠️ 可选授权"
            tvOverlayStatus.setTextColor(getColor(R.color.warning_orange))
            btnOpenOverlay.text = "去授权"
        }

        // 总体状态
        tvStatusSummary.text = if (accEnabled) {
            "🟢 纯爱万岁运行中"
        } else {
            "🔴 需要开启无障碍权限"
        }

        tvBatteryStatus.text = "点击添加白名单（OPPO 必须操作）"
    }

    private fun setupClickListeners() {
        btnOpenAccessibility.setOnClickListener {
            val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
            startActivity(intent)
            Snackbar.make(
                findViewById(android.R.id.content),
                "找到「纯爱万岁」并开启",
                Snackbar.LENGTH_LONG
            ).show()
        }

        btnOpenOverlay.setOnClickListener {
            val intent = Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.parse("package:$packageName")
            )
            startActivity(intent)
        }

        btnOpenBattery.setOnClickListener {
            openOppoBatterySettings()
        }
    }

    private fun openOppoBatterySettings() {
        // 尝试打开 OPPO/ColorOS 的电池优化设置
        val oppoPackages = listOf(
            "com.coloros.safecenter",
            "com.oplus.safecenter",
            "com.coloros.oppoguardelf"
        )

        for (pkg in oppoPackages) {
            try {
                val intent = packageManager.getLaunchIntentForPackage(pkg)
                if (intent != null) {
                    startActivity(intent)
                    Snackbar.make(
                        findViewById(android.R.id.content),
                        "找到「纯爱万岁」→ 设为允许后台运行",
                        Snackbar.LENGTH_LONG
                    ).show()
                    return
                }
            } catch (e: Exception) { /* continue */ }
        }

        // 备用：打开系统电池优化设置
        try {
            val intent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
            startActivity(intent)
        } catch (e: ActivityNotFoundException) {
            Snackbar.make(
                findViewById(android.R.id.content),
                "请手动在设置 → 电池 → 省电管理 中将纯爱万岁设为允许",
                Snackbar.LENGTH_LONG
            ).show()
        }
    }

    private fun isAccessibilityEnabled(): Boolean {
        val service = "$packageName/${AppWatcherService::class.java.canonicalName}"
        return try {
            val enabled = Settings.Secure.getString(
                contentResolver,
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
            ) ?: return false
            enabled.contains(service)
        } catch (e: Exception) {
            false
        }
    }

    private fun updateStats() {
        val dateKey = java.text.SimpleDateFormat("yyyyMMdd").format(java.util.Date())
        val apps = AppWatcherService.DEFAULT_PACKAGES
        val sb = StringBuilder()

        var hasAny = false
        for ((pkg, name) in apps) {
            val minutes = prefs.getInt("stat_${dateKey}_${pkg}", 0)
            if (minutes > 0) {
                hasAny = true
                sb.append("$name：${minutes} 分钟\n")
            }
        }

        tvTodayStats.text = if (hasAny) sb.toString().trimEnd() else "今日暂无使用记录"
    }
}

package com.focusguard

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) {
            // 开机后清除过期会话并启动常驻前台保活服务
            val prefs = context.getSharedPreferences("focusguard_prefs", Context.MODE_PRIVATE)
            prefs.edit()
                .remove("active_session_app")
                .remove("active_session_end")
                .remove("active_session_purpose")
                .apply()

            try {
                val keeperIntent = Intent(context, KeeperService::class.java)
                androidx.core.content.ContextCompat.startForegroundService(context, keeperIntent)
            } catch (e: Exception) { }
        }
    }
}

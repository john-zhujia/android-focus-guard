package com.focusguard

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) {
            // 开机后清除过期会话（无障碍服务会自动重启）
            val prefs = context.getSharedPreferences("focusguard_prefs", Context.MODE_PRIVATE)
            prefs.edit()
                .remove("active_session_app")
                .remove("active_session_end")
                .remove("active_session_purpose")
                .apply()
        }
    }
}

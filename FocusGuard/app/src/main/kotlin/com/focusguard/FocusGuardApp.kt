package com.focusguard

import android.app.Application
import android.util.Log

class FocusGuardApp : Application() {

    override fun onCreate() {
        super.onCreate()
        setupCrashHandler()
    }

    private fun setupCrashHandler() {
        val defaultHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            Log.e("FocusGuardApp", "Uncaught exception in thread ${thread.name}", throwable)

            // 如果是 OOM 或者是某些非致命异常，尽量记录并避免进程被直接杀死导致无障碍服务崩溃标记
            if (throwable is OutOfMemoryError) {
                System.gc()
                Log.e("FocusGuardApp", "Caught OutOfMemoryError, attempted GC")
            }

            // 保持正常错误传递或安全兜底
            defaultHandler?.uncaughtException(thread, throwable)
        }
    }
}

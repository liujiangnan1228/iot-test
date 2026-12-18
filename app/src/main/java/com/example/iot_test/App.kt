package com.example.iot_test

import android.app.Application
import androidx.appcompat.app.AppCompatDelegate

/**
 * 应用入口：
 * 1. 启动时按用户保存的偏好应用深色/浅色主题，避免打开页面后再闪烁切换；
 * 2. 创建每日提醒的通知渠道；
 * 3. 如果用户之前开了每日提醒，重新确认一次调度（防止被系统清理掉）。
 */
class App : Application() {
    override fun onCreate() {
        super.onCreate()

        val store = WordStore(this)
        val dark = store.darkMode()
        AppCompatDelegate.setDefaultNightMode(
            if (dark) AppCompatDelegate.MODE_NIGHT_YES else AppCompatDelegate.MODE_NIGHT_NO
        )

        NotificationHelper.ensureChannel(this)

        if (ReminderPrefs.isEnabled(this)) {
            ReminderScheduler.scheduleDaily(this)
        }
    }
}
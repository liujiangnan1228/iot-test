package com.example.iot_test

import android.app.Application
import androidx.appcompat.app.AppCompatDelegate

/**
 * 应用入口：启动时就按用户保存的偏好应用深色/浅色主题，
 * 避免打开页面后再闪烁切换。
 */
class App : Application() {
    override fun onCreate() {
        super.onCreate()
        val dark = WordStore(this).darkMode()
        AppCompatDelegate.setDefaultNightMode(
            if (dark) AppCompatDelegate.MODE_NIGHT_YES else AppCompatDelegate.MODE_NIGHT_NO
        )
    }
}
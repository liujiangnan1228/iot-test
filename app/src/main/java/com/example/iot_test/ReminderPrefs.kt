package com.example.iot_test

import android.content.Context
import android.content.SharedPreferences

/**
 * 每日提醒的本地设置。与 WordStore 共用同一个 SharedPreferences 文件（word_app）。
 */
object ReminderPrefs {

    private const val PREFS = "word_app"
    private const val KEY_ENABLED = "reminder_enabled"
    private const val KEY_HOUR = "reminder_hour"
    private const val KEY_MINUTE = "reminder_minute"

    private fun prefs(context: Context): SharedPreferences =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun isEnabled(context: Context): Boolean = prefs(context).getBoolean(KEY_ENABLED, false)

    fun hour(context: Context): Int = prefs(context).getInt(KEY_HOUR, 21)

    fun minute(context: Context): Int = prefs(context).getInt(KEY_MINUTE, 0)

    fun timeText(context: Context): String =
        String.format("%02d:%02d", hour(context), minute(context))

    fun save(context: Context, enabled: Boolean, hour: Int, minute: Int) {
        prefs(context).edit()
            .putBoolean(KEY_ENABLED, enabled)
            .putInt(KEY_HOUR, hour)
            .putInt(KEY_MINUTE, minute)
            .apply()
    }
}
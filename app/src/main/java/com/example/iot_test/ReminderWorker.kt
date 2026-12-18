package com.example.iot_test

import android.content.Context
import androidx.work.Worker
import androidx.work.WorkerParameters

/**
 * 每日提醒的后台任务（WorkManager）。
 * 没开提醒时直接结束；没有通知权限时也返回 success，
 * 避免 WorkManager 反复重试拖累电量。
 */
class ReminderWorker(
    context: Context,
    params: WorkerParameters
) : Worker(context, params) {

    override fun doWork(): Result {
        val ctx = applicationContext
        if (!ReminderPrefs.isEnabled(ctx)) return Result.success()
        NotificationHelper.showDailyReminder(ctx)
        return Result.success()
    }

    companion object {
        const val WORK_NAME = "daily_word_reminder"
        const val WORK_NAME_TEST = "daily_word_reminder_test"
        const val TAG = "word_reminder"
    }
}
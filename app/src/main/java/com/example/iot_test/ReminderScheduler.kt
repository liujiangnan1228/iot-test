package com.example.iot_test

import android.content.Context
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import java.util.Calendar
import java.util.concurrent.TimeUnit

/**
 * 每日提醒的调度器（WorkManager）。
 *
 * 用「周期任务 + 首次延迟到下一个 HH:mm」实现每天固定时间提醒，
 * 不依赖 AlarmManager 的精确闹钟权限，系统限制下也能稳定执行。
 */
object ReminderScheduler {

    /** 按保存的时间开启每日提醒 */
    fun scheduleDaily(context: Context) {
        val hour = ReminderPrefs.hour(context)
        val minute = ReminderPrefs.minute(context)
        val delayMs = millisUntilNext(hour, minute)

        val request = PeriodicWorkRequestBuilder<ReminderWorker>(24, TimeUnit.HOURS)
            .setInitialDelay(delayMs, TimeUnit.MILLISECONDS)
            .addTag(ReminderWorker.TAG)
            .build()

        WorkManager.getInstance(context).enqueueUniquePeriodicWork(
            ReminderWorker.WORK_NAME,
            ExistingPeriodicWorkPolicy.UPDATE,
            request
        )
    }

    /** 关闭每日提醒 */
    fun cancel(context: Context) {
        WorkManager.getInstance(context).cancelUniqueWork(ReminderWorker.WORK_NAME)
    }

    /**
     * 立即排一个 10 秒后的提醒，用于演示 / 录屏时不必等到晚上。
     * 演示完再调用 scheduleDaily() 恢复正式计划。
     */
    fun scheduleTestIn10Seconds(context: Context) {
        val request = OneTimeWorkRequestBuilder<ReminderWorker>()
            .setInitialDelay(10, TimeUnit.SECONDS)
            .addTag(ReminderWorker.TAG)
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(
            ReminderWorker.WORK_NAME_TEST,
            ExistingWorkPolicy.REPLACE,
            request
        )
    }

    /** 距离下一个 HH:mm 还有多少毫秒（已过则算到明天） */
    private fun millisUntilNext(hour: Int, minute: Int): Long {
        val now = Calendar.getInstance()
        val target = Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        if (!target.after(now)) {
            target.add(Calendar.DAY_OF_YEAR, 1)
        }
        return target.timeInMillis - now.timeInMillis
    }
}
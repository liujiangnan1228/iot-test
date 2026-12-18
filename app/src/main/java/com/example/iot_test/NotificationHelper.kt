package com.example.iot_test

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat

/**
 * 通知渠道与通知内容的统一封装。
 * 通知权限（POST_NOTIFICATIONS）在 Android 13+ 是运行时权限，
 * 因此发送前必须先判断，未授权时静默降级，绝不让 App 崩溃。
 */
object NotificationHelper {

    const val CHANNEL_ID = "daily_reminder"
    private const val CHANNEL_NAME = "每日学习提醒"
    private const val NOTIFICATION_ID = 1001

    /** 创建通知渠道，重复调用无副作用 */
    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return

        val channel = NotificationChannel(
            CHANNEL_ID,
            CHANNEL_NAME,
            NotificationManager.IMPORTANCE_DEFAULT
        ).apply {
            description = "每天提醒你回来背单词、复习错题"
        }
        manager.createNotificationChannel(channel)
    }

    /** 是否已获得通知权限（Android 13 以下默认有） */
    fun hasPermission(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
    }

    /**
     * 发送每日提醒。文案根据当前学习数据动态生成。
     * @return 是否真的发出去（无权限或系统限制时返回 false，调用方据此提示用户）
     */
    fun showDailyReminder(context: Context): Boolean {
        ensureChannel(context)
        if (!hasPermission(context)) return false

        val store = WordStore(context)
        val goal = store.dailyGoal()
        val today = store.todayCount()
        val wrong = store.wrongCount()
        val streak = store.streakDays()
        // 艾宾浩斯：今天到期该复习的词
        val due = ReviewStore(context).dueCount()

        val title = when {
            due > 0 -> "今天有 $due 个词该复习了"
            today >= goal -> "今日目标已完成 🎉"
            else -> "今天还没背单词"
        }
        val parts = ArrayList<String>()
        if (due > 0) parts.add("待复习 $due 个")
        parts.add("今日 $today/$goal 个")
        if (wrong > 0) parts.add("错题 $wrong 个")
        if (streak > 0) parts.add("连续 $streak 天")
        val text = parts.joinToString(" · ") + "\n点一下回来继续"

        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pending = PendingIntent.getActivity(
            context,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_edit)
            .setContentTitle(title)
            .setContentText(text.lines().first())
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(pending)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()

        return try {
            NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification)
            true
        } catch (e: SecurityException) {
            // 权限被用户在系统设置里撤回
            false
        }
    }
}
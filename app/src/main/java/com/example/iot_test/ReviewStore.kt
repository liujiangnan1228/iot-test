package com.example.iot_test

import android.content.Context
import org.json.JSONObject
import java.io.File
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * 艾宾浩斯遗忘曲线复习计划。
 *
 * 每个词在计划里有三个阶段信息：
 * - stage：已经通过复习的次数（0~5），决定下次间隔
 * - nextAt：下次复习的时间戳
 * - reviews：累计复习次数（仅用于展示）
 *
 * 间隔表（天）：1 → 2 → 4 → 7 → 15 → 30
 * 复习时「记住」→ stage + 1，下次间隔按新阶段取；「忘记」→ 打回 stage 0，立即到期。
 *
 * 演示友好：debugOffsetDays 只影响「是否到期」的判断时间，不写进数据文件，
 * 所以「快进 1 天」看完效果后重置，数据依然是对的。
 */
class ReviewStore(private val context: Context) {

    data class Entry(
        val stage: Int,
        val nextAt: Long,
        val lastAt: Long,
        val reviews: Int
    )

    private val file = File(context.filesDir, "review_plan.json")
    private val prefs = context.getSharedPreferences("word_app", Context.MODE_PRIVATE)

    // ---------------- 读写计划 ----------------

    fun readPlan(): LinkedHashMap<String, Entry> {
        val map = LinkedHashMap<String, Entry>()
        if (!file.exists()) return map
        return try {
            val obj = JSONObject(file.readText())
            val keys = obj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val o = obj.optJSONObject(k) ?: continue
                map[k] = Entry(
                    stage = o.optInt("stage", 0).coerceIn(0, MAX_STAGE),
                    nextAt = o.optLong("next", 0L),
                    lastAt = o.optLong("last", 0L),
                    reviews = o.optInt("reviews", 0)
                )
            }
            map
        } catch (e: Exception) {
            LinkedHashMap()
        }
    }

    private fun writePlan(map: Map<String, Entry>) {
        val obj = JSONObject()
        for ((k, e) in map) {
            obj.put(k, JSONObject().apply {
                put("stage", e.stage)
                put("next", e.nextAt)
                put("last", e.lastAt)
                put("reviews", e.reviews)
            })
        }
        runCatching { file.writeText(obj.toString()) }
    }

    // ---------------- 计划维护 ----------------

    /** 第一次接触某个词：进入计划，1 天后安排第一次复习 */
    fun addIfAbsent(en: String) {
        val key = en.lowercase(Locale.US)
        if (key.isEmpty()) return
        val map = readPlan()
        if (map.containsKey(key)) return
        val now = System.currentTimeMillis()
        map[key] = Entry(START_STAGE, now + TimeUnit.DAYS.toMillis(intervalDays(START_STAGE).toLong()), now, 0)
        writePlan(map)
    }

    /**
     * 记录一次复习/答题结果。
     * - remembered = true：阶段 +1，按新阶段的间隔排下次时间
     * - remembered = false：打回第 0 阶段，并且「立即到期」，今天就要再练
     * 首次出现的词：记住 → 1 天后复习；忘记 → 立即到期
     */
    fun recordReview(en: String, remembered: Boolean) {
        val key = en.lowercase(Locale.US)
        if (key.isEmpty()) return
        val map = readPlan()
        val now = System.currentTimeMillis()
        val old = map[key]

        val entry = when {
            old == null && remembered ->
                // 第一次就记住了：算作刚学会，1 天后回来复习
                Entry(START_STAGE, now + TimeUnit.DAYS.toMillis(intervalDays(START_STAGE).toLong()), now, 1)

            old == null ->
                // 第一次就答错：立即到期
                Entry(START_STAGE, now, now, 1)

            remembered -> {
                val newStage = (old.stage + 1).coerceAtMost(MAX_STAGE)
                Entry(
                    newStage,
                    now + TimeUnit.DAYS.toMillis(intervalDays(newStage).toLong()),
                    now,
                    old.reviews + 1
                )
            }

            else -> Entry(START_STAGE, now, now, old.reviews + 1)
        }
        map[key] = entry
        writePlan(map)
    }

    /** 从计划里移除（例如用户把词标记为已认识很久、或清空词库时） */
    fun remove(en: String) {
        val key = en.lowercase(Locale.US)
        val map = readPlan()
        if (map.remove(key) != null) writePlan(map)
    }

    fun clear() {
        if (file.exists()) file.delete()
    }

    // ---------------- 到期判断 ----------------

    /**
     * 判断「是否到期」用的当前时间。
     * 真实时间 + 演示偏移（天），偏移不会写进数据文件。
     */
    fun nowForDue(): Long =
        System.currentTimeMillis() + TimeUnit.DAYS.toMillis(debugOffsetDays().toLong())

    fun dueKeys(): List<String> {
        val now = nowForDue()
        return readPlan().filterValues { it.nextAt <= now }.keys.toList()
    }

    fun dueCount(): Int = dueKeys().size

    /** 计划总词数 */
    fun totalPlanned(): Int = readPlan().size

    /** 各阶段（0~5）的词数量，用于展示记忆强度分布 */
    fun stageCounts(): List<Int> {
        val counts = MutableList(MAX_STAGE + 1) { 0 }
        for (e in readPlan().values) counts[e.stage.coerceIn(0, MAX_STAGE)] += 1
        return counts
    }

    /** 还没到期的最小 nextAt（毫秒），没有则返回 0 */
    fun nextDueAt(): Long {
        val now = nowForDue()
        return readPlan().values.map { it.nextAt }.filter { it > now }.minOrNull() ?: 0L
    }

    /** 某个词当前处于第几阶段、下次什么时候复习 */
    fun entryOf(en: String): Entry? = readPlan()[en.lowercase(Locale.US)]

    // ---------------- 演示时间偏移 ----------------

    fun debugOffsetDays(): Int = prefs.getInt(KEY_OFFSET, 0)

    fun setDebugOffsetDays(days: Int) {
        prefs.edit().putInt(KEY_OFFSET, days.coerceIn(0, 365)).apply()
    }

    companion object {
        /** 已通过复习的次数上限 */
        const val MAX_STAGE = 5

        /** 新词的起始阶段 */
        private const val START_STAGE = 0

        /** 艾宾浩斯复习间隔（天），下标 = 阶段 */
        val INTERVALS = intArrayOf(1, 2, 4, 7, 15, 30)

        private const val KEY_OFFSET = "review_debug_offset_days"

        /** 阶段对应的人类可读描述 */
        fun stageLabel(stage: Int): String = when (stage.coerceIn(0, MAX_STAGE)) {
            0 -> "刚接触（1 天后复习）"
            1 -> "初步记住（2 天后复习）"
            2 -> "比较熟悉（4 天后复习）"
            3 -> "较牢（7 天后复习）"
            4 -> "很牢（15 天后复习）"
            else -> "已掌握（30 天后复习）"
        }

        /** 阶段对应的间隔天数 */
        fun intervalDays(stage: Int): Int = INTERVALS[stage.coerceIn(0, MAX_STAGE)]
    }
}
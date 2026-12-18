package com.example.iot_test

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * 数据仓库：
 * 1. 词库：assets 内置词库 + 用户导入词库（filesDir/imported_words.json）
 * 2. 错题本：filesDir/wrong_book.json
 * 3. 学习统计：SharedPreferences（累计答题、答对、每日答题记录）
 */
class WordStore(private val context: Context) {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
    private val importedFile = File(context.filesDir, "imported_words.json")
    private val wrongFile = File(context.filesDir, "wrong_book.json")
    private val knownFile = File(context.filesDir, "known_words.json")
    private val favFile = File(context.filesDir, "favorites.json")

    /** 全量词库缓存，避免每次答题都重新解析 4000+ 词的 JSON */
    private var cachedAll: List<Word>? = null

    // ---------------- 词库 ----------------

    /** 内置词库（assets/words.json） */
    fun assetWords(): List<Word> = try {
        val text = context.assets.open("words.json").bufferedReader().use { it.readText() }
        parseWords(text)
    } catch (e: Exception) {
        emptyList()
    }

    /** 用户导入的词库 */
    fun importedWords(): List<Word> = try {
        if (importedFile.exists()) parseWords(importedFile.readText()) else emptyList()
    } catch (e: Exception) {
        emptyList()
    }

    /** 全部词库（导入的覆盖同名内置词） */
    fun allWords(): List<Word> {
        cachedAll?.let { return it }
        val map = LinkedHashMap<String, Word>()
        for (w in assetWords()) map[w.en.lowercase(Locale.US)] = w
        for (w in importedWords()) map[w.en.lowercase(Locale.US)] = w
        val list = map.values.toList()
        cachedAll = list
        return list
    }

    /** 导入一段文本（支持 JSON 数组，也支持每行 en,phonetic,cn 的纯文本） */
    fun importFromText(text: String): Int {
        val newWords = parseWords(text)
        if (newWords.isEmpty()) return 0
        val existing = importedWords().toMutableList()
        val known = allWords().map { it.en.lowercase(Locale.US) }.toMutableSet()
        var added = 0
        for (w in newWords) {
            val key = w.en.lowercase(Locale.US)
            if (key.isNotEmpty() && !known.contains(key)) {
                existing.add(w)
                known.add(key)
                added++
            }
        }
        if (added > 0) {
            saveImported(existing)
            cachedAll = null
        }
        return added
    }

    /** 清空用户导入的词库 */
    fun clearImported() {
        if (importedFile.exists()) importedFile.delete()
        cachedAll = null
    }

    private fun saveImported(list: List<Word>) {
        val arr = JSONArray()
        for (w in list) arr.put(wordToJson(w))
        importedFile.writeText(arr.toString())
    }

    private fun wordToJson(w: Word): JSONObject = JSONObject().apply {
        put("en", w.en)
        put("phonetic", w.phonetic)
        put("cn", w.cn)
    }

    private fun parseWords(text: String): List<Word> {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return emptyList()
        return if (trimmed.startsWith("[")) parseJsonWords(trimmed) else parseLineWords(trimmed)
    }

    private fun parseJsonWords(text: String): List<Word> = try {
        val arr = JSONArray(text)
        val list = ArrayList<Word>()
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val en = obj.optString("en", "").trim()
            if (en.isEmpty()) continue
            val cn = obj.optString("cn", obj.optString("meaning", "")).trim()
            list.add(Word(en, obj.optString("phonetic", "").trim(), cn))
        }
        list
    } catch (e: Exception) {
        emptyList()
    }

    private fun parseLineWords(text: String): List<Word> {
        val list = ArrayList<Word>()
        for (raw in text.split("\n")) {
            val line = raw.trim()
            if (line.isEmpty() || line.startsWith("#")) continue
            val parts = line.split(",", "|", "\t", "，").map { it.trim() }
            val en = parts.getOrNull(0) ?: continue
            if (en.isEmpty()) continue
            val phonetic = if (parts.size >= 3) parts[1] else ""
            val cn = if (parts.size >= 3) parts[2] else parts.getOrNull(1) ?: ""
            list.add(Word(en, phonetic, cn))
        }
        return list
    }

    // ---------------- 错题本 ----------------

    /** 错题本里的英文列表（小写） */
    private fun wrongKeys(): List<String> = try {
        if (!wrongFile.exists()) {
            emptyList()
        } else {
            val arr = JSONArray(wrongFile.readText())
            (0 until arr.length()).map { arr.getString(it) }
        }
    } catch (e: Exception) {
        emptyList()
    }

    fun wrongWords(): List<Word> {
        val dict = allWords().associateBy { it.en.lowercase(Locale.US) }
        return wrongKeys().mapNotNull { dict[it] }
    }

    fun wrongCount(): Int = wrongKeys().size

    fun addWrong(w: Word) {
        val key = w.en.lowercase(Locale.US)
        val keys = wrongKeys().toMutableList()
        if (!keys.contains(key)) keys.add(key)
        saveWrong(keys)
    }

    fun removeWrong(en: String) {
        val key = en.lowercase(Locale.US)
        saveWrong(wrongKeys().filter { it != key })
    }

    fun clearWrong() {
        saveWrong(emptyList())
    }

    private fun saveWrong(keys: List<String>) {
        val arr = JSONArray()
        for (k in keys) arr.put(k)
        wrongFile.writeText(arr.toString())
    }

    // ---------------- 已认识（卡片背词） ----------------

    /** 卡片背词里点了“认识”的英文列表（小写） */
    private fun knownKeysList(): List<String> = try {
        if (!knownFile.exists()) {
            emptyList()
        } else {
            val arr = JSONArray(knownFile.readText())
            (0 until arr.length()).map { arr.getString(it) }
        }
    } catch (e: Exception) {
        emptyList()
    }

    fun knownCount(): Int = knownKeysList().size

    fun isKnown(en: String): Boolean = knownKeysList().contains(en.lowercase(Locale.US))

    /** 标记为已认识 */
    fun markKnown(w: Word) {
        val key = w.en.lowercase(Locale.US)
        val keys = knownKeysList().toMutableList()
        if (!keys.contains(key)) {
            keys.add(key)
            saveKnown(keys)
        }
    }

    /** 取消“已认识”标记（重做错题时可能用到） */
    fun unmarkKnown(en: String) {
        saveKnown(knownKeysList().filter { it != en.lowercase(Locale.US) })
    }

    fun clearKnown() {
        saveKnown(emptyList())
    }

    private fun saveKnown(keys: List<String>) {
        val arr = JSONArray()
        for (k in keys) arr.put(k)
        knownFile.writeText(arr.toString())
    }

    // ---------------- 收藏（生词本） ----------------

    /** 收藏的英文列表（小写） */
    private fun favKeysList(): List<String> = try {
        if (!favFile.exists()) {
            emptyList()
        } else {
            val arr = JSONArray(favFile.readText())
            (0 until arr.length()).map { arr.getString(it) }
        }
    } catch (e: Exception) {
        emptyList()
    }

    fun favCount(): Int = favKeysList().size

    fun isFav(en: String): Boolean = favKeysList().contains(en.lowercase(Locale.US))

    /** 按收藏顺序返回收藏的单词 */
    fun favWords(): List<Word> {
        val dict = allWords().associateBy { it.en.lowercase(Locale.US) }
        return favKeysList().mapNotNull { dict[it] }
    }

    /** 切换收藏，返回切换后的状态（true = 已收藏） */
    fun toggleFav(w: Word): Boolean {
        val key = w.en.lowercase(Locale.US)
        val keys = favKeysList().toMutableList()
        val nowFav = if (keys.contains(key)) {
            keys.remove(key)
            false
        } else {
            keys.add(key)
            true
        }
        saveFav(keys)
        return nowFav
    }

    fun clearFav() {
        saveFav(emptyList())
    }

    private fun saveFav(keys: List<String>) {
        val arr = JSONArray()
        for (k in keys) arr.put(k)
        favFile.writeText(arr.toString())
    }

    /** 还没背过（不在已认识里）的词，用于卡片背词队列 */
    fun studyWords(): List<Word> {
        val known = knownKeysList().toSet()
        return allWords().filter { it.en.lowercase(Locale.US) !in known }
    }

    /** 测试抽题：优先考没背熟的词，全部认识时退回全词库 */
    fun quizWordsPool(): List<Word> {
        val unlearned = studyWords()
        return if (unlearned.size >= 2) unlearned else allWords()
    }

    // ---------------- 学习统计 ----------------

    /** 记录一次“学过”（卡片背词）：计入今日次数与 7 天图表，但不影响答对率 */
    fun recordStudy() {
        bumpDailyCount()
    }

    /** 记录一次答题 */
    fun recordAnswer(correct: Boolean) {
        val answered = prefs.getInt(KEY_ANSWERED, 0) + 1
        val correctTotal = prefs.getInt(KEY_CORRECT, 0) + if (correct) 1 else 0
        prefs.edit()
            .putInt(KEY_ANSWERED, answered)
            .putInt(KEY_CORRECT, correctTotal)
            .apply()
        bumpDailyCount()
    }

    /** 今日次数 +1，并写入每日记录（答题和背词共用） */
    private fun bumpDailyCount() {
        val today = todayKey()
        if (prefs.getString(KEY_LAST_DAY, "") != today) {
            prefs.edit().putString(KEY_LAST_DAY, today).putInt(KEY_TODAY_COUNT, 0).apply()
        }
        val todayCount = prefs.getInt(KEY_TODAY_COUNT, 0) + 1
        val days = dayCounts()
        days[today] = (days[today] ?: 0) + 1
        prefs.edit()
            .putInt(KEY_TODAY_COUNT, todayCount)
            .putString(KEY_DAYS, encodeDays(days))
            .apply()
    }

    // ---------------- 主题（深色模式） ----------------

    /** 是否使用深色模式 */
    fun darkMode(): Boolean = prefs.getBoolean(KEY_DARK, false)

    fun setDarkMode(on: Boolean) {
        prefs.edit().putBoolean(KEY_DARK, on).apply()
    }

    // ---------------- 每日目标 / 连续打卡 ----------------

    fun dailyGoal(): Int = prefs.getInt(KEY_GOAL, DEFAULT_GOAL).coerceAtLeast(1)

    fun setDailyGoal(target: Int) {
        prefs.edit().putInt(KEY_GOAL, target.coerceIn(1, 500)).apply()
    }

    /** 今日目标完成度 0~1 */
    fun goalProgress(): Float = (todayCount().toFloat() / dailyGoal()).coerceIn(0f, 1f)

    /**
     * 连续打卡天数：从今天（今天还没练则从昨天）往前，数连续有练习记录的天数
     */
    fun streakDays(): Int {
        val counts = dayCounts()
        val cal = Calendar.getInstance()
        if ((counts[dayKey(cal.time)] ?: 0) == 0) {
            cal.add(Calendar.DAY_OF_YEAR, -1)
        }
        var streak = 0
        while (true) {
            val key = dayKey(cal.time)
            if ((counts[key] ?: 0) > 0) {
                streak++
                cal.add(Calendar.DAY_OF_YEAR, -1)
            } else {
                break
            }
            if (streak > 4000) break
        }
        return streak
    }

    fun totalAnswered(): Int = prefs.getInt(KEY_ANSWERED, 0)

    fun totalCorrect(): Int = prefs.getInt(KEY_CORRECT, 0)

    fun correctRate(): Int {
        val a = totalAnswered()
        return if (a == 0) 0 else Math.round(totalCorrect() * 100f / a)
    }

    fun todayCount(): Int {
        if (prefs.getString(KEY_LAST_DAY, "") != todayKey()) return 0
        return prefs.getInt(KEY_TODAY_COUNT, 0)
    }

    fun dayCounts(): MutableMap<String, Int> {
        val raw = prefs.getString(KEY_DAYS, "") ?: ""
        val map = HashMap<String, Int>()
        if (raw.isNotEmpty()) {
            try {
                val obj = JSONObject(raw)
                val it = obj.keys()
                while (it.hasNext()) {
                    val k = it.next()
                    map[k] = obj.optInt(k, 0)
                }
            } catch (e: Exception) {
                // ignore
            }
        }
        return map
    }

    /** 最近 n 天的日期与答题数（最后一项是今天） */
    fun recentDays(n: Int): Pair<List<String>, List<Int>> {
        val counts = dayCounts()
        val fmt = SimpleDateFormat("M/d", Locale.CHINA)
        val labels = ArrayList<String>()
        val values = ArrayList<Int>()
        val cal = Calendar.getInstance()
        cal.add(Calendar.DAY_OF_YEAR, -(n - 1))
        for (i in 0 until n) {
            val date = cal.time
            labels.add(fmt.format(date))
            values.add(counts[dayKey(date)] ?: 0)
            cal.add(Calendar.DAY_OF_YEAR, 1)
        }
        return labels to values
    }

    private fun encodeDays(map: Map<String, Int>): String {
        val obj = JSONObject()
        for ((k, v) in map) obj.put(k, v)
        return obj.toString()
    }

    private fun todayKey(): String = dayKey(Date())

    private fun dayKey(date: Date): String = SimpleDateFormat("yyyy-MM-dd", Locale.CHINA).format(date)

    companion object {
        private const val PREFS_NAME = "word_app"
        private const val KEY_ANSWERED = "answered"
        private const val KEY_CORRECT = "correct"
        private const val KEY_TODAY_COUNT = "today_count"
        private const val KEY_LAST_DAY = "last_day"
        private const val KEY_DAYS = "days"
        private const val KEY_GOAL = "daily_goal"
        private const val KEY_DARK = "dark_mode"
        private const val DEFAULT_GOAL = 20
    }
}

package com.example.iot_test.companion

import android.content.Context
import android.net.Uri

/**
 * 伴生模块的数据来源：通过 ContentResolver 读取主 App「单词本」的 WordDataProvider。
 *
 * 伴生模块不依赖主 App 的代码，只依赖这份 URI 契约，
 * 所以两个 App 各自独立安装、独立运行也能读到同一份数据。
 */
object WordDataContract {
    const val AUTHORITY = "com.example.iot_test.provider"
    const val PERMISSION_READ = "com.example.iot_test.permission.READ_DATA"

    fun uri(path: String): Uri = Uri.parse("content://$AUTHORITY/$path")

    const val COL_EN = "en"
    const val COL_PHONETIC = "phonetic"
    const val COL_CN = "cn"
    const val COL_KEY = "key"
    const val COL_VALUE = "value"
}

data class CompanionWord(
    val en: String,
    val phonetic: String,
    val cn: String
)

data class CompanionStats(
    val totalWords: Int = 0,
    val wrongCount: Int = 0,
    val knownCount: Int = 0,
    val favCount: Int = 0,
    val answered: Int = 0,
    val correct: Int = 0,
    val correctRate: Int = 0,
    val todayCount: Int = 0,
    val dailyGoal: Int = 0,
    val streakDays: Int = 0,
    val recentDates: List<String> = emptyList(),
    val recentCounts: List<Int> = emptyList()
) {
    val goalProgress: Float
        get() = if (dailyGoal <= 0) 0f else (todayCount.toFloat() / dailyGoal).coerceIn(0f, 1f)
}

/**
 * 读取失败（主 App 未安装 / Provider 未启动 / 权限被拒）统一包装成 Result.failure，
 * 由界面展示降级提示，而不是崩溃。
 */
class CompanionDataClient(private val context: Context) {

    fun loadStats(): Result<CompanionStats> = runCatching {
        val map = HashMap<String, String>()
        context.contentResolver.query(WordDataContract.uri("stats"), null, null, null, null)
            ?.use { c ->
                val keyIdx = c.getColumnIndexOrThrow(WordDataContract.COL_KEY)
                val valueIdx = c.getColumnIndexOrThrow(WordDataContract.COL_VALUE)
                while (c.moveToNext()) {
                    map[c.getString(keyIdx)] = c.getString(valueIdx) ?: ""
                }
            } ?: throw IllegalStateException("读不到主 App 的统计数据")

        val recentPairs = (map["recent_days"] ?: "")
            .split(";")
            .filter { it.contains("=") }
            .map { it.split("=") }

        CompanionStats(
            totalWords = map["total_words"]?.toIntOrNull() ?: 0,
            wrongCount = map["wrong_count"]?.toIntOrNull() ?: 0,
            knownCount = map["known_count"]?.toIntOrNull() ?: 0,
            favCount = map["fav_count"]?.toIntOrNull() ?: 0,
            answered = map["answered"]?.toIntOrNull() ?: 0,
            correct = map["correct"]?.toIntOrNull() ?: 0,
            correctRate = map["correct_rate"]?.toIntOrNull() ?: 0,
            todayCount = map["today_count"]?.toIntOrNull() ?: 0,
            dailyGoal = map["daily_goal"]?.toIntOrNull() ?: 0,
            streakDays = map["streak_days"]?.toIntOrNull() ?: 0,
            recentDates = recentPairs.map { it.getOrElse(0) { "" } },
            recentCounts = recentPairs.map { it.getOrElse(1) { "0" }.toIntOrNull() ?: 0 }
        )
    }

    fun loadWords(path: String): Result<List<CompanionWord>> = runCatching {
        val list = ArrayList<CompanionWord>()
        context.contentResolver.query(WordDataContract.uri(path), null, null, null, null)
            ?.use { c ->
                val enIdx = c.getColumnIndexOrThrow(WordDataContract.COL_EN)
                val phIdx = c.getColumnIndexOrThrow(WordDataContract.COL_PHONETIC)
                val cnIdx = c.getColumnIndexOrThrow(WordDataContract.COL_CN)
                while (c.moveToNext()) {
                    list.add(
                        CompanionWord(
                            c.getString(enIdx) ?: "",
                            c.getString(phIdx) ?: "",
                            c.getString(cnIdx) ?: ""
                        )
                    )
                }
            } ?: throw IllegalStateException("读不到主 App 的单词数据")
        list
    }
}
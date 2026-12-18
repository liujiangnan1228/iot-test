package com.example.iot_test

import android.content.ContentProvider
import android.content.ContentValues
import android.content.UriMatcher
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import java.util.Locale

/**
 * 主 App 对外暴露的只读数据接口，供伴生模块（独立 APK）跨进程读取学习数据。
 *
 * 支持：
 *   content://com.example.iot_test.provider/words   全部单词（内置 + 导入）
 *   content://com.example.iot_test.provider/wrong   错题本
 *   content://com.example.iot_test.provider/fav     收藏的单词
 *   content://com.example.iot_test.provider/known   已认识的单词
 *   content://com.example.iot_test.provider/stats   统计信息（key/value）
 *
 * 读取需要 com.example.iot_test.permission.READ_DATA 权限（normal 级，安装即授予）。
 */
class WordDataProvider : ContentProvider() {

    private lateinit var store: WordStore

    override fun onCreate(): Boolean {
        val ctx = context ?: return false
        store = WordStore(ctx)
        return true
    }

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?
    ): Cursor? {
        return when (MATCHER.match(uri)) {
            CODE_WORDS -> wordCursor(store.allWords())
            CODE_WRONG -> wordCursor(store.wrongWords())
            CODE_FAV -> wordCursor(store.favWords())
            CODE_KNOWN -> wordCursor(store.allWords().filter { store.isKnown(it.en) })
            CODE_STATS -> statsCursor()
            else -> throw IllegalArgumentException("未知的 URI: $uri")
        }
    }

    private fun wordCursor(words: List<Word>): Cursor {
        val cursor = MatrixCursor(arrayOf(COL_EN, COL_PHONETIC, COL_CN))
        for (w in words) {
            cursor.addRow(arrayOf<Any>(w.en, w.phonetic, w.cn))
        }
        return cursor
    }

    private fun statsCursor(): Cursor {
        val cursor = MatrixCursor(arrayOf(COL_KEY, COL_VALUE))
        fun put(key: String, value: Any) {
            cursor.addRow(arrayOf<Any>(key, value))
        }
        put("total_words", store.allWords().size)
        put("wrong_count", store.wrongCount())
        put("known_count", store.knownCount())
        put("fav_count", store.favCount())
        put("answered", store.totalAnswered())
        put("correct", store.totalCorrect())
        put("correct_rate", store.correctRate())
        put("today_count", store.todayCount())
        put("daily_goal", store.dailyGoal())
        put("streak_days", store.streakDays())
        // 近 7 天练习次数，格式 2026-12-12=3;2026-12-13=0
        val (dates, counts) = store.recentDays(7)
        put("recent_days", dates.zip(counts).joinToString(";") { "${it.first}=${it.second}" })
        put("updated_at", System.currentTimeMillis().toString())
        return cursor
    }

    override fun getType(uri: Uri): String = "vnd.android.cursor.dir/vnd.$AUTHORITY.item"

    // 伴生模块只读，以下写操作一律不支持
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null

    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0

    override fun update(
        uri: Uri,
        values: ContentValues?,
        selection: String?,
        selectionArgs: Array<out String>?
    ): Int = 0

    companion object {
        const val AUTHORITY = "com.example.iot_test.provider"
        const val PERMISSION_READ = "com.example.iot_test.permission.READ_DATA"

        private const val CODE_WORDS = 1
        private const val CODE_WRONG = 2
        private const val CODE_FAV = 3
        private const val CODE_KNOWN = 4
        private const val CODE_STATS = 5

        private const val COL_EN = "en"
        private const val COL_PHONETIC = "phonetic"
        private const val COL_CN = "cn"
        private const val COL_KEY = "key"
        private const val COL_VALUE = "value"

        private val MATCHER = UriMatcher(UriMatcher.NO_MATCH).apply {
            addURI(AUTHORITY, "words", CODE_WORDS)
            addURI(AUTHORITY, "wrong", CODE_WRONG)
            addURI(AUTHORITY, "fav", CODE_FAV)
            addURI(AUTHORITY, "known", CODE_KNOWN)
            addURI(AUTHORITY, "stats", CODE_STATS)
        }

        fun uri(path: String): Uri =
            Uri.parse("content://$AUTHORITY/${path.lowercase(Locale.US)}")
    }
}
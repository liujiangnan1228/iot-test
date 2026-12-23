package com.example.iot_test.companion

import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * 每日精讲：唯一的联网能力。
 *
 * 数据来自主 App 的错题本（通过 ContentProvider 读到词条），
 * 再向公开词典接口 dictionaryapi.dev 取该词的英文释义与例句，
 * 让"错题"在看板上不仅能看数量，还能当场看到用法。
 *
 * 设计要点：
 * 1. 只用 HttpURLConnection，不引入 Retrofit/OkHttp；
 * 2. 每个词的结果缓存进 filesDir/dict_cache.json，断网时回退缓存；
 * 3. 网络调用全部在 IO 线程，由 ViewModel 调度。
 */
class DictClient(private val cacheFile: File) {

    data class Entry(
        val word: String,
        val phonetic: String,
        val partOfSpeech: String,
        val definition: String,
        val example: String,
        val cached: Boolean,
        val savedAt: Long
    )

    private fun urlOf(word: String): String =
        "https://api.dictionaryapi.dev/api/v2/entries/en/" + URLEncoder.encode(word, "UTF-8")

    /** 在线查询；失败抛异常，由上层决定是否回退缓存 */
    fun fetchRemote(word: String): Entry {
        val conn = (URL(urlOf(word)).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 6000
            readTimeout = 6000
            setRequestProperty("Accept", "application/json")
            setRequestProperty("User-Agent", "WordNote-Companion/1.3")
        }
        try {
            val code = conn.responseCode
            if (code == 404) throw NoSuchWordException(word)
            if (code !in 200..299) throw IllegalStateException("HTTP $code")
            val body = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            val entry = parse(word, body)
            saveCache(entry)
            return entry
        } finally {
            conn.disconnect()
        }
    }

    private fun parse(word: String, body: String): Entry {
        val arr = JSONArray(body)
        if (arr.length() == 0) throw NoSuchWordException(word)
        val obj = arr.getJSONObject(0)
        val phonetic = obj.optString("phonetic").trim().ifEmpty {
            val phonetics = obj.optJSONArray("phonetics")
            var p = ""
            if (phonetics != null) {
                for (i in 0 until phonetics.length()) {
                    val t = phonetics.optJSONObject(i)?.optString("text")?.trim().orEmpty()
                    if (t.isNotEmpty()) { p = t; break }
                }
            }
            p
        }
        var pos = ""
        var definition = ""
        var example = ""
        val meanings = obj.optJSONArray("meanings")
        if (meanings != null) {
            outer@ for (i in 0 until meanings.length()) {
                val m = meanings.optJSONObject(i) ?: continue
                val p = m.optString("partOfSpeech").trim()
                val defs = m.optJSONArray("definitions") ?: continue
                for (j in 0 until defs.length()) {
                    val d = defs.optJSONObject(j) ?: continue
                    val text = d.optString("definition").trim()
                    if (text.isEmpty()) continue
                    if (definition.isEmpty()) { definition = text; pos = p }
                    val eg = d.optString("example").trim()
                    if (eg.isNotEmpty()) { example = eg; if (pos.isEmpty()) pos = p; break@outer }
                }
                if (definition.isNotEmpty() && example.isNotEmpty()) break
            }
        }
        if (definition.isEmpty()) throw IllegalStateException("返回内容为空")
        val entry = Entry(word, phonetic, pos, definition, example, cached = false, savedAt = System.currentTimeMillis())
        return entry
    }

    /** 读取某词的历史缓存，没有则返回 null */
    fun loadCache(word: String): Entry? = runCatching {
        val root = readAll()
        val o = root.optJSONObject(word.lowercase()) ?: return null
        val def = o.optString("definition")
        if (def.isEmpty()) return null
        Entry(
            word = o.optString("word", word),
            phonetic = o.optString("phonetic"),
            partOfSpeech = o.optString("pos"),
            definition = def,
            example = o.optString("example"),
            cached = true,
            savedAt = o.optLong("savedAt")
        )
    }.getOrNull()

    private fun saveCache(e: Entry) {
        runCatching {
            val root = readAll()
            root.put(e.word.lowercase(), JSONObject()
                .put("word", e.word)
                .put("phonetic", e.phonetic)
                .put("pos", e.partOfSpeech)
                .put("definition", e.definition)
                .put("example", e.example)
                .put("savedAt", e.savedAt))
            cacheFile.writeText(root.toString(), Charsets.UTF_8)
        }
    }

    private fun readAll(): JSONObject = runCatching {
        if (cacheFile.exists()) JSONObject(cacheFile.readText(Charsets.UTF_8)) else JSONObject()
    }.getOrElse { JSONObject() }

    class NoSuchWordException(val word: String) : Exception("词典里没有收录 $word")
}

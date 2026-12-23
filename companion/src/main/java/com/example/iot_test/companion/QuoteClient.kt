package com.example.iot_test.companion

import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL

/**
 * 每日一言：唯一的联网能力，服务端是 hitchhiker 一言接口（免费、无需 Key）。
 *
 * 设计要点：
 * 1. 只用 HttpURLConnection，不额外引入 Retrofit/OkHttp，减少依赖；
 * 2. 成功后写本地缓存（filesDir/quote_cache.json），断网时回退到缓存，保证不白屏；
 * 3. 所有网络调用都在 IO 线程执行，由 ViewModel 调度。
 */
class QuoteClient(private val cacheFile: File) {

    data class Quote(val text: String, val from: String, val cached: Boolean, val savedAt: Long)

    private val endpoint =
        "https://v1.hitokoto.cn/?encode=json&charset=utf-8&c=i&min_length=8&max_length=40"

    /** 在线拉取；失败抛出异常，由上层决定是否回退缓存 */
    fun fetchRemote(): Quote {
        val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 5000
            readTimeout = 5000
            setRequestProperty("Accept", "application/json")
            setRequestProperty("User-Agent", "WordNote-Companion/1.2")
        }
        try {
            val code = conn.responseCode
            if (code !in 200..299) throw IllegalStateException("HTTP $code")
            val body = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            val json = JSONObject(body)
            val text = json.optString("hitokoto").trim()
            if (text.isEmpty()) throw IllegalStateException("返回内容为空")
            // 接口对缺失的作者/出处会直接返回 JSON null，org.json 会把它们读成字符串 "null"，需要单独判掉
            var from = if (json.isNull("from")) "" else json.optString("from").trim()
            if (from == "null") from = ""
            val who = if (json.isNull("from_who")) "" else json.optString("from_who").trim()
            if (who.isNotEmpty() && who != "null") from = if (from.isEmpty()) who else "$who《$from》"
            val quote = Quote(text, from, cached = false, savedAt = System.currentTimeMillis())
            saveCache(quote)
            return quote
        } finally {
            conn.disconnect()
        }
    }

    /** 读取上次缓存，没有则返回 null */
    fun loadCache(): Quote? = runCatching {
        if (!cacheFile.exists()) return null
        val json = JSONObject(cacheFile.readText(Charsets.UTF_8))
        val text = json.optString("text")
        if (text.isEmpty()) return null
        Quote(
            text = text,
            from = json.optString("from"),
            cached = true,
            savedAt = json.optLong("savedAt")
        )
    }.getOrNull()

    private fun saveCache(q: Quote) {
        runCatching {
            val json = JSONObject()
                .put("text", q.text)
                .put("from", q.from)
                .put("savedAt", q.savedAt)
            cacheFile.writeText(json.toString(), Charsets.UTF_8)
        }
    }
}

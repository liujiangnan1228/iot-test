package com.example.iot_test.companion

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

/**
 * 每日精讲的状态机：
 * 1) 先从主 App 的错题本取一批词（跨进程读，不联网）；
 * 2) 再对当前这个词联网取英文释义与例句；
 * 3) 失败时回退该词的历史缓存，无缓存则给出中文原因。
 */
class DictViewModel(app: Application) : AndroidViewModel(app) {

    data class Ui(
        val loading: Boolean = false,
        val word: String = "",
        val phonetic: String = "",
        val partOfSpeech: String = "",
        val definition: String = "",
        val example: String = "",
        val status: String = "",
        val failed: Boolean = false,
        val noWrongWords: Boolean = false,
        val index: Int = 0,
        val total: Int = 0
    )

    private val client by lazy {
        DictClient(File(getApplication<Application>().filesDir, "dict_cache.json"))
    }
    private val dataClient by lazy { CompanionDataClient(getApplication()) }

    private val _state = MutableLiveData(Ui())
    val state: LiveData<Ui> = _state

    private var words: List<String> = emptyList()
    private var cursor = 0

    init { load() }

    /** 加载流程：取错题词 → 查当前词 */
    fun load() {
        _state.value = Ui(loading = true, status = "正在读取主 App 的错题…")
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) { runCatching { dataClient.loadWords("wrong") } }
            result.fold(
                onSuccess = { res ->
                    val list = res.getOrThrow()
                    words = list.map { it.en }.filter { it.isNotBlank() }.distinct()
                    if (words.isEmpty()) {
                        _state.value = Ui(
                            loading = false,
                            noWrongWords = true,
                            status = "主 App 还没有错题，先去做一轮测试"
                        )
                        return@launch
                    }
                    cursor = 0
                    fetch(words[cursor])
                },
                onFailure = { e ->
                    _state.value = Ui(
                        loading = false,
                        failed = true,
                        status = "读不到主 App 的错题：${reason(e)}"
                    )
                }
            )
        }
    }

    /** 换下一个错题词 */
    fun next() {
        if (words.isEmpty()) { load(); return }
        cursor = (cursor + 1) % words.size
        fetch(words[cursor])
    }

    private fun fetch(word: String) {
        val idx = cursor
        val total = words.size
        val cachedFirst = client.loadCache(word)
        _state.value = Ui(
            loading = true,
            word = word,
            phonetic = cachedFirst?.phonetic.orEmpty(),
            partOfSpeech = cachedFirst?.partOfSpeech.orEmpty(),
            definition = cachedFirst?.definition.orEmpty(),
            example = cachedFirst?.example.orEmpty(),
            status = "正在联网查询 ${word}…",
            index = idx,
            total = total
        )
        viewModelScope.launch {
            val r = withContext(Dispatchers.IO) { runCatching { client.fetchRemote(word) } }
            val fallback = withContext(Dispatchers.IO) { client.loadCache(word) }
            _state.value = r.fold(
                onSuccess = { e ->
                    Ui(
                        loading = false,
                        word = e.word,
                        phonetic = e.phonetic,
                        partOfSpeech = e.partOfSpeech,
                        definition = e.definition,
                        example = e.example,
                        status = "在线查询成功 · ${timeText(e.savedAt)} · ${idx + 1}/$total",
                        index = idx,
                        total = total
                    )
                },
                onFailure = { e ->
                    if (fallback != null) {
                        Ui(
                            loading = false,
                            word = fallback.word,
                            phonetic = fallback.phonetic,
                            partOfSpeech = fallback.partOfSpeech,
                            definition = fallback.definition,
                            example = fallback.example,
                            status = "网络不可用，显示缓存 · ${timeText(fallback.savedAt)}",
                            failed = true,
                            index = idx,
                            total = total
                        )
                    } else {
                        Ui(
                            loading = false,
                            word = word,
                            status = "网络异常：${reason(e)}",
                            failed = true,
                            index = idx,
                            total = total
                        )
                    }
                }
            )
        }
    }

    private fun reason(e: Throwable): String = when (e) {
        is DictClient.NoSuchWordException -> "词典未收录该词，换一个试试"
        is UnknownHostException -> "无法解析域名，请检查网络"
        is SocketTimeoutException -> "连接超时，请稍后重试"
        is ConnectException -> "连接失败，请检查网络"
        is java.io.IOException -> "网络读取失败"
        else -> e.message ?: e.javaClass.simpleName
    }

    private fun timeText(ts: Long): String =
        java.text.SimpleDateFormat("MM-dd HH:mm", java.util.Locale.CHINA).format(java.util.Date(ts))
}

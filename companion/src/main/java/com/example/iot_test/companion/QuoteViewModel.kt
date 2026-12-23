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

/**
 * 每日一言的状态机：加载中 → 成功 / 失败（失败时回退本地缓存）。
 * 网络请求在 Dispatchers.IO，界面通过 LiveData 接收，避免主线程阻塞与内存泄漏。
 */
class QuoteViewModel(app: Application) : AndroidViewModel(app) {

    data class Ui(
        val loading: Boolean = false,
        val text: String = "",
        val from: String = "",
        val status: String = "",
        val failed: Boolean = false
    )

    private val client by lazy { QuoteClient(File(getApplication<Application>().filesDir, "quote_cache.json")) }

    private val _state = MutableLiveData(Ui())
    val state: LiveData<Ui> = _state

    init {
        // 先用缓存占位，避免首帧空白
        client.loadCache()?.let { c ->
            _state.value = Ui(text = c.text, from = c.from, status = "上次缓存 · 正在联网更新…")
        }
        refresh()
    }

    fun refresh() {
        val cur = _state.value ?: Ui()
        _state.value = cur.copy(loading = true, failed = false, status = "正在连接网络…")

        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) { runCatching { client.fetchRemote() } }
            val fallback = withContext(Dispatchers.IO) { client.loadCache() }

            _state.value = result.fold(
                onSuccess = { q ->
                    Ui(
                        loading = false,
                        text = q.text,
                        from = q.from,
                        status = "在线获取成功 · ${timeText(q.savedAt)}",
                        failed = false
                    )
                },
                onFailure = { e ->
                    if (fallback != null) {
                        Ui(
                            loading = false,
                            text = fallback.text,
                            from = fallback.from,
                            status = "网络不可用，显示缓存 · ${timeText(fallback.savedAt)}",
                            failed = true
                        )
                    } else {
                        Ui(
                            loading = false,
                            text = "",
                            from = "",
                            status = "网络异常：${reason(e)}",
                            failed = true
                        )
                    }
                }
            )
        }
    }

    /** 异常转成用户能看懂的中文，避免直接抛出英文堆栈 */
    private fun reason(e: Throwable): String = when (e) {
        is java.net.UnknownHostException -> "无法解析域名，请检查网络"
        is java.net.SocketTimeoutException -> "连接超时，请稍后重试"
        is java.net.ConnectException -> "连接失败，请检查网络"
        is java.io.IOException -> "网络读取失败"
        else -> e.message ?: e.javaClass.simpleName
    }

    private fun timeText(ts: Long): String {
        val fmt = java.text.SimpleDateFormat("MM-dd HH:mm", java.util.Locale.CHINA)
        return fmt.format(java.util.Date(ts))
    }
}

package com.example.iot_test

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.LiveData
import androidx.lifecycle.MutableLiveData
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

/**
 * 复习看板的 ViewModel：
 * 把「读复习计划 + 读 4545 词词库 + 匹配出到期单词」这些耗时操作放到 IO 线程，
 * 结果通过 LiveData 回传给界面。Activity 旋转/重建时数据不用重算。
 */
class ReviewViewModel(app: Application) : AndroidViewModel(app) {

    data class UiState(
        val loading: Boolean = true,
        val dueWords: List<Word> = emptyList(),
        val dueCount: Int = 0,
        val totalPlanned: Int = 0,
        val stageCounts: List<Int> = List(ReviewStore.MAX_STAGE + 1) { 0 },
        val nextDueAt: Long = 0L,
        val offsetDays: Int = 0
    )

    private val _state = MutableLiveData(UiState())
    val state: LiveData<UiState> = _state

    private val reviewStore = ReviewStore(app)
    private val wordStore = WordStore(app)

    /** 重新计算复习状态（界面 onResume、复习结束后调用） */
    fun refresh() {
        _state.value = (_state.value ?: UiState()).copy(loading = true)
        viewModelScope.launch {
            val computed = withContext(Dispatchers.IO) { compute() }
            _state.value = computed
        }
    }

    private fun compute(): UiState = try {
        val dict = wordStore.allWords().associateBy { it.en.lowercase(Locale.US) }
        val dueKeys = reviewStore.dueKeys()
        val dueWords = dueKeys.mapNotNull { dict[it] }
        UiState(
            loading = false,
            dueWords = dueWords,
            dueCount = dueKeys.size,
            totalPlanned = reviewStore.totalPlanned(),
            stageCounts = reviewStore.stageCounts(),
            nextDueAt = reviewStore.nextDueAt(),
            offsetDays = reviewStore.debugOffsetDays()
        )
    } catch (e: Exception) {
        UiState(loading = false)
    }

    /** 演示用：把「判断到期」的时间往前推一天，看间隔是否生效 */
    fun fastForwardOneDay() {
        reviewStore.setDebugOffsetDays(reviewStore.debugOffsetDays() + 1)
        refresh()
    }

    fun resetOffset() {
        reviewStore.setDebugOffsetDays(0)
        refresh()
    }
}
package com.example.iot_test

import android.content.Intent
import android.os.Bundle
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.viewModels
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.lifecycle.Observer
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 艾宾浩斯复习看板：
 * 展示今日到期词、记忆强度分布（各阶段词数）、下次到期时间，
 * 一键进入复习测试（QuizActivity 的 review_only 模式）。
 * 数据由 ReviewViewModel 在 IO 线程算好，界面只负责渲染。
 */
class ReviewActivity : AppCompatActivity() {

    private val vm: ReviewViewModel by viewModels()

    private lateinit var tvDueCount: TextView
    private lateinit var tvPlanTotal: TextView
    private lateinit var tvNextDue: TextView
    private lateinit var layoutStages: LinearLayout
    private lateinit var layoutDueWords: LinearLayout
    private lateinit var tvReviewEmpty: TextView
    private lateinit var tvOffsetHint: TextView
    private lateinit var btnStartReview: TextView
    private lateinit var btnFastForward: TextView
    private lateinit var btnResetOffset: TextView

    private var lastState: ReviewViewModel.UiState? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_review)

        tvDueCount = findViewById(R.id.tvDueCount)
        tvPlanTotal = findViewById(R.id.tvPlanTotal)
        tvNextDue = findViewById(R.id.tvNextDue)
        layoutStages = findViewById(R.id.layoutStages)
        layoutDueWords = findViewById(R.id.layoutDueWords)
        tvReviewEmpty = findViewById(R.id.tvReviewEmpty)
        tvOffsetHint = findViewById(R.id.tvOffsetHint)
        btnStartReview = findViewById(R.id.btnStartReview)
        btnFastForward = findViewById(R.id.btnFastForward)
        btnResetOffset = findViewById(R.id.btnResetOffset)

        findViewById<TextView>(R.id.btnReviewBack).setOnClickListener { finish() }

        btnStartReview.setOnClickListener {
            val state = lastState
            if (state == null || state.dueCount == 0) {
                toast("今天没有到期要复习的词，先去背几个新词吧")
            } else {
                startActivity(Intent(this, QuizActivity::class.java).putExtra("review_only", true))
            }
        }

        btnFastForward.setOnClickListener {
            vm.fastForwardOneDay()
            toast("已把「现在」往后推 1 天，看间隔有没有生效")
        }

        btnResetOffset.setOnClickListener {
            vm.resetOffset()
            toast("演示时间已重置为今天")
        }

        vm.state.observe(this, Observer { render(it) })
        vm.refresh()
    }

    override fun onResume() {
        super.onResume()
        vm.refresh()
    }

    private fun render(state: ReviewViewModel.UiState) {
        lastState = state
        tvDueCount.text = state.dueCount.toString()
        tvPlanTotal.text = state.totalPlanned.toString()
        tvNextDue.text = if (state.nextDueAt > 0) formatDay(state.nextDueAt) else "—"
        tvOffsetHint.text = if (state.offsetDays > 0) {
            "当前处于演示模式：判断时间已快进 ${state.offsetDays} 天（真实数据未改动）"
        } else {
            "演示模式下可以点「时间快进」验证 1/2/4/7/15/30 天的排程，看完记得重置"
        }

        btnStartReview.text = if (state.dueCount > 0) {
            "开始复习（${state.dueCount} 个）"
        } else {
            "今天没有待复习的词"
        }

        renderStages(state)
        renderDueWords(state)
    }

    /** 记忆强度分布：每个阶段一行，带比例条 */
    private fun renderStages(state: ReviewViewModel.UiState) {
        layoutStages.removeAllViews()
        val maxCount = state.stageCounts.maxOrNull() ?: 0
        for (stage in 0..ReviewStore.MAX_STAGE) {
            val count = state.stageCounts.getOrElse(stage) { 0 }

            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(0, dp(4), 0, dp(4))
            }

            val label = TextView(this).apply {
                text = "第 $stage 阶段 · ${ReviewStore.intervalDays(stage)} 天"
                textSize = 12f
                setTextColor(ContextCompat.getColor(this@ReviewActivity, R.color.c_text_sub))
                layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1.4f)
            }

            val bar = ProgressBar(
                this, null, android.R.attr.progressBarStyleHorizontal
            ).apply {
                isIndeterminate = false
                max = if (maxCount == 0) 1 else maxCount
                progress = count
                progressTintList = ContextCompat.getColorStateList(
                    this@ReviewActivity, R.color.primary
                )
                layoutParams = LinearLayout.LayoutParams(0, dp(6), 2f).apply {
                    marginStart = dp(6)
                    marginEnd = dp(8)
                }
            }

            val value = TextView(this).apply {
                text = "$count 个"
                textSize = 12f
                gravity = Gravity.END
                setTextColor(ContextCompat.getColor(this@ReviewActivity, R.color.text_primary))
                layoutParams = LinearLayout.LayoutParams(dp(52), LinearLayout.LayoutParams.WRAP_CONTENT)
            }

            row.addView(label)
            row.addView(bar)
            row.addView(value)
            layoutStages.addView(row)
        }
    }

    /** 今日到期词列表（最多展示 30 条，多了给个提示） */
    private fun renderDueWords(state: ReviewViewModel.UiState) {
        layoutDueWords.removeAllViews()
        val words = state.dueWords
        tvReviewEmpty.visibility = if (words.isEmpty()) View.VISIBLE else View.GONE
        if (words.isEmpty()) return

        val reviewStore = ReviewStore(this)
        val shown = words.take(30)
        for (w in shown) {
            val stage = reviewStore.entryOf(w.en)?.stage ?: 0
            val tv = TextView(this).apply {
                text = buildString {
                    append(w.en)
                    if (w.phonetic.isNotEmpty()) append("  ${w.phonetic}")
                    append("\n")
                    append(w.cn.ifEmpty { "（暂无释义）" })
                    append("  ·  第 $stage 阶段")
                }
                textSize = 13f
                setTextColor(ContextCompat.getColor(this@ReviewActivity, R.color.text_primary))
                setPadding(0, dp(6), 0, dp(6))
                setLineSpacing(0f, 1.15f)
            }
            layoutDueWords.addView(tv)
        }

        if (words.size > shown.size) {
            val more = TextView(this).apply {
                text = "还有 ${words.size - shown.size} 个，点下面按钮一起复习"
                textSize = 12f
                setTextColor(ContextCompat.getColor(this@ReviewActivity, R.color.c_text_hint))
                setPadding(0, dp(4), 0, dp(4))
            }
            layoutDueWords.addView(more)
        }
    }

    private fun formatDay(millis: Long): String =
        SimpleDateFormat("M月d日 HH:mm", Locale.CHINA).format(Date(millis))

    private fun dp(v: Int): Int = (v * resources.displayMetrics.density).toInt()

    private fun toast(msg: String) {
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
    }
}
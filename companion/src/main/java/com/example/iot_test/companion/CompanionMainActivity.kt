package com.example.iot_test.companion

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.FileProvider
import androidx.activity.viewModels
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * 伴生模块主页面：数据看板。
 * 数据全部通过 CompanionDataClient 从主 App 的 ContentProvider 读取。
 */
class CompanionMainActivity : AppCompatActivity() {

    private lateinit var client: CompanionDataClient

    private lateinit var tvSubtitle: TextView
    private lateinit var pbLoading: ProgressBar
    private lateinit var layoutError: View
    private lateinit var tvError: TextView
    private lateinit var scrollContent: View
    private lateinit var tvUpdated: TextView
    private lateinit var tvTotalWords: TextView
    private lateinit var tvWrong: TextView
    private lateinit var tvAnswered: TextView
    private lateinit var tvAnsweredSub: TextView
    private lateinit var tvRate: TextView
    private lateinit var tvRateSub: TextView
    private lateinit var tvTodayGoal: TextView
    private lateinit var tvStreak: TextView
    private lateinit var pbGoal: ProgressBar
    private lateinit var tvGoalHint: TextView
    private lateinit var chart: TrendChartView
    private lateinit var tvTrendSum: TextView
    private lateinit var tvVocab: TextView
    private lateinit var tvAdvice: TextView

    private lateinit var tvDictWord: TextView
    private lateinit var tvDictPhonetic: TextView
    private lateinit var tvDictPos: TextView
    private lateinit var tvDictDef: TextView
    private lateinit var tvDictExample: TextView
    private lateinit var tvDictStatus: TextView

    private val dictViewModel: DictViewModel by viewModels()

    private var lastStats: CompanionStats? = null
    private var lastWrong: List<CompanionWord> = emptyList()
    private var lastFav: List<CompanionWord> = emptyList()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_companion_main)

        client = CompanionDataClient(this)

        tvSubtitle = findViewById(R.id.tvSubtitle)
        pbLoading = findViewById(R.id.pbLoading)
        layoutError = findViewById(R.id.layoutError)
        tvError = findViewById(R.id.tvError)
        scrollContent = findViewById(R.id.scrollContent)
        tvUpdated = findViewById(R.id.tvUpdated)
        tvTotalWords = findViewById(R.id.tvTotalWords)
        tvWrong = findViewById(R.id.tvWrong)
        tvAnswered = findViewById(R.id.tvAnswered)
        tvAnsweredSub = findViewById(R.id.tvAnsweredSub)
        tvRate = findViewById(R.id.tvRate)
        tvRateSub = findViewById(R.id.tvRateSub)
        tvTodayGoal = findViewById(R.id.tvTodayGoal)
        tvStreak = findViewById(R.id.tvStreak)
        pbGoal = findViewById(R.id.pbGoal)
        tvGoalHint = findViewById(R.id.tvGoalHint)
        chart = findViewById(R.id.chart)
        tvTrendSum = findViewById(R.id.tvTrendSum)
        tvVocab = findViewById(R.id.tvVocab)
        tvAdvice = findViewById(R.id.tvAdvice)

        tvDictWord = findViewById(R.id.tvDictWord)
        tvDictPhonetic = findViewById(R.id.tvDictPhonetic)
        tvDictPos = findViewById(R.id.tvDictPos)
        tvDictDef = findViewById(R.id.tvDictDef)
        tvDictExample = findViewById(R.id.tvDictExample)
        tvDictStatus = findViewById(R.id.tvDictStatus)

        findViewById<TextView>(R.id.btnRefresh).setOnClickListener { load() }
        findViewById<TextView>(R.id.btnRetry).setOnClickListener { load() }
        findViewById<TextView>(R.id.btnExport).setOnClickListener { exportCsv() }
        findViewById<TextView>(R.id.btnDictNext).setOnClickListener { dictViewModel.next() }

        observeDict()
        load()
    }

    /** 每日精讲：读取中 / 在线成功 / 断网回退缓存 三种状态 */
    private fun observeDict() {
        dictViewModel.state.observe(this) { ui ->
            tvDictWord.text = ui.word
            tvDictPhonetic.text = ui.phonetic
            tvDictPos.text = ui.partOfSpeech
            tvDictDef.text = ui.definition
            tvDictExample.text = if (ui.example.isNotEmpty()) "“${ui.example}”" else ""
            tvDictExample.visibility = if (ui.example.isNotEmpty()) View.VISIBLE else View.GONE
            tvDictStatus.text = ui.status
            tvDictStatus.setTextColor(
                if (ui.failed) getColor(R.color.c_danger) else getColor(R.color.c_text_hint)
            )
        }
    }

    override fun onResume() {
        super.onResume()
        if (lastStats != null) load()
    }

    /** 读取主 App 数据：IO 线程查询 Provider，主线程渲染 */
    private fun load() {
        pbLoading.visibility = View.VISIBLE
        layoutError.visibility = View.GONE

        lifecycleScope.launch {
            val result = withContext(Dispatchers.IO) {
                val stats = client.loadStats()
                val wrong = client.loadWords("wrong")
                val fav = client.loadWords("fav")
                if (stats.isFailure) {
                    Result.failure<CompanionStats>(stats.exceptionOrNull() ?: Exception("未知错误"))
                } else {
                    lastWrong = wrong.getOrDefault(emptyList())
                    lastFav = fav.getOrDefault(emptyList())
                    stats
                }
            }
            pbLoading.visibility = View.GONE
            result.onSuccess { render(it) }
                .onFailure { showError(it) }
        }
    }

    private fun render(s: CompanionStats) {
        lastStats = s
        scrollContent.visibility = View.VISIBLE
        layoutError.visibility = View.GONE

        tvTotalWords.text = s.totalWords.toString()
        tvWrong.text = s.wrongCount.toString()
        tvAnswered.text = s.answered.toString()
        tvAnsweredSub.text = "次"
        tvRate.text = "${s.correctRate}%"
        tvRateSub.text = "答对 ${s.correct} 次"

        tvTodayGoal.text = "今日目标 ${s.todayCount} / ${s.dailyGoal} 个"
        pbGoal.progress = (s.goalProgress * 100).toInt()
        tvStreak.text = if (s.streakDays > 0) "🔥 连续 ${s.streakDays} 天" else "还没连续打卡"
        tvGoalHint.text = when {
            s.todayCount >= s.dailyGoal && s.dailyGoal > 0 -> "今日目标已达成，继续保持"
            s.todayCount == 0 -> "今天还没开始，回主 App 背几张卡片或做一轮测试"
            else -> "还差 ${(s.dailyGoal - s.todayCount).coerceAtLeast(0)} 个达成今日目标"
        }

        val labels = s.recentDates.map { date ->
            // 2026-12-12 -> 12/12
            date.takeIf { it.length >= 10 }?.substring(5)?.replace("-", "/") ?: date
        }
        chart.setData(labels, s.recentCounts)
        tvTrendSum.text = "近 7 天合计练习 ${s.recentCounts.sum()} 次"

        val unlearned = (s.totalWords - s.knownCount).coerceAtLeast(0)
        tvVocab.text = "已认识 ${s.knownCount} 个 · 已收藏 ${s.favCount} 个 · 未学习 $unlearned 个"

        tvAdvice.text = advice(s, unlearned)

        val time = SimpleDateFormat("HH:mm:ss", Locale.CHINA).format(Date())
        tvUpdated.text = "数据来自主 App「单词本」· 更新于 $time"
        tvSubtitle.text = "伴生模块 · 已连接主 App"
    }

    private fun advice(s: CompanionStats, unlearned: Int): String = when {
        s.totalWords == 0 -> "建议：先在主 App「单词本」打开一次完成词库初始化，再回来刷新。"
        s.answered == 0 -> "建议：先回主 App 做一轮测试，看板才有答题与正确率数据。"
        s.wrongCount >= 5 -> "建议：错题已经 ${s.wrongCount} 个，回主 App 的「错题本」重做一遍再测。"
        unlearned == 0 -> "词库已全部标记为已认识，可以导入新词继续扩展。"
        s.todayCount == 0 -> "建议：今天还没练，先背 20 张卡片把连续打卡续上。"
        s.streakDays >= 3 -> "连续 ${s.streakDays} 天不错，保持每天 ${s.dailyGoal} 个的节奏。"
        s.correctRate < 60 -> "正确率 ${s.correctRate}% 偏低，建议放慢速度，先看卡片再测试。"
        else -> "状态不错：正确率 ${s.correctRate}%，继续保持每天 ${s.dailyGoal} 个。"
    }

    private fun showError(e: Throwable) {
        scrollContent.visibility = View.GONE
        layoutError.visibility = View.VISIBLE
        tvSubtitle.text = "伴生模块 · 未连接主 App"
        tvError.text = buildString {
            append("请先安装并打开主 App「单词本」，随便背几个单词后再回来刷新。\n\n")
            append("技术原因：").append(e.message ?: e.javaClass.simpleName)
        }
    }

    /** 导出 CSV：写入私有外部目录，再用 FileProvider 分享给其他 App */
    private fun exportCsv() {
        val s = lastStats
        if (s == null) {
            toast("还没有读到数据，先点刷新")
            return
        }
        try {
            val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.CHINA).format(Date())
            val dir = getExternalFilesDir("exports") ?: cacheDir
            val file = File(dir, "wordnote_report_$stamp.csv")
            file.writeText(buildCsv(s), Charsets.UTF_8)

            val uri = FileProvider.getUriForFile(this, "$packageName.fileprovider", file)
            val share = Intent(Intent.ACTION_SEND).apply {
                type = "text/csv"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(Intent.EXTRA_SUBJECT, "单词本学习数据 $stamp")
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            startActivity(Intent.createChooser(share, "导出学习数据"))
        } catch (e: Exception) {
            toast("导出失败：${e.message}")
        }
    }

    private fun buildCsv(s: CompanionStats): String = buildString {
        append("\uFEFF") // 让 Excel 正确识别 UTF-8 中文
        append("单词本学习数据导出\n")
        append("导出时间,").append(SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.CHINA).format(Date())).append("\n\n")
        append("统计项,数值\n")
        append("词库总数,").append(s.totalWords).append("\n")
        append("错题数,").append(s.wrongCount).append("\n")
        append("已认识,").append(s.knownCount).append("\n")
        append("已收藏,").append(s.favCount).append("\n")
        append("累计答题,").append(s.answered).append("\n")
        append("答对次数,").append(s.correct).append("\n")
        append("正确率,").append(s.correctRate).append("%\n")
        append("今日练习,").append(s.todayCount).append("\n")
        append("每日目标,").append(s.dailyGoal).append("\n")
        append("连续打卡天数,").append(s.streakDays).append("\n\n")

        append("近 7 天练习\n日期,次数\n")
        s.recentDates.forEachIndexed { i, d ->
            append(d).append(",").append(s.recentCounts.getOrElse(i) { 0 }).append("\n")
        }
        append("\n")

        append("错题列表\n序号,单词,音标,释义\n")
        lastWrong.forEachIndexed { i, w ->
            append(i + 1).append(",\"").append(w.en).append("\",\"")
                .append(w.phonetic).append("\",\"").append(w.cn.replace("\"", "''")).append("\"\n")
        }
        append("\n")

        append("收藏列表\n序号,单词,音标,释义\n")
        lastFav.forEachIndexed { i, w ->
            append(i + 1).append(",\"").append(w.en).append("\",\"")
                .append(w.phonetic).append("\",\"").append(w.cn.replace("\"", "''")).append("\"\n")
        }
    }

    private fun toast(msg: String) {
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
    }
}
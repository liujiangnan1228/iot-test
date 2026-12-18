package com.example.iot_test

import android.os.Bundle
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity

/**
 * P2 数据看板：词库规模、错题数、累计答题、正确率、近 7 天趋势
 */
class DashboardActivity : AppCompatActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_dashboard)

        val store = WordStore(this)

        findViewById<TextView>(R.id.btnBack).setOnClickListener { finish() }

        val totalWords = store.allWords().size
        val importedCount = store.importedWords().size
        val wrongCount = store.wrongCount()
        val answered = store.totalAnswered()
        val rate = store.correctRate()
        val today = store.todayCount()

        findViewById<TextView>(R.id.tvTotalWords).text = totalWords.toString()
        findViewById<TextView>(R.id.tvTotalWordsHint).text = "内置 + 导入（导入 $importedCount 个）"
        findViewById<TextView>(R.id.tvWrongCount).text = wrongCount.toString()
        findViewById<TextView>(R.id.tvAnswered).text = answered.toString()
        findViewById<TextView>(R.id.tvCorrectRate).text = "$rate%"
        findViewById<TextView>(R.id.tvToday).text = "今天练了 $today 个单词"

        findViewById<ProgressBar>(R.id.progressRate).progress = rate

        val goal = store.dailyGoal()
        val streak = store.streakDays()
        val known = store.knownCount()
        findViewById<TextView>(R.id.tvGoalTitle).text = "今日目标 $today / $goal 个"
        findViewById<ProgressBar>(R.id.progressGoal).also {
            it.max = goal
            it.progress = minOf(today, goal)
        }
        findViewById<TextView>(R.id.tvStreak).text = if (streak > 0) "🔥 连续打卡 $streak 天" else "🔥 还没连续打卡"
        findViewById<TextView>(R.id.tvGoalHint).text = when {
            today >= goal -> "今日目标已达成，剩余时间可以重做错题巩固"
            today == 0 -> "今天还没开始，去首页背几张卡片或做一轮测试"
            else -> "还差 ${goal - today} 个完成今日目标（已认识累计 $known 个）"
        }

        val (labels, values) = store.recentDays(7)
        findViewById<BarChartView>(R.id.barChart).setData(labels, values)
        findViewById<TextView>(R.id.tvWeekTotal).text = "近 7 天合计练习 ${values.sum()} 次"

        findViewById<TextView>(R.id.tvSummary).text =
            buildSummary(totalWords, wrongCount, answered, rate, today, values.sum(), goal, streak, known)

        // 伴生模块是独立 APK，未安装时给出提示而不是崩溃
        findViewById<TextView>(R.id.btnCompanion).setOnClickListener {
            val launch = packageManager.getLaunchIntentForPackage(COMPANION_PACKAGE)
            if (launch != null) {
                startActivity(launch)
            } else {
                Toast.makeText(
                    this,
                    "还没安装伴生模块「单词本·看板」，安装后这里可以直接打开",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    companion object {
        /** 伴生模块的独立包名 */
        private const val COMPANION_PACKAGE = "com.example.iot_test.companion"
    }

    private fun buildSummary(
        totalWords: Int,
        wrongCount: Int,
        answered: Int,
        rate: Int,
        today: Int,
        weekTotal: Int,
        goal: Int,
        streak: Int,
        known: Int
    ): String {
        val sb = StringBuilder()
        sb.append("· 词库共 $totalWords 个单词，已认识 $known 个\n")
        sb.append("· 累计答题 $answered 次，正确率 $rate%\n")
        sb.append("· 错题本 $wrongCount 个，建议每天重做一遍错题\n")
        sb.append("· 今日目标 $today / $goal，连续打卡 $streak 天\n")
        sb.append("· 近 7 天共 $weekTotal 次\n")
        sb.append(
            when {
                answered == 0 -> "还没有测试记录，去首页点“开始测试”试试吧。"
                rate >= 90 -> "正确率很棒，可以试着导入更难的词库。"
                rate >= 70 -> "整体不错，重点把错题本里的单词过一遍。"
                else -> "正确率偏低，建议先背熟词库，再重做错题。"
            }
        )
        return sb.toString()
    }
}

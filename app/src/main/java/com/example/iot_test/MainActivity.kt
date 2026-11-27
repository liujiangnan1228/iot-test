package com.example.iot_test

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.view.View
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.widget.doAfterTextChanged
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import java.util.Locale

/**
 * 首页：单词列表 + 搜索 + 筛选 + 词库导入 + 入口按钮
 */
class MainActivity : AppCompatActivity() {

    private lateinit var store: WordStore
    private lateinit var tts: TtsHelper
    private lateinit var recyclerView: RecyclerView
    private lateinit var searchBox: EditText
    private lateinit var tvSubtitle: TextView
    private lateinit var tvEmpty: TextView
    private lateinit var chipAll: TextView
    private lateinit var chipUnlearned: TextView
    private lateinit var chipWrong: TextView
    private lateinit var chipFav: TextView

    private var allWords: List<Word> = emptyList()

    /** 当前筛选：all / unlearned / wrong / fav */
    private var filterMode = "all"

    // 选择本地词库文件（系统文件选择器，不需要存储权限）
    private val importLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            if (result.resultCode == Activity.RESULT_OK) {
                result.data?.data?.let { uri -> importFromUri(uri) }
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        store = WordStore(this)
        tts = TtsHelper(this)

        recyclerView = findViewById(R.id.recyclerView)
        searchBox = findViewById(R.id.etSearch)
        tvSubtitle = findViewById(R.id.tvSubtitle)
        tvEmpty = findViewById(R.id.tvEmpty)
        chipAll = findViewById(R.id.chipAll)
        chipUnlearned = findViewById(R.id.chipUnlearned)
        chipWrong = findViewById(R.id.chipWrong)
        chipFav = findViewById(R.id.chipFav)

        recyclerView.layoutManager = LinearLayoutManager(this)

        searchBox.doAfterTextChanged { refreshList() }

        chipAll.setOnClickListener { setFilter("all") }
        chipUnlearned.setOnClickListener { setFilter("unlearned") }
        chipWrong.setOnClickListener { setFilter("wrong") }
        chipFav.setOnClickListener { setFilter("fav") }
        // 长按「收藏」= 只测收藏的单词
        chipFav.setOnLongClickListener {
            if (store.favCount() < 2) {
                toast("先点列表左边的 ☆ 收藏至少 2 个单词，长按这里就能只测收藏")
            } else {
                startActivity(Intent(this, QuizActivity::class.java).putExtra("fav_only", true))
            }
            true
        }

        findViewById<TextView>(R.id.btnImport).setOnClickListener { pickImportFile() }
        findViewById<TextView>(R.id.btnQuiz).setOnClickListener {
            if (store.allWords().size < 2) {
                toast("词库不足 2 个单词，无法测试")
            } else {
                startActivity(Intent(this, QuizActivity::class.java))
            }
        }
        findViewById<TextView>(R.id.btnWrongBook).setOnClickListener {
            startActivity(Intent(this, WrongBookActivity::class.java))
        }
        findViewById<TextView>(R.id.btnDashboard).setOnClickListener {
            startActivity(Intent(this, DashboardActivity::class.java))
        }
        findViewById<TextView>(R.id.btnCard).setOnClickListener {
            if (store.studyWords().isEmpty()) {
                toast("词库里的单词都背过了，可以导入新词或去测试")
            } else {
                startActivity(Intent(this, CardActivity::class.java))
            }
        }
        findViewById<TextView>(R.id.btnGoal).setOnClickListener { showGoalDialog() }

        refresh()
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    /** 切换筛选并刷新 */
    private fun setFilter(mode: String) {
        filterMode = mode
        refreshList()
        updateChips()
    }

    private fun updateChips() {
        val chips = mapOf(
            "all" to chipAll,
            "unlearned" to chipUnlearned,
            "wrong" to chipWrong,
            "fav" to chipFav
        )
        for ((mode, view) in chips) {
            val selected = mode == filterMode
            view.setBackgroundResource(if (selected) R.drawable.bg_chip_primary else R.drawable.bg_chip)
            view.setTextColor(
                if (selected) getColor(R.color.primary) else getColor(R.color.text_primary)
            )
        }
    }

    private fun refresh() {
        allWords = store.allWords()
        refreshList()
        updateChips()
        val goal = store.dailyGoal()
        val today = store.todayCount()
        val streak = store.streakDays()
        val streakText = if (streak > 0) " · 连续 $streak 天" else ""
        tvSubtitle.text =
            "四级词库 ${allWords.size} 词 · 错题 ${store.wrongCount()} 个 · 收藏 ${store.favCount()} 个" +
                " · 已认识 ${store.knownCount()} 个 · 今日 $today/$goal$streakText"
    }

    /** 设置每日目标 */
    private fun showGoalDialog() {
        val options = arrayOf("10 个 / 天", "20 个 / 天", "30 个 / 天", "50 个 / 天")
        val goals = intArrayOf(10, 20, 30, 50)
        val current = store.dailyGoal()
        AlertDialog.Builder(this)
            .setTitle("每日目标（当前 $current 个 / 天，今天已完成 ${store.todayCount()} 个）")
            .setItems(options) { _, which ->
                store.setDailyGoal(goals[which])
                refresh()
                toast("每日目标设为 ${goals[which]} 个")
            }
            .setNegativeButton("取消", null)
            .show()
    }

    /** 按当前筛选 + 搜索关键字得到要展示的列表 */
    private fun currentList(): List<Word> {
        val base = when (filterMode) {
            "unlearned" -> allWords.filter { !store.isKnown(it.en) }
            "wrong" -> store.wrongWords()
            "fav" -> store.favWords()
            else -> allWords
        }
        val keyword = searchBox.text?.toString()?.trim() ?: ""
        if (keyword.isEmpty()) return base
        val key = keyword.lowercase(Locale.US)
        return base.filter {
            it.en.lowercase(Locale.US).contains(key) || it.cn.contains(keyword)
        }
    }

    private fun refreshList() {
        val words = currentList()
        recyclerView.adapter = WordAdapter(
            words,
            { w -> store.isFav(w.en) },
            { w -> speak(w) },
            { w -> toggleFav(w) },
            { w -> showDetail(w) }
        )
        tvEmpty.text = when (filterMode) {
            "unlearned" -> "还没有背过的词，去卡片背词吧"
            "wrong" -> "错题本是空的，去测试攒点错题吧"
            "fav" -> "还没有收藏的单词，点列表左边的 ☆ 收藏"
            else -> "没有匹配的单词"
        }
        tvEmpty.visibility = if (words.isEmpty()) View.VISIBLE else View.GONE
        recyclerView.visibility = if (words.isEmpty()) View.GONE else View.VISIBLE
    }

    private fun toggleFav(word: Word) {
        val nowFav = store.toggleFav(word)
        refresh()
        toast(if (nowFav) "已收藏 ${word.en}" else "已取消收藏 ${word.en}")
    }

    /** 点击单词查看大号详情 */
    private fun showDetail(word: Word) {
        val favText = if (store.isFav(word.en)) "取消收藏" else "收藏"
        AlertDialog.Builder(this)
            .setTitle(word.en)
            .setMessage(
                "${word.phonetic.ifEmpty { "（无音标）" }}\n\n${word.cn.ifEmpty { "（暂无释义）" }}\n\n" +
                    "已认识：${if (store.isKnown(word.en)) "是" else "否"}"
            )
            .setPositiveButton("发音") { _, _ -> speak(word) }
            .setNeutralButton(favText) { _, _ -> toggleFav(word) }
            .setNegativeButton("关闭", null)
            .show()
    }

    private fun speak(word: Word) {
        if (!tts.isReady()) {
            toast("语音引擎正在初始化，请稍后再点一次")
            return
        }
        tts.speak(word.en)
    }

    private fun pickImportFile() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE)
            type = "*/*"
            putExtra(Intent.EXTRA_MIME_TYPES, arrayOf("application/json", "text/plain", "application/octet-stream"))
        }
        importLauncher.launch(intent)
    }

    private fun importFromUri(uri: Uri) {
        try {
            val text = contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() } ?: ""
            val added = store.importFromText(text)
            refresh()
            if (added > 0) {
                toast("导入成功，新增 $added 个单词")
            } else {
                toast("没有新增单词：文件格式不对，或单词已存在")
            }
        } catch (e: Exception) {
            toast("导入失败：${e.message}")
        }
    }

    private fun toast(msg: String) {
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
    }

    override fun onDestroy() {
        super.onDestroy()
        tts.shutdown()
    }
}

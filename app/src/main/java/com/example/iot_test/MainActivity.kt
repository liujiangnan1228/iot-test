package com.example.iot_test

import android.Manifest
import android.app.Activity
import android.app.TimePickerDialog
import android.content.Intent
import android.content.res.Configuration
import android.graphics.Typeface
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.appcompat.app.AppCompatDelegate
import androidx.core.content.ContextCompat
import androidx.core.widget.doAfterTextChanged
import androidx.lifecycle.Observer
import androidx.lifecycle.lifecycleScope
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

/**
 * 首页：单词列表（字母分组 + A–Z 索引）+ 搜索 + 筛选 + 收藏 + 词库导入 + 入口 + 深色模式
 */
class MainActivity : AppCompatActivity() {

    private lateinit var store: WordStore
    private lateinit var tts: TtsHelper
    private lateinit var recyclerView: RecyclerView
    private lateinit var searchBox: EditText
    private lateinit var tvSubtitle: TextView
    private lateinit var tvEmpty: TextView
    private lateinit var tvListTitle: TextView
    private lateinit var indexBar: LinearLayout
    private lateinit var pbLoading: ProgressBar
    private lateinit var btnTheme: TextView
    private lateinit var chipAll: TextView
    private lateinit var chipUnlearned: TextView
    private lateinit var chipWrong: TextView
    private lateinit var chipFav: TextView

    private var allWords: List<Word> = emptyList()

    private lateinit var btnReminder: TextView
    private lateinit var btnReview: TextView

    /** 复习看板数据（到期词数、记忆强度分布）由 ViewModel 在 IO 线程算 */
    private val reviewVm: ReviewViewModel by viewModels()

    /** 等待通知权限的用户选择（权限回调回来后再真正开启） */
    private var pendingHour = 21
    private var pendingMinute = 0

    /** 通知权限申请：Android 13+ 需要运行时授权 */
    private val notifPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { _ ->
            // 无论用户是否同意都保存设置；同意才真的会弹通知
            saveAndScheduleReminder(pendingHour, pendingMinute)
        }

    /** 词库是否正在异步加载中 */
    private var loading = false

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
        tvListTitle = findViewById(R.id.tvListTitle)
        indexBar = findViewById(R.id.indexBar)
        pbLoading = findViewById(R.id.pbLoading)
        btnTheme = findViewById(R.id.btnTheme)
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
        findViewById<TextView>(R.id.btnFavorites).setOnClickListener {
            startActivity(Intent(this, FavoritesActivity::class.java))
        }
        findViewById<TextView>(R.id.btnGoal).setOnClickListener { showGoalDialog() }
        btnTheme.setOnClickListener { toggleTheme() }

        btnReminder = findViewById(R.id.btnReminder)
        btnReminder.setOnClickListener { showReminderDialog() }

        btnReview = findViewById(R.id.btnReview)
        btnReview.setOnClickListener {
            startActivity(Intent(this, ReviewActivity::class.java))
        }
        // 复习状态变化（答完题、背完卡片回来）时刷新按钮上的数字
        reviewVm.state.observe(this, Observer { st ->
            btnReview.text = if (st.dueCount > 0) "📚 待复习 ${st.dueCount}" else "📚 待复习 0"
        })

        // 首次进入：词库解析放到 IO 线程，界面上先显示加载态
        loadWordsAsync()
    }

    override fun onResume() {
        super.onResume()
        if (!loading) refresh()
    }

    // ---------------- 异步加载词库 ----------------

    /**
     * 4545 词 JSON 的解析放到 Dispatchers.IO，避免主线程卡顿；
     * 位于 lifecycleScope，Activity 销毁后协程自动取消，不会泄漏。
     */
    private fun loadWordsAsync() {
        loading = true
        pbLoading.visibility = View.VISIBLE
        recyclerView.visibility = View.GONE
        tvEmpty.visibility = View.GONE

        lifecycleScope.launch {
            val result = withContext(Dispatchers.IO) { runCatching { store.allWords() } }
            loading = false
            pbLoading.visibility = View.GONE

            result.onSuccess { words ->
                allWords = words
                if (words.isEmpty()) {
                    showLoadError("词库是空的：内置词库读取失败，点这里重试")
                } else {
                    refresh()
                }
            }.onFailure { e ->
                showLoadError("词库加载失败：${e.message ?: "未知错误"}\n点这里重试")
            }
        }
    }

    private fun showLoadError(msg: String) {
        recyclerView.visibility = View.GONE
        indexBar.visibility = View.GONE
        tvEmpty.visibility = View.VISIBLE
        tvEmpty.text = msg
        tvEmpty.setOnClickListener { loadWordsAsync() }
        tvListTitle.text = "加载失败"
    }

    // ---------------- 深色模式 ----------------

    private fun isNightMode(): Boolean =
        (resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK) ==
            Configuration.UI_MODE_NIGHT_YES

    private fun toggleTheme() {
        val goDark = !isNightMode()
        store.setDarkMode(goDark)
        AppCompatDelegate.setDefaultNightMode(
            if (goDark) AppCompatDelegate.MODE_NIGHT_YES else AppCompatDelegate.MODE_NIGHT_NO
        )
        toast(if (goDark) "已切换到深色模式" else "已切换到浅色模式")
    }

    private fun updateThemeButton() {
        btnTheme.text = if (isNightMode()) "浅色" else "深色"
    }

    // ---------------- 筛选 ----------------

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
                if (selected) ContextCompat.getColor(this, R.color.primary)
                else ContextCompat.getColor(this, R.color.text_primary)
            )
            view.typeface = if (selected) Typeface.DEFAULT_BOLD else Typeface.DEFAULT
        }
    }

    private fun refresh() {
        allWords = store.allWords()
        updateThemeButton()
        updateReminderButton()
        reviewVm.refresh()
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
        val items = ArrayList<ListItem>()
        val positions = LinkedHashMap<String, Int>()
        var lastLetter = ""

        for (w in words.sortedBy { it.en.lowercase(Locale.US) }) {
            val letter = letterOf(w.en)
            if (letter != lastLetter) {
                positions[letter] = items.size
                items.add(ListItem.Header(letter))
                lastLetter = letter
            }
            items.add(ListItem.Entry(w))
        }

        recyclerView.adapter = WordAdapter(
            items,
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
        val empty = words.isEmpty()
        tvEmpty.visibility = if (empty) View.VISIBLE else View.GONE
        recyclerView.visibility = if (empty) View.GONE else View.VISIBLE

        setupIndexBar(positions)

        tvListTitle.text = when (filterMode) {
            "unlearned" -> "未认识的单词 · ${words.size} 个"
            "wrong" -> "错题列表 · ${words.size} 个"
            "fav" -> "生词收藏 · ${words.size} 个"
            else -> "单词列表 · 大学英语四级 · ${words.size} 个"
        }
    }

    /** 取首字母；非 A–Z 归到 # */
    private fun letterOf(en: String): String {
        val c = en.firstOrNull()?.uppercaseChar() ?: '#'
        return if (c in 'A'..'Z') c.toString() else "#"
    }

    // ---------------- 字母索引条 ----------------

    private fun setupIndexBar(positions: Map<String, Int>) {
        indexBar.removeAllViews()
        if (positions.size < 3) {
            indexBar.visibility = View.GONE
            return
        }
        indexBar.visibility = View.VISIBLE
        val letters = positions.keys.toList()

        for (letter in letters) {
            val tv = TextView(this)
            tv.text = letter
            tv.gravity = Gravity.CENTER
            tv.setTextColor(ContextCompat.getColor(this, R.color.c_text_sub))
            tv.textSize = 9f
            tv.setPadding(0, 1, 0, 1)
            indexBar.addView(
                tv,
                LinearLayout.LayoutParams(
                    LinearLayout.LayoutParams.MATCH_PARENT,
                    LinearLayout.LayoutParams.WRAP_CONTENT
                )
            )
        }

        // 按下或滑动都立刻跳到对应分组
        indexBar.setOnTouchListener { _, event ->
            if (event.action == MotionEvent.ACTION_DOWN || event.action == MotionEvent.ACTION_MOVE) {
                val h = indexBar.height
                if (h > 0) {
                    val idx = (event.y / h * letters.size).toInt()
                        .coerceIn(0, letters.size - 1)
                    scrollToLetter(positions[letters[idx]] ?: 0)
                }
            }
            true
        }
    }

    private fun scrollToLetter(position: Int) {
        (recyclerView.layoutManager as? LinearLayoutManager)
            ?.scrollToPositionWithOffset(position, 0)
    }

    private fun toggleFav(word: Word) {
        val nowFav = store.toggleFav(word)
        refresh()
        toast(if (nowFav) "已收藏 ${word.en}" else "已取消收藏 ${word.en}")
    }

    /** 点击单词进入详情页 */
    private fun showDetail(word: Word) {
        startActivity(
            Intent(this, WordDetailActivity::class.java)
                .putExtra(WordDetailActivity.EXTRA_EN, word.en)
                .putExtra(WordDetailActivity.EXTRA_PHONETIC, word.phonetic)
                .putExtra(WordDetailActivity.EXTRA_CN, word.cn)
        )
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

    // ---------------- 每日提醒 ----------------

    private fun updateReminderButton() {
        btnReminder.text = if (ReminderPrefs.isEnabled(this)) {
            val permHint = if (NotificationHelper.hasPermission(this)) "" else "（无权限）"
            "⏰ 每天 ${ReminderPrefs.timeText(this)}$permHint"
        } else {
            "⏰ 开启提醒"
        }
    }

    private fun showReminderDialog() {
        val on = ReminderPrefs.isEnabled(this)
        val state = if (on) "开 · 每天 ${ReminderPrefs.timeText(this)}" else "关"
        val items = arrayOf(
            "开启 · 每天 21:00",
            "开启 · 每天 20:00",
            "开启 · 每天 09:00",
            "自定义时间…",
            "发送测试通知（10 秒后）",
            "关闭提醒"
        )
        AlertDialog.Builder(this)
            .setTitle("每日提醒（当前：$state）")
            .setItems(items) { _, which ->
                when (which) {
                    0 -> enableReminder(21, 0)
                    1 -> enableReminder(20, 0)
                    2 -> enableReminder(9, 0)
                    3 -> showReminderTimePicker()
                    4 -> {
                        ReminderScheduler.scheduleTestIn10Seconds(this)
                        if (NotificationHelper.hasPermission(this)) {
                            toast("10 秒后会弹一条测试通知")
                        } else {
                            toast("已排队，但没有通知权限不会弹出；先开启通知权限")
                        }
                    }
                    5 -> disableReminder()
                }
            }
            .setNegativeButton("取消", null)
            .show()
    }

    private fun showReminderTimePicker() {
        TimePickerDialog(
            this,
            { _, hour, minute -> enableReminder(hour, minute) },
            ReminderPrefs.hour(this),
            ReminderPrefs.minute(this),
            true
        ).show()
    }

    /** 开启提醒：先要通知权限，拿不到也照样保存（降级为纯本地设置） */
    private fun enableReminder(hour: Int, minute: Int) {
        pendingHour = hour
        pendingMinute = minute
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !NotificationHelper.hasPermission(this)
        ) {
            notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        } else {
            saveAndScheduleReminder(hour, minute)
        }
    }

    private fun saveAndScheduleReminder(hour: Int, minute: Int) {
        ReminderPrefs.save(this, true, hour, minute)
        ReminderScheduler.scheduleDaily(this)
        updateReminderButton()
        if (NotificationHelper.hasPermission(this)) {
            toast("已开启：每天 ${String.format("%02d:%02d", hour, minute)} 提醒你背单词")
        } else {
            toast("提醒时间已保存，但没有通知权限，到点不会弹出通知")
        }
    }

    private fun disableReminder() {
        ReminderPrefs.save(this, false, ReminderPrefs.hour(this), ReminderPrefs.minute(this))
        ReminderScheduler.cancel(this)
        updateReminderButton()
        toast("已关闭每日提醒")
    }

    override fun onDestroy() {
        super.onDestroy()
        tts.shutdown()
    }
}
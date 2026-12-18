package com.example.iot_test

import android.content.Context
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.View
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import java.util.Locale

/**
 * 单词测试：
 * 1. 选择题模式：看英文选中文
 * 2. 拼写模式：看中文写英文
 * 答错自动进错题本，答题数据写入看板
 * extra "wrong_only" = true 时只测错题本里的单词
 */
class QuizActivity : AppCompatActivity() {

    private lateinit var store: WordStore
    private lateinit var tts: TtsHelper
    private val reviewStore by lazy { ReviewStore(this) }

    private lateinit var tvProgress: TextView
    private lateinit var tvScore: TextView
    private lateinit var tvWordEn: TextView
    private lateinit var tvWordPhonetic: TextView
    private lateinit var tvFeedback: TextView
    private lateinit var btnSpeak: TextView
    private lateinit var btnNext: TextView
    private lateinit var btnMode: TextView
    private lateinit var layoutSpell: View
    private lateinit var etSpell: EditText
    private lateinit var btnSubmit: TextView
    private lateinit var btnHint: TextView
    private lateinit var tvHint: TextView
    private lateinit var optionViews: List<TextView>

    private var quizWords: List<Word> = emptyList()
    private var index = 0
    private var correctCount = 0
    private var correctIndex = -1
    private var answered = false
    private var wrongOnly = false
    private var favOnly = false
    private var reviewOnly = false
    private var spellMode = false
    private var hintUsed = false

    private val handler = Handler(Looper.getMainLooper())

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_quiz)

        store = WordStore(this)
        tts = TtsHelper(this)
        wrongOnly = intent.getBooleanExtra("wrong_only", false)
        favOnly = intent.getBooleanExtra("fav_only", false)
        reviewOnly = intent.getBooleanExtra("review_only", false)

        tvProgress = findViewById(R.id.tvProgress)
        tvScore = findViewById(R.id.tvScore)
        tvWordEn = findViewById(R.id.tvWordEn)
        tvWordPhonetic = findViewById(R.id.tvWordPhonetic)
        tvFeedback = findViewById(R.id.tvFeedback)
        btnSpeak = findViewById(R.id.btnSpeakQuiz)
        btnNext = findViewById(R.id.btnNext)
        btnMode = findViewById(R.id.btnMode)
        layoutSpell = findViewById(R.id.layoutSpell)
        etSpell = findViewById(R.id.etSpell)
        btnSubmit = findViewById(R.id.btnSubmit)
        btnHint = findViewById(R.id.btnHint)
        tvHint = findViewById(R.id.tvHint)
        optionViews = listOf(
            findViewById(R.id.btnOption1),
            findViewById(R.id.btnOption2),
            findViewById(R.id.btnOption3),
            findViewById(R.id.btnOption4)
        )

        val singleWord = intent.getStringExtra("single_word")
        val source = when {
            singleWord != null -> store.allWords().filter { it.en.equals(singleWord, true) }
            wrongOnly -> store.wrongWords()
            favOnly -> store.favWords()
            reviewOnly -> dueWords()
            else -> store.quizWordsPool()
        }
        if (source.isEmpty() || (singleWord == null && source.size < 2)) {
            val msg = when {
                singleWord != null -> "找不到这个词：$singleWord"
                wrongOnly -> "错题少于 2 个，先去测试攒点错题吧"
                favOnly -> "收藏少于 2 个，先在首页点 ☆ 收藏几个单词"
                reviewOnly -> "今天没有到期要复习的词"
                else -> "词库不足，无法开始测试"
            }
            Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
            finish()
            return
        }
        quizWords = source.shuffled().take(
            if (wrongOnly || favOnly || reviewOnly || singleWord != null) source.size
            else minOf(MAX_QUESTIONS, source.size)
        )

        findViewById<TextView>(R.id.btnBack).setOnClickListener { finish() }
        btnSpeak.setOnClickListener { tts.speak(quizWords.getOrNull(index)?.en ?: "") }
        btnNext.setOnClickListener { nextQuestion() }
        btnSubmit.setOnClickListener { submitSpelling() }
        btnHint.setOnClickListener { showHint() }
        btnMode.setOnClickListener { switchMode() }

        etSpell.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                submitSpelling()
                true
            } else {
                false
            }
        }

        optionViews.forEachIndexed { i, view ->
            view.setOnClickListener { onOptionClick(i) }
        }

        showQuestion()
    }

    /** 艾宾浩斯复习：今天到期要复习的词 */
    private fun dueWords(): List<Word> {
        val dict = store.allWords().associateBy { it.en.lowercase(Locale.US) }
        return reviewStore.dueKeys().mapNotNull { dict[it] }
    }

    /** 在“选择题”和“拼写”之间切换，当前题没作答时才允许 */
    private fun switchMode() {
        if (answered) {
            Toast.makeText(this, "等这道题结束再切换模式", Toast.LENGTH_SHORT).show()
            return
        }
        spellMode = !spellMode
        hideKeyboard()
        showQuestion()
    }

    private fun showQuestion() {
        if (index >= quizWords.size) {
            showResult()
            return
        }
        answered = false
        hintUsed = false
        val word = quizWords[index]
        tvProgress.text = "第 ${index + 1} / ${quizWords.size} 题"
        tvScore.text = "已答对 $correctCount 题"
        btnNext.visibility = View.GONE
        btnMode.text = if (spellMode) "选择题模式" else "拼写模式"

        if (spellMode) {
            showSpellQuestion(word)
        } else {
            showChoiceQuestion(word)
        }
    }

    // ---------------- 选择题模式 ----------------

    private fun showChoiceQuestion(word: Word) {
        layoutSpell.visibility = View.GONE
        btnSpeak.visibility = View.VISIBLE
        tvWordEn.text = word.en
        tvWordPhonetic.text = word.phonetic.ifEmpty { " " }
        tvFeedback.text = when {
            reviewOnly -> "艾宾浩斯复习 · 这些词到期了 · 选择正确的词义"
            wrongOnly -> "错题重练模式 · 选择正确的词义"
            else -> "选择正确的词义"
        }
        tvFeedback.setTextColor(ContextCompat.getColor(this, R.color.c_text_sub))

        val correct = word.cn.ifEmpty { "（暂无释义）" }
        val pool = store.allWords().map { it.cn.ifEmpty { "（暂无释义）" } }
            .filter { it != correct }
            .distinct()
        val optionCount = minOf(4, pool.size + 1)
        val optionTexts = (listOf(correct) + pool.shuffled().take(optionCount - 1)).shuffled()
        correctIndex = optionTexts.indexOf(correct)

        optionViews.forEachIndexed { i, view ->
            if (i < optionCount) {
                view.visibility = View.VISIBLE
                view.isEnabled = true
                view.text = optionTexts[i]
                view.setTextColor(ContextCompat.getColor(this, R.color.text_primary))
                view.setBackgroundResource(R.drawable.bg_option)
            } else {
                view.visibility = View.GONE
            }
        }
    }

    private fun onOptionClick(position: Int) {
        if (answered) return
        answered = true
        optionViews.forEach { it.isEnabled = false }
        val word = quizWords[index]
        val isCorrect = position == correctIndex
        store.recordAnswer(isCorrect)
        // 艾宾浩斯：记住就往后推一个阶段，答错立刻回到第 0 阶段
        reviewStore.recordReview(word.en, isCorrect)

        if (isCorrect) {
            correctCount++
            optionViews[position].setBackgroundResource(R.drawable.bg_option_right)
            optionViews[position].setTextColor(ContextCompat.getColor(this, R.color.c_success))
            tvFeedback.text = "回答正确"
            tvFeedback.setTextColor(ContextCompat.getColor(this, R.color.c_success))
            tts.speak(word.en)
        } else {
            optionViews[position].setBackgroundResource(R.drawable.bg_option_wrong)
            optionViews[position].setTextColor(ContextCompat.getColor(this, R.color.c_danger))
            if (correctIndex in optionViews.indices) {
                optionViews[correctIndex].setBackgroundResource(R.drawable.bg_option_right)
                optionViews[correctIndex].setTextColor(ContextCompat.getColor(this, R.color.c_success))
            }
            store.addWrong(word)
            tvFeedback.text = "回答错误，正确答案：${word.cn}\n已自动加入错题本"
            tvFeedback.setTextColor(ContextCompat.getColor(this, R.color.c_danger))
            tts.speak(word.en)
        }
        tvScore.text = "已答对 $correctCount 题"

        val delay = if (isCorrect) 900L else 1500L
        handler.postDelayed({ nextQuestion() }, delay)
    }

    // ---------------- 拼写模式 ----------------

    private fun showSpellQuestion(word: Word) {
        optionViews.forEach { it.visibility = View.GONE }
        btnSpeak.visibility = View.GONE
        layoutSpell.visibility = View.VISIBLE
        tvWordEn.text = word.cn.ifEmpty { "（暂无释义）" }
        tvWordPhonetic.text = "看中文，写出对应的英文"
        tvFeedback.text = when {
            reviewOnly -> "艾宾浩斯复习 · 这些词到期了 · 根据释义拼写"
            wrongOnly -> "错题重练模式 · 根据释义拼写"
            else -> "根据释义拼写单词"
        }
        tvFeedback.setTextColor(ContextCompat.getColor(this, R.color.c_text_sub))
        etSpell.setText("")
        etSpell.isEnabled = true
        btnSubmit.isEnabled = true
        tvHint.text = ""
        tvHint.visibility = View.GONE
        btnHint.isEnabled = true
        etSpell.requestFocus()
        etSpell.post {
            val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
            imm.showSoftInput(etSpell, InputMethodManager.SHOW_IMPLICIT)
        }
    }

    /** 拼写提示：每题只能看一次，给出首字母与字母数 */
    private fun showHint() {
        if (answered) return
        if (hintUsed) {
            Toast.makeText(this, "本题提示已经用过了", Toast.LENGTH_SHORT).show()
            return
        }
        val answer = quizWords[index].en
        if (answer.isEmpty()) return
        hintUsed = true
        val first = answer.first().uppercaseChar()
        val masked = answer.map { c -> if (c.isLetter()) "_" else c }.joinToString(" ")
        tvHint.text = "首字母 $first · 共 ${answer.count { it.isLetter() }} 个字母\n$masked"
        tvHint.visibility = View.VISIBLE
        btnHint.isEnabled = false
    }

    private fun submitSpelling() {
        if (answered) return
        val word = quizWords[index]
        val input = normalize(etSpell.text?.toString() ?: "")
        if (input.isEmpty()) {
            Toast.makeText(this, "先输入答案再提交", Toast.LENGTH_SHORT).show()
            return
        }
        answered = true
        etSpell.isEnabled = false
        btnSubmit.isEnabled = false
        hideKeyboard()

        val answer = normalize(word.en)
        val isCorrect = input == answer
        store.recordAnswer(isCorrect)
        reviewStore.recordReview(word.en, isCorrect)

        if (isCorrect) {
            correctCount++
            tvFeedback.text = "拼写正确：${word.en}"
            tvFeedback.setTextColor(ContextCompat.getColor(this, R.color.c_success))
            tts.speak(word.en)
            handler.postDelayed({ nextQuestion() }, 900L)
        } else {
            store.addWrong(word)
            tvFeedback.text = "拼写错误，你写的是「${etSpell.text?.toString()?.trim()}」\n正确答案：${word.en}\n已自动加入错题本"
            tvFeedback.setTextColor(ContextCompat.getColor(this, R.color.c_danger))
            tts.speak(word.en)
            handler.postDelayed({ nextQuestion() }, 1800L)
        }
        tvScore.text = "已答对 $correctCount 题"
    }

    /** 忽略大小写、空格、连字符，便于比较 */
    private fun normalize(s: String): String =
        s.trim().lowercase(Locale.US).replace(" ", "").replace("-", "").replace("'", "")

    private fun hideKeyboard() {
        val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        imm.hideSoftInputFromWindow(etSpell.windowToken, 0)
    }

    private fun nextQuestion() {
        index++
        showQuestion()
    }

    private fun showResult() {
        val total = quizWords.size
        val rate = if (total == 0) 0 else Math.round(correctCount * 100f / total)
        val newWrong = store.wrongCount()
        val today = store.todayCount()
        val goal = store.dailyGoal()
        val message = "本次共 $total 题\n答对 $correctCount 题\n正确率 $rate%\n错题本当前共 $newWrong 个单词\n今日进度 $today / $goal\n今日待复习 ${reviewStore.dueCount()} 个"

        AlertDialog.Builder(this)
            .setTitle("测试完成")
            .setMessage(message)
            .setCancelable(false)
            .setPositiveButton("再来一轮") { _, _ ->
                index = 0
                correctCount = 0
                quizWords = quizWords.shuffled()
                showQuestion()
            }
            .setNegativeButton("返回首页") { _, _ -> finish() }
            .show()
    }

    override fun onDestroy() {
        super.onDestroy()
        handler.removeCallbacksAndMessages(null)
        tts.shutdown()
    }

    companion object {
        private const val MAX_QUESTIONS = 10
    }
}

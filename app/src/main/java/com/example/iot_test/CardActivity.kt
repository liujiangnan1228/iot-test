package com.example.iot_test

import android.os.Bundle
import android.view.View
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat

/**
 * 卡片背词：先出英文，点卡片翻面看释义；
 * 点“认识”记入 known_words.json（以后测试不再抽到），点“不认识”自动进错题本。
 * 每张记一次学习次数，计入每日目标与 7 天趋势图。
 */
class CardActivity : AppCompatActivity() {

    private lateinit var store: WordStore
    private lateinit var tts: TtsHelper
    private val reviewStore by lazy { ReviewStore(this) }

    private lateinit var tvCardProgress: TextView
    private lateinit var tvCardSection: TextView
    private lateinit var tvCardWord: TextView
    private lateinit var tvCardPhonetic: TextView
    private lateinit var tvCardCn: TextView
    private lateinit var tvCardTip: TextView
    private lateinit var cardView: View

    private var cards: List<Word> = emptyList()
    private var index = 0
    private var knownCount = 0
    private var unknownCount = 0
    private var flipped = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_card)

        store = WordStore(this)
        tts = TtsHelper(this)

        tvCardProgress = findViewById(R.id.tvCardProgress)
        tvCardSection = findViewById(R.id.tvCardSection)
        tvCardWord = findViewById(R.id.tvCardWord)
        tvCardPhonetic = findViewById(R.id.tvCardPhonetic)
        tvCardCn = findViewById(R.id.tvCardCn)
        tvCardTip = findViewById(R.id.tvCardTip)
        cardView = findViewById(R.id.cardView)

        findViewById<TextView>(R.id.btnCardBack).setOnClickListener { finish() }
        findViewById<TextView>(R.id.btnSpeakCard).setOnClickListener {
            tts.speak(cards.getOrNull(index)?.en ?: "")
        }
        cardView.setOnClickListener { flipCard() }
        findViewById<TextView>(R.id.btnKnown).setOnClickListener { markKnown() }
        findViewById<TextView>(R.id.btnUnknown).setOnClickListener { markUnknown() }

        val pool = store.studyWords()
        if (pool.isEmpty()) {
            Toast.makeText(this, "词库里的单词都背过了，可以去测试或导入新词", Toast.LENGTH_SHORT).show()
            finish()
            return
        }
        cards = pool.shuffled().take(minOf(ROUND_SIZE, pool.size))
        tvCardSection.text = "还没背过的单词 · 本轮到 ${cards.size} 张"
        showCard()
    }

    private fun showCard() {
        if (index >= cards.size) {
            showResult()
            return
        }
        flipped = false
        val word = cards[index]
        tvCardProgress.text = "${index + 1} / ${cards.size}"
        tvCardWord.text = word.en
        tvCardPhonetic.text = word.phonetic.ifEmpty { " " }
        tvCardCn.text = ""
        tvCardCn.visibility = View.GONE
        tvCardTip.visibility = View.VISIBLE
        tvCardTip.text = "点击卡片查看释义"
        resetFlipLook()
    }

    private fun flipCard() {
        if (flipped) return
        flipped = true
        val word = cards[index]
        tvCardCn.text = word.cn.ifEmpty { "（暂无释义）" }
        tvCardCn.visibility = View.VISIBLE
        tvCardTip.visibility = View.GONE
        tvCardWord.setTextColor(ContextCompat.getColor(this, R.color.primary))
        val imm = getSystemService(android.content.Context.INPUT_METHOD_SERVICE)
        (imm as? android.view.inputmethod.InputMethodManager)?.let {
            it.hideSoftInputFromWindow(cardView.windowToken, 0)
        }
        tts.speak(word.en)
    }

    private fun resetFlipLook() {
        tvCardWord.setTextColor(ContextCompat.getColor(this, R.color.c_text))
    }

    private fun markKnown() {
        val word = cards.getOrNull(index) ?: return
        store.markKnown(word)
        store.recordStudy()
        // 艾宾浩斯：认识 → 排进 1 天后的复习（或往后推一个阶段）
        reviewStore.recordReview(word.en, true)
        knownCount++
        nextCard()
    }

    private fun markUnknown() {
        val word = cards.getOrNull(index) ?: return
        store.addWrong(word)
        store.recordStudy()
        // 艾宾浩斯：不认识 → 打回第 0 阶段，今天就得再练
        reviewStore.recordReview(word.en, false)
        unknownCount++
        nextCard()
    }

    private fun nextCard() {
        index++
        showCard()
    }

    private fun showResult() {
        val total = cards.size
        val today = store.todayCount()
        val goal = store.dailyGoal()
        val message = "本轮共 $total 张卡片\n认识 $knownCount 个\n不认识（已进错题本）$unknownCount 个\n\n今日进度 $today / $goal\n已认识累计 ${store.knownCount()} 个"

        AlertDialog.Builder(this)
            .setTitle("这一轮背完了")
            .setMessage(message)
            .setCancelable(false)
            .setPositiveButton("再来一轮") { _, _ ->
                val pool = store.studyWords()
                if (pool.isEmpty()) {
                    Toast.makeText(this, "没有可背的新词了", Toast.LENGTH_SHORT).show()
                    finish()
                } else {
                    cards = pool.shuffled().take(minOf(ROUND_SIZE, pool.size))
                    index = 0
                    knownCount = 0
                    unknownCount = 0
                    tvCardSection.text = "还没背过的单词 · 本轮到 ${cards.size} 张"
                    showCard()
                }
            }
            .setNegativeButton("返回首页") { _, _ -> finish() }
            .show()
    }

    override fun onDestroy() {
        super.onDestroy()
        tts.shutdown()
    }

    companion object {
        private const val ROUND_SIZE = 20
    }
}

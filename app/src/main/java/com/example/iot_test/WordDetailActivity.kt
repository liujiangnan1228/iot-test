package com.example.iot_test

import android.content.Intent
import android.os.Bundle
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat

/**
 * 单词详情页：从首页列表点进来，展示大号单词、音标、释义，
 * 并可直接发音、收藏、标记已认识、用这个词单独测一次。
 */
class WordDetailActivity : AppCompatActivity() {

    private lateinit var store: WordStore
    private lateinit var tts: TtsHelper

    private lateinit var tvWord: TextView
    private lateinit var tvPhonetic: TextView
    private lateinit var tvMeaning: TextView
    private lateinit var tvKnownBadge: TextView
    private lateinit var btnSpeak: TextView
    private lateinit var btnFav: TextView
    private lateinit var btnKnown: TextView

    private lateinit var word: Word

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_word_detail)

        store = WordStore(this)
        tts = TtsHelper(this)

        val en = intent.getStringExtra(EXTRA_EN).orEmpty()
        if (en.isEmpty()) {
            finish()
            return
        }
        word = Word(
            en,
            intent.getStringExtra(EXTRA_PHONETIC).orEmpty(),
            intent.getStringExtra(EXTRA_CN).orEmpty()
        )

        tvWord = findViewById(R.id.tvWord)
        tvPhonetic = findViewById(R.id.tvPhonetic)
        tvMeaning = findViewById(R.id.tvMeaning)
        tvKnownBadge = findViewById(R.id.tvKnownBadge)
        btnSpeak = findViewById(R.id.btnSpeak)
        btnFav = findViewById(R.id.btnFav)
        btnKnown = findViewById(R.id.btnKnown)

        findViewById<TextView>(R.id.btnBack).setOnClickListener { finish() }
        btnSpeak.setOnClickListener { speak() }
        btnFav.setOnClickListener { toggleFav() }
        btnKnown.setOnClickListener { toggleKnown() }
        findViewById<TextView>(R.id.btnQuizThis).setOnClickListener {
            startActivity(
                Intent(this, QuizActivity::class.java)
                    .putExtra("single_word", word.en)
            )
        }

        render()
    }

    override fun onResume() {
        super.onResume()
        if (this::word.isInitialized) render()
    }

    private fun render() {
        tvWord.text = word.en
        tvPhonetic.text = word.phonetic.ifEmpty { "（无音标）" }
        tvMeaning.text = word.cn.ifEmpty { "（暂无释义）" }

        val known = store.isKnown(word.en)
        tvKnownBadge.text = if (known) "已认识" else "未认识"
        btnKnown.text = if (known) "取消「已认识」" else "标记为已认识"

        val fav = store.isFav(word.en)
        btnFav.text = if (fav) "★ 已收藏" else "☆ 收藏"
        btnFav.setTextColor(
            ContextCompat.getColor(
                this,
                if (fav) R.color.c_star else R.color.primary
            )
        )
    }

    private fun speak() {
        if (!tts.isReady()) {
            toast("语音引擎正在初始化，请稍后再点一次")
            return
        }
        tts.speak(word.en)
    }

    private fun toggleFav() {
        val nowFav = store.toggleFav(word)
        render()
        toast(if (nowFav) "已收藏 ${word.en}" else "已取消收藏 ${word.en}")
    }

    private fun toggleKnown() {
        if (store.isKnown(word.en)) {
            store.unmarkKnown(word.en)
            toast("已取消「已认识」")
        } else {
            store.markKnown(word.en)
            toast("已标记为认识")
        }
        render()
    }

    private fun toast(msg: String) {
        Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
    }

    override fun onDestroy() {
        super.onDestroy()
        tts.shutdown()
    }

    companion object {
        const val EXTRA_EN = "en"
        const val EXTRA_PHONETIC = "phonetic"
        const val EXTRA_CN = "cn"
    }
}
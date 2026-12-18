package com.example.iot_test

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView

/**
 * 生词本：集中管理标了 ★ 的单词，可发音、移出、只测这些、清空
 */
class FavoritesActivity : AppCompatActivity() {

    private lateinit var store: WordStore
    private lateinit var tts: TtsHelper
    private lateinit var recyclerView: RecyclerView
    private lateinit var tvCount: TextView
    private lateinit var tvEmpty: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_favorites)

        store = WordStore(this)
        tts = TtsHelper(this)
        recyclerView = findViewById(R.id.recyclerView)
        tvCount = findViewById(R.id.tvCount)
        tvEmpty = findViewById(R.id.tvEmpty)
        recyclerView.layoutManager = LinearLayoutManager(this)

        findViewById<TextView>(R.id.btnBack).setOnClickListener { finish() }
        findViewById<TextView>(R.id.btnQuizFav).setOnClickListener { startQuizFav() }
        findViewById<TextView>(R.id.btnClearFav).setOnClickListener { confirmClear() }

        load()
    }

    private fun load() {
        val words = store.favWords()
        val items = words.map { ListItem.Entry(it) }
        recyclerView.adapter = WordAdapter(
            items,
            { true },
            { w -> speak(w) },
            { w -> removeFav(w) },
            { w -> showDetail(w) }
        )
        tvCount.text = "共 ${words.size} 个"
        val empty = words.isEmpty()
        tvEmpty.visibility = if (empty) View.VISIBLE else View.GONE
        recyclerView.visibility = if (empty) View.GONE else View.VISIBLE
    }

    private fun speak(word: Word) {
        if (!tts.isReady()) {
            Toast.makeText(this, "语音引擎正在初始化，请稍后再点一次", Toast.LENGTH_SHORT).show()
            return
        }
        tts.speak(word.en)
    }

    private fun removeFav(word: Word) {
        store.toggleFav(word)
        Toast.makeText(this, "已从生词本移出 ${word.en}", Toast.LENGTH_SHORT).show()
        load()
    }

    private fun showDetail(word: Word) {
        AlertDialog.Builder(this)
            .setTitle(word.en)
            .setMessage(
                "${word.phonetic.ifEmpty { "（无音标）" }}\n\n${word.cn.ifEmpty { "（暂无释义）" }}\n\n" +
                    "已认识：${if (store.isKnown(word.en)) "是" else "否"}"
            )
            .setPositiveButton("发音") { _, _ -> speak(word) }
            .setNeutralButton("移出生词本") { _, _ -> removeFav(word) }
            .setNegativeButton("关闭", null)
            .show()
    }

    private fun startQuizFav() {
        if (store.favCount() < 2) {
            Toast.makeText(this, "生词少于 2 个，先去首页多收藏几个", Toast.LENGTH_SHORT).show()
            return
        }
        startActivity(Intent(this, QuizActivity::class.java).putExtra("fav_only", true))
    }

    private fun confirmClear() {
        if (store.favCount() == 0) {
            Toast.makeText(this, "生词本已经是空的", Toast.LENGTH_SHORT).show()
            return
        }
        AlertDialog.Builder(this)
            .setTitle("清空生词本")
            .setMessage("确定把所有收藏的单词都移出吗？此操作不可撤销。")
            .setNegativeButton("取消", null)
            .setPositiveButton("清空") { _, _ ->
                store.clearFav()
                load()
            }
            .show()
    }

    override fun onResume() {
        super.onResume()
        load()
    }

    override fun onDestroy() {
        super.onDestroy()
        tts.shutdown()
    }
}
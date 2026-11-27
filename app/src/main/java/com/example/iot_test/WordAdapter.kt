package com.example.iot_test

import android.graphics.Color
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView

/**
 * 单词列表适配器（首页，支持收藏星标与点击查看详情）
 */
class WordAdapter(
    private val list: List<Word>,
    private val isFav: (Word) -> Boolean,
    private val onSpeakClick: (Word) -> Unit,
    private val onFavClick: (Word) -> Unit,
    private val onItemClick: (Word) -> Unit
) : RecyclerView.Adapter<WordAdapter.WordViewHolder>() {

    inner class WordViewHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val tvEn: TextView = itemView.findViewById(R.id.tvEn)
        private val tvPhonetic: TextView = itemView.findViewById(R.id.tvPhonetic)
        private val tvCn: TextView = itemView.findViewById(R.id.tvCn)
        private val btnSpeak: TextView = itemView.findViewById(R.id.btnSpeak)
        private val tvFav: TextView = itemView.findViewById(R.id.tvFav)

        fun bind(word: Word) {
            tvEn.text = word.en
            tvPhonetic.text = word.phonetic.ifEmpty { "—" }
            tvCn.text = word.cn.ifEmpty { "（暂无释义）" }

            val fav = isFav(word)
            tvFav.text = if (fav) "★" else "☆"
            tvFav.setTextColor(Color.parseColor(if (fav) "#F0A500" else "#B9C0CC"))

            tvFav.setOnClickListener { onFavClick(word) }
            btnSpeak.setOnClickListener { onSpeakClick(word) }
            itemView.setOnClickListener { onItemClick(word) }
        }
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): WordViewHolder {
        val view = LayoutInflater.from(parent.context).inflate(R.layout.item_word, parent, false)
        return WordViewHolder(view)
    }

    override fun onBindViewHolder(holder: WordViewHolder, position: Int) {
        holder.bind(list[position])
    }

    override fun getItemCount(): Int = list.size
}

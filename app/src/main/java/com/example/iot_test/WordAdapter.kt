package com.example.iot_test

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView

/** 列表条目：字母分组标题 或 单词 */
sealed class ListItem {
    data class Header(val letter: String) : ListItem()
    data class Entry(val word: Word) : ListItem()
}

/**
 * 单词列表适配器（首页）：
 * 支持字母分组标题、收藏星标、点击查看详情
 */
class WordAdapter(
    private val items: List<ListItem>,
    private val isFav: (Word) -> Boolean,
    private val onSpeakClick: (Word) -> Unit,
    private val onFavClick: (Word) -> Unit,
    private val onItemClick: (Word) -> Unit
) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

    companion object {
        private const val TYPE_HEADER = 0
        private const val TYPE_WORD = 1
    }

    inner class HeaderHolder(itemView: View) : RecyclerView.ViewHolder(itemView) {
        private val tvLetter: TextView = itemView.findViewById(R.id.tvLetter)
        fun bind(letter: String) {
            tvLetter.text = letter
        }
    }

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
            tvFav.setTextColor(
                ContextCompat.getColor(
                    itemView.context,
                    if (fav) R.color.c_star else R.color.c_star_off
                )
            )

            tvFav.setOnClickListener { onFavClick(word) }
            btnSpeak.setOnClickListener { onSpeakClick(word) }
            itemView.setOnClickListener { onItemClick(word) }
        }
    }

    override fun getItemViewType(position: Int): Int =
        if (items[position] is ListItem.Header) TYPE_HEADER else TYPE_WORD

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        val inflater = LayoutInflater.from(parent.context)
        return if (viewType == TYPE_HEADER) {
            HeaderHolder(inflater.inflate(R.layout.item_letter_header, parent, false))
        } else {
            WordViewHolder(inflater.inflate(R.layout.item_word, parent, false))
        }
    }

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        when (val item = items[position]) {
            is ListItem.Header -> (holder as HeaderHolder).bind(item.letter)
            is ListItem.Entry -> (holder as WordViewHolder).bind(item.word)
        }
    }

    override fun getItemCount(): Int = items.size
}
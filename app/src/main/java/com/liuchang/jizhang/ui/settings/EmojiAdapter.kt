package com.liuchang.jizhang.ui.settings

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.liuchang.jizhang.R

/** 分类编辑弹窗里的 emoji 选择网格 */
class EmojiAdapter(
    private val emojis: List<String>,
    private val onEmojiClick: (String) -> Unit
) : RecyclerView.Adapter<EmojiAdapter.VH>() {

    private var selected: String? = emojis.firstOrNull()

    fun setSelected(emoji: String) {
        selected = emoji
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH =
        VH(LayoutInflater.from(parent.context).inflate(R.layout.item_emoji, parent, false))

    override fun getItemCount(): Int = emojis.size

    override fun onBindViewHolder(holder: VH, position: Int) {
        val emoji = emojis[position]
        holder.text.text = emoji
        holder.text.isSelected = emoji == selected
        holder.text.setOnClickListener {
            setSelected(emoji)
            onEmojiClick(emoji)
        }
    }

    class VH(view: View) : RecyclerView.ViewHolder(view) {
        val text: TextView = view.findViewById(R.id.emoji_text)
    }
}

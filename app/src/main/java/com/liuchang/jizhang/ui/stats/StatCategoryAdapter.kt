package com.liuchang.jizhang.ui.stats

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.liuchang.jizhang.R
import com.liuchang.jizhang.util.MoneyFormatter

/** 饼图下方分类明细行 */
data class StatCategoryRow(
    val name: String,
    val icon: String,
    val totalCents: Long,
    val percent: Float,
    val color: Int
)

class StatCategoryAdapter : RecyclerView.Adapter<StatCategoryAdapter.VH>() {

    private val items = mutableListOf<StatCategoryRow>()

    fun submitList(newItems: List<StatCategoryRow>) {
        items.clear()
        items.addAll(newItems)
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH =
        VH(LayoutInflater.from(parent.context).inflate(R.layout.item_stat_category, parent, false))

    override fun getItemCount(): Int = items.size

    override fun onBindViewHolder(holder: VH, position: Int) {
        val row = items[position]
        holder.dot.background.setTint(row.color)
        holder.icon.text = row.icon
        holder.name.text = row.name
        holder.amount.text = "¥" + MoneyFormatter.format(row.totalCents)
        holder.percent.text = String.format("%.1f%%", row.percent)
    }

    class VH(view: View) : RecyclerView.ViewHolder(view) {
        val dot: View = view.findViewById(R.id.color_dot)
        val icon: TextView = view.findViewById(R.id.category_icon)
        val name: TextView = view.findViewById(R.id.category_name)
        val amount: TextView = view.findViewById(R.id.category_amount)
        val percent: TextView = view.findViewById(R.id.category_percent)
    }
}

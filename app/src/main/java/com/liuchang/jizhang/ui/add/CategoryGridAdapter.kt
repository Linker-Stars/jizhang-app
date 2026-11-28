package com.liuchang.jizhang.ui.add

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import com.liuchang.jizhang.R
import com.liuchang.jizhang.data.db.CategoryEntity

/** 记账页分类网格（单选高亮） */
class CategoryGridAdapter(
    private val onCategoryClick: (CategoryEntity) -> Unit
) : RecyclerView.Adapter<CategoryGridAdapter.VH>() {

    private val items = mutableListOf<CategoryEntity>()
    private var selectedId: Long? = null

    fun submitList(newItems: List<CategoryEntity>) {
        items.clear()
        items.addAll(newItems)
        notifyDataSetChanged()
    }

    fun setSelected(id: Long?) {
        selectedId = id
        notifyDataSetChanged()
    }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH =
        VH(LayoutInflater.from(parent.context).inflate(R.layout.item_category_icon, parent, false))

    override fun getItemCount(): Int = items.size

    override fun onBindViewHolder(holder: VH, position: Int) {
        val cat = items[position]
        holder.icon.text = cat.icon
        holder.name.text = cat.name
        holder.itemView.isSelected = cat.id == selectedId
        holder.itemView.setOnClickListener {
            setSelected(cat.id)
            onCategoryClick(cat)
        }
    }

    class VH(view: View) : RecyclerView.ViewHolder(view) {
        val icon: TextView = view.findViewById(R.id.category_icon)
        val name: TextView = view.findViewById(R.id.category_name)
    }
}

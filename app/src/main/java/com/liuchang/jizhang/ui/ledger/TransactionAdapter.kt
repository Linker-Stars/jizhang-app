package com.liuchang.jizhang.ui.ledger

import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.recyclerview.widget.RecyclerView
import com.liuchang.jizhang.R
import com.liuchang.jizhang.data.Tx
import com.liuchang.jizhang.data.db.TransactionEntity
import com.liuchang.jizhang.util.DateUtils
import com.liuchang.jizhang.util.MoneyFormatter

/** 明细列表条目：日期头 + 账单行 */
sealed class LedgerItem {
    data class Header(val day: Long, val expense: Long, val income: Long) : LedgerItem()
    data class Row(val tx: TransactionEntity, val categoryName: String, val icon: String) : LedgerItem()
}

class TransactionAdapter(
    private val onRowClick: (TransactionEntity, String) -> Unit
) : RecyclerView.Adapter<RecyclerView.ViewHolder>() {

    private val items = mutableListOf<LedgerItem>()

    fun submitList(newItems: List<LedgerItem>) {
        items.clear()
        items.addAll(newItems)
        notifyDataSetChanged()
    }

    override fun getItemViewType(position: Int): Int =
        if (items[position] is LedgerItem.Header) TYPE_HEADER else TYPE_ROW

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): RecyclerView.ViewHolder {
        val inflater = LayoutInflater.from(parent.context)
        return if (viewType == TYPE_HEADER) {
            HeaderVH(inflater.inflate(R.layout.item_day_header, parent, false))
        } else {
            RowVH(inflater.inflate(R.layout.item_transaction, parent, false))
        }
    }

    override fun getItemCount(): Int = items.size

    override fun onBindViewHolder(holder: RecyclerView.ViewHolder, position: Int) {
        when (val item = items[position]) {
            is LedgerItem.Header -> (holder as HeaderVH).bind(item)
            is LedgerItem.Row -> (holder as RowVH).bind(item)
        }
    }

    class HeaderVH(view: View) : RecyclerView.ViewHolder(view) {
        private val dayLabel: TextView = view.findViewById(R.id.day_label)
        private val dayExpense: TextView = view.findViewById(R.id.day_expense)
        private val dayIncome: TextView = view.findViewById(R.id.day_income)

        fun bind(item: LedgerItem.Header) {
            dayLabel.text = DateUtils.formatDay(item.day)
            dayExpense.text = "支 ¥" + MoneyFormatter.format(item.expense)
            dayExpense.visibility = if (item.expense > 0) View.VISIBLE else View.GONE
            dayIncome.text = "收 ¥" + MoneyFormatter.format(item.income)
            dayIncome.visibility = if (item.income > 0) View.VISIBLE else View.GONE
        }
    }

    inner class RowVH(view: View) : RecyclerView.ViewHolder(view) {
        private val icon: TextView = view.findViewById(R.id.category_icon)
        private val name: TextView = view.findViewById(R.id.category_name)
        private val note: TextView = view.findViewById(R.id.note)
        private val amount: TextView = view.findViewById(R.id.amount)

        fun bind(item: LedgerItem.Row) {
            icon.text = item.icon
            name.text = item.categoryName
            note.text = item.tx.note
            note.visibility = if (item.tx.note.isBlank()) View.GONE else View.VISIBLE
            amount.text = MoneyFormatter.formatSigned(item.tx.amountCents, item.tx.type)
            amount.setTextColor(
                ContextCompat.getColor(
                    itemView.context,
                    if (item.tx.type == Tx.EXPENSE) R.color.expense else R.color.income
                )
            )
            itemView.setOnClickListener { onRowClick(item.tx, item.categoryName) }
        }
    }

    companion object {
        private const val TYPE_HEADER = 0
        private const val TYPE_ROW = 1
    }
}

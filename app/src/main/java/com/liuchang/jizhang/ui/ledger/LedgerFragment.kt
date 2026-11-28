package com.liuchang.jizhang.ui.ledger

import android.os.Bundle
import android.text.SpannableStringBuilder
import android.text.style.ForegroundColorSpan
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.liuchang.jizhang.MainActivity
import com.liuchang.jizhang.R
import com.liuchang.jizhang.data.Tx
import com.liuchang.jizhang.data.db.CategoryEntity
import com.liuchang.jizhang.data.db.TransactionEntity
import com.liuchang.jizhang.repo
import com.liuchang.jizhang.util.DateUtils
import com.liuchang.jizhang.util.MoneyFormatter
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import java.util.Calendar

class LedgerFragment : Fragment() {

    private var monthEpoch = System.currentTimeMillis()
    private var collectJob: Job? = null
    private val adapter = TransactionAdapter { tx, categoryName -> confirmDelete(tx, categoryName) }

    private lateinit var monthLabel: TextView
    private lateinit var summaryText: TextView
    private lateinit var emptyText: TextView

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View =
        inflater.inflate(R.layout.fragment_ledger, container, false)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        monthLabel = view.findViewById(R.id.month_label)
        summaryText = view.findViewById(R.id.month_summary)
        emptyText = view.findViewById(R.id.empty_text)
        val recycler: RecyclerView = view.findViewById(R.id.recycler)
        recycler.layoutManager = LinearLayoutManager(requireContext())
        recycler.adapter = adapter

        view.findViewById<ImageView>(R.id.btn_prev_month).setOnClickListener { shiftMonth(-1) }
        view.findViewById<ImageView>(R.id.btn_next_month).setOnClickListener { shiftMonth(1) }
        view.findViewById<View>(R.id.fab_add).setOnClickListener { (activity as? MainActivity)?.goToAdd() }

        renderMonthLabel()
        startCollecting()
    }

    private fun shiftMonth(delta: Int) {
        monthEpoch = DateUtils.shiftMonth(monthEpoch, delta)
        renderMonthLabel()
        startCollecting()
    }

    private fun renderMonthLabel() {
        val cal = Calendar.getInstance().apply { timeInMillis = monthEpoch }
        monthLabel.text = getString(R.string.stats_range, cal.get(Calendar.YEAR), cal.get(Calendar.MONTH) + 1)
    }

    private fun startCollecting() {
        collectJob?.cancel()
        val (start, end) = DateUtils.monthRange(monthEpoch)
        collectJob = viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                combine(
                    repo.observeTransactions(start, end),
                    repo.observeAllCategories(Tx.EXPENSE),
                    repo.observeAllCategories(Tx.INCOME)
                ) { txs, expenseCats, incomeCats -> Triple(txs, expenseCats, incomeCats) }
                    .collect { (txs, expenseCats, incomeCats) ->
                        val catMap = (expenseCats + incomeCats).associateBy { it.id }
                        adapter.submitList(buildItems(txs, catMap))
                        renderSummary(txs)
                        emptyText.isVisible = txs.isEmpty()
                    }
            }
        }
    }

    /** 按日分组（列表已按时间降序），每日一个 Header + 若干 Row */
    private fun buildItems(txs: List<TransactionEntity>, catMap: Map<Long, CategoryEntity>): List<LedgerItem> {
        val result = mutableListOf<LedgerItem>()
        var dayExpense = 0L
        var dayIncome = 0L
        val dayRows = mutableListOf<TransactionEntity>()

        fun flush() {
            if (dayRows.isNotEmpty()) {
                result.add(LedgerItem.Header(dayRows.first().date, dayExpense, dayIncome))
                dayRows.forEach { tx ->
                    val cat = catMap[tx.categoryId]
                    result.add(LedgerItem.Row(tx, cat?.name ?: "?", cat?.icon ?: "📦"))
                }
            }
        }

        for (tx in txs) {
            if (dayRows.isNotEmpty() && !DateUtils.isSameDay(tx.date, dayRows.first().date)) {
                flush()
                dayRows.clear()
                dayExpense = 0
                dayIncome = 0
            }
            dayRows.add(tx)
            if (tx.type == Tx.EXPENSE) dayExpense += tx.amountCents else dayIncome += tx.amountCents
        }
        flush()
        return result
    }

    private fun renderSummary(txs: List<TransactionEntity>) {
        val expense = txs.filter { it.type == Tx.EXPENSE }.sumOf { it.amountCents }
        val income = txs.filter { it.type == Tx.INCOME }.sumOf { it.amountCents }
        val expenseColor = ContextCompat.getColor(requireContext(), R.color.expense)
        val incomeColor = ContextCompat.getColor(requireContext(), R.color.income)
        summaryText.text = SpannableStringBuilder().apply {
            append("支出 ")
            val eStart = length
            append("¥").append(MoneyFormatter.format(expense))
            setSpan(ForegroundColorSpan(expenseColor), eStart, length, SpannableStringBuilder.SPAN_EXCLUSIVE_EXCLUSIVE)
            append("　收入 ")
            val iStart = length
            append("¥").append(MoneyFormatter.format(income))
            setSpan(ForegroundColorSpan(incomeColor), iStart, length, SpannableStringBuilder.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
    }

    private fun confirmDelete(tx: TransactionEntity, categoryName: String) {
        MaterialAlertDialogBuilder(requireContext())
            .setTitle(R.string.delete_transaction_title)
            .setMessage(
                getString(
                    R.string.delete_transaction_msg,
                    categoryName,
                    MoneyFormatter.formatSigned(tx.amountCents, tx.type)
                )
            )
            .setNegativeButton(R.string.cancel, null)
            .setPositiveButton(R.string.delete) { _, _ ->
                viewLifecycleOwner.lifecycleScope.launch {
                    repo.deleteTransaction(tx.id)
                    Toast.makeText(requireContext(), R.string.deleted, Toast.LENGTH_SHORT).show()
                }
            }
            .show()
    }
}

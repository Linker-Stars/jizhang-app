package com.liuchang.jizhang.ui.add

import android.content.Context
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.InputMethodManager
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.button.MaterialButtonToggleGroup
import com.google.android.material.datepicker.MaterialDatePicker
import com.liuchang.jizhang.MainActivity
import com.liuchang.jizhang.R
import com.liuchang.jizhang.data.Tx
import com.liuchang.jizhang.repo
import com.liuchang.jizhang.util.DateUtils
import com.liuchang.jizhang.util.MoneyFormatter
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

class AddTransactionFragment : Fragment() {

    private var currentType = Tx.EXPENSE
    private var selectedCategoryId: Long? = null
    private var dateMillis = System.currentTimeMillis()
    private var categoryJob: Job? = null

    /** 内置键盘输入的金额缓冲区（未格式化，如 "12.5"） */
    private val amountBuffer = StringBuilder()

    private lateinit var amountDisplay: TextView
    private lateinit var noteInput: EditText
    private lateinit var dateText: TextView
    private lateinit var keypadContainer: View
    private lateinit var gridAdapter: CategoryGridAdapter

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View =
        inflater.inflate(R.layout.fragment_add, container, false)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        amountDisplay = view.findViewById(R.id.amount_display)
        noteInput = view.findViewById(R.id.note_input)
        dateText = view.findViewById(R.id.date_text)
        keypadContainer = view.findViewById(R.id.keypad_container)

        val grid: RecyclerView = view.findViewById(R.id.category_grid)
        gridAdapter = CategoryGridAdapter { cat ->
            selectedCategoryId = cat.id
        }
        grid.layoutManager = GridLayoutManager(requireContext(), 4)
        grid.adapter = gridAdapter

        val toggle: MaterialButtonToggleGroup = view.findViewById(R.id.type_toggle)
        toggle.addOnButtonCheckedListener { _, checkedId, isChecked ->
            if (!isChecked) return@addOnButtonCheckedListener
            currentType = if (checkedId == R.id.btn_income) Tx.INCOME else Tx.EXPENSE
            selectedCategoryId = null
            renderAmount()
            observeCategories()
        }

        view.findViewById<View>(R.id.date_row).setOnClickListener {
            dismissNoteInput()
            showDatePicker()
        }
        view.findViewById<View>(R.id.btn_save).setOnClickListener { save() }

        setupKeypad(view)

        // 备注框：获得焦点时才弹系统键盘，同时收起内置键盘腾出空间
        noteInput.setOnFocusChangeListener { _, hasFocus ->
            keypadContainer.isVisible = !hasFocus
            if (hasFocus) hideKeyboard()
        }
        noteInput.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_DONE) {
                dismissNoteInput()
                true
            } else {
                false
            }
        }

        updateDateText()
        observeCategories()
        renderAmount()
    }

    // ---------- 内置数字键盘 ----------

    private fun setupKeypad(root: View) {
        val digitIds = mapOf(
            R.id.key_0 to '0', R.id.key_1 to '1', R.id.key_2 to '2', R.id.key_3 to '3',
            R.id.key_4 to '4', R.id.key_5 to '5', R.id.key_6 to '6', R.id.key_7 to '7',
            R.id.key_8 to '8', R.id.key_9 to '9'
        )
        digitIds.forEach { (id, digit) ->
            root.findViewById<View>(id).setOnClickListener {
                dismissNoteInput()
                appendDigit(digit)
            }
        }
        root.findViewById<View>(R.id.key_dot).setOnClickListener {
            dismissNoteInput()
            appendDot()
        }
        root.findViewById<View>(R.id.key_back).setOnClickListener {
            dismissNoteInput()
            backspace()
        }
    }

    private fun appendDigit(digit: Char) {
        // 最多 9 位整数、2 位小数；避免 "00"/"01"
        if (amountBuffer.length >= MAX_INPUT_LENGTH) return
        val dotIndex = amountBuffer.indexOf(".")
        if (dotIndex >= 0) {
            if (amountBuffer.length - dotIndex - 1 >= 2) return   // 小数已满 2 位
        } else if (amountBuffer.toString() == "0") {
            amountBuffer.setLength(0)                             // "0" 后输数字，替换掉前导 0
        }
        amountBuffer.append(digit)
        renderAmount()
    }

    private fun appendDot() {
        if (amountBuffer.contains(".")) return
        if (amountBuffer.isEmpty()) amountBuffer.append('0')
        amountBuffer.append('.')
        renderAmount()
    }

    private fun backspace() {
        if (amountBuffer.isNotEmpty()) {
            amountBuffer.deleteCharAt(amountBuffer.length - 1)
            renderAmount()
        }
    }

    private fun renderAmount() {
        if (amountBuffer.isEmpty()) {
            amountDisplay.text = getString(R.string.amount_hint)   // "0.00"
            amountDisplay.setTextColor(ContextCompat.getColor(requireContext(), R.color.text_secondary))
        } else {
            amountDisplay.text = amountBuffer.toString()
            amountDisplay.setTextColor(
                ContextCompat.getColor(
                    requireContext(),
                    if (currentType == Tx.EXPENSE) R.color.expense else R.color.income
                )
            )
        }
    }

    // ---------- 备注 / 键盘 ----------

    /** 收起系统键盘并把焦点还给非输入控件，同时恢复内置键盘 */
    private fun dismissNoteInput() {
        if (::noteInput.isInitialized && noteInput.hasFocus()) {
            noteInput.clearFocus()
            hideKeyboard()
        }
    }

    private fun hideKeyboard() {
        val activity = activity ?: return
        val focus = activity.currentFocus ?: return
        val imm = activity.getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        imm.hideSoftInputFromWindow(focus.windowToken, 0)
    }

    /** Tab 切走时立即收起系统键盘，避免键盘残留到其他页面 */
    override fun onHiddenChanged(hidden: Boolean) {
        super.onHiddenChanged(hidden)
        if (hidden && ::noteInput.isInitialized) {
            noteInput.clearFocus()
            hideKeyboard()
        }
        if (!hidden && ::keypadContainer.isInitialized) {
            keypadContainer.isVisible = true
        }
    }

    // ---------- 分类 / 日期 ----------

    private fun observeCategories() {
        categoryJob?.cancel()
        categoryJob = viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                repo.observeActiveCategories(currentType).collect { cats ->
                    gridAdapter.submitList(cats)
                    // 默认选中第一个分类；选中的分类已不存在（停用/切换类型）则回退到第一个
                    val selected = if (selectedCategoryId == null || cats.none { it.id == selectedCategoryId }) {
                        cats.firstOrNull()?.id
                    } else {
                        selectedCategoryId
                    }
                    if (selected != selectedCategoryId) {
                        selectedCategoryId = selected
                        gridAdapter.setSelected(selected)
                    }
                }
            }
        }
    }

    private fun updateDateText() {
        dateText.text = DateUtils.formatFull(dateMillis)
    }

    private fun showDatePicker() {
        val picker = MaterialDatePicker.Builder.datePicker()
            .setTitleText(R.string.pick_date)
            .setSelection(DateUtils.localMidnightToUtc(dateMillis))
            .build()
        picker.addOnPositiveButtonClickListener { utcMillis ->
            // MaterialDatePicker 返回 UTC 零点，转本地时区并带上当前时刻
            dateMillis = DateUtils.withCurrentClockTime(DateUtils.utcMidnightToLocal(utcMillis))
            updateDateText()
        }
        picker.show(childFragmentManager, "date_picker")
    }

    // ---------- 保存 ----------

    private fun save() {
        dismissNoteInput()
        val input = amountBuffer.toString().trim()
        if (input.isEmpty()) {
            Toast.makeText(requireContext(), R.string.amount_empty, Toast.LENGTH_SHORT).show()
            return
        }
        val cents = MoneyFormatter.parseYuanToCents(input)
        if (cents == null) {
            Toast.makeText(requireContext(), R.string.amount_invalid, Toast.LENGTH_SHORT).show()
            return
        }
        val categoryId = selectedCategoryId
        if (categoryId == null) {
            Toast.makeText(requireContext(), R.string.category_required, Toast.LENGTH_SHORT).show()
            return
        }
        val note = noteInput.text.toString().trim()
        viewLifecycleOwner.lifecycleScope.launch {
            try {
                repo.addTransaction(currentType, cents, categoryId, note, dateMillis)
                Toast.makeText(requireContext(), R.string.saved, Toast.LENGTH_SHORT).show()
                // 重置表单：金额、备注清空，日期回到现在
                amountBuffer.setLength(0)
                renderAmount()
                noteInput.text.clear()
                dateMillis = System.currentTimeMillis()
                updateDateText()
                (activity as? MainActivity)?.goToLedger()
            } catch (e: Exception) {
                Toast.makeText(requireContext(), R.string.save_failed, Toast.LENGTH_SHORT).show()
            }
        }
    }

    companion object {
        private const val MAX_INPUT_LENGTH = 12
    }
}

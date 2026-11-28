package com.liuchang.jizhang.ui.settings

import android.os.Bundle
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.widget.EditText
import android.widget.ImageView
import android.widget.TextView
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.recyclerview.widget.GridLayoutManager
import androidx.recyclerview.widget.ItemTouchHelper
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.tabs.TabLayout
import com.liuchang.jizhang.R
import com.liuchang.jizhang.data.Tx
import com.liuchang.jizhang.data.db.CategoryEntity
import com.liuchang.jizhang.data.repo.CategoryDeleteResult
import com.liuchang.jizhang.repo
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.util.Collections

class CategoryManageFragment : Fragment() {

    private var currentType = Tx.EXPENSE
    private var collectJob: Job? = null
    private lateinit var adapter: CategoryManageAdapter
    private lateinit var emptyText: TextView

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View =
        inflater.inflate(R.layout.fragment_category_manage, container, false)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        emptyText = view.findViewById(R.id.empty_text)
        view.findViewById<ImageView>(R.id.btn_back).setOnClickListener {
            childFragmentManager.popBackStack()
        }
        view.findViewById<View>(R.id.fab_new).setOnClickListener { showEditDialog(null) }

        val recycler: RecyclerView = view.findViewById(R.id.recycler)
        adapter = CategoryManageAdapter(
            onRowClick = { showEditDialog(it) },
            onDeleteClick = { confirmDelete(it) },
            onActivateClick = { activate(it) }
        )
        recycler.layoutManager = LinearLayoutManager(requireContext())
        recycler.adapter = adapter

        // 拖动排序：仅启用分类可拖动（停用分类固定在底部）
        val touchHelper = ItemTouchHelper(object : ItemTouchHelper.SimpleCallback(
            ItemTouchHelper.UP or ItemTouchHelper.DOWN, 0
        ) {
            override fun onMove(
                recyclerView: RecyclerView,
                viewHolder: RecyclerView.ViewHolder,
                target: RecyclerView.ViewHolder
            ): Boolean {
                val from = viewHolder.bindingAdapterPosition
                val to = target.bindingAdapterPosition
                if (from == RecyclerView.NO_POSITION || to == RecyclerView.NO_POSITION) return false
                if (!adapter.canMove(from, to)) return false
                adapter.moveItem(from, to)
                return true
            }

            override fun onSwiped(viewHolder: RecyclerView.ViewHolder, direction: Int) = Unit

            override fun isLongPressDragEnabled(): Boolean = false

            // 松手后把新顺序写回数据库
            override fun clearView(recyclerView: RecyclerView, viewHolder: RecyclerView.ViewHolder) {
                super.clearView(recyclerView, viewHolder)
                val orderedIds = adapter.activeIdsInOrder()
                if (orderedIds.size > 1) {
                    viewLifecycleOwner.lifecycleScope.launch { repo.reorderCategories(orderedIds) }
                }
            }
        })
        touchHelper.attachToRecyclerView(recycler)
        adapter.onStartDrag = { touchHelper.startDrag(it) }

        val tabs: TabLayout = view.findViewById(R.id.type_tabs)
        tabs.addTab(tabs.newTab().setText(R.string.expense))
        tabs.addTab(tabs.newTab().setText(R.string.income))
        tabs.addOnTabSelectedListener(object : TabLayout.OnTabSelectedListener {
            override fun onTabSelected(tab: TabLayout.Tab) {
                currentType = if (tab.position == 1) Tx.INCOME else Tx.EXPENSE
                observeCategories()
            }

            override fun onTabUnselected(tab: TabLayout.Tab) = Unit
            override fun onTabReselected(tab: TabLayout.Tab) = Unit
        })

        observeCategories()
    }

    private fun observeCategories() {
        collectJob?.cancel()
        collectJob = viewLifecycleOwner.lifecycleScope.launch {
            viewLifecycleOwner.repeatOnLifecycle(Lifecycle.State.STARTED) {
                repo.observeAllCategories(currentType).collect { cats ->
                    adapter.submitList(cats)
                    emptyText.isVisible = cats.isEmpty()
                }
            }
        }
    }

    private fun activate(category: CategoryEntity) {
        viewLifecycleOwner.lifecycleScope.launch {
            repo.activateCategory(category)
            Toast.makeText(requireContext(), R.string.activate_category, Toast.LENGTH_SHORT).show()
        }
    }

    /** 删除三层保护：有账单 → 停用；无账单 → 真删；FK RESTRICT 兜底 */
    private fun confirmDelete(category: CategoryEntity) {
        viewLifecycleOwner.lifecycleScope.launch {
            val count = repo.categoryTransactionCount(category.id)
            val message =
                if (count > 0) getString(R.string.delete_category_in_use, count)
                else getString(R.string.delete_category_empty)
            MaterialAlertDialogBuilder(requireContext())
                .setTitle(getString(R.string.delete_category_title, category.name))
                .setMessage(message)
                .setNegativeButton(R.string.cancel, null)
                .setPositiveButton(R.string.delete) { _, _ ->
                    viewLifecycleOwner.lifecycleScope.launch {
                        val result = repo.deleteCategory(category)
                        Toast.makeText(
                            requireContext(),
                            if (result == CategoryDeleteResult.DEACTIVATED) R.string.category_disabled
                            else R.string.deleted,
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                }
                .show()
        }
    }

    private fun showEditDialog(category: CategoryEntity?) {
        val dialogView = layoutInflater.inflate(R.layout.dialog_category_edit, null)
        val nameInput = dialogView.findViewById<EditText>(R.id.name_input)
        val emojiGrid = dialogView.findViewById<RecyclerView>(R.id.emoji_grid)
        var selectedEmoji = category?.icon ?: EMOJIS.first()
        val emojiAdapter = EmojiAdapter(EMOJIS) { selectedEmoji = it }
        emojiGrid.layoutManager = GridLayoutManager(requireContext(), 6)
        emojiGrid.adapter = emojiAdapter
        if (category != null) {
            nameInput.setText(category.name)
            emojiAdapter.setSelected(category.icon)
        }

        MaterialAlertDialogBuilder(requireContext())
            .setTitle(if (category == null) R.string.new_category else R.string.edit)
            .setView(dialogView)
            .setNegativeButton(R.string.cancel, null)
            .setPositiveButton(R.string.save) { _, _ ->
                val name = nameInput.text.toString().trim()
                if (name.isEmpty()) {
                    Toast.makeText(requireContext(), R.string.category_name_empty, Toast.LENGTH_SHORT).show()
                    return@setPositiveButton
                }
                viewLifecycleOwner.lifecycleScope.launch {
                    if (category == null) {
                        repo.addCategory(name, currentType, selectedEmoji)
                    } else {
                        repo.updateCategory(category.copy(name = name, icon = selectedEmoji))
                    }
                    Toast.makeText(requireContext(), R.string.category_saved, Toast.LENGTH_SHORT).show()
                }
            }
            .show()
    }

    companion object {
        val EMOJIS = listOf(
            "🍜", "🚌", "🛍", "🎮", "🏠", "💊",
            "📱", "📦", "💰", "🎁", "📈", "🧧",
            "☕", "🍔", "✈️", "🎬", "📚", "👟",
            "💄", "🐱", "🎓", "🏸", "🧾", "❤️"
        )
    }
}

class CategoryManageAdapter(
    private val onRowClick: (CategoryEntity) -> Unit,
    private val onDeleteClick: (CategoryEntity) -> Unit,
    private val onActivateClick: (CategoryEntity) -> Unit
) : RecyclerView.Adapter<CategoryManageAdapter.VH>() {

    private val items = mutableListOf<CategoryEntity>()

    /** 由外部注入：拖动手柄按下时开始 ItemTouchHelper 拖动 */
    var onStartDrag: ((RecyclerView.ViewHolder) -> Unit)? = null

    fun submitList(newItems: List<CategoryEntity>) {
        items.clear()
        items.addAll(newItems)
        notifyDataSetChanged()
    }

    /** 启用分类数量（启用分类在列表前部连续排列） */
    private fun activeCount(): Int = items.count { it.isActive }

    /** 拖动只允许发生在启用分类区段内 */
    fun canMove(from: Int, to: Int): Boolean = from < activeCount() && to < activeCount()

    fun moveItem(from: Int, to: Int) {
        Collections.swap(items, from, to)
        notifyItemMoved(from, to)
    }

    /** 松手后按当前显示顺序返回启用分类的 id 列表 */
    fun activeIdsInOrder(): List<Long> = items.filter { it.isActive }.map { it.id }

    override fun onCreateViewHolder(parent: ViewGroup, viewType: Int): VH =
        VH(LayoutInflater.from(parent.context).inflate(R.layout.item_category_manage, parent, false))

    override fun getItemCount(): Int = items.size

    override fun onBindViewHolder(holder: VH, position: Int) {
        val cat = items[position]
        holder.icon.text = cat.icon
        holder.name.text = cat.name

        // 副标题仅提示「已停用」；内置标记由行尾按钮承担，避免重复显示
        holder.subtitle.isVisible = !cat.isActive
        holder.subtitle.text = holder.subtitle.context.getString(R.string.category_disabled)

        // 拖动排序手柄：仅启用分类可拖
        holder.dragHandle.isVisible = cat.isActive
        holder.dragHandle.setOnTouchListener { _, event ->
            if (event.actionMasked == MotionEvent.ACTION_DOWN) {
                onStartDrag?.invoke(holder)
            }
            false
        }

        // 行尾操作按钮：停用→启用；内置→不可删；自定义→删除
        val action = holder.action
        when {
            !cat.isActive -> {
                action.isVisible = true
                action.text = action.context.getString(R.string.activate_category)
                action.setTextColor(ContextCompat.getColor(action.context, R.color.primary))
                action.setOnClickListener { onActivateClick(cat) }
            }
            cat.isDefault -> {
                action.isVisible = true
                action.text = action.context.getString(R.string.builtin_category_hint)
                action.setTextColor(ContextCompat.getColor(action.context, R.color.text_secondary))
                action.setOnClickListener {
                    Toast.makeText(action.context, R.string.builtin_category, Toast.LENGTH_SHORT).show()
                }
            }
            else -> {
                action.isVisible = true
                action.text = action.context.getString(R.string.delete)
                action.setTextColor(ContextCompat.getColor(action.context, R.color.expense))
                action.setOnClickListener { onDeleteClick(cat) }
            }
        }

        holder.itemView.setOnClickListener { onRowClick(cat) }
    }

    class VH(view: View) : RecyclerView.ViewHolder(view) {
        val icon: TextView = view.findViewById(R.id.category_icon)
        val name: TextView = view.findViewById(R.id.category_name)
        val subtitle: TextView = view.findViewById(R.id.category_subtitle)
        val action: TextView = view.findViewById(R.id.action_btn)
        val dragHandle: View = view.findViewById(R.id.drag_handle)
    }
}

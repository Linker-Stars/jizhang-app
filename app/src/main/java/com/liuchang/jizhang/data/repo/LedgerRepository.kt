package com.liuchang.jizhang.data.repo

import com.liuchang.jizhang.data.db.AppDatabase
import com.liuchang.jizhang.data.db.CategoryDao
import com.liuchang.jizhang.data.db.CategoryEntity
import com.liuchang.jizhang.data.db.CategoryTotal
import com.liuchang.jizhang.data.db.MonthTotal
import com.liuchang.jizhang.data.db.TransactionDao
import com.liuchang.jizhang.data.db.TransactionEntity
import com.liuchang.jizhang.data.db.TransactionWithCategory
import com.liuchang.jizhang.data.db.TypeTotal
import androidx.room.withTransaction
import kotlinx.coroutines.flow.Flow

/** 分类删除结果 */
enum class CategoryDeleteResult { DELETED, DEACTIVATED }

/** UI 层唯一数据入口（单例持有于 App） */
class LedgerRepository(private val db: AppDatabase) {

    private val categoryDao: CategoryDao = db.categoryDao()
    private val transactionDao: TransactionDao = db.transactionDao()

    // ---------- 账单 ----------

    fun observeTransactions(start: Long, end: Long): Flow<List<TransactionEntity>> =
        transactionDao.observeBetween(start, end)

    suspend fun addTransaction(type: Int, amountCents: Long, categoryId: Long, note: String, date: Long) {
        transactionDao.insert(
            TransactionEntity(type = type, amountCents = amountCents, categoryId = categoryId, note = note, date = date)
        )
    }

    suspend fun deleteTransaction(id: Long) {
        transactionDao.getById(id)?.let { transactionDao.delete(it) }
    }

    // ---------- 分类 ----------

    fun observeActiveCategories(type: Int): Flow<List<CategoryEntity>> =
        categoryDao.observeActiveByType(type)

    fun observeAllCategories(type: Int): Flow<List<CategoryEntity>> =
        categoryDao.observeAllByType(type)

    suspend fun addCategory(name: String, type: Int, icon: String) {
        val order = categoryDao.nextSortOrder(type)
        categoryDao.insert(
            CategoryEntity(name = name, type = type, icon = icon, sortOrder = order, isDefault = false)
        )
    }

    suspend fun updateCategory(category: CategoryEntity) = categoryDao.update(category)

    /**
     * 三层删除保护：
     * 1. 有账单 → 停用（历史账单保留可渲染）
     * 2. 无账单 → 真删
     * 3. FK RESTRICT 兜底（万一有并发插入）
     */
    suspend fun deleteCategory(category: CategoryEntity): CategoryDeleteResult {
        val count = categoryDao.countTransactions(category.id)
        return if (count > 0) {
            categoryDao.deactivate(category.id)
            CategoryDeleteResult.DEACTIVATED
        } else {
            categoryDao.delete(category)
            CategoryDeleteResult.DELETED
        }
    }

    /** 重新启用：排到启用分类的末尾 */
    suspend fun activateCategory(category: CategoryEntity) {
        val newOrder = categoryDao.nextSortOrder(category.type)
        categoryDao.update(category.copy(isActive = true, sortOrder = newOrder))
    }

    /** 按新顺序持久化排列优先级（orderedIds 为新顺序的启用分类 id 列表） */
    suspend fun reorderCategories(orderedIds: List<Long>) = db.withTransaction {
        orderedIds.forEachIndexed { index, id ->
            categoryDao.updateSortOrder(id, index)
        }
    }

    suspend fun categoryTransactionCount(categoryId: Long): Int =
        categoryDao.countTransactions(categoryId)

    // ---------- 统计 ----------

    suspend fun monthTotals(start: Long, end: Long): List<TypeTotal> =
        transactionDao.monthTotals(start, end)

    suspend fun categoryTotals(start: Long, end: Long, type: Int): List<CategoryTotal> =
        transactionDao.categoryTotals(start, end, type)

    suspend fun monthlyTrend(start: Long, end: Long): List<MonthTotal> =
        transactionDao.monthlyTrend(start, end)

    suspend fun dailyTrend(start: Long, end: Long): List<MonthTotal> =
        transactionDao.dailyTrend(start, end)

    // ---------- 导出 ----------

    suspend fun getAllForExport(): List<TransactionWithCategory> =
        transactionDao.getAllWithCategory()
}

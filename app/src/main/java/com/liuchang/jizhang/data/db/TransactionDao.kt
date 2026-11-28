package com.liuchang.jizhang.data.db

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

/** 聚合查询投影 */
data class TypeTotal(val type: Int, val total: Long)

data class CategoryTotal(val categoryId: Long, val name: String, val icon: String, val total: Long)

/** 分桶聚合结果：月粒度时 ym="yyyy-MM"，日粒度时 ym="yyyy-MM-dd" */
data class MonthTotal(val ym: String, val type: Int, val total: Long)

/** 导出用：账单 + 分类名 */
data class TransactionWithCategory(
    val id: Long,
    val type: Int,
    val amountCents: Long,
    val categoryId: Long,
    val note: String,
    val date: Long,
    val categoryName: String
)

@Dao
interface TransactionDao {

    @Insert
    suspend fun insert(tx: TransactionEntity): Long

    @Delete
    suspend fun delete(tx: TransactionEntity)

    @Query("SELECT * FROM transactions WHERE id = :id")
    suspend fun getById(id: Long): TransactionEntity?

    /** 明细页：月区间（[start, end)，end 为下月月初） */
    @Query("SELECT * FROM transactions WHERE date >= :start AND date < :end ORDER BY date DESC")
    fun observeBetween(start: Long, end: Long): Flow<List<TransactionEntity>>

    @Query("SELECT * FROM transactions WHERE date >= :start AND date < :end ORDER BY date DESC")
    suspend fun getAllBetween(start: Long, end: Long): List<TransactionEntity>

    /** 统计①：月度收支汇总 */
    @Query(
        "SELECT type, SUM(amountCents) AS total FROM transactions " +
            "WHERE date >= :start AND date < :end GROUP BY type"
    )
    suspend fun monthTotals(start: Long, end: Long): List<TypeTotal>

    /** 统计②：分类占比（本月该类型下按分类求和，降序） */
    @Query(
        "SELECT c.id AS categoryId, c.name AS name, c.icon AS icon, SUM(t.amountCents) AS total " +
            "FROM transactions t JOIN categories c ON t.categoryId = c.id " +
            "WHERE t.date >= :start AND t.date < :end AND t.type = :type " +
            "GROUP BY t.categoryId ORDER BY total DESC"
    )
    suspend fun categoryTotals(start: Long, end: Long, type: Int): List<CategoryTotal>

    /** 统计③：月粒度趋势（本地时区按年-月分组） */
    @Query(
        "SELECT strftime('%Y-%m', date/1000, 'unixepoch', 'localtime') AS ym, type, " +
            "SUM(amountCents) AS total FROM transactions " +
            "WHERE date >= :start AND date < :end GROUP BY ym, type ORDER BY ym"
    )
    suspend fun monthlyTrend(start: Long, end: Long): List<MonthTotal>

    /** 统计③b：日粒度趋势（自定义短区间用，本地时区按年-月-日分组） */
    @Query(
        "SELECT strftime('%Y-%m-%d', date/1000, 'unixepoch', 'localtime') AS ym, type, " +
            "SUM(amountCents) AS total FROM transactions " +
            "WHERE date >= :start AND date < :end GROUP BY ym, type ORDER BY ym"
    )
    suspend fun dailyTrend(start: Long, end: Long): List<MonthTotal>

    /** 导出：全部账单 JOIN 分类名，按时间升序 */
    @Query(
        "SELECT t.id, t.type, t.amountCents, t.categoryId, t.note, t.date, c.name AS categoryName " +
            "FROM transactions t JOIN categories c ON t.categoryId = c.id ORDER BY t.date"
    )
    suspend fun getAllWithCategory(): List<TransactionWithCategory>
}

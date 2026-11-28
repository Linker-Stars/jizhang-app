package com.liuchang.jizhang.data.db

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface CategoryDao {

    /** 记账页可选分类：仅启用的 */
    @Query("SELECT * FROM categories WHERE type = :type AND isActive = 1 ORDER BY sortOrder, id")
    fun observeActiveByType(type: Int): Flow<List<CategoryEntity>>

    /** 管理页：全部（停用的排后面） */
    @Query("SELECT * FROM categories WHERE type = :type ORDER BY isActive DESC, sortOrder, id")
    fun observeAllByType(type: Int): Flow<List<CategoryEntity>>

    @Query("SELECT * FROM categories WHERE id = :id")
    suspend fun getById(id: Long): CategoryEntity?

    @Query("SELECT name FROM categories WHERE id = :id")
    suspend fun getNameById(id: Long): String?

    @Query("SELECT COUNT(*) FROM transactions WHERE categoryId = :categoryId")
    suspend fun countTransactions(categoryId: Long): Int

    @Insert
    suspend fun insert(category: CategoryEntity): Long

    @Update
    suspend fun update(category: CategoryEntity)

    @Delete
    suspend fun delete(category: CategoryEntity)

    @Query("UPDATE categories SET isActive = 0 WHERE id = :id")
    suspend fun deactivate(id: Long)

    /** 更新单个分类的排列优先级 */
    @Query("UPDATE categories SET sortOrder = :sortOrder WHERE id = :id")
    suspend fun updateSortOrder(id: Long, sortOrder: Int)

    /** 新增/重新启用的分类排在启用分类的末尾 */
    @Query("SELECT COALESCE(MAX(sortOrder), -1) + 1 FROM categories WHERE type = :type AND isActive = 1")
    suspend fun nextSortOrder(type: Int): Int
}

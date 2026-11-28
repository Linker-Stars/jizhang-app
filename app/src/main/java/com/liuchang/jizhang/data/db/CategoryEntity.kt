package com.liuchang.jizhang.data.db

import androidx.room.Entity
import androidx.room.PrimaryKey

/** 分类：内置分类 isDefault=true 不可删除；停用的分类 isActive=false 保留历史账单渲染 */
@Entity(tableName = "categories")
data class CategoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val type: Int,             // Tx.EXPENSE / Tx.INCOME
    val icon: String,          // emoji 字符串
    val sortOrder: Int,
    val isDefault: Boolean,
    val isActive: Boolean = true
)

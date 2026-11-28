package com.liuchang.jizhang.data.db

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/** 账单：金额以「分」存储（Long），杜绝浮点误差 */
@Entity(
    tableName = "transactions",
    foreignKeys = [ForeignKey(
        entity = CategoryEntity::class,
        parentColumns = ["id"],
        childColumns = ["categoryId"],
        onDelete = ForeignKey.RESTRICT
    )],
    indices = [Index("date"), Index("categoryId")]
)
data class TransactionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val type: Int,             // Tx.EXPENSE / Tx.INCOME
    val amountCents: Long,
    val categoryId: Long,
    val note: String = "",
    val date: Long             // epoch millis（本地时区语义）
)

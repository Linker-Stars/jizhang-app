package com.liuchang.jizhang.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.sqlite.db.SupportSQLiteDatabase
import com.liuchang.jizhang.data.Tx

@Database(
    entities = [CategoryEntity::class, TransactionEntity::class],
    version = 1,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {

    abstract fun categoryDao(): CategoryDao
    abstract fun transactionDao(): TransactionDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun get(context: Context): AppDatabase =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "jizhang.db"
                )
                    .addCallback(SeedCallback)
                    .build()
                    .also { INSTANCE = it }
            }

        /** 首次建库播种内置中文分类 */
        private val SeedCallback = object : RoomDatabase.Callback() {
            override fun onCreate(db: SupportSQLiteDatabase) {
                super.onCreate(db)
                val builtin = listOf(
                    // 支出
                    Triple("餐饮", "🍜", Tx.EXPENSE),
                    Triple("交通", "🚌", Tx.EXPENSE),
                    Triple("购物", "🛍", Tx.EXPENSE),
                    Triple("娱乐", "🎮", Tx.EXPENSE),
                    Triple("居住", "🏠", Tx.EXPENSE),
                    Triple("医疗", "💊", Tx.EXPENSE),
                    Triple("通讯", "📱", Tx.EXPENSE),
                    Triple("其他", "📦", Tx.EXPENSE),
                    // 收入
                    Triple("工资", "💰", Tx.INCOME),
                    Triple("奖金", "🎁", Tx.INCOME),
                    Triple("理财", "📈", Tx.INCOME),
                    Triple("红包", "🧧", Tx.INCOME),
                    Triple("其他", "📦", Tx.INCOME)
                )
                db.beginTransaction()
                try {
                    builtin.forEachIndexed { index, (name, icon, type) ->
                        db.execSQL(
                            "INSERT INTO categories (name, type, icon, sortOrder, isDefault, isActive) " +
                                "VALUES (?, ?, ?, ?, 1, 1)",
                            arrayOf(name, type, icon, index)
                        )
                    }
                    db.setTransactionSuccessful()
                } finally {
                    db.endTransaction()
                }
            }
        }
    }
}

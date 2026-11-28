package com.liuchang.jizhang

import android.app.Application
import androidx.fragment.app.Fragment
import com.liuchang.jizhang.data.db.AppDatabase
import com.liuchang.jizhang.data.repo.LedgerRepository

class App : Application() {
    val database: AppDatabase by lazy { AppDatabase.get(this) }
    val repository: LedgerRepository by lazy { LedgerRepository(database) }
}

/** Fragment 快捷取仓库 */
val Fragment.repo: LedgerRepository
    get() = (requireActivity().application as App).repository

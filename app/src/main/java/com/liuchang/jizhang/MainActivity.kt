package com.liuchang.jizhang

import android.content.Context
import android.os.Bundle
import android.view.inputmethod.InputMethodManager
import androidx.appcompat.app.AppCompatActivity
import com.google.android.material.bottomnavigation.BottomNavigationView
import com.liuchang.jizhang.ui.add.AddTransactionFragment
import com.liuchang.jizhang.ui.ledger.LedgerFragment
import com.liuchang.jizhang.ui.settings.SettingsFragment
import com.liuchang.jizhang.ui.stats.StatsFragment

class MainActivity : AppCompatActivity() {

    private lateinit var bottomNav: BottomNavigationView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        bottomNav = findViewById(R.id.bottom_nav)
        bottomNav.setOnItemSelectedListener { item ->
            switchTo(item.itemId)
            true
        }
        // 首次进入默认明细页；重建时底部导航已恢复选中态，直接同步显示
        switchTo(bottomNav.selectedItemId)
    }

    /** show/hide 方式切换 Tab，保留各页状态 */
    private fun switchTo(itemId: Int) {
        val fm = supportFragmentManager
        val tag = "tab_$itemId"
        var target = fm.findFragmentByTag(tag)
        if (target == null) {
            target = when (itemId) {
                R.id.tab_ledger -> LedgerFragment()
                R.id.tab_add -> AddTransactionFragment()
                R.id.tab_stats -> StatsFragment()
                R.id.tab_settings -> SettingsFragment()
                else -> return
            }
            fm.beginTransaction().add(R.id.fragment_container, target, tag).commit()
        }
        val tx = fm.beginTransaction()
        fm.fragments.forEach { f -> if (f !== target) tx.hide(f) }
        tx.show(target).commit()

        // 离开记账页时强制收起系统键盘，避免键盘残留到其他页面
        if (itemId != R.id.tab_add) hideIme()
    }

    /** 用 Activity 的 decorView token 收键盘（比 Fragment 内 view token 可靠） */
    private fun hideIme() {
        currentFocus?.clearFocus()
        val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as InputMethodManager
        imm.hideSoftInputFromWindow(window.decorView.windowToken, 0)
        // 部分 IME 对立即调用不响应，事务完成后再补一次
        window.decorView.postDelayed({
            imm.hideSoftInputFromWindow(window.decorView.windowToken, 0)
        }, 80)
    }

    fun goToAdd() {
        bottomNav.selectedItemId = R.id.tab_add
    }

    fun goToLedger() {
        bottomNav.selectedItemId = R.id.tab_ledger
    }
}

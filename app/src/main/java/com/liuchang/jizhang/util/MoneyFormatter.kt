package com.liuchang.jizhang.util

import com.liuchang.jizhang.data.Tx
import java.math.BigDecimal
import java.math.RoundingMode

object MoneyFormatter {

    /** 分 → "123.45"（千分位） */
    fun format(cents: Long): String =
        String.format("%,.2f", cents / 100.0)

    /** 分 → "+123.45" / "-123.45" */
    fun formatSigned(cents: Long, type: Int): String {
        val sign = if (type == Tx.INCOME) "+" else "-"
        return sign + format(cents)
    }

    /** 分 → 元（用于 SQL 聚合导出前的显示，千分位无小数尾巴） */
    fun formatShort(cents: Long): String =
        String.format("%,.2f", cents / 100.0)

    /**
     * 用户输入 → 分。
     * 非法输入返回 null；超过两位小数按四舍五入到分。
     */
    fun parseYuanToCents(text: String): Long? {
        val trimmed = text.trim()
        if (trimmed.isEmpty()) return null
        return try {
            val yuan = BigDecimal(trimmed)
            if (yuan <= BigDecimal.ZERO) return null
            yuan.multiply(BigDecimal(100))
                .setScale(0, RoundingMode.HALF_UP)
                .longValueExact()
        } catch (e: Exception) {
            null
        }
    }
}

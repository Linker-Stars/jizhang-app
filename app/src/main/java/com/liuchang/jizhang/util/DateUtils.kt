package com.liuchang.jizhang.util

import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

object DateUtils {

    private val dayFormatter = SimpleDateFormat("M月d日 EEEE", Locale.CHINA)
    private val fullFormatter = SimpleDateFormat("yyyy年M月d日 EEEE", Locale.CHINA)
    private val ymFormatter = SimpleDateFormat("yyyy年M月", Locale.CHINA)
    private val yearFormatter = SimpleDateFormat("yyyy年", Locale.CHINA)
    private val ymShortFormatter = SimpleDateFormat("yyyy-MM", Locale.CHINA)
    private val dayKeyFormatter = SimpleDateFormat("yyyy-MM-dd", Locale.CHINA)
    private val timeFormatter = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.CHINA)
    private val rangeDayFormatter = SimpleDateFormat("yyyy.M.d", Locale.CHINA)

    /**
     * 某天所在月的区间 [月初00:00, 下月月初00:00)，区间右开。
     * Room 查询用 `>= start AND < end`。
     */
    fun monthRange(anyDayInMonth: Long): Pair<Long, Long> {
        val cal = Calendar.getInstance()
        cal.timeInMillis = anyDayInMonth
        cal.set(Calendar.DAY_OF_MONTH, 1)
        cal.set(Calendar.HOUR_OF_DAY, 0)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        val start = cal.timeInMillis
        cal.add(Calendar.MONTH, 1)
        return start to cal.timeInMillis
    }

    /** 某天所在年的区间 [当年1月1日00:00, 次年1月1日00:00)，区间右开 */
    fun yearRange(anyDayInYear: Long): Pair<Long, Long> {
        val cal = Calendar.getInstance()
        cal.timeInMillis = anyDayInYear
        cal.set(Calendar.MONTH, Calendar.JANUARY)
        cal.set(Calendar.DAY_OF_MONTH, 1)
        cal.set(Calendar.HOUR_OF_DAY, 0)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        val start = cal.timeInMillis
        cal.add(Calendar.YEAR, 1)
        return start to cal.timeInMillis
    }

    /** 月份前后切换 */
    fun shiftMonth(anyDayInMonth: Long, delta: Int): Long {
        val cal = Calendar.getInstance()
        cal.timeInMillis = anyDayInMonth
        cal.add(Calendar.MONTH, delta)
        return cal.timeInMillis
    }

    /** 年份前后切换 */
    fun shiftYear(anyDayInYear: Long, delta: Int): Long {
        val cal = Calendar.getInstance()
        cal.timeInMillis = anyDayInYear
        cal.add(Calendar.YEAR, delta)
        return cal.timeInMillis
    }

    /** 加减天数（用 Calendar 而非固定毫秒，避免夏令时/时区偏移差一天） */
    fun addDays(localMillis: Long, delta: Int): Long {
        val cal = Calendar.getInstance()
        cal.timeInMillis = localMillis
        cal.add(Calendar.DAY_OF_YEAR, delta)
        return cal.timeInMillis
    }

    /** 某天的本地零点 */
    fun startOfDay(localMillis: Long): Long {
        val cal = Calendar.getInstance()
        cal.timeInMillis = localMillis
        cal.set(Calendar.HOUR_OF_DAY, 0)
        cal.set(Calendar.MINUTE, 0)
        cal.set(Calendar.SECOND, 0)
        cal.set(Calendar.MILLISECOND, 0)
        return cal.timeInMillis
    }

    /** "10月6日 周二" */
    fun formatDay(time: Long): String = dayFormatter.format(Date(time))

    /** "2026年10月6日 周一" */
    fun formatFull(time: Long): String = fullFormatter.format(Date(time))

    /** "2026年10月" */
    fun formatYm(time: Long): String = ymFormatter.format(Date(time))

    /** "2026年" */
    fun formatYear(time: Long): String = yearFormatter.format(Date(time))

    /** "2026-10"（月趋势桶 key，与 SQL %Y-%m 对齐） */
    fun formatYmShort(time: Long): String = ymShortFormatter.format(Date(time))

    /** "2026-10-06"（日趋势桶 key，与 SQL %Y-%m-%d 对齐） */
    fun formatDayKey(time: Long): String = dayKeyFormatter.format(Date(time))

    /** "2026.10.6"（自定义区间标题） */
    fun formatRangeDay(time: Long): String = rangeDayFormatter.format(Date(time))

    /** "2026-10-06 14:30:00"（导出用） */
    fun formatDateTime(time: Long): String = timeFormatter.format(Date(time))

    /** 是否同一天（本地时区） */
    fun isSameDay(a: Long, b: Long): Boolean {
        val c1 = Calendar.getInstance().apply { timeInMillis = a }
        val c2 = Calendar.getInstance().apply { timeInMillis = b }
        return c1.get(Calendar.YEAR) == c2.get(Calendar.YEAR) &&
            c1.get(Calendar.DAY_OF_YEAR) == c2.get(Calendar.DAY_OF_YEAR)
    }

    /**
     * MaterialDatePicker 返回的是 UTC 零点毫秒，转成本地时区当日零点，
     * 避免东八区显示/存储差一天的经典坑。
     */
    fun utcMidnightToLocal(utcMillis: Long): Long {
        val utc = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply { timeInMillis = utcMillis }
        val local = Calendar.getInstance()
        local.set(
            utc.get(Calendar.YEAR), utc.get(Calendar.MONTH), utc.get(Calendar.DAY_OF_MONTH),
            0, 0, 0
        )
        local.set(Calendar.MILLISECOND, 0)
        return local.timeInMillis
    }

    /**
     * 反向转换：本地某日零点 → UTC 零点毫秒。
     * MaterialDatePicker 的 setSelection / CalendarConstraints 全部按 UTC 解释，
     * 直接传本地毫秒会差一天。
     */
    fun localMidnightToUtc(localMillis: Long): Long {
        val local = Calendar.getInstance().apply { timeInMillis = localMillis }
        return Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
            clear()
            set(
                local.get(Calendar.YEAR), local.get(Calendar.MONTH), local.get(Calendar.DAY_OF_MONTH),
                0, 0, 0
            )
        }.timeInMillis
    }

    /** 保留选中日期、取当前时刻的时分秒 */
    fun withCurrentClockTime(dayMillis: Long): Long {
        val day = Calendar.getInstance().apply { timeInMillis = dayMillis }
        val now = Calendar.getInstance()
        day.set(Calendar.HOUR_OF_DAY, now.get(Calendar.HOUR_OF_DAY))
        day.set(Calendar.MINUTE, now.get(Calendar.MINUTE))
        day.set(Calendar.SECOND, now.get(Calendar.SECOND))
        day.set(Calendar.MILLISECOND, 0)
        return day.timeInMillis
    }
}

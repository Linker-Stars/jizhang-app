package com.liuchang.jizhang.ui.stats

import android.graphics.Color
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.view.doOnLayout
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.github.mikephil.charting.charts.LineChart
import com.github.mikephil.charting.charts.PieChart
import com.github.mikephil.charting.components.AxisBase
import com.github.mikephil.charting.components.XAxis
import com.github.mikephil.charting.data.Entry
import com.github.mikephil.charting.data.LineData
import com.github.mikephil.charting.data.LineDataSet
import com.github.mikephil.charting.data.PieData
import com.github.mikephil.charting.data.PieDataSet
import com.github.mikephil.charting.data.PieEntry
import com.github.mikephil.charting.formatter.ValueFormatter
import com.google.android.material.button.MaterialButtonToggleGroup
import com.google.android.material.datepicker.CalendarConstraints
import com.google.android.material.datepicker.DateValidatorPointBackward
import com.google.android.material.datepicker.DateValidatorPointForward
import com.google.android.material.datepicker.MaterialDatePicker
import com.liuchang.jizhang.R
import com.liuchang.jizhang.data.Tx
import com.liuchang.jizhang.data.db.CategoryTotal
import com.liuchang.jizhang.data.db.MonthTotal
import com.liuchang.jizhang.data.db.TypeTotal
import com.liuchang.jizhang.repo
import com.liuchang.jizhang.util.DateUtils
import com.liuchang.jizhang.util.MoneyFormatter
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.util.Calendar
import java.util.Locale

class StatsFragment : Fragment() {

    // ---------- 状态 ----------
    private var mode = MODE_MONTH
    private var monthAnchor = System.currentTimeMillis()
    private var yearAnchor = System.currentTimeMillis()
    private var customStart = DateUtils.addDays(DateUtils.startOfDay(System.currentTimeMillis()), -29)
    private var customEnd = DateUtils.startOfDay(System.currentTimeMillis())
    private var loadJob: Job? = null
    private var loadSeq = 0
    private var firstResume = true

    private lateinit var monthLabel: TextView
    private lateinit var prevBtn: ImageView
    private lateinit var nextBtn: ImageView
    private lateinit var customContainer: View
    private lateinit var startDateText: TextView
    private lateinit var endDateText: TextView
    private lateinit var trendTitle: TextView
    private lateinit var totalExpense: TextView
    private lateinit var totalIncome: TextView
    private lateinit var totalBalance: TextView
    private lateinit var expensePie: PieSection
    private lateinit var incomePie: PieSection
    private lateinit var lineChart: LineChart
    private lateinit var yearMonthlyCard: View
    private lateinit var monthRows: ViewGroup

    /** 一张分类占比卡片（支出 / 收入各一份） */
    private class PieSection(
        val noData: TextView,
        val frame: View,
        val chart: PieChart,
        val labelView: PieLabelView,
        val centerAmount: TextView,
        val rows: ViewGroup
    )

    override fun onCreateView(inflater: LayoutInflater, container: ViewGroup?, savedInstanceState: Bundle?): View =
        inflater.inflate(R.layout.fragment_stats, container, false)

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        monthLabel = view.findViewById(R.id.month_label)
        prevBtn = view.findViewById(R.id.btn_prev_month)
        nextBtn = view.findViewById(R.id.btn_next_month)
        customContainer = view.findViewById(R.id.custom_range_container)
        startDateText = view.findViewById(R.id.start_date_text)
        endDateText = view.findViewById(R.id.end_date_text)
        trendTitle = view.findViewById(R.id.trend_title)
        totalExpense = view.findViewById(R.id.total_expense)
        totalIncome = view.findViewById(R.id.total_income)
        totalBalance = view.findViewById(R.id.total_balance)
        lineChart = view.findViewById(R.id.line_chart)
        yearMonthlyCard = view.findViewById(R.id.year_monthly_card)
        monthRows = view.findViewById(R.id.month_rows)

        expensePie = setupPieSection(
            view.findViewById(R.id.expense_pie_card),
            R.string.expense_pie_title,
            R.string.pie_center_total,
            R.string.no_data
        )
        incomePie = setupPieSection(
            view.findViewById(R.id.income_pie_card),
            R.string.income_pie_title,
            R.string.pie_center_total_income,
            R.string.no_income_data
        )

        // 恢复上次的模式与锚点
        savedInstanceState?.let {
            mode = it.getInt(KEY_MODE, MODE_MONTH)
            monthAnchor = it.getLong(KEY_MONTH_ANCHOR, monthAnchor)
            yearAnchor = it.getLong(KEY_YEAR_ANCHOR, yearAnchor)
            customStart = it.getLong(KEY_CUSTOM_START, customStart)
            customEnd = it.getLong(KEY_CUSTOM_END, customEnd)
        }
        view.findViewById<MaterialButtonToggleGroup>(R.id.mode_toggle)
            .check(when (mode) {
                MODE_YEAR -> R.id.btn_mode_year
                MODE_CUSTOM -> R.id.btn_mode_custom
                else -> R.id.btn_mode_month
            })

        prevBtn.setOnClickListener { shift(-1) }
        nextBtn.setOnClickListener { shift(1) }
        view.findViewById<MaterialButtonToggleGroup>(R.id.mode_toggle)
            .addOnButtonCheckedListener { _, checkedId, isChecked ->
                if (!isChecked) return@addOnButtonCheckedListener
                mode = when (checkedId) {
                    R.id.btn_mode_year -> MODE_YEAR
                    R.id.btn_mode_custom -> MODE_CUSTOM
                    else -> MODE_MONTH
                }
                renderModeUi()
                loadData()
            }
        view.findViewById<View>(R.id.start_date_row).setOnClickListener { showStartPicker() }
        view.findViewById<View>(R.id.end_date_row).setOnClickListener { showEndPicker() }

        setupLineChart()
        renderModeUi()
        loadData()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt(KEY_MODE, mode)
        outState.putLong(KEY_MONTH_ANCHOR, monthAnchor)
        outState.putLong(KEY_YEAR_ANCHOR, yearAnchor)
        outState.putLong(KEY_CUSTOM_START, customStart)
        outState.putLong(KEY_CUSTOM_END, customEnd)
    }

    /** 记账后切回统计页、或从后台回到前台时刷新 */
    override fun onResume() {
        super.onResume()
        if (firstResume) {
            firstResume = false
        } else if (::monthLabel.isInitialized) {
            loadData()
        }
    }

    override fun onHiddenChanged(hidden: Boolean) {
        super.onHiddenChanged(hidden)
        if (!hidden && ::monthLabel.isInitialized) loadData()
    }

    // ---------- 范围窗口 ----------

    private data class TrendBucket(val key: String, val label: String)

    /** 汇总窗口与趋势窗口均为右开区间；buckets 为趋势 x 轴的桶 */
    private class StatsWindows(
        val summaryStart: Long,
        val summaryEnd: Long,
        val trendStart: Long,
        val trendEnd: Long,
        val buckets: List<TrendBucket>,
        val daily: Boolean
    )

    private fun buildWindows(): StatsWindows {
        if (mode == MODE_YEAR) return buildYearWindows()
        if (mode == MODE_CUSTOM) return buildCustomWindows()
        return buildMonthWindows()
    }

    private fun buildMonthWindows(): StatsWindows {
        val (s, e) = DateUtils.monthRange(monthAnchor)
        val trendStart = DateUtils.monthRange(DateUtils.shiftMonth(monthAnchor, -5)).first
        val buckets = (5 downTo 0).map { i ->
            val m = DateUtils.shiftMonth(monthAnchor, -i)
            val cal = Calendar.getInstance().apply { timeInMillis = m }
            TrendBucket(DateUtils.formatYmShort(m), "${cal.get(Calendar.MONTH) + 1}月")
        }
        return StatsWindows(s, e, trendStart, e, buckets, daily = false)
    }

    private fun buildYearWindows(): StatsWindows {
        val (s, e) = DateUtils.yearRange(yearAnchor)
        val yearCal = Calendar.getInstance().apply { timeInMillis = yearAnchor }
        val isCurrentYear = yearCal.get(Calendar.YEAR) == Calendar.getInstance().get(Calendar.YEAR)
        // 当年只显示到当前月，避免未来全 0 的尾巴
        val lastMonth = if (isCurrentYear) Calendar.getInstance().get(Calendar.MONTH) else Calendar.DECEMBER
        val buckets = (0..lastMonth).map { m ->
            val keyCal = Calendar.getInstance().apply {
                timeInMillis = yearAnchor
                set(Calendar.MONTH, m)
                set(Calendar.DAY_OF_MONTH, 1)
            }
            TrendBucket(DateUtils.formatYmShort(keyCal.timeInMillis), "${m + 1}月")
        }
        return StatsWindows(s, e, s, e, buckets, daily = false)
    }

    private fun buildCustomWindows(): StatsWindows {
        val s = DateUtils.startOfDay(customStart)
        val endInclusive = DateUtils.startOfDay(customEnd)
        // DAO 是右开区间，end 为包含端点，查询上界必须 +1 天
        val queryEnd = DateUtils.addDays(endInclusive, 1)
        val spanDays = daysBetween(s, endInclusive) + 1
        val daily = spanDays <= DAILY_BUCKET_MAX_DAYS
        val buckets = if (daily) {
            (0 until spanDays).map { i ->
                val d = DateUtils.addDays(s, i)
                val cal = Calendar.getInstance().apply { timeInMillis = d }
                TrendBucket(
                    DateUtils.formatDayKey(d),
                    "${cal.get(Calendar.MONTH) + 1}/${cal.get(Calendar.DAY_OF_MONTH)}"
                )
            }
        } else {
            // 按月分桶，跨年时标签带年份
            val result = mutableListOf<TrendBucket>()
            var m = DateUtils.monthRange(s).first
            while (m < queryEnd) {
                val cal = Calendar.getInstance().apply { timeInMillis = m }
                result.add(
                    TrendBucket(
                        DateUtils.formatYmShort(m),
                        "${cal.get(Calendar.YEAR)}/${cal.get(Calendar.MONTH) + 1}"
                    )
                )
                m = DateUtils.shiftMonth(m, 1)
            }
            result
        }
        return StatsWindows(s, queryEnd, s, queryEnd, buckets, daily)
    }

    /** a、b 均为本地零点，返回 b-a 的天数 */
    private fun daysBetween(a: Long, b: Long): Int {
        val calA = Calendar.getInstance().apply { timeInMillis = a }
        val calB = Calendar.getInstance().apply { timeInMillis = b }
        var days = 0
        while (calA.before(calB)) {
            calA.add(Calendar.DAY_OF_YEAR, 1)
            days++
        }
        return days
    }

    // ---------- UI 状态 ----------

    private fun shift(delta: Int) {
        when (mode) {
            MODE_MONTH -> monthAnchor = DateUtils.shiftMonth(monthAnchor, delta)
            MODE_YEAR -> yearAnchor = DateUtils.shiftYear(yearAnchor, delta)
        }
        renderModeUi()
        loadData()
    }

    private fun renderModeUi() {
        val title = when (mode) {
            MODE_MONTH -> {
                val c = Calendar.getInstance().apply { timeInMillis = monthAnchor }
                getString(R.string.stats_range, c.get(Calendar.YEAR), c.get(Calendar.MONTH) + 1)
            }
            MODE_YEAR -> DateUtils.formatYear(yearAnchor)
            else -> "${DateUtils.formatRangeDay(customStart)} ~ ${DateUtils.formatRangeDay(customEnd)}"
        }
        monthLabel.text = title

        val isCustom = mode == MODE_CUSTOM
        prevBtn.isVisible = !isCustom
        nextBtn.isVisible = !isCustom
        customContainer.isVisible = isCustom
        yearMonthlyCard.isVisible = mode == MODE_YEAR
        if (isCustom) {
            startDateText.text = DateUtils.formatRangeDay(customStart)
            endDateText.text = DateUtils.formatRangeDay(customEnd)
        }

        trendTitle.setText(
            when (mode) {
                MODE_YEAR -> R.string.trend_title_year
                MODE_CUSTOM -> R.string.trend_title_custom
                else -> R.string.trend_title
            }
        )
    }

    // ---------- 日期选择器（自定义模式） ----------

    private fun showStartPicker() {
        val endUtc = DateUtils.localMidnightToUtc(DateUtils.startOfDay(customEnd))
        val minUtc = DateUtils.localMidnightToUtc(
            DateUtils.addDays(DateUtils.startOfDay(customEnd), -MAX_CUSTOM_SPAN_DAYS)
        )
        val startUtc = DateUtils.localMidnightToUtc(DateUtils.startOfDay(customStart))
            .coerceIn(minUtc, endUtc)
        val constraints = CalendarConstraints.Builder()
            .setValidator(DateValidatorPointBackward.before(endUtc)) // before 含等于：允许单日区间
            .setStart(minUtc)
            .setEnd(endUtc)
            .setOpenAt(startUtc)
            .build()
        MaterialDatePicker.Builder.datePicker()
            .setTitleText(R.string.pick_start_date)
            .setCalendarConstraints(constraints)
            .setSelection(startUtc)
            .build()
            .apply {
                addOnPositiveButtonClickListener { utc ->
                    customStart = DateUtils.utcMidnightToLocal(utc)
                    renderModeUi()
                    loadData()
                }
            }
            .show(childFragmentManager, "stats_start_date_picker")
    }

    private fun showEndPicker() {
        val startUtc = DateUtils.localMidnightToUtc(DateUtils.startOfDay(customStart))
        val maxUtc = DateUtils.localMidnightToUtc(
            DateUtils.addDays(DateUtils.startOfDay(customStart), MAX_CUSTOM_SPAN_DAYS)
        )
        val endUtc = DateUtils.localMidnightToUtc(DateUtils.startOfDay(customEnd))
            .coerceIn(startUtc, maxUtc)
        val constraints = CalendarConstraints.Builder()
            .setValidator(DateValidatorPointForward.from(startUtc))
            .setStart(startUtc)
            .setEnd(maxUtc)
            .setOpenAt(endUtc)
            .build()
        MaterialDatePicker.Builder.datePicker()
            .setTitleText(R.string.pick_end_date)
            .setCalendarConstraints(constraints)
            .setSelection(endUtc)
            .build()
            .apply {
                addOnPositiveButtonClickListener { utc ->
                    customEnd = DateUtils.utcMidnightToLocal(utc)
                    renderModeUi()
                    loadData()
                }
            }
            .show(childFragmentManager, "stats_end_date_picker")
    }

    // ---------- 数据加载 ----------

    private fun loadData() {
        val windows = buildWindows()
        val seq = ++loadSeq
        loadJob?.cancel()
        loadJob = viewLifecycleOwner.lifecycleScope.launch {
            val totals = repo.monthTotals(windows.summaryStart, windows.summaryEnd)
            val expenseCategories = repo.categoryTotals(windows.summaryStart, windows.summaryEnd, Tx.EXPENSE)
            val incomeCategories = repo.categoryTotals(windows.summaryStart, windows.summaryEnd, Tx.INCOME)
            val trend = if (windows.daily) {
                repo.dailyTrend(windows.trendStart, windows.trendEnd)
            } else {
                repo.monthlyTrend(windows.trendStart, windows.trendEnd)
            }
            if (seq != loadSeq) return@launch // 过期结果丢弃，防快速切换乱序
            renderSummary(totals)
            renderPie(expensePie, expenseCategories)
            renderPie(incomePie, incomeCategories)
            if (mode == MODE_YEAR) renderMonthlyTable(trend)
            renderTrend(windows.buckets, trend)
        }
    }

    private fun renderSummary(totals: List<TypeTotal>) {
        val expense = totals.firstOrNull { it.type == Tx.EXPENSE }?.total ?: 0L
        val income = totals.firstOrNull { it.type == Tx.INCOME }?.total ?: 0L
        totalExpense.text = "¥" + MoneyFormatter.format(expense)
        totalIncome.text = "¥" + MoneyFormatter.format(income)
        val balance = income - expense
        totalBalance.text = (if (balance < 0) "-" else "") + "¥" + MoneyFormatter.format(kotlin.math.abs(balance))
    }

    // ---------- 饼图 ----------

    private fun setupPieSection(card: View, titleRes: Int, centerLabelRes: Int, noDataRes: Int): PieSection {
        card.findViewById<TextView>(R.id.pie_card_title).setText(titleRes)
        card.findViewById<TextView>(R.id.pie_center_label).setText(centerLabelRes)
        val noData = card.findViewById<TextView>(R.id.no_data_text)
        noData.setText(noDataRes)
        val frame = card.findViewById<View>(R.id.pie_frame)
        val chart = card.findViewById<PieChart>(R.id.pie_chart)
        val labelView = card.findViewById<PieLabelView>(R.id.pie_label_view)
        val centerContainer = card.findViewById<View>(R.id.pie_center_container)
        val centerAmount = card.findViewById<TextView>(R.id.pie_center_amount)

        val rows = card.findViewById<ViewGroup>(R.id.stat_list)

        chart.description.isEnabled = false
        chart.legend.isEnabled = false              // 图例关闭：分类明细在下方列表
        chart.setDrawEntryLabels(false)             // 切片内不画字：标签由 PieLabelView 画在图外
        chart.isRotationEnabled = false
        chart.isHighlightPerTapEnabled = false
        chart.highlightValues(null)
        chart.setDrawCenterText(false)              // 中心金额用 TextView 排版（字号自适应）
        chart.setHoleColor(Color.WHITE)
        chart.holeRadius = 70f
        chart.transparentCircleRadius = 0f          // 去掉内圈那层半透明白环
        chart.setTransparentCircleColor(Color.TRANSPARENT)
        chart.minOffset = 0f                        // 不留默认 15dp 内边距，圆环直径 = 控件宽高

        // 圆环实际尺寸按容器宽度自适应；标签层拿同一半径画指引线
        frame.doOnLayout { f ->
            val chartSize = minOf(f.width * 0.55f, 176f * resources.displayMetrics.density)
            if (chartSize <= 0f) return@doOnLayout
            chart.layoutParams = chart.layoutParams.apply {
                width = chartSize.toInt()
                height = chartSize.toInt()
            }
            centerContainer.layoutParams = centerContainer.layoutParams.apply {
                width = (chartSize * 0.64f).toInt()
            }
            labelView.setChartRadius(chartSize / 2f)
        }

        return PieSection(noData, frame, chart, labelView, centerAmount, rows)
    }

    private fun renderPie(pie: PieSection, categoryTotals: List<CategoryTotal>) {
        if (categoryTotals.isEmpty()) {
            pie.noData.isVisible = true
            pie.frame.isVisible = false // 整块图区收起，避免空卡片撑出一大片留白
            bindCategoryRows(pie.rows, emptyList())
            return
        }
        pie.noData.isVisible = false
        pie.frame.isVisible = true

        val total = categoryTotals.sumOf { it.total }
        val top = categoryTotals.take(TOP_N)
        val restSum = categoryTotals.drop(TOP_N).sumOf { it.total }

        val entries = top.map { PieEntry(it.total.toFloat(), it.name) }.toMutableList()
        val colors = top.mapIndexed { i, _ -> PIE_COLORS[i % PIE_COLORS.size] }.toMutableList()
        if (restSum > 0) {
            entries.add(PieEntry(restSum.toFloat(), getString(R.string.other)))
            colors.add(OTHER_COLOR)
        }

        val dataSet = PieDataSet(entries, "").apply {
            this.colors = colors
            sliceSpace = 2.2f
            setDrawValues(false) // 不画切片内的数值（单位是分，既小又难读）
        }
        pie.chart.data = PieData(dataSet)
        pie.chart.invalidate()

        pie.centerAmount.text = "¥" + MoneyFormatter.format(total)

        // 外置标签只标注最多的 4 类（「其他」合并块不标注，完整分类在下方明细）
        pie.labelView.setSlices(
            top.mapIndexed { i, c ->
                PieLabelView.Slice(
                    name = c.name,
                    percentText = String.format(Locale.CHINA, "%.1f%%", c.total * 100f / total),
                    sweepDegrees = c.total * 360f / total,
                    color = colors[i]
                )
            }
        )

        // 下方分类明细（全量，颜色与饼图一致）
        bindCategoryRows(pie.rows, categoryTotals.mapIndexed { i, c ->
            StatCategoryRow(
                name = c.name,
                icon = c.icon,
                totalCents = c.total,
                percent = c.total * 100f / total,
                color = if (i < TOP_N) PIE_COLORS[i % PIE_COLORS.size] else OTHER_COLOR
            )
        })
    }

    /** 分类明细直接用 LinearLayout 逐行渲染（放在 ScrollView 里不会像 RecyclerView 那样量高被截断） */
    private fun bindCategoryRows(container: ViewGroup, rows: List<StatCategoryRow>) {
        container.removeAllViews()
        for (row in rows) {
            val item = layoutInflater.inflate(R.layout.item_stat_category, container, false)
            item.findViewById<View>(R.id.color_dot).background.setTint(row.color)
            item.findViewById<TextView>(R.id.category_icon).text = row.icon
            item.findViewById<TextView>(R.id.category_name).text = row.name
            item.findViewById<TextView>(R.id.category_amount).text =
                "¥" + MoneyFormatter.format(row.totalCents)
            item.findViewById<TextView>(R.id.category_percent).text =
                String.format(Locale.CHINA, "%.1f%%", row.percent)
            container.addView(item)
        }
    }

    // ---------- 年模式月度收支明细 ----------

    /**
     * 复用年模式的 monthlyTrend 结果（按月×类型分组）渲染表格，
     * 无数据月份也显示 ¥0.00 保证全年完整。
     */
    private fun renderMonthlyTable(trend: List<MonthTotal>) {
        monthRows.removeAllViews()
        val incomeByMonth = trend.filter { it.type == Tx.INCOME }.associateBy { it.ym }
        val expenseByMonth = trend.filter { it.type == Tx.EXPENSE }.associateBy { it.ym }

        val yearCal = Calendar.getInstance().apply { timeInMillis = yearAnchor }
        val isCurrentYear = yearCal.get(Calendar.YEAR) == Calendar.getInstance().get(Calendar.YEAR)
        val monthCount = if (isCurrentYear) Calendar.getInstance().get(Calendar.MONTH) + 1 else 12

        for (m in 1..monthCount) {
            val keyCal = Calendar.getInstance().apply {
                timeInMillis = yearAnchor
                set(Calendar.MONTH, m - 1)
                set(Calendar.DAY_OF_MONTH, 1)
            }
            val ym = DateUtils.formatYmShort(keyCal.timeInMillis)
            val expense = expenseByMonth[ym]?.total ?: 0L
            val income = incomeByMonth[ym]?.total ?: 0L
            val balance = income - expense

            val row = layoutInflater.inflate(R.layout.item_month_balance, monthRows, false)
            row.findViewById<TextView>(R.id.col_month).text = "${m}月"
            row.findViewById<TextView>(R.id.col_expense).text = "¥" + MoneyFormatter.format(expense)
            row.findViewById<TextView>(R.id.col_income).text = "¥" + MoneyFormatter.format(income)
            val balanceView = row.findViewById<TextView>(R.id.col_balance)
            balanceView.text = (if (balance < 0) "-" else "") + "¥" + MoneyFormatter.format(kotlin.math.abs(balance))
            balanceView.setTextColor(
                ContextCompat.getColor(
                    requireContext(),
                    if (balance < 0) R.color.expense else R.color.primary
                )
            )
            monthRows.addView(row)
        }
    }

    // ---------- 趋势折线图 ----------

    private fun setupLineChart() {
        lineChart.description.isEnabled = false
        lineChart.setTouchEnabled(false)
        lineChart.legend.isEnabled = true
        lineChart.legend.textSize = 11f
        lineChart.legend.textColor = ContextCompat.getColor(requireContext(), R.color.text_secondary)
        lineChart.legend.verticalAlignment = com.github.mikephil.charting.components.Legend.LegendVerticalAlignment.TOP
        lineChart.legend.horizontalAlignment = com.github.mikephil.charting.components.Legend.LegendHorizontalAlignment.RIGHT
        lineChart.legend.orientation = com.github.mikephil.charting.components.Legend.LegendOrientation.HORIZONTAL

        val xAxis = lineChart.xAxis
        xAxis.position = XAxis.XAxisPosition.BOTTOM
        xAxis.setDrawGridLines(false)
        xAxis.granularity = 1f
        xAxis.textColor = ContextCompat.getColor(requireContext(), R.color.text_secondary)
        xAxis.textSize = 10f

        val left = lineChart.axisLeft
        left.axisMinimum = 0f
        left.textColor = ContextCompat.getColor(requireContext(), R.color.text_secondary)
        left.textSize = 10f
        left.gridColor = ContextCompat.getColor(requireContext(), R.color.divider)
        // 数值自适应：日粒度金额小，整数格式会全变 0
        left.valueFormatter = object : ValueFormatter() {
            override fun getAxisLabel(value: Float, axis: AxisBase?): String = when {
                value >= 10000f -> String.format(Locale.CHINA, "%.1f万", value / 10000f)
                value >= 100f -> String.format(Locale.CHINA, "%.0f", value)
                value >= 1f -> String.format(Locale.CHINA, "%.1f", value)
                else -> String.format(Locale.CHINA, "%.2f", value)
            }
        }
        lineChart.axisRight.isEnabled = false
    }

    private fun renderTrend(buckets: List<TrendBucket>, trend: List<MonthTotal>) {
        val incomeByKey = trend.filter { it.type == Tx.INCOME }.associateBy { it.ym }
        val expenseByKey = trend.filter { it.type == Tx.EXPENSE }.associateBy { it.ym }
        val labels = buckets.map { it.label }
        val incomeEntries = buckets.mapIndexed { i, b ->
            Entry(i.toFloat(), (incomeByKey[b.key]?.total ?: 0L) / 100f)
        }
        val expenseEntries = buckets.mapIndexed { i, b ->
            Entry(i.toFloat(), (expenseByKey[b.key]?.total ?: 0L) / 100f)
        }

        // 全量标签 + 受控 labelCount（MPAndroidChart 会 clamp 到 25 并自行选刻度间隔），
        // 只对整数刻度返回标签，其余给空串
        lineChart.xAxis.valueFormatter = object : ValueFormatter() {
            override fun getAxisLabel(value: Float, axis: AxisBase?): String {
                val index = Math.round(value)
                if (index !in labels.indices) return ""
                return if (Math.abs(value - index) > 0.01f) "" else labels[index]
            }
        }
        lineChart.xAxis.labelCount =
            if (labels.isEmpty()) 2 else maxOf(2, Math.round((labels.size - 1) / 5f))

        val incomeColor = ContextCompat.getColor(requireContext(), R.color.income)
        val expenseColor = ContextCompat.getColor(requireContext(), R.color.expense)

        val incomeSet = LineDataSet(incomeEntries, getString(R.string.income)).apply {
            color = incomeColor
            setCircleColor(incomeColor)
            circleRadius = 3.5f
            lineWidth = 2.5f
            mode = LineDataSet.Mode.LINEAR
            setDrawValues(false)
            setDrawFilled(true)
            fillColor = incomeColor
            fillAlpha = 30
        }
        val expenseSet = LineDataSet(expenseEntries, getString(R.string.expense)).apply {
            color = expenseColor
            setCircleColor(expenseColor)
            circleRadius = 3.5f
            lineWidth = 2.5f
            mode = LineDataSet.Mode.LINEAR
            setDrawValues(false)
            setDrawFilled(true)
            fillColor = expenseColor
            fillAlpha = 30
        }

        lineChart.data = LineData(incomeSet, expenseSet)
        lineChart.invalidate()
    }

    companion object {
        /** 环形图最多 4 类 + 其他（5 个标签排两列不拥挤），完整分类在下方明细 */
        private const val TOP_N = 4
        private val OTHER_COLOR = Color.parseColor("#A89D91")

        /** 自定义区间：跨度 ≤45 天按日分桶，否则按月 */
        private const val DAILY_BUCKET_MAX_DAYS = 45

        /** 自定义区间最大跨度（天）：5 年，防按月分桶超长 */
        private const val MAX_CUSTOM_SPAN_DAYS = 1826

        private const val MODE_MONTH = 0
        private const val MODE_YEAR = 1
        private const val MODE_CUSTOM = 2

        private const val KEY_MODE = "stats_mode"
        private const val KEY_MONTH_ANCHOR = "stats_month_anchor"
        private const val KEY_YEAR_ANCHOR = "stats_year_anchor"
        private const val KEY_CUSTOM_START = "stats_custom_start"
        private const val KEY_CUSTOM_END = "stats_custom_end"

        /** 清爽柔和的分类色板：与米白背景、墨绿主题协调，块与块之间区分度高 */
        private val PIE_COLORS = listOf(
            Color.parseColor("#4E9C88"), // 青绿
            Color.parseColor("#E3A158"), // 杏橙
            Color.parseColor("#6A8CB8"), // 雾蓝
            Color.parseColor("#D2817A"), // 豆沙红
            Color.parseColor("#9B87B9")  // 灰紫
        )
    }
}

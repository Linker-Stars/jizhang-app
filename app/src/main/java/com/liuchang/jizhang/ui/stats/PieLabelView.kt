package com.liuchang.jizhang.ui.stats

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.text.TextPaint
import android.text.TextUtils
import android.util.AttributeSet
import android.view.View
import androidx.core.content.ContextCompat
import com.liuchang.jizhang.R
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * 环形图外置标签层：为每个切片画「分类名 + 百分比」两行文字，
 * 用与切片同色的细指引线连回对应扇形。
 *
 * 排版规则：
 * - 按切片中角落在左半圆还是右半圆，分到左右两列；
 * - 每列按理想高度排序后做防重叠排版（最小行距 + 上下边界约束），
 *   饼图顶部/底部的切片也不会让文字叠在一起；
 * - 名称过长自动省略号，百分比放不下时按比例缩小；
 * - 占比 < 1% 的小切片不标注，具体数值在下方分类明细里可查。
 */
class PieLabelView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    data class Slice(
        val name: String,
        val percentText: String,
        val sweepDegrees: Float,
        val color: Int
    )

    private val density = resources.displayMetrics.density
    private val scaledDensity = resources.displayMetrics.scaledDensity

    private val namePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = NAME_TEXT_SIZE_SP * scaledDensity
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.NORMAL)
        color = ContextCompat.getColor(context, R.color.text_primary)
    }

    private val percentPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = PERCENT_TEXT_SIZE_SP * scaledDensity
        typeface = Typeface.DEFAULT_BOLD
    }

    private val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1f * density
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
        // 中性灰细线：指引线不抢色，标签的百分比文字才用切片色呼应
        color = ContextCompat.getColor(context, R.color.text_secondary)
        alpha = 120
    }

    private var slices: List<Slice> = emptyList()

    /** 环形外半径（像素），由统计页在布局完成后传入 */
    private var chartRadiusPx = 0f

    fun setSlices(newSlices: List<Slice>) {
        slices = newSlices
        invalidate()
    }

    fun setChartRadius(radiusPx: Float) {
        if (chartRadiusPx == radiusPx) return
        chartRadiusPx = radiusPx
        invalidate()
    }

    /** 一个待排版的标签 */
    private class Label(
        val slice: Slice,
        val rightSide: Boolean,
        val anchorX: Float,
        val elbowX: Float,
        val sliceX: Float,
        val sliceY: Float,
        val desiredY: Float
    ) {
        var y: Float = desiredY
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        if (slices.isEmpty() || chartRadiusPx <= 0f || width == 0 || height == 0) return

        val cx = width / 2f
        val cy = height / 2f
        val radius = chartRadiusPx

        val nameFm = namePaint.fontMetrics
        val pctFm = percentPaint.fontMetrics
        val nameH = nameFm.descent - nameFm.ascent
        val pctH = pctFm.descent - pctFm.ascent
        val lineGap = 2f * density
        val blockH = nameH + lineGap + pctH
        val minGap = blockH + 6f * density
        val edgePad = 6f * density

        val elbowGap = 10f * density
        val textGap = 6f * density
        val anchorOffset = radius + elbowGap + textGap
        val maxTextWidth = width / 2f - anchorOffset - 4f * density
        if (maxTextWidth <= 0f) return

        // 1. 计算每块饼对应标签的理想位置，并按左右分列
        val labels = ArrayList<Label>(slices.size)
        var startAngle = -90f // MPAndroidChart 从 12 点方向顺时针画
        for (slice in slices) {
            val sweep = slice.sweepDegrees
            val midAngle = startAngle + sweep / 2f
            startAngle += sweep
            if (sweep < MIN_SWEEP_DEGREES) continue

            val rad = Math.toRadians(midAngle.toDouble())
            val cosV = cos(rad).toFloat()
            val sinV = sin(rad).toFloat()
            val rightSide = cosV >= 0f
            val sign = if (rightSide) 1f else -1f
            labels += Label(
                slice = slice,
                rightSide = rightSide,
                anchorX = cx + sign * anchorOffset,
                elbowX = cx + sign * (radius + elbowGap),
                sliceX = cx + cosV * (radius + 1.5f * density),
                sliceY = cy + sinV * (radius + 1.5f * density),
                desiredY = cy + sinV * radius * 0.88f
            )
        }
        if (labels.isEmpty()) return

        // 2. 左右两列各自防重叠：向下推开，越界后整体回收
        val topLimit = edgePad + blockH / 2f
        val bottomLimit = height - edgePad - blockH / 2f
        for (rightSide in booleanArrayOf(true, false)) {
            val column = labels.filter { it.rightSide == rightSide }.sortedBy { it.desiredY }
            if (column.isEmpty()) continue

            val ys = FloatArray(column.size)
            for (i in column.indices) {
                ys[i] = if (i == 0) {
                    column[i].desiredY.coerceIn(topLimit, bottomLimit)
                } else {
                    max(column[i].desiredY, ys[i - 1] + minGap)
                }
            }
            val overflow = ys.last() - bottomLimit
            if (overflow > 0f) {
                for (i in ys.indices) ys[i] -= overflow
            }
            for (i in column.size - 2 downTo 0) {
                ys[i] = min(ys[i], ys[i + 1] - minGap)
            }
            for (i in column.indices) {
                column[i].y = ys[i].coerceIn(topLimit, bottomLimit)
            }
        }

        // 3. 先画指引线（中性灰细线，压在文字下方）
        for (label in labels) {
            val lineEndX = label.anchorX + if (label.rightSide) -3f * density else 3f * density
            canvas.drawLine(label.sliceX, label.sliceY, label.elbowX, label.y, linePaint)
            canvas.drawLine(label.elbowX, label.y, lineEndX, label.y, linePaint)
        }

        // 4. 文字：分类名在上、百分比在下；左侧列右对齐，右侧列左对齐
        val basePctSize = PERCENT_TEXT_SIZE_SP * scaledDensity
        for (label in labels) {
            val align = if (label.rightSide) Paint.Align.LEFT else Paint.Align.RIGHT
            namePaint.textAlign = align
            percentPaint.textAlign = align

            val name = TextUtils.ellipsize(
                label.slice.name, namePaint, maxTextWidth, TextUtils.TruncateAt.END
            ).toString()
            val blockTop = label.y - blockH / 2f
            canvas.drawText(name, label.anchorX, blockTop - nameFm.ascent, namePaint)

            // 百分比太宽时等比缩小，保证不出视图
            percentPaint.textSize = basePctSize
            val pctText = label.slice.percentText
            val measured = percentPaint.measureText(pctText)
            if (measured > maxTextWidth && measured > 0f) {
                percentPaint.textSize = basePctSize * maxTextWidth / measured
            }
            percentPaint.color = label.slice.color
            val fm = percentPaint.fontMetrics
            val pctLineCenterY = blockTop + nameH + lineGap + pctH / 2f
            canvas.drawText(
                pctText,
                label.anchorX,
                pctLineCenterY - (fm.ascent + fm.descent) / 2f,
                percentPaint
            )
        }
    }

    companion object {
        /** 占比小于 1% 的切片不画标签，避免标签挤爆（具体数值在下方明细里） */
        private const val MIN_SWEEP_DEGREES = 3.6f

        private const val NAME_TEXT_SIZE_SP = 13f
        private const val PERCENT_TEXT_SIZE_SP = 12.5f
    }
}

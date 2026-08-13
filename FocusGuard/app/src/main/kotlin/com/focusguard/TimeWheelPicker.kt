package com.focusguard

import android.animation.ValueAnimator
import android.annotation.SuppressLint
import android.content.Context
import android.graphics.*
import android.os.VibrationEffect
import android.os.Vibrator
import android.util.AttributeSet
import android.util.TypedValue
import android.view.MotionEvent
import android.view.VelocityTracker
import android.view.View
import android.view.animation.DecelerateInterpolator
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sign

class TimeWheelPicker @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyle: Int = 0
) : View(context, attrs, defStyle) {

    // 可选值：1~120 分钟
    private val items = (1..120).map { it }
    private var selectedIndex = 14 // 默认 15 分钟

    private val itemHeightPx = dpToPx(54f)
    private val visibleItemCount = 5

    // 画笔：普通项
    private val normalPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#9090B0")
        textAlign = Paint.Align.CENTER
        textSize = dpToPx(17f)
        typeface = Typeface.create("sans-serif", Typeface.NORMAL)
    }

    // 画笔：选中项
    private val selectedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#7C4DFF")
        textAlign = Paint.Align.CENTER
        textSize = dpToPx(21f)
        typeface = Typeface.create("sans-serif", Typeface.BOLD)
    }

    // 选中框
    private val selectorBgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#1E1428")
        style = Paint.Style.FILL
    }
    private val selectorBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#7C4DFF")
        style = Paint.Style.STROKE
        strokeWidth = dpToPx(1.5f)
    }

    // 渐变遮罩
    private val fadePaint = Paint()
    private var fadeShader: LinearGradient? = null

    // 滚动状态
    private var scrollOffset = selectedIndex * itemHeightPx  // 当前滚动量（px）
    private var lastTouchY = 0f
    private var velocityTracker: VelocityTracker? = null
    private var scrollAnimator: ValueAnimator? = null

    // 震动
    private val vibrator = context.getSystemService(Vibrator::class.java)
    private var lastHapticIndex = selectedIndex

    var onValueChanged: ((minutes: Int) -> Unit)? = null

    private fun dpToPx(dp: Float) =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_DIP, dp, resources.displayMetrics)

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val h = (itemHeightPx * visibleItemCount).toInt()
        setMeasuredDimension(MeasureSpec.getSize(widthMeasureSpec), h)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        fadeShader = LinearGradient(
            0f, 0f, 0f, h.toFloat(),
            intArrayOf(
                Color.parseColor("#F50D0D18"),
                Color.TRANSPARENT,
                Color.TRANSPARENT,
                Color.parseColor("#F50D0D18")
            ),
            floatArrayOf(0f, 0.28f, 0.72f, 1f),
            Shader.TileMode.CLAMP
        )
        fadePaint.shader = fadeShader
    }

    override fun onDraw(canvas: Canvas) {
        val cx = width / 2f
        val cy = height / 2f
        val selectorTop = cy - itemHeightPx / 2f
        val selectorBot = cy + itemHeightPx / 2f
        val r = dpToPx(14f)

        // 选中背景框
        canvas.drawRoundRect(dpToPx(12f), selectorTop, width - dpToPx(12f), selectorBot, r, r, selectorBgPaint)
        canvas.drawRoundRect(dpToPx(12f), selectorTop, width - dpToPx(12f), selectorBot, r, r, selectorBorderPaint)

        // 绘制每个文字项
        val firstIdx = ((scrollOffset - itemHeightPx * 3) / itemHeightPx).toInt().coerceAtLeast(0)
        val lastIdx = ((scrollOffset + itemHeightPx * 3) / itemHeightPx).toInt().coerceAtMost(items.size - 1)

        for (i in firstIdx..lastIdx) {
            val itemCenterY = cy + (i * itemHeightPx - scrollOffset)
            val dist = abs(itemCenterY - cy) / (itemHeightPx * 2.5f)
            val alpha = ((1f - dist).coerceIn(0f, 1f) * 255).toInt()

            val isSelected = i == selectedIndex
            val paint = if (isSelected) selectedPaint else normalPaint
            paint.alpha = alpha

            val label = "${items[i]} 分钟"
            val fm = paint.fontMetrics
            val textY = itemCenterY - (fm.ascent + fm.descent) / 2f
            canvas.drawText(label, cx, textY, paint)
        }

        // 边缘渐变遮罩
        canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), fadePaint)
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.action) {
            MotionEvent.ACTION_DOWN -> {
                // 告诉父级 ScrollView：不要拦截，让我来处理滑动
                parent?.requestDisallowInterceptTouchEvent(true)
                scrollAnimator?.cancel()
                velocityTracker?.recycle()
                velocityTracker = VelocityTracker.obtain()
                velocityTracker?.addMovement(event)
                lastTouchY = event.y
            }

            MotionEvent.ACTION_MOVE -> {
                velocityTracker?.addMovement(event)
                val dy = lastTouchY - event.y
                val newOffset = (scrollOffset + dy).coerceIn(0f, (items.size - 1) * itemHeightPx)
                scrollOffset = newOffset
                lastTouchY = event.y

                val newIdx = (scrollOffset / itemHeightPx).roundToInt().coerceIn(0, items.size - 1)
                if (newIdx != selectedIndex) {
                    selectedIndex = newIdx
                    triggerHaptic()
                    onValueChanged?.invoke(items[selectedIndex])
                }
                invalidate()
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                // 归还控制权给父级 ScrollView
                parent?.requestDisallowInterceptTouchEvent(false)
                velocityTracker?.addMovement(event)
                velocityTracker?.computeCurrentVelocity(1000)
                val vy = velocityTracker?.yVelocity ?: 0f
                velocityTracker?.recycle()
                velocityTracker = null
                flingAndSnap(-vy)
            }
        }
        return true
    }

    private fun flingAndSnap(velocityPxPerSec: Float) {
        // 用速度估算落点
        val flingDuration = 350L
        val flingDistance = velocityPxPerSec * (flingDuration / 1000f) * 0.4f
        val rawTarget = scrollOffset + flingDistance
        val targetIndex = (rawTarget / itemHeightPx).roundToInt().coerceIn(0, items.size - 1)
        val targetOffset = targetIndex * itemHeightPx

        scrollAnimator?.cancel()
        scrollAnimator = ValueAnimator.ofFloat(scrollOffset, targetOffset).apply {
            duration = (150 + abs(targetOffset - scrollOffset) * 0.4f).toLong().coerceAtMost(500)
            interpolator = DecelerateInterpolator(2f)
            addUpdateListener { anim ->
                val newOffset = anim.animatedValue as Float
                scrollOffset = newOffset.coerceIn(0f, (items.size - 1) * itemHeightPx)
                val newIdx = (scrollOffset / itemHeightPx).roundToInt().coerceIn(0, items.size - 1)
                if (newIdx != selectedIndex) {
                    selectedIndex = newIdx
                    triggerHaptic()
                    onValueChanged?.invoke(items[selectedIndex])
                }
                invalidate()
            }
        }
        scrollAnimator?.start()
    }

    private fun triggerHaptic() {
        try {
            vibrator?.vibrate(VibrationEffect.createOneShot(5, 25))
        } catch (_: Exception) {}
    }

    fun setSelectedMinutes(minutes: Int) {
        val idx = (minutes - 1).coerceIn(0, items.size - 1)
        selectedIndex = idx
        scrollOffset = idx * itemHeightPx
        invalidate()
        onValueChanged?.invoke(items[selectedIndex])
    }

    fun getSelectedMinutes() = items[selectedIndex]
}

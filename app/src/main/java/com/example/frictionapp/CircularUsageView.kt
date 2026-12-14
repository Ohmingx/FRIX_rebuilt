package com.example.frictionapp

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View
import android.view.animation.DecelerateInterpolator
import kotlin.math.min

/**
 * Neo-brutalist circular usage gauge:
 * - Outer purple ring with concentric black borders
 * - Inner pure white circle
 * - Active usage progress drawn in WHITE sweeping smoothly clockwise from 12 o'clock
 */
class CircularUsageView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    private var targetFraction = 0f
    private var animatedFraction = 0f
    private var progressAnimator: ValueAnimator? = null

    private val density = resources.displayMetrics.density
    private val ringWidth = 24f * density
    private val strokeWidth = 2.5f * density
    private val thinStrokeWidth = 1.2f * density

    private val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.BLACK
        style = Paint.Style.FILL
    }

    private val purpleRingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#DF6BFF")
        style = Paint.Style.STROKE
        strokeWidth = ringWidth
    }

    private val whiteProgressPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        style = Paint.Style.STROKE
        strokeWidth = ringWidth * 0.54f
        strokeCap = Paint.Cap.ROUND
    }

    private val whiteProgressOutlinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.BLACK
        style = Paint.Style.STROKE
        strokeWidth = ringWidth * 0.54f + strokeWidth * 1.4f
        strokeCap = Paint.Cap.ROUND
    }

    private val blackBorderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.BLACK
        style = Paint.Style.STROKE
        strokeWidth = strokeWidth
    }

    private val concentricLinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.BLACK
        style = Paint.Style.STROKE
        strokeWidth = thinStrokeWidth
    }

    private val whiteFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE
        style = Paint.Style.FILL
    }

    private val arcBounds = RectF()

    fun setProgress(usageSeconds: Long, limitSeconds: Long) {
        val fraction = if (limitSeconds > 0L) {
            (usageSeconds.toFloat() / limitSeconds.toFloat()).coerceIn(0f, 1f)
        } else {
            0f
        }
        if (targetFraction == fraction) return
        targetFraction = fraction

        progressAnimator?.cancel()
        progressAnimator = ValueAnimator.ofFloat(animatedFraction, targetFraction).apply {
            duration = 350L
            interpolator = DecelerateInterpolator()
            addUpdateListener { anim ->
                this@CircularUsageView.animatedFraction = anim.animatedValue as Float
                invalidate()
            }
            start()
        }
    }

    override fun onDetachedFromWindow() {
        progressAnimator?.cancel()
        super.onDetachedFromWindow()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        val shadowOffset = 4f * density
        val size = min(w, h) - shadowOffset * 2f - strokeWidth * 2f
        val outerRadius = size / 2f
        val cx = w / 2f - shadowOffset * 0.5f
        val cy = h / 2f - shadowOffset * 0.5f

        val ringCenterRadius = outerRadius - ringWidth / 2f
        val innerRadius = outerRadius - ringWidth

        // 1. Hard black drop shadow behind the outer circle
        canvas.drawCircle(cx + shadowOffset, cy + shadowOffset, outerRadius, shadowPaint)

        // 2. White inner circle background
        canvas.drawCircle(cx, cy, innerRadius, whiteFillPaint)

        // 3. Outer purple ring track
        arcBounds.set(
            cx - ringCenterRadius,
            cy - ringCenterRadius,
            cx + ringCenterRadius,
            cy + ringCenterRadius
        )
        canvas.drawArc(arcBounds, 0f, 360f, false, purpleRingPaint)

        // 4. Concentric black ring lines
        canvas.drawCircle(cx, cy, outerRadius - ringWidth * 0.3f, concentricLinePaint)
        canvas.drawCircle(cx, cy, outerRadius - ringWidth * 0.7f, concentricLinePaint)

        // 5. Monitored usage arc in WHITE (minimum 6 deg pill at 12 o'clock when 0%)
        val sweepAngle = (animatedFraction * 360f).coerceAtLeast(6f)
        canvas.drawArc(arcBounds, -90f, sweepAngle, false, whiteProgressOutlinePaint)
        canvas.drawArc(arcBounds, -90f, sweepAngle, false, whiteProgressPaint)

        // 6. Crisp black outer and inner ring borders
        canvas.drawCircle(cx, cy, outerRadius, blackBorderPaint)
        canvas.drawCircle(cx, cy, innerRadius, blackBorderPaint)
    }
}

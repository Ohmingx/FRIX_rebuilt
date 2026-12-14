package com.example.frictionapp

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.util.AttributeSet
import androidx.appcompat.widget.AppCompatTextView

/**
 * TextView that draws a hard black offset shadow, thick black outline, and purple fill
 * to match the neo-brutalist pop-art display typography.
 */
class OutlinedDisplayTextView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : AppCompatTextView(context, attrs, defStyleAttr) {

    private val strokeWidthPx = 4f * resources.displayMetrics.density
    private val shadowOffsetPx = 2f * resources.displayMetrics.density

    override fun onDraw(canvas: Canvas) {
        val originalColor = currentTextColor
        val paint = paint

        // 1. Hard black offset shadow
        paint.style = Paint.Style.FILL_AND_STROKE
        paint.strokeWidth = strokeWidthPx
        paint.strokeJoin = Paint.Join.ROUND
        setTextColor(Color.BLACK)
        canvas.save()
        canvas.translate(shadowOffsetPx, shadowOffsetPx)
        super.onDraw(canvas)
        canvas.restore()

        // 2. Crisp black outline
        paint.style = Paint.Style.STROKE
        paint.strokeWidth = strokeWidthPx
        paint.strokeJoin = Paint.Join.ROUND
        setTextColor(Color.BLACK)
        super.onDraw(canvas)

        // 3. Purple fill
        paint.style = Paint.Style.FILL
        setTextColor(originalColor)
        super.onDraw(canvas)
    }
}

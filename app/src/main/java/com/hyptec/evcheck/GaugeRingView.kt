package com.hyptec.evcheck

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.util.AttributeSet
import android.view.View
import androidx.core.content.ContextCompat

class GaugeRingView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null
) : View(context, attrs) {

    private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        color = ContextCompat.getColor(context, R.color.ring_track)
    }

    private val progressPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        color = ContextCompat.getColor(context, R.color.accent_green)
    }

    private val arcRect = RectF()
    private var progressFraction: Float? = null

    fun setProgress(fraction: Float?, accentColorHex: Int) {
        progressFraction = fraction?.coerceIn(0f, 1f)
        progressPaint.color = accentColorHex
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val stroke = resources.displayMetrics.density * 11f
        trackPaint.strokeWidth = stroke
        progressPaint.strokeWidth = stroke

        val pad = stroke / 2f + resources.displayMetrics.density * 4f
        arcRect.set(pad, pad, width - pad, height - pad)

        canvas.drawArc(arcRect, 0f, 360f, false, trackPaint)

        val frac = progressFraction ?: return
        if (frac > 0f) {
            canvas.drawArc(arcRect, -90f, frac * 360f, false, progressPaint)
        }
    }
}

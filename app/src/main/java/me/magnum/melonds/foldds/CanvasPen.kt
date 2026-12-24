package me.magnum.melonds.foldds

import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.Shader
import android.graphics.Typeface

/** Draws the console artwork to an Android canvas. */
class CanvasPen(var canvas: Canvas) : Pen {
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.DITHER_FLAG)
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        textAlign = Paint.Align.CENTER
    }
    private val erasePaint = Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR) }

    private fun paintFor(fill: Fill) = fillPaint.apply {
        when (fill) {
            is Fill.Solid -> {
                shader = null
                color = fill.color
            }
            is Fill.Linear -> {
                color = ConsoleSkin.BLACK
                shader = LinearGradient(fill.x0, fill.y0, fill.x1, fill.y1, fill.from, fill.to, Shader.TileMode.CLAMP)
            }
            is Fill.Radial -> {
                color = ConsoleSkin.BLACK
                shader = RadialGradient(fill.x, fill.y, fill.radius, fill.center, fill.edge, Shader.TileMode.CLAMP)
            }
        }
    }

    override fun roundRect(box: Box, radius: Float, fill: Fill) {
        if (radius <= 0f) {
            canvas.drawRect(box.left, box.top, box.right, box.bottom, paintFor(fill))
        } else {
            canvas.drawRoundRect(box.left, box.top, box.right, box.bottom, radius, radius, paintFor(fill))
        }
    }

    override fun strokeRoundRect(box: Box, radius: Float, color: Int, strokeWidth: Float) {
        strokePaint.color = color
        strokePaint.strokeWidth = strokeWidth
        canvas.drawRoundRect(box.left, box.top, box.right, box.bottom, radius, radius, strokePaint)
    }

    override fun circle(x: Float, y: Float, radius: Float, fill: Fill) {
        canvas.drawCircle(x, y, radius, paintFor(fill))
    }

    override fun strokeCircle(x: Float, y: Float, radius: Float, color: Int, strokeWidth: Float) {
        strokePaint.color = color
        strokePaint.strokeWidth = strokeWidth
        canvas.drawCircle(x, y, radius, strokePaint)
    }

    override fun text(text: String, x: Float, y: Float, size: Float, color: Int) {
        textPaint.color = color
        textPaint.textSize = size
        canvas.drawText(text, x, y - (textPaint.ascent() + textPaint.descent()) / 2f, textPaint)
    }

    override fun erase(box: Box) {
        canvas.drawRect(box.left, box.top, box.right, box.bottom, erasePaint)
    }
}

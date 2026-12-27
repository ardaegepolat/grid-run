package com.kriagames.gridrun.ui

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF

/**
 * Zero-allocation shared renderer for tactile 3D blocks and recessed empty cells.
 */
object BlockRenderer {

    private val rect = RectF()
    private val highlightRect = RectF()
    private val shadowRect = RectF()

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }

    fun drawEmptyCell(
        canvas: Canvas,
        x: Float,
        y: Float,
        size: Float,
        emptyColor: Int,
        borderColor: Int,
        pad: Float
    ) {
        val inner = size - pad * 2f
        val rx = x + pad
        val ry = y + pad
        val r = inner * 0.14f

        rect.set(rx, ry, rx + inner, ry + inner)
        fillPaint.color = emptyColor
        canvas.drawRoundRect(rect, r, r, fillPaint)

        // Inner top shadow for recessed depth
        highlightRect.set(rx + 1f, ry + 1f, rx + inner - 1f, ry + (inner * 0.12f).coerceAtLeast(3f))
        fillPaint.color = 0x66000000
        canvas.drawRoundRect(highlightRect, r * 0.7f, r * 0.7f, fillPaint)

        // Sleek border
        strokePaint.color = borderColor
        strokePaint.strokeWidth = (size * 0.025f).coerceAtLeast(1f)
        canvas.drawRoundRect(rect, r, r, strokePaint)
    }

    fun drawBlock(
        canvas: Canvas,
        x: Float,
        y: Float,
        size: Float,
        color: Int,
        pad: Float,
        strokeColor: Int = 0,
        isGlow: Boolean = false,
        glowPulse: Float = 0f,
        alpha: Int = 255
    ) {
        val inner = size - pad * 2f
        val rx = x + pad
        val ry = y + pad
        val r = inner * 0.16f

        rect.set(rx, ry, rx + inner, ry + inner)

        // Base block color
        fillPaint.color = if (alpha < 255) {
            Color.argb(
                ((Color.alpha(color) * alpha) / 255).coerceIn(0, 255),
                Color.red(color),
                Color.green(color),
                Color.blue(color)
            )
        } else {
            color
        }
        canvas.drawRoundRect(rect, r, r, fillPaint)

        // Subtle top bevel highlight
        val bevelAlpha = ((if (isGlow) 82 else 56) * alpha) / 255
        highlightRect.set(rx + 1f, ry + 1f, rx + inner - 1f, ry + inner * 0.35f)
        fillPaint.color = Color.argb(bevelAlpha.coerceIn(0, 255), 255, 255, 255)
        canvas.drawRoundRect(highlightRect, r * 0.8f, r * 0.8f, fillPaint)

        // Subtle bottom inner shadow
        val shadowAlpha = (56 * alpha) / 255
        shadowRect.set(rx + 1f, ry + inner * 0.75f, rx + inner - 1f, ry + inner - 1f)
        fillPaint.color = Color.argb(shadowAlpha.coerceIn(0, 255), 0, 0, 0)
        canvas.drawRoundRect(shadowRect, r * 0.7f, r * 0.7f, fillPaint)

        if (isGlow) {
            val sheenAlpha = ((30 + 20 * glowPulse) * alpha / 255f).toInt().coerceIn(0, 255)
            fillPaint.color = Color.argb(sheenAlpha, 255, 255, 255)
            canvas.drawRoundRect(rect, r, r, fillPaint)

            strokePaint.color = Color.argb(((165 + 45 * glowPulse) * alpha / 255f).toInt().coerceIn(0, 255), 255, 255, 255)
            strokePaint.strokeWidth = (size * 0.036f).coerceAtLeast(1.5f)
            canvas.drawRoundRect(rect, r, r, strokePaint)
        } else if (strokeColor != 0) {
            strokePaint.color = strokeColor
            strokePaint.strokeWidth = (size * 0.042f).coerceAtLeast(1.8f)
            canvas.drawRoundRect(rect, r, r, strokePaint)
        }
    }

    fun withAlpha(color: Int, alphaFraction: Float): Int {
        val a = (alphaFraction.coerceIn(0f, 1f) * 255f).toInt()
        return Color.argb(a, Color.red(color), Color.green(color), Color.blue(color))
    }
}

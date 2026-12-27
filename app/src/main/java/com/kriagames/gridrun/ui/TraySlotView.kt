package com.kriagames.gridrun.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.os.SystemClock
import android.view.View
import com.kriagames.gridrun.engine.PieceTemplate
import com.kriagames.gridrun.theme.GameTheme
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/**
 * Single piece slot inside the 3-piece tray with adaptive sizing
 * and misty smoke puff regeneration animation.
 */
class TraySlotView(context: Context, val slotIndex: Int) : View(context) {

    var theme: GameTheme = GameTheme.MODERN_DARK
        set(value) {
            field = value
            invalidate()
        }

    var piece: PieceTemplate? = null
        set(value) {
            field = value
            invalidate()
        }

    var isBeingDragged: Boolean = false
        set(value) {
            field = value
            invalidate()
        }

    private val density = context.resources.displayMetrics.density
    private val slotRect = RectF()
    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 1f * density
    }
    private val smokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val radius = 18f * density

    private class SmokePuff(
        val cx: Float,
        val cy: Float,
        val dx: Float,
        val dy: Float,
        val baseRadius: Float,
        val startTime: Long,
        val durationMs: Long
    )

    private val puffs = ArrayList<SmokePuff>(6)
    private var popStartTime = 0L

    fun triggerSpawnAnimation(delayMs: Long) {
        postDelayed({
            popStartTime = SystemClock.uptimeMillis()
            puffs.clear()
            val cx = width / 2f
            val cy = height / 2f
            val now = popStartTime
            for (i in 0 until 5) {
                val angle = (i / 5.0) * Math.PI * 2.0 + (Random.nextDouble() - 0.5) * 0.5
                val dist = (6f + Random.nextFloat() * 12f) * density
                val dx = (cos(angle) * (14f + Random.nextFloat() * 14f) * density).toFloat()
                val dy = -(12f + Random.nextFloat() * 16f) * density
                val r = (14f + Random.nextFloat() * 10f) * density
                puffs.add(SmokePuff((cx + cos(angle) * dist).toFloat(), (cy + sin(angle) * dist).toFloat(), dx, dy, r, now, 500L))
            }
            postInvalidateOnAnimation()
        }, delayMs)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        slotRect.set(1f * density, 1f * density, w - 1f * density, h - 1f * density)
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        val t = theme
        bgPaint.color = t.bgSlot
        canvas.drawRoundRect(slotRect, radius, radius, bgPaint)

        borderPaint.color = t.borderSubtle
        canvas.drawRoundRect(slotRect, radius, radius, borderPaint)

        val now = SystemClock.uptimeMillis()
        var animating = false

        // Draw smoke puffs
        val pIt = puffs.iterator()
        while (pIt.hasNext()) {
            val puff = pIt.next()
            val p = (now - puff.startTime).toFloat() / puff.durationMs
            if (p >= 1f) {
                pIt.remove()
                continue
            }
            animating = true
            val eased = 1f - (1f - p) * (1f - p)
            val x = puff.cx + puff.dx * eased
            val y = puff.cy + puff.dy * eased
            val r = puff.baseRadius * (0.4f + 0.9f * eased)
            val alpha = if (p < 0.25f) p / 0.25f * 0.36f else (1f - p) / 0.75f * 0.36f
            smokePaint.color = BlockRenderer.withAlpha(0xFFE2E8F0.toInt(), alpha)
            canvas.drawCircle(x, y, r, smokePaint)
        }

        val pce = piece
        if (pce != null) {
            var scale = 1f
            var alpha = if (isBeingDragged) 48 else 255

            if (popStartTime > 0L) {
                val p = (now - popStartTime).toFloat() / 420f
                if (p < 1f) {
                    animating = true
                    scale = if (p < 0.65f) {
                        0.65f + (p / 0.65f) * 0.40f
                    } else {
                        1.05f - ((p - 0.65f) / 0.35f) * 0.05f
                    }
                    alpha = (alpha * p.coerceIn(0f, 1f)).toInt()
                } else {
                    popStartTime = 0L
                }
            }

            val availW = w * 0.80f
            val availH = h * 0.78f
            val fit = min(availW / pce.width, availH / pce.height)
            val maxBlock = 23.5f * density
            val blockSize = min(fit, maxBlock)

            val totalW = pce.width * blockSize
            val totalH = pce.height * blockSize
            val startX = (w - totalW) / 2f
            val startY = (h - totalH) / 2f

            canvas.save()
            canvas.scale(scale, scale, w / 2f, h / 2f)
            for (i in 0 until pce.cellCount) {
                val x = startX + pce.cellCols[i] * blockSize
                val y = startY + pce.cellRows[i] * blockSize
                BlockRenderer.drawBlock(canvas, x, y, blockSize, pce.colorInt, 1.5f * density, alpha = alpha)
            }
            canvas.restore()
        }

        if (animating) {
            postInvalidateOnAnimation()
        }
    }
}

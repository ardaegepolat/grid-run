package com.kriagames.gridrun.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.os.SystemClock
import android.view.View
import com.kriagames.gridrun.engine.GameState
import com.kriagames.gridrun.engine.PieceTemplate
import kotlin.random.Random

/**
 * Full-screen overlay drawing:
 * - B6: Dragged piece with soft elevation drop shadow
 * - Flying score energy orbs & "+score (xCombo)" floater
 * - B5: Multi-line praise banner ("DOUBLE!", "TRIPLE!", "QUAD!", "MEGA!")
 */
class DragOverlayView(context: Context) : View(context) {

    private val density = context.resources.displayMetrics.density
    private val pad = 2f * density

    private var dragPiece: PieceTemplate? = null
    private var dragX: Float = 0f
    private var dragY: Float = 0f
    private var dragCellSize: Float = 0f

    private val shadowRect = RectF()
    private val shadowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = 0x45000000
    }
    private val orbPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFFBBF24.toInt()
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        textSize = 22f * density
        setShadowLayer(8f * density, 0f, 2f * density, 0xCC000000.toInt())
    }
    private val praisePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = 0xFFFFFFFF.toInt()
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        textSize = 28f * density
        letterSpacing = 0.08f
        setShadowLayer(12f * density, 0f, 3f * density, 0xD9000000.toInt())
    }

    private class EnergyOrb(
        val startX: Float,
        val startY: Float,
        val endX: Float,
        val endY: Float,
        val color: Int,
        val startTime: Long,
        val durationMs: Long
    )

    private class FloatingText(
        val text: String,
        val startX: Float,
        val startY: Float,
        val endX: Float,
        val endY: Float,
        val startTime: Long,
        val durationMs: Long
    )

    private class PraiseBanner(
        val text: String,
        val color: Int,
        val x: Float,
        val y: Float,
        val startTime: Long,
        val durationMs: Long = 950L
    )

    private val orbs = ArrayList<EnergyOrb>(12)
    private val floaters = ArrayList<FloatingText>(4)
    private val praises = ArrayList<PraiseBanner>(3)

    fun updateDrag(piece: PieceTemplate, overlayX: Float, overlayY: Float, cellSize: Float) {
        dragPiece = piece
        dragX = overlayX
        dragY = overlayY
        dragCellSize = cellSize
        invalidate()
    }

    fun clearDrag() {
        if (dragPiece != null) {
            dragPiece = null
            invalidate()
        }
    }

    fun spawnScoreFlyEffect(
        clearedCells: List<GameState.ClearedCell>,
        linesCleared: Int,
        gridOriginX: Float,
        gridOriginY: Float,
        cellSize: Float,
        targetX: Float,
        targetY: Float,
        scoreDelta: Int,
        comboCount: Int
    ) {
        if (clearedCells.isEmpty()) return
        val now = SystemClock.uptimeMillis()

        var avgX = 0f
        var avgY = 0f
        for (cell in clearedCells) {
            avgX += gridOriginX + (cell.col + 0.5f) * cellSize
            avgY += gridOriginY + (cell.row + 0.5f) * cellSize
        }
        avgX /= clearedCells.size
        avgY /= clearedCells.size

        val label = if (comboCount > 1) "+$scoreDelta (x$comboCount)" else "+$scoreDelta"
        floaters.add(FloatingText(label, avgX, avgY, targetX, targetY + 28f * density, now, 620L))

        // B5: Multi-line or high combo praise banner
        val praiseInfo = when {
            linesCleared >= 4 -> "MEGA!" to 0xFFF43F5E.toInt()
            linesCleared == 3 -> "TRIPLE!" to 0xFFA855F7.toInt()
            linesCleared == 2 -> "DOUBLE!" to 0xFF38BDF8.toInt()
            comboCount >= 3 -> "COMBO x$comboCount!" to 0xFFFBBF24.toInt()
            else -> null
        }
        if (praiseInfo != null) {
            val boardCenterX = gridOriginX + cellSize * 4f
            val boardCenterY = gridOriginY + cellSize * 3.6f
            praises.add(PraiseBanner(praiseInfo.first, praiseInfo.second, boardCenterX, boardCenterY, now))
        }

        val step = maxOf(1, clearedCells.size / 8)
        var count = 0
        for (i in clearedCells.indices step step) {
            if (count >= 10) break
            val c = clearedCells[i]
            val sx = gridOriginX + (c.col + 0.5f) * cellSize
            val sy = gridOriginY + (c.row + 0.5f) * cellSize
            val spreadX = (Random.nextFloat() - 0.5f) * 18f * density
            orbs.add(
                EnergyOrb(
                    startX = sx,
                    startY = sy,
                    endX = targetX + spreadX,
                    endY = targetY,
                    color = c.color,
                    startTime = now + count * 25L,
                    durationMs = 380L
                )
            )
            count++
        }

        postInvalidateOnAnimation()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)

        val piece = dragPiece
        if (piece != null && dragCellSize > 0f) {
            val totalW = piece.width * dragCellSize
            val totalH = piece.height * dragCellSize
            val startX = dragX - totalW / 2f
            val startY = dragY - totalH / 2f
            val shadowOffsetY = 9f * density
            val shadowOffsetX = 2f * density
            val corner = dragCellSize * 0.16f

            // B6: Soft elevation drop shadow beneath the floating piece
            for (i in 0 until piece.cellCount) {
                val x = startX + piece.cellCols[i] * dragCellSize + shadowOffsetX
                val y = startY + piece.cellRows[i] * dragCellSize + shadowOffsetY
                shadowRect.set(x + pad, y + pad, x + dragCellSize - pad, y + dragCellSize - pad)
                canvas.drawRoundRect(shadowRect, corner, corner, shadowPaint)
            }

            // Slightly enlarged crisp floating blocks
            for (i in 0 until piece.cellCount) {
                val x = startX + piece.cellCols[i] * dragCellSize
                val y = startY + piece.cellRows[i] * dragCellSize
                BlockRenderer.drawBlock(canvas, x, y, dragCellSize, piece.colorInt, pad)
            }
        }

        val now = SystemClock.uptimeMillis()
        var animating = false

        // Energy orbs
        val orbIt = orbs.iterator()
        while (orbIt.hasNext()) {
            val o = orbIt.next()
            if (now < o.startTime) {
                animating = true
                continue
            }
            val p = (now - o.startTime).toFloat() / o.durationMs
            if (p >= 1f) {
                orbIt.remove()
                continue
            }
            animating = true
            val eased = 1f - (1f - p) * (1f - p) * (1f - p)
            val x = o.startX + (o.endX - o.startX) * eased
            val y = o.startY + (o.endY - o.startY) * eased
            val alpha = if (p > 0.78f) (1f - p) / 0.22f else 1f
            val r = (5f + 4f * eased) * density

            glowPaint.color = BlockRenderer.withAlpha(o.color, alpha * 0.45f)
            canvas.drawCircle(x, y, r * 1.9f, glowPaint)

            orbPaint.color = BlockRenderer.withAlpha(o.color, alpha)
            canvas.drawCircle(x, y, r, orbPaint)

            orbPaint.color = Color.argb((alpha * 230).toInt().coerceIn(0, 255), 255, 255, 255)
            canvas.drawCircle(x, y, r * 0.45f, orbPaint)
        }

        // Floating score delta text
        val fIt = floaters.iterator()
        while (fIt.hasNext()) {
            val f = fIt.next()
            val p = (now - f.startTime).toFloat() / f.durationMs
            if (p >= 1f) {
                fIt.remove()
                continue
            }
            animating = true
            val eased = 1f - (1f - p) * (1f - p) * (1f - p)
            val x = f.startX + (f.endX - f.startX) * eased
            val y = f.startY + (f.endY - f.startY) * eased
            val alpha = if (p > 0.65f) (1f - p) / 0.35f else 1f
            textPaint.alpha = (alpha * 255).toInt().coerceIn(0, 255)
            canvas.drawText(f.text, x, y, textPaint)
        }

        // B5: Praise banners
        val pIt = praises.iterator()
        while (pIt.hasNext()) {
            val b = pIt.next()
            val p = (now - b.startTime).toFloat() / b.durationMs
            if (p >= 1f) {
                pIt.remove()
                continue
            }
            animating = true
            val scale = if (p < 0.2f) 0.6f + (p / 0.2f) * 0.52f else 1.12f - ((p - 0.2f) / 0.8f) * 0.12f
            val riseY = b.y - p * 34f * density
            val alpha = when {
                p < 0.15f -> p / 0.15f
                p > 0.72f -> (1f - p) / 0.28f
                else -> 1f
            }
            praisePaint.color = b.color
            praisePaint.alpha = (alpha * 255).toInt().coerceIn(0, 255)
            canvas.save()
            canvas.scale(scale, scale, b.x, riseY)
            canvas.drawText(b.text, b.x, riseY, praisePaint)
            canvas.restore()
        }

        if (animating) {
            postInvalidateOnAnimation()
        }
    }
}

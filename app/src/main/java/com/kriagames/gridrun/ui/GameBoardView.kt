package com.kriagames.gridrun.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import android.os.SystemClock
import android.view.View
import com.kriagames.gridrun.engine.GameState
import com.kriagames.gridrun.engine.PieceTemplate
import com.kriagames.gridrun.theme.GameTheme
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin
import kotlin.random.Random

/**
 * Hardware-accelerated 8x8 game board view with ghost preview,
 * line-clear anticipation glow, expanding shockwave rings, and particles.
 */
class GameBoardView(context: Context) : View(context) {

    var theme: GameTheme = GameTheme.MODERN_DARK
        set(value) {
            field = value
            invalidate()
        }

    var gameState: GameState? = null
        set(value) {
            field = value
            invalidate()
        }

    // Active drag ghost state
    private var ghostPiece: PieceTemplate? = null
    private var ghostRow: Int = -1
    private var ghostCol: Int = -1
    private var ghostValid: Boolean = false
    private var hasPreviewClears: Boolean = false
    private val previewExploding = BooleanArray(64)

    // Pre-allocated geometry & paints
    private val boardBgRect = RectF()
    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val particlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }

    private val density = context.resources.displayMetrics.density
    private val pad = 2f * density
    private val innerPadding = 6f * density
    private val boardRadius = 18f * density

    var cellSize: Float = 0f
        private set
    private var gridOriginX: Float = 0f
    private var gridOriginY: Float = 0f

    // Pooled FX arrays
    private class Particle {
        var active = false
        var x = 0f
        var y = 0f
        var vx = 0f
        var vy = 0f
        var radius = 0f
        var color = 0
        var life = 0f
        var decay = 0f
    }

    private class Ring {
        var active = false
        var x = 0f
        var y = 0f
        var radius = 0f
        var maxRadius = 0f
        var color = 0
        var alpha = 0f
        var decay = 0f
    }

    private val particles = Array(180) { Particle() }
    private val rings = Array(28) { Ring() }
    private var hasActiveFx = false
    private var lastFrameMs = 0L

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val w = MeasureSpec.getSize(widthMeasureSpec)
        val h = MeasureSpec.getSize(heightMeasureSpec)
        val size = if (h > 0 && MeasureSpec.getMode(heightMeasureSpec) != MeasureSpec.UNSPECIFIED) {
            min(w, h)
        } else {
            w
        }
        setMeasuredDimension(size, size)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        val side = min(w, h).toFloat()
        val usable = side - innerPadding * 2f
        cellSize = usable / 8f
        gridOriginX = (w - usable) / 2f
        gridOriginY = (h - usable) / 2f
        boardBgRect.set(0f, 0f, w.toFloat(), h.toFloat())
    }

    fun getGridScreenOrigin(outLocation: IntArray) {
        getLocationOnScreen(outLocation)
        outLocation[0] += gridOriginX.toInt()
        outLocation[1] += gridOriginY.toInt()
    }

    fun setGhost(piece: PieceTemplate?, row: Int, col: Int, valid: Boolean) {
        val changed = ghostPiece !== piece || ghostRow != row || ghostCol != col || ghostValid != valid
        ghostPiece = piece
        ghostRow = row
        ghostCol = col
        ghostValid = valid

        val state = gameState
        hasPreviewClears = if (piece != null && valid && state != null && row in 0..7 && col in 0..7) {
            state.computePreviewClears(piece, row, col, previewExploding)
        } else {
            previewExploding.fill(false)
            false
        }

        if (changed) invalidate()
    }

    fun clearGhost() {
        if (ghostPiece != null) {
            ghostPiece = null
            ghostRow = -1
            ghostCol = -1
            ghostValid = false
            hasPreviewClears = false
            previewExploding.fill(false)
            invalidate()
        }
    }

    fun spawnLineClearFx(clearedCells: List<GameState.ClearedCell>) {
        val cs = cellSize
        if (cs <= 0f) return

        var ringIdx = 0
        var partIdx = 0

        for (cell in clearedCells) {
            val cx = gridOriginX + (cell.col + 0.5f) * cs
            val cy = gridOriginY + (cell.row + 0.5f) * cs
            val color = cell.color

            // Shockwave ring
            while (ringIdx < rings.size && rings[ringIdx].active) ringIdx++
            if (ringIdx < rings.size) {
                val r = rings[ringIdx++]
                r.active = true
                r.x = cx
                r.y = cy
                r.radius = 5f * density
                r.maxRadius = cs * 1.05f
                r.color = color
                r.alpha = 0.9f
                r.decay = 0.048f
            }

            // Burst particles (10 per cell)
            for (k in 0 until 10) {
                while (partIdx < particles.size && particles[partIdx].active) partIdx++
                if (partIdx >= particles.size) break
                val p = particles[partIdx++]
                val angle = Random.nextDouble(0.0, PI * 2.0)
                val speed = (Random.nextFloat() * 4.5f + 1.8f) * density
                p.active = true
                p.x = cx
                p.y = cy
                p.vx = (cos(angle) * speed).toFloat()
                p.vy = (sin(angle) * speed - 1.2f * density).toFloat()
                p.radius = (Random.nextFloat() * 2.6f + 1.2f) * density
                p.color = color
                p.life = 1.0f
                p.decay = Random.nextFloat() * 0.032f + 0.022f
            }
        }

        hasActiveFx = true
        lastFrameMs = SystemClock.uptimeMillis()
        postInvalidateOnAnimation()
    }

    fun triggerShake() {
        animate().cancel()
        translationX = 0f
        animate()
            .translationXBy(6f * density)
            .setDuration(45)
            .withEndAction {
                animate().translationX(-6f * density).setDuration(55).withEndAction {
                    animate().translationX(4f * density).setDuration(55).withEndAction {
                        animate().translationX(-3f * density).setDuration(50).withEndAction {
                            animate().translationX(0f).setDuration(50).start()
                        }.start()
                    }.start()
                }.start()
            }.start()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val t = theme
        val cs = cellSize
        if (cs <= 0f) return

        // Board container background + border
        bgPaint.color = t.boardBg
        canvas.drawRoundRect(boardBgRect, boardRadius, boardRadius, bgPaint)

        borderPaint.color = t.borderMedium
        borderPaint.strokeWidth = 1.8f * density
        canvas.drawRoundRect(boardBgRect, boardRadius, boardRadius, borderPaint)

        val now = SystemClock.uptimeMillis()
        val glowPulse = (0.5 + 0.5 * sin(now / 110.0)).toFloat()

        val state = gameState
        val bits = state?.board?.bits ?: 0UL
        val colors = state?.gridColors

        // Draw 8x8 grid
        for (r in 0..7) {
            val rowBase = r * 8
            val y = gridOriginY + r * cs
            for (c in 0..7) {
                val idx = rowBase + c
                val x = gridOriginX + c * cs
                val occupied = (bits and (1UL shl idx)) != 0UL
                if (occupied) {
                    val colColor = if (colors != null && colors[idx] != 0) colors[idx] else t.accentBlue
                    val exploding = hasPreviewClears && previewExploding[idx]
                    BlockRenderer.drawBlock(
                        canvas, x, y, cs, colColor, pad,
                        isGlow = exploding,
                        glowPulse = glowPulse
                    )
                } else {
                    BlockRenderer.drawEmptyCell(
                        canvas, x, y, cs,
                        t.cellEmpty, t.cellEmptyBorder, pad
                    )
                }
            }
        }

        // Draw ghost preview
        val gp = ghostPiece
        if (gp != null && ghostRow >= 0 && ghostCol >= 0) {
            for (i in 0 until gp.cellCount) {
                val tr = ghostRow + gp.cellRows[i]
                val tc = ghostCol + gp.cellCols[i]
                if (tr !in 0..7 || tc !in 0..7) continue
                val gx = gridOriginX + tc * cs
                val gy = gridOriginY + tr * cs

                if (ghostValid) {
                    val exploding = hasPreviewClears && previewExploding[tr * 8 + tc]
                    if (exploding) {
                        BlockRenderer.drawBlock(
                            canvas, gx, gy, cs,
                            BlockRenderer.withAlpha(gp.colorInt, 0.50f + 0.12f * glowPulse),
                            pad, isGlow = true, glowPulse = glowPulse
                        )
                    } else {
                        BlockRenderer.drawBlock(
                            canvas, gx, gy, cs,
                            BlockRenderer.withAlpha(gp.colorInt, 0.40f),
                            pad, strokeColor = gp.colorInt
                        )
                    }
                } else {
                    BlockRenderer.drawBlock(
                        canvas, gx, gy, cs,
                        0x66EF4444, pad, strokeColor = 0xFFEF4444.toInt()
                    )
                }
            }
        }

        // Update and draw FX particles & shockwave rings
        var stillActive = false
        if (hasActiveFx) {
            val dtFactor = if (lastFrameMs > 0L) {
                ((now - lastFrameMs) / 16.67f).coerceIn(0.4f, 2.5f)
            } else 1f
            lastFrameMs = now

            ringPaint.strokeWidth = 2.4f * density
            for (ring in rings) {
                if (!ring.active) continue
                ring.radius += 2.4f * density * dtFactor
                ring.alpha -= ring.decay * dtFactor
                if (ring.alpha <= 0f || ring.radius >= ring.maxRadius) {
                    ring.active = false
                    continue
                }
                stillActive = true
                ringPaint.color = BlockRenderer.withAlpha(ring.color, ring.alpha)
                canvas.drawCircle(ring.x, ring.y, ring.radius, ringPaint)
            }

            for (p in particles) {
                if (!p.active) continue
                p.x += p.vx * dtFactor
                p.y += p.vy * dtFactor
                p.vy += 0.12f * density * dtFactor
                p.life -= p.decay * dtFactor
                if (p.life <= 0f) {
                    p.active = false
                    continue
                }
                stillActive = true
                particlePaint.color = BlockRenderer.withAlpha(p.color, p.life)
                canvas.drawCircle(p.x, p.y, p.radius, particlePaint)
            }
            hasActiveFx = stillActive
        }

        if (hasActiveFx || hasPreviewClears) {
            postInvalidateOnAnimation()
        }
    }
}

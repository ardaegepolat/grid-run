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
 * Hardware-accelerated 8x8 game board view with:
 * - B2: Block placement squish/pop (snap-in) animation
 * - B3: Row/column beam sweep flash on line clear
 * - B4: Physics falling block crumble on Game Over
 * - Ghost preview, anticipation glow, shockwave rings, and pooled particles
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

    private var hideBoardBlocks = false

    // Active drag ghost state
    private var ghostPiece: PieceTemplate? = null
    private var ghostRow: Int = -1
    private var ghostCol: Int = -1
    private var ghostValid: Boolean = false
    private var hasPreviewClears: Boolean = false
    private val previewExploding = BooleanArray(64)

    // B2: Placement snap-in pop timestamps per cell
    private val popTimestamps = LongArray(64)

    // Pre-allocated geometry & paints
    private val boardBgRect = RectF()
    private val beamRect = RectF()
    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val particlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
    private val beamPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }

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

    private class BeamFlash(
        val isRow: Boolean,
        val index: Int,
        val color: Int,
        val startTime: Long,
        val durationMs: Long = 220L
    )

    private class FallingBlock(
        var x: Float,
        var y: Float,
        var vx: Float,
        var vy: Float,
        var rotation: Float,
        var rotSpeed: Float,
        val color: Int,
        var alpha: Float
    )

    private val particles = Array(180) { Particle() }
    private val rings = Array(28) { Ring() }
    private val beams = ArrayList<BeamFlash>(8)
    private val fallingBlocks = ArrayList<FallingBlock>(64)

    private var hasActiveFx = false
    private var hasActivePop = false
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

    /** B2: Trigger soft snap-in squish/pop on newly placed cells. */
    fun triggerPlacementPop(placedCells: List<Pair<Int, Int>>) {
        val now = SystemClock.uptimeMillis()
        for ((r, c) in placedCells) {
            if (r in 0..7 && c in 0..7) {
                popTimestamps[r * 8 + c] = now
            }
        }
        hasActivePop = true
        postInvalidateOnAnimation()
    }

    /** B3 + particles: Trigger beam flashes, shockwave rings, and burst particles on line clears. */
    fun spawnLineClearFx(
        clearedCells: List<GameState.ClearedCell>,
        clearedRows: List<Int>,
        clearedCols: List<Int>
    ) {
        val cs = cellSize
        if (cs <= 0f) return
        val now = SystemClock.uptimeMillis()

        // B3: Beam sweep flashes
        val beamColor = clearedCells.firstOrNull()?.color ?: theme.accentBlue
        for (r in clearedRows) {
            beams.add(BeamFlash(isRow = true, index = r, color = beamColor, startTime = now))
        }
        for (c in clearedCols) {
            beams.add(BeamFlash(isRow = false, index = c, color = beamColor, startTime = now))
        }

        var ringIdx = 0
        var partIdx = 0
        for (cell in clearedCells) {
            val cx = gridOriginX + (cell.col + 0.5f) * cs
            val cy = gridOriginY + (cell.row + 0.5f) * cs
            val color = cell.color

            while (ringIdx < rings.size && rings[ringIdx].active) ringIdx++
            if (ringIdx < rings.size) {
                val r = rings[ringIdx++]
                r.active = true
                r.x = cx
                r.y = cy
                r.radius = 5f * density
                r.maxRadius = cs * 1.08f
                r.color = color
                r.alpha = 0.9f
                r.decay = 0.048f
            }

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
        lastFrameMs = now
        postInvalidateOnAnimation()
    }

    /** B4: Physical tumbling block crumble for Game Over. */
    fun triggerGameOverCrumble() {
        val state = gameState ?: return
        val cs = cellSize
        if (cs <= 0f) return

        fallingBlocks.clear()
        val bits = state.board.bits
        for (r in 0..7) {
            for (c in 0..7) {
                val idx = r * 8 + c
                if ((bits and (1UL shl idx)) != 0UL) {
                    val color = if (state.gridColors[idx] != 0) state.gridColors[idx] else theme.accentBlue
                    fallingBlocks.add(
                        FallingBlock(
                            x = gridOriginX + c * cs,
                            y = gridOriginY + r * cs,
                            vx = (Random.nextFloat() - 0.5f) * 5.2f * density,
                            vy = -(Random.nextFloat() * 3.8f + 1.2f) * density,
                            rotation = 0f,
                            rotSpeed = (Random.nextFloat() - 0.5f) * 9.5f,
                            color = color,
                            alpha = 1f
                        )
                    )
                }
            }
        }

        hideBoardBlocks = true
        hasActiveFx = true
        lastFrameMs = SystemClock.uptimeMillis()
        postInvalidateOnAnimation()
    }

    fun clearCrumbleState() {
        hideBoardBlocks = false
        fallingBlocks.clear()
        popTimestamps.fill(0L)
        hasActivePop = false
        invalidate()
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
        var stillPopping = false

        // Draw 8x8 grid
        for (r in 0..7) {
            val rowBase = r * 8
            val y = gridOriginY + r * cs
            for (c in 0..7) {
                val idx = rowBase + c
                val x = gridOriginX + c * cs
                val occupied = !hideBoardBlocks && (bits and (1UL shl idx)) != 0UL
                if (occupied) {
                    val colColor = if (colors != null && colors[idx] != 0) colors[idx] else t.accentBlue
                    val exploding = hasPreviewClears && previewExploding[idx]

                    val popStart = popTimestamps[idx]
                    if (popStart > 0L) {
                        val p = (now - popStart).toFloat() / 150f
                        if (p < 1f) {
                            stillPopping = true
                            val scale = if (p < 0.45f) {
                                0.82f + (p / 0.45f) * 0.26f // 0.82 -> 1.08
                            } else {
                                1.08f - ((p - 0.45f) / 0.55f) * 0.08f // 1.08 -> 1.0
                            }
                            canvas.save()
                            canvas.scale(scale, scale, x + cs / 2f, y + cs / 2f)
                            BlockRenderer.drawBlock(
                                canvas, x, y, cs, colColor, pad,
                                isGlow = exploding,
                                glowPulse = glowPulse
                            )
                            canvas.restore()
                        } else {
                            popTimestamps[idx] = 0L
                            BlockRenderer.drawBlock(
                                canvas, x, y, cs, colColor, pad,
                                isGlow = exploding,
                                glowPulse = glowPulse
                            )
                        }
                    } else {
                        BlockRenderer.drawBlock(
                            canvas, x, y, cs, colColor, pad,
                            isGlow = exploding,
                            glowPulse = glowPulse
                        )
                    }
                } else {
                    BlockRenderer.drawEmptyCell(
                        canvas, x, y, cs,
                        t.cellEmpty, t.cellEmptyBorder, pad
                    )
                }
            }
        }
        hasActivePop = stillPopping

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

        // B3: Beam sweep flashes
        var stillActive = false
        val beamIt = beams.iterator()
        while (beamIt.hasNext()) {
            val b = beamIt.next()
            val p = (now - b.startTime).toFloat() / b.durationMs
            if (p >= 1f) {
                beamIt.remove()
                continue
            }
            stillActive = true
            val alpha = (1f - p) * 0.65f
            beamPaint.color = BlockRenderer.withAlpha(0xFFFFFFFF.toInt(), alpha)
            val thickness = cs * (0.35f + 0.45f * (1f - p))
            val inset = (cs - thickness) / 2f
            if (b.isRow) {
                val top = gridOriginY + b.index * cs + inset
                beamRect.set(gridOriginX, top, gridOriginX + cs * 8f, top + thickness)
            } else {
                val left = gridOriginX + b.index * cs + inset
                beamRect.set(left, gridOriginY, left + thickness, gridOriginY + cs * 8f)
            }
            canvas.drawRoundRect(beamRect, thickness / 2f, thickness / 2f, beamPaint)
        }

        // Update and draw FX particles, rings & falling blocks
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

            // B4: Falling crumble blocks
            val fbIt = fallingBlocks.iterator()
            while (fbIt.hasNext()) {
                val fb = fbIt.next()
                fb.x += fb.vx * dtFactor
                fb.y += fb.vy * dtFactor
                fb.vy += 0.42f * density * dtFactor
                fb.rotation += fb.rotSpeed * dtFactor
                fb.alpha -= 0.015f * dtFactor
                if (fb.alpha <= 0f || fb.y > height + cs * 2f) {
                    fbIt.remove()
                    continue
                }
                stillActive = true
                canvas.save()
                canvas.rotate(fb.rotation, fb.x + cs / 2f, fb.y + cs / 2f)
                BlockRenderer.drawBlock(
                    canvas, fb.x, fb.y, cs, fb.color, pad,
                    alpha = (fb.alpha * 255f).toInt().coerceIn(0, 255)
                )
                canvas.restore()
            }

            hasActiveFx = stillActive
        }

        if (hasActiveFx || hasActivePop || hasPreviewClears) {
            postInvalidateOnAnimation()
        }
    }
}

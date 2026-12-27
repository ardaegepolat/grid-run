package com.kriagames.gridrun.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.Gravity
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import com.kriagames.gridrun.R
import kotlin.math.sin

/**
 * Dynamic, smooth two-phase splash & loading screen:
 * Phase 1: Kria Games logo fade in/out.
 * Phase 2: Fullscreen loading art with continuous silky-smooth animated progress bar & moving shimmer.
 */
class SplashView(context: Context, private val onFinished: () -> Unit) : FrameLayout(context) {

    private val density = context.resources.displayMetrics.density
    private val handler = Handler(Looper.getMainLooper())

    private val phaseLogo: FrameLayout
    private val logoImg: ImageView
    private val phaseLoading: FrameLayout
    private val progressBar: DynamicLoadingBar

    private fun dp(v: Int): Int = (v * density).toInt()

    init {
        setBackgroundColor(Color.BLACK)
        isClickable = true
        layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)

        // Phase 1: Kria Games logo
        phaseLogo = FrameLayout(context).apply {
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)
        }
        logoImg = ImageView(context).apply {
            setImageResource(R.drawable.kria_games_logo)
            scaleType = ImageView.ScaleType.FIT_CENTER
            alpha = 0f
            layoutParams = LayoutParams(dp(290), dp(290), Gravity.CENTER)
        }
        phaseLogo.addView(logoImg)

        // Phase 2: Fullscreen loading art + dynamic loading bar
        phaseLoading = FrameLayout(context).apply {
            visibility = View.GONE
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)
        }
        val bgImg = ImageView(context).apply {
            setImageResource(R.drawable.gridrun_loading)
            scaleType = ImageView.ScaleType.CENTER_CROP
            layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT)
        }
        phaseLoading.addView(bgImg)

        progressBar = DynamicLoadingBar(context).apply {
            layoutParams = LayoutParams(dp(290), dp(14), Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply {
                bottomMargin = dp(84)
            }
        }
        phaseLoading.addView(progressBar)

        addView(phaseLogo)
        addView(phaseLoading)
    }

    fun start() {
        handler.postDelayed({
            logoImg.animate().alpha(1f).setDuration(850).start()
        }, 160L)

        handler.postDelayed({
            logoImg.animate().alpha(0f).setDuration(550).start()
        }, 1800L)

        handler.postDelayed({
            phaseLogo.visibility = View.GONE
            phaseLoading.visibility = View.VISIBLE
            progressBar.startAnimation(durationMs = 2350L) {
                onFinished()
            }
        }, 2400L)
    }

    fun cancel() {
        handler.removeCallbacksAndMessages(null)
        progressBar.stop()
    }

    /**
     * Continuously animated fluid loading bar with variable velocity wave + traveling highlight shimmer.
     */
    private class DynamicLoadingBar(context: Context) : View(context) {
        private val density = context.resources.displayMetrics.density
        private val trackRect = RectF()
        private val fillRect = RectF()
        private val borderRect = RectF()

        private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xB80F172A.toInt()
            style = Paint.Style.FILL
        }
        private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0x45FFFFFF
            style = Paint.Style.STROKE
            strokeWidth = 1.2f * density
        }
        private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        private val shimmerPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        private val glowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0x6660A5FA
            style = Paint.Style.FILL
        }

        private var running = false
        private var startTimeMs = 0L
        private var totalDurationMs = 2350L
        private var onDone: (() -> Unit)? = null

        fun startAnimation(durationMs: Long, onComplete: () -> Unit) {
            totalDurationMs = durationMs
            onDone = onComplete
            startTimeMs = SystemClock.uptimeMillis()
            running = true
            postInvalidateOnAnimation()
        }

        fun stop() {
            running = false
            onDone = null
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val w = width.toFloat()
            val h = height.toFloat()
            if (w <= 0f || h <= 0f) return

            val pad = 2f * density
            val r = h / 2f

            // Track background & border
            trackRect.set(0f, 0f, w, h)
            canvas.drawRoundRect(trackRect, r, r, trackPaint)

            borderRect.set(0.6f * density, 0.6f * density, w - 0.6f * density, h - 0.6f * density)
            canvas.drawRoundRect(borderRect, r, r, borderPaint)

            if (!running) return

            val elapsed = (SystemClock.uptimeMillis() - startTimeMs).coerceAtLeast(0L)
            val raw = (elapsed.toFloat() / totalDurationMs).coerceIn(0f, 1f)

            // Smooth continuous organic easing (never stalls flat in discrete steps)
            val eased = (1f - (1f - raw) * (1f - raw) * (1f - raw))
            val microRipple = (sin(raw * Math.PI * 5.0) * 0.022 * (1f - raw)).toFloat()
            val progress = (eased + microRipple).coerceIn(0.02f, 1f)

            val innerW = w - pad * 2f
            val fillW = innerW * progress
            val innerR = (h - pad * 2f) / 2f
            fillRect.set(pad, pad, pad + fillW, h - pad)

            // Animated flowing blue-cyan gradient
            val shift = (elapsed / 650f) % 1f
            val gradStart = -innerW * 0.4f + innerW * shift
            fillPaint.shader = LinearGradient(
                gradStart, 0f, gradStart + innerW * 1.1f, 0f,
                intArrayOf(
                    0xFF2563EB.toInt(),
                    0xFF38BDF8.toInt(),
                    0xFF818CF8.toInt(),
                    0xFF3B82F6.toInt()
                ),
                null,
                Shader.TileMode.MIRROR
            )
            canvas.drawRoundRect(fillRect, innerR, innerR, fillPaint)

            // Traveling white gloss shimmer inside filled bar
            val shimmerCenter = pad + ((elapsed / 520f) % 1.35f) * fillW - fillW * 0.15f
            val shimmerW = 44f * density
            shimmerPaint.shader = LinearGradient(
                shimmerCenter - shimmerW, 0f, shimmerCenter + shimmerW, 0f,
                intArrayOf(0x00FFFFFF, 0x77FFFFFF, 0x00FFFFFF),
                null,
                Shader.TileMode.CLAMP
            )
            canvas.save()
            canvas.clipRect(fillRect)
            canvas.drawRoundRect(fillRect, innerR, innerR, shimmerPaint)
            canvas.restore()

            // Glowing leading tip dot
            val tipX = (pad + fillW - innerR).coerceAtLeast(pad + innerR)
            val tipY = h / 2f
            canvas.drawCircle(tipX, tipY, innerR * 1.55f, glowPaint)

            if (raw >= 1f) {
                running = false
                val cb = onDone
                onDone = null
                cb?.invoke()
            } else {
                postInvalidateOnAnimation()
            }
        }
    }
}

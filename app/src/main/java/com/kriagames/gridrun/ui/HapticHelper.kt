package com.kriagames.gridrun.ui

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

/**
 * B1: Tactile haptic feedback helper supporting modern Android VibrationEffect APIs.
 */
class HapticHelper(context: Context, @Volatile var enabled: Boolean = true) {

    private val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val mgr = context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
        mgr?.defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
    }

    fun tick() {
        if (!enabled) return
        vibrateOneShot(14L, 70)
    }

    fun place() {
        if (!enabled) return
        vibrateOneShot(24L, 120)
    }

    fun lineClear(linesCleared: Int) {
        if (!enabled) return
        val v = vibrator ?: return
        if (!v.hasVibrator()) return
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val amp = (150 + linesCleared * 30).coerceAtMost(255)
                v.vibrate(
                    VibrationEffect.createWaveform(
                        longArrayOf(0, 28, 36, 42),
                        intArrayOf(0, amp, 0, (amp * 0.75f).toInt()),
                        -1
                    )
                )
            } else {
                @Suppress("DEPRECATION")
                v.vibrate(65L)
            }
        } catch (_: Exception) {}
    }

    fun gameOver() {
        if (!enabled) return
        val v = vibrator ?: return
        if (!v.hasVibrator()) return
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                v.vibrate(
                    VibrationEffect.createWaveform(
                        longArrayOf(0, 50, 60, 80, 60, 120),
                        intArrayOf(0, 160, 0, 130, 0, 90),
                        -1
                    )
                )
            } else {
                @Suppress("DEPRECATION")
                v.vibrate(180L)
            }
        } catch (_: Exception) {}
    }

    private fun vibrateOneShot(durationMs: Long, amplitude: Int) {
        val v = vibrator ?: return
        if (!v.hasVibrator()) return
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                v.vibrate(VibrationEffect.createOneShot(durationMs, amplitude.coerceIn(1, 255)))
            } else {
                @Suppress("DEPRECATION")
                v.vibrate(durationMs)
            }
        } catch (_: Exception) {}
    }
}

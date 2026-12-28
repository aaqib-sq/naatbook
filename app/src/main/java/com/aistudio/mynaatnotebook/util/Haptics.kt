package com.aistudio.mynaatnotebook.util

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.Settings

/**
 * Short, deliberate haptics for the moments the owner confirmed
 * (2026-11-08): lock keypad, wrong PIN, unlock, favourite, save,
 * delete, long-press. Respects the system touch-feedback toggle and
 * falls back cleanly when the motor lacks amplitude control (B48).
 */
object Haptics {
    private const val AMP_LIGHT = 80
    private const val AMP_MEDIUM = 150
    private const val AMP_STRONG = 255

    /** Card/tab commit (open, switch): the lightest 8ms tick. */
    fun tapTick(context: Context) = oneShot(context, 8L, AMP_LIGHT)

    /** Lock keypad: every key press, a light 10ms tick. */
    fun keypadTick(context: Context) = oneShot(context, 10L, AMP_LIGHT)

    /** Favourite heart (row menu and reader menu): light 15ms tick. */
    fun favoriteTick(context: Context) = oneShot(context, 15L, AMP_LIGHT)

    /** Success: correct unlock, PIN set, save. One 30ms medium pulse. */
    fun confirm(context: Context) = oneShot(context, 30L, AMP_MEDIUM)

    /** Delete confirmed: one heavy 50ms pulse. */
    fun deleteConfirm(context: Context) = oneShot(context, 50L, AMP_STRONG)

    /** Long-press on an entry (menu opens): one 20ms medium pulse. */
    fun longPress(context: Context) = oneShot(context, 20L, AMP_MEDIUM)

    /** Wrong PIN: two strong 100ms bursts with a 100ms gap between. */
    fun wrongPin(context: Context) {
        waveform(
            context,
            longArrayOf(0L, 100L, 100L, 100L),
            intArrayOf(0, AMP_STRONG, 0, AMP_STRONG)
        )
    }

    private fun isTouchFeedbackEnabled(context: Context): Boolean = try {
        Settings.System.getInt(
            context.contentResolver,
            Settings.System.HAPTIC_FEEDBACK_ENABLED,
            1
        ) != 0
    } catch (_: Exception) {
        true
    }

    private fun vibrator(context: Context): Vibrator? = try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            (context.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager)
                ?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }
    } catch (_: Exception) {
        null
    }

    private fun oneShot(context: Context, ms: Long, amplitude: Int) {
        try {
            if (!isTouchFeedbackEnabled(context)) return
            val vibrator = vibrator(context) ?: return
            if (!vibrator.hasVibrator()) return
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val safeAmp = if (vibrator.hasAmplitudeControl()) amplitude else VibrationEffect.DEFAULT_AMPLITUDE
                vibrator.vibrate(VibrationEffect.createOneShot(ms, safeAmp))
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(ms)
            }
        } catch (_: Exception) {
            // Haptics must never break the action they confirm.
        }
    }

    private fun waveform(context: Context, timings: LongArray, amplitudes: IntArray) {
        try {
            if (!isTouchFeedbackEnabled(context)) return
            val vibrator = vibrator(context) ?: return
            if (!vibrator.hasVibrator()) return
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val effect = if (vibrator.hasAmplitudeControl()) {
                    VibrationEffect.createWaveform(timings, amplitudes, -1)
                } else {
                    VibrationEffect.createWaveform(timings, -1)
                }
                vibrator.vibrate(effect)
            } else {
                @Suppress("DEPRECATION")
                vibrator.vibrate(timings, -1)
            }
        } catch (_: Exception) {
            // Haptics must never break the action they confirm.
        }
    }
}

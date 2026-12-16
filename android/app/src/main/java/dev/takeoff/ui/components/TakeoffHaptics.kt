package dev.takeoff.ui.components

import android.content.Context
import android.os.Build
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.compose.foundation.interaction.Interaction
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.PressInteraction
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback

enum class HapticTier {
    Subtle,
    Standard,
    Heavy,
    Error,
    AllSetCelebration,
}

class TakeoffHaptics(
    private val vibrator: Vibrator?,
    private val fallback: HapticFeedback,
) {
    fun subtle() = trigger(HapticTier.Subtle)
    fun standard() = trigger(HapticTier.Standard)
    fun heavy() = trigger(HapticTier.Heavy)
    fun error() = trigger(HapticTier.Error)
    fun allSet() = trigger(HapticTier.AllSetCelebration)

    fun trigger(tier: HapticTier) {
        val v = vibrator
        if (v == null || !v.hasVibrator() || Build.VERSION.SDK_INT < Build.VERSION_CODES.R) {
            fallback.performHapticFeedback(
                if (tier == HapticTier.Heavy || tier == HapticTier.Error) {
                    HapticFeedbackType.LongPress
                } else {
                    HapticFeedbackType.TextHandleMove
                }
            )
            return
        }

        val composition = VibrationEffect.startComposition()
        when (tier) {
            HapticTier.Subtle -> composition.addPrimitive(VibrationEffect.Composition.PRIMITIVE_LOW_TICK, 0.4f)
            HapticTier.Standard -> composition.addPrimitive(VibrationEffect.Composition.PRIMITIVE_TICK, 0.7f)
            HapticTier.Heavy -> composition.addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, 0.9f)
            HapticTier.Error -> {
                composition.addPrimitive(VibrationEffect.Composition.PRIMITIVE_THUD, 0.9f)
                composition.addPrimitive(VibrationEffect.Composition.PRIMITIVE_THUD, 0.7f, 60)
            }
            HapticTier.AllSetCelebration -> {
                composition.addPrimitive(VibrationEffect.Composition.PRIMITIVE_TICK, 0.5f)
                composition.addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, 0.85f, 45)
            }
        }
        v.vibrate(composition.compose())
    }

    companion object {
        @Composable
        fun rememberTakeoffHaptics(): TakeoffHaptics {
            val context = LocalContext.current
            val fallback = LocalHapticFeedback.current
            return remember(context, fallback) {
                val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    context.getSystemService(VibratorManager::class.java)?.defaultVibrator
                } else {
                    @Suppress("DEPRECATION")
                    context.getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
                }
                TakeoffHaptics(vibrator, fallback)
            }
        }
    }
}

val LocalTakeoffHaptics = staticCompositionLocalOf<TakeoffHaptics> {
    error("TakeoffHaptics not provided")
}

@Composable
fun rememberTactileInteractionSource(tier: HapticTier = HapticTier.Standard): MutableInteractionSource {
    val haptics = LocalTakeoffHaptics.current
    return remember(haptics, tier) {
        val delegate = MutableInteractionSource()
        object : MutableInteractionSource by delegate {
            override suspend fun emit(interaction: Interaction) {
                if (interaction is PressInteraction.Press) {
                    haptics.trigger(tier)
                }
                delegate.emit(interaction)
            }
        }
    }
}

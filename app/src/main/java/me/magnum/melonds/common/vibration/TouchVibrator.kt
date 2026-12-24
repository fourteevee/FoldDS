package me.magnum.melonds.common.vibration

import android.media.AudioAttributes
import android.os.Build
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import androidx.annotation.RequiresApi
import kotlin.math.roundToInt
import me.magnum.melonds.domain.repositories.SettingsRepository

/** What the touch buttons feel like. Pressing one is a crisp click, and everything that happens more often or matters less is lighter. */
enum class TouchVibration(val relativeStrength: Float) {
    PRESS(1f),
    RELEASE(0.6f),
    /** The finger moved to another button without being lifted, such as when changing direction in the D-pad. */
    SLIDE(0.8f);

    companion object {
        /**
         * Picks a single vibration for a group of buttons that share a view, no matter how many of them changed at once.
         *
         * @param isMoving whether the change was caused by a finger that slid, instead of by one that was put down or lifted
         */
        fun forChange(isMoving: Boolean, wasAnyPressed: Boolean, isAnyPressed: Boolean, hasNewPresses: Boolean, hasReleases: Boolean): TouchVibration? {
            return when {
                hasNewPresses -> if (isMoving && wasAnyPressed) SLIDE else PRESS
                // Going from a diagonal to a single direction is not worth a vibration
                hasReleases -> if (isMoving && isAnyPressed) null else RELEASE
                else -> null
            }
        }
    }
}

/** Vibrates when the touch buttons are used. The phone's own setting for touch vibrations also applies. */
class TouchVibrator(private val vibrator: Vibrator, private val settingsRepository: SettingsRepository) {

    private val supportsPrimitives = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
            vibrator.areAllPrimitivesSupported(VibrationEffect.Composition.PRIMITIVE_CLICK, VibrationEffect.Composition.PRIMITIVE_TICK)

    private var effects = emptyMap<TouchVibration, VibrationEffect>()
    private var effectsStrength = 0

    fun supportsVibration() = vibrator.hasVibrator()

    /** @param strength between 1 and 100. By default, the one from the settings */
    fun vibrate(vibration: TouchVibration, strength: Int = settingsRepository.getTouchHapticFeedbackStrength()) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            @Suppress("DEPRECATION")
            vibrator.vibrate(getDuration(vibration, strength))
            return
        }

        if (strength != effectsStrength) {
            effects = TouchVibration.entries.associateWith { createEffect(it, strength) }
            effectsStrength = strength
        }
        val effect = effects.getValue(vibration)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            vibrator.vibrate(effect, VibrationAttributes.createForUsage(VibrationAttributes.USAGE_TOUCH))
        } else {
            @Suppress("DEPRECATION")
            vibrator.vibrate(effect, AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION).build())
        }
    }

    @RequiresApi(Build.VERSION_CODES.O)
    private fun createEffect(vibration: TouchVibration, strength: Int): VibrationEffect {
        val scale = (strength / 100f * vibration.relativeStrength).coerceIn(0.01f, 1f)
        val isPress = vibration == TouchVibration.PRESS
        return when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && supportsPrimitives -> {
                val primitive = if (isPress) VibrationEffect.Composition.PRIMITIVE_CLICK else VibrationEffect.Composition.PRIMITIVE_TICK
                VibrationEffect.startComposition().addPrimitive(primitive, scale).compose()
            }
            // The strength of these is fixed, but they are tuned for each phone
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q -> {
                VibrationEffect.createPredefined(if (isPress && strength >= LIGHT_STRENGTH) VibrationEffect.EFFECT_CLICK else VibrationEffect.EFFECT_TICK)
            }
            vibrator.hasAmplitudeControl() -> VibrationEffect.createOneShot(CLICK_DURATION_MS, (scale * 255).roundToInt().coerceIn(1, 255))
            else -> VibrationEffect.createOneShot(getDuration(vibration, strength), VibrationEffect.DEFAULT_AMPLITUDE)
        }
    }

    /** Simple motors only have one strength, but shorter vibrations feel weaker. */
    private fun getDuration(vibration: TouchVibration, strength: Int): Long {
        return (strength / 100f * vibration.relativeStrength * MAX_CLICK_DURATION_MS).toLong().coerceAtLeast(MIN_CLICK_DURATION_MS)
    }

    private companion object {
        const val LIGHT_STRENGTH = 35
        const val CLICK_DURATION_MS = 12L
        const val MIN_CLICK_DURATION_MS = 5L
        const val MAX_CLICK_DURATION_MS = 25L
    }
}

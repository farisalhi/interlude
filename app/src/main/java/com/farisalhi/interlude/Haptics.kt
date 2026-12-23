package com.farisalhi.interlude

import android.content.Context
import android.os.Build
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.platform.LocalView

/**
 * The app's haptic vocabulary. Each kind of moment has its own texture, built
 * from the vibrator's composition primitives (crisp on Pixel), so the app is
 * recognisable by feel: hops tick, windows rise and land, saves celebrate.
 */
internal enum class Haptic {
    /** A light, crisp tick: a chip, a tab, a toggle. */
    Tick,
    /** A softer, lower tick: going back, settling. */
    LowTick,
    /** A short swell: something opening up (the search window launching). */
    Rise,
    /** A low thud: something coming to rest (search landing in its button). */
    Land,
    /** A swell and a click: saving a word. */
    Save,
    /** A swell, a click and a smaller bounce: reading mode collecting a word. */
    Collect,
    /** A single flat tick: unsaving. */
    Unsave,
    /** A firm tick: a gesture crossing the point where letting go commits it. */
    Threshold,
    /** A thud: something removed. */
    Remove,
    /** A faint bump: a fling meeting the end of a list. */
    Edge
}

/**
 * Settings' Vibration switch, read once and then kept here, so every page follows
 * it at once. The phone's own touch feedback setting still applies on top.
 */
internal object HapticsSetting {
    @Volatile
    private var on: Boolean? = null

    private fun preferences(context: Context) = context.getSharedPreferences("settings", Context.MODE_PRIVATE)

    fun isOn(context: Context): Boolean =
        on ?: preferences(context).getBoolean("haptics", true).also { on = it }

    fun set(context: Context, value: Boolean) {
        on = value
        preferences(context).edit().putBoolean("haptics", value).apply()
    }
}

/** Compose's own feedback (a long press, say), under the same switch as the app's. */
@Composable
internal fun rememberSwitchedHapticFeedback(): HapticFeedback {
    val context = LocalContext.current
    val system = LocalHapticFeedback.current
    return remember(context, system) {
        object : HapticFeedback {
            override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) {
                if (HapticsSetting.isOn(context)) system.performHapticFeedback(hapticFeedbackType)
            }
        }
    }
}

internal class AppHaptics(private val context: Context, private val view: View) {
    private val vibrator: Vibrator? = if (Build.VERSION.SDK_INT >= 31) {
        context.getSystemService(VibratorManager::class.java)?.defaultVibrator
    } else {
        @Suppress("DEPRECATION")
        context.getSystemService(Vibrator::class.java)
    }

    // Composition primitives arrived in Android 11; low tick, thud and spin in 12.
    private val composable: Boolean = Build.VERSION.SDK_INT >= 31 && vibrator?.hasVibrator() == true &&
        vibrator.areAllPrimitivesSupported(
            VibrationEffect.Composition.PRIMITIVE_TICK,
            VibrationEffect.Composition.PRIMITIVE_LOW_TICK,
            VibrationEffect.Composition.PRIMITIVE_CLICK,
            VibrationEffect.Composition.PRIMITIVE_QUICK_RISE,
            VibrationEffect.Composition.PRIMITIVE_THUD
        )

    operator fun invoke(haptic: Haptic) {
        if (!HapticsSetting.isOn(context)) return
        if (composable && Build.VERSION.SDK_INT >= 31) {
            val effect = compose(haptic)
            // Touch usage, so the system's "touch feedback" setting still applies.
            if (Build.VERSION.SDK_INT >= 33) {
                vibrator?.vibrate(effect, VibrationAttributes.createForUsage(VibrationAttributes.USAGE_TOUCH))
            } else {
                vibrator?.vibrate(effect)
            }
        } else {
            view.performHapticFeedback(fallback(haptic))
        }
    }

    /**
     * One notch of building tension, [level] 0 (slack) to 1 (taut): a soft, low
     * tick at first that turns into a firmer, crisper one as it rises, so a run
     * of them feels like something stretching.
     */
    fun tension(level: Float) {
        if (!HapticsSetting.isOn(context)) return
        val t = level.coerceIn(0f, 1f)
        if (composable && Build.VERSION.SDK_INT >= 31) {
            val primitive = if (t < 0.5f) VibrationEffect.Composition.PRIMITIVE_LOW_TICK
                else VibrationEffect.Composition.PRIMITIVE_TICK
            val effect = VibrationEffect.startComposition().addPrimitive(primitive, 0.25f + 0.75f * t).compose()
            if (Build.VERSION.SDK_INT >= 33) {
                vibrator?.vibrate(effect, VibrationAttributes.createForUsage(VibrationAttributes.USAGE_TOUCH))
            } else {
                vibrator?.vibrate(effect)
            }
        } else if (t >= 0.5f) {
            // Without composition, only the taut half ticks; a constant tick for
            // every notch would just buzz.
            view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK)
        }
    }

    /**
     * One key of the typewriter: the lightest tick there is, felt rather than
     * heard. Phones without composition primitives stay still, since their
     * nearest effect is a full click and a word's worth of them would rattle.
     */
    fun keystroke() {
        if (!composable || Build.VERSION.SDK_INT < 31 || !HapticsSetting.isOn(context)) return
        val effect = VibrationEffect.startComposition()
            .addPrimitive(VibrationEffect.Composition.PRIMITIVE_LOW_TICK, 1.0f).compose()
        if (Build.VERSION.SDK_INT >= 33) {
            vibrator?.vibrate(effect, VibrationAttributes.createForUsage(VibrationAttributes.USAGE_TOUCH))
        } else {
            vibrator?.vibrate(effect)
        }
    }

    @androidx.annotation.RequiresApi(31)
    private fun compose(haptic: Haptic): VibrationEffect {
        val c = VibrationEffect.startComposition()
        // Strengths are near the top of the range: the primitives are short, and
        // lighter scales were hard to feel through a case.
        when (haptic) {
            Haptic.Tick -> c.addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, 0.7f)
            Haptic.LowTick -> c.addPrimitive(VibrationEffect.Composition.PRIMITIVE_LOW_TICK, 1f)
                .addPrimitive(VibrationEffect.Composition.PRIMITIVE_TICK, 0.6f)
            Haptic.Rise -> c.addPrimitive(VibrationEffect.Composition.PRIMITIVE_QUICK_RISE, 0.6f)
            Haptic.Land -> c.addPrimitive(VibrationEffect.Composition.PRIMITIVE_THUD, 0.8f)
            Haptic.Save -> c.addPrimitive(VibrationEffect.Composition.PRIMITIVE_QUICK_RISE, 0.8f)
                .addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, 1f, 20)
            Haptic.Collect -> c.addPrimitive(VibrationEffect.Composition.PRIMITIVE_QUICK_RISE, 0.7f)
                .addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, 1f, 10)
                .addPrimitive(VibrationEffect.Composition.PRIMITIVE_TICK, 0.7f, 90)
                .addPrimitive(VibrationEffect.Composition.PRIMITIVE_TICK, 0.4f, 70)
            Haptic.Unsave -> c.addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, 0.5f)
            Haptic.Threshold -> c.addPrimitive(VibrationEffect.Composition.PRIMITIVE_CLICK, 1f)
            Haptic.Remove -> c.addPrimitive(VibrationEffect.Composition.PRIMITIVE_THUD, 0.9f)
            Haptic.Edge -> c.addPrimitive(VibrationEffect.Composition.PRIMITIVE_LOW_TICK, 1f)
        }
        return c.compose()
    }

    private fun fallback(haptic: Haptic): Int = when (haptic) {
        Haptic.Tick, Haptic.Unsave, Haptic.Edge, Haptic.LowTick -> HapticFeedbackConstants.CLOCK_TICK
        Haptic.Rise, Haptic.Threshold -> HapticFeedbackConstants.CONTEXT_CLICK
        Haptic.Land, Haptic.Remove, Haptic.Save, Haptic.Collect -> HapticFeedbackConstants.KEYBOARD_TAP
    }
}

@Composable
internal fun rememberAppHaptics(): AppHaptics {
    val context = LocalContext.current
    val view = LocalView.current
    return remember(context, view) { AppHaptics(context, view) }
}

/**
 * A faint bump whenever a list meets its top or bottom: a fling or drag arriving
 * there, or a drag pulling against an end it's already at (the system's stretch).
 * Once per gesture per end, so holding a pull against the edge doesn't buzz.
 * Attach it to the list itself (its modifier), where it sees the scroll the list
 * couldn't use.
 */
@Composable
internal fun rememberEdgeHaptics(): Modifier {
    val haptics = rememberAppHaptics()
    val connection = remember(haptics) {
        object : NestedScrollConnection {
            private var blocked = false

            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset {
                val atEdge = available.y != 0f
                if (atEdge && !blocked) haptics(Haptic.Edge)
                blocked = atEdge
                return Offset.Zero
            }

            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                // The gesture is over; the next one may bump again.
                blocked = false
                return Velocity.Zero
            }
        }
    }
    return Modifier.nestedScroll(connection)
}

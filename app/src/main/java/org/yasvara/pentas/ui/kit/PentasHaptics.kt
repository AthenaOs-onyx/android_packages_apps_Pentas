/*
 * SPDX-FileCopyrightText: The Yasvara Project
 * SPDX-License-Identifier: Apache-2.0
 */
package org.yasvara.pentas.ui.kit

import android.content.Context
import android.os.Build
import android.os.SystemClock
import android.os.SystemProperties
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.VibrationEffect.Composition
import android.os.Vibrator
import android.os.VibratorManager
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import java.util.concurrent.ConcurrentHashMap

/**
 * Duolingo-grade expressive haptic tokens for Pentas.
 * Each token maps to a multi-primitive envelope composition on the LRA motor (sih688x / aw8697)
 * with zero per-call object allocations during gameplay.
 */
sealed interface HapticToken {
    /** Ultra-crisp micro-tick (3-5 ms) for light navigation taps, back buttons, and list items. */
    data object TapLight : HapticToken

    /** Mechanical two-stage lock (`LOW_TICK` -> `CLICK`) for segmented controls, chips, and tabs. */
    data object ChipSelect : HapticToken

    /** Duolingo pop-up snap (`QUICK_RISE` -> `CLICK`) when a toggle or feature turns ON. */
    data object SwitchOn : HapticToken

    /** Soft power-down drop (`QUICK_FALL` -> `LOW_TICK`) when a toggle or feature turns OFF. */
    data object SwitchOff : HapticToken

    /** Subtle thumb grab (`LOW_TICK` + `TICK`) on slider touch-down, drag start, or long-press lift. */
    data object ThumbGrab : HapticToken

    /** Magnetic snap (`CLICK` -> `LOW_TICK`) when the edge handle or floating widget docks/drops. */
    data object EdgeSnap : HapticToken

    /** Rubber bumper thud (`THUD` -> `TICK`) when a slider hits min/max hardware limits or cross-locks. */
    data object BoundaryLimit : HapticToken

    /** Elastic slingshot release (`QUICK_RISE` -> `CLICK 1.0f`) when the edge handle pulls open the sidebar. */
    data object HandlePullOpen : HapticToken

    /** Soft fold-in (`QUICK_FALL`) when closing the sidebar panel or collapsing a helper card. */
    data object PanelDismiss : HapticToken

    /** Springy card reveal (`QUICK_RISE`) when opening `?` live preview helper or an accordion. */
    data object DrawerExpand : HapticToken

    /** Duolingo tri-beat celebration (`TICK` -> `QUICK_RISE` -> `CLICK`) for one-shot actions & saves. */
    data object SuccessCelebration : HapticToken

    /** Double bass thud (`THUD` -> `THUD`) for resets, deletions, or bypass ASSIST thermal alerts. */
    data object WarningAlert : HapticToken

    /**
     * Dynamic pitch/amplitude ratchet (`0.0f..1.0f`) for sliders, handle pull tension, and Hz milestones.
     * Quantized into 8 pre-compiled amplitude buckets so rapid drags allocate 0 bytes on the heap.
     */
    @JvmInline
    value class SliderStep(val fraction: Float) : HapticToken
}

@Immutable
class PentasHaptics private constructor(context: Context) : HapticFeedback {
    private val appContext = context.applicationContext
    private val vibrator: Vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        val vm = appContext.getSystemService(Context.VIBRATOR_MANAGER_SERVICE) as? VibratorManager
        vm?.defaultVibrator ?: appContext.getSystemService(Vibrator::class.java)
    } else {
        @Suppress("DEPRECATION")
        appContext.getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
    }

    /**
     * `USAGE_HARDWARE_FEEDBACK` ensures floating game-overlay touch haptics remain crisp and responsive
     * even while game DND is active or Hentak 4D audio-to-haptic streams are running.
     */
    private val hardwareAttrs: VibrationAttributes =
        VibrationAttributes.Builder()
            .setUsage(VibrationAttributes.USAGE_HARDWARE_FEEDBACK)
            .build()

    private val hasVibrator: Boolean = runCatching { vibrator.hasVibrator() }.getOrDefault(false)

    private val supportsRichPrimitives: Boolean = runCatching {
        if (!hasVibrator) return@runCatching false
        val supported = vibrator.arePrimitivesSupported(
            Composition.PRIMITIVE_TICK,
            Composition.PRIMITIVE_CLICK,
            Composition.PRIMITIVE_QUICK_RISE,
            Composition.PRIMITIVE_QUICK_FALL,
            Composition.PRIMITIVE_LOW_TICK,
            Composition.PRIMITIVE_THUD,
        )
        supported.isNotEmpty() && supported.all { it }
    }.getOrDefault(false)

    private val supportsBasicTicks: Boolean = runCatching {
        if (!hasVibrator) return@runCatching false
        val supported = vibrator.arePrimitivesSupported(
            Composition.PRIMITIVE_TICK,
            Composition.PRIMITIVE_CLICK,
        )
        supported.isNotEmpty() && supported.all { it }
    }.getOrDefault(false)

    /**
     * Pre-compiled effect banks for the 3 intensity tiers (`0` = Soft 0.68x, `1` = Crisp 1.0x, `2` = Strong 1.25x).
     * Compiled once at startup so runtime playback is 100% zero-allocation.
     */
    private val tierBanks: Array<TierBank> = Array(3) { tierIdx ->
        val gain = when (tierIdx) {
            0 -> 0.68f
            2 -> 1.25f
            else -> 1.0f
        }
        TierBank(gain)
    }

    private var lastSliderTickUptimeMs: Long = 0L
    private var lastDiscreteUptimeMs: Long = 0L

    /**
     * Global intensity level (`0` = Off, `1` = Soft, `2` = Crisp [Default], `3` = Strong).
     * Backed by `persist.sys.pentas.haptics_intensity` (and fallback `persist.yasvara.haptics.intensity`)
     * so both the floating overlay service and Pentas activities stay in sync with zero binder IPC.
     */
    val intensityLevel: Int
        get() = runCatching {
            val sysProp = SystemProperties.getInt(PROP_PENTAS_HAPTICS, -1)
            if (sysProp in 0..3) sysProp
            else SystemProperties.getInt(PROP_VENDOR_HAPTICS, LEVEL_CRISP).coerceIn(0, 3)
        }.getOrDefault(LEVEL_CRISP)

    fun setIntensityLevel(level: Int, preview: Boolean = true) {
        val clamped = level.coerceIn(0, 3)
        runCatching { SystemProperties.set(PROP_PENTAS_HAPTICS, clamped.toString()) }
        if (preview && clamped > 0) {
            perform(
                when (clamped) {
                    LEVEL_SOFT -> HapticToken.TapLight
                    LEVEL_STRONG -> HapticToken.SuccessCelebration
                    else -> HapticToken.SwitchOn
                },
                force = true,
            )
        }
    }

    fun perform(token: HapticToken, enabled: Boolean = true, force: Boolean = false) {
        if (!enabled || !hasVibrator) return
        val level = intensityLevel
        if (level <= LEVEL_OFF && !force) return
        val bank = tierBanks[(level - 1).coerceIn(0, 2)]

        val now = SystemClock.uptimeMillis()
        val effect: VibrationEffect = when (token) {
            is HapticToken.SliderStep -> {
                if (!force && now - lastSliderTickUptimeMs < SLIDER_COOLDOWN_MS) return
                lastSliderTickUptimeMs = now
                val bucket = (token.fraction.coerceIn(0f, 1f) * 7f).toInt().coerceIn(0, 7)
                bank.sliderBuckets[bucket]
            }
            HapticToken.BoundaryLimit -> {
                if (!force && now - lastDiscreteUptimeMs < BOUNDARY_COOLDOWN_MS) return
                lastDiscreteUptimeMs = now
                lastSliderTickUptimeMs = now
                bank.boundaryLimit
            }
            else -> {
                if (!force && now - lastDiscreteUptimeMs < DISCRETE_COOLDOWN_MS) return
                lastDiscreteUptimeMs = now
                bank.forToken(token)
            }
        }

        runCatching { vibrator.vibrate(effect, hardwareAttrs) }
    }

    /** Name the UI call sites use. */
    fun play(token: HapticToken, enabled: Boolean = true, force: Boolean = false) {
        perform(token, enabled, force)
    }

    /**
     * Bridges standard Compose `LocalHapticFeedback.current.performHapticFeedback(...)` calls
     * directly into [PentasHaptics] so every Material 3 & custom caller gets Duolingo-grade envelopes.
     */
    override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) {
        val token = when (hapticFeedbackType) {
            HapticFeedbackType.LongPress -> HapticToken.ThumbGrab
            HapticFeedbackType.TextHandleMove -> HapticToken.DrawerExpand
            HapticFeedbackType.ToggleOn -> HapticToken.SwitchOn
            HapticFeedbackType.ToggleOff -> HapticToken.SwitchOff
            HapticFeedbackType.Confirm -> HapticToken.SuccessCelebration
            HapticFeedbackType.Reject -> HapticToken.WarningAlert
            HapticFeedbackType.GestureThresholdActivate -> HapticToken.HandlePullOpen
            HapticFeedbackType.GestureEnd -> HapticToken.EdgeSnap
            HapticFeedbackType.SegmentFrequentTick -> HapticToken.SliderStep(0.55f)
            else -> HapticToken.ChipSelect
        }
        perform(token)
    }

    private inner class TierBank(private val gain: Float) {
        private fun s(base: Float): Float = (base * gain).coerceIn(0.10f, 1.0f)

        val tapLight: VibrationEffect = composeEffect(VibrationEffect.EFFECT_TICK) {
            addPrimitive(Composition.PRIMITIVE_TICK, s(0.52f))
        }

        val chipSelect: VibrationEffect = composeEffect(VibrationEffect.EFFECT_CLICK) {
            if (supportsRichPrimitives) {
                addPrimitive(Composition.PRIMITIVE_LOW_TICK, s(0.42f))
                addPrimitive(Composition.PRIMITIVE_CLICK, s(0.76f), 11)
            } else {
                addPrimitive(Composition.PRIMITIVE_TICK, s(0.45f))
                addPrimitive(Composition.PRIMITIVE_CLICK, s(0.76f), 11)
            }
        }

        val switchOn: VibrationEffect = composeEffect(VibrationEffect.EFFECT_CLICK) {
            if (supportsRichPrimitives) {
                addPrimitive(Composition.PRIMITIVE_QUICK_RISE, s(0.62f))
                addPrimitive(Composition.PRIMITIVE_CLICK, s(0.94f), 16)
            } else {
                addPrimitive(Composition.PRIMITIVE_TICK, s(0.55f))
                addPrimitive(Composition.PRIMITIVE_CLICK, s(0.95f), 16)
            }
        }

        val switchOff: VibrationEffect = composeEffect(VibrationEffect.EFFECT_TICK) {
            if (supportsRichPrimitives) {
                addPrimitive(Composition.PRIMITIVE_QUICK_FALL, s(0.56f))
                addPrimitive(Composition.PRIMITIVE_LOW_TICK, s(0.44f), 14)
            } else {
                addPrimitive(Composition.PRIMITIVE_CLICK, s(0.55f))
                addPrimitive(Composition.PRIMITIVE_TICK, s(0.35f), 14)
            }
        }

        val thumbGrab: VibrationEffect = composeEffect(VibrationEffect.EFFECT_TICK) {
            if (supportsRichPrimitives) {
                addPrimitive(Composition.PRIMITIVE_LOW_TICK, s(0.48f))
                addPrimitive(Composition.PRIMITIVE_TICK, s(0.66f), 10)
            } else {
                addPrimitive(Composition.PRIMITIVE_TICK, s(0.65f))
            }
        }

        val edgeSnap: VibrationEffect = composeEffect(VibrationEffect.EFFECT_CLICK) {
            if (supportsRichPrimitives) {
                addPrimitive(Composition.PRIMITIVE_CLICK, s(0.78f))
                addPrimitive(Composition.PRIMITIVE_LOW_TICK, s(0.40f), 14)
            } else {
                addPrimitive(Composition.PRIMITIVE_CLICK, s(0.78f))
            }
        }

        val boundaryLimit: VibrationEffect = composeEffect(VibrationEffect.EFFECT_HEAVY_CLICK) {
            if (supportsRichPrimitives) {
                addPrimitive(Composition.PRIMITIVE_THUD, s(0.90f))
                addPrimitive(Composition.PRIMITIVE_TICK, s(0.52f), 18)
            } else {
                addPrimitive(Composition.PRIMITIVE_CLICK, s(1.0f))
                addPrimitive(Composition.PRIMITIVE_TICK, s(0.60f), 18)
            }
        }

        val handlePullOpen: VibrationEffect = composeEffect(VibrationEffect.EFFECT_HEAVY_CLICK) {
            if (supportsRichPrimitives) {
                addPrimitive(Composition.PRIMITIVE_QUICK_RISE, s(0.74f))
                addPrimitive(Composition.PRIMITIVE_CLICK, s(1.0f), 14)
            } else {
                addPrimitive(Composition.PRIMITIVE_TICK, s(0.65f))
                addPrimitive(Composition.PRIMITIVE_CLICK, s(1.0f), 14)
            }
        }

        val panelDismiss: VibrationEffect = composeEffect(VibrationEffect.EFFECT_TICK) {
            if (supportsRichPrimitives) {
                addPrimitive(Composition.PRIMITIVE_QUICK_FALL, s(0.48f))
            } else {
                addPrimitive(Composition.PRIMITIVE_TICK, s(0.42f))
            }
        }

        val drawerExpand: VibrationEffect = composeEffect(VibrationEffect.EFFECT_TICK) {
            if (supportsRichPrimitives) {
                addPrimitive(Composition.PRIMITIVE_QUICK_RISE, s(0.52f))
                addPrimitive(Composition.PRIMITIVE_TICK, s(0.68f), 12)
            } else {
                addPrimitive(Composition.PRIMITIVE_TICK, s(0.62f))
            }
        }

        val successCelebration: VibrationEffect = composeEffect(VibrationEffect.EFFECT_DOUBLE_CLICK) {
            if (supportsRichPrimitives) {
                addPrimitive(Composition.PRIMITIVE_TICK, s(0.50f))
                addPrimitive(Composition.PRIMITIVE_QUICK_RISE, s(0.78f), 24)
                addPrimitive(Composition.PRIMITIVE_CLICK, s(1.0f), 20)
            } else {
                addPrimitive(Composition.PRIMITIVE_TICK, s(0.55f))
                addPrimitive(Composition.PRIMITIVE_CLICK, s(0.85f), 26)
                addPrimitive(Composition.PRIMITIVE_CLICK, s(1.0f), 22)
            }
        }

        val warningAlert: VibrationEffect = composeEffect(VibrationEffect.EFFECT_DOUBLE_CLICK) {
            if (supportsRichPrimitives) {
                addPrimitive(Composition.PRIMITIVE_THUD, s(0.85f))
                addPrimitive(Composition.PRIMITIVE_THUD, s(1.0f), 42)
            } else {
                addPrimitive(Composition.PRIMITIVE_CLICK, s(0.90f))
                addPrimitive(Composition.PRIMITIVE_CLICK, s(1.0f), 42)
            }
        }

        val sliderBuckets: Array<VibrationEffect> = Array(8) { idx ->
            val rawScale = 0.28f + (idx / 7f) * 0.62f
            composeEffect(VibrationEffect.EFFECT_TICK) {
                addPrimitive(Composition.PRIMITIVE_TICK, s(rawScale))
            }
        }

        fun forToken(token: HapticToken): VibrationEffect = when (token) {
            HapticToken.TapLight -> tapLight
            HapticToken.ChipSelect -> chipSelect
            HapticToken.SwitchOn -> switchOn
            HapticToken.SwitchOff -> switchOff
            HapticToken.ThumbGrab -> thumbGrab
            HapticToken.EdgeSnap -> edgeSnap
            HapticToken.BoundaryLimit -> boundaryLimit
            HapticToken.HandlePullOpen -> handlePullOpen
            HapticToken.PanelDismiss -> panelDismiss
            HapticToken.DrawerExpand -> drawerExpand
            HapticToken.SuccessCelebration -> successCelebration
            HapticToken.WarningAlert -> warningAlert
            is HapticToken.SliderStep -> sliderBuckets[(token.fraction.coerceIn(0f, 1f) * 7f).toInt().coerceIn(0, 7)]
        }

        private inline fun composeEffect(
            fallbackPredefined: Int,
            block: Composition.() -> Unit,
        ): VibrationEffect {
            return if (supportsRichPrimitives || supportsBasicTicks) {
                runCatching {
                    VibrationEffect.startComposition().apply(block).compose()
                }.getOrElse {
                    VibrationEffect.createPredefined(fallbackPredefined)
                }
            } else {
                VibrationEffect.createPredefined(fallbackPredefined)
            }
        }
    }

    companion object {
        const val PROP_PENTAS_HAPTICS = "persist.sys.pentas.haptics_intensity"
        const val PROP_VENDOR_HAPTICS = "persist.yasvara.haptics.intensity"

        const val LEVEL_OFF = 0
        const val LEVEL_SOFT = 1
        const val LEVEL_CRISP = 2
        const val LEVEL_STRONG = 3

        private const val SLIDER_COOLDOWN_MS = 13L
        private const val DISCRETE_COOLDOWN_MS = 18L
        private const val BOUNDARY_COOLDOWN_MS = 28L

        private val instances = ConcurrentHashMap<Context, PentasHaptics>(1)

        fun get(context: Context): PentasHaptics {
            val app = context.applicationContext
            return instances.getOrPut(app) { PentasHaptics(app) }
        }
    }
}

val LocalPentasHaptics = staticCompositionLocalOf<PentasHaptics> {
    error("Pentas haptics are not provided")
}

@Composable
fun rememberPentasHaptics(): PentasHaptics {
    val context = LocalContext.current
    return remember(context) { PentasHaptics.get(context) }
}

/**
 * Drop-in replacement for [Modifier.clickable] that automatically triggers a Duolingo-style [HapticToken].
 */
fun Modifier.pentasClickable(
    token: HapticToken = HapticToken.TapLight,
    enabled: Boolean = true,
    role: Role? = null,
    onClick: () -> Unit,
): Modifier = composed {
    val haptics = LocalPentasHaptics.current
    this.clickable(
        enabled = enabled,
        role = role,
    ) {
        haptics?.perform(token)
        onClick()
    }
}

/**
 * Drop-in replacement for [Modifier.combinedClickable] with distinct tap and long-press [HapticToken]s.
 */
@OptIn(ExperimentalFoundationApi::class)
fun Modifier.pentasCombinedClickable(
    tapToken: HapticToken = HapticToken.TapLight,
    longPressToken: HapticToken = HapticToken.ThumbGrab,
    enabled: Boolean = true,
    role: Role? = null,
    onLongClick: (() -> Unit)? = null,
    onClick: () -> Unit,
): Modifier = composed {
    val haptics = LocalPentasHaptics.current
    val src = remember { MutableInteractionSource() }
    this.combinedClickable(
        interactionSource = src,
        indication = null,
        enabled = enabled,
        role = role,
        onLongClick = onLongClick?.let {
            {
                haptics?.perform(longPressToken)
                it()
            }
        },
        onClick = {
            haptics?.perform(tapToken)
            onClick()
        },
    )
}

/*
 * SPDX-FileCopyrightText: The Yasvara Project
 * SPDX-License-Identifier: Apache-2.0
 */
package org.yasvara.pentas.overlay.handle

import androidx.compose.runtime.Composable
import org.yasvara.pentas.data.AppSettings

/** All 20 creative edge-handle visual presets for the Pentas in-game sidebar. */
enum class HandleStyle(
    val id: String,
    val label: String,
    val category: String,
) {
    CLASSIC("classic", "Classic Pill", "Minimal"),
    CHEVRON("chevron", "Chevron Tab", "Minimal"),
    NEON_STRIP("neon_strip", "Neon Edge Strip", "Gaming"),
    FLOATING_ORB("floating_orb", "Floating Orb", "Floating"),
    NOTCH_WING("notch_wing", "Notch Wing", "Ergonomic"),
    FPS_BADGE("fps_badge", "FPS Live Badge", "Telemetry"),
    TRIPLE_DOT("dual_dot", "Triple-Dot Grip", "Minimal"),
    ROG_BLADE("rog_blade", "ROG Blade", "Gaming"),
    HYPER_GLASS("hyper_glass", "HyperOS Glass", "OS Style"),
    LIQUID_DROP("liquid_drop", "Liquid Drop", "Expressive"),
    THERMAL_PULSE("thermal_pulse", "Thermal Pulse", "Telemetry"),
    DUAL_SPLIT("dual_split", "Dual-Action Split", "Smart"),
    HEX_TRIGGER("hex_latch", "Hex Trigger", "Gaming"),
    STEALTH_LINE("stealth_line", "Stealth Hairline", "Invisible"),
    CYBER_BRACKET("cyber_bracket", "Cyber Bracket", "Gaming"),
    RING_HALO("ring_halo", "Ring Halo", "Floating"),
    BATTERY_ARC("battery_arc", "Battery Arc Bar", "Telemetry"),
    MINI_ISLAND("mini_island", "Mini Island HUD", "Telemetry"),
    SWIPE_RIBBON("swipe_ribbon", "Swipe Ribbon", "Expressive"),
    GESTURE_ONLY("gesture_only", "Gesture Only", "Invisible");

    companion object {
        fun fromId(id: String): HandleStyle = entries.firstOrNull { it.id == id } ?: CLASSIC
    }
}

/** Optional quick gesture action triggered on deliberate swipe up/down on the edge handle. */
enum class HandleQuickAction(val key: String, val label: String) {
    NONE("none", "Off"),
    SCREENSHOT("screenshot", "Screenshot"),
    TOGGLE_BYPASS("toggle_bypass", "Toggle Bypass"),
    NEXT_THERMAL("next_thermal", "Next Thermal");

    companion object {
        fun fromKey(key: String): HandleQuickAction = entries.firstOrNull { it.key == key } ?: NONE
    }
}

/** Snapshot of basic + advanced edge-handle settings. */
data class HandleConfig(
    val style: HandleStyle,
    val idleAlpha: Float,
    val activeAlpha: Float,
    val scale: Float,
    val edgeMarginDp: Int,
    val autoHideMs: Long,
    val glowEnabled: Boolean,
    val hapticsEnabled: Boolean,
    val swipeUpAction: HandleQuickAction,
    val swipeDownAction: HandleQuickAction,
)

@Composable
fun rememberHandleConfig(settings: AppSettings): HandleConfig = HandleConfig(
    style = HandleStyle.fromId(settings.handleStyleState.value),
    idleAlpha = settings.handleIdleAlphaState.value / 100f,
    activeAlpha = settings.handleActiveAlphaState.value / 100f,
    scale = settings.handleScaleState.value / 100f,
    edgeMarginDp = settings.handleEdgeMarginDpState.value,
    autoHideMs = settings.handleAutoHideSecState.value * 1000L,
    glowEnabled = settings.handleGlowEnabledState.value,
    hapticsEnabled = settings.handleHapticsState.value,
    swipeUpAction = HandleQuickAction.fromKey(settings.handleSwipeUpActionState.value),
    swipeDownAction = HandleQuickAction.fromKey(settings.handleSwipeDownActionState.value),
)

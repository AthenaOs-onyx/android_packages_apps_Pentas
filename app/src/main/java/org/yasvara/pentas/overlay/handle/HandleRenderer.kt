/*
 * SPDX-FileCopyrightText: The Yasvara Project
 * SPDX-License-Identifier: Apache-2.0
 */
package org.yasvara.pentas.overlay.handle

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.yasvara.pentas.R
import org.yasvara.pentas.ui.kit.Glyph
import org.yasvara.pentas.ui.kit.Kit
import org.yasvara.pentas.ui.kit.num

/** Optional live telemetry fed into telemetry-aware pill styles (FPS Badge, Thermal Pulse, Battery Arc, Mini Island). */
data class HandleTelemetry(
    val fps: Int = 120,
    val tempC: Float = 38f,
    val batteryPct: Int = 80,
)

/**
 * Pure visual composable for all 20 edge-handle styles.
 * Used identically by [org.yasvara.pentas.overlay.Sidebar] and the Settings Studio Live Preview.
 */
@Composable
fun HandleVisual(
    style: HandleStyle,
    onLeft: Boolean,
    isIdle: Boolean,
    pressed: Boolean,
    floating: Boolean,
    config: HandleConfig,
    telemetry: HandleTelemetry = HandleTelemetry(),
    previewMode: Boolean = false,
) {
    val cs = MaterialTheme.colorScheme
    val alpha by animateFloatAsState(
        when {
            floating || pressed -> 1f
            style == HandleStyle.GESTURE_ONLY -> if (previewMode) 0.55f else 0.02f
            isIdle -> config.idleAlpha
            else -> config.activeAlpha
        },
        label = "hAlpha",
    )
    val scale by animateFloatAsState(
        (if (floating) 1.08f else if (pressed) 1.04f else 1f) * config.scale,
        Kit.fast(),
        label = "hScale",
    )

    // Floating reposition mode uses a clear 3-dot M3 Expressive drag capsule across all styles.
    if (floating) {
        val w by animateDpAsState(18.dp, Kit.fast(), label = "fw")
        val h by animateDpAsState(56.dp, Kit.fast(), label = "fh")
        Box(
            Modifier
                .size(w, h)
                .graphicsLayer {
                    this.alpha = alpha
                    scaleX = scale
                    scaleY = scale
                }
                .clip(CircleShape)
                .background(cs.primaryContainer)
                .border(1.5.dp, cs.primary, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                verticalArrangement = Arrangement.spacedBy(4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                repeat(3) {
                    Box(Modifier.size(4.dp).clip(CircleShape).background(cs.onPrimaryContainer))
                }
            }
        }
        return
    }

    val edgePad = if (previewMode) 0.dp else config.edgeMarginDp.dp
    val baseMod = Modifier
        .padding(horizontal = edgePad)
        .graphicsLayer {
            this.alpha = alpha
            scaleX = scale
            scaleY = scale
        }

    val pressBoost = if (pressed) 2.dp else 0.dp
    val edgeShape = if (onLeft) {
        RoundedCornerShape(topEnd = 14.dp, bottomEnd = 14.dp)
    } else {
        RoundedCornerShape(topStart = 14.dp, bottomStart = 14.dp)
    }

    when (style) {
        HandleStyle.CLASSIC -> {
            Box(
                baseMod
                    .size(5.dp + pressBoost, 48.dp + pressBoost)
                    .clip(CircleShape)
                    .background(cs.primary)
                    .border(0.75.dp, cs.onPrimary.copy(alpha = 0.25f), CircleShape),
            )
        }

        HandleStyle.CHEVRON -> {
            Box(
                baseMod
                    .size(16.dp + pressBoost, 44.dp)
                    .clip(edgeShape)
                    .background(cs.surfaceContainerHigh.copy(alpha = 0.92f))
                    .border(1.dp, cs.primary.copy(alpha = 0.7f), edgeShape),
                contentAlignment = Alignment.Center,
            ) {
                Glyph(
                    if (onLeft) R.drawable.sym_chevron_right else R.drawable.sym_chevron_left,
                    tint = cs.primary,
                    size = 13.dp,
                )
            }
        }

        HandleStyle.NEON_STRIP -> {
            val glowBrush = Brush.verticalGradient(
                listOf(cs.primary.copy(alpha = 0.2f), cs.primary, Color.White, cs.primary, cs.primary.copy(alpha = 0.2f)),
            )
            Box(
                baseMod
                    .size(4.dp + pressBoost, 56.dp)
                    .clip(CircleShape)
                    .background(if (config.glowEnabled) glowBrush else Brush.verticalGradient(listOf(cs.primary, cs.primary))),
            )
        }

        HandleStyle.FLOATING_ORB -> {
            Box(
                baseMod
                    .size(28.dp + pressBoost)
                    .clip(CircleShape)
                    .background(cs.surfaceContainerHigh.copy(alpha = 0.92f))
                    .border(1.5.dp, cs.primary, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                Glyph(R.drawable.sym_videogame_asset, tint = cs.primary, size = 14.dp)
            }
        }

        HandleStyle.NOTCH_WING -> {
            val wingShape = if (onLeft) {
                RoundedCornerShape(topEnd = 18.dp, bottomEnd = 18.dp)
            } else {
                RoundedCornerShape(topStart = 18.dp, bottomStart = 18.dp)
            }
            Box(
                baseMod
                    .size(11.dp + pressBoost, 54.dp)
                    .clip(wingShape)
                    .background(Brush.verticalGradient(listOf(cs.primary, cs.primaryContainer))),
            )
        }

        HandleStyle.FPS_BADGE -> {
            Box(
                baseMod
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xD80A0C12))
                    .border(1.dp, cs.primary, RoundedCornerShape(10.dp))
                    .padding(horizontal = 6.dp, vertical = 4.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text("${telemetry.fps}", style = num(10.sp, 700), color = cs.primary)
            }
        }

        HandleStyle.TRIPLE_DOT -> {
            Column(
                baseMod
                    .clip(CircleShape)
                    .background(cs.surfaceContainerHigh.copy(alpha = 0.85f))
                    .border(0.75.dp, cs.outlineVariant, CircleShape)
                    .padding(horizontal = 3.dp, vertical = 6.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                repeat(3) {
                    Box(Modifier.size(4.dp).clip(CircleShape).background(cs.primary))
                }
            }
        }

        HandleStyle.ROG_BLADE -> {
            val bladeShape = GenericShape { size, _ ->
                if (onLeft) {
                    moveTo(0f, 0f)
                    lineTo(size.width, size.height * 0.16f)
                    lineTo(size.width, size.height * 0.84f)
                    lineTo(0f, size.height)
                } else {
                    moveTo(size.width, 0f)
                    lineTo(0f, size.height * 0.16f)
                    lineTo(0f, size.height * 0.84f)
                    lineTo(size.width, size.height)
                }
                close()
            }
            Box(
                baseMod
                    .size(10.dp + pressBoost, 54.dp)
                    .clip(bladeShape)
                    .background(Brush.verticalGradient(listOf(Color(0xFFFF1E42), cs.primary))),
            )
        }

        HandleStyle.HYPER_GLASS -> {
            Box(
                baseMod
                    .size(6.dp + pressBoost, 54.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.42f))
                    .border(0.75.dp, Color.White.copy(alpha = 0.55f), CircleShape),
            )
        }

        HandleStyle.LIQUID_DROP -> {
            val dropShape = if (onLeft) {
                RoundedCornerShape(topEnd = 24.dp, bottomEnd = 24.dp)
            } else {
                RoundedCornerShape(topStart = 24.dp, bottomStart = 24.dp)
            }
            Box(
                baseMod
                    .size(16.dp + pressBoost, 38.dp)
                    .clip(dropShape)
                    .background(cs.primary),
                contentAlignment = Alignment.Center,
            ) {
                Box(Modifier.size(5.dp).clip(CircleShape).background(cs.onPrimary))
            }
        }

        HandleStyle.THERMAL_PULSE -> {
            val pulse = rememberInfiniteTransition(label = "thermPulse").animateFloat(
                initialValue = 0.65f,
                targetValue = 1f,
                animationSpec = infiniteRepeatable(tween(1100), RepeatMode.Reverse),
                label = "pulseVal",
            )
            val heatColor = when {
                telemetry.tempC >= 42f -> Color(0xFFEF4444)
                telemetry.tempC >= 38f -> Color(0xFFF59E0B)
                else -> Color(0xFF22C55E)
            }
            Box(
                baseMod
                    .size(6.dp + pressBoost, 48.dp)
                    .graphicsLayer { this.alpha = if (config.glowEnabled) pulse.value else 1f }
                    .clip(CircleShape)
                    .background(heatColor),
            )
        }

        HandleStyle.DUAL_SPLIT -> {
            Column(baseMod, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Box(Modifier.size(6.dp + pressBoost, 22.dp).clip(CircleShape).background(cs.primary))
                Box(Modifier.size(6.dp + pressBoost, 22.dp).clip(CircleShape).background(cs.tertiary))
            }
        }

        HandleStyle.HEX_TRIGGER -> {
            val hex = GenericShape { size, _ ->
                moveTo(size.width * 0.25f, 0f)
                lineTo(size.width, size.height * 0.16f)
                lineTo(size.width, size.height * 0.84f)
                lineTo(size.width * 0.25f, size.height)
                lineTo(0f, size.height * 0.78f)
                lineTo(0f, size.height * 0.22f)
                close()
            }
            Box(
                baseMod
                    .size(15.dp + pressBoost, 42.dp)
                    .clip(hex)
                    .background(cs.surfaceContainerHigh)
                    .border(1.5.dp, cs.primary, hex),
                contentAlignment = Alignment.Center,
            ) {
                Box(Modifier.size(3.5.dp, 14.dp).clip(CircleShape).background(cs.primary))
            }
        }

        HandleStyle.STEALTH_LINE -> {
            Box(
                baseMod
                    .size(2.5.dp + pressBoost, 44.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.55f)),
            )
        }

        HandleStyle.CYBER_BRACKET -> {
            Canvas(baseMod.size(12.dp, 46.dp)) {
                val stroke = 2.2.dp.toPx()
                val edgeX = if (onLeft) size.width - stroke else stroke
                val tipX = if (onLeft) stroke else size.width - stroke
                val path = Path().apply {
                    moveTo(tipX, stroke)
                    lineTo(edgeX, stroke)
                    lineTo(edgeX, size.height - stroke)
                    lineTo(tipX, size.height - stroke)
                }
                drawPath(path, cs.primary, style = androidx.compose.ui.graphics.drawscope.Stroke(stroke, cap = StrokeCap.Round))
            }
        }

        HandleStyle.RING_HALO -> {
            Box(
                baseMod
                    .size(24.dp + pressBoost)
                    .clip(CircleShape)
                    .background(Color.Black.copy(alpha = 0.35f))
                    .border(2.5.dp, cs.primary, CircleShape),
            )
        }

        HandleStyle.BATTERY_ARC -> {
            val fillFrac = (telemetry.batteryPct / 100f).coerceIn(0.05f, 1f)
            val battColor = when {
                telemetry.batteryPct <= 20 -> Color(0xFFEF4444)
                telemetry.batteryPct <= 45 -> Color(0xFFF59E0B)
                else -> Color(0xFF22C55E)
            }
            Box(
                baseMod
                    .size(8.dp + pressBoost, 50.dp)
                    .clip(CircleShape)
                    .background(Color.White.copy(alpha = 0.16f))
                    .padding(1.5.dp),
                contentAlignment = Alignment.BottomCenter,
            ) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .fillMaxHeight(fillFrac)
                        .clip(CircleShape)
                        .background(battColor),
                )
            }
        }

        HandleStyle.MINI_ISLAND -> {
            val dotColor = if (telemetry.tempC >= 42f) Color(0xFFEF4444) else cs.primary
            Row(
                baseMod
                    .clip(CircleShape)
                    .background(Color(0xE00A0C12))
                    .border(1.dp, Color.White.copy(alpha = 0.18f), CircleShape)
                    .padding(horizontal = 6.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Box(Modifier.size(6.dp).clip(CircleShape).background(dotColor))
                Text("${telemetry.fps}", style = num(9.5.sp, 700), color = Color.White)
            }
        }

        HandleStyle.SWIPE_RIBBON -> {
            Box(
                baseMod
                    .size(14.dp + pressBoost, 42.dp)
                    .clip(edgeShape)
                    .background(cs.primaryContainer)
                    .border(1.dp, cs.primary, edgeShape),
                contentAlignment = Alignment.Center,
            ) {
                Box(Modifier.size(2.5.dp, 18.dp).clip(CircleShape).background(cs.primary))
            }
        }

        HandleStyle.GESTURE_ONLY -> {
            Box(
                baseMod
                    .size(10.dp, 54.dp)
                    .clip(RoundedCornerShape(8.dp))
                    .border(
                        width = if (previewMode) 1.dp else 0.dp,
                        color = if (previewMode) cs.outline else Color.Transparent,
                        shape = RoundedCornerShape(8.dp),
                    ),
            )
        }
    }
}

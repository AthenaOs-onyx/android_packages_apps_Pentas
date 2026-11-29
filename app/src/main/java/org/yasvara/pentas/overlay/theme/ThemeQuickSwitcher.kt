/*
 * SPDX-FileCopyrightText: The Yasvara Project
 * SPDX-License-Identifier: Apache-2.0
 */
package org.yasvara.pentas.overlay.theme

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import org.yasvara.pentas.R
import org.yasvara.pentas.overlay.LocalOverlay
import org.yasvara.pentas.ui.kit.Glyph
import org.yasvara.pentas.ui.kit.Kit
import org.yasvara.pentas.ui.kit.label

/**
 * Compact in-sidebar popover allowing instant hot-swapping between all registered Gamebar themes
 * without leaving the active game.
 */
@Composable
fun ThemeQuickSwitcherOverlay(
    visible: Boolean,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val o = LocalOverlay.current
    val cs = MaterialTheme.colorScheme
    val haptic = LocalHapticFeedback.current
    val currentId by o.settings.themeIdState

    AnimatedVisibility(
        visible = visible,
        enter = expandVertically(Kit.fast()) + fadeIn(Kit.fast()),
        exit = shrinkVertically(Kit.fast()) + fadeOut(Kit.fast()),
        modifier = modifier,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(18.dp))
                .background(cs.surfaceContainerHighest.copy(alpha = 0.98f))
                .border(1.dp, cs.outlineVariant, RoundedCornerShape(18.dp))
                .padding(8.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Glyph(R.drawable.sym_palette, cs.primary, 14.dp)
                Spacer(Modifier.size(6.dp))
                Text("Quick Theme", style = label(11.sp, 650), color = cs.onSurface)
                Spacer(Modifier.weight(1f))
                Box(
                    Modifier.size(22.dp).clip(CircleShape).clickable(onClick = onDismiss),
                    contentAlignment = Alignment.Center,
                ) {
                    Glyph(R.drawable.sym_close, cs.onSurfaceVariant, 13.dp, "Close")
                }
            }
            o.themes.all.forEach { theme ->
                val selected = theme.id == currentId
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (selected) cs.primaryContainer else cs.surfaceContainer)
                        .clickable {
                            o.settings.themeId = theme.id
                            haptic.performHapticFeedback(HapticFeedbackType.SegmentTick)
                            onDismiss()
                        }
                        .padding(horizontal = 10.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Box(
                        Modifier
                            .size(24.dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(theme.signatureAccent.copy(alpha = 0.18f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Glyph(theme.iconRes, theme.signatureAccent, 15.dp, theme.name)
                    }
                    Text(
                        theme.name,
                        Modifier.weight(1f),
                        style = label(11.5.sp, if (selected) 650 else 500),
                        color = if (selected) cs.onPrimaryContainer else cs.onSurface,
                        maxLines = 1,
                    )
                    Text(
                        theme.tag,
                        style = label(9.5.sp),
                        color = if (selected) cs.onPrimaryContainer.copy(alpha = 0.8f) else cs.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

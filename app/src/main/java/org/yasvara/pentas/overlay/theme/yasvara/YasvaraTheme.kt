/*
 * SPDX-FileCopyrightText: The Yasvara Project
 * SPDX-License-Identifier: Apache-2.0
 */
package org.yasvara.pentas.overlay.theme.yasvara

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import org.yasvara.pentas.R
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import org.yasvara.pentas.overlay.LocalOverlay
import org.yasvara.pentas.overlay.theme.GamebarTheme
import org.yasvara.pentas.overlay.theme.ThemeQuickSwitcherOverlay
import org.yasvara.pentas.overlay.ui.Panel
import org.yasvara.pentas.overlay.ui.PanelWidth
import org.yasvara.pentas.overlay.ui.Rail
import javax.inject.Inject
import javax.inject.Singleton

/** Default Pentas Material 3 Expressive theme (320dp Panel + 52dp Rail). */
@Singleton
class YasvaraTheme @Inject constructor() : GamebarTheme {
    override val id = "yasvara"
    override val name = "Yasvara M3E"
    override val tag = "Default · Expressive"
    override val description = "320dp Panel + 52dp Rail, 4 morphing live tiles, Thermal Switcher, M3 Expressive motion."
    override val signatureAccent = Color(0xFF7DD3FC)
    override val iconRes = R.drawable.ic_brand_yasvara
    override val sortOrder = 0

    @Composable
    override fun Render(mode: Int, onLeft: Boolean, close: () -> Unit) {
        val o = LocalOverlay.current
        val pickerOpen by o.state.themePickerOpen
        Box {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (onLeft) {
                    Rail(close)
                    Panel(mode)
                } else {
                    Panel(mode)
                    Rail(close)
                }
            }
            ThemeQuickSwitcherOverlay(
                visible = pickerOpen,
                onDismiss = { o.state.themePickerOpen.value = false },
                modifier = Modifier
                    .width(PanelWidth - 16.dp)
                    .align(if (onLeft) Alignment.TopEnd else Alignment.TopStart)
                    .padding(top = 46.dp, start = 8.dp, end = 8.dp),
            )
        }
    }
}

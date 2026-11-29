/*
 * SPDX-FileCopyrightText: The Yasvara Project
 * SPDX-License-Identifier: Apache-2.0
 */
package org.yasvara.pentas.overlay.theme.oxygenos

import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import org.yasvara.pentas.R
import org.yasvara.pentas.overlay.theme.GamebarTheme
import org.yasvara.pentas.overlay.theme.coloros.OplusGameAssistantSurface
import javax.inject.Inject
import javax.inject.Singleton

/**
 * 1:1 OxygenOS 16 OP Gaming Core Toolkit (`com.oplus.games` v10.44.36):
 * Exact OPlus Games layout geometry (`332dp x 336dp` detached 60dp nav capsule + 266dp glass panel)
 * with OnePlus Red (`#EB493D` / `#C41442`) brand palette, `OP Gaming Core` wordmark & `Hyper HDR`.
 */
@Singleton
class OxygenOsTheme @Inject constructor() : GamebarTheme {
    override val id = "oxygenos"
    override val name = "OxygenOS Toolkit"
    override val tag = "1:1 OP Gaming Core"
    override val description = "OnePlus Red 60dp capsule, OP Gaming Core dual FPS/Ping dials, Hyper HDR & 3-col inverted glass tiles."
    override val signatureAccent = Color(0xFFEB493D)
    override val iconRes = R.drawable.ic_brand_oxygenos
    override val sortOrder = 3

    override fun preferredHeightDp(isLandscape: Boolean): Int = 336

    @Composable
    override fun Render(mode: Int, onLeft: Boolean, close: () -> Unit) {
        OplusGameAssistantSurface(
            brandWordmark = "OP Gaming Core",
            hdrFeatureName = "Hyper HDR",
            primaryBrandColor = Color(0xFFEB493D),
            onLeft = onLeft,
            close = close,
        )
    }
}

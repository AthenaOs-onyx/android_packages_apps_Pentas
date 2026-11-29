/*
 * SPDX-FileCopyrightText: The Yasvara Project
 * SPDX-License-Identifier: Apache-2.0
 */
package org.yasvara.pentas.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.Typography
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import org.yasvara.pentas.data.AppSettings
import org.yasvara.pentas.ui.kit.Kit
import org.yasvara.pentas.ui.kit.LocalPentasHaptics
import org.yasvara.pentas.ui.kit.rememberPentasHaptics

/** Every Pentas screen: reactive Material You / custom seed / surface mode + M3 Expressive motion. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
fun PentasTheme(
    settings: AppSettings? = null,
    content: @Composable () -> Unit,
) {
    val ctx = LocalContext.current
    val resolvedSettings = settings ?: remember(ctx) { AppSettings(ctx.applicationContext) }
    val haptics = rememberPentasHaptics()
    val dark = isSystemInDarkTheme()
    val scheme = PentasColorResolver.resolveFromSettings(
        context = ctx,
        settings = resolvedSettings,
        darkTheme = dark,
        forOverlay = false,
    )
    CompositionLocalProvider(
        LocalPentasHaptics provides haptics,
        LocalHapticFeedback provides haptics,
    ) {
        MaterialExpressiveTheme(
            colorScheme = scheme,
            motionScheme = MotionScheme.expressive(),
            typography = sansTypography(),
            content = content,
        )
    }
}

private fun TextStyle.sans() = copy(fontFamily = Kit.Sans)

fun sansTypography(): Typography = Typography().run {
    Typography(
        displayLarge.sans(), displayMedium.sans(), displaySmall.sans(),
        headlineLarge.sans(), headlineMedium.sans(), headlineSmall.sans(),
        titleLarge.sans(), titleMedium.sans(), titleSmall.sans(),
        bodyLarge.sans(), bodyMedium.sans(), bodySmall.sans(),
        labelLarge.sans(), labelMedium.sans(), labelSmall.sans(),
    )
}

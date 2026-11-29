/*
 * SPDX-FileCopyrightText: The Yasvara Project
 * SPDX-License-Identifier: Apache-2.0
 */
package org.yasvara.pentas.ui.tuning


import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import org.yasvara.pentas.ui.kit.SwitchRow
import androidx.compose.ui.unit.dp
import org.yasvara.pentas.framefx.FramefxBroker
import org.yasvara.pentas.texture.TextureSettings
import org.yasvara.pentas.ui.kit.Block
import org.yasvara.pentas.ui.kit.Segmented
import org.yasvara.pentas.ui.kit.SettingRow

/** Anisotropic filtering and texture detail, from the game's next start. */
@Composable
fun TextureEditor(pkg: String) {
    var settings by remember(pkg) {
        mutableStateOf(TextureSettings.decode(FramefxBroker.getSection(pkg, TextureSettings.SECTION_ID)))
    }
    fun set(next: TextureSettings) {
        if (FramefxBroker.setSection(pkg, TextureSettings.SECTION_ID, next.encode())) settings = next
    }
    val (anisoActive, onAnisoHelp) = rememberPreviewHelp(TunerPreviewSpec.Aniso(settings.anisotropy))
    val (lodActive, onLodHelp) = rememberPreviewHelp(TunerPreviewSpec.Lod(settings.lodBiasEighths))
    Block(padding = 10.dp) {
        SettingRow("Anisotropic filtering", tag = { RestartTag() }, helpActive = anisoActive, onHelp = onAnisoHelp)
        Segmented(
            TextureSettings.ANISOTROPY.map { (if (it == 0) "Game" else "${it}×") to it },
            selected = settings.anisotropy,
            onSelect = { set(settings.copy(anisotropy = it)) },
        )
        SettingRow("Texture detail", tag = { RestartTag() }, helpActive = lodActive, onHelp = onLodHelp)
        Segmented(
            listOf("Game" to 0, "Sharper" to -4, "Sharpest" to -8),
            selected = settings.lodBiasEighths,
            onSelect = { set(settings.copy(lodBiasEighths = it)) },
        )
    }
}

/**
 * Variable rate shading of the game's 3D work: the HUD, text and post-processing keep full rate.
 * Turning it on needs a restart; the rate then follows live.
 */
@Composable
fun ShadingEditor(pkg: String) {
    var settings by remember(pkg) {
        mutableStateOf(TextureSettings.decode(FramefxBroker.getSection(pkg, TextureSettings.SECTION_ID)))
    }
    fun set(next: TextureSettings) {
        if (FramefxBroker.setSection(pkg, TextureSettings.SECTION_ID, next.encode())) settings = next
    }
    val (vrsActive, onVrsHelp) = rememberPreviewHelp(
        TunerPreviewSpec.Vrs(settings.shadingRate, settings.shadingAdaptive),
    )
    Block(padding = 10.dp) {
        SettingRow(
            "Shading rate",
            tag = { if (settings.shadingRate == 0) RestartTag() else LiveTag() },
            helpActive = vrsActive,
            onHelp = onVrsHelp,
        )
        Segmented(
            listOf("Full" to 0, "2×1" to 1, "2×2" to 2, "4×4" to 3),
            selected = settings.shadingRate,
            onSelect = { set(settings.copy(shadingRate = it, shadingAdaptive = it != 0 && settings.shadingAdaptive)) },
        )
        if (settings.shadingRate != 0) {
            SwitchRow(
                "Only when the game falls behind",
                settings.shadingAdaptive,
                { set(settings.copy(shadingAdaptive = it)) },
            )
        }
    }
}

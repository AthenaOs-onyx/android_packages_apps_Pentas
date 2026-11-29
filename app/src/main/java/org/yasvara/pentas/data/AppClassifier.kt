/*
 * SPDX-FileCopyrightText: The Yasvara Project
 * SPDX-License-Identifier: Apache-2.0
 */
package org.yasvara.pentas.data

import android.content.pm.ApplicationInfo
import java.util.Locale

/** Automatic app kind detection, matching system_server's PentasService.classify. */
object AppClassifier {

    @Suppress("DEPRECATION")
    fun isGame(info: ApplicationInfo): Boolean =
        info.category == ApplicationInfo.CATEGORY_GAME ||
            (info.flags and ApplicationInfo.FLAG_IS_GAME) != 0

    fun isVideo(info: ApplicationInfo): Boolean {
        if (info.category == ApplicationInfo.CATEGORY_VIDEO ||
            info.category == ApplicationInfo.CATEGORY_AUDIO
        ) return true
        val pkg = info.packageName.lowercase(Locale.ROOT)
        return VIDEO_PKG_HINTS.any { it in pkg }
    }

    /** PentasService.VIDEO_HINTS. */
    private val VIDEO_PKG_HINTS = listOf(
        "youtube", "netflix", "vlc", "mxplayer", "primevideo", "disney", "bilibili", "tiktok",
        "twitch", "iqiyi", "videoplayer", "hotstar", "hulu", "hbomax", "instagram", "twitter",
        "musically", "ugc.trill",
    )
}

/*
 * SPDX-FileCopyrightText: The Yasvara Project
 * SPDX-License-Identifier: Apache-2.0
 */
package org.yasvara.pentas.data

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.os.UserHandle
import android.provider.Settings
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/** The lists for the current user. system_server's PentasService observes the same keys. */
@Singleton
class AppLists @Inject constructor(@ApplicationContext private val context: Context) {
    private val resolver = context.contentResolver
    private val pm = context.packageManager

    /** A launchable app as the list screen shows it. */
    data class Row(val app: AppTraits, val label: String, val kind: AppKind)

    fun state() = AppListState(
        games = AppListCodec.parse(get(KEY_GAME_LIST)),
        videos = AppListCodec.parse(get(KEY_VIDEO_LIST)),
        autoGames = autoGames,
    )

    var autoGames: Boolean
        get() = Settings.System.getIntForUser(resolver, KEY_AUTO_DETECT, 1, UserHandle.USER_CURRENT) != 0
        set(on) {
            Settings.System.putIntForUser(resolver, KEY_AUTO_DETECT, if (on) 1 else 0, UserHandle.USER_CURRENT)
        }

    fun kindOf(pkg: String): AppKind = info(pkg)?.let { state().kindOf(it.traits()) } ?: AppKind.NONE

    fun setKind(pkg: String, kind: AppKind) {
        val app = info(pkg)?.traits() ?: return
        val before = state()
        val after = before.with(app, kind)
        if (after.games != before.games) put(KEY_GAME_LIST, AppListCodec.format(after.games))
        if (after.videos != before.videos) put(KEY_VIDEO_LIST, AppListCodec.format(after.videos))
    }

    /** Every app with a launcher entry except Pentas, sorted by label. Blocking: call off main. */
    fun rows(): List<Row> {
        val state = state()
        val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        return pm.queryIntentActivities(launcher, 0)
            .mapNotNull { it.activityInfo?.applicationInfo }
            .distinctBy { it.packageName }
            .filter { it.packageName != context.packageName }
            .map { val app = it.traits(); Row(app, it.loadLabel(pm).toString(), state.kindOf(app)) }
            .sortedBy { it.label.lowercase() }
    }

    /** Installed games with a launcher entry. Blocking: call off main. */
    fun games(): List<String> {
        val state = state()
        val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        return pm.queryIntentActivities(launcher, 0)
            .mapNotNull { it.activityInfo?.applicationInfo }
            .distinctBy { it.packageName }
            .filter { it.packageName != context.packageName && state.kindOf(it.traits()) == AppKind.GAME }
            .map { it.packageName }
    }

    private fun info(pkg: String) = runCatching { pm.getApplicationInfo(pkg, 0) }.getOrNull()

    private fun ApplicationInfo.traits() =
        AppTraits(packageName, AppClassifier.isGame(this), AppClassifier.isVideo(this))

    private fun get(key: String) = Settings.System.getStringForUser(resolver, key, UserHandle.USER_CURRENT)

    private fun put(key: String, value: String) {
        Settings.System.putStringForUser(resolver, key, value, UserHandle.USER_CURRENT)
    }

    companion object {
        const val KEY_GAME_LIST = "pentas_game_list"
        const val KEY_AUTO_DETECT = "pentas_auto_game_detect"
        const val KEY_VIDEO_LIST = "sidebar_video_list"
    }
}

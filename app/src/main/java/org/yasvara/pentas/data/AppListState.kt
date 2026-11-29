/*
 * SPDX-FileCopyrightText: The Yasvara Project
 * SPDX-License-Identifier: Apache-2.0
 */
package org.yasvara.pentas.data

/** What Pentas treats an app as. The sidebar session and bypass charging both follow it. */
enum class AppKind { NONE, GAME, VIDEO }

/** What the automatic detection sees in an app ([AppClassifier]). */
data class AppTraits(val pkg: String, val game: Boolean, val video: Boolean)

/**
 * Wire form of a list, `pkg=1;pkg=0`: `=1` (or a bare package) adds the app, `=0` takes out an
 * app the automatic detection picked.
 */
object AppListCodec {
    fun parse(raw: String?): Map<String, Boolean> {
        if (raw.isNullOrEmpty()) return emptyMap()
        val out = LinkedHashMap<String, Boolean>()
        for (entry in raw.split(';')) {
            val eq = entry.indexOf('=')
            val pkg = (if (eq >= 0) entry.substring(0, eq) else entry).trim()
            if (pkg.isNotEmpty()) out[pkg] = eq < 0 || entry.substring(eq + 1).trim() != "0"
        }
        return out
    }

    fun format(entries: Map<String, Boolean>): String =
        entries.entries.joinToString(";") { (pkg, on) -> "$pkg=${if (on) 1 else 0}" }
}

/** Both lists and the auto-detect switch, classified exactly as PentasService.classify does. */
data class AppListState(
    val games: Map<String, Boolean> = emptyMap(),
    val videos: Map<String, Boolean> = emptyMap(),
    val autoGames: Boolean = true,
) {
    fun kindOf(app: AppTraits): AppKind {
        when (games[app.pkg]) {
            true -> return AppKind.GAME
            false -> Unit
            null -> if (detects(app, AppKind.GAME)) return AppKind.GAME
        }
        return when (videos[app.pkg]) {
            true -> AppKind.VIDEO
            false -> AppKind.NONE
            null -> if (detects(app, AppKind.VIDEO)) AppKind.VIDEO else AppKind.NONE
        }
    }

    /** True when the automatic detection alone puts [app] in [kind]'s list. */
    fun detects(app: AppTraits, kind: AppKind): Boolean = when (kind) {
        AppKind.GAME -> autoGames && app.game
        AppKind.VIDEO -> app.video
        AppKind.NONE -> false
    }

    /** True when the user took [app] out of [kind]'s automatic picks. */
    fun removed(app: AppTraits, kind: AppKind): Boolean {
        val list = if (kind == AppKind.GAME) games else videos
        return list[app.pkg] == false && detects(app, kind)
    }

    /** The fewest entries that make [app] classify as [kind]. */
    fun with(app: AppTraits, kind: AppKind): AppListState {
        fun Map<String, Boolean>.want(on: Boolean, auto: Boolean) =
            toMutableMap().apply { if (on == auto) remove(app.pkg) else put(app.pkg, on) }
        val g = games.want(kind == AppKind.GAME, detects(app, AppKind.GAME))
        // A game classifies before the video list is read, so a game keeps its video entry.
        val v = if (kind == AppKind.GAME) videos
            else videos.want(kind == AppKind.VIDEO, detects(app, AppKind.VIDEO))
        return copy(games = g, videos = v)
    }
}

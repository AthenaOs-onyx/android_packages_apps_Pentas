/*
 * SPDX-FileCopyrightText: The Yasvara Project
 * SPDX-License-Identifier: Apache-2.0
 */
package org.yasvara.pentas.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppListStateTest {

    private val game = AppTraits("com.game", game = true, video = false)
    private val player = AppTraits("com.player", game = false, video = true)
    private val chat = AppTraits("com.chat", game = false, video = false)
    private val apps = listOf(game, player, chat)

    @Test
    fun codecReadsBareAndFlaggedEntries() {
        val parsed = AppListCodec.parse("a;b=1;c=0;=1;;d=2")
        assertEquals(mapOf("a" to true, "b" to true, "c" to false, "d" to true), parsed)
        assertEquals("a=1;c=0", AppListCodec.format(mapOf("a" to true, "c" to false)))
        assertEquals(emptyMap<String, Boolean>(), AppListCodec.parse(null))
    }

    @Test
    fun detectionWithoutEntries() {
        val s = AppListState()
        assertEquals(AppKind.GAME, s.kindOf(game))
        assertEquals(AppKind.VIDEO, s.kindOf(player))
        assertEquals(AppKind.NONE, s.kindOf(chat))
        assertEquals(AppKind.NONE, s.copy(autoGames = false).kindOf(game))
    }

    @Test
    fun everyMoveLandsOnTheAskedKind() {
        val starts = listOf(
            AppListState(),
            AppListState(autoGames = false),
            AppListState(games = mapOf("com.game" to false, "com.chat" to true), videos = mapOf("com.player" to false)),
            AppListState(games = mapOf("com.player" to true), videos = mapOf("com.chat" to true, "com.game" to true)),
        )
        for (start in starts) for (app in apps) for (kind in AppKind.entries) {
            val moved = start.with(app, kind)
            assertEquals("$app -> $kind from $start", kind, moved.kindOf(app))
            // Other apps keep their kind.
            for (other in apps - app) assertEquals(start.kindOf(other), moved.kindOf(other))
        }
    }

    @Test
    fun movesKeepTheListsMinimal() {
        val s = AppListState()
        assertTrue(s.with(game, AppKind.GAME).games.isEmpty())
        assertEquals(mapOf("com.game" to false), s.with(game, AppKind.NONE).games)
        assertEquals(mapOf("com.chat" to true), s.with(chat, AppKind.GAME).games)
        // Putting a removed app back drops the entry instead of adding a second one.
        val removed = s.with(player, AppKind.NONE)
        assertEquals(mapOf("com.player" to false), removed.videos)
        assertTrue(removed.with(player, AppKind.VIDEO).videos.isEmpty())
    }

    @Test
    fun removedOnlyCountsWhenDetectionWouldPickIt() {
        val s = AppListState(games = mapOf("com.game" to false, "com.chat" to false))
        assertTrue(s.removed(game, AppKind.GAME))
        assertFalse(s.removed(chat, AppKind.GAME))
        assertFalse(s.copy(autoGames = false).removed(game, AppKind.GAME))
    }

    @Test
    fun gameWinsOverTheVideoList() {
        val s = AppListState(games = mapOf("com.player" to true), videos = mapOf("com.player" to true))
        assertEquals(AppKind.GAME, s.kindOf(player))
        // Moving it to video takes it out of the games list.
        val v = s.with(player, AppKind.VIDEO)
        assertEquals(AppKind.VIDEO, v.kindOf(player))
        assertFalse("com.player" in v.games)
    }
}

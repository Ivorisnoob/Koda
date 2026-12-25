package com.ivor.ivormusic.data

import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** Playlists and settings kept per profile: nothing lost, nothing filed under another profile. */
class ProfilesApartTest {

    @get:Rule
    val temp = TemporaryFolder()

    /** What a settings file holds after [ProfileSettings.change] is applied to it. */
    private fun applied(live: Map<String, Any?>, stored: Map<String, Any?>, settings: Boolean): Map<String, Any?> {
        val change = ProfileSettings.change(live, stored, settings)
        return live - change.remove + change.put
    }

    @Test
    fun `a profile never used since the split carries on with what is there`() {
        val live = mapOf("player_style" to "HERO", "favorite_playlists" to "[1]")
        assertEquals(live, applied(live, emptyMap(), settings = true))
    }

    @Test
    fun `an arriving profile gets its settings back, defaults included`() {
        val live = mapOf("player_style" to "HERO", "crossfade_enabled" to true, "video_mode" to true)
        // It never touched crossfade, so the other profile's must not stay on.
        val stored = mapOf("player_style" to "POSTER", "settings_complete" to true)
        assertEquals(mapOf("player_style" to "POSTER", "video_mode" to true), applied(live, stored, settings = true))
    }

    @Test
    fun `with shared settings only the playlist keys move`() {
        val live = mapOf("player_style" to "HERO", "favorite_playlists" to "[1]", "playlist_track_sort_a" to "NAME")
        val stored = mapOf("player_style" to "POSTER", "favorite_playlists" to "[2]", "settings_complete" to false)
        assertEquals(mapOf("player_style" to "HERO", "favorite_playlists" to "[2]"), applied(live, stored, settings = false))
    }

    @Test
    fun `what belongs to the device never moves`() {
        for (key in listOf(
            "video_mode", "onboarding_completed", "local_only_mode", "time_limit_budgets", "last_song_id",
            "cache_enabled", "private_downloads", "sleep_timer_ends_at", ProfileSettings.LIVE,
        )) {
            assertFalse(key, ProfileSettings.isPersonal(key))
            val live = mapOf(key to "here")
            assertEquals(live, applied(live, mapOf(key to "there", "settings_complete" to true), settings = true))
        }
        for (key in listOf("theme_mode_enum", "equalizer", "player_style", "lyrics_look_font")) {
            assertTrue(key, ProfileSettings.isPersonal(key))
        }
    }

    @Test
    fun `the first owner keeps the old folder and others get their own`() {
        val files = File("/data")
        assertEquals(File(files, "playlists"), ProfilePlaylists.dirFor(files, "playlists", "a", "a"))
        assertEquals(File(files, "profiles/b/playlists"), ProfilePlaylists.dirFor(files, "playlists", "b", "a"))
        // An id out of a backup file can't climb out of the folder.
        assertEquals(File(files, "profiles/___x/playlists"), ProfilePlaylists.dirFor(files, "playlists", "../x", "a"))
    }

    @Test
    fun `a split copies every playlist and never over what is there`() {
        val from = temp.newFolder("playlists").apply {
            resolve("one.json").writeText("1")
            resolve("two.json").writeText("2")
        }
        val to = temp.root.resolve("profiles/b/playlists")
        ProfilePlaylists.copyFolder(from, to)
        assertEquals(setOf("one.json", "two.json"), to.list()!!.toSet())
        assertEquals(2, from.list()!!.size)

        to.resolve("one.json").writeText("changed")
        to.resolve("two.json").delete()
        ProfilePlaylists.copyFolder(from, to)
        assertEquals("changed", to.resolve("one.json").readText())
        assertFalse(to.resolve("two.json").exists())
    }

    @Test
    fun `a write for one profile never shows in or changes another`() {
        val disk = mapOf("a" to listOf("a1"), "b" to listOf("b1"))
        val store = ProfileStore<List<String>>(emptyList())
        store.show("a") { disk.getValue("a") }
        store.show("b") { disk.getValue("b") }
        // Began under a, landed after the switch to b.
        store.put("a", listOf("a1", "a2"))
        assertEquals(listOf("b1"), store.shown.value)
        assertEquals(listOf("a1", "a2"), store.of("a") { error("already held") })
        store.show("a") { error("already held") }
        assertEquals(listOf("a1", "a2"), store.shown.value)
    }

    @Test
    fun `a new profile's copy is read again, not remembered as empty`() {
        val store = ProfileStore<List<String>>(emptyList())
        store.of("new") { emptyList() }
        ProfileStore.forget("new")
        store.show("new") { listOf("copied") }
        assertEquals(listOf("copied"), store.shown.value)
    }
}

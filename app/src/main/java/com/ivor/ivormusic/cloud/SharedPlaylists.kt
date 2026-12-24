package com.ivor.ivormusic.cloud

import com.ivor.ivormusic.data.Song
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONArray

/**
 * Playlists shared with friends, as the screens change them. The client holds
 * them and finds out itself what an edit changed, so a change here is always
 * the whole list as it now is; what one member adds and another moves at the
 * same moment both stay.
 */
object SharedPlaylists {
    /** Two edits of one list read and write it one after the other, or the second would undo the first. */
    private val editing = Mutex()

    /** Its name, summary and songs, each with who added it. Throws when it is gone. */
    suspend fun read(playlist: String): SharedPlaylistPage {
        val o = CloudFriends.ask("playlist_get", "playlist" to playlist)
        val songs = o.optJSONArray("songs") ?: JSONArray()
        return SharedPlaylistPage(
            name = o.optString("name"),
            summary = if (o.isNull("summary")) "" else o.optString("summary"),
            songs = (0 until songs.length()).mapNotNull { i ->
                val json = songs.optJSONObject(i) ?: return@mapNotNull null
                val addedBy = if (json.isNull("added_by")) null else json.optString("added_by").takeIf { it.isNotEmpty() }
                SharedSong(CloudLibrary.songFrom(json) ?: return@mapNotNull null, addedBy, json)
            },
        )
    }

    /** Makes it with [songs] and asks [invite] to join; answers its id. Files of this device can't go along. */
    suspend fun create(name: String, summary: String, songs: List<Song>, invite: List<String>): String? =
        CloudFriends.act(
            "playlist_create", "name" to name.trim(), "summary" to summary.trim(),
            "songs" to JSONArray().apply { for (song in songs.filter(CloudLibrary::travels).distinctBy { it.id }) put(CloudLibrary.songJson(song)) },
            "invite" to JSONArray(invite),
        ).optString("playlist").takeIf { it.isNotEmpty() }

    /** Changes it: [change] gets it as it is and answers how it should be, or null to leave it. */
    suspend fun edit(playlist: String, change: (SharedPlaylistPage) -> SharedPlaylistPage?): CloudFriends.Outcome = editing.withLock {
        // The whole list goes back, so a friend's song arriving after the read would count as taken out here.
        CloudFriends.inOneTurn {
            val was = read(playlist)
            val now = change(was) ?: return@inOneTurn CloudFriends.Outcome.Done
            CloudFriends.finish(
                "playlist_edit", "playlist" to playlist, "name" to now.name, "summary" to now.summary,
                "songs" to JSONArray().apply { now.songs.forEach { put(it.json) } },
                // It shows here at once; the server hearing of it is not waited for long.
                timeoutMs = 4_000,
            )
        }
    }

    /** Puts [songs] at its end, those not in it yet; answers how many that were. */
    suspend fun add(playlist: String, songs: List<Song>): Int {
        var added = 0
        edit(playlist) { page ->
            val have = page.songs.mapTo(HashSet()) { it.song.id }
            val new = songs.filter { CloudLibrary.travels(it) && have.add(it.id) }
            added = new.size
            if (new.isEmpty()) null else page.copy(songs = page.songs + new.map { SharedSong(it, null, CloudLibrary.songJson(it)) })
        }
        return added
    }
}

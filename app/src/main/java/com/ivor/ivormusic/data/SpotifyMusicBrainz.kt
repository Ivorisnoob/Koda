package com.ivor.ivormusic.data

import com.ivor.ivormusic.data.songlink.MusicBrainzGate
import org.json.JSONObject
import java.net.URLEncoder

/**
 * A Spotify link read by its own address rather than by its song's name:
 * MusicBrainz files many Spotify links under the recording or release they
 * are, and those often carry the YouTube Music link for the same thing. A link
 * found this way is the very recording, which no name search can promise, so
 * it is asked first; MusicBrainz knows only some songs, so a name search
 * still follows when it has nothing.
 */
internal object SpotifyMusicBrainz {
    private val uuid = Regex("""[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}""")
    private val watch = Regex("""^https?://(music\.|www\.|m\.)?youtube\.com/watch\?(?:.*&)?v=([A-Za-z0-9_-]{11})""")
    private val short = Regex("""^https?://youtu\.be/([A-Za-z0-9_-]{11})""")
    private val audioPlaylist = Regex("""^https?://music\.youtube\.com/playlist\?(?:.*&)?list=(OLAK5uy_[A-Za-z0-9_-]+)""")

    /** MusicBrainz's entry for a Spotify link, with the recordings (or releases) it is on. */
    fun lookupUrl(ref: SpotifyRef): String {
        val rels = if (ref.kind == "track") "recording-rels" else "release-rels"
        return "https://musicbrainz.org/ws/2/url?resource=" +
            URLEncoder.encode(ref.url, "UTF-8") + "&inc=$rels&fmt=json"
    }

    private fun targets(json: JSONObject, type: String): List<String> {
        val relations = json.optJSONArray("relations") ?: return emptyList()
        return buildList {
            for (i in 0 until relations.length()) {
                val relation = relations.optJSONObject(i) ?: continue
                if (relation.optString("target-type") != type) continue
                val id = relation.optJSONObject(type)?.optString("id").orEmpty()
                if (uuid.matches(id)) add(id.lowercase())
            }
        }
    }

    fun recordings(json: JSONObject): List<String> = targets(json, "recording")
    fun releases(json: JSONObject): List<String> = targets(json, "release")

    fun recordingUrl(id: String) = "https://musicbrainz.org/ws/2/recording/$id?inc=url-rels&fmt=json"
    fun releaseUrl(id: String) = "https://musicbrainz.org/ws/2/release/$id?inc=url-rels&fmt=json"

    private fun resources(json: JSONObject): List<String> {
        val relations = json.optJSONArray("relations") ?: return emptyList()
        return buildList {
            for (i in 0 until relations.length()) {
                relations.optJSONObject(i)?.optJSONObject("url")?.optString("resource")
                    ?.takeIf { it.isNotEmpty() }?.let(::add)
            }
        }
    }

    /**
     * The YouTube links on one recording: YouTube Music's own (the audio
     * track) apart from youtube.com's (usually its music video).
     */
    fun youTube(onRecording: JSONObject): Pair<List<String>, List<String>> {
        val music = LinkedHashSet<String>()
        val video = LinkedHashSet<String>()
        for (resource in resources(onRecording)) {
            val id = watch.find(resource)?.groupValues?.get(2)
                ?: short.find(resource)?.groupValues?.get(1)
                ?: continue
            if (resource.contains("://music.youtube.com/")) music.add(id) else video.add(id)
        }
        return music.toList() to (video - music).toList()
    }

    /** The album's audio playlist (`OLAK5uy_…`) on YouTube Music, when MusicBrainz has it. */
    fun audioPlaylist(onRelease: JSONObject): String? =
        resources(onRelease).firstNotNullOfOrNull { audioPlaylist.find(it)?.groupValues?.get(1) }

    private suspend fun fetch(url: String): JSONObject? =
        MusicBrainzGate.get(url)?.let { runCatching { JSONObject(it) }.getOrNull() }

    /**
     * The YouTube songs MusicBrainz lists for a Spotify song link, through
     * its recordings: YouTube Music's first, then youtube.com's.
     */
    suspend fun songs(track: SpotifyRef): Pair<List<String>, List<String>> {
        val entry = fetch(lookupUrl(track)) ?: return emptyList<String>() to emptyList()
        val music = LinkedHashSet<String>()
        val video = LinkedHashSet<String>()
        // A link is rarely on more than one recording; two at most are read.
        for (id in recordings(entry).take(2)) {
            val (found, videos) = fetch(recordingUrl(id))?.let(::youTube) ?: continue
            music += found
            video += videos
            if (music.isNotEmpty()) break
        }
        return music.toList() to (video - music).toList()
    }

    /** The audio playlist of the release a Spotify album link is, on YouTube Music. */
    suspend fun albumPlaylist(album: SpotifyRef): String? {
        val entry = fetch(lookupUrl(album)) ?: return null
        for (id in releases(entry).take(2)) {
            fetch(releaseUrl(id))?.let(::audioPlaylist)?.let { return it }
        }
        return null
    }
}

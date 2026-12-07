package com.ivor.ivormusic.data.youtube

import com.ivor.ivormusic.data.MusicMetadata
import com.ivor.ivormusic.data.SearchSuggestions
import com.ivor.ivormusic.data.SuggestedResult
import org.json.JSONObject

/**
 * `music/get_search_suggestions` (WEB_REMIX), read into [SearchSuggestions].
 *
 * [verified December 2026, signed in and signed out, "radioh" and
 * "welcome to the bl"]: `contents` holds up to two
 * `searchSuggestionsSectionRenderer`s. The first is up to six
 * `searchSuggestionRenderer`s, the query on
 * `navigationEndpoint.searchEndpoint.query` (the `suggestion` runs mark what
 * was typed as bold, which is presentation and is not read). The second is up
 * to five `musicResponsiveListItemRenderer` rows of the same shape as a search
 * result: an artist by its browse endpoint, a song by its `watchEndpoint`,
 * whose `musicVideoType` tells the song (`MUSIC_VIDEO_TYPE_ATV`) from a music
 * video. A query that matches nothing answers with no `contents` at all.
 *
 * A signed-in account may also send `historySuggestionRenderer` rows, its own
 * past searches on YouTube Music, in the same shape; they are read as queries.
 * Rows of kinds Koda cannot open (podcast episodes, shows) are left out.
 */
internal fun parseMusicSearchSuggestions(root: JSONObject): SearchSuggestions {
    val sections = root.optJSONArray("contents") ?: return SearchSuggestions()
    val queries = mutableListOf<String>()
    val results = mutableListOf<SuggestedResult>()
    for (i in 0 until sections.length()) {
        val items = sections.optJSONObject(i)
            ?.optJSONObject("searchSuggestionsSectionRenderer")
            ?.optJSONArray("contents") ?: continue
        for (j in 0 until items.length()) {
            val item = items.optJSONObject(j) ?: continue
            val suggestion = item.optJSONObject("searchSuggestionRenderer")
                ?: item.optJSONObject("historySuggestionRenderer")
            if (suggestion != null) {
                val query = suggestion.optJSONObject("navigationEndpoint")
                    ?.optJSONObject("searchEndpoint")?.optString("query")?.trim()
                    ?.takeIf(String::isNotBlank)
                    ?: MusicMetadata.text(suggestion.optJSONObject("suggestion")).trim()
                if (query.isNotBlank()) queries += query
                continue
            }
            item.optJSONObject("musicResponsiveListItemRenderer")
                ?.let(::suggestedResult)
                ?.let(results::add)
        }
    }
    return SearchSuggestions(
        queries = queries.distinctBy { it.lowercase() },
        results = results,
    )
}

private fun suggestedResult(row: JSONObject): SuggestedResult? {
    MusicMetadata.artistRow(row)?.let { return SuggestedResult.ArtistResult(it) }
    MusicMetadata.release(row)?.let { return SuggestedResult.AlbumResult(it) }
    MusicMetadata.playlistRow(row)?.let { return SuggestedResult.PlaylistResult(it) }
    val song = MusicMetadata.song(row) ?: return null
    val videoType = MusicMetadata.objects(row, "watchEndpointMusicConfig")
        .firstNotNullOfOrNull { it.optString("musicVideoType").takeIf(String::isNotBlank) }
    return SuggestedResult.SongResult(
        song = song,
        isVideo = videoType != null && videoType != "MUSIC_VIDEO_TYPE_ATV",
    )
}

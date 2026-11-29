package com.ivor.ivormusic.data

import org.json.JSONArray
import org.json.JSONObject

/**
 * The ListenBrainz wire format, kept free of Android so it runs as a JVM test.
 *
 * Shapes are from ListenBrainz's own documentation (core API, JSON format and
 * rate-limiting pages on listenbrainz.readthedocs.io, read November 2026). The
 * server could not be probed while this was written, so the response parsers
 * are deliberately lenient: a field that is missing reads as absent rather than
 * failing the whole response.
 */
internal object ListenBrainzProtocol {
    const val API_ROOT = "https://api.listenbrainz.org"
    const val SITE_ROOT = "https://listenbrainz.org"

    /** `MAX_LISTENS_PER_REQUEST` is 1000; a smaller batch keeps one failure cheap. */
    const val BATCH_SIZE = 100

    /** `LISTEN_MINIMUM_TS`: the server refuses anything listened to before this. */
    const val LISTEN_MINIMUM_TS = 1_033_430_400L

    /** `MAX_DURATION_MS_LIMIT`, 24 days. */
    private const val MAX_DURATION_MS = 2_073_600_000L

    const val TYPE_SINGLE = "single"
    const val TYPE_IMPORT = "import"
    const val TYPE_PLAYING_NOW = "playing_now"

    private const val PLAYER = "Koda"

    /** A YouTube video id, which is what a streamed song's media id is. */
    private val videoId = Regex("[A-Za-z0-9_-]{11}")

    /** Tokens are UUIDs today; accept anything token-shaped so a format change does not lock users out. */
    private val tokenShape = Regex("[A-Za-z0-9-]{8,128}")

    fun isTokenShaped(token: String) = tokenShape.matches(token)

    /**
     * One listen in the submission format. [listenedAt] is the playback start
     * in Unix seconds, and is left out for a playing-now notice, which the
     * documentation says must carry no timestamp.
     */
    fun listen(
        artist: String,
        track: String,
        release: String,
        durationMs: Long,
        mediaId: String?,
        streamed: Boolean,
        clientVersion: String,
        listenedAt: Long? = null,
    ): JSONObject {
        val info = JSONObject()
            .put("media_player", PLAYER)
            .put("submission_client", PLAYER)
        if (clientVersion.isNotBlank()) {
            info.put("media_player_version", clientVersion)
            info.put("submission_client_version", clientVersion)
        }
        if (durationMs in 1..MAX_DURATION_MS) info.put("duration_ms", durationMs)
        // Only songs streamed from YouTube Music name the service and a link;
        // a file on the device has no online home, and the documentation says
        // to leave both out for a private collection.
        if (streamed && mediaId != null && videoId.matches(mediaId)) {
            info.put("music_service", "music.youtube.com")
            info.put("origin_url", "https://music.youtube.com/watch?v=$mediaId")
        }
        val metadata = JSONObject()
            .put("artist_name", artist)
            .put("track_name", track)
        if (release.isNotBlank()) metadata.put("release_name", release)
        metadata.put("additional_info", info)
        return JSONObject().apply {
            if (listenedAt != null) put("listened_at", listenedAt)
            put("track_metadata", metadata)
        }
    }

    /**
     * The body for `POST /1/submit-listens`. One listen goes as `single`, more
     * as `import`, which is the type the documentation gives for listens saved
     * up and sent later; `playing_now` always carries exactly one.
     */
    fun submission(listenType: String, listens: List<JSONObject>): String {
        require(listens.isNotEmpty()) { "A submission needs at least one listen" }
        require((listenType != TYPE_PLAYING_NOW && listenType != TYPE_SINGLE) || listens.size == 1) {
            "$listenType carries exactly one listen"
        }
        return JSONObject()
            .put("listen_type", listenType)
            .put("payload", JSONArray(listens))
            .toString()
    }

    fun queuedType(count: Int) = if (count == 1) TYPE_SINGLE else TYPE_IMPORT

    /** `GET /1/validate-token`: the account name when the token is valid, null when it is not. */
    fun validatedUser(root: JSONObject): String? =
        if (root.optBoolean("valid", false)) root.optString("user_name").trim().takeIf { it.isNotEmpty() } else null

    /** `GET /1/user/{user}/listen-count`: `payload.count`. */
    fun listenCount(root: JSONObject): Long? =
        root.optJSONObject("payload")?.takeIf { it.has("count") }?.optLong("count", -1)?.takeIf { it >= 0 }

    /** `GET /1/user/{user}/listens` and `/playing-now`: `payload.listens`. */
    fun listens(root: JSONObject): List<ListenBrainzTrack> {
        val listens = root.optJSONObject("payload")?.optJSONArray("listens") ?: return emptyList()
        return (0 until listens.length()).mapNotNull { index -> track(listens.optJSONObject(index)) }
    }

    private fun track(listen: JSONObject?): ListenBrainzTrack? {
        val metadata = listen?.optJSONObject("track_metadata") ?: return null
        val title = metadata.optString("track_name").trim()
        val artist = metadata.optString("artist_name").trim()
        if (title.isEmpty() && artist.isEmpty()) return null
        val mapping = metadata.optJSONObject("mbid_mapping")
        return ListenBrainzTrack(
            title = title,
            artist = artist,
            release = metadata.optString("release_name").trim(),
            artwork = coverArt(mapping),
            listenedAt = listen.optLong("listened_at", 0).takeIf { it > 0 },
            playingNow = listen.optBoolean("playing_now", false),
        )
    }

    /**
     * The Cover Art Archive thumbnail for a listen ListenBrainz matched to a
     * release: `mbid_mapping.caa_release_mbid` and `caa_id`, which its
     * documentation says can be used to build a cover art URL. The 250px size
     * is the archive's small thumbnail.
     */
    private fun coverArt(mapping: JSONObject?): String? {
        val release = mapping?.optString("caa_release_mbid")?.trim().orEmpty()
        val image = mapping?.optLong("caa_id", 0) ?: 0
        if (release.isEmpty() || image <= 0 || !Regex("[0-9a-fA-F-]{36}").matches(release)) return null
        return "https://coverartarchive.org/release/$release/$image-250.jpg"
    }

    /**
     * How long to wait before the next call, from the rate-limit headers.
     * The documentation recommends `X-RateLimit-Reset-In` (seconds) because it
     * survives a device clock that is wrong. Zero when calls may go on.
     */
    fun waitSeconds(status: Int, remaining: String?, resetIn: String?): Long {
        val reset = resetIn?.trim()?.toLongOrNull()?.coerceIn(0, 3_600)
        return when {
            status == 429 -> reset?.coerceAtLeast(1) ?: 10
            remaining?.trim()?.toLongOrNull() == 0L -> reset ?: 1
            else -> 0
        }
    }
}

data class ListenBrainzTrack(
    val title: String,
    val artist: String,
    val release: String = "",
    val artwork: String? = null,
    val listenedAt: Long? = null,
    val playingNow: Boolean = false,
)

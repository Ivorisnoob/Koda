package com.ivor.ivormusic.cloud

import com.ivor.ivormusic.data.ArtistCredit
import com.ivor.ivormusic.data.MusicReleaseType
import com.ivor.ivormusic.data.OfflineKeeper
import com.ivor.ivormusic.data.PlayHistoryEntry
import com.ivor.ivormusic.data.SavedPlaylist
import com.ivor.ivormusic.data.Song
import com.ivor.ivormusic.data.SongSource
import com.ivor.ivormusic.data.UserPlaylist
import org.json.JSONArray
import org.json.JSONObject

/**
 * The library as Koda Cloud syncs it (koda-cloud `spec/v1/collections.md`),
 * written exactly as Koda for iPhone and Mac writes it, so the two read each
 * other's changes:
 *
 * - `likes`: liked songs, keyed `song:<video id>`, and saved albums and YouTube
 *   playlists, keyed `album:<browse id>` and `playlist:<playlist id>`; a
 *   last-writer-wins register per key. Followed artists (`artist:`) are kept
 *   and passed on, never shown here.
 * - `keep_offline`: the saved albums and playlists kept offline everywhere.
 * - `playlists`: the listener's own playlists, keyed by their UUID in upper
 *   case; a whole-playlist register. Covers stay on each device.
 * - `history`: every play, keyed `play:<video id>:<start ms>`, and clears;
 *   see [CloudHistory].
 *
 * Only YouTube songs travel: a device file's id means nothing on another device.
 */
internal object CloudLibrary {
    val registers = listOf("likes", "playlists")

    /** The clock of one change, ordered by time, counter, then writer, as every device orders it. */
    data class Version(val ms: Long, val count: Long, val device: String) : Comparable<Version> {
        override fun compareTo(other: Version): Int =
            compareValuesBy(this, other, { it.ms }, { it.count }, { it.device })

        fun toJson(): JSONObject = JSONObject().put("ms", ms).put("count", count).put("device", device)

        companion object {
            fun from(json: JSONObject?): Version? = json?.let {
                Version(it.optLong("ms"), it.optLong("count"), it.optString("device"))
            }

            /** The clock `account.write` answered, or a pulled change carries. */
            fun ofOp(answer: JSONObject): Version =
                Version(answer.optLong("hlc_ms"), answer.optLong("hlc_count"), answer.optString("device_id"))
        }
    }

    /** One key's newest change: from an op, or one item of a snapshot. */
    data class Item(val key: String, val value: String?, val version: Version)

    // MARK: Songs as they travel

    /** A song in the shape every Koda app reads: collections.md, `likes`. */
    fun songJson(song: Song): JSONObject {
        val o = JSONObject()
        if (song.album.isNotBlank() || song.albumId != null) {
            val album = JSONObject()
            song.albumId?.let { album.put("id", it) }
            album.put("title", song.album)
            o.put("album", album)
        }
        o.put("artistLine", song.artist)
        o.put("artists", JSONArray().apply {
            for (credit in song.artistCredits) put(JSONObject().put("id", credit.id).put("name", credit.name))
        })
        song.thumbnailUrl?.takeIf { it.isNotBlank() }?.let {
            o.put("artwork", JSONObject().put("height", 0).put("url", it).put("width", 0))
        }
        if (song.duration > 0) o.put("duration", song.duration / 1000.0)
        o.put("id", song.id)
        o.put("isVideo", song.isUpload)
        o.put("title", song.title)
        song.releaseYear?.let { o.put("year", it) }
        return o
    }

    /** A song another device wrote; null when it isn't one. */
    fun songFrom(o: JSONObject?): Song? {
        if (o == null) return null
        val id = o.optString("id").takeIf { it.isNotBlank() } ?: return null
        val album = o.optJSONObject("album")
        val artists = o.optJSONArray("artists")
        val credits = buildList {
            if (artists != null) for (i in 0 until artists.length()) {
                val a = artists.optJSONObject(i) ?: continue
                val artistId = a.optString("id").takeIf { it.isNotBlank() && !a.isNull("id") } ?: continue
                add(ArtistCredit(name = a.optString("name"), id = artistId))
            }
        }
        val seconds = if (o.has("duration") && !o.isNull("duration")) o.optDouble("duration", 0.0) else 0.0
        return Song(
            id = id,
            title = o.optString("title"),
            artist = o.optString("artistLine"),
            album = album?.optString("title").orEmpty(),
            duration = (seconds * 1000).toLong(),
            thumbnailUrl = o.optJSONObject("artwork")?.optString("url")?.takeIf { it.isNotBlank() },
            source = SongSource.YOUTUBE,
            albumId = album?.takeIf { !it.isNull("id") }?.optString("id")?.takeIf { it.isNotBlank() },
            releaseYear = if (o.has("year") && !o.isNull("year")) o.optInt("year") else null,
            isUpload = o.optBoolean("isVideo", false),
            artistCredits = credits,
        )
    }

    fun travels(song: Song): Boolean = song.source == SongSource.YOUTUBE && song.id.isNotBlank()

    // MARK: Saved albums and playlists

    /** Whether [key] is a saved album's or YouTube playlist's in `likes`. */
    fun isSavedKey(key: String): Boolean = key.startsWith("album:") || key.startsWith("playlist:")

    /**
     * A saved album or YouTube playlist as Koda for iPhone and Mac writes it
     * (collections.md, `likes`), keys in order. What this device doesn't keep
     * (an album's artists, the artwork's size) is taken from [synced], the item
     * as last synced, so it isn't lost on the way through.
     */
    fun savedJson(p: SavedPlaylist, key: String, synced: String?): JSONObject {
        val was = synced?.let { runCatching { JSONObject(it) }.getOrNull() }
        val url = p.thumbnailUrl?.takeIf { it.isNotBlank() }
        val artwork = url?.let { u ->
            was?.optJSONObject("artwork")?.takeIf { it.optString("url") == u }
                ?: JSONObject().put("height", 0).put("url", u).put("width", 0)
        }
        val o = JSONObject()
        if (key.startsWith("album:")) {
            o.put("artistLine", p.uploaderName)
            o.put("artists", was?.optJSONArray("artists") ?: JSONArray())
            artwork?.let { o.put("artwork", it) }
            o.put("id", key.removePrefix("album:"))
            (p.releaseType?.wireLabel ?: was?.optString("kind")?.takeIf { k -> MusicReleaseType.entries.any { it.wireLabel == k } })
                ?.let { o.put("kind", it) }
            o.put("title", p.name)
            (p.releaseYear ?: was?.takeIf { it.has("year") && !it.isNull("year") }?.optInt("year"))?.let { o.put("year", it) }
        } else {
            artwork?.let { o.put("artwork", it) }
            o.put("id", key.removePrefix("playlist:"))
            p.uploaderName.takeIf { it.isNotBlank() }?.let { o.put("subtitle", it) }
            o.put("title", p.name)
        }
        return o
    }

    /** A saved album or playlist another device wrote under [key]; null when it isn't one. */
    fun savedFrom(key: String, value: String?): SavedPlaylist? {
        val o = value?.let { runCatching { JSONObject(it) }.getOrNull() } ?: return null
        val id = o.optString("id").takeIf { o.has("id") && !o.isNull("id") && it.isNotBlank() } ?: return null
        val title = o.optString("title").takeIf { o.has("title") && !o.isNull("title") } ?: return null
        val artwork = o.optJSONObject("artwork")?.optString("url")?.takeIf { it.isNotBlank() }
        return when (key) {
            "album:$id" -> {
                if (OfflineKeeper.keyFor(id, isAlbum = true) != key) return null
                SavedPlaylist(
                    id = id, url = "https://music.youtube.com/browse/$id", name = title,
                    uploaderName = o.optString("artistLine"), thumbnailUrl = artwork, isAlbum = true,
                    releaseType = MusicReleaseType.entries.firstOrNull { it.wireLabel == o.optString("kind") },
                    releaseYear = if (o.has("year") && !o.isNull("year")) o.optInt("year").takeIf { it in 1900..2099 } else null,
                )
            }
            "playlist:$id" -> {
                if (OfflineKeeper.keyFor(id, isAlbum = false) != key) return null
                SavedPlaylist(
                    id = id, url = "https://www.youtube.com/playlist?list=$id", name = title,
                    uploaderName = o.optString("subtitle").takeIf { o.has("subtitle") && !o.isNull("subtitle") }.orEmpty(),
                    thumbnailUrl = artwork,
                )
            }
            else -> null
        }
    }

    /** The one item `keep_offline` holds: kept offline everywhere. */
    const val KEEP_ITEM = "{\"offline\":true}"

    /** Whether [value] is a `keep_offline` item this version reads. */
    fun keepReadable(key: String, value: String?): Boolean {
        if (!isSavedKey(key)) return false
        val o = value?.let { runCatching { JSONObject(it) }.getOrNull() } ?: return false
        return o.opt("offline") == true
    }

    // MARK: Registers

    /**
     * Every item that syncs as a register, per collection, as key to its JSON.
     * [synced] is a key's item as last synced in `likes`, for what this device
     * doesn't keep of a saved album or playlist.
     */
    fun state(
        liked: List<Song>,
        playlists: List<UserPlaylist>,
        saved: List<SavedPlaylist>,
        kept: Set<String>,
        synced: (String) -> String?,
    ): Map<String, Map<String, String>> {
        val likes = LinkedHashMap<String, String>()
        val keep = LinkedHashMap<String, String>()
        for (song in liked) if (travels(song)) likes["song:${song.id}"] = songJson(song).toString()
        for (p in saved) {
            val key = OfflineKeeper.savedKey(p) ?: continue
            if (key in likes) continue
            likes[key] = savedJson(p, key, synced(key)).toString()
            if (key in kept) keep[key] = KEEP_ITEM
        }
        val own = LinkedHashMap<String, String>()
        for (p in playlists) {
            val uuid = canonicalUuid(p.id) ?: continue
            own[uuid] = playlistJson(p).toString()
        }
        return mapOf("likes" to likes, "playlists" to own, "keep_offline" to keep)
    }

    /** A playlist as it travels: name, summary, songs, created (seconds since 2001, as Foundation counts). */
    fun playlistJson(p: UserPlaylist): JSONObject = JSONObject()
        .put("created", (p.createdAt / 1000.0) - REFERENCE_DATE_SECONDS)
        .put("name", p.name)
        .put("songs", JSONArray().apply { for (s in p.songs) if (travels(s)) put(songJson(s)) })
        .apply { p.description?.takeIf { it.isNotBlank() }?.let { put("summary", it) } }

    /** The playlist's id in the form the key uses: a UUID in upper case, or null if it isn't one. */
    fun canonicalUuid(id: String): String? = try {
        java.util.UUID.fromString(id).toString().uppercase()
    } catch (e: IllegalArgumentException) {
        null
    }

    /** A change as it goes in an op: `{"k": key, "v": item or null}`. */
    fun change(key: String, value: String?): ByteArray =
        ("{\"k\":" + JSONObject.quote(key) + ",\"v\":" + (value ?: "null") + "}").toByteArray()

    /** A change read back; null if it isn't one. */
    fun read(change: ByteArray): Pair<String, String?>? = try {
        val o = JSONObject(String(change))
        val key = o.optString("k").takeIf { o.has("k") && !o.isNull("k") } ?: return null
        key to (if (o.isNull("v")) null else o.get("v").toString())
    } catch (e: Exception) {
        null
    }

    // MARK: Snapshots

    /** A snapshot's body (collections.md, "Snapshots"), in key order by UTF-8 bytes. */
    fun snapshot(items: List<Item>): ByteArray {
        val sorted = items.sortedWith { a, b -> compareBytes(a.key.toByteArray(), b.key.toByteArray()) }
        val out = StringBuilder("{\"items\":[")
        sorted.forEachIndexed { i, item ->
            if (i > 0) out.append(',')
            out.append("{\"c\":[").append(item.version.ms).append(',').append(item.version.count).append(',')
                .append(JSONObject.quote(item.version.device)).append("],\"k\":").append(JSONObject.quote(item.key))
                .append(",\"v\":").append(item.value ?: "null").append('}')
        }
        return out.append("]}").toString().toByteArray()
    }

    fun readSnapshot(body: ByteArray): List<Item>? = try {
        val items = JSONObject(String(body)).getJSONArray("items")
        buildList {
            for (i in 0 until items.length()) {
                val item = items.optJSONObject(i) ?: continue
                val key = item.optString("k").takeIf { it.isNotEmpty() } ?: continue
                val c = item.optJSONArray("c") ?: continue
                if (c.length() != 3) continue
                val value = if (item.isNull("v")) null else item.get("v").toString()
                add(Item(key, value, Version(c.optLong(0), c.optLong(1), c.optString(2))))
            }
        }
    } catch (e: Exception) {
        null
    }

    private fun compareBytes(a: ByteArray, b: ByteArray): Int {
        for (i in 0 until minOf(a.size, b.size)) {
            val d = (a[i].toInt() and 0xff) - (b[i].toInt() and 0xff)
            if (d != 0) return d
        }
        return a.size - b.size
    }

    /** 2001-01-01 in Unix seconds: Foundation's reference date, which `created` counts from. */
    const val REFERENCE_DATE_SECONDS = 978_307_200.0
}

/**
 * What this device last synced of the registers: each key's item as written or
 * merged, and the clock of the newest change it knows for the key (kept after
 * an item goes, so an older change can't bring it back).
 */
internal class CloudMirror(
    private val values: MutableMap<String, String> = HashMap(),
    private val versions: MutableMap<String, CloudLibrary.Version> = HashMap(),
) {
    private fun id(collection: String, key: String) = "$collection|$key"

    fun values(collection: String): Map<String, String> {
        val prefix = "$collection|"
        return values.filterKeys { it.startsWith(prefix) }.mapKeys { it.key.removePrefix(prefix) }
    }

    fun version(collection: String, key: String): CloudLibrary.Version? = versions[id(collection, key)]

    fun set(collection: String, key: String, version: CloudLibrary.Version, value: String?) {
        val id = id(collection, key)
        versions[id] = version
        if (value == null) values.remove(id) else values[id] = value
    }

    fun snapshotItems(collection: String): List<CloudLibrary.Item> {
        val prefix = "$collection|"
        return versions.filterKeys { it.startsWith(prefix) }.map { (id, version) ->
            CloudLibrary.Item(id.removePrefix(prefix), values[id], version)
        }
    }

    fun toJson(): String = JSONObject()
        .put("values", JSONObject(values as Map<*, *>))
        .put("versions", JSONObject().apply { for ((k, v) in versions) put(k, v.toJson()) })
        .toString()

    companion object {
        fun from(text: String?): CloudMirror {
            if (text.isNullOrBlank()) return CloudMirror()
            return try {
                val o = JSONObject(text)
                val values = HashMap<String, String>()
                o.optJSONObject("values")?.let { v -> v.keys().forEach { values[it] = v.optString(it) } }
                val versions = HashMap<String, CloudLibrary.Version>()
                o.optJSONObject("versions")?.let { v ->
                    v.keys().forEach { k -> CloudLibrary.Version.from(v.optJSONObject(k))?.let { versions[k] = it } }
                }
                CloudMirror(values, versions)
            } catch (e: Exception) {
                CloudMirror()
            }
        }
    }
}

/**
 * Listening history as Koda Cloud syncs it (collections.md, "history"): every
 * play, keyed by its song and the millisecond it started, and clears of a range
 * of time, optionally of one song. Plays only arrive, a play's `heard_ms` only
 * grows, and a clear hides what it covers for good, so every device ends with
 * the same history whatever order the changes reach it in.
 *
 * This is everything this device knows of the account's history, so it can
 * write a snapshot of it.
 */
internal class CloudHistory {
    data class Play(val song: String, val songId: String, val at: Long, val heardMs: Long?, val version: CloudLibrary.Version)
    data class Clear(val from: Long, val to: Long, val song: String?, val version: CloudLibrary.Version) {
        fun covers(songId: String, at: Long) = at in from..to && (song == null || song == songId)
    }

    sealed interface Applied {
        data object Nothing : Applied
        data class NewPlay(val play: Play) : Applied
        data class NewClear(val clear: Clear) : Applied
    }

    val plays = HashMap<String, Play>()
    val clears = HashMap<String, Clear>()

    fun isShown(songId: String, at: Long) = clears.values.none { it.covers(songId, at) }

    /** Takes one change; null when it can't be read (left alone, as collections.md asks). */
    fun apply(key: String, value: String?, version: CloudLibrary.Version): Applied? {
        val o = try { JSONObject(value ?: return null) } catch (e: Exception) { return null }
        return when {
            key.startsWith("play:") -> applyPlay(key, o, version)
            key.startsWith("clear:") -> applyClear(key, o, version)
            else -> null
        }
    }

    private fun applyPlay(key: String, o: JSONObject, version: CloudLibrary.Version): Applied? {
        val rest = key.removePrefix("play:")
        val colon = rest.lastIndexOf(':')
        if (colon <= 0) return null
        val songId = rest.substring(0, colon)
        val at = decimal(rest.substring(colon + 1)) ?: return null
        val song = o.optJSONObject("song") ?: return null
        if (song.optString("id") != songId || whole(o, "at") != at) return null
        val heard = if (o.has("heard_ms") && !o.isNull("heard_ms")) (whole(o, "heard_ms")?.takeIf { it >= 0 } ?: return null) else null
        val kept = plays[key]
        if (kept != null) {
            val newer = version > kept.version
            plays[key] = kept.copy(
                heardMs = if (heard != null) maxOf(kept.heardMs ?: 0, heard) else kept.heardMs,
                song = if (newer) song.toString() else kept.song,
                version = if (newer) version else kept.version,
            )
            return Applied.Nothing
        }
        val play = Play(song.toString(), songId, at, heard, version)
        plays[key] = play
        return if (isShown(songId, at)) Applied.NewPlay(play) else Applied.Nothing
    }

    private fun applyClear(key: String, o: JSONObject, version: CloudLibrary.Version): Applied? {
        val parts = key.removePrefix("clear:").split(":", limit = 3)
        if (parts.size < 2) return null
        val from = decimal(parts[0]) ?: return null
        val to = decimal(parts[1]) ?: return null
        if (from > to || whole(o, "from") != from || whole(o, "to") != to) return null
        val song = parts.getOrNull(2)
        if (song != null && song.isEmpty()) return null
        val itemSong = if (o.has("song") && !o.isNull("song")) o.opt("song") as? String ?: return null else null
        if (itemSong != song) return null
        val kept = clears[key]
        if (kept != null) {
            if (version > kept.version) clears[key] = kept.copy(version = version)
            return Applied.Nothing
        }
        val clear = Clear(from, to, song, version)
        clears[key] = clear
        return Applied.NewClear(clear)
    }

    fun snapshotItems(): List<CloudLibrary.Item> =
        plays.map { (k, p) -> CloudLibrary.Item(k, playItem(p.song, p.at, p.heardMs), p.version) } +
            clears.map { (k, c) -> CloudLibrary.Item(k, clearItem(c.from, c.to, c.song), c.version) }

    /**
     * Plays in [history] (newest first) this device hasn't written, and plays
     * heard noticeably longer than it last wrote. The newest waits until another
     * follows it or ten minutes pass, so it usually goes once, all of it heard.
     */
    fun unsent(history: List<PlayHistoryEntry>, now: Long = System.currentTimeMillis()): List<Pair<String, String>> {
        val out = ArrayList<Pair<String, String>>()
        history.forEachIndexed { index, entry ->
            if (entry.source != SongSource.YOUTUBE || entry.songId.isBlank()) return@forEachIndexed
            val key = playKey(entry.songId, entry.timestamp)
            val kept = plays[key]
            if (kept != null) {
                val heard = entry.listenedMs ?: return@forEachIndexed
                if (heard <= (kept.heardMs ?: 0) + 5_000) return@forEachIndexed
            } else if (index == 0 && now - entry.timestamp < 600_000) {
                return@forEachIndexed
            }
            out += key to playItem(songJson(entry).toString(), entry.timestamp, entry.listenedMs)
        }
        return out
    }

    fun toJson(): String = JSONObject()
        .put("plays", JSONObject().apply {
            for ((k, p) in plays) put(k, JSONObject().put("song", p.song).put("songId", p.songId).put("at", p.at)
                .put("heardMs", p.heardMs ?: JSONObject.NULL).put("version", p.version.toJson()))
        })
        .put("clears", JSONObject().apply {
            for ((k, c) in clears) put(k, JSONObject().put("from", c.from).put("to", c.to)
                .put("song", c.song ?: JSONObject.NULL).put("version", c.version.toJson()))
        })
        .toString()

    companion object {
        fun playKey(songId: String, at: Long) = "play:$songId:$at"
        fun clearKey(from: Long, to: Long, song: String?) = if (song == null) "clear:$from:$to" else "clear:$from:$to:$song"

        fun playItem(song: String, at: Long, heardMs: Long?): String =
            "{\"at\":$at," + (if (heardMs != null) "\"heard_ms\":$heardMs," else "") + "\"song\":$song}"

        fun clearItem(from: Long, to: Long, song: String?): String =
            JSONObject().put("from", from).apply { if (song != null) put("song", song) }.put("to", to).toString()

        /** A play's song from what the history file keeps of it. */
        fun songJson(entry: PlayHistoryEntry): JSONObject = CloudLibrary.songJson(
            Song(
                id = entry.songId, title = entry.title, artist = entry.artist, album = entry.album,
                duration = entry.duration, thumbnailUrl = entry.thumbnailUrl, source = SongSource.YOUTUBE,
                albumId = entry.albumId,
            )
        )

        fun decimal(text: String): Long? =
            if (text.isEmpty() || !text.all { it in '0'..'9' } || (text.length > 1 && text[0] == '0')) null else text.toLongOrNull()

        private fun whole(o: JSONObject, key: String): Long? {
            val v = o.opt(key) as? Number ?: return null
            val d = v.toDouble()
            return if (d == Math.floor(d) && Math.abs(d) < 9.0e15) v.toLong() else null
        }

        fun from(text: String?): CloudHistory {
            val h = CloudHistory()
            if (text.isNullOrBlank()) return h
            try {
                val o = JSONObject(text)
                o.optJSONObject("plays")?.let { plays ->
                    plays.keys().forEach { k ->
                        val p = plays.optJSONObject(k) ?: return@forEach
                        val version = CloudLibrary.Version.from(p.optJSONObject("version")) ?: return@forEach
                        h.plays[k] = Play(p.optString("song"), p.optString("songId"), p.optLong("at"),
                            if (p.isNull("heardMs")) null else p.optLong("heardMs"), version)
                    }
                }
                o.optJSONObject("clears")?.let { clears ->
                    clears.keys().forEach { k ->
                        val c = clears.optJSONObject(k) ?: return@forEach
                        val version = CloudLibrary.Version.from(c.optJSONObject("version")) ?: return@forEach
                        h.clears[k] = Clear(c.optLong("from"), c.optLong("to"),
                            if (c.isNull("song")) null else c.optString("song"), version)
                    }
                }
            } catch (e: Exception) {
                return CloudHistory()
            }
            return h
        }
    }
}

/** A play from another device as the history file keeps it. */
internal fun CloudHistory.Play.toEntry(): PlayHistoryEntry? {
    val song = CloudLibrary.songFrom(try { JSONObject(song) } catch (e: Exception) { null }) ?: return null
    return PlayHistoryEntry(
        songId = song.id, title = song.title, artist = song.artist, album = song.album, timestamp = at,
        duration = song.duration, thumbnailUrl = song.thumbnailUrl, source = SongSource.YOUTUBE,
        albumId = song.albumId, listenedMs = heardMs,
    )
}

package com.ivor.ivormusic.data

import org.json.JSONObject
import java.io.ByteArrayOutputStream

/**
 * A playlist whole, as Spotify's own web pages read it. The embed page lists
 * 100 songs at most, but carries the anonymous session its player uses, and
 * that session may ask Spotify's web player service for a playlist's every
 * entry and for songs' details. No account and no key.
 *
 * None of this is documented, and Spotify may change it any day: whatever
 * fails here leaves the embed page's songs, and the import screen says the
 * playlist may be cut. [verified December 2026, anonymous, as iKoda reads it]
 */
internal object SpotifyWebList {
    fun playlistUrl(id: String): String =
        "https://spclient.wg.spotify.com/playlist/v2/playlist/$id?format=json"

    const val DETAILS_URL = "https://spclient.wg.spotify.com/extended-metadata/v0/extended-metadata"

    /** How many songs' details are asked for at once (500 come to about 500 KB). */
    const val BATCH_SIZE = 500

    /** How many batches are asked for at the same time. */
    const val PARALLEL_BATCHES = 3

    /**
     * The ids of a playlist's songs, in order. Podcast episodes and the
     * owner's local files are left out: there is nothing to find them by.
     * Null for anything but a whole list.
     */
    fun trackIds(json: JSONObject): List<String>? {
        if (!json.has("length")) return null
        val contents = json.optJSONObject("contents") ?: return null
        if (contents.optBoolean("truncated", false)) return null
        val items = contents.optJSONArray("items") ?: return emptyList()
        return buildList {
            for (i in 0 until items.length()) {
                SpotifyEmbedParser.trackId(items.optJSONObject(i)?.optString("uri"))?.let(::add)
            }
        }
    }

    /** Asks for each song's TRACK_V4 details (kind 10), in protocol buffers. */
    fun detailsRequest(ids: List<String>): ByteArray {
        val body = ByteArrayOutputStream()
        // The header (country, catalogue) is left empty.
        append(ByteArray(0), 1, body)
        for (id in ids) {
            val query = ByteArrayOutputStream()
            append(byteArrayOf(0x08, 10), 2, query)
            val entity = ByteArrayOutputStream()
            append("spotify:track:$id".toByteArray(Charsets.UTF_8), 1, entity)
            entity.write(query.toByteArray())
            append(entity.toByteArray(), 2, body)
        }
        return body.toByteArray()
    }

    /**
     * The songs in an answer, by id. Spotify answers in an order of its own,
     * and has nothing for a song it took down.
     */
    fun details(data: ByteArray): Map<String, SpotifyTrack> {
        val tracks = HashMap<String, SpotifyTrack>()
        for (group in ProtoFields(data).messages(2)) {
            for (entry in group.messages(3)) {
                val id = SpotifyEmbedParser.trackId(entry.string(2)) ?: continue
                val track = entry.messages(3).firstOrNull()?.messages(2)?.firstOrNull() ?: continue
                val title = track.string(2)?.trim()?.takeIf { it.isNotEmpty() } ?: continue
                val names = track.messages(4).mapNotNull { it.string(2)?.trim()?.takeIf(String::isNotEmpty) }
                // The length is zigzag-coded, in milliseconds.
                val length = track.number(7)?.let { it ushr 1 } ?: 0L
                tracks[id] = SpotifyTrack(
                    title = title,
                    artists = names.joinToString(", "),
                    durationMs = length,
                    id = id,
                    artistNames = names,
                )
            }
        }
        return tracks
    }

    private fun append(value: ByteArray, field: Int, out: ByteArrayOutputStream) {
        out.write((field shl 3) or 2)
        var length = value.size
        while (length > 127) {
            out.write((length and 127) or 128)
            length = length ushr 7
        }
        out.write(length)
        out.write(value)
    }
}

/**
 * The fields of one protocol buffers message, read without its schema. A
 * message cut short or malformed keeps what came before.
 */
internal class ProtoFields(data: ByteArray) {
    private val numbers = HashMap<Long, Long>()
    private val values = HashMap<Long, MutableList<ByteArray>>()

    init {
        var at = 0
        fun varint(): Long? {
            var result = 0L
            var shift = 0
            while (shift < 64 && at < data.size) {
                val byte = data[at++].toInt() and 0xFF
                result = result or ((byte and 127).toLong() shl shift)
                if (byte < 128) return result
                shift += 7
            }
            return null
        }
        read@ while (at < data.size) {
            val key = varint() ?: break
            val field = key ushr 3
            when ((key and 7).toInt()) {
                0 -> numbers[field] = varint() ?: break@read
                2 -> {
                    val length = varint() ?: break@read
                    if (length < 0 || length > data.size - at) break@read
                    values.getOrPut(field) { mutableListOf() }.add(data.copyOfRange(at, at + length.toInt()))
                    at += length.toInt()
                }
                1, 5 -> {
                    val width = if ((key and 7).toInt() == 1) 8 else 4
                    if (data.size - at < width) break@read
                    at += width
                }
                else -> break@read
            }
        }
    }

    fun number(field: Long): Long? = numbers[field]
    fun string(field: Long): String? = values[field]?.firstOrNull()?.toString(Charsets.UTF_8)
    fun messages(field: Long): List<ProtoFields> = values[field].orEmpty().map(::ProtoFields)
}

package com.ivor.ivormusic.data.lossless

import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

/**
 * One lossless server the listener added, in the order they ranked it.
 *
 * [id] is made once when the server is added and never changes, so what was
 * learnt about a server (a refusal, a pause, the last test) follows it through
 * a rename or a move up the list. [name] is the listener's own label; blank
 * means "call it by its host". The address carries the server's token, so the
 * whole list lives in [LosslessSettings]' encrypted store and nowhere else.
 */
data class LosslessServer(
    val id: String,
    val name: String = "",
    val url: String,
    val secret: String = "",
    val enabled: Boolean = true,
) {
    /** The host alone, for anything that must never show the token. Pure Java, so tests can read it. */
    val host: String?
        get() = runCatching { java.net.URI(url.trim()).host }.getOrNull()?.takeIf { it.isNotBlank() }

    /** What every screen calls it: the listener's name, else the host. */
    val displayName: String
        get() = name.trim().ifBlank { host ?: url.trim() }

    val isSigned: Boolean get() = secret.isNotBlank()

    /** An address Koda can call at all: http(s) with a host. */
    val hasValidAddress: Boolean get() = isServerAddress(url)

    /** Switched on and callable: the servers a lookup asks. */
    val isUsable: Boolean get() = enabled && hasValidAddress

    internal fun toJson(): JSONObject = JSONObject()
        .put(KEY_ID, id)
        .put(KEY_NAME, name.trim())
        .put(KEY_URL, url.trim())
        .put(KEY_SECRET, secret.trim())
        .put(KEY_ENABLED, enabled)

    companion object {
        private const val KEY_ID = "id"
        private const val KEY_NAME = "name"
        private const val KEY_URL = "url"
        private const val KEY_SECRET = "secret"
        private const val KEY_ENABLED = "enabled"

        /** How many servers a list may hold. More is a lookup nobody waits for. */
        const val MAX_SERVERS = 8

        fun newId(): String = UUID.randomUUID().toString()

        fun isServerAddress(text: String): Boolean {
            val uri = runCatching { java.net.URI(text.trim()) }.getOrNull() ?: return false
            val scheme = uri.scheme?.lowercase()
            return (scheme == "https" || scheme == "http") && !uri.host.isNullOrBlank()
        }

        /** The same server written two ways (a trailing slash, a capital host) is one server. */
        fun sameAddress(a: String, b: String): Boolean =
            normalise(a) == normalise(b) && normalise(a).isNotEmpty()

        private fun normalise(text: String): String {
            val trimmed = text.trim().trimEnd('/')
            val uri = runCatching { java.net.URI(trimmed) }.getOrNull() ?: return trimmed
            val scheme = uri.scheme?.lowercase() ?: return trimmed
            val host = uri.host?.lowercase() ?: return trimmed
            val port = if (uri.port >= 0) ":${uri.port}" else ""
            return "$scheme://$host$port${uri.rawPath.orEmpty().trimEnd('/')}" +
                (uri.rawQuery?.let { "?$it" } ?: "")
        }

        fun listToJson(servers: List<LosslessServer>): String =
            JSONArray().apply { servers.forEach { put(it.toJson()) } }.toString()

        /**
         * Servers out of the stored list. An entry without an id or an address
         * is dropped rather than guessed at; a repeated id keeps its first.
         */
        fun listFromJson(text: String?): List<LosslessServer> {
            if (text.isNullOrBlank()) return emptyList()
            val array = runCatching { JSONArray(text) }.getOrNull() ?: return emptyList()
            val seen = HashSet<String>()
            return (0 until array.length()).mapNotNull { index ->
                val item = array.optJSONObject(index) ?: return@mapNotNull null
                val id = item.optString(KEY_ID).takeIf { it.isNotBlank() } ?: return@mapNotNull null
                val url = item.optString(KEY_URL).takeIf { it.isNotBlank() } ?: return@mapNotNull null
                if (!seen.add(id)) return@mapNotNull null
                LosslessServer(
                    id = id,
                    name = item.optString(KEY_NAME),
                    url = url,
                    secret = item.optString(KEY_SECRET),
                    enabled = item.optBoolean(KEY_ENABLED, true),
                )
            }
        }

        /**
         * The one server a build before the list kept as a bare address and
         * secret, as the first entry of a list. Unnamed, so it goes on being
         * called by its host as it always was.
         */
        fun fromLegacy(url: String?, secret: String?): LosslessServer? {
            val address = url?.trim().orEmpty()
            if (address.isEmpty()) return null
            return LosslessServer(id = newId(), url = address, secret = secret?.trim().orEmpty())
        }
    }
}

/**
 * How a lookup walks the list. The ids are stored, so they are frozen.
 */
enum class LosslessLookupOrder(val id: String) {
    /**
     * The first server, and the next only when it lacks the song or fails.
     * The lightest on everyone's servers; a miss costs one wait per server.
     */
    IN_ORDER("in_order"),

    /**
     * Every server is asked at once and the highest one in the list that has
     * the song plays it. Rank still decides; a miss on the first costs no
     * extra wait, for a search on each server per song.
     */
    ALL_AT_ONCE("all_at_once");

    companion object {
        fun fromId(id: String?): LosslessLookupOrder = entries.firstOrNull { it.id == id } ?: IN_ORDER
    }
}

package com.ivor.ivormusic.data.proxy

import org.json.JSONArray
import org.json.JSONObject

/**
 * The stored form of [ProxyConfig]. The plain half never holds a user name or
 * password; those are stored per proxy id in the encrypted half.
 */
internal object ProxyStoreJson {
    private const val VERSION = 1

    fun encode(config: ProxyConfig): String = JSONObject()
        .put("v", VERSION)
        .put("enabled", config.enabled)
        .put("active", config.activeId ?: JSONObject.NULL)
        .put("fallback", config.fallback.id)
        .put("bypass", JSONArray(config.bypass))
        .put("entries", JSONArray().apply {
            config.entries.forEach { e ->
                put(JSONObject()
                    .put("id", e.id)
                    .put("name", e.name)
                    .put("kind", e.kind.id)
                    .put("host", e.host)
                    .put("port", e.port))
            }
        })
        .toString()

    fun decode(json: String): ProxyConfig {
        val o = JSONObject(json)
        val entries = mutableListOf<ProxyEntry>()
        val arr = o.optJSONArray("entries") ?: JSONArray()
        for (i in 0 until arr.length()) {
            val e = arr.optJSONObject(i) ?: continue
            val id = e.optString("id").takeIf { it.isNotEmpty() } ?: continue
            // An unknown kind is from a newer build: skipped, not guessed at.
            val kind = ProxyKind.fromId(e.optString("kind")) ?: continue
            entries += ProxyEntry(
                id = id,
                name = e.optString("name"),
                kind = kind,
                host = e.optString("host"),
                port = e.optInt("port", kind.defaultPort),
            )
        }
        val bypassArr = o.optJSONArray("bypass") ?: JSONArray()
        val bypass = (0 until bypassArr.length()).mapNotNull { bypassArr.optString(it).takeIf { s -> s.isNotEmpty() } }
        return ProxyConfig(
            entries = entries,
            activeId = if (o.isNull("active")) null else o.optString("active").takeIf { it.isNotEmpty() },
            enabled = o.optBoolean("enabled", false),
            fallback = ProxyFallback.fromId(o.optString("fallback")),
            bypass = bypass,
        )
    }

    fun encodeSecret(username: String, password: String): String =
        JSONObject().put("u", username).put("p", password).toString()

    fun decodeSecret(json: String): Pair<String, String>? = try {
        val o = JSONObject(json)
        val u = o.optString("u")
        if (u.isEmpty()) null else u to o.optString("p")
    } catch (e: Exception) {
        null
    }
}

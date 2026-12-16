package com.ivor.ivormusic.data.proxy

import java.util.UUID

/**
 * The kinds of proxy Koda can send its traffic through.
 *
 * [id] is stored and frozen: renaming one resets every saved proxy of that kind.
 */
enum class ProxyKind(val id: String, val defaultPort: Int) {
    /**
     * SOCKS version 5, with or without a user name and password. Names are
     * handed to the proxy unresolved, so the proxy looks them up and the
     * network Koda is on never sees which hosts it asks for.
     */
    SOCKS5("socks5", 1080),

    /**
     * A plain HTTP proxy that opens HTTPS tunnels with CONNECT. The tunnel
     * itself is end to end encrypted; the optional user name and password
     * reach the proxy as Basic credentials over the unencrypted leg to it.
     */
    HTTP("http", 8080);

    companion object {
        fun fromId(id: String?): ProxyKind? = entries.firstOrNull { it.id == id }
    }
}

/** What Koda does while the chosen proxy cannot be reached. Ids are stored and frozen. */
enum class ProxyFallback(val id: String) {
    /** Nothing goes out until the proxy answers again: no request ever leaves without it. */
    BLOCK("block"),

    /** Try the proxy first and connect directly when it does not answer. */
    DIRECT("direct");

    companion object {
        fun fromId(id: String?): ProxyFallback = entries.firstOrNull { it.id == id } ?: BLOCK
    }
}

/**
 * One saved proxy. [username] and [password] live in the encrypted store and
 * are filled in only once it has been read; [toString] leaves them out so a
 * log line can never carry them.
 */
data class ProxyEntry(
    val id: String = newId(),
    val name: String = "",
    val kind: ProxyKind = ProxyKind.SOCKS5,
    val host: String = "",
    val port: Int = kind.defaultPort,
    val username: String = "",
    val password: String = "",
) {
    val hasCredentials: Boolean get() = username.isNotEmpty()

    val isValid: Boolean get() = ProxyAddress.isValidHost(host) && port in 1..65535

    /** "host:port", with an IPv6 address in brackets. */
    val address: String get() = ProxyAddress.format(host, port)

    val displayName: String get() = name.ifBlank { address }

    /** The same server reached the same way, whatever it is called. */
    fun sameServer(other: ProxyEntry): Boolean =
        kind == other.kind &&
            ProxyAddress.normalizeHost(host) == ProxyAddress.normalizeHost(other.host) &&
            port == other.port &&
            username == other.username

    override fun toString(): String = "ProxyEntry(id=$id, kind=${kind.id}, address=$address)"

    companion object {
        /** Enough for anyone; the list stays easy to scan. */
        const val MAX_ENTRIES = 50

        fun newId(): String = UUID.randomUUID().toString()
    }
}

/**
 * Everything the proxy settings hold.
 *
 * [enabled] is the master switch and [activeId] the proxy it uses, kept apart
 * so turning the switch off and on again comes back to the same proxy.
 * [bypass] lists the hosts and domains that always connect directly, on top of
 * the local network, which never goes through the proxy.
 */
data class ProxyConfig(
    val entries: List<ProxyEntry> = emptyList(),
    val activeId: String? = null,
    val enabled: Boolean = false,
    val fallback: ProxyFallback = ProxyFallback.BLOCK,
    val bypass: List<String> = emptyList(),
) {
    /** The proxy picked in the list, whether or not the switch is on. */
    val selected: ProxyEntry? get() = activeId?.let { id -> entries.firstOrNull { it.id == id } }

    /** The proxy traffic goes through right now, or null when Koda connects directly. */
    val active: ProxyEntry? get() = if (enabled) selected?.takeIf { it.isValid } else null

    fun entry(id: String?): ProxyEntry? = id?.let { wanted -> entries.firstOrNull { it.id == wanted } }

    /**
     * What decides where a connection goes and how it signs in: a change to
     * any of it retires the connections already open. Names and the order of
     * the list do not.
     */
    fun routeKey(): String {
        val a = active ?: return "off|${bypass.joinToString(",")}"
        return listOf(
            a.kind.id, ProxyAddress.normalizeHost(a.host), a.port, a.username, a.password.hashCode(),
            fallback.id, bypass.joinToString(",")
        ).joinToString("|")
    }

    override fun toString(): String =
        "ProxyConfig(entries=${entries.size}, active=${active?.address ?: "none"}, fallback=${fallback.id})"
}

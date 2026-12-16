package com.ivor.ivormusic.data.proxy

import java.io.IOException
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.ProxySelector
import java.net.SocketAddress
import java.net.URI

/**
 * Where connections go under one [ProxyConfig]: a frozen snapshot, swapped
 * whole when the settings change, so a connection never sees half of an edit.
 *
 * The [Proxy] it hands out carries the proxy's address unresolved. For SOCKS
 * that also means the destination stays a name all the way to the proxy
 * (OkHttp passes SOCKS destinations unresolved), so DNS happens at the proxy's
 * end and not on the network Koda sits on.
 */
class ProxyRouting(val config: ProxyConfig) {

    val active: ProxyEntry? = config.active

    val proxy: Proxy? = active?.let { toProxy(it) }

    private val proxied: List<Proxy> = when {
        proxy == null -> DIRECT
        config.fallback == ProxyFallback.DIRECT -> listOf(proxy, Proxy.NO_PROXY)
        else -> listOf(proxy)
    }

    /**
     * Where [host] goes. Local and "connect directly" hosts always go direct;
     * everything else through the proxy, falling back to direct only when the
     * settings say so. With no proxy, the answer is null: the caller asks the
     * system, which may have a proxy of its own.
     */
    fun routeFor(host: String?): List<Proxy>? {
        if (proxy == null) {
            // An enabled but unreadable or unsupported proxy is not an opt-out.
            return if (config.enabled) emptyList() else null
        }
        // A host that cannot be read cannot be known to be local.
        if (host.isNullOrEmpty()) return proxied
        if (ProxyAddress.isLocal(host) || ProxyAddress.matchesBypass(host, config.bypass)) return DIRECT
        return proxied
    }

    /**
     * Whether a connection already made through [connectionProxy] may carry a
     * request to [host] now. A connection opened before the settings changed
     * fails this and is replaced rather than reused.
     */
    fun permits(host: String?, connectionProxy: Proxy): Boolean {
        val route = routeFor(host)
        if (route == null) {
            // Proxy off: only connections Koda itself routed through a proxy are stale.
            return !ProxyRouting.isKodaProxy(connectionProxy)
        }
        return route.any { sameProxy(it, connectionProxy) }
    }

    /**
     * Whether this device may look [host] up itself. Only where a connection
     * to it may go direct, or when it is the HTTP proxy's own name (OkHttp
     * resolves that to reach the proxy). Everything else is the proxy's to
     * resolve, and a lookup here would tell the network what Koda is about
     * to reach.
     */
    fun mayResolveLocally(host: String): Boolean {
        val route = routeFor(host) ?: return true
        if (route.any { it.type() == Proxy.Type.DIRECT }) return true
        val entry = active ?: return false
        return entry.kind == ProxyKind.HTTP &&
            ProxyAddress.normalizeHost(host) == ProxyAddress.normalizeHost(entry.host)
    }

    override fun toString(): String = "ProxyRouting(${active?.address ?: "direct"})"

    companion object {
        private val DIRECT: List<Proxy> = listOf(Proxy.NO_PROXY)

        /** Every proxy address Koda has routed through in this process. */
        private val issued = java.util.Collections.synchronizedSet(HashSet<String>())

        val OFF = ProxyRouting(ProxyConfig())

        fun toProxy(entry: ProxyEntry): Proxy {
            val type = when (entry.kind) {
                ProxyKind.SOCKS5 -> Proxy.Type.SOCKS
                ProxyKind.HTTP -> Proxy.Type.HTTP
            }
            val host = ProxyAddress.normalizeHost(entry.host)
            issued += key(type, host, entry.port)
            return Proxy(type, InetSocketAddress.createUnresolved(host, entry.port))
        }

        fun isKodaProxy(proxy: Proxy): Boolean {
            if (proxy.type() == Proxy.Type.DIRECT) return false
            val a = proxy.address() as? InetSocketAddress ?: return false
            return key(proxy.type(), ProxyAddress.normalizeHost(a.hostString), a.port) in issued
        }

        /** Same kind and address, whether either side has been resolved. */
        fun sameProxy(a: Proxy, b: Proxy): Boolean {
            if (a.type() != b.type()) return false
            if (a.type() == Proxy.Type.DIRECT) return true
            val x = a.address() as? InetSocketAddress ?: return false
            val y = b.address() as? InetSocketAddress ?: return false
            return x.port == y.port &&
                ProxyAddress.normalizeHost(x.hostString) == ProxyAddress.normalizeHost(y.hostString)
        }

        private fun key(type: Proxy.Type, host: String, port: Int) = "$type|$host|$port"
    }
}

/**
 * The process-wide [ProxySelector]: every OkHttp client, `HttpURLConnection`
 * and library that asks the platform where to connect gets Koda's answer.
 *
 * With the proxy off it answers what the system selector it replaced would
 * have, so a proxy set in Android's Wi-Fi settings still applies as before.
 *
 * Raw `socket://` lookups always go direct. Java's own sockets consult the
 * selector this way, and OkHttp opens its connection to an HTTP proxy with
 * one: answering anything but direct there would send that connection
 * through the proxy a second time. Every HTTP client in Koda asks with an
 * `http`, `https`, `ws` or `wss` address instead.
 */
class KodaProxySelector(
    private val routing: () -> ProxyRouting,
    private val system: () -> ProxySelector?,
) : ProxySelector() {

    override fun select(uri: URI?): List<Proxy> {
        if (uri == null) throw IllegalArgumentException("uri == null")
        val scheme = uri.scheme?.lowercase()
        val current = routing()
        if (current.config.enabled && current.proxy == null) throw IOException("Invalid proxy configuration")
        if (scheme == "socket" || current.proxy == null) {
            if (scheme == "socket" && current.proxy != null) return listOf(Proxy.NO_PROXY)
            return systemSelect(uri)
        }
        return current.routeFor(hostOf(uri)) ?: systemSelect(uri)
    }

    override fun connectFailed(uri: URI?, sa: SocketAddress?, ioe: IOException?) {
        if (routing().proxy == null) system()?.connectFailed(uri, sa, ioe)
    }

    private fun systemSelect(uri: URI): List<Proxy> =
        try {
            val selector = system()
            if (selector == null) listOf(Proxy.NO_PROXY)
            else selector.select(uri).ifEmpty { throw IOException("No system proxy route") }
        } catch (e: RuntimeException) {
            throw IOException("System proxy selection failed", e)
        }

    companion object {
        /**
         * The host of [uri], also when [URI.getHost] gives up on it (an
         * underscore in a name does that), read from the authority.
         */
        fun hostOf(uri: URI): String? {
            // java.net.URI keeps the brackets around an IPv6 literal, which
            // the local and bypass checks don't expect.
            uri.host?.let { return it.removePrefix("[").removeSuffix("]") }
            val authority = uri.rawAuthority ?: return null
            val afterUser = authority.substringAfterLast('@')
            if (afterUser.startsWith("[")) return afterUser.substringBefore(']').removePrefix("[")
            return afterUser.substringBefore(':').takeIf { it.isNotEmpty() }
        }
    }
}

package com.ivor.ivormusic.data.proxy

/**
 * Host names and addresses, read as text only.
 *
 * Nothing here looks a name up: deciding whether a host is local must not
 * itself send a DNS query the proxy was meant to carry.
 */
object ProxyAddress {

    /** Lower case, without IPv6 brackets or a trailing dot. */
    fun normalizeHost(host: String): String =
        host.trim().removePrefix("[").removeSuffix("]").trimEnd('.').lowercase()

    /** "host:port", with an IPv6 address in brackets. */
    fun format(host: String, port: Int): String {
        val h = normalizeHost(host)
        return if (h.contains(':')) "[$h]:$port" else "$h:$port"
    }

    fun isValidHost(host: String): Boolean {
        val h = normalizeHost(host)
        if (h.isEmpty() || h.length > 253) return false
        if (parseIpv4(h) != null) return true
        if (h.contains(':')) return parseIpv6(h) != null
        // A name: letters, digits, hyphens and dots, plus underscores, which
        // some providers hand out in host names though DNS rules frown on them.
        if (h.startsWith('.') || h.contains("..")) return false
        // All digits and dots, yet not an IPv4 address: a typo, not a name.
        if (h.all { it.isDigit() || it == '.' }) return false
        return h.split('.').all { label ->
            label.isNotEmpty() && label.length <= 63 &&
                !label.startsWith('-') && !label.endsWith('-') &&
                label.all { it in 'a'..'z' || it in '0'..'9' || it == '-' || it == '_' }
        }
    }

    /**
     * Whether [host] is on this device or the local network: loopback, the
     * private and link-local ranges, carrier-grade NAT (where Tailscale puts
     * its devices), single-label names and the names reserved for home
     * networks. Those never go through the proxy, which could not reach them.
     */
    fun isLocal(host: String): Boolean {
        val h = normalizeHost(host)
        if (h.isEmpty()) return false
        parseIpv4(h)?.let { return isLocalIpv4(it) }
        if (h.contains(':')) {
            val v6 = parseIpv6(h) ?: return false
            return isLocalIpv6(v6)
        }
        if (h == "localhost" || !h.contains('.')) return true
        return LOCAL_SUFFIXES.any { h.endsWith(it) }
    }

    /**
     * Whether [host] matches one of the user's "connect directly" rules. A
     * rule is a host name, which also covers its subdomains ("example.com"
     * matches "music.example.com"), the same with a leading "*." or ".", or
     * an IP address.
     */
    fun matchesBypass(host: String, rules: List<String>): Boolean {
        val h = normalizeHost(host)
        if (h.isEmpty()) return false
        return rules.any { raw ->
            val rule = normalizeBypassRule(raw) ?: return@any false
            h == rule || (!rule.contains(':') && parseIpv4(rule) == null && h.endsWith(".$rule"))
        }
    }

    /** The rule as it is matched, or null when it is not a host, a domain or an address. */
    fun normalizeBypassRule(raw: String): String? {
        val r = normalizeHost(raw).removePrefix("*.").removePrefix(".")
        return r.takeIf { it.isNotEmpty() && isValidHost(it) }
    }

    /** Splits typed rules on commas, spaces and new lines, dropping duplicates and nonsense. */
    fun parseBypassList(text: String): List<String> =
        text.split(',', ' ', '\n', '\t', ';')
            .mapNotNull { normalizeBypassRule(it) }
            .distinct()

    private val LOCAL_SUFFIXES = listOf(".localhost", ".local", ".lan", ".home.arpa", ".internal", ".localdomain")

    internal fun parseIpv4(text: String): IntArray? {
        val parts = text.split('.')
        if (parts.size != 4) return null
        val out = IntArray(4)
        for ((i, p) in parts.withIndex()) {
            if (p.isEmpty() || p.length > 3 || !p.all { it.isDigit() }) return null
            val v = p.toInt()
            if (v > 255) return null
            out[i] = v
        }
        return out
    }

    private fun isLocalIpv4(a: IntArray): Boolean = when {
        a[0] == 0 -> true                                  // 0.0.0.0/8, this host
        a[0] == 127 -> true                                // loopback
        a[0] == 10 -> true                                 // private
        a[0] == 172 && a[1] in 16..31 -> true              // private
        a[0] == 192 && a[1] == 168 -> true                 // private
        a[0] == 169 && a[1] == 254 -> true                 // link-local
        a[0] == 100 && a[1] in 64..127 -> true             // carrier-grade NAT, Tailscale
        else -> false
    }

    /** Eight 16-bit groups, or null when [text] is not an IPv6 address. */
    internal fun parseIpv6(text: String): IntArray? {
        var t = text
        val zone = t.indexOf('%')
        if (zone >= 0) t = t.substring(0, zone)
        if (t.isEmpty() || t.count { it == ':' } < 2) return null
        // An IPv4 tail ("::ffff:192.168.1.2") becomes two groups.
        var tail = IntArray(0)
        val lastColon = t.lastIndexOf(':')
        val last = t.substring(lastColon + 1)
        if (last.contains('.')) {
            val v4 = parseIpv4(last) ?: return null
            tail = intArrayOf((v4[0] shl 8) or v4[1], (v4[2] shl 8) or v4[3])
            t = t.substring(0, lastColon + 1) + "0:0"
        }
        val halves = t.split("::")
        if (halves.size > 2) return null
        fun groups(part: String): List<Int>? {
            if (part.isEmpty()) return emptyList()
            return part.split(':').map { g ->
                if (g.isEmpty() || g.length > 4 || !g.all { it.isDigit() || it.lowercaseChar() in 'a'..'f' }) return null
                g.toInt(16)
            }
        }
        val head = groups(halves[0]) ?: return null
        val rest = if (halves.size == 2) groups(halves[1]) ?: return null else emptyList()
        val total = head.size + rest.size
        val out = IntArray(8)
        if (halves.size == 1) {
            if (total != 8) return null
            head.forEachIndexed { i, v -> out[i] = v }
        } else {
            if (total > 7) return null
            head.forEachIndexed { i, v -> out[i] = v }
            rest.forEachIndexed { i, v -> out[8 - rest.size + i] = v }
        }
        if (tail.isNotEmpty()) {
            out[6] = tail[0]
            out[7] = tail[1]
        }
        return out
    }

    private fun isLocalIpv6(g: IntArray): Boolean {
        val allZeroBefore = (0..5).all { g[it] == 0 }
        if (allZeroBefore && g[6] == 0 && (g[7] == 0 || g[7] == 1)) return true      // :: and ::1
        // IPv4-mapped (::ffff:a.b.c.d): local exactly when the IPv4 address is.
        if ((0..4).all { g[it] == 0 } && g[5] == 0xffff) {
            return isLocalIpv4(intArrayOf(g[6] shr 8, g[6] and 0xff, g[7] shr 8, g[7] and 0xff))
        }
        if (g[0] and 0xfe00 == 0xfc00) return true                                   // fc00::/7 unique local
        if (g[0] and 0xffc0 == 0xfe80) return true                                   // fe80::/10 link-local
        return false
    }
}

package com.ivor.ivormusic.data.proxy

/**
 * Reads proxies pasted as text, one per line, in the shapes providers hand
 * them out in:
 *
 * - `socks5://user:pass@host:port`, also `socks5h://` and `socks://`
 * - `http://user:pass@host:port`
 * - `user:pass@host:port`, `host:port:user:pass` and `host:port`, which name
 *   no kind and get [ProxyKind] `defaultKind`
 * - `[2001:db8::1]:1080`, with IPv6 in brackets
 *
 * A `#name` at the end names the proxy. User names and passwords may be
 * percent-encoded. Pure text work: nothing is looked up or contacted.
 */
object ProxyLinks {

    enum class Problem {
        /** `https://` (TLS to the proxy itself), SOCKS4 and other schemes Koda cannot speak. */
        UNSUPPORTED_KIND,
        BAD_HOST,
        BAD_PORT,
        UNREADABLE,
    }

    sealed interface Result {
        val line: String

        data class Parsed(override val line: String, val entry: ProxyEntry) : Result

        data class Rejected(override val line: String, val problem: Problem) : Result
    }

    /** Every non-blank line of [text], read. */
    fun parseAll(text: String, defaultKind: ProxyKind = ProxyKind.SOCKS5): List<Result> =
        text.lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("//") && !it.startsWith(";") }
            .map { parse(it, defaultKind) }
            .toList()

    fun parse(input: String, defaultKind: ProxyKind = ProxyKind.SOCKS5): Result {
        val line = input.trim()
        var rest = line
        var name = ""
        val hash = rest.indexOf('#')
        if (hash >= 0) {
            name = decode(rest.substring(hash + 1)).trim().take(MAX_NAME)
            rest = rest.substring(0, hash).trim()
        }
        if (rest.isEmpty()) return Result.Rejected(line, Problem.UNREADABLE)

        var kind: ProxyKind? = null
        val schemeEnd = rest.indexOf("://")
        if (schemeEnd >= 0) {
            kind = when (rest.substring(0, schemeEnd).lowercase()) {
                "socks5", "socks5h", "socks" -> ProxyKind.SOCKS5
                "http" -> ProxyKind.HTTP
                else -> return Result.Rejected(line, Problem.UNSUPPORTED_KIND)
            }
            rest = rest.substring(schemeEnd + 3)
            // A path or query after the address means nothing to a proxy.
            val cut = rest.indexOfAny(charArrayOf('/', '?'))
            if (cut >= 0) rest = rest.substring(0, cut)
        }

        var user = ""
        var pass = ""
        val at = rest.lastIndexOf('@')
        if (at >= 0) {
            val info = rest.substring(0, at)
            rest = rest.substring(at + 1)
            val colon = info.indexOf(':')
            if (colon >= 0) {
                user = decode(info.substring(0, colon))
                pass = decode(info.substring(colon + 1))
            } else {
                user = decode(info)
            }
        }

        val host: String
        var portText: String?
        var trailing: String? = null
        if (rest.startsWith("[")) {
            val close = rest.indexOf(']')
            if (close < 0) return Result.Rejected(line, Problem.BAD_HOST)
            host = rest.substring(1, close)
            val after = rest.substring(close + 1)
            portText = when {
                after.isEmpty() -> null
                after.startsWith(":") -> after.substring(1)
                else -> return Result.Rejected(line, Problem.UNREADABLE)
            }
            // "[v6]:port:user:pass"
            portText?.indexOf(':')?.takeIf { it >= 0 }?.let { i ->
                trailing = portText!!.substring(i + 1)
                portText = portText!!.substring(0, i)
            }
        } else {
            val parts = rest.split(':')
            when (parts.size) {
                1 -> { host = parts[0]; portText = null }
                2 -> { host = parts[0]; portText = parts[1] }
                // "host:port:user:pass", the other common list shape.
                4 -> { host = parts[0]; portText = parts[1]; trailing = parts[2] + ":" + parts[3] }
                3 -> { host = parts[0]; portText = parts[1]; trailing = parts[2] }
                else -> {
                    // A bare IPv6 address with no port.
                    if (ProxyAddress.parseIpv6(rest) != null) { host = rest; portText = null }
                    else return Result.Rejected(line, Problem.UNREADABLE)
                }
            }
        }
        trailing?.let { t ->
            if (user.isNotEmpty()) return Result.Rejected(line, Problem.UNREADABLE)
            val colon = t.indexOf(':')
            if (colon >= 0) {
                user = decode(t.substring(0, colon))
                pass = decode(t.substring(colon + 1))
            } else {
                user = decode(t)
            }
        }

        if (!ProxyAddress.isValidHost(host)) return Result.Rejected(line, Problem.BAD_HOST)
        val resolvedKind = kind ?: defaultKind
        val port = when {
            portText == null -> if (kind != null) resolvedKind.defaultPort else return Result.Rejected(line, Problem.BAD_PORT)
            else -> portText!!.toIntOrNull()?.takeIf { it in 1..65535 }
                ?: return Result.Rejected(line, Problem.BAD_PORT)
        }
        if (user.length > MAX_CREDENTIAL || pass.length > MAX_CREDENTIAL) {
            return Result.Rejected(line, Problem.UNREADABLE)
        }
        return Result.Parsed(
            line,
            ProxyEntry(
                name = name,
                kind = resolvedKind,
                host = ProxyAddress.normalizeHost(host),
                port = port,
                username = user,
                password = pass,
            )
        )
    }

    /**
     * The proxy as a link, for copying to another device. The password is
     * left out unless asked for, so a link pasted somewhere public does not
     * carry it.
     */
    fun format(entry: ProxyEntry, includePassword: Boolean = false): String = buildString {
        append(entry.kind.id).append("://")
        if (entry.username.isNotEmpty()) {
            append(encode(entry.username))
            if (includePassword && entry.password.isNotEmpty()) append(':').append(encode(entry.password))
            append('@')
        }
        append(entry.address)
        if (entry.name.isNotBlank()) append('#').append(encode(entry.name))
    }

    /** SOCKS5 user names and passwords are at most 255 bytes each. */
    private const val MAX_CREDENTIAL = 255
    private const val MAX_NAME = 40

    private fun decode(text: String): String {
        if (!text.contains('%')) return text
        val bytes = java.io.ByteArrayOutputStream()
        var i = 0
        while (i < text.length) {
            val c = text[i]
            if (c == '%' && i + 2 < text.length) {
                val v = text.substring(i + 1, i + 3).toIntOrNull(16)
                if (v != null) {
                    bytes.write(v)
                    i += 3
                    continue
                }
            }
            bytes.write(c.toString().toByteArray(Charsets.UTF_8))
            i++
        }
        return bytes.toString(Charsets.UTF_8.name())
    }

    private fun encode(text: String): String = buildString {
        for (b in text.toByteArray(Charsets.UTF_8)) {
            val c = b.toInt() and 0xff
            val ch = c.toChar()
            if (ch in 'a'..'z' || ch in 'A'..'Z' || ch in '0'..'9' || ch in "-._~") append(ch)
            else append('%').append("0123456789ABCDEF"[c shr 4]).append("0123456789ABCDEF"[c and 0xf])
        }
    }
}

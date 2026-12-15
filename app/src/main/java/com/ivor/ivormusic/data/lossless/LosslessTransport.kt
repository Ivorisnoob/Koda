package com.ivor.ivormusic.data.lossless

import android.content.Context
import okhttp3.Call
import okhttp3.Dns
import okhttp3.HttpUrl
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.net.InetAddress
import java.net.Proxy
import java.net.UnknownHostException

/** Signed API calls stay on the configured origin. External media may use public HTTPS CDNs. */
internal class LosslessTransport(
    client: OkHttpClient,
    private val origins: () -> List<HttpUrl>
) : Call.Factory {
    constructor(context: Context, client: OkHttpClient) : this(client, {
        LosslessSettings.read(context).activeServers.mapNotNull { it.url.trim().toHttpUrlOrNull() }
    })

    private val configured = client.newBuilder().followRedirects(false).build()
    private val external = configured.newBuilder()
        .proxy(Proxy.NO_PROXY)
        .dns(object : Dns {
            override fun lookup(hostname: String): List<InetAddress> =
                client.dns.lookup(hostname).filter(::publicAddress).ifEmpty {
                    throw UnknownHostException("Non-public lossless destination")
                }
        })
        .addInterceptor { chain ->
            val url = chain.request().url
            if (!url.isHttps || url.port != 443 || url.host.contains(':') ||
                url.host.all { it.isDigit() || it == '.' } || chain.request().header("X-LW-Sign") != null
            ) throw IOException("Unsafe lossless destination")
            chain.proceed(chain.request())
        }.build()

    override fun newCall(request: Request): Call {
        val url = request.url
        if (url.username.isNotEmpty() || url.password.isNotEmpty()) throw IOException("Invalid media URL")
        val approved = origins().any { it.scheme == url.scheme && it.host == url.host && it.port == url.port }
        return (if (approved) configured else external).newCall(request)
    }

    companion object {
        internal fun publicAddress(ip: InetAddress): Boolean {
            if (ip.isAnyLocalAddress || ip.isLoopbackAddress || ip.isLinkLocalAddress ||
                ip.isSiteLocalAddress || ip.isMulticastAddress) return false
            val bytes = ip.address.map { it.toInt() and 255 }
            if (bytes.size == 16) return bytes[0] in 32..63 && !(bytes[0] == 32 && bytes[1] == 2)
            return bytes[0] in 1..223 && !(bytes[0] == 100 && bytes[1] in 64..127) &&
                !(bytes[0] == 198 && bytes[1] in 18..19) && !(bytes[0] == 192 && bytes[1] == 0)
        }
    }
}

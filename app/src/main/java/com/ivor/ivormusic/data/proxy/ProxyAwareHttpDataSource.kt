package com.ivor.ivormusic.data.proxy

import android.net.Uri
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.HttpDataSource
import androidx.media3.datasource.TransferListener
import androidx.media3.datasource.okhttp.OkHttpDataSource
import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

/**
 * Media3's HTTP source, routed by Koda's proxy settings. Each [open] picks:
 *
 * - proxy off: [DefaultHttpDataSource], exactly as playback has always run;
 * - proxy on: [OkHttpDataSource] over Koda's proxied client.
 *
 * Android's `HttpURLConnection`, under [DefaultHttpDataSource], would follow
 * the process-wide selector too, but it looks every name up on this device
 * before handing a SOCKS proxy the address, which tells the local network
 * every host the music comes from. OkHttp hands SOCKS the name. Picking per
 * open, not per source, means a stream that is already playing switches at
 * its next request (googlevideo streams are read in bounded chunks), and no
 * connection made before the switch is reused after it.
 *
 * Request properties are kept here and given to whichever source opens, so a
 * caller that sets the User-Agent per request (ChunkedStreamDataSource) works
 * the same through either, and response headers are read without regard to
 * case, so its "Content-Range" lookup does too.
 */
@UnstableApi
class ProxyAwareHttpDataSource private constructor(
    private val config: Factory,
) : HttpDataSource {

    class Factory : HttpDataSource.Factory {
        internal var userAgent: String? = null
        internal var connectTimeoutMs = DefaultHttpDataSource.DEFAULT_CONNECT_TIMEOUT_MILLIS
        internal var readTimeoutMs = DefaultHttpDataSource.DEFAULT_READ_TIMEOUT_MILLIS
        internal var allowCrossProtocolRedirects = false
        internal val defaultRequestProperties = HashMap<String, String>()

        /** Built once per factory, sharing the proxied client's pool and routing. */
        internal val proxiedClient: OkHttpClient by lazy {
            KodaProxy.mediaClient.newBuilder()
                .connectTimeout(connectTimeoutMs.toLong(), TimeUnit.MILLISECONDS)
                .readTimeout(readTimeoutMs.toLong(), TimeUnit.MILLISECONDS)
                .followSslRedirects(allowCrossProtocolRedirects)
                .buildThroughProxy()
        }

        fun setUserAgent(userAgent: String?): Factory = apply { this.userAgent = userAgent }

        fun setConnectTimeoutMs(ms: Int): Factory = apply { connectTimeoutMs = ms }

        fun setReadTimeoutMs(ms: Int): Factory = apply { readTimeoutMs = ms }

        fun setAllowCrossProtocolRedirects(allow: Boolean): Factory = apply { allowCrossProtocolRedirects = allow }

        override fun setDefaultRequestProperties(defaultRequestProperties: Map<String, String>): Factory = apply {
            this.defaultRequestProperties.clear()
            this.defaultRequestProperties.putAll(defaultRequestProperties)
        }

        override fun createDataSource(): ProxyAwareHttpDataSource = ProxyAwareHttpDataSource(this)
    }

    private val requestProperties = LinkedHashMap<String, String>()
    private val listeners = ArrayList<TransferListener>()
    private var direct: DefaultHttpDataSource? = null
    private var proxied: OkHttpDataSource? = null
    private var current: HttpDataSource? = null

    private fun directSource(): DefaultHttpDataSource = direct ?: DefaultHttpDataSource.Factory()
        .setUserAgent(config.userAgent)
        .setConnectTimeoutMs(config.connectTimeoutMs)
        .setReadTimeoutMs(config.readTimeoutMs)
        .setAllowCrossProtocolRedirects(config.allowCrossProtocolRedirects)
        .setDefaultRequestProperties(config.defaultRequestProperties)
        .createDataSource()
        .also { source ->
            listeners.forEach(source::addTransferListener)
            direct = source
        }

    private fun proxiedSource(): OkHttpDataSource = proxied ?: OkHttpDataSource.Factory(config.proxiedClient)
        .setUserAgent(config.userAgent)
        .setDefaultRequestProperties(config.defaultRequestProperties)
        .createDataSource()
        .also { source ->
            listeners.forEach(source::addTransferListener)
            proxied = source
        }

    override fun addTransferListener(transferListener: TransferListener) {
        listeners += transferListener
        direct?.addTransferListener(transferListener)
        proxied?.addTransferListener(transferListener)
    }

    override fun open(dataSpec: DataSpec): Long {
        val source: HttpDataSource = if (KodaProxy.isActive) proxiedSource() else directSource()
        source.clearAllRequestProperties()
        requestProperties.forEach { (name, value) -> source.setRequestProperty(name, value) }
        current = source
        return source.open(dataSpec)
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int =
        current?.read(buffer, offset, length)
            ?: throw HttpDataSource.HttpDataSourceException(
                "Read before open",
                DataSpec(Uri.EMPTY),
                androidx.media3.common.PlaybackException.ERROR_CODE_IO_UNSPECIFIED,
                HttpDataSource.HttpDataSourceException.TYPE_READ
            )

    override fun getUri(): Uri? = current?.uri

    /**
     * Looked up without regard to case, whichever source answered: OkHttp
     * lower-cases header names and `HttpURLConnection` keeps the server's, and
     * callers ask for "Content-Range".
     */
    override fun getResponseHeaders(): Map<String, List<String>> {
        val headers = current?.responseHeaders ?: return emptyMap()
        val out = java.util.TreeMap<String, List<String>>(String.CASE_INSENSITIVE_ORDER)
        for ((name, values) in headers) {
            @Suppress("SENSELESS_COMPARISON")
            if (name == null) continue
            out[name] = (out[name].orEmpty()) + values
        }
        return out
    }

    override fun getResponseCode(): Int = current?.responseCode ?: -1

    override fun close() {
        current?.close()
    }

    override fun setRequestProperty(name: String, value: String) {
        requestProperties[name] = value
    }

    override fun clearRequestProperty(name: String) {
        requestProperties.remove(name)
    }

    override fun clearAllRequestProperties() {
        requestProperties.clear()
    }
}

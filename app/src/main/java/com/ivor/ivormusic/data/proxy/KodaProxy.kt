package com.ivor.ivormusic.data.proxy

import android.content.Context
import android.os.Handler
import android.os.Looper
import com.ivor.ivormusic.util.KLog
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import okhttp3.ConnectionPool
import okhttp3.Credentials
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.Route
import java.io.IOException
import java.net.InetSocketAddress
import java.net.PasswordAuthentication
import java.net.Proxy
import java.net.ProxySelector
import java.util.WeakHashMap
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * Koda's proxy: the one place that decides where every connection goes.
 *
 * Installed from `IvorMusicApplication.attachBaseContext`, before any content
 * provider or OkHttp client exists, as the process-wide [ProxySelector] and
 * [java.net.Authenticator]. Every OkHttp client copies the default selector
 * when its builder is made, so after that nothing can be built that misses it;
 * [buildThroughProxy] adds what the platform cannot (HTTP proxy sign-in, and
 * retiring connections opened under older settings). Media3 playback, images,
 * the notification artwork and the sign-in page are routed in their own
 * places, each pointing here.
 *
 * This is shared transport, like the OkHttp pool, not repository state: a
 * proxy is a property of the process's connections, so there can only be one.
 *
 * The settings live in two files, both kept out of backups. The list, the
 * switch and the fallback are plain preferences, read synchronously at
 * startup so the very first connection already goes the right way. User names
 * and passwords sit in an encrypted file read off the main thread; a proxy
 * that needs them waits for that read before it signs in.
 */
object KodaProxy {
    private const val TAG = "KodaProxy"

    private const val PREFS = "koda_proxy"
    private const val SECRETS = "koda_proxy_credentials"
    private const val KEY_CONFIG = "config"

    @Volatile
    private var routing: ProxyRouting = ProxyRouting.OFF

    private val _config = MutableStateFlow(ProxyConfig())

    /** The settings as they apply right now, credentials included once read. */
    val config: StateFlow<ProxyConfig> = _config.asStateFlow()

    /** Counts route changes. Each one retires the connections opened before it. */
    private val _generation = MutableStateFlow(0)
    val generation: StateFlow<Int> = _generation.asStateFlow()

    @Volatile
    private var appContext: Context? = null

    @Volatile
    private var installed = false

    private val secretsRead = CountDownLatch(1)

    /**
     * The proxy being tested on this thread, with the sign-in typed for it
     * (null when none was typed). Kept per thread so a test never lends draft
     * credentials to the app's live connections, and two tests of the same
     * address can't trade sign-ins. OkHttp's execute() connects on the
     * calling thread, and Java's SOCKS client asks the authenticator there.
     */
    private class Trial(val key: String, val credentials: Pair<String, String>?)

    private val trial = ThreadLocal<Trial?>()

    private val pools = WeakHashMap<ConnectionPool, Unit>()
    private val dispatchers = WeakHashMap<okhttp3.Dispatcher, Unit>()
    private val routeListeners = java.util.concurrent.CopyOnWriteArrayList<() -> Unit>()
    private val worker = Executors.newSingleThreadExecutor { r -> Thread(r, "KodaProxy").apply { isDaemon = true } }
    private val main by lazy { Handler(Looper.getMainLooper()) }

    /** The selector every client asks. Answers "direct" until [install] has read the settings. */
    val selector: ProxySelector by lazy {
        KodaProxySelector(
            routing = { routing },
            system = { systemSelector ?: ProxySelector.getDefault()?.takeUnless { it is KodaProxySelector } },
        )
    }

    @Volatile
    private var systemSelector: ProxySelector? = null

    /** Whether traffic goes through a proxy right now. */
    val isActive: Boolean get() = routing.config.enabled

    /** The routing in force, for code that routes by hand (the sign-in page). */
    fun currentRouting(): ProxyRouting = routing

    fun install(context: Context) {
        synchronized(this) {
            if (installed) return
            installed = true
            appContext = context.applicationContext ?: context
            systemSelector = ProxySelector.getDefault()?.takeUnless { it is KodaProxySelector }
        }
        val ctx = appContext ?: context
        val stored = try {
            readPlain(ctx)
        } catch (e: Exception) {
            KLog.e(TAG, "Proxy settings unreadable; blocking until reconfigured")
            ProxyConfig(enabled = true)
        }
        _config.value = stored
        routing = ProxyRouting(stored)
        ProxySelector.setDefault(selector)
        java.net.Authenticator.setDefault(SocksAuthenticator)
        KLog.i(TAG, "Installed: $stored")
        worker.execute {
            try {
                val secrets = readSecrets(ctx, stored)
                if (secrets.isNotEmpty()) synchronized(this) {
                    // Fills in only what is missing: an edit made meanwhile carries its own.
                    val merged = fillCredentials(_config.value, secrets)
                    _config.value = merged
                    routing = ProxyRouting(merged)
                }
            } catch (e: Exception) {
                KLog.e(TAG, "Proxy credentials unreadable", e)
            } finally {
                secretsRead.countDown()
            }
        }
    }

    /**
     * Saves and applies new settings. A change to where traffic goes closes
     * idle connections, ends calls under way when a proxy is now in force,
     * retires busy connections before their next request and tells the
     * listeners (the stream caches, whose addresses are tied to the IP that
     * asked for them).
     */
    fun update(context: Context, transform: (ProxyConfig) -> ProxyConfig): ProxyConfig {
        awaitSecrets()
        val (before, after) = synchronized(this) {
            val old = _config.value
            val next = sanitize(transform(old))
            writePlain(context, next)
            writeSecrets(context, old, next)
            _config.value = next
            routing = ProxyRouting(next)
            old to next
        }
        if (before.routeKey() != after.routeKey()) routeChanged(after)
        return after
    }

    /** Waits for the encrypted credentials, at most a few seconds. Never on the main thread. */
    fun awaitSecrets() {
        if (Looper.myLooper() == Looper.getMainLooper()) return
        try {
            secretsRead.await(5, TimeUnit.SECONDS)
        } catch (_: InterruptedException) {
            Thread.currentThread().interrupt()
        }
    }

    /** Runs [listener] on the main thread after every change of route. */
    fun addRouteListener(listener: () -> Unit) {
        routeListeners += listener
    }

    fun removeRouteListener(listener: () -> Unit) {
        routeListeners -= listener
    }

    private fun routeChanged(now: ProxyConfig) {
        _generation.value = _generation.value + 1
        KLog.i(TAG, "Route changed: $now")
        val proxied = ProxyRouting(now).proxy != null
        worker.execute {
            // With a proxy now in force, requests already under way end too:
            // a download or an open stream would otherwise finish on the
            // route it started on. Callers see a failed request and retry,
            // which takes the new route. Turning the proxy off ends nothing.
            if (proxied) {
                val running = synchronized(pools) { dispatchers.keys.toList() }
                running.forEach { d -> runCatching { d.cancelAll() } }
            }
            val snapshot = synchronized(pools) { pools.keys.toList() }
            snapshot.forEach { pool -> runCatching { pool.evictAll() } }
        }
        main.post { routeListeners.forEach { l -> runCatching { l() } } }
    }

    // ------------------------------------------------------------------ OkHttp

    /**
     * Remembers [client]'s pool and dispatcher, so a change of route can close
     * its idle connections and end the calls it has under way.
     */
    internal fun track(client: OkHttpClient) {
        synchronized(pools) {
            pools[client.connectionPool] = Unit
            dispatchers[client.dispatcher] = Unit
        }
    }

    /**
     * Signs in to an HTTP proxy, up front on the CONNECT that opens a tunnel
     * (OkHttp asks with a made-up 407 marked "OkHttp-Preemptive") and again on
     * a real 407, once: a second 407 with the same credentials is a refusal.
     */
    val httpProxyAuthenticator: okhttp3.Authenticator = object : okhttp3.Authenticator {
        override fun authenticate(route: Route?, response: Response): Request? {
            // Only CONNECT authenticates an HTTPS tunnel. A 407 inside
            // that tunnel comes from the origin, never from the proxy.
            if (response.request.isHttps && response.request.method != "CONNECT") return null
            val proxy = route?.proxy ?: return null
            if (proxy.type() != Proxy.Type.HTTP) return null
            val address = proxy.address() as? InetSocketAddress ?: return null
            val (user, pass) = credentialsFor(address.hostString, address.port) ?: return null
            val credential = Credentials.basic(user, pass, Charsets.UTF_8)
            if (response.request.header("Proxy-Authorization") == credential) return null
            return response.request.newBuilder().header("Proxy-Authorization", credential).build()
        }
    }

    /**
     * Retires a pooled connection opened under older settings before it can
     * carry a request: an HTTP/2 connection busy when the route changed stays
     * in the pool, and would otherwise keep going the old way. Closing its
     * socket and failing explicitly keeps headers off the stale route.
     */
    internal object RouteGuard : Interceptor {
        override fun intercept(chain: Interceptor.Chain): Response {
            val connection = chain.connection() ?: return chain.proceed(chain.request())
            val request = chain.request()
            val proxy = connection.route().proxy
            if (!routing.permits(request.url.host, proxy)) {
                runCatching { connection.socket().close() }
                throw IOException("Proxy route changed")
            }
            // OkHttp can retain custom headers across redirects and retries.
            if (request.header("Proxy-Authorization") != null &&
                (request.isHttps || proxy.type() != Proxy.Type.HTTP)
            ) throw IOException("Proxy credentials outside HTTP proxy request")
            val response = chain.proceed(request)
            val target = if (response.isRedirect) {
                response.header("Location")?.let(request.url::resolve)
            } else null
            if (target != null && !safeRedirect(request, target, routing)) {
                response.close()
                throw IOException("Unsafe redirect")
            }
            return response
        }
    }

    internal fun safeRedirect(request: Request, target: okhttp3.HttpUrl, routes: ProxyRouting): Boolean {
        val from = request.url
        if (from.isHttps && !target.isHttps) return false
        if (target.username.isNotEmpty() || target.password.isNotEmpty()) return false
        if (from.host == target.host && from.port == target.port && from.scheme == target.scheme) return true
        if (request.header("Cookie") != null || request.header("Authorization") != null ||
            request.header("Proxy-Authorization") != null || request.header("X-LW-Sign") != null
        ) return false
        if (!ProxyAddress.isLocal(from.host) && ProxyAddress.isLocal(target.host)) return false
        val viaProxy = routes.routeFor(from.host)?.firstOrNull()?.type()
        return viaProxy == null || viaProxy == Proxy.Type.DIRECT ||
            routes.routeFor(target.host)?.firstOrNull()?.type() == viaProxy
    }

    /**
     * Refuses DNS lookups that would go around the proxy. OkHttp skips the
     * proxy selector for an address [java.net.URI] can't parse (a host name
     * with an underscore, for one) and connects directly; with this, such a
     * request fails instead of looking the name up on the local network.
     */
    internal val guardedDns = GuardedDns({ routing }, okhttp3.Dns.SYSTEM)

    internal class GuardedDns(
        private val current: () -> ProxyRouting,
        private val resolver: okhttp3.Dns,
    ) : okhttp3.Dns {
        override fun lookup(hostname: String): List<java.net.InetAddress> {
            if (!current().mayResolveLocally(hostname)) {
                throw java.net.UnknownHostException("Destination requires proxy DNS")
            }
            return resolver.lookup(hostname)
        }
    }

    // ------------------------------------------------------------ Credentials

    /**
     * The user name and password for the proxy at [host]:[port]: the active
     * one, or one being tested. Null for any other address, so a server that
     * merely asks never receives them.
     */
    internal fun credentialsFor(host: String?, port: Int): Pair<String, String>? {
        val h = host?.let { ProxyAddress.normalizeHost(it) } ?: return null
        trial.get()?.takeIf { it.key == "$h:$port" }?.let { return it.credentials }
        awaitSecrets()
        val entry = routing.active ?: return null
        if (entry.port != port || ProxyAddress.normalizeHost(entry.host) != h) return null
        if (!entry.hasCredentials) return null
        return entry.username to entry.password
    }

    /**
     * Offers [entry]'s credentials, or none if it has none, to its own address
     * on this thread while [block] runs.
     */
    internal fun <T> withTrialCredentials(entry: ProxyEntry, block: () -> T): T {
        val key = "${ProxyAddress.normalizeHost(entry.host)}:${entry.port}"
        val previous = trial.get()
        trial.set(Trial(key, if (entry.hasCredentials) entry.username to entry.password else null))
        try {
            return block()
        } finally {
            trial.set(previous)
        }
    }

    /**
     * SOCKS5 sign-in. Java's SOCKS client asks the default authenticator with
     * the protocol "SOCKS5"; HTTP proxy sign-in in `HttpURLConnection` asks
     * with a PROXY requestor. Anything else (a web server's own password
     * prompt) gets nothing.
     */
    private object SocksAuthenticator : java.net.Authenticator() {
        override fun getPasswordAuthentication(): PasswordAuthentication? {
            val isProxy = requestingProtocol?.startsWith("SOCKS", ignoreCase = true) == true ||
                requestorType == RequestorType.PROXY
            if (!isProxy) return null
            val (user, pass) = credentialsFor(requestingHost, requestingPort)
                ?: requestingSite?.hostAddress?.let { credentialsFor(it, requestingPort) }
                ?: return null
            return PasswordAuthentication(user, pass.toCharArray())
        }
    }

    // ----------------------------------------------------------------- Storage

    private fun sanitize(config: ProxyConfig): ProxyConfig {
        val entries = config.entries.take(ProxyEntry.MAX_ENTRIES).map {
            it.copy(host = ProxyAddress.normalizeHost(it.host), name = it.name.trim())
        }
        val activeId = config.activeId?.takeIf { id -> entries.any { it.id == id } }
            ?: entries.firstOrNull()?.id
        return config.copy(
            entries = entries,
            activeId = activeId,
            enabled = config.enabled && activeId != null,
            bypass = config.bypass.mapNotNull { ProxyAddress.normalizeBypassRule(it) }.distinct(),
        )
    }

    private fun readPlain(context: Context): ProxyConfig {
        val json = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_CONFIG, null)
            ?: return ProxyConfig()
        return ProxyStoreJson.decode(json)
    }

    private fun writePlain(context: Context, config: ProxyConfig) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(KEY_CONFIG, ProxyStoreJson.encode(config))
            .commit()
    }

    @Volatile
    private var secretsHandle: android.content.SharedPreferences? = null

    private fun secrets(context: Context): android.content.SharedPreferences =
        secretsHandle ?: synchronized(this) {
            secretsHandle ?: openSecrets(context.applicationContext ?: context).also { secretsHandle = it }
        }

    private fun readSecrets(context: Context, config: ProxyConfig): Map<String, Pair<String, String>> {
        // No proxy with a sign-in: no keystore round trip and no empty encrypted file.
        if (config.entries.none { it.hasCredentials } && secretsHandle == null &&
            !java.io.File((context.applicationContext ?: context).dataDir, "shared_prefs/$SECRETS.xml").exists()
        ) {
            return emptyMap()
        }
        val prefs = secrets(context)
        return config.entries.mapNotNull { entry ->
            val raw = prefs.getString(entry.id, null) ?: return@mapNotNull null
            ProxyStoreJson.decodeSecret(raw)?.let { entry.id to it }
        }.toMap()
    }

    private fun writeSecrets(context: Context, old: ProxyConfig, next: ProxyConfig) {
        val changed = next.entries.filter { e ->
            val before = old.entry(e.id)
            before == null || before.username != e.username || before.password != e.password
        }
        val removed = old.entries.filter { o -> next.entries.none { it.id == o.id } && o.hasCredentials }
        if (changed.none { it.hasCredentials } && removed.isEmpty() &&
            changed.none { old.entry(it.id)?.hasCredentials == true }
        ) return
        val editor = secrets(context).edit()
        changed.forEach { e ->
            if (e.hasCredentials) editor.putString(e.id, ProxyStoreJson.encodeSecret(e.username, e.password))
            else editor.remove(e.id)
        }
        removed.forEach { editor.remove(it.id) }
        editor.commit()
    }

    private fun fillCredentials(config: ProxyConfig, secrets: Map<String, Pair<String, String>>): ProxyConfig =
        config.copy(entries = config.entries.map { e ->
            if (e.hasCredentials) e
            else secrets[e.id]?.let { (u, p) -> e.copy(username = u, password = p) } ?: e
        })

    @Suppress("DEPRECATION")
    private fun buildSecrets(context: Context): android.content.SharedPreferences =
        androidx.security.crypto.EncryptedSharedPreferences.create(
            context, SECRETS,
            androidx.security.crypto.MasterKey.Builder(context)
                .setKeyScheme(androidx.security.crypto.MasterKey.KeyScheme.AES256_GCM).build(),
            androidx.security.crypto.EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            androidx.security.crypto.EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )

    /**
     * The lossless store's recovery: an unreadable file is dropped and
     * rebuilt, never the shared master key. If even that fails, credentials
     * last only as long as the process, and a proxy needing them refuses
     * Koda after a restart rather than Koda going around it.
     */
    private fun openSecrets(context: Context): android.content.SharedPreferences = try {
        buildSecrets(context)
    } catch (e: Exception) {
        KLog.e(TAG, "Encrypted proxy credentials unreadable, resetting", e)
        try {
            context.deleteSharedPreferences(SECRETS)
            buildSecrets(context)
        } catch (retry: Exception) {
            KLog.e(TAG, "Encrypted proxy credentials unavailable; keeping them in memory", retry)
            com.ivor.ivormusic.data.VolatileSharedPreferences()
        }
    }
}

/**
 * Builds the client with Koda's proxy routing: the shared selector (OkHttp
 * would copy it anyway), HTTP proxy sign-in, and the guard that retires
 * connections opened under older settings. Every OkHttp client in the app is
 * built this way; a client derived with `newBuilder()` keeps all three.
 */
fun OkHttpClient.Builder.buildThroughProxy(): OkHttpClient {
    proxySelector(KodaProxy.selector)
    proxyAuthenticator(KodaProxy.httpProxyAuthenticator)
    // NetworkPolicy composes GuardedDns with family filtering. Keep that resolver.
    if (networkInterceptors().none { it === KodaProxy.RouteGuard }) addNetworkInterceptor(KodaProxy.RouteGuard)
    return build().also { KodaProxy.track(it) }
}

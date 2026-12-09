package com.ivor.ivormusic.data.lossless

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.ivor.ivormusic.data.VolatileSharedPreferences
import com.ivor.ivormusic.util.KLog

/**
 * How hard to ask the lossless server for quality. The ids are stored, so they
 * are frozen; [apiValue] is the server's own name for the tier.
 */
enum class LosslessQuality(val id: String, val apiValue: String) {
    /** Up to 24-bit / 192 kHz where the server has it, CD quality otherwise. */
    HI_RES("hi_res", "hi_res_lossless"),

    /** 16-bit / 44.1 kHz: a third of the size, and what most ears and earbuds take. */
    CD("cd", "lossless");

    companion object {
        fun fromId(id: String?): LosslessQuality = entries.firstOrNull { it.id == id } ?: HI_RES
    }
}

/**
 * Everything about the listener's lossless servers, read as one snapshot.
 *
 * Koda has no server built in. Each server's address (which carries its token,
 * as `https://host/a/TOKEN/`), optional signing secret and name are typed in by
 * the listener under Settings > Advanced > Lossless audio, and [servers] is in
 * the order they ranked them: a lookup asks from the top ([lookupOrder]).
 */
data class LosslessConfig(
    val servers: List<LosslessServer> = emptyList(),
    val lookupOrder: LosslessLookupOrder = LosslessLookupOrder.IN_ORDER,
    /** Play songs from the server instead of YouTube while online. */
    val streaming: Boolean = false,
    /** Only on unmetered networks: a hi-res stream is 3-10 MB a minute. */
    val streamingUnmeteredOnly: Boolean = true,
    val streamingQuality: LosslessQuality = LosslessQuality.HI_RES,
    /** Offer "Lossless" in the download sheets. */
    val downloads: Boolean = false,
    /** The download sheets open on Lossless rather than the AAC default. */
    val downloadByDefault: Boolean = false,
    val downloadQuality: LosslessQuality = LosslessQuality.HI_RES,
    /** A song the server does not have is saved from YouTube instead of failing. */
    val downloadFallback: Boolean = true,
    /** Keep played lossless songs on the device so they are never fetched twice. */
    val cacheEnabled: Boolean = true,
    val cacheSize: LosslessCacheSize = LosslessCacheSize.DEFAULT,
) {
    /** The servers a lookup asks, top first: switched on, with an address Koda can call. */
    val activeServers: List<LosslessServer> get() = servers.filter { it.isUsable }

    /** At least one server is switched on; everything else here waits for that. */
    val isConfigured: Boolean get() = activeServers.isNotEmpty()

    /** The server asked first, for a summary that names one. */
    val primaryServer: LosslessServer? get() = activeServers.firstOrNull()

    fun server(id: String?): LosslessServer? = id?.let { wanted -> servers.firstOrNull { it.id == wanted } }

    /**
     * Changes whenever a server that is asked changes its address or secret,
     * is switched on or off, added, removed or moved. Whatever was learnt from
     * the servers - addresses they handed out, songs they lacked, a refusal -
     * belongs to one fingerprint and is forgotten when it changes, so fixing a
     * wrong secret, or ranking another server first, applies to the next song
     * rather than minutes later.
     */
    val fingerprint: String
        get() = java.security.MessageDigest.getInstance("SHA-256")
            .digest(
                activeServers.joinToString("\u0000") { "${it.id}\n${it.url.trim()}\n${it.secret.trim()}" }
                    .plus("\u0000${lookupOrder.id}")
                    .toByteArray(Charsets.UTF_8)
            )
            .take(8)
            .joinToString("") { "%02x".format(it.toInt() and 0xff) }
    val streamsLossless: Boolean get() = isConfigured && streaming
    val offersDownloads: Boolean get() = isConfigured && downloads
}

/**
 * The lossless server's settings, kept in their own encrypted store.
 *
 * Encrypted because the address carries an access token and the secret signs
 * every request; separate from `ThemePreferences` so neither ever rides along
 * in a backup file (BackupRepository copies an allowlist, and this file is
 * deliberately not on it). Every read is fresh: Settings writes here while
 * MusicService and the download sheets hold no copy of their own.
 *
 * The first open is a keystore round trip, so call from a background thread.
 */
object LosslessSettings {
    private const val TAG = "LosslessSettings"
    private const val PREFS = "koda_lossless_server"

    /** The one server of the builds before the list; read once, moved into [KEY_SERVERS], removed. */
    private const val KEY_LEGACY_URL = "server_url"
    private const val KEY_LEGACY_SECRET = "server_secret"
    private const val KEY_SERVERS = "servers"
    private const val KEY_LOOKUP_ORDER = "lookup_order"
    private const val KEY_STREAMING = "streaming"
    private const val KEY_STREAMING_UNMETERED = "streaming_unmetered_only"
    private const val KEY_STREAMING_QUALITY = "streaming_quality"
    private const val KEY_DOWNLOADS = "downloads"
    private const val KEY_DOWNLOAD_DEFAULT = "download_by_default"
    private const val KEY_DOWNLOAD_QUALITY = "download_quality"
    private const val KEY_DOWNLOAD_FALLBACK = "download_fallback"
    private const val KEY_CACHE_ENABLED = "cache_enabled"
    private const val KEY_CACHE_SIZE = "cache_size"

    @Volatile
    private var handle: SharedPreferences? = null

    private fun prefs(context: Context): SharedPreferences =
        handle ?: synchronized(this) {
            handle ?: open(context.applicationContext).also { handle = it }
        }

    fun read(context: Context): LosslessConfig {
        // Every song resolution asks; someone who never set up a server should
        // not pay a keystore round trip, or get an empty encrypted file, for it.
        if (handle == null &&
            !java.io.File(context.applicationContext.dataDir, "shared_prefs/$PREFS.xml").exists()
        ) {
            return LosslessConfig()
        }
        val p = prefs(context)
        migrateLegacy(p)
        return LosslessConfig(
            servers = LosslessServer.listFromJson(p.getString(KEY_SERVERS, null)),
            lookupOrder = LosslessLookupOrder.fromId(p.getString(KEY_LOOKUP_ORDER, null)),
            streaming = p.getBoolean(KEY_STREAMING, false),
            streamingUnmeteredOnly = p.getBoolean(KEY_STREAMING_UNMETERED, true),
            streamingQuality = LosslessQuality.fromId(p.getString(KEY_STREAMING_QUALITY, null)),
            downloads = p.getBoolean(KEY_DOWNLOADS, false),
            downloadByDefault = p.getBoolean(KEY_DOWNLOAD_DEFAULT, false),
            downloadQuality = LosslessQuality.fromId(p.getString(KEY_DOWNLOAD_QUALITY, null)),
            downloadFallback = p.getBoolean(KEY_DOWNLOAD_FALLBACK, true),
            cacheEnabled = p.getBoolean(KEY_CACHE_ENABLED, true),
            cacheSize = LosslessCacheSize.fromId(p.getString(KEY_CACHE_SIZE, null)),
        )
    }

    fun write(context: Context, config: LosslessConfig) {
        prefs(context).edit()
            .putString(KEY_SERVERS, LosslessServer.listToJson(config.servers.take(LosslessServer.MAX_SERVERS)))
            .putString(KEY_LOOKUP_ORDER, config.lookupOrder.id)
            .remove(KEY_LEGACY_URL)
            .remove(KEY_LEGACY_SECRET)
            .putBoolean(KEY_STREAMING, config.streaming)
            .putBoolean(KEY_STREAMING_UNMETERED, config.streamingUnmeteredOnly)
            .putString(KEY_STREAMING_QUALITY, config.streamingQuality.id)
            .putBoolean(KEY_DOWNLOADS, config.downloads)
            .putBoolean(KEY_DOWNLOAD_DEFAULT, config.downloadByDefault)
            .putString(KEY_DOWNLOAD_QUALITY, config.downloadQuality.id)
            .putBoolean(KEY_DOWNLOAD_FALLBACK, config.downloadFallback)
            .putBoolean(KEY_CACHE_ENABLED, config.cacheEnabled)
            .putString(KEY_CACHE_SIZE, config.cacheSize.id)
            .apply()
    }

    fun update(context: Context, transform: (LosslessConfig) -> LosslessConfig): LosslessConfig =
        synchronized(this) {
            transform(read(context)).also { write(context, it) }
        }

    /** Forget every server and turn everything that needed one off. */
    fun forget(context: Context) {
        prefs(context).edit().clear().apply()
    }

    /**
     * A build before the list kept one bare address and secret. The first read
     * after updating makes it the list's only entry, so nobody sets their
     * server up again; written with `commit` under the lock, so two readers
     * racing cannot each mint it with a different id.
     */
    private fun migrateLegacy(p: SharedPreferences) {
        if (p.contains(KEY_SERVERS) || !p.contains(KEY_LEGACY_URL)) return
        synchronized(this) {
            if (p.contains(KEY_SERVERS) || !p.contains(KEY_LEGACY_URL)) return
            val server = LosslessServer.fromLegacy(
                p.getString(KEY_LEGACY_URL, null),
                p.getString(KEY_LEGACY_SECRET, null)
            )
            p.edit()
                .putString(KEY_SERVERS, LosslessServer.listToJson(listOfNotNull(server)))
                .remove(KEY_LEGACY_URL)
                .remove(KEY_LEGACY_SECRET)
                .commit()
            KLog.i(TAG, "Moved the lossless server into the server list")
        }
    }

    @Suppress("DEPRECATION")
    private fun build(context: Context): SharedPreferences =
        EncryptedSharedPreferences.create(
            context, PREFS,
            MasterKey.Builder(context).setKeyScheme(MasterKey.KeyScheme.AES256_GCM).build(),
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )

    /**
     * Last.fm's recovery: an unreadable file is dropped and rebuilt, never the
     * master key, which the YouTube session store shares. If even that fails
     * the server is forgotten for this process rather than taking it down.
     */
    private fun open(context: Context): SharedPreferences = try {
        build(context)
    } catch (e: kotlinx.coroutines.CancellationException) {
        throw e
    } catch (e: Exception) {
        KLog.e(TAG, "Encrypted lossless store unreadable, resetting", e)
        try {
            context.deleteSharedPreferences(PREFS)
            build(context)
        } catch (retry: kotlinx.coroutines.CancellationException) {
            throw retry
        } catch (retry: Exception) {
            KLog.e(TAG, "Encrypted lossless store unavailable; using volatile store", retry)
            VolatileSharedPreferences()
        }
    }
}

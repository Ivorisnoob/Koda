package com.ivor.ivormusic.data

import com.ivor.ivormusic.util.KLog
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive

import android.content.Context
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.TransferListener
import androidx.media3.datasource.cache.Cache
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.CacheEvictor
import androidx.media3.datasource.cache.CacheSpan
import androidx.media3.datasource.cache.CacheWriter
import androidx.media3.datasource.cache.ContentMetadata
import androidx.media3.datasource.cache.ContentMetadataMutations
import androidx.media3.datasource.cache.SimpleCache
import coil3.disk.directory
import coil3.imageLoader
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.io.File
import java.util.TreeSet

/**
 * Process-owned playback caches.
 *
 * Music uses the user's size-bounded LRU because complete songs become the
 * Ready offline library. Video uses a separate transient cache with no
 * configured byte ceiling: a high-bitrate 4K stream must not evict music or
 * stop caching halfway through merely because the music limit is 2 GB. How
 * long a video stays once every video surface has closed, and how much room
 * videos may take, are the listener's ([CacheChoices]); five minutes and no
 * limit unless they say otherwise.
 */
@UnstableApi
object CacheManager {

    private const val TAG = "CacheManager"
    private const val CACHE_DIR_NAME = "ivor_music_cache"
    private const val VIDEO_CACHE_DIR_NAME = "ivor_video_playback_cache"
    // Not Coil 2's "image_cache": Coil 3 throws on the metadata Coil 2 wrote
    // there, so every picture already cached would fail to load.
    private const val PICTURE_CACHE_DIR_NAME = "image_cache_v3"
    private const val OLD_PICTURE_CACHE_DIR_NAME = "image_cache"
    private const val COVER_CACHE_DIR_NAME = "motion-artwork-media"
    private const val VIDEO_CACHE_IDLE_CLEAR_MS = 5 * 60 * 1000L
    private const val START_TIDY_DELAY_MS = 8_000L

    /** An AutoMix fade is still reading the outgoing song when the next one takes over. */
    private const val SWEEP_DELAY_MS = 3_000L

    // Default 512MB cache
    const val DEFAULT_CACHE_SIZE_MB = 512L
    const val MIN_CACHE_SIZE_MB = 256L

    /**
     * The ceiling the settings slider offers. 10 GB is far more than a music
     * cache normally needs, which is exactly why the slider warns rather than
     * refuses past a few gigabytes: someone with a large card and a long
     * commute is entitled to keep their whole rotation offline-ready, and
     * someone on a 32 GB phone should be told what they are about to spend.
     */
    const val MAX_CACHE_SIZE_MB = 10240L // 10GB

    /** Past this the settings page states the cost out loud. */
    const val LARGE_CACHE_WARNING_MB = 4096L // 4GB

    private var simpleCache: SimpleCache? = null
    private var databaseProvider: StandaloneDatabaseProvider? = null
    private var evictor: WholeFileEvictor? = null
    @Volatile private var maxCacheSizeBytes: Long = DEFAULT_CACHE_SIZE_MB * 1024 * 1024

    private val _currentCacheSizeBytes = MutableStateFlow(0L)
    val currentCacheSizeBytes: StateFlow<Long> = _currentCacheSizeBytes.asStateFlow()

    private var cacheDir: File? = null

    private var videoCache: SimpleCache? = null
    private var videoDatabaseProvider: StandaloneDatabaseProvider? = null
    private var videoCacheDir: File? = null
    private val activeVideoOwners = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()
    private val cacheScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var videoCleanupJob: Job? = null
    private var videoEvictor: WholeFileEvictor? = null

    /** What the evictors go by; they run under a cache lock, no place to read preferences. */
    @Volatile private var choices = CacheChoices()
    @Volatile private var likedSongs: StateFlow<Set<String>>? = null

    /** The song playing, and with it the one before and those coming up. */
    @Volatile private var playingId: String? = null
    @Volatile private var nearbyIds: Set<String> = emptySet()
    private var sweepJob: Job? = null

    /** Content metadata: which recording a song's bytes are, its length, and that it is not to stay. */
    private const val META_STREAM = "koda_stream"
    private const val META_SECONDS = "koda_seconds"
    private const val META_PASSING = "koda_passing"
    private val settleLock = Any()

    private fun refreshChoices(context: Context): CacheChoices {
        if (likedSongs == null) {
            likedSongs = runCatching { LikedSongsRepository(context).likedSongIds }.getOrNull()
        }
        return CacheChoices.read(context).also { choices = it }
    }

    private fun liked(): Set<String> = likedSongs?.value.orEmpty()

    /**
     * Makes room by giving up whole files, least recently used first, against
     * a limit read live.
     *
     * Media3's own evictor drops the oldest piece whichever file it belongs
     * to. A song is stored in several, so filling up took the beginning off one
     * song after another, and what was left played nowhere and still took room.
     * Its limit is also fixed at construction, and rebuilding the cache under a
     * playing player is not possible.
     *
     * A file in use ([inUse], or touched in the last two minutes) is spared
     * while anything else can go. When it alone is over the limit - a mix
     * longer than the whole cache - its oldest pieces go, so it keeps playing.
     *
     * Media3 calls back holding the cache's monitor, and [trim] takes it, so
     * nothing here needs a lock of its own.
     */
    private class WholeFileEvictor(
        private val maxBytes: () -> Long,
        private val rank: (Cache, String) -> Int = { _, _ -> 0 },
        private val inUse: (String) -> Boolean = { false },
        private val onSize: (Long) -> Unit = {},
    ) : CacheEvictor {
        private val files = HashMap<String, TreeSet<CacheSpan>>()
        private var size = 0L
        private var loaded = false

        override fun requiresCacheSpanTouches(): Boolean = true

        /** Until every stored piece is reported, a file only looks smaller than it is. */
        override fun onCacheInitialized() {
            loaded = true
        }

        override fun onStartFile(cache: Cache, key: String, position: Long, length: Long) {
            if (length != C.LENGTH_UNSET.toLong()) makeRoom(cache, length)
        }

        override fun onSpanAdded(cache: Cache, span: CacheSpan) {
            files.getOrPut(span.key) { TreeSet(::compareSpans) }.add(span)
            size += span.length
            onSize(size)
            makeRoom(cache, 0)
        }

        override fun onSpanRemoved(cache: Cache, span: CacheSpan) {
            val spans = files[span.key] ?: return
            if (!spans.remove(span)) return
            if (spans.isEmpty()) files.remove(span.key)
            size -= span.length
            onSize(size)
        }

        override fun onSpanTouched(cache: Cache, oldSpan: CacheSpan, newSpan: CacheSpan) {
            onSpanRemoved(cache, oldSpan)
            onSpanAdded(cache, newSpan)
        }

        fun trim(cache: Cache) = synchronized(cache) { makeRoom(cache, 0) }

        private fun makeRoom(cache: Cache, needed: Long) {
            if (!loaded) return
            while (size + needed > maxBytes() && files.isNotEmpty()) {
                val recent = System.currentTimeMillis() - IN_USE_MS
                val victim = fileToEvict(
                    files.map { (key, spans) ->
                        val lastUsed = spans.last().lastTouchTimestamp
                        StoredFile(key, lastUsed, rank(cache, key), lastUsed > recent || inUse(key))
                    }
                )
                if (victim != null) {
                    files[victim.key].orEmpty().toList().forEach { drop(cache, it) }
                } else {
                    drop(cache, files.values.map { it.first() }.minWith(::compareSpans))
                }
            }
        }

        private fun drop(cache: Cache, span: CacheSpan) {
            runCatching { cache.removeSpan(span) }
            // A piece the cache no longer knew sends no removal back; forget it
            // here, or the loop above would ask for it forever.
            onSpanRemoved(cache, span)
        }

        private companion object {
            const val IN_USE_MS = 2 * 60 * 1000L

            fun compareSpans(lhs: CacheSpan, rhs: CacheSpan): Int {
                val byTouch = lhs.lastTouchTimestamp.compareTo(rhs.lastTouchTimestamp)
                return if (byTouch != 0) byTouch else lhs.compareTo(rhs)
            }
        }
    }

    /** Songs that are only passing through go first, liked ones last if that was asked for. */
    private fun newMusicEvictor() = WholeFileEvictor(
        maxBytes = { maxCacheSizeBytes },
        rank = { cache, key ->
            when {
                isPassing(cache, key) -> 0
                choices.likedLast && key in liked() -> 2
                else -> 1
            }
        },
        inUse = { it in nearbyIds },
        onSize = { _currentCacheSizeBytes.value = it },
    )

    /**
     * Initialize the cache. Call this once from Application or Service.
     */
    @Synchronized
    fun initialize(context: Context, maxSizeMb: Long = DEFAULT_CACHE_SIZE_MB) {
        if (simpleCache != null) {
            KLog.d(TAG, "Cache already initialized")
            setMaxCacheSize(context, maxSizeMb)
            return
        }

        maxCacheSizeBytes = maxSizeMb * 1024 * 1024
        refreshChoices(context)
        cacheDir = File(context.cacheDir, CACHE_DIR_NAME)

        databaseProvider = StandaloneDatabaseProvider(context)

        try {
            evictor = newMusicEvictor()
            simpleCache = SimpleCache(
                cacheDir!!,
                evictor!!,
                databaseProvider!!
            )
            KLog.d(TAG, "Cache initialized with max size: ${maxSizeMb}MB")
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            KLog.e(TAG, "Cache initialization failed, attempting recovery by clearing cache", e)
            // Cache is corrupted - delete and retry
            try {
                cacheDir?.deleteRecursively()
                cacheDir?.mkdirs()
                databaseProvider = StandaloneDatabaseProvider(context)
                evictor = newMusicEvictor()
                simpleCache = SimpleCache(
                    cacheDir!!,
                    evictor!!,
                    databaseProvider!!
                )
                KLog.d(TAG, "Cache recovery successful")
            } catch (e2: kotlinx.coroutines.CancellationException) {
                throw e2
            } catch (e2: Exception) {
                KLog.e(TAG, "Cache recovery failed - caching disabled", e2)
                simpleCache = null
                evictor = null
            }
        }

        simpleCache?.let { evictor?.trim(it) }
        updateCacheSize()
    }

    /**
     * Get the SimpleCache instance. Returns null if not initialized.
     */
    fun getCache(): SimpleCache? = simpleCache

    /**
     * Mark one player surface as using the transient video cache.
     *
     * Owners are names rather than a count so repeated play/open calls from a
     * single ViewModel cannot leak an acquisition. A new video cancels a
     * pending idle clear; closing the last surface starts the five-minute grace
     * period requested for quick reopen and swipe-back.
     */
    @Synchronized
    fun setVideoPlaybackActive(owner: String, active: Boolean) {
        if (active) {
            activeVideoOwners.add(owner)
            videoCleanupJob?.cancel()
            videoCleanupJob = null
        } else {
            activeVideoOwners.remove(owner)
            if (activeVideoOwners.isEmpty()) scheduleVideoCacheClear()
        }
    }

    @Synchronized
    private fun scheduleVideoCacheClear() {
        videoCleanupJob?.cancel()
        videoCleanupJob = cacheScope.launch {
            delay(VIDEO_CACHE_IDLE_CLEAR_MS)
            val shouldClear = synchronized(this@CacheManager) {
                activeVideoOwners.isEmpty()
            }
            if (shouldClear) expireVideos()
        }
    }

    /** Give up the videos and Shorts that have been left alone longer than they are to be kept. */
    @Synchronized
    private fun expireVideos() {
        val cache = videoCache ?: return
        val minutes = choices.videoKeepMinutes
        if (minutes <= CacheChoices.VIDEO_KEEP_SHORTEST) return clearVideoCache()
        val oldest = System.currentTimeMillis() - minutes * 60_000L
        runCatching {
            cache.keys.toList()
                .filter { key -> cache.getCachedSpans(key).all { it.lastTouchTimestamp < oldest } }
                .forEach(cache::removeResource)
        }.onFailure { KLog.w(TAG, "Could not clear old videos", it) }
    }

    /**
     * Clear the videos an earlier run left behind.
     *
     * [scar] The five minutes are counted by a coroutine, and Koda is usually
     * gone before they are up, so videos stayed on disk, without a limit and
     * without appearing anywhere, until another video was opened and closed.
     */
    fun tidyAtStart(context: Context) {
        val app = context.applicationContext
        cacheScope.launch {
            delay(START_TIDY_DELAY_MS)
            File(app.cacheDir, OLD_PICTURE_CACHE_DIR_NAME).deleteRecursively()
            val left = File(app.cacheDir, VIDEO_CACHE_DIR_NAME)
                .walkBottomUp().any { it.isFile && it.extension == "exo" }
            if (!left) return@launch
            synchronized(this@CacheManager) {
                initializeVideoCache(app)
                if (activeVideoOwners.isEmpty()) expireVideos()
            }
        }
    }

    /** Clear transient video bytes only. Music and permanent downloads stay. */
    @Synchronized
    fun clearVideoCache(shorts: Boolean? = null) {
        try {
            val cache = videoCache ?: return
            val keys = cache.keys.filter { shorts == null || isShortsCacheKey(it) == shorts }
            keys.forEach(cache::removeResource)
            KLog.d(TAG, "Transient video cache cleared: removed ${keys.size} items")
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            KLog.e(TAG, "Error clearing transient video cache", e)
        }
    }

    /**
     * One-time-compatible cleanup for builds that stored video in the music
     * LRU. Safe to call on every start; after migration the key scan is empty.
     */
    fun removeLegacyVideoEntries() {
        cacheScope.launch {
            try {
                val cache = simpleCache ?: return@launch
                val keys = cache.keys.filter(::isNonMusicPlaybackCacheKey)
                keys.forEach(cache::removeResource)
                if (keys.isNotEmpty()) {
                    updateCacheSize()
                    KLog.i(TAG, "Removed ${keys.size} legacy video entries from the music cache")
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                KLog.w(TAG, "Could not remove legacy video cache entries", e)
            }
        }
    }

    /**
     * Create a CacheDataSource.Factory for use with ExoPlayer.
     * If cache is unavailable or corrupted, returns null to fallback to non-cached playback.
     *
     * @param upstreamFactory Optional upstream data source factory. If provided, this is used
     *   for cache misses. Use DefaultDataSource.Factory to support all URI schemes (file://,
     *   content://, http(s)://). If null, defaults to HTTP-only factory.
     */
    fun createCacheDataSourceFactory(
        context: Context,
        upstreamFactory: DataSource.Factory? = null,
        writeEnabled: Boolean = true,
    ): CacheDataSource.Factory? {
        val cache = simpleCache ?: return null

        try {
            // Per-URL UA: googlevideo URLs are tagged with their issuing client
            // (?c=IOS, ?c=TVHTML5_SIMPLY_EMBEDDED, etc.) and YouTube 403s the
            // playback if our UA doesn't match. createPerClientHttpFactory()
            // inspects each request's URI and sets the right UA dynamically.
            val upstream = upstreamFactory ?: createPerClientHttpFactory(context)
            val app = context.applicationContext ?: context

            return CacheDataSource.Factory()
                .setCache(cache)
                .setUpstreamDataSourceFactory(upstream)
                // Progressive MediaItems supply a stable song/video key.
                // Adaptive manifests and their segments do not; namespace
                // their URI keys so Ready offline never mistakes one for a
                // song id while they still remain reusable in this session.
                // Asked before a byte is read or written, by everything that
                // goes through this cache, which makes it the one place to see
                // that a song's bytes are all from the same recording.
                .setCacheKeyFactory { dataSpec ->
                    dataSpec.key?.also { settleSong(app, cache, it, dataSpec.uri.toString()) }
                        ?: opaquePlaybackCacheKey(dataSpec.uri.toString())
                }
                .setFlags(
                    CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR
                )
                .apply { if (!writeEnabled) setCacheWriteDataSinkFactory(null) }
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            KLog.e(TAG, "Failed to create cache data source factory", e)
            return null
        }
    }

    /**
     * Before [songId] is read from or written to the cache for [url]: make sure
     * what is already stored is the same recording, and note whether the song
     * is to stay.
     *
     * [scar] The key is the song id alone, and one song has a different file
     * per quality. A beginning prepared on mobile data and the rest streamed on
     * Wi-Fi landed in one entry, two files stitched together, which plays as
     * noise or an error where they meet. Part of a song from another file is
     * dropped. A whole song is left: it is read to the end without the network,
     * so nothing can be mixed into it.
     */
    private fun settleSong(context: Context, cache: Cache, songId: String, url: String) {
        if (isNonMusicPlaybackCacheKey(songId)) return
        val stream = songStreamIdentity(url) ?: return
        try {
            if (cache.getContentMetadata(songId).get(META_STREAM, null as String?) == stream) return
            synchronized(settleLock) {
                val known = cache.getContentMetadata(songId)
                val knownStream = known.get(META_STREAM, null as String?)
                if (knownStream == stream) return
                var stored = cache.getCachedBytes(songId, 0, Long.MAX_VALUE) > 0
                if (stored) {
                    if (isFullyCached(songId)) return
                    // Stored before recordings were noted: the size settles it.
                    val sameSize = knownStream == null && songStreamLength(url) > 0 &&
                        ContentMetadata.getContentLength(known) == songStreamLength(url)
                    if (!sameSize) {
                        cache.removeResource(songId)
                        stored = false
                    }
                }
                val seconds = songStreamSeconds(url)
                val changes = ContentMetadataMutations().set(META_STREAM, stream).set(META_SECONDS, seconds)
                if (!stored) {
                    val stays = refreshChoices(context).keeps(songId, seconds, liked())
                    changes.set(META_PASSING, if (stays) 0L else 1L)
                }
                cache.applyContentMetadataMutations(songId, changes)
            }
        } catch (e: Exception) {
            KLog.w(TAG, "Could not settle the cache for a song", e)
        }
    }

    /** Whether [songId]'s stream at [url] would still be here after it has played. */
    fun keepsSong(context: Context, songId: String, url: String): Boolean =
        refreshChoices(context).keeps(songId, songStreamSeconds(url), liked())

    private fun isPassing(cache: Cache, songId: String): Boolean =
        cache.getContentMetadata(songId).get(META_PASSING, 0L) == 1L

    /**
     * The song playing and the ones after it, on every change. They are safe
     * from eviction, and whatever was only passing through is let go once it
     * is no longer among them.
     *
     * A song that is not to stay is still written while it is near: replays,
     * seeks, AutoMix and the waveform all read it, and would otherwise fetch
     * the same bytes over again.
     */
    fun nowPlaying(context: Context, songId: String?, upcoming: List<String>) {
        val before = playingId
        playingId = songId
        nearbyIds = (upcoming + listOfNotNull(songId, before)).toSet()
        sweep(context)
    }

    /** Apply changed choices to what is already stored. */
    fun choicesChanged(context: Context) {
        sweep(context)
        val app = context.applicationContext
        cacheScope.launch {
            synchronized(this@CacheManager) {
                refreshChoices(app)
                videoCache?.let { videoEvictor?.trim(it) }
                if (activeVideoOwners.isEmpty() && videoCleanupJob?.isActive != true) expireVideos()
            }
        }
    }

    @Synchronized
    private fun sweep(context: Context) {
        val app = context.applicationContext ?: return
        sweepJob?.cancel()
        sweepJob = cacheScope.launch {
            delay(SWEEP_DELAY_MS)
            val cache = simpleCache ?: return@launch
            val now = refreshChoices(app)
            try {
                cache.keys.toList().forEach { key ->
                    ensureActive()
                    if (isNonMusicPlaybackCacheKey(key)) return@forEach
                    if (isPassing(cache, key)) {
                        val seconds = cache.getContentMetadata(key).get(META_SECONDS, 0L)
                        if (now.keeps(key, seconds, liked())) {
                            // Liked while it played, or the choice was changed.
                            cache.applyContentMetadataMutations(
                                key, ContentMetadataMutations().set(META_PASSING, 0L)
                            )
                        } else if (key !in nearbyIds) {
                            cache.removeResource(key)
                            return@forEach
                        }
                    }
                    if (!now.keepUnfinished && key !in nearbyIds && !isFullyCached(key)) {
                        cache.removeResource(key)
                    }
                }
                updateCacheSize()
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                KLog.w(TAG, "Could not tidy the music cache", e)
            }
        }
    }

    /** What the caches hold, by kind. */
    data class Usage(
        val songs: Long = 0,
        val wholeSongs: Int = 0,
        val unfinishedSongs: Int = 0,
        val lossless: Long = 0,
        val videos: Long = 0,
        val shorts: Long = 0,
        val pictures: Long = 0,
        val covers: Long = 0,
    ) {
        val total: Long get() = songs + lossless + videos + shorts + pictures + covers
    }

    enum class Kind { SONGS, LOSSLESS, VIDEOS, SHORTS, PICTURES, COVERS }

    /** Counted from what is on disk right now. Blocking. */
    fun usage(context: Context): Usage {
        val app = context.applicationContext
        fun folder(name: String) = File(app.cacheDir, name).walkBottomUp().filter { it.isFile }.sumOf { it.length() }
        var whole = 0
        var unfinished = 0
        simpleCache?.let { cache ->
            cache.keys.forEach { key ->
                if (isNonMusicPlaybackCacheKey(key)) return@forEach
                when {
                    isFullyCached(key) -> whole++
                    isCached(key) -> unfinished++
                }
            }
        }
        val videoBytes = folder(VIDEO_CACHE_DIR_NAME)
        // Videos and Shorts share a store and are told apart by key, so it is
        // opened only when there is something in it.
        val shortsBytes = if (videoBytes < 64 * 1024) 0L else synchronized(this) {
            initializeVideoCache(app)
            videoCache?.let { cache ->
                cache.keys.filter(::isShortsCacheKey).sumOf { key -> cache.getCachedSpans(key).sumOf { it.length } }
            } ?: 0L
        }
        return Usage(
            songs = simpleCache?.cacheSpace ?: folder(CACHE_DIR_NAME),
            wholeSongs = whole,
            unfinishedSongs = unfinished,
            lossless = folder(com.ivor.ivormusic.data.lossless.LosslessCache.DIR),
            videos = (videoBytes - shortsBytes).coerceAtLeast(0),
            shorts = shortsBytes,
            pictures = folder(PICTURE_CACHE_DIR_NAME),
            covers = folder(COVER_CACHE_DIR_NAME),
        )
    }

    /** Empty one kind of cache. Downloads are not caches and are never touched. Blocking. */
    @OptIn(coil3.annotation.ExperimentalCoilApi::class)
    fun clear(context: Context, kind: Kind) {
        val app = context.applicationContext
        when (kind) {
            Kind.SONGS -> clearCache()
            Kind.LOSSLESS -> com.ivor.ivormusic.data.lossless.LosslessCache.clear(app)
            Kind.VIDEOS, Kind.SHORTS -> synchronized(this) {
                initializeVideoCache(app)
                clearVideoCache(shorts = kind == Kind.SHORTS)
            }
            Kind.PICTURES -> app.imageLoader.diskCache?.clear()
            Kind.COVERS -> {
                // Open while a moving cover is on screen, and not ours to pull away then.
                val dir = File(app.cacheDir, COVER_CACHE_DIR_NAME)
                if (!SimpleCache.isCacheFolderLocked(dir)) {
                    SimpleCache.delete(dir, StandaloneDatabaseProvider(app))
                }
            }
        }
    }

    /** Coil's own folder, at the size the listener chose. Read once, when Koda starts. */
    fun pictureDiskCache(context: Context): coil3.disk.DiskCache = coil3.disk.DiskCache.Builder()
        .directory(File(context.cacheDir, PICTURE_CACHE_DIR_NAME))
        .maxSizeBytes(CacheChoices.read(context).pictureLimitMb * 1024L * 1024L)
        .build()

    /**
     * Data source used by a player that can open both device and network URIs.
     *
     * Network streams pass through [CacheDataSource] while the user's cache
     * setting is enabled. Local `content://` and `file://` media always use
     * [DefaultDataSource], because handing either to the HTTP-only cache
     * upstream fails on devices whose downloads are exposed through MediaStore.
     * The setting is read for every open so changing it applies to the next
     * load without rebuilding ExoPlayer.
     */
    fun createPlaybackDataSourceFactory(
        context: Context,
        isCacheEnabled: () -> Boolean,
    ): DataSource.Factory {
        val directFactory = DefaultDataSource.Factory(context, createPerClientHttpFactory(context))
        val cacheFactory = createCacheDataSourceFactory(context)
        val readOnlyFactory = createCacheDataSourceFactory(context, writeEnabled = false)
        return DataSource.Factory {
            SwitchingPlaybackDataSource(
                direct = directFactory.createDataSource(),
                cached = cacheFactory?.createDataSource(),
                isCacheEnabled = isCacheEnabled,
                readOnlyCache = readOnlyFactory?.createDataSource(),
            )
        }
    }

    /**
     * Player factory for online video and Shorts.
     *
     * Video and Shorts have separate write policies and key namespaces while
     * sharing the temporary store. The music size limit does not apply here.
     * Cache failures (including a full disk) fall through to upstream so the
     * act of caching can never stop an otherwise playable video.
     */
    @Synchronized
    fun createVideoPlaybackDataSourceFactory(context: Context, shorts: Boolean = false): DataSource.Factory {
        initializeVideoCache(context.applicationContext)
        val directFactory = DefaultDataSource.Factory(
            context,
            createPerClientHttpFactory(context),
        )
        val cacheFactory = createVideoCacheDataSourceFactory(context, shorts)
        val readOnlyFactory = createVideoCacheDataSourceFactory(context, shorts, writeEnabled = false)
        return DataSource.Factory {
            SwitchingPlaybackDataSource(
                direct = directFactory.createDataSource(),
                cached = cacheFactory?.createDataSource(),
                isCacheEnabled = {
                    if (shorts) ThemePreferences.isShortsCacheEnabled(context)
                    else ThemePreferences.isVideoCacheEnabled(context)
                },
                readOnlyCache = readOnlyFactory?.createDataSource(),
            )
        }
    }

    /** Blocking, bounded Shorts warm. Call on IO; cancellation stops further reads. */
    suspend fun cacheVideoRange(context: Context, dataSpec: DataSpec) {
        if (!ThemePreferences.isShortsCacheEnabled(context) ||
            !ThemePreferences.isShortsPreloadEnabled(context)) return
        val factory = synchronized(this) {
            initializeVideoCache(context.applicationContext)
            createVideoCacheDataSourceFactory(context, shorts = true)
        } ?: return
        val taskContext = currentCoroutineContext()
        taskContext.ensureActive()
        // CacheWriter checks progress after each read (128 KiB maximum). Its
        // exception path closes the source and releases the cache span lock.
        CacheWriter(factory.createDataSource(), dataSpec, null) { _, _, _ ->
            taskContext.ensureActive()
            if (!ThemePreferences.isShortsCacheEnabled(context) ||
                !ThemePreferences.isShortsPreloadEnabled(context)) {
                throw kotlinx.coroutines.CancellationException("Shorts preload disabled")
            }
        }.cache()
    }

    private fun createVideoCacheDataSourceFactory(
        context: Context,
        shorts: Boolean,
        writeEnabled: Boolean = true,
    ): CacheDataSource.Factory? =
        videoCache?.let { cache ->
            CacheDataSource.Factory()
                .setCache(cache)
                .setUpstreamDataSourceFactory(createPerClientHttpFactory(context))
                .setCacheKeyFactory { dataSpec ->
                    val key = dataSpec.key ?: opaquePlaybackCacheKey(dataSpec.uri.toString())
                    playbackCacheCategoryKey(key, shorts)
                }
                .setFlags(CacheDataSource.FLAG_IGNORE_CACHE_ON_ERROR)
                .apply { if (!writeEnabled) setCacheWriteDataSinkFactory(null) }
        }

    @Synchronized
    private fun initializeVideoCache(context: Context) {
        if (videoCache != null) return
        refreshChoices(context)
        val newEvictor = {
            WholeFileEvictor(maxBytes = {
                choices.videoLimitMb.takeIf { it > 0 }?.let { it * 1024L * 1024L } ?: Long.MAX_VALUE / 2
            }).also { videoEvictor = it }
        }
        videoCacheDir = File(context.cacheDir, VIDEO_CACHE_DIR_NAME)
        videoDatabaseProvider = StandaloneDatabaseProvider(context)
        try {
            videoCache = SimpleCache(
                checkNotNull(videoCacheDir),
                newEvictor(),
                checkNotNull(videoDatabaseProvider),
            )
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            KLog.e(TAG, "Video cache initialization failed, attempting recovery", e)
            runCatching { videoCacheDir?.deleteRecursively() }
            videoDatabaseProvider = StandaloneDatabaseProvider(context)
            videoCache = runCatching {
                SimpleCache(
                    checkNotNull(videoCacheDir),
                    newEvictor(),
                    checkNotNull(videoDatabaseProvider),
                )
            }.onFailure {
                KLog.e(TAG, "Video cache recovery failed; playback will stay direct", it)
            }.getOrNull()
        }
    }

    /**
     * The HTTP factory for all stream fetches: ChunkedStreamDataSource picks
     * the per-request User-Agent from the URI's `?c=` client tag (a UA
     * mismatch means a googlevideo 403) and downloads googlevideo media in
     * bounded ranged chunks, sidestepping the server-side pacing that
     * throttles open-ended progressive requests to roughly the media bitrate.
     *
     * Used as the upstream for the playback cache, and from MusicService for
     * non-cache HTTP fallback.
     */
    fun createPerClientHttpFactory(context: Context): DataSource.Factory =
        ChunkedStreamDataSource.Factory {
            !ThemePreferences.isLocalOnly(context)
        }

    /**
     * Update the current cache size state.
     */
    fun updateCacheSize() {
        val cache = simpleCache
        if (cache != null) {
            _currentCacheSizeBytes.value = cache.cacheSpace
        }
    }

    /**
     * Get current cache size in bytes.
     */
    fun getCacheSizeBytes(): Long {
        return simpleCache?.cacheSpace ?: 0L
    }

    /**
     * Clear all cached content but the song playing, whose reader holds what
     * this would delete.
     */
    @Synchronized
    fun clearCache() {
        try {
            simpleCache?.let { cache ->
                // Get all cached keys and remove them
                val keys = cache.keys.filter { it != playingId }
                keys.forEach { key ->
                    cache.removeResource(key)
                }
                KLog.d(TAG, "Cache cleared: removed ${keys.size} items")
            }
            updateCacheSize()
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            KLog.e(TAG, "Error clearing cache", e)
        }
    }

    /** Release process-owned caches. Tests/process teardown only. */
    @Synchronized
    fun release() {
        try {
            simpleCache?.release()
            simpleCache = null
            videoCleanupJob?.cancel()
            videoCleanupJob = null
            videoCache?.release()
            videoCache = null
            databaseProvider = null
            videoDatabaseProvider = null
            evictor = null
            KLog.d(TAG, "Cache released")
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            KLog.e(TAG, "Error releasing cache", e)
        }
    }

    /**
     * Update the maximum cache size, applied live. The SimpleCache instance is
     * kept — only the evictor's limit changes and excess spans are trimmed —
     * so CacheDataSource factories already handed to a player stay valid and
     * playback is never interrupted by a size change.
     */
    @Synchronized
    fun setMaxCacheSize(context: Context, maxSizeMb: Long) {
        val newSizeBytes = maxSizeMb * 1024 * 1024
        if (maxCacheSizeBytes == newSizeBytes) return
        maxCacheSizeBytes = newSizeBytes

        val cache = simpleCache
        val currentEvictor = evictor
        if (cache == null || currentEvictor == null) {
            // Not initialized yet — the size takes effect at initialize().
            return
        }

        KLog.d(TAG, "Updating cache size to ${maxSizeMb}MB (live)")
        currentEvictor.trim(cache)
        updateCacheSize()
    }

    /**
     * Free space on the volume the music cache lives on, or -1 when the
     * platform will not answer.
     *
     * The settings slider reads this because a ceiling is a promise about disk
     * the device may not have: offering 10 GB on a phone with 3 GB left is an
     * invitation to fill it. It is a snapshot rather than a reservation - the
     * evictor still only trims what the cache itself holds - so the page states
     * it as context beside the choice rather than clamping the choice to it.
     */
    fun availableSpaceBytes(context: Context): Long = try {
        val dir = cacheDir ?: File(context.cacheDir, CACHE_DIR_NAME)
        val target = if (dir.exists()) dir else context.cacheDir
        android.os.StatFs(target.absolutePath).availableBytes
    } catch (e: kotlinx.coroutines.CancellationException) {
        throw e
    } catch (e: Exception) {
        KLog.e(TAG, "Could not read free space", e)
        -1L
    }

    /**
     * Format bytes to human-readable string.
     */
    fun formatSize(bytes: Long): String {
        return when {
            bytes < 1024 -> "$bytes B"
            bytes < 1024 * 1024 -> "${bytes / 1024} KB"
            bytes < 1024 * 1024 * 1024 -> String.format("%.1f MB", bytes / (1024.0 * 1024.0))
            else -> String.format("%.2f GB", bytes / (1024.0 * 1024.0 * 1024.0))
        }
    }

    /**
     * Bytes of [songId]'s audio held in the music cache, whole or partial;
     * 0 when none. Off the main thread: it walks the key's spans.
     */
    fun cachedSongBytes(songId: String): Long {
        if (isNonMusicPlaybackCacheKey(songId)) return 0L
        val cache = simpleCache ?: return 0L
        return runCatching { cache.getCachedBytes(songId, 0, Long.MAX_VALUE) }
            .getOrDefault(0L).coerceAtLeast(0L)
    }

    /**
     * Drop one song from the music cache (#367), the way [clearCache] drops
     * everything. Keys are song ids (see [fullyCachedEntries]); a video key
     * is refused, since those are not the caller's to remove. Never call it
     * for the song playing: its reader holds spans this deletes.
     */
    @Synchronized
    fun removeSong(songId: String) {
        if (isNonMusicPlaybackCacheKey(songId)) return
        try {
            simpleCache?.removeResource(songId)
            updateCacheSize()
        } catch (e: Exception) {
            KLog.e(TAG, "Error removing a song from the cache", e)
        }
    }

    /**
     * Check if a specific content key is cached (partially or fully).
     */
    fun isCached(contentKey: String): Boolean {
        val cache = simpleCache ?: return false
        return cache.getCachedBytes(contentKey, 0, Long.MAX_VALUE) > 0
    }

    /**
     * Check if a specific content key is fully cached.
     */
    fun isFullyCached(contentKey: String): Boolean {
        val cache = simpleCache ?: return false
        val length = cache.getContentMetadata(contentKey).get(androidx.media3.datasource.cache.ContentMetadata.KEY_CONTENT_LENGTH, -1L)
        if (length <= 0) return false
        return cache.getCachedBytes(contentKey, 0, length) >= length
    }

    /**
     * Get the total length of the cached content for a key.
     */
    fun getCachedLength(contentKey: String): Long {
        val cache = simpleCache ?: return -1L
        return cache.getContentMetadata(contentKey).get(androidx.media3.datasource.cache.ContentMetadata.KEY_CONTENT_LENGTH, -1L)
    }

    /**
     * Every content key held in full, and how many bytes each occupies.
     *
     * The returned keys are song ids: music playback reads and writes under
     * `MediaItem`'s custom cache key (see `MusicService.buildMediaItemWithUri`),
     * which is what makes this list mean anything to the rest of the app rather
     * than being a set of opaque URLs. Video entries share the physical LRU
     * cache but carry a namespaced key and are intentionally excluded here.
     *
     * **Fully cached only, and that is the whole point.**
     * `MusicService.warmStreamCache` writes the first 512 KB of the next three
     * queue songs, so a partial entry means "this will start quickly", not
     * "this plays offline". Listing those as available would promise playback
     * that stops a few seconds in the moment the network goes.
     *
     * Walks the whole key set, so callers should treat it as a snapshot taken
     * off the main thread rather than something to poll.
     */
    fun fullyCachedEntries(): Map<String, Long> {
        val cache = simpleCache ?: return emptyMap()
        return runCatching {
            cache.keys.mapNotNull { key ->
                if (isNonMusicPlaybackCacheKey(key)) return@mapNotNull null
                // Whole for now and gone after the next song: not a promise to make.
                if (isPassing(cache, key)) return@mapNotNull null
                val length = cache.getContentMetadata(key)
                    .get(androidx.media3.datasource.cache.ContentMetadata.KEY_CONTENT_LENGTH, -1L)
                if (length > 0 && cache.getCachedBytes(key, 0, length) >= length) {
                    key to length
                } else {
                    null
                }
            }.toMap()
        }.getOrElse {
            KLog.w(TAG, "Failed to enumerate cached keys", it)
            emptyMap()
        }
    }

    private class SwitchingPlaybackDataSource(
        private val direct: DataSource,
        private val cached: DataSource?,
        private val isCacheEnabled: () -> Boolean,
        private val readOnlyCache: DataSource? = null,
    ) : DataSource {
        private var active: DataSource? = null

        override fun addTransferListener(transferListener: TransferListener) {
            direct.addTransferListener(transferListener)
            cached?.addTransferListener(transferListener)
            readOnlyCache?.addTransferListener(transferListener)
        }

        override fun open(dataSpec: DataSpec): Long {
            val scheme = dataSpec.uri.scheme
            val isNetwork = scheme == "http" || scheme == "https"
            active = when {
                !isNetwork -> direct
                // An adaptive manifest or playlist is re-fetched from the same
                // URL precisely because its contents change; serving one from
                // the cache freezes a live stream's segment list. Read-only
                // mode is no escape either - it still reads what is stored.
                // See isUncacheablePlaybackUrl.
                isUncacheablePlaybackUrl(dataSpec.uri.toString()) -> direct
                isCacheEnabled() -> cached ?: direct
                else -> readOnlyCache ?: direct
            }
            return checkNotNull(active).open(dataSpec)
        }

        override fun read(buffer: ByteArray, offset: Int, length: Int): Int =
            active?.read(buffer, offset, length) ?: C.RESULT_END_OF_INPUT

        override fun getUri(): android.net.Uri? = active?.uri

        override fun getResponseHeaders(): Map<String, List<String>> =
            active?.responseHeaders ?: emptyMap()

        override fun close() {
            active?.close()
            active = null
        }
    }
}

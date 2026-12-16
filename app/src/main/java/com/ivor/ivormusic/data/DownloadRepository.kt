package com.ivor.ivormusic.data

import com.ivor.ivormusic.data.NetworkPolicy

import com.ivor.ivormusic.util.KLog

import android.content.Context
import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import android.net.Uri
import androidx.core.graphics.drawable.toBitmap
import coil.imageLoader
import coil.request.ImageRequest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import com.ivor.ivormusic.service.DownloadService
import com.ivor.ivormusic.data.lossless.DashManifest
import com.ivor.ivormusic.data.lossless.LosslessAudioFile
import com.ivor.ivormusic.data.lossless.LosslessAudioFiles
import com.ivor.ivormusic.data.lossless.LosslessCache
import com.ivor.ivormusic.data.lossless.LosslessClient
import com.ivor.ivormusic.data.lossless.LosslessConfig
import com.ivor.ivormusic.data.lossless.LosslessDownloadInfo
import com.ivor.ivormusic.data.lossless.LosslessAttempt
import com.ivor.ivormusic.data.lossless.LosslessServerChain
import com.ivor.ivormusic.data.lossless.LosslessSettings
import com.ivor.ivormusic.data.lossless.LosslessSource
import com.ivor.ivormusic.data.lossless.LosslessUnavailableException
import com.ivor.ivormusic.data.lossless.LosslessTransport
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.concurrent.TimeUnit
import com.ivor.ivormusic.data.proxy.buildThroughProxy

enum class DownloadStatus {
    NOT_DOWNLOADED,

    /** Accepted and waiting for the worker; downloads run one at a time. */
    QUEUED,
    DOWNLOADING,
    DOWNLOADED,
    FAILED,
    LOCAL_ORIGINAL,
    PAUSED
}

/**
 * One queued or in-flight download, of either media type.
 *
 * Music carries its originating [Song] so completion can reuse it verbatim;
 * video has no equivalent domain object to preserve, so the display fields on
 * the request itself are the whole story.
 *
 * [qualityLabel] is the video quality the user picked in the download sheet
 * (null = the stored default). It lives on the request so retries — which
 * re-resolve stream URLs from scratch — keep honoring the original choice.
 *
 * Serializable because a failed request is written to disk
 * ([FailedDownloadStore]) and retried after a restart. That freezes the field
 * names here and the [DownloadMediaType] constant names.
 */
@kotlinx.serialization.Serializable
data class DownloadRequest(
    val id: String,
    val title: String,
    val subtitle: String,
    val type: DownloadMediaType,
    val thumbnailUrl: String? = null,
    val durationMs: Long = 0,
    val song: Song? = null,
    val qualityLabel: String? = null,
    /**
     * The caption tracks picked in the download sheet, as
     * [DownloadedCaptionStore.keyOf] keys. Null where nobody was asked (a
     * playlist, a download started without the sheet) and the likely ones are
     * kept; empty means the user chose none.
     */
    val captionKeys: Set<String>? = null,
    /**
     * The music quality picked in the download sheet, one of
     * `ThemePreferences.DOWNLOAD_MUSIC_QUALITY_*`. Null defers to the stored
     * default when the transfer starts.
     */
    val audioQuality: String? = null,
    /** Whether to fetch and keep lyrics. Null defers to the stored default. */
    val saveLyrics: Boolean? = null,
    /**
     * The soundtrack picked in the video download sheet, as a
     * [YouTubeAudioTrack.id] ("de.3"). Null keeps the original, which is what
     * every download did before a video could carry dubs. On a video request
     * it replaces the audio half of the pair before the remux; on a music
     * request (a video saved as audio only) it is the file that is saved. Kept
     * as the id rather than a URL because every attempt re-resolves, and
     * googlevideo URLs expire.
     */
    val audioTrackId: String? = null
) {
    val isVideo: Boolean get() = type == DownloadMediaType.VIDEO
}

/** What the music download sheet settled on for one song or one playlist. */
data class MusicDownloadOptions(
    val quality: String,
    val saveLyrics: Boolean
)

/** One quality a song can be downloaded at. [contentLength] is the audio alone. */
data class DownloadAudioFormat(
    val quality: String,
    val bitrate: Int,
    val contentLength: Long?
)

data class DownloadProgress(
    val songId: String,
    val request: DownloadRequest,
    val progress: Float, // 0.0 to 1.0
    val status: DownloadStatus,
    val bytesDownloaded: Long = 0,
    val totalBytes: Long = 0,
    /**
     * The bytes have arrived and the file is being put together: the remux for
     * a video, tags and companions for a song. It carries no byte counts, which
     * is exactly how the stream-resolution leg looks, so without this the tail
     * of every download read "Preparing" at ninety percent.
     */
    val finishing: Boolean = false
)

/** A completed video download. */
data class DownloadedVideo(
    val id: String,
    val title: String,
    val channelName: String,
    val uri: Uri,
    val thumbnailUrl: String? = null,
    val durationMs: Long = 0,
    val quality: String? = null
)

/**
 * Owns download state for the whole process.
 *
 * This is a singleton on purpose. Every consumer used to construct its own
 * instance, and since all download state lives in per-instance StateFlows, the
 * instances never agreed: starting a download from the home screen updated the
 * home ViewModel's copy while the Downloads screen watched the player
 * ViewModel's, so the transfer was invisible there and the finished song only
 * turned up after an app restart. One instance means one set of flows and one
 * source of truth.
 *
 * The constructor is private so that failure mode cannot be reintroduced by
 * calling `DownloadRepository(context)` again.
 */
class DownloadRepository private constructor(private val context: Context) {
    companion object {
        private const val TAG = "DownloadRepository"

        /**
         * Attempts per download. Each one re-resolves the stream URL, which is
         * what actually rescues an expired googlevideo link.
         */
        private const val MAX_ATTEMPTS = 3
        private const val RETRY_BACKOFF_MS = 2_000L
        private const val BUFFER_SIZE = 8192

        /** Tries per DASH segment of a lossless download before the attempt fails. */
        private const val SEGMENT_ATTEMPTS = 4
        private const val DOWNLOAD_ARTWORK_SIZE_PX = 1024
        private const val DOWNLOAD_ARTWORK_JPEG_QUALITY = 92

        // Ranged-request chunk size. Bounded ranges are served at full CDN
        // speed where an open-ended request is paced to the media bitrate.
        private const val DOWNLOAD_CHUNK_BYTES = 10L * 1024 * 1024

        /** How long a download sheet waits to learn a file's size before offering the download without it. */
        private const val SIZE_PROBE_TIMEOUT_MS = 8_000L

        /** How long a finished download stays visible in the progress list. */
        private const val COMPLETION_LINGER_MS = 1_500L

        @Volatile
        private var INSTANCE: DownloadRepository? = null

        /**
         * The process-wide instance. Always built against the application
         * context so holding it from a Service or ViewModel cannot leak an
         * Activity.
         */
        fun getInstance(context: Context): DownloadRepository =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: DownloadRepository(context.applicationContext).also { INSTANCE = it }
            }
    }

    private val client = NetworkPolicy.builder("DownloadRepository")
        .addInterceptor { chain ->
            if (ThemePreferences.isLocalOnly(context)) {
                throw java.io.IOException("Local only mode is on: network disabled")
            }
            chain.proceed(chain.request())
        }
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .writeTimeout(60, TimeUnit.SECONDS)
        .buildThroughProxy()

    private val youtubeRepository = YouTubeRepository(context)
    private val lyricsRepository = LyricsRepository(context)
    private val notificationHelper = DownloadNotificationHelper(context)
    private val storage = DownloadStorage(context)

    val playlistStore = DownloadedPlaylistStore(context)

    suspend fun rememberDownloadedPlaylist(id: String, title: String, artworkUrl: String?, songs: List<Song>): Boolean {
        val downloadedIds = downloadedSongs.value.mapTo(hashSetOf()) { it.id }
        // Downloaded files are LOCAL for playback, but are not device originals.
        // Persist their YouTube identity so deleting a file cannot resurrect its URI.
        val snapshot = DownloadedPlaylist(id, title, artworkUrl, songs.map { song ->
            if (song.id in downloadedIds) song.copy(source = SongSource.YOUTUBE, uri = null)
            else song
        })
        return try {
            playlistStore.remember(snapshot)
            true
        } catch (error: kotlinx.coroutines.CancellationException) {
            throw error
        } catch (error: Exception) {
            KLog.e(TAG, "Cannot retain downloaded playlist", error)
            false
        }
    }

    /**
     * Forget playlist snapshots with nothing left on the device.
     *
     * Deleting tracks one at a time used to leave the playlist behind as a
     * permanent "0 downloaded" card: the store only ever gained entries, so the
     * shell outlived everything it described and there was no control anywhere
     * that removed it.
     *
     * **A playlist still being fetched is not an orphan**, and that is the
     * whole difficulty: between accepting a playlist download and its first
     * file landing, a snapshot legitimately has nothing to show, and a prune
     * that only counted files would delete the record of the download that was
     * in progress. Anything still in flight or still queued holds its playlist
     * open.
     */
    private fun pruneEmptyDownloadedPlaylists() {
        repositoryScope.launch {
            val downloads = _downloadedSongs.value
            val pending = _downloadingIds.value +
                _downloadQueue.value.mapTo(hashSetOf()) { it.id }
            val orphans = playlistStore.playlists.value
                .filter { it.isOrphaned(downloads, pending) }
                .mapTo(hashSetOf()) { it.id }
            if (orphans.isEmpty()) return@launch
            try {
                playlistStore.forget(orphans)
            } catch (error: kotlinx.coroutines.CancellationException) {
                throw error
            } catch (error: Exception) {
                KLog.e(TAG, "Cannot forget empty downloaded playlists", error)
            }
        }
    }

    private val downloadsFile = File(context.filesDir, "downloaded_songs_metadata.json")
    private val videosFile = File(context.filesDir, "downloaded_videos_metadata.json")

    /**
     * Scope for work that outlives a single call, currently only the one-time
     * storage migration. Repository instances are never explicitly disposed, so
     * this deliberately has no cancellation hook.
     */
    private val repositoryScope =
        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + Dispatchers.IO)

    private val _downloadedSongs = MutableStateFlow<List<Song>>(emptyList())
    val downloadedSongs: StateFlow<List<Song>> = _downloadedSongs.asStateFlow()

    /**
     * Downloaded songs that came from the lossless server, by id, with what
     * their file holds. Kept in the same metadata file as the songs, so the
     * pill on a downloaded row needs no look into the file itself.
     */
    private val _losslessDownloads = MutableStateFlow<Map<String, LosslessDownloadInfo>>(emptyMap())
    val losslessDownloads: StateFlow<Map<String, LosslessDownloadInfo>> = _losslessDownloads.asStateFlow()

    private val _downloadingIds = MutableStateFlow<Set<String>>(emptySet())
    val downloadingIds: StateFlow<Set<String>> = _downloadingIds.asStateFlow()

    // Real-time progress tracking for each active download
    private val _downloadProgress = MutableStateFlow<Map<String, DownloadProgress>>(emptyMap())
    val downloadProgress: StateFlow<Map<String, DownloadProgress>> = _downloadProgress.asStateFlow()

    private val captionStore = DownloadedCaptionStore(context)

    private val _downloadedVideos = MutableStateFlow<List<DownloadedVideo>>(emptyList())
    val downloadedVideos: StateFlow<List<DownloadedVideo>> = _downloadedVideos.asStateFlow()

    // Requests accepted but not yet started. Downloads run serially, so this is
    // the real backlog rather than a snapshot of a batch.
    private val _downloadQueue = MutableStateFlow<List<DownloadRequest>>(emptyList())
    val downloadQueue: StateFlow<List<DownloadRequest>> = _downloadQueue.asStateFlow()

    /** Guards queue mutations and [activeId] so enqueue and drain agree. */
    private val queueMutex = kotlinx.coroutines.sync.Mutex()

    private val workerLock = Any()

    @Volatile
    private var workerRunning = false

    /** The job running the current transfer, cancelled per-download. */
    @Volatile
    private var activeJob: kotlinx.coroutines.Job? = null

    @Volatile
    private var activeId: String? = null

    // Track active download calls for cancellation. Concurrent because
    // downloads run on Dispatchers.IO while cancellation arrives from the main
    // thread; a plain LinkedHashMap here was a data race.
    private val activeDownloadCalls = java.util.concurrent.ConcurrentHashMap<String, okhttp3.Call>()
    private val pausedRequests = java.util.concurrent.ConcurrentHashMap<String, DownloadRequest>()
    private val checkpoints = DownloadCheckpoints(File(context.cacheDir, "download_checkpoints"))
    private val failedStore = FailedDownloadStore(context)

    init {
        // Read whatever is on disk right away so consumers that touch
        // downloadedSongs.value immediately (MusicService does) are not racing
        // an empty list, then migrate in the background and reload.
        loadDownloadedSongs()
        loadDownloadedVideos()
        restoreFailedDownloads()
        repositoryScope.launch {
            if (DownloadMigration.migrateIfNeeded(context)) {
                loadDownloadedSongs()
            }
            moveSharedArtworkOutOfGallery()
            moveSharedLyricsOutOfDocuments()
            // Also on launch, not only on delete. These files are user-visible
            // now, so a playlist can be emptied from the Files app without this
            // process running at all, and installations that predate the prune
            // carry the shells the store used to accumulate. Nothing is in
            // flight this early, so anything empty here is genuinely orphaned.
            //
            // After the migration rather than beside it: a reload can put songs
            // back into the list, and pruning first would forget a playlist for
            // files that were about to reappear under their new paths.
            pruneEmptyDownloadedPlaylists()
        }
    }

    /**
     * Put the failures from the last run back in the progress list, then keep
     * the file following that list.
     *
     * Written straight into the map rather than through [updateProgress],
     * which would post a "download failed" notification for each one on every
     * launch. Anything that has arrived since - the file was fetched another
     * way - is no longer a failure and is dropped.
     *
     * The file is derived from the progress map rather than written at each
     * place a failure is made or cleared, so a retry, a cancel, a clear and a
     * later success all update it without having to remember to.
     */
    private fun restoreFailedDownloads() {
        val restored = failedStore.read()
            .filter { it.id.isNotBlank() && !isDownloadedOfType(it.id, it.type) }
            .distinctBy { it.id }
        if (restored.isNotEmpty()) {
            _downloadProgress.value = restored.associate { request ->
                request.id to DownloadProgress(request.id, request, 0f, DownloadStatus.FAILED)
            }
        }
        repositoryScope.launch {
            _downloadProgress
                .map { progress ->
                    progress.values
                        .filter { it.status == DownloadStatus.FAILED }
                        .map { it.request }
                }
                .distinctUntilChanged()
                .collect(failedStore::write)
        }
    }

    /**
     * Whether this exact media type is already downloaded.
     *
     * Music and video share an id namespace (both are YouTube video ids), so
     * the check has to be per-type: having the audio does not mean the user
     * already has the video. The queue's own id check still prevents the two
     * running at once, so they simply happen in sequence.
     */
    private fun isDownloadedOfType(id: String, type: DownloadMediaType): Boolean =
        when (type) {
            DownloadMediaType.MUSIC -> _downloadedSongs.value.any { it.id == id }
            DownloadMediaType.VIDEO -> _downloadedVideos.value.any { it.id == id }
        }

    /**
     * Hydrate from the metadata sidecar, dropping anything whose file is gone.
     *
     * Two entry shapes are accepted on purpose: `mediaUri` for downloads in
     * shared storage, and the legacy `localPath` for entries that have not been
     * migrated yet. Keeping both readable means the list works before, during
     * and after [DownloadMigration] runs.
     *
     * Existence is reconciled against MediaStore in a single query rather than
     * trusted, because these files are now user-visible and can be deleted from
     * the Files app behind our back.
     */
    private fun loadDownloadedSongs() {
        if (!downloadsFile.exists()) {
            _downloadedSongs.value = emptyList()
            return
        }

        try {
            val jsonArray = JSONArray(downloadsFile.readText())
            val liveUris = storage.listExisting(DownloadMediaType.MUSIC).keys
            val songs = mutableListOf<Song>()
            val lossless = mutableMapOf<String, LosslessDownloadInfo>()
            var prunedAny = false
            var backfilledAny = false
            var companionStateChanged = false
            // Entries written before downloads carried a timestamp get one
            // synthesized from their position: the array is in completion
            // order, so walking backwards from the metadata file's mtime keeps
            // their relative order while placing them all before any new
            // download. saveMetadata() below persists it, so this runs once.
            val backfillAnchor = downloadsFile.lastModified().takeIf { it > 0 }
                ?: System.currentTimeMillis()
            val entryCount = jsonArray.length()

            for (i in 0 until jsonArray.length()) {
                val obj = jsonArray.optJSONObject(i) ?: continue

                val mediaUri = obj.optString("mediaUri").takeIf { it.isNotBlank() }
                val legacyPath = obj.optString("localPath").takeIf { it.isNotBlank() }
                val storedArtUri = obj.optString("albumArtUri")
                    .takeIf(String::isNotBlank)
                    ?.let(Uri::parse)
                val storedLyricsUri = obj.optString("lyricsUri")
                    .takeIf(String::isNotBlank)
                    ?.let(Uri::parse)

                val uri: Uri? = when {
                    mediaUri != null -> Uri.parse(mediaUri).takeIf { it in liveUris }
                    legacyPath != null -> File(legacyPath).takeIf { it.exists() }?.let(Uri::fromFile)
                    else -> null
                }

                if (uri == null) {
                    listOfNotNull(storedArtUri, storedLyricsUri)
                        .filter(storage::isMusicCompanion)
                        .forEach(storage::delete)
                    prunedAny = true
                    continue
                }

                val artUrl = obj.optString("albumArtUrl").takeIf {
                    it.isNotBlank() && !obj.isNull("albumArtUrl")
                }?.takeIf { Uri.parse(it).scheme in setOf("http", "https") }
                val localArtUri = storedArtUri?.takeIf { it in liveUris }
                val lyricsUri = storedLyricsUri?.takeIf { it in liveUris }
                if (storedArtUri != null && localArtUri == null) companionStateChanged = true
                if (storedLyricsUri != null && lyricsUri == null) companionStateChanged = true
                val addedAt = obj.optLong("addedAt").takeIf { it > 0 } ?: run {
                    backfilledAny = true
                    backfillAnchor - (entryCount - i) * 1000L
                }
                obj.optJSONObject("lossless")?.let(LosslessDownloadInfo::fromJson)?.let {
                    lossless[obj.optString("id")] = it
                }
                songs.add(
                    Song(
                        id = obj.optString("id"),
                        title = obj.optString("title"),
                        artist = obj.optString("artist"),
                        album = obj.optString("album", ""),
                        duration = obj.optLong("duration"),
                        uri = uri,
                        albumArtUri = localArtUri ?: artUrl?.let(Uri::parse),
                        // A local companion must win before any network URL or
                        // artwork disappears exactly when the user goes offline.
                        thumbnailUrl = localArtUri?.toString() ?: artUrl,
                        source = SongSource.LOCAL,
                        lyricsUri = lyricsUri,
                        dateAdded = addedAt,
                        albumId = obj.optString("albumId").takeIf { it.isNotBlank() },
                        releaseYear = obj.optInt("releaseYear").takeIf { it in 1900..2099 },
                        releaseType = MusicReleaseType.entries.firstOrNull { it.name == obj.optString("releaseType") }
                    )
                )
            }

            _downloadedSongs.value = songs
            _losslessDownloads.value = lossless
            // Persist the pruned list so externally deleted files do not get
            // re-checked on every launch, and so backfilled timestamps stick.
            if (prunedAny || backfilledAny || companionStateChanged) saveMetadata()
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            KLog.e(TAG, "Error loading downloads", e)
            _downloadedSongs.value = emptyList()
        }
    }

    /**
     * Older releases published one JPEG beside every M4A. Move those copies
     * off MediaStore on the I/O scope so Gallery loses them without making a
     * large offline library block app startup.
     */
    private fun moveSharedArtworkOutOfGallery() {
        _downloadedSongs.value.forEach { song ->
            val source = song.albumArtUri ?: return@forEach
            val privateArtwork = storage.moveSharedArtworkToPrivate(source, song.id)
                ?: return@forEach

            _downloadedSongs.value = _downloadedSongs.value.map { current ->
                if (current.id == song.id && current.albumArtUri == source) {
                    current.copy(
                        albumArtUri = privateArtwork,
                        thumbnailUrl = privateArtwork.toString()
                    )
                } else {
                    current
                }
            }
            // Persist each successful move. A process kill can at worst leave
            // later covers for the next launch, never a deleted URI in JSON.
            saveMetadata()
        }
    }

    /**
     * Older releases published every download's lyrics as a public `.lrc`,
     * which Android files as a document, so they piled up under Documents in
     * the Files app. Unless the listener has since asked for files beside
     * their songs, move each one into private storage, like the covers above.
     * Turning that setting off again tidies them away on the next launch.
     */
    private fun moveSharedLyricsOutOfDocuments() {
        if (ThemePreferences.saveLyricsFilesBesideSongs(context)) return
        _downloadedSongs.value.forEach { song ->
            val source = song.lyricsUri ?: return@forEach
            val privateLyrics = storage.moveSharedLyricsToPrivate(source, song.id)
                ?: return@forEach

            _downloadedSongs.value = _downloadedSongs.value.map { current ->
                if (current.id == song.id && current.lyricsUri == source) {
                    current.copy(lyricsUri = privateLyrics)
                } else {
                    current
                }
            }
            saveMetadata()
        }
    }

    private fun saveMetadata() {
        try {
            val jsonArray = JSONArray()
            _downloadedSongs.value.forEach { song ->
                val uri = song.uri ?: return@forEach
                val obj = JSONObject().apply {
                    put("id", song.id)
                    put("title", song.title)
                    put("artist", song.artist)
                    put("album", song.album)
                    song.albumId?.let { put("albumId", it) }
                    song.releaseYear?.let { put("releaseYear", it) }
                    song.releaseType?.let { put("releaseType", it.name) }
                    put("duration", song.duration)
                    // Private downloads are deliberately stored as file:// URIs
                    // under noBackupFilesDir/downloads. The old localPath shape remains
                    // only for pre-MediaStore entries awaiting migration.
                    if (uri.scheme == "file" &&
                        !storage.isPrivateDownload(uri, DownloadMediaType.MUSIC)
                    ) {
                        put("localPath", uri.path)
                    } else {
                        put("mediaUri", uri.toString())
                    }
                    song.thumbnailUrl?.takeIf { url ->
                        Uri.parse(url).scheme in setOf("http", "https")
                    }?.let { put("albumArtUrl", it) }
                    song.albumArtUri?.takeIf(storage::isMusicCompanion)?.let {
                        put("albumArtUri", it.toString())
                    }
                    song.lyricsUri?.let { put("lyricsUri", it.toString()) }
                    song.dateAdded?.let { put("addedAt", it) }
                    _losslessDownloads.value[song.id]?.let { put("lossless", it.toJson()) }
                }
                jsonArray.put(obj)
            }
            downloadsFile.writeText(jsonArray.toString())
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            KLog.e(TAG, "Error saving metadata", e)
        }
    }

    /** Load completed video downloads, reconciled against MediaStore. */
    private fun loadDownloadedVideos() {
        if (!videosFile.exists()) {
            _downloadedVideos.value = emptyList()
            return
        }

        try {
            val jsonArray = JSONArray(videosFile.readText())
            val liveUris = storage.listExisting(DownloadMediaType.VIDEO).keys
            val videos = mutableListOf<DownloadedVideo>()
            var prunedAny = false

            for (i in 0 until jsonArray.length()) {
                val obj = jsonArray.optJSONObject(i) ?: continue
                val uri = obj.optString("mediaUri").takeIf { it.isNotBlank() }
                    ?.let(Uri::parse)
                    ?.takeIf { it in liveUris }

                if (uri == null) {
                    // The file was removed outside Koda; its captions go with it.
                    obj.optString("id").takeIf { it.isNotBlank() }?.let(captionStore::delete)
                    prunedAny = true
                    continue
                }

                videos.add(
                    DownloadedVideo(
                        id = obj.optString("id"),
                        title = obj.optString("title"),
                        channelName = cleanChannelName(obj.optString("channelName")),
                        uri = uri,
                        thumbnailUrl = obj.optString("thumbnailUrl").takeIf { it.isNotBlank() },
                        durationMs = obj.optLong("durationMs"),
                        quality = obj.optString("quality").takeIf { it.isNotBlank() }
                    )
                )
            }

            _downloadedVideos.value = videos
            if (prunedAny) saveVideoMetadata()
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            KLog.e(TAG, "Error loading video downloads", e)
            _downloadedVideos.value = emptyList()
        }
    }

    private fun saveVideoMetadata() {
        try {
            val jsonArray = JSONArray()
            _downloadedVideos.value.forEach { video ->
                jsonArray.put(
                    JSONObject().apply {
                        put("id", video.id)
                        put("title", video.title)
                        put("channelName", video.channelName)
                        put("mediaUri", video.uri.toString())
                        put("thumbnailUrl", video.thumbnailUrl)
                        put("durationMs", video.durationMs)
                        put("quality", video.quality)
                    }
                )
            }
            videosFile.writeText(jsonArray.toString())
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            KLog.e(TAG, "Error saving video metadata", e)
        }
    }

    /**
     * Publish progress for one download.
     *
     * The transfer loop calls this on every 8KB buffer, which is hundreds of
     * times a second. Emitting all of them would recompose the Downloads screen
     * just as often for changes too small to see, so an update is dropped
     * unless the whole-percent value or the status actually changed. That takes
     * a download from thousands of emissions to about a hundred, and the
     * terminal states always get through because their status differs.
     */
    private fun updateProgress(
        request: DownloadRequest,
        progress: Float,
        status: DownloadStatus,
        bytesDownloaded: Long = 0,
        totalBytes: Long = 0,
        finishing: Boolean = false
    ) {
        if (pausedRequests.containsKey(request.id) && status == DownloadStatus.DOWNLOADING) return
        val previous = _downloadProgress.value[request.id]
        if (previous != null &&
            previous.status == status &&
            previous.finishing == finishing &&
            (previous.progress * 100).toInt() == (progress * 100).toInt()
        ) {
            return
        }

        val current = _downloadProgress.value.toMutableMap()
        current[request.id] = DownloadProgress(
            request.id, request, progress, status, bytesDownloaded, totalBytes, finishing
        )
        _downloadProgress.value = current

        // Terminal states get their own one-shot notification. Progress itself
        // is not posted here: it belongs to DownloadService, which owns the
        // foreground notification and observes these flows.
        when (status) {
            DownloadStatus.DOWNLOADED -> notificationHelper.showDownloadComplete(
                songId = request.id,
                songTitle = request.title,
                artistName = request.subtitle,
                // Already in memory from the progress notification, which spent
                // the whole download displaying it.
                artwork = NotificationArtworkLoader.cached(request.thumbnailUrl)
            )
            DownloadStatus.FAILED -> notificationHelper.showDownloadFailed(
                songId = request.id,
                songTitle = request.title
            )
            else -> { /* No notification for other statuses */ }
        }
    }

    private fun removeProgress(songId: String) {
        val current = _downloadProgress.value.toMutableMap()
        current.remove(songId)
        _downloadProgress.value = current

        // Dismiss notification when progress is removed
        notificationHelper.dismissNotification(songId)
    }

    // --- Queue and worker ---------------------------------------------------

    /**
     * Queue a song. Kept `suspend` so existing call sites are unchanged, but it
     * no longer performs the transfer: it enqueues and returns. Previously the
     * transfer ran in the caller's scope, so a download started from a screen
     * died when that screen's ViewModel was cleared, leaving a half-written
     * file behind.
     */
    suspend fun downloadSong(song: Song, options: MusicDownloadOptions? = null) {
        enqueue(listOf(song.toRequest(options)))
    }

    /**
     * Queue a whole playlist. Songs already downloaded or already queued are
     * skipped, so re-running this over a partially downloaded playlist only
     * fetches what is missing. Device-local originals are already offline and
     * must never be routed through YouTube stream resolution.
     */
    suspend fun downloadPlaylist(songs: List<Song>, options: MusicDownloadOptions? = null) {
        enqueue(
            songs.asSequence()
                .filter { it.source == SongSource.YOUTUBE }
                .distinctBy { it.id }
                .map { it.toRequest(options) }
                .toList()
        )
    }

    /**
     * The qualities [song] can be downloaded at, each with its exact audio
     * size. Empty when the direct resolver did not answer; the sheet then
     * falls back to [estimateSongDownloadBytes] for the chosen quality.
     */
    suspend fun songDownloadFormats(song: Song): List<DownloadAudioFormat> =
        youtubeRepository.getDownloadAudioFormats(song.id)

    /**
     * Queue a video download. [qualityLabel] pins the quality picked in the
     * download sheet; null defers to the stored default at transfer time.
     */
    suspend fun downloadVideo(
        video: VideoItem,
        qualityLabel: String? = null,
        captionKeys: Set<String>? = null,
        audioTrackId: String? = null,
    ) {
        enqueue(
            listOf(
                video.toRequest(qualityLabel)
                    .copy(captionKeys = captionKeys, audioTrackId = audioTrackId)
            )
        )
    }

    /**
     * Queue only the sound of a video, saved the way a song download is so it
     * lands in the music library and plays offline there. [audioTrackId] picks
     * one of the video's soundtracks (a dub, an audio description); null keeps
     * the original and goes through the ordinary music download path.
     */
    suspend fun downloadVideoAudio(video: VideoItem, audioTrackId: String? = null) {
        // A live broadcast has no finished file to save, the same guard
        // downloadVideos applies.
        if (video.isLive) return
        val song = Song.fromYouTube(
            videoId = video.videoId,
            title = video.title,
            artist = video.channelName,
            album = "",
            // VideoItem.duration is seconds; Song.duration is millis.
            duration = video.duration * 1000,
            thumbnailUrl = video.thumbnailUrl
        )
        enqueue(listOf(song.toRequest().copy(audioTrackId = audioTrackId)))
    }

    /** Exact byte length of one media URL, or null when the server did not say. */
    suspend fun estimateMediaBytes(url: String): Long? = remoteMediaSize(url)

    /**
     * Resolve the exact byte length of the audio stream that would be selected
     * for [song]. Artwork, lyrics and metadata are deliberately not guessed;
     * the confirmation UI labels this as an estimate because those small
     * companions are fetched only while the real download runs.
     */
    suspend fun estimateSongDownloadBytes(song: Song, quality: String? = null): Long? {
        val url = youtubeRepository.getDownloadAudioStreamUrl(song.id, quality).getOrNull()
            ?: return null
        return remoteMediaSize(url)
    }

    /**
     * Exact media bytes for a downloadable quality. Adaptive video is the sum
     * of its separate video and audio files; a progressive stream is one file.
     * Returning null when either half is unknown avoids presenting a confident
     * underestimate in the confirmation sheet.
     */
    suspend fun estimateVideoDownloadBytes(quality: VideoQuality): Long? = coroutineScope {
        val urls = listOfNotNull(quality.url, quality.audioUrl).distinct()
        val sizes = urls.map { url -> async { remoteMediaSize(url) } }.map { it.await() }
        sizes.takeIf { values -> values.isNotEmpty() && values.all { it != null } }
            ?.sumOf { it ?: 0L }
            ?.takeIf { it > 0L }
    }

    /**
     * Queue several videos at once with one quality cap for the batch.
     *
     * Live broadcasts only expose an HLS manifest and cannot be remuxed by the
     * offline MP4 path. They are skipped here as a final data-layer guard even
     * though the playlist sheet also explains the skip before confirmation.
     */
    suspend fun downloadVideos(videos: List<VideoItem>, qualityLabel: String? = null) {
        enqueue(
            videos.asSequence()
                .filterNot { it.isLive }
                .distinctBy { it.videoId }
                .map { it.toRequest(qualityLabel) }
                .toList()
        )
    }

    /**
     * Resolve and queue a complete video playlist.
     *
     * A local playlist already carries its whole copied list. A YouTube
     * playlist is normally loaded as one page for responsive browsing, so a
     * batch explicitly follows every continuation here. False means neither
     * independent resolver reached the real end; no partial batch is queued.
     */
    suspend fun downloadVideoPlaylist(
        playlistId: String,
        loadedVideos: List<VideoItem>,
        qualityLabel: String? = null
    ): Boolean {
        val completeVideos = if (LocalVideoPlaylistsRepository.isLocal(playlistId)) {
            loadedVideos
        } else {
            youtubeRepository.getCompletePlaylistVideos(playlistId) ?: return false
        }
        downloadVideos(completeVideos, qualityLabel)
        return true
    }

    private fun Song.toRequest(options: MusicDownloadOptions? = null) = DownloadRequest(
        id = id,
        title = title,
        subtitle = artist,
        type = DownloadMediaType.MUSIC,
        thumbnailUrl = highResThumbnailUrl ?: thumbnailUrl ?: albumArtUri?.toString(),
        durationMs = duration,
        song = this,
        audioQuality = options?.quality,
        saveLyrics = options?.saveLyrics
    )

    private fun VideoItem.toRequest(qualityLabel: String? = null) = DownloadRequest(
        id = videoId,
        title = title,
        subtitle = channelName,
        type = DownloadMediaType.VIDEO,
        thumbnailUrl = thumbnailUrl,
        // VideoItem.duration is seconds; everything downstream works in millis.
        durationMs = duration * 1000,
        qualityLabel = qualityLabel
    )

    private suspend fun enqueue(requests: List<DownloadRequest>) {
        val accepted = queueMutex.withLock {
            val existing = _downloadQueue.value.map { it.id }.toSet()
            val additions = requests.filter { request ->
                request.id.isNotBlank() &&
                    !isDownloadedOfType(request.id, request.type) &&
                    request.id !in existing &&
                    request.id != activeId && !pausedRequests.containsKey(request.id)
            }.distinctBy { it.id }

            if (additions.isNotEmpty()) {
                _downloadQueue.value = _downloadQueue.value + additions
                _downloadingIds.value = _downloadingIds.value + additions.map { it.id }
                additions.forEach { request ->
                    // A resumed download keeps the bytes it already has on
                    // disk, so it keeps the bar that reports them. Queueing it
                    // at zero showed "0.0 / 50.0 MB" for a transfer that was
                    // half done and about to carry on from where it stopped.
                    val held = _downloadProgress.value[request.id]
                        ?.takeIf { it.status == DownloadStatus.PAUSED }
                    updateProgress(
                        request,
                        held?.progress ?: 0f,
                        DownloadStatus.QUEUED,
                        held?.bytesDownloaded ?: 0L,
                        held?.totalBytes ?: 0L,
                    )
                }
            }
            additions
        }

        if (accepted.isNotEmpty()) ensureWorker()
    }

    /**
     * Start the drain loop if it is not already running.
     *
     * The re-check in the `finally` closes the race where a request is enqueued
     * just as the loop decides the queue is empty: rather than locking around
     * the whole drain, the loop re-arms itself if anything arrived on the way
     * out.
     */
    private fun ensureWorker() {
        synchronized(workerLock) {
            if (workerRunning) return
            workerRunning = true
        }

        repositoryScope.launch {
            try {
                drainQueue()
            } finally {
                synchronized(workerLock) { workerRunning = false }
                if (_downloadQueue.value.isNotEmpty()) ensureWorker()
            }
        }
    }

    private suspend fun drainQueue() {
        DownloadService.start(context)
        try {
            while (true) {
                val job = queueMutex.withLock {
                    val next = _downloadQueue.value.firstOrNull() ?: return@withLock null
                    _downloadQueue.value = _downloadQueue.value.drop(1)
                    activeId = next.id
                    repositoryScope.launch(start = kotlinx.coroutines.CoroutineStart.LAZY) {
                        try {
                            runTask(next)
                        } finally {
                            if (!pausedRequests.containsKey(next.id)) checkpoints.remove(next.id)
                        }
                    }.also { activeJob = it }
                } ?: break
                job.start()
                job.join()

                // Both under the lock: resumeDownload reads the pair, and with
                // the job cleared first it could see a finished task still
                // named as active and have its re-queue refused as a duplicate.
                queueMutex.withLock {
                    activeJob = null
                    activeId = null
                }
            }
        } finally {
            DownloadService.stop(context)
        }
    }

    /**
     * Run one download, retrying transient failures.
     *
     * Each attempt re-resolves the stream URL rather than reusing the previous
     * one. googlevideo URLs expire, so a retry against a stale URL would fail
     * exactly like the attempt before it.
     *
     * Re-resolving is not enough on its own when googlevideo answered 403: the
     * refusal is keyed on the `visitorData` the /player call carried, so every
     * attempt would rebuild an equally dead URL under the same flagged token and
     * the download would fail three times in a row for the whole 6h TTL. The
     * players re-mint on exactly this signal; without the same call here a
     * download is only ever repaired as a side effect of playing something else.
     */
    private suspend fun runTask(request: DownloadRequest) {
        var lastError: Throwable? = null

        for (attempt in 1..MAX_ATTEMPTS) {
            try {
                val ok = if (request.isVideo) {
                    attemptVideoDownload(request)
                } else {
                    attemptMusicDownload(request)
                }
                if (ok) return
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: com.ivor.ivormusic.data.lossless.LosslessUnavailableException) {
                // The server does not have the song and the listener asked for
                // no YouTube copy in its place. Asking again finds the same
                // nothing, so this fails now with the reason.
                kotlinx.coroutines.currentCoroutineContext().ensureActive()
                lastError = e
                KLog.w(TAG, "No lossless copy of ${request.title}: ${e.message}")
                break
            } catch (e: Exception) {
                // Pause and cancel also cancel the HTTP call, and a read blocked
                // on the socket reports that as an IOException rather than a
                // cancellation. Left to fall through, a pause on the last
                // attempt was filed as a failed download.
                kotlinx.coroutines.currentCoroutineContext().ensureActive()
                lastError = e
                KLog.w(TAG, "Attempt $attempt/$MAX_ATTEMPTS failed for ${request.title}: ${e.message}")
            }

            if (attempt < MAX_ATTEMPTS) {
                // Every attempt re-resolves from scratch. Under a bot-check
                // verdict that is another refused extraction per attempt, so
                // this item gives up now rather than repeating it.
                if (YouTubeRepository.isBotCheckVerdictActive()) {
                    KLog.w(TAG, "YouTube's bot check refused ${request.title}; not retrying")
                    break
                }
                mediaForbidden(lastError)?.let { refused ->
                    KLog.w(TAG, "googlevideo refused the media; re-minting visitorData before retry")
                    youtubeRepository.refreshVisitorDataAfterPlaybackFailure(refused.url)
                }
                // A soundtrack is read from the video ladder's resolution, so
                // an audio-only dub has to drop that resolution too.
                if (request.isVideo || request.audioTrackId != null) {
                    youtubeRepository.invalidateVideoStreamResult(request.id)
                }
                kotlinx.coroutines.delay(RETRY_BACKOFF_MS * attempt)
            }
        }

        KLog.e(TAG, "Giving up on ${request.title}", lastError)
        updateProgress(request, 0f, DownloadStatus.FAILED)
        _downloadingIds.value = _downloadingIds.value - request.id
    }

    /**
     * One music download attempt. Returns true on success.
     *
     * Cancellation is cooperative through the coroutine's own job rather than
     * through membership of a state set: the previous design used
     * `_downloadingIds` as both the "is downloading" state and the stop signal,
     * which meant any code touching that set could halt a transfer.
     */
    private suspend fun attemptMusicDownload(request: DownloadRequest): Boolean =
        withContext(Dispatchers.IO) {
            val song = request.song ?: return@withContext false
            val pendingTargets = mutableListOf<Uri>()
            var audioTemp: File? = null
            var taggedAudioTemp: File? = null
            var plainAudioTemp: File? = null
            var artworkTemp: File? = null
            var lossless: LosslessAudioFile? = null
            val privateStorage = ThemePreferences.usePrivateDownloadStorage(context)
            updateProgress(request, 0.02f, DownloadStatus.DOWNLOADING)

            try {
                // Lossless when the sheet picked it, or when nobody picked and
                // the listener made it the default. A dub is a YouTube
                // soundtrack the server cannot have, so it never goes there.
                val losslessConfig = LosslessSettings.read(context).takeIf { config ->
                    config.isConfigured && request.audioTrackId == null && (
                        request.audioQuality == ThemePreferences.DOWNLOAD_MUSIC_QUALITY_LOSSLESS ||
                            (request.audioQuality == null && config.offersDownloads && config.downloadByDefault)
                        )
                }
                // YouTube is asked only when it is the source, or once the
                // server has said it has nothing.
                val streamUrl = if (losslessConfig != null) null else youtubeAudioUrl(request)
                val keepLyrics = request.saveLyrics
                    ?: ThemePreferences.saveLyricsWithDownloads(context)

                ensureActive()
                updateProgress(request, 0.1f, DownloadStatus.DOWNLOADING)

                coroutineScope {
                    // These are best-effort enrichments and run under the audio
                    // transfer rather than extending every playlist item by up
                    // to two provider timeouts after its bytes have arrived.
                    val lyricsDeferred = async {
                        if (!keepLyrics) return@async null
                        (lyricsRepository.fetchLyrics(song, allowRemote = !ThemePreferences(context).isLocalOnlyModeEnabled()) as? LyricsResult.Success)
                            ?.toDownloadLyrics()
                            ?.takeIf(String::isNotBlank)
                    }
                    val artworkDeferred = async { loadDownloadArtwork(song) }

                    val losslessFile = losslessConfig?.let { config ->
                        downloadLossless(request, song, config)
                            ?: if (config.downloadFallback) {
                                KLog.i(TAG, "No lossless copy of ${song.title}; saving it from YouTube")
                                null
                            } else {
                                throw LosslessUnavailableException("Not on any of your lossless servers")
                            }
                    }
                    lossless = losslessFile
                    audioTemp = losslessFile?.file
                        ?: downloadStream(request, streamUrl ?: youtubeAudioUrl(request), "music", 0.1f, 0.82f)

                    ensureActive()
                    updateProgress(request, 0.84f, DownloadStatus.DOWNLOADING, finishing = true)

                    val lyrics = runCatching { lyricsDeferred.await() }
                        .onFailure { KLog.w(TAG, "Lyrics unavailable for ${song.title}", it) }
                        .getOrNull()
                    val artwork = runCatching { artworkDeferred.await() }
                        .onFailure { KLog.w(TAG, "Artwork unavailable for ${song.title}", it) }
                        .getOrNull()
                    artworkTemp = artwork?.let(::writeArtworkTemp)

                    ensureActive()
                    updateProgress(request, 0.88f, DownloadStatus.DOWNLOADING, finishing = true)
                    // YouTube's M4A is fragmented, which jaudiotagger will not
                    // tag at all, so every download used to be published with
                    // no title, artist, cover or lyrics in the file (#386).
                    // Rewrite it as an ordinary M4A first (the audio is copied,
                    // not re-encoded); if that fails, tag the original and let
                    // the fallback below publish it untouched, as before.
                    if (isFragmentedMp4(audioTemp!!)) {
                        val plain = File.createTempFile("koda_plain_", ".m4a", context.cacheDir)
                        plainAudioTemp = plain
                        if (!DownloadMuxer.remuxAudio(audioTemp!!, plain) { isActive }) {
                            ensureActive()
                            KLog.w(TAG, "Could not rewrite ${song.title} for tagging; tagging the original")
                            plain.delete()
                            plainAudioTemp = null
                        }
                    }
                    val metadataCopy = DownloadedAudioMetadata.writeCopy(
                        sourceAudio = plainAudioTemp ?: audioTemp!!,
                        tempDirectory = context.cacheDir,
                        song = song,
                        artworkFile = artworkTemp,
                        lyrics = lyrics
                    )
                    taggedAudioTemp = metadataCopy.getOrNull()
                    val audioToPublish = metadataCopy.getOrElse { error ->
                        // Portable tags are enrichment, not the song itself.
                        // In particular, jaudiotagger cannot grow the metadata
                        // atom in every YouTube M4A layout. Keep the untouched
                        // download and publish the companion artwork/lyrics
                        // instead of transferring the same audio three times.
                        KLog.w(
                            TAG,
                            "Portable metadata unavailable for ${song.title}; " +
                                "publishing untouched audio",
                            error
                        )
                        audioTemp!!
                    }

                    ensureActive()
                    updateProgress(request, 0.92f, DownloadStatus.DOWNLOADING, finishing = true)

                    val savedLossless = lossless
                    val audioTarget = if (savedLossless == null) {
                        val audioName = storage.buildFileName(
                            request.title,
                            request.subtitle,
                            DownloadMediaType.MUSIC
                        )
                        storage.createPending(
                            audioName,
                            DownloadMediaType.MUSIC,
                            privateStorage
                        )
                    } else {
                        // Same folder as every song, under its own extension and type.
                        storage.createPendingMusicCompanion(
                            storage.buildMusicCompanionFileName(
                                request.title,
                                request.subtitle,
                                savedLossless.extension
                            ),
                            savedLossless.mimeType,
                            privateStorage
                        )
                    }
                        ?: throw java.io.IOException("Could not create audio storage entry")
                    pendingTargets += audioTarget
                    copyToPending(audioToPublish, audioTarget)

                    val artworkTarget = artworkTemp?.let { cover ->
                        storage.createPrivateMusicArtwork(request.id)?.also { target ->
                            pendingTargets += target
                            copyToPending(cover, target)
                        } ?: throw java.io.IOException("Could not create artwork storage entry")
                    }

                    val lyricsTarget = lyrics?.let { body ->
                        // Private unless the listener asked for .lrc files next
                        // to their songs: a public one is listed under
                        // Documents. Read fresh, at the moment it decides.
                        val beside = !privateStorage &&
                            ThemePreferences.saveLyricsFilesBesideSongs(context)
                        val created = if (beside) {
                            storage.createPendingMusicCompanion(
                                storage.buildMusicCompanionFileName(
                                    request.title,
                                    request.subtitle,
                                    "lrc"
                                ),
                                "text/plain"
                            )
                        } else {
                            storage.createPrivateMusicLyrics(request.id)
                        }
                        created?.also { target ->
                            pendingTargets += target
                            storage.openOutput(target)?.bufferedWriter(Charsets.UTF_8)?.use {
                                it.write(body)
                            } ?: throw java.io.IOException("Could not write lyric storage entry")
                        } ?: throw java.io.IOException("Could not create lyric storage entry")
                    }

                    ensureActive()
                    updateProgress(request, 0.98f, DownloadStatus.DOWNLOADING, finishing = true)

                    // Publish companions first and audio last. A media scanner
                    // can never observe a finished song before everything that
                    // was successfully fetched for it is visible beside it.
                    if (artworkTarget != null && !storage.publish(artworkTarget)) {
                        throw java.io.IOException("Could not publish artwork storage entry")
                    }
                    if (lyricsTarget != null && !storage.publish(lyricsTarget)) {
                        throw java.io.IOException("Could not publish lyric storage entry")
                    }
                    if (!storage.publish(audioTarget)) {
                        throw java.io.IOException("Could not publish audio storage entry")
                    }
                    pendingTargets.clear()

                    val localArtwork = artworkTarget ?: song.albumArtUri
                    val downloaded = song.copy(
                        uri = audioTarget,
                        albumArtUri = localArtwork,
                        thumbnailUrl = artworkTarget?.toString()
                            ?: song.thumbnailUrl
                            ?: song.albumArtUri?.toString(),
                        source = SongSource.LOCAL,
                        lyricsUri = lyricsTarget,
                        dateAdded = System.currentTimeMillis()
                    )
                    _losslessDownloads.value = if (savedLossless != null) {
                        _losslessDownloads.value + (request.id to LosslessDownloadInfo.of(savedLossless))
                    } else {
                        _losslessDownloads.value - request.id
                    }
                    _downloadedSongs.value = _downloadedSongs.value + downloaded
                    saveMetadata()
                }

                finishSuccess(request)
                true
            } catch (e: kotlinx.coroutines.CancellationException) {
                withContext(kotlinx.coroutines.NonCancellable) {
                    pendingTargets.forEach(storage::delete)
                    if (!pausedRequests.containsKey(request.id)) {
                        _downloadingIds.value = _downloadingIds.value - request.id
                        removeProgress(request.id)
                    }
                }
                throw e
            } catch (e: Exception) {
                pendingTargets.forEach(storage::delete)
                throw e
            } finally {
                taggedAudioTemp?.delete()
                plainAudioTemp?.delete()
                artworkTemp?.delete()
                lossless?.file?.delete()
                activeDownloadCalls.remove(request.id)
            }
        }

    /** The YouTube audio this request saves when the lossless server is not the source. */
    private suspend fun youtubeAudioUrl(request: DownloadRequest): String =
        requestedAudioTrack(request)?.url
            ?: youtubeRepository
                .getDownloadAudioStreamUrl(request.id, request.audioQuality)
                .getOrNull()
            ?: throw java.io.IOException("No stream URL for ${request.id}")

    /**
     * The song from the listener's lossless server, as a finished FLAC (or
     * lossless MP4) in the cache directory, or null when the server has no
     * convincing copy of it. Transport failures throw, so [runTask] retries
     * them like any other download.
     *
     * A manifest is fetched segment by segment - each a bounded request, each
     * retried on its own - and joined, then [LosslessAudioFiles] lifts the
     * FLAC out of the MP4 it arrives in. A single file goes through
     * [downloadStream], ranged and resumable like a YouTube download.
     */
    private val losslessHttp by lazy { LosslessTransport(context, client) }

    private suspend fun downloadLossless(
        request: DownloadRequest,
        song: Song,
        config: LosslessConfig,
    ): LosslessAudioFile? {
        // Downloads run one at a time, so any lossless temp still here is a
        // leftover from an attempt that died (a crash, a kill): 70 MB apiece.
        context.cacheDir.listFiles { file -> file.name.startsWith("koda_lossless_") }
            ?.forEach { it.delete() }

        // Played already and kept whole: a copy off the disk, not a transfer.
        LosslessCache.apply(config)
        val prefix = LosslessCache.prefix(config.downloadQuality, request.id)
        val fromCache = File.createTempFile("koda_lossless_kept_", ".bin", context.cacheDir)
        val copied = runCatching {
            fromCache.outputStream().buffered(1 shl 16).use { LosslessCache.copyKept(context, prefix, it) }
        }.getOrDefault(false)
        if (copied) {
            KLog.i(TAG, "Lossless: ${song.title} copied from the lossless cache")
            updateProgress(request, 0.82f, DownloadStatus.DOWNLOADING, finishing = true)
            return finishLossless(fromCache, song)
        }
        fromCache.delete()

        // Every server in rank; each one's failure moves on to the next, and
        // only when none has the song does the caller fall back or give up.
        // A server that could not be asked is not one that lacks the song: if
        // any failed that way and none had it, the attempt fails and is retried
        // rather than settling for YouTube on a passing outage.
        var unanswered = false
        val hit = LosslessServerChain.forSong(
            context, config, song.title, song.artist, song.duration, config.downloadQuality,
            onAttempt = { _, attempt ->
                if (attempt != LosslessAttempt.FOUND && attempt != LosslessAttempt.MISSING) unanswered = true
            }
        ).resolve()
        if (hit == null) {
            if (unanswered) throw java.io.IOException("No lossless server could be asked about ${song.title}")
            return null
        }
        val (server, track, source) = hit
        KLog.i(TAG, "Lossless: ${song.title} -> ${track.title} by ${track.artist} (${track.quality}) from ${server.displayName}")
        updateProgress(request, 0.06f, DownloadStatus.DOWNLOADING)

        val raw = when (source) {
            is LosslessSource.File -> downloadStream(request, source.url, "lossless", 0.06f, 0.8f)
            is LosslessSource.Dash -> {
                val segments = DashManifest.parse(source.manifest, source.url)
                File.createTempFile("koda_lossless_dash_", ".mp4", context.cacheDir).also { target ->
                    try {
                        downloadSegments(request, listOfNotNull(segments.initUrl) + segments.mediaUrls, target, 0.06f, 0.8f)
                    } catch (e: Throwable) {
                        target.delete()
                        throw e
                    }
                }
            }
        }
        kotlinx.coroutines.currentCoroutineContext().ensureActive()
        updateProgress(request, 0.82f, DownloadStatus.DOWNLOADING, finishing = true)
        return finishLossless(raw, song)
    }

    /**
     * The arrived bytes as a file to publish, or null when they are lossy.
     *
     * [scar November 2026] A failure here used to escape as an ordinary
     * exception, so a complete 71 MB download was retried from scratch three
     * times and each copy left behind in the cache. [LosslessAudioFiles] now
     * keeps anything lossless it cannot remux as it came; whatever still goes
     * wrong is logged, the temp deleted, and the attempt fails once.
     */
    private fun finishLossless(raw: File, song: Song): LosslessAudioFile? =
        try {
            LosslessAudioFiles.finish(raw, context.cacheDir)
        } catch (e: LosslessUnavailableException) {
            raw.delete()
            KLog.w(TAG, "Lossless file for ${song.title} refused: ${e.message}")
            null
        } catch (e: Exception) {
            raw.delete()
            throw java.io.IOException("Could not finish the lossless file for ${song.title}", e)
        }

    /**
     * Joins [urls] into [target] in order. Every segment is its own bounded
     * request, registered for pause and cancel like any transfer, and retried a
     * few times before the attempt fails: one dropped segment out of a hundred
     * should not cost the other ninety-nine.
     */
    private suspend fun downloadSegments(
        request: DownloadRequest,
        urls: List<String>,
        target: File,
        fromFraction: Float,
        toFraction: Float,
    ) {
        val buffer = ByteArray(BUFFER_SIZE)
        var written = 0L
        target.outputStream().buffered(1 shl 16).use { out ->
            urls.forEachIndexed { index, url ->
                var attempt = 0
                val segment = java.io.ByteArrayOutputStream()
                while (true) {
                    kotlinx.coroutines.currentCoroutineContext().ensureActive()
                    // A failed try leaves part of the segment behind; start clean.
                    segment.reset()
                    try {
                        val call = losslessHttp.newCall(
                            Request.Builder().url(url)
                                .header("User-Agent", LosslessClient.USER_AGENT)
                                .build()
                        )
                        activeDownloadCalls[request.id] = call
                        kotlinx.coroutines.currentCoroutineContext().ensureActive()
                        call.execute().use { response ->
                            // Not a MediaHttpException: a refusal here is the
                            // lossless server's, and must not re-mint YouTube's
                            // visitorData the way a googlevideo 403 does.
                            if (!response.isSuccessful) {
                                throw java.io.IOException("HTTP ${response.code} for a lossless segment")
                            }
                            val body = response.body ?: throw java.io.IOException("Empty segment")
                            body.byteStream().use { input ->
                                while (true) {
                                    kotlinx.coroutines.currentCoroutineContext().ensureActive()
                                    val read = input.read(buffer)
                                    if (read == -1) break
                                    segment.write(buffer, 0, read)
                                }
                            }
                        }
                        break
                    } catch (e: kotlinx.coroutines.CancellationException) {
                        throw e
                    } catch (e: java.io.IOException) {
                        kotlinx.coroutines.currentCoroutineContext().ensureActive()
                        if (++attempt >= SEGMENT_ATTEMPTS) throw e
                        kotlinx.coroutines.delay(RETRY_BACKOFF_MS / 2 * attempt)
                    }
                }
                out.write(segment.toByteArray())
                written += segment.size()
                val done = index + 1
                // Segments are about equal in length, so the bytes so far
                // scaled by the share of segments done is a fair total.
                val estimatedTotal = written * urls.size / done
                updateProgress(
                    request,
                    fromFraction + (toFraction - fromFraction) * done / urls.size,
                    DownloadStatus.DOWNLOADING,
                    written,
                    estimatedTotal
                )
            }
        }
    }

    /** Decode a bounded, software-backed cover through Coil's shared cache. */
    private suspend fun loadDownloadArtwork(song: Song): Bitmap? {
        val urls = listOfNotNull(song.highResThumbnailUrl, song.thumbnailUrl)
            .distinct()
        for (url in urls) {
            val drawable = runCatching {
                context.imageLoader.execute(
                    ImageRequest.Builder(context)
                        .data(url)
                        .size(DOWNLOAD_ARTWORK_SIZE_PX, DOWNLOAD_ARTWORK_SIZE_PX)
                        .allowHardware(false)
                        .build()
                ).drawable
            }.getOrNull() ?: continue

            return (drawable as? BitmapDrawable)?.bitmap
                ?: drawable.toBitmap(DOWNLOAD_ARTWORK_SIZE_PX, DOWNLOAD_ARTWORK_SIZE_PX)
        }
        return null
    }

    private fun writeArtworkTemp(bitmap: Bitmap): File {
        val file = File.createTempFile("koda_cover_", ".jpg", context.cacheDir)
        val written = file.outputStream().use { out ->
            bitmap.compress(Bitmap.CompressFormat.JPEG, DOWNLOAD_ARTWORK_JPEG_QUALITY, out)
        }
        if (!written) {
            file.delete()
            throw java.io.IOException("Could not encode album artwork")
        }
        return file
    }

    /**
     * The soundtrack [request] asked for, re-resolved for this attempt, or null
     * for the original. A track that has gone from the list, or that YouTube
     * now serves only as WebM (which neither the MP4 muxer nor an `.m4a` can
     * hold), falls back to the original rather than failing the download: a
     * file in the original language beats no file.
     */
    private suspend fun requestedAudioTrack(
        request: DownloadRequest,
        streams: VideoStreamResult? = null,
    ): YouTubeAudioTrack? {
        val id = request.audioTrackId ?: return null
        // A failed lookup is treated like a missing track: the caller then
        // takes its ordinary path, so an audio-only dub still saves the
        // original instead of failing outright. Cancellation still propagates.
        val resolved = streams ?: try {
            youtubeRepository.getVideoStreamResult(request.id)
        } catch (e: kotlin.coroutines.cancellation.CancellationException) {
            throw e
        } catch (e: Exception) {
            KLog.w(TAG, "Could not look up audio track $id for ${request.title}; keeping the original", e)
            return null
        }
        val tracks = resolved.audioTracks
        val track = tracks.firstOrNull { it.id == id }
        return when {
            track == null -> {
                KLog.w(TAG, "Audio track $id is gone for ${request.title}; keeping the original")
                null
            }
            !track.isMp4Audio -> {
                KLog.w(TAG, "Audio track $id for ${request.title} is not AAC; keeping the original")
                null
            }
            else -> track
        }
    }

    private fun copyToPending(source: File, target: Uri) {
        val output = storage.openOutput(target)
            ?: throw java.io.IOException("Could not open storage entry")
        output.use { out -> source.inputStream().use { input -> input.copyTo(out) } }
    }

    /**
     * One video download attempt.
     *
     * YouTube serves a single ready-made file only at 360p; everything better
     * is video-only plus a separate audio stream, so the good path downloads
     * both to the cache and remuxes them into the final MP4 (see
     * [DownloadMuxer]). If no adaptive pair is usable - or the MP4 muxer
     * rejects the codec - it falls back to whatever progressive stream exists
     * so the user gets a file rather than an error.
     */
    private suspend fun attemptVideoDownload(request: DownloadRequest): Boolean =
        withContext(Dispatchers.IO) {
            var pendingTarget: Uri? = null
            var videoTemp: File? = null
            var audioTemp: File? = null
            val privateStorage = ThemePreferences.usePrivateDownloadStorage(context)
            updateProgress(request, 0.02f, DownloadStatus.DOWNLOADING)

            try {
                val streams = youtubeRepository.getVideoStreamResult(request.id)
                val qualities = streams.qualities
                if (qualities.isEmpty()) throw java.io.IOException("No streams for ${request.id}")

                ensureActive()

                // MP4-container entries only: the muxer will not accept VP9 or
                // Opus, which is what the webm ladder carries.
                val mp4Candidates = qualities.filter {
                    !it.isDASH && it.audioUrl != null && it.isMp4DownloadCompatible
                }
                // The list is sorted highest-first, so "auto" is the head and a
                // requested label resolves to the best entry at or below its
                // height (a picked quality can vanish between the sheet's fetch
                // and this re-resolution), else the lowest available.
                val targetLabel = request.qualityLabel
                    ?: ThemePreferences.currentDownloadVideoQuality(context)
                fun height(label: String): Int =
                    label.takeWhile { it.isDigit() }.toIntOrNull() ?: 0
                val adaptive = if (targetLabel == ThemePreferences.VIDEO_QUALITY_AUTO) {
                    mp4Candidates.firstOrNull()
                } else {
                    mp4Candidates.firstOrNull { height(it.resolution) in 1..height(targetLabel) }
                        ?: mp4Candidates.lastOrNull { height(it.resolution) > 0 }
                        ?: mp4Candidates.firstOrNull()
                }
                val progressive = qualities.firstOrNull {
                    !it.isDASH && it.audioUrl == null && it.isMp4Container
                }

                val chosen = adaptive ?: progressive
                    ?: throw java.io.IOException("No downloadable stream for ${request.id}")

                // The soundtrack picked in the sheet replaces the pair's audio
                // half, the same swap the player makes. A progressive file has
                // no half to replace, so it keeps the audio it was muxed with.
                val dub = requestedAudioTrack(request, streams)
                val audioUrl = chosen.audioUrl?.let { original -> dub?.url ?: original }
                if (request.audioTrackId != null && chosen.audioUrl == null) {
                    KLog.w(TAG, "Only a progressive stream for ${request.title}; keeping its own audio")
                }

                val fileName =
                    storage.buildFileName(request.title, request.subtitle, DownloadMediaType.VIDEO)
                val target = storage.createPending(
                    fileName,
                    DownloadMediaType.VIDEO,
                    privateStorage
                )
                    ?: throw java.io.IOException("Could not create storage entry")
                pendingTarget = target

                var muxed = false

                if (audioUrl != null) {
                    // Two transfers, then a remux. Progress is split so the bar
                    // reflects real work: video is the bulk, audio a slice, and
                    // the tail is the mux.
                    videoTemp = downloadStream(request, chosen.url, "video", 0.05f, 0.70f)
                    ensureActive()
                    audioTemp = downloadStream(request, audioUrl, "audio", 0.70f, 0.88f)
                    ensureActive()

                    updateProgress(request, 0.9f, DownloadStatus.DOWNLOADING, finishing = true)

                    // The remux of a long video runs for a while and blocks, so
                    // it is told when to stop: otherwise Cancel did nothing
                    // visible until the whole file had been written.
                    muxed = context.contentResolver.openFileDescriptor(target, "rw")?.use { pfd ->
                        DownloadMuxer.mux(videoTemp, audioTemp, pfd.fileDescriptor) { isActive }
                    } ?: false
                    // A stopped remux reports false like a refused codec does,
                    // and must not go on to the progressive fallback.
                    ensureActive()

                    if (!muxed) {
                        KLog.w(TAG, "Mux failed for ${request.title}, falling back to progressive")
                    }
                }

                if (!muxed) {
                    val fallback = progressive
                        ?: throw java.io.IOException("Mux failed and no progressive stream")
                    // Re-create the row: a failed mux may have written a partial
                    // container into the existing one.
                    storage.delete(target)
                    val retryTarget = storage.createPending(
                        fileName,
                        DownloadMediaType.VIDEO,
                        privateStorage
                    )
                        ?: throw java.io.IOException("Could not recreate storage entry")
                    pendingTarget = retryTarget

                    val progressiveFile = downloadStream(request, fallback.url, "muxed", 0.1f, 0.98f)
                    ensureActive()
                    copyToPending(progressiveFile, retryTarget)
                    ensureActive()
                    storage.publish(retryTarget)
                    recordVideo(request, retryTarget, fallback.resolution)
                    pendingTarget = null
                } else {
                    ensureActive()
                    storage.publish(target)
                    recordVideo(request, target, chosen.resolution)
                    pendingTarget = null
                }

                // The video is done once it is published and recorded, so the
                // row finishes here. With the captions fetched first it sat in
                // "In progress" beside its own entry under Downloaded, and a
                // pause in that window left a paused row for a finished file
                // that nothing could resume.
                finishSuccess(request)
                saveCaptions(request)
                saveChapters(request)
                true
            } catch (e: kotlinx.coroutines.CancellationException) {
                cleanUpCancelled(request, pendingTarget)
                throw e
            } catch (e: Exception) {
                pendingTarget?.let { storage.delete(it) }
                throw e
            } finally {
                activeDownloadCalls.remove(request.id)
            }
        }

    /**
     * Stream [url] into a session checkpoint, reporting progress scaled into
     * [fromFraction]..[toFraction] of the overall download. Fetches in
     * bounded ranged chunks: googlevideo paces open-ended requests to
     * roughly the media bitrate, which made downloads crawl at playback
     * speed (same server behavior ChunkedStreamDataSource works around for
     * playback). The User-Agent must match the URL's issuing client
     * (`?c=` param) or googlevideo answers 403. Throws on a truncated
     * transfer so a short read is never published as a complete file.
     */
    private suspend fun downloadStream(
        request: DownloadRequest,
        url: String,
        role: String,
        fromFraction: Float,
        toFraction: Float
    ): File {
        val identity = videoPlaybackCacheKey(request.id, VideoPlaybackCacheStream.MUXED, url, role)
        val checkpoint = checkpoints.get(request.id, role, identity)
        if (checkpoint.complete && checkpoint.file.exists()) return checkpoint.file
        val userAgent = YouTubeRepository.uaForPlaybackUri(Uri.parse(url))
        val buffer = ByteArray(BUFFER_SIZE)
        val span = toFraction - fromFraction
        var position = checkpoint.file.length()
        var totalBytes = checkpoint.totalBytes
        java.io.RandomAccessFile(checkpoint.file, "rw").use { out ->
            out.seek(position)
            while (totalBytes <= 0 || position < totalBytes) {
                kotlinx.coroutines.currentCoroutineContext().ensureActive()
                val call = (if (role == "lossless") losslessHttp else client).newCall(
                    Request.Builder().url(url)
                        .header("User-Agent", userAgent)
                        .header("Range", "bytes=$position-${position + DOWNLOAD_CHUNK_BYTES - 1}")
                        .build()
                )
                activeDownloadCalls[request.id] = call
                // Close the registration race with pause/cancel on the main thread.
                kotlinx.coroutines.currentCoroutineContext().ensureActive()
                call.execute().use { response ->
                    if (response.code == 416 && position > 0 &&
                        parseContentRangeTotal(response.header("Content-Range")) == position) {
                        totalBytes = position
                        return@use
                    }
                    if (!response.isSuccessful) throw MediaHttpException(response.code, url)
                    val body = response.body ?: throw java.io.IOException("Empty body")
                    val ranged = response.code == 206
                    if (ranged) {
                        val start = response.header("Content-Range")
                            ?.substringAfter("bytes ")?.substringBefore('-')?.toLongOrNull()
                        if (start != position) throw java.io.IOException("Unexpected range start")
                        totalBytes = parseContentRangeTotal(response.header("Content-Range")) ?: -1L
                    } else {
                        // Servers may ignore Range. Replace rather than appending
                        // a second copy of the beginning to a partial file.
                        position = 0L
                        out.setLength(0L)
                        out.seek(0L)
                        totalBytes = body.contentLength()
                    }
                    checkpoint.totalBytes = totalBytes
                    var chunkBytes = 0L
                    body.byteStream().use { input ->
                        while (true) {
                            kotlinx.coroutines.currentCoroutineContext().ensureActive()
                            val read = input.read(buffer)
                            if (read == -1) break
                            out.write(buffer, 0, read)
                            position += read
                            chunkBytes += read
                            if (totalBytes > 0 && position > totalBytes) {
                                out.setLength(0L)
                                throw java.io.IOException("Media exceeds declared length")
                            }
                            val fraction = if (totalBytes > 0) {
                                fromFraction + position.toFloat() / totalBytes * span
                            } else fromFraction + span / 2f
                            updateProgress(request, fraction, DownloadStatus.DOWNLOADING, position, totalBytes)
                        }
                    }
                    if (chunkBytes == 0L && (totalBytes <= 0L || position < totalBytes)) {
                        throw java.io.IOException("Media transfer made no progress")
                    }
                    if (!ranged && totalBytes <= 0L) totalBytes = position
                    if (ranged && totalBytes <= 0L) throw java.io.IOException("Missing range total")
                }
            }
        }
        checkpoint.totalBytes = totalBytes
        checkpoint.complete = true
        return checkpoint.file
    }

    /**
     * Ask googlevideo for one bounded byte and read the total from
     * Content-Range. This keeps the size preview cheap and preserves the
     * repository-wide rule that media URLs are never fetched open-ended.
     */
    private suspend fun remoteMediaSize(url: String): Long? {
        val call = client.newCall(
            Request.Builder()
                .url(url)
                .header("User-Agent", YouTubeRepository.uaForPlaybackUri(Uri.parse(url)))
                .header("Range", "bytes=0-0")
                .build()
        )
        // The download sheets hold their button until this answers, and the
        // transfer client waits 30s to connect and 60s to read. Enqueued rather
        // than executed so the budget and a changed quality pill really end the
        // request: a timeout around a blocking execute() only fires once the
        // call has returned by itself.
        return kotlinx.coroutines.withTimeoutOrNull(SIZE_PROBE_TIMEOUT_MS) {
            kotlinx.coroutines.suspendCancellableCoroutine { continuation ->
                continuation.invokeOnCancellation { call.cancel() }
                call.enqueue(object : okhttp3.Callback {
                    override fun onFailure(call: okhttp3.Call, e: java.io.IOException) {
                        continuation.resumeWith(Result.success(null))
                    }

                    override fun onResponse(call: okhttp3.Call, response: okhttp3.Response) {
                        val size = response.use {
                            when {
                                !it.isSuccessful -> null
                                it.code == 206 -> parseContentRangeTotal(it.header("Content-Range"))
                                else -> it.body?.contentLength()?.takeIf { length -> length > 0L }
                            }
                        }
                        continuation.resumeWith(Result.success(size))
                    }
                })
            }
        }
    }

    /**
     * A googlevideo media fetch that came back with a non-2xx status, carrying
     * the code so [runTask] can tell a refusal apart from an ordinary transport
     * failure. Plain IOException would flatten that back into a message string.
     * [url] traces a refusal to the visitorData that signed it.
     */
    private class MediaHttpException(val code: Int, val url: String) : java.io.IOException("HTTP $code")

    /**
     * googlevideo refusing to serve the media, which is the flagged-token
     * signature rather than anything wrong with this download; null for any
     * other failure. Walks the cause chain: the muxing path wraps failures on
     * its way out.
     */
    private fun mediaForbidden(error: Throwable?): MediaHttpException? {
        var cause: Throwable? = error
        while (cause != null) {
            if (cause is MediaHttpException && cause.code == 403) return cause
            cause = cause.cause
        }
        return null
    }

    /** Total size out of a "bytes 0-1023/4096" Content-Range; null when absent. */
    private fun parseContentRangeTotal(contentRange: String?): Long? =
        contentRange?.substringAfterLast('/')?.toLongOrNull()?.takeIf { it > 0 }

    /**
     * Keep the video's caption tracks beside it, so they are there offline.
     *
     * After the video is published and recorded, and best-effort throughout:
     * the download is the video, and a caption track that will not fetch must
     * never turn a finished file into a failed download. The track list is
     * normally already in memory - the stream resolution a few lines up reads
     * the same /player response - so this costs one small request per track.
     *
     * Which tracks is the user's choice where the download sheet asked for
     * one, and [DownloadedCaptionStore.preferredTracks] where nothing did.
     */
    /**
     * The video's chapters, kept beside its captions so they show when it is
     * played offline. One `/next`, made only for a finished download.
     */
    private suspend fun saveChapters(request: DownloadRequest) {
        try {
            val chapters = youtubeRepository.getWatchNextData(request.id).chapters
            captionStore.saveChapters(request.id, chapters)
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            KLog.w(TAG, "Chapters not saved for ${request.title}: ${e.message}")
        }
    }

    private suspend fun saveCaptions(request: DownloadRequest) {
        val chosen = request.captionKeys
        // The user was asked and wanted none.
        if (chosen != null && chosen.isEmpty()) return
        try {
            val available = youtubeRepository.getCaptionTracks(request.id)
            if (available.isEmpty()) return
            val wanted = if (chosen != null) {
                available.filter { DownloadedCaptionStore.keyOf(it) in chosen }
            } else {
                val locales = context.resources.configuration.locales
                DownloadedCaptionStore.preferredTracks(
                    available = available,
                    savedLanguage = ThemePreferences(context).getCaptionLanguageCode(),
                    deviceLanguages = (0 until locales.size()).map { locales[it].language },
                )
            }
            var saved = 0
            for (track in wanted) {
                kotlinx.coroutines.currentCoroutineContext().ensureActive()
                val vtt = youtubeRepository.getCaptionVtt(track) ?: continue
                captionStore.save(request.id, track, vtt)
                saved++
            }
            KLog.d(TAG, "Saved $saved of ${wanted.size} wanted caption tracks for ${request.title}")
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            KLog.w(TAG, "Captions not saved for ${request.title}: ${e.message}")
        }
    }

    private fun recordVideo(request: DownloadRequest, uri: Uri, quality: String?) {
        _downloadedVideos.value = _downloadedVideos.value + DownloadedVideo(
            id = request.id,
            title = request.title,
            channelName = request.subtitle,
            uri = uri,
            thumbnailUrl = request.thumbnailUrl,
            durationMs = request.durationMs,
            quality = quality
        )
        saveVideoMetadata()
    }

    private fun finishSuccess(request: DownloadRequest) {
        pausedRequests.remove(request.id)
        updateProgress(request, 1f, DownloadStatus.DOWNLOADED)
        _downloadingIds.value = _downloadingIds.value - request.id
        removeProgressAfterCompletion(request.id)
        KLog.d(TAG, "Downloaded ${request.title}")
    }

    /**
     * NonCancellable: the job is already cancelled, so a plain suspend cleanup
     * here would itself be cancelled and leak the pending row.
     */
    private suspend fun cleanUpCancelled(request: DownloadRequest, pendingTarget: Uri?) {
        withContext(kotlinx.coroutines.NonCancellable) {
            pendingTarget?.let { storage.delete(it) }
            if (!pausedRequests.containsKey(request.id)) {
                _downloadingIds.value = _downloadingIds.value - request.id
                removeProgress(request.id)
            }
        }
    }

    /**
     * Clear a finished download from the progress map after a beat, so the UI
     * shows the completed state briefly instead of the row vanishing.
     * Deliberately not tied to the task's job, which is about to end.
     */
    private fun removeProgressAfterCompletion(songId: String) {
        repositoryScope.launch {
            kotlinx.coroutines.delay(COMPLETION_LINGER_MS)
            val entry = _downloadProgress.value[songId]
            if (entry?.status == DownloadStatus.DOWNLOADED) {
                val current = _downloadProgress.value.toMutableMap()
                current.remove(songId)
                _downloadProgress.value = current
            }
        }
    }

    /**
     * Cancel a queued or in-flight download. Safe to call for an id that is
     * neither.
     */
    fun pauseDownload(id: String) {
        repositoryScope.launch {
            queueMutex.withLock {
                val entry = _downloadProgress.value[id] ?: return@withLock
                if (entry.status != DownloadStatus.DOWNLOADING && entry.status != DownloadStatus.QUEUED) return@withLock
                pausedRequests[id] = entry.request
                _downloadQueue.value = _downloadQueue.value.filterNot { it.id == id }
                updateProgress(entry.request, entry.progress, DownloadStatus.PAUSED, entry.bytesDownloaded, entry.totalBytes)
                if (activeId == id) {
                    activeJob?.cancel()
                    activeDownloadCalls[id]?.cancel()
                }
            }
        }
    }

    fun resumeDownload(id: String) {
        repositoryScope.launch {
            // Let the old task close files before a new one can append to them.
            val stopping = queueMutex.withLock { activeJob.takeIf { activeId == id } }
            stopping?.join()
            val request = queueMutex.withLock {
                if (activeId == id && activeJob?.isCompleted == true) activeId = null
                pausedRequests.remove(id)
            } ?: return@launch
            enqueue(listOf(request))
        }
    }

    fun cancelDownload(songId: String) {
        KLog.d(TAG, "Cancelling download for $songId")

        repositoryScope.launch {
            val wasQueued = queueMutex.withLock {
                pausedRequests.remove(songId)
                val before = _downloadQueue.value
                val after = before.filterNot { it.id == songId }
                _downloadQueue.value = after
                before.size != after.size
            }

            if (!wasQueued && songId == activeId) {
                // Cancel the HTTP call as well as the job: a blocking read on
                // the socket will not notice job cancellation on its own.
                activeDownloadCalls[songId]?.cancel()
                activeJob?.cancel()
            }

            val stopping = activeJob.takeIf { activeId == songId }
            stopping?.join()
            checkpoints.remove(songId)
            _downloadingIds.value = _downloadingIds.value - songId
            removeProgress(songId)
        }
    }

    /** Cancel everything, queued and active. */
    fun cancelAll() {
        repositoryScope.launch {
            val cleared = queueMutex.withLock {
                val queued = _downloadQueue.value + pausedRequests.values
                pausedRequests.clear()
                _downloadQueue.value = emptyList()
                queued
            }
            cleared.forEach { removeProgress(it.id); checkpoints.remove(it.id) }
            activeId?.let { id ->
                activeDownloadCalls[id]?.cancel()
                activeJob?.cancel()
                removeProgress(id)
            }
            _downloadingIds.value = emptySet()
        }
    }

    /** Re-queue a download that previously failed. */
    fun retryDownload(request: DownloadRequest) {
        repositoryScope.launch {
            removeProgress(request.id)
            enqueue(listOf(request))
        }
    }

    /** Delete a completed video download. */
    fun deleteVideoDownload(videoId: String) {
        val current = _downloadedVideos.value
        val video = current.find { it.id == videoId } ?: return
        storage.delete(video.uri)
        captionStore.delete(videoId)
        _downloadedVideos.value = current - video
        saveVideoMetadata()
    }

    fun deleteDownload(songId: String) {
        val currentList = _downloadedSongs.value.toMutableList()
        val songToDelete = currentList.find { it.id == songId } ?: return

        songToDelete.uri?.let { uri ->
            if (uri.scheme == "file") {
                // Legacy entry that never made it through migration.
                uri.path?.let { File(it).delete() }
            } else {
                storage.delete(uri)
            }
        }
        listOfNotNull(songToDelete.albumArtUri, songToDelete.lyricsUri)
            .filter(storage::isMusicCompanion)
            .forEach(storage::delete)

        currentList.remove(songToDelete)
        _downloadedSongs.value = currentList
        _losslessDownloads.value = _losslessDownloads.value - songId
        saveMetadata()
        pruneEmptyDownloadedPlaylists()
    }

    fun isDownloaded(songId: String): Boolean {
        return _downloadedSongs.value.any { it.id == songId }
    }
    
    fun getDownloadStatus(songId: String): DownloadStatus {
        if (isDownloaded(songId)) return DownloadStatus.DOWNLOADED
        // The progress map distinguishes queued from in-flight from failed;
        // downloadingIds only says "somewhere in the pipeline".
        _downloadProgress.value[songId]?.let { return it.status }
        if (_downloadingIds.value.contains(songId)) return DownloadStatus.QUEUED
        return DownloadStatus.NOT_DOWNLOADED
    }
    
    /**
     * A song the user already had on the device, as opposed to one Koda
     * downloaded. Previously inferred from the file living outside filesDir,
     * which stopped working once downloads moved to shared storage - our own
     * downloads are outside filesDir now too. Membership in the downloaded set
     * is the direct question.
     */
    fun isLocalOriginal(song: Song): Boolean {
        return song.source == SongSource.LOCAL && !isDownloaded(song.id)
    }

    fun clearFailedDownloads() {
        val current = _downloadProgress.value.toMutableMap()
        current.entries.removeAll { it.value.status == DownloadStatus.FAILED }
        _downloadProgress.value = current
    }
}

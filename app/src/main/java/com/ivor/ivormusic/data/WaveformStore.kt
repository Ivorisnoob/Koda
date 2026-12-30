package com.ivor.ivormusic.data

import android.content.Context
import android.content.SharedPreferences
import android.os.SystemClock
import com.ivor.ivormusic.util.KLog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.File
import java.io.IOException
import java.security.MessageDigest

/**
 * Measured waveforms, keyed by song id.
 *
 * Process-wide, and deliberately not an entry on invariant 6's list, for the
 * reason [com.ivor.ivormusic.service.VisualizerBus] is not one: it holds no user data and
 * nothing a person chose. It is a derived cache of what songs sound like, rebuilt by
 * playing them, so losing it costs one listen rather than anything a backup should carry.
 * It still has to be shared, because [com.ivor.ivormusic.service.MusicService] writes it
 * from its own process-level holder while the player UI reads it from another.
 *
 * **One small file per song**, in the folder Android leaves out of backups. [scar December
 * 2026] They were rows in one preference file, which is read whole on first use and written
 * whole on every save, and whose limit only counted the songs met since the app started, so
 * the file grew for as long as Koda was installed.
 *
 * **A downloaded song keeps its waveform for as long as it is downloaded.** Everything else
 * shares [MAX_STORED] places, and the ones not looked at for longest go first.
 *
 * Keyed by song id and not by queue occurrence: the same song in two playlists is the same
 * audio, and its shape should be there the second time it is reached.
 */
object WaveformStore {

    private const val FOLDER = "waveforms"

    /** Where waveforms were kept before each had its own file. See [adoptLegacy]. */
    private const val LEGACY_PREFS_NAME = "ivor_music_waveforms"

    /** Songs kept on disk besides the downloads. Under a kilobyte each. */
    private const val MAX_STORED = 1_000

    private const val MAX_IN_MEMORY = 64

    /** Listing the folder on every save would cost more than the save. */
    private const val PRUNE_EVERY_WRITES = 50

    /** Persisting on every sample would write several times a second for no benefit. */
    private const val FLUSH_INTERVAL_MS = 15_000L

    /** Enough of a song measured to draw it as a whole one. See [readySnapshot]. */
    private const val READY_COVERAGE = 0.9f

    /** One writer, so two saves of a song cannot land in the wrong order. */
    private val writer = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(1))

    private val lock = Any()

    private val cache = object : LinkedHashMap<String, WaveformEnvelope>(MAX_IN_MEMORY, .75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, WaveformEnvelope>?): Boolean =
            size > MAX_IN_MEMORY
    }

    /** Grown since they were last saved. Held here too, so leaving [cache] cannot lose one. */
    private val dirty = HashMap<String, WaveformEnvelope>()
    private var lastFlushMs = 0L
    private var legacyChecked = false
    private var legacy: SharedPreferences? = null

    /** Only touched by [writer]. */
    private var writesUntilPrune = 0

    private val _version = MutableStateFlow(0)

    /** Bumped when a song's envelope is ready to draw, so the bar can pick it up. */
    val version: StateFlow<Int> = _version.asStateFlow()

    /** The stored envelope for [songId], loading it from disk on first ask. Never null once asked. */
    fun envelope(context: Context, songId: String): WaveformEnvelope {
        synchronized(lock) { cache[songId] ?: dirty[songId] }?.let { return it }
        val envelope = load(context.applicationContext, songId) ?: WaveformEnvelope.empty()
        return synchronized(lock) { cache.getOrPut(songId) { dirty[songId] ?: envelope } }
    }

    /**
     * Fold one measured peak into a song's envelope. Cheap enough for a 100ms sampler.
     *
     * A song [WaveformAnalyzer] has already measured end to end is left alone. The two paths
     * measure different signals - the file's own PCM against what the sink was handed after
     * gain and normalisation - so letting a listening sample raise a bucket of an analysed
     * envelope would slowly pull one song's shape out of shape across replays, and there is
     * nothing it could add to an envelope that is already whole.
     */
    fun record(context: Context, songId: String, fraction: Float, peak: Float) {
        if (songId.isBlank()) return
        val envelope = envelope(context, songId)
        if (envelope.isComplete) return
        if (!envelope.record(fraction, peak)) return
        synchronized(lock) { dirty[songId] = envelope }
        // Not before it can be drawn: the bar would wake ten times a second to be told no.
        if (envelope.coverage >= READY_COVERAGE) _version.update { it + 1 }
    }

    /** Whether this song has been measured end to end, so nothing needs to measure it again. */
    fun isComplete(context: Context, songId: String): Boolean =
        songId.isNotBlank() && envelope(context, songId).isComplete

    /**
     * A frozen copy of [songId]'s envelope once it covers enough of the song to draw as a whole
     * one, or null while it does not.
     *
     * The threshold is not 100%: [WaveformEnvelope.bars] interpolates gaps, so a song the live
     * sampler measured across a couple of pauses reads as one continuous waveform well before
     * every bucket has been visited, and holding out for the last few would leave a plain bar
     * on a song whose shape is plainly known. An analysed envelope is complete and passes on
     * its first ask.
     */
    fun readySnapshot(context: Context, songId: String): WaveformEnvelope? =
        envelope(context, songId).takeIf { it.coverage >= READY_COVERAGE }?.snapshot()

    /**
     * The same, from memory alone.
     *
     * The seek bar asks this first, during composition, because reaching disk there would be a
     * blocking read on the frame that opens the player - and because a song whose envelope is
     * only found one frame later makes the whole progress row shrink and grow again as the
     * waveform layout arrives late. [MusicService][com.ivor.ivormusic.service.MusicService]
     * loads the playing song's envelope when it starts sampling it, so by the time anybody can
     * see the bar the answer is normally already here.
     */
    fun cachedReadySnapshot(songId: String): WaveformEnvelope? =
        synchronized(lock) { cache[songId] }
            ?.takeIf { it.coverage >= READY_COVERAGE }
            ?.snapshot()

    /**
     * Replace a song's envelope with one measured in a single pass, and persist it now.
     *
     * Saved at once rather than left to [flushIfDue] because this is the expensive
     * measurement: it cost a decode of the whole track, and losing it to a process death
     * minutes later means paying for it again.
     */
    fun publish(context: Context, songId: String, envelope: WaveformEnvelope) {
        if (songId.isBlank()) return
        synchronized(lock) {
            cache[songId] = envelope
            dirty[songId] = envelope
        }
        flushIfDue(context, force = true)
        // Atomic: this arrives from the analyzer's thread while the sampler bumps from another.
        _version.update { it + 1 }
    }

    /**
     * Write out at most every [FLUSH_INTERVAL_MS]; safe to call from the sampler each tick.
     * The writing itself happens on [writer], since the sampler lives on the player's thread.
     */
    fun flushIfDue(context: Context, nowMs: Long = SystemClock.uptimeMillis(), force: Boolean = false) {
        val grown = synchronized(lock) {
            if (dirty.isEmpty()) return
            if (!force && nowMs - lastFlushMs < FLUSH_INTERVAL_MS) return
            lastFlushMs = nowMs
            HashMap(dirty)
        }
        val app = context.applicationContext
        writer.launch {
            grown.forEach { (songId, envelope) ->
                val text = envelope.encodeToString()
                write(app, songId, text)
                // Forgotten only now, so [envelope] can always reach it, and only if it
                // did not grow again meanwhile.
                synchronized(lock) {
                    if (dirty[songId] === envelope && envelope.encodeToString() == text) dirty.remove(songId)
                }
            }
            pruneIfDue(app)
        }
    }

    private fun folder(context: Context) = File(context.noBackupFilesDir, FOLDER)

    /** Hashed, because a song id can be anything, including longer than a file name may be. */
    private fun fileName(songId: String): String =
        MessageDigest.getInstance("SHA-1").digest(songId.toByteArray())
            .joinToString("") { "%02x".format(it) }

    private fun load(context: Context, songId: String): WaveformEnvelope? {
        if (songId.isBlank()) return null
        val file = File(folder(context), fileName(songId))
        // A file cut short is not a whole envelope, so it reads as none and is measured again.
        val stored = try {
            if (file.exists()) WaveformEnvelope.decodeFromString(file.readText()) else null
        } catch (e: IOException) {
            KLog.w(TAG, "Could not read a waveform", e)
            null
        }
        if (stored != null) {
            // What the prune goes by: used now, so among the last to go.
            writer.launch { file.setLastModified(System.currentTimeMillis()) }
            return stored
        }
        return WaveformEnvelope.decodeFromString(adoptLegacy(context)?.getString(songId, null))
    }

    private fun write(context: Context, songId: String, text: String) {
        try {
            val folder = folder(context).apply { mkdirs() }
            File(folder, fileName(songId)).writeText(text)
            writesUntilPrune--
        } catch (e: IOException) {
            // A waveform is decoration; failing to store one must never disturb playback.
            KLog.w(TAG, "Could not persist a waveform", e)
        }
    }

    private fun pruneIfDue(context: Context) {
        if (writesUntilPrune > 0) return
        writesUntilPrune = PRUNE_EVERY_WRITES
        val files = folder(context).listFiles() ?: return
        if (files.size <= MAX_STORED) return
        val downloads = DownloadRepository.getInstance(context).downloadedSongs.value
            .mapTo(HashSet()) { fileName(it.id) }
        files.filter { it.name !in downloads }
            .map { it to it.lastModified() }
            .sortedByDescending { it.second }
            .drop(MAX_STORED)
            .forEach { (file, _) -> file.delete() }
    }

    /**
     * The old preference file while it still exists, moving it into [folder] on first sight.
     *
     * Moved rather than dropped: measuring every known song again is the very work this
     * store saves. Until the move is done a song is still found here.
     */
    private fun adoptLegacy(context: Context): SharedPreferences? = synchronized(lock) {
        if (legacyChecked) return legacy
        legacyChecked = true
        val file = File(context.applicationInfo.dataDir, "shared_prefs/$LEGACY_PREFS_NAME.xml")
        if (!file.exists()) return null
        val old = context.getSharedPreferences(LEGACY_PREFS_NAME, Context.MODE_PRIVATE)
        legacy = old
        writer.launch {
            old.all.forEach { (songId, value) ->
                val text = value as? String ?: return@forEach
                if (WaveformEnvelope.decodeFromString(text) == null) return@forEach
                if (!File(folder(context), fileName(songId)).exists()) write(context, songId, text)
            }
            synchronized(lock) { legacy = null }
            context.deleteSharedPreferences(LEGACY_PREFS_NAME)
            pruneIfDue(context)
        }
        old
    }

    private const val TAG = "Waveform"
}

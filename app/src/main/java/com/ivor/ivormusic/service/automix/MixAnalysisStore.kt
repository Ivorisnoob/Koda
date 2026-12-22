package com.ivor.ivormusic.service.automix

import android.content.Context
import com.ivor.ivormusic.util.KLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.io.File
import java.util.Collections
import java.util.LinkedHashMap

/**
 * AutoMix's measurements, one file per song, kept so a song is analysed once
 * and not once per play (as on iOS, `<storage>/AutoMix/<id>.json`).
 *
 * In the no-backup folder: every row can be measured again from the audio,
 * and a restored set would only be stale weight. A row whose
 * [MixAnalysis.version] is not the current one is ignored and measured again.
 *
 * [peek] is the playback hot path and answers from memory only; [get] loads a
 * row from disk into memory, which the profiler does for every song it is
 * asked about, so a song measured in an earlier session is in memory by the
 * time its transition is planned.
 */
internal class MixAnalysisStore(context: Context) {
    private val directory = File(context.applicationContext.noBackupFilesDir, "automix")

    /**
     * The rows read or measured lately, newest kept: every song played was
     * added here for the rest of the session before, and each holds its level
     * over the whole song. The queue around the playing song is always far
     * fewer than [MEMORY_ROWS]; an older row is read from disk again if asked.
     */
    private val memory: MutableMap<String, MixAnalysis> = Collections.synchronizedMap(
        object : LinkedHashMap<String, MixAnalysis>(64, 0.75f, true) {
            override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, MixAnalysis>): Boolean =
                size > MEMORY_ROWS
        }
    )
    private val json = Json {
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    fun peek(id: String): MixAnalysis? = memory[id]

    suspend fun get(id: String): MixAnalysis? {
        memory[id]?.let { return it }
        val loaded = withContext(Dispatchers.IO) {
            runCatching {
                val file = file(id)
                if (!file.exists()) return@runCatching null
                json.decodeFromString(MixAnalysis.serializer(), file.readText())
                    .takeIf { it.version == MixAnalysis.CURRENT_VERSION }
            }.getOrNull()
        } ?: return null
        memory[id] = loaded
        return loaded
    }

    suspend fun put(id: String, analysis: MixAnalysis) {
        memory[id] = analysis
        withContext(Dispatchers.IO) {
            runCatching {
                directory.mkdirs()
                val target = file(id)
                val temporary = File(directory, target.name + ".tmp")
                temporary.writeText(json.encodeToString(MixAnalysis.serializer(), analysis))
                if (!temporary.renameTo(target)) {
                    target.delete()
                    temporary.renameTo(target)
                }
            }.onFailure { KLog.w(TAG, "Could not save the AutoMix analysis of $id", it) }
        }
    }

    /** A song id as a file name: YouTube ids are safe as they are, anything else is made so. */
    private fun file(id: String): File {
        val safe = if (id.matches(SAFE)) id else id.replace(UNSAFE, "_").take(48) + "-" + Integer.toHexString(id.hashCode())
        return File(directory, "$safe.json")
    }

    private companion object {
        const val TAG = "AutoMix"
        const val MEMORY_ROWS = 200
        val SAFE = Regex("[A-Za-z0-9_-]{1,64}")
        val UNSAFE = Regex("[^A-Za-z0-9_-]")
    }
}

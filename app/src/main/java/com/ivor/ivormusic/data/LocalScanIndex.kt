package com.ivor.ivormusic.data

import com.ivor.ivormusic.util.KLog
import java.io.File
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** The tags one audio file held when it had this [size] and [modified] time. */
@Serializable
internal data class ScannedFile(
    val path: String,
    val size: Long,
    val modified: Long,
    val title: String? = null,
    val artist: String? = null,
    val album: String? = null,
    val durationMs: Long? = null,
    val track: Int? = null,
    val disc: Int? = null,
    val genre: String? = null,
)

/**
 * What the folder scan read from each file, kept between launches.
 *
 * Reading tags opens every file, which takes minutes on a large library, and
 * the scan did it on every launch with nothing on screen until the last one.
 * With this the library is drawn at once from the last scan, and the scan
 * itself opens only files that are new or have changed.
 */
internal class LocalScanIndex(private val file: File) {
    private val entries = LinkedHashMap<String, ScannedFile>()

    init {
        try {
            if (file.exists()) {
                json.decodeFromString<List<ScannedFile>>(file.readText()).forEach { entries[it.path] = it }
            }
        } catch (e: Exception) {
            // Unreadable is the same as empty: the scan reads the files again.
            KLog.w(TAG, "Scan index unreadable: ${e.message}")
            entries.clear()
        }
    }

    val all: List<ScannedFile> get() = entries.values.toList()

    /** The kept tags for this file, or null when it is new or no longer the same file. */
    fun find(path: String, size: Long, modified: Long): ScannedFile? =
        entries[path]?.takeIf { it.size == size && it.modified == modified }

    fun put(entry: ScannedFile) {
        entries[entry.path] = entry
    }

    /** Forget files that are gone. Answers whether there were any. */
    fun retain(paths: Set<String>): Boolean = entries.keys.retainAll(paths)

    fun save() {
        try {
            val temp = File(file.path + ".tmp")
            temp.writeText(json.encodeToString(all))
            if (!temp.renameTo(file)) temp.delete()
        } catch (e: Exception) {
            KLog.w(TAG, "Scan index not saved: ${e.message}")
        }
    }

    private companion object {
        const val TAG = "LocalScanIndex"
        val json = Json { ignoreUnknownKeys = true }
    }
}

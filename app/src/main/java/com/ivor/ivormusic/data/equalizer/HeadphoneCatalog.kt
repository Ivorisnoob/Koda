package com.ivor.ivormusic.data.equalizer

import android.content.Context
import com.ivor.ivormusic.data.proxy.buildThroughProxy
import com.ivor.ivormusic.util.KLog
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.util.concurrent.TimeUnit

/** One measurement of one model. [path] is its folder in AutoEq, already URL encoded. */
data class HeadphoneEntry(val name: String, val source: String, val path: String)

/**
 * AutoEq's published headphone corrections (Jaakko Pasanen, MIT), read from
 * its GitHub repository: one list of about 8,800 measurements, kept for a
 * month, and one small text file for the model that is chosen. Nothing is
 * fetched until the headphone picker is opened, the search runs on the phone,
 * and a chosen correction is stored whole and works offline.
 */
class HeadphoneCatalog(context: Context) {
    private val file = File(context.applicationContext.cacheDir, "autoeq-index.md")

    /** Null when there is no list on the phone and none could be fetched. */
    suspend fun entries(): List<HeadphoneEntry>? = withContext(Dispatchers.IO) {
        val fresh = file.exists() && System.currentTimeMillis() - file.lastModified() < KEEP_MS
        if (!fresh) {
            fetch("$ROOT/INDEX.md")?.takeIf { parseIndex(it).isNotEmpty() }?.let { text ->
                runCatching {
                    val part = File(file.path + ".part")
                    part.writeText(text)
                    if (!part.renameTo(file)) { file.delete(); part.renameTo(file) }
                }
            }
        }
        // An old list is better than none.
        runCatching { parseIndex(file.readText()) }.getOrNull()?.takeIf { it.isNotEmpty() }
    }

    suspend fun profile(entry: HeadphoneEntry): HeadphoneProfile? = withContext(Dispatchers.IO) {
        val leaf = entry.path.substringAfterLast('/')
        fetch("$ROOT/${entry.path}/$leaf%20ParametricEQ.txt")?.let { AutoEqText.parse(it, entry.name, entry.source) }
    }

    private fun fetch(url: String): String? = try {
        client.newCall(Request.Builder().url(url).build()).execute().use { response ->
            if (response.isSuccessful) response.body?.string()
            else { KLog.w(TAG, "AutoEq answered HTTP ${response.code}"); null }
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        KLog.w(TAG, "AutoEq could not be reached", e)
        null
    }

    companion object {
        private const val TAG = "HeadphoneCatalog"
        private const val ROOT = "https://raw.githubusercontent.com/jaakkopasanen/AutoEq/master/results"
        private const val KEEP_MS = 30L * 24 * 60 * 60 * 1000
        private val client by lazy {
            OkHttpClient.Builder().callTimeout(40, TimeUnit.SECONDS).buildThroughProxy()
        }

        /** `- [Model](./source/kind/Model) by source on rig`; a model's own name can hold brackets. */
        private val LINE = Regex("""^- \[(.+)]\(\./(.+)\) by (.+)$""")

        internal fun parseIndex(text: String): List<HeadphoneEntry> = text.lineSequence().mapNotNull { line ->
            val (name, path, source) = LINE.matchEntire(line.trim())?.destructured ?: return@mapNotNull null
            HeadphoneEntry(name, source, path)
        }.toList()

        /**
         * Every word must be somewhere in the name, spaces and dashes aside
         * ("wh1000xm4" finds "WH-1000XM4"). Names that begin with what was
         * typed come first, then the measurers AutoEq itself prefers.
         */
        fun search(entries: List<HeadphoneEntry>, query: String, limit: Int = 60): List<HeadphoneEntry> {
            val words = query.lowercase().split(' ').map(::squash).filter { it.isNotEmpty() }
            if (words.isEmpty()) return emptyList()
            val joined = words.joinToString("")
            return entries.asSequence()
                .mapNotNull { entry ->
                    val name = squash(entry.name.lowercase())
                    if (words.all { it in name }) Triple(entry, name, sourceRank(entry.source)) else null
                }
                .sortedWith(
                    compareBy<Triple<HeadphoneEntry, String, Int>> { !it.second.endsWith(joined) }
                        .thenBy { !it.second.contains(joined) }
                        .thenBy { it.second.length }
                        .thenBy { it.second }
                        .thenBy { it.third }
                )
                .take(limit).map { it.first }.toList()
        }

        /** The model a Bluetooth name most likely means, or null when nothing matches it closely. */
        fun suggestion(entries: List<HeadphoneEntry>, deviceName: String): HeadphoneEntry? {
            if (squash(deviceName.lowercase()).length < 5) return null
            return search(entries, deviceName, limit = 1).firstOrNull()
        }

        private fun squash(text: String): String = text.filter { it.isLetterOrDigit() }

        private fun sourceRank(source: String): Int = when {
            source.startsWith("oratory1990") -> 0
            source.startsWith("crinacle") -> 1
            source.startsWith("Rtings") -> 2
            source.startsWith("Super Review") -> 3
            else -> 4
        }
    }
}

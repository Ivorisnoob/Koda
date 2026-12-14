package bench

import com.ivor.ivormusic.data.songlink.MatchCandidate
import com.ivor.ivormusic.data.songlink.MusicBrainzLookup
import com.ivor.ivormusic.data.songlink.MusicService
import com.ivor.ivormusic.data.songlink.SongLinkParsers
import com.ivor.ivormusic.data.songlink.SongLinkQueries
import com.ivor.ivormusic.data.songlink.SongMatcher
import com.ivor.ivormusic.data.songlink.SongQuery
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONObject
import java.io.File
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.time.Duration
import java.time.Instant
import java.util.Locale

/**
 * Runs the share sheet's link search for a fixed list of songs against the live services and
 * writes what each service gave: the link, how long it took, and why it found nothing.
 *
 * The order of requests, the queries and the matching are the app's own
 * ([SongLinkQueries], [SongLinkParsers], [SongMatcher], [MusicBrainzLookup], compiled from
 * app/src/main). Only the HTTP client differs: java.net.http here, OkHttp in the app, with the
 * same timeouts. The flow mirrors SongLinkRepository.links; keep the two in step.
 *
 *   gradle run                                  (songs.tsv, iTunes country IN)
 *   gradle run --args="--country US songs.tsv"
 */
fun main(args: Array<String>) = runBlocking {
    var country = "IN"
    var file = "songs.tsv"
    var albums = true
    val rest = args.toMutableList()
    while (rest.isNotEmpty()) {
        when (val arg = rest.removeAt(0)) {
            "--country" -> country = rest.removeAt(0).uppercase(Locale.ROOT)
            "--no-album-check" -> albums = false
            else -> file = arg
        }
    }
    val songs = readSongs(File(file))
    println("Sharing ${songs.size} songs, iTunes country $country. MusicBrainz allows one request a second, so this takes a few minutes.\n")
    val results = songs.mapIndexed { i, song ->
        print("[${i + 1}/${songs.size}] ${song.title} ... ")
        Bench(country, albums).run(song).also { r ->
            println(r.rows.values.joinToString(" ") { "${it.service.short}:${it.outcome.mark}" })
        }
    }
    val out = File("build").apply { mkdirs() }
    File(out, "share-link-benchmark.md").writeText(Report.markdown(results, country))
    File(out, "share-link-benchmark.csv").writeText(Report.csv(results))
    println("\n" + Report.summary(results))
    println("Full results: build/share-link-benchmark.md and .csv")
}

data class BenchSong(
    val kind: String,
    val title: String,
    val artists: List<String>,
    val durationMs: Long,
    val isUpload: Boolean,
)

enum class Outcome(val mark: String) {
    FOUND("found"),
    SEARCH("search"),
    MISSING("missing"),
}

val MusicService.short: String
    get() = when (this) {
        MusicService.YOUTUBE_MUSIC -> "ytm"
        MusicService.YOUTUBE -> "yt"
        MusicService.SPOTIFY -> "spotify"
        MusicService.APPLE_MUSIC -> "apple"
        MusicService.DEEZER -> "deezer"
        MusicService.TIDAL -> "tidal"
        MusicService.AMAZON_MUSIC -> "amazon"
    }

/**
 * One service's answer for one song. [how] says where a found link came from, so its
 * trustworthiness can be judged; [why] says why nothing was found.
 */
data class Row(
    val service: MusicService,
    val outcome: Outcome,
    val url: String? = null,
    val ms: Long = 0,
    val how: String = "",
    val why: String = "",
)

data class SongResult(
    val song: BenchSong,
    val isrc: String?,
    val rows: Map<MusicService, Row>,
    /** Search links a fallback would offer where the exact page was not found (not in the app yet). */
    val fallback: Map<MusicService, String>,
    /** Album pages MusicBrainz has for this recording's releases (diagnostic, not used by the app). */
    val albumLinks: Map<MusicService, String>,
    val calls: List<Call>,
)

data class Call(val host: String, val status: Int?, val ms: Long, val note: String = "")

private class Bench(private val country: String, private val albums: Boolean) {
    private val calls = mutableListOf<Call>()
    private val callLock = Mutex()
    private val start = System.nanoTime()
    private fun elapsed() = (System.nanoTime() - start) / 1_000_000

    suspend fun run(song: BenchSong): SongResult = coroutineScope {
        // As SongLinkRepository.links builds its query.
        val artists = song.artists
        val query = SongQuery(song.title, artists, song.durationMs, song.isUpload)
        val title = SongLinkQueries.searchTitle(song.title, artists)
        val artist = artists.firstOrNull()
        val versions = SongLinkQueries.versionWords(song.title)

        val appleJob = async {
            val (match, why) = searchApple(query, title, artist, versions)
            Triple(match, why, elapsed())
        }
        val deezerJob = async {
            val (deezer, why) = searchDeezer(query, title, artist, versions)
            val deezerMs = elapsed()
            val isrc = deezer?.isrc ?: deezer?.url?.let(SongLinkQueries::deezerTrack)?.let { url ->
                get(url, USER_AGENT, "deezer track")?.let(SongLinkParsers::deezerISRC)
            }
            val brainz = MusicBrainzLookup(::getMusicBrainz).links(query, isrc)
            DeezerChain(deezer, why, deezerMs, isrc, brainz, elapsed())
        }
        val (apple, appleWhy, appleMs) = appleJob.await()
        val chain = deezerJob.await()
        val brainz = chain.brainz
        val brainzHow = if (chain.isrc != null) "MusicBrainz, ISRC ${chain.isrc}" else "MusicBrainz text search"
        val diagnosis = diagnoseMusicBrainz(chain.isrc, chain.deezerWhy)

        val rows = linkedMapOf<MusicService, Row>()
        rows[MusicService.APPLE_MUSIC] = when {
            apple != null -> Row(MusicService.APPLE_MUSIC, Outcome.FOUND, apple.url, appleMs, "iTunes Search: ${describe(apple, query)}")
            brainz[MusicService.APPLE_MUSIC] != null ->
                Row(MusicService.APPLE_MUSIC, Outcome.FOUND, brainz[MusicService.APPLE_MUSIC], chain.doneMs, brainzHow)
            else -> Row(MusicService.APPLE_MUSIC, Outcome.MISSING, ms = appleMs, why = appleWhy)
        }
        rows[MusicService.DEEZER] = chain.deezer
            ?.let { Row(MusicService.DEEZER, Outcome.FOUND, it.url, chain.deezerMs, "Deezer search: ${describe(it, query)}") }
            ?: Row(MusicService.DEEZER, Outcome.MISSING, ms = chain.deezerMs, why = chain.deezerWhy)
        // As spotifyServiceLink in SongLinkRepository.kt.
        rows[MusicService.SPOTIFY] = brainz[MusicService.SPOTIFY]
            ?.let { Row(MusicService.SPOTIFY, Outcome.FOUND, it, chain.doneMs, brainzHow) }
            ?: run {
                val search = chain.isrc?.let(SongLinkQueries::spotifyIsrcSearch) ?: SongLinkQueries.spotifySearch(title, artist)
                Row(MusicService.SPOTIFY, Outcome.SEARCH, search, chain.doneMs,
                    if (chain.isrc != null) "Spotify search for the ISRC" else "Spotify search for title and artist",
                    diagnosis.why(MusicService.SPOTIFY))
            }
        for (service in listOf(MusicService.TIDAL, MusicService.AMAZON_MUSIC)) {
            rows[service] = brainz[service]
                ?.let { Row(service, Outcome.FOUND, it, chain.doneMs, brainzHow) }
                ?: Row(service, Outcome.MISSING, ms = chain.doneMs, why = diagnosis.why(service))
        }

        val plain = SongLinkQueries.plainQuery(title, artist)
        val fallback = mapOf(
            MusicService.TIDAL to "https://tidal.com/search?q=" + SongLinkQueries.encode(plain),
            MusicService.AMAZON_MUSIC to "https://music.amazon.com/search/" + SongLinkQueries.encode(plain),
        ).filterKeys { rows[it]?.outcome == Outcome.MISSING }

        val albumLinks = if (albums && chain.isrc != null) albumPages(chain.isrc) else emptyMap()
        SongResult(song, chain.isrc, rows, fallback, albumLinks, calls.toList())
    }

    private data class DeezerChain(
        val deezer: MatchCandidate?,
        val deezerWhy: String,
        val deezerMs: Long,
        val isrc: String?,
        val brainz: Map<MusicService, String>,
        val doneMs: Long,
    )

    // As SongLinkRepository.searchApple.
    private suspend fun searchApple(query: SongQuery, title: String, artist: String?, versions: String): Pair<MatchCandidate?, String> {
        val url = "https://itunes.apple.com/search?term=" + SongLinkQueries.encode(SongLinkQueries.plainQuery(title, artist, versions)) +
            "&media=music&entity=song&limit=25&country=$country"
        val body = get(url, USER_AGENT, "itunes search") ?: return null to "iTunes Search failed: ${lastFailure("itunes.apple.com")}"
        val candidates = SongLinkParsers.itunes(body)
        val best = SongMatcher.best(query, candidates)
        return best to if (best == null) closest("iTunes", query, candidates) else ""
    }

    // As SongLinkRepository.searchDeezer.
    private suspend fun searchDeezer(query: SongQuery, title: String, artist: String?, versions: String): Pair<MatchCandidate?, String> {
        var why = ""
        for (q in listOf(SongLinkQueries.deezerStrictQuery(title, artist), SongLinkQueries.plainQuery(title, artist, versions))) {
            val url = "https://api.deezer.com/search?q=" + SongLinkQueries.encode(q) + "&limit=25"
            val body = get(url, USER_AGENT, "deezer search") ?: run { why = "Deezer search failed: ${lastFailure("api.deezer.com")}"; null } ?: continue
            val candidates = SongLinkParsers.deezer(body)
            SongMatcher.best(query, candidates)?.let { return it to "" }
            why = closest("Deezer", query, candidates)
        }
        return null to why
    }

    /** What the app would have needed to see, read from the same MusicBrainz answer it used. */
    private suspend fun diagnoseMusicBrainz(isrc: String?, deezerWhy: String): Diagnosis {
        if (isrc == null) return Diagnosis("no ISRC to look up (Deezer: ${deezerWhy.ifEmpty { "match had none" }}); MusicBrainz text search found no link either")
        val url = SongLinkQueries.musicBrainzISRC(isrc) ?: return Diagnosis("ISRC $isrc is malformed")
        val body = getMusicBrainz(url, "diagnosis") ?: return Diagnosis("MusicBrainz ISRC lookup failed or ISRC $isrc unknown to it")
        val recordings = runCatching { JSONObject(body).optJSONArray("recordings") }.getOrNull()
        if (recordings == null || recordings.length() == 0) return Diagnosis("ISRC $isrc has no recording on MusicBrainz")
        val hosts = sortedSetOf<String>()
        for (i in 0 until recordings.length()) {
            val rels = recordings.optJSONObject(i)?.optJSONArray("relations") ?: continue
            for (j in 0 until rels.length()) {
                val link = rels.optJSONObject(j)?.optJSONObject("url")?.optString("resource").orEmpty()
                runCatching { URI(link).host }.getOrNull()?.let { hosts += it.removePrefix("www.") }
            }
        }
        return Diagnosis(
            if (hosts.isEmpty()) "MusicBrainz recording for ISRC $isrc has no links at all"
            else "MusicBrainz recording for ISRC $isrc links only to ${hosts.joinToString(", ")}",
        )
    }

    private class Diagnosis(private val text: String) {
        fun why(service: MusicService) = text
    }

    /** Album pages on Tidal and Amazon Music attached to the first releases of this ISRC. */
    private suspend fun albumPages(isrc: String): Map<MusicService, String> {
        val body = getMusicBrainz("https://musicbrainz.org/ws/2/isrc/$isrc?inc=releases&fmt=json", "album check") ?: return emptyMap()
        val ids = runCatching {
            val recs = JSONObject(body).optJSONArray("recordings")
            (0 until (recs?.length() ?: 0)).flatMap { i ->
                val rels = recs!!.optJSONObject(i)?.optJSONArray("releases")
                (0 until (rels?.length() ?: 0)).mapNotNull { rels!!.optJSONObject(it)?.optString("id") }
            }
        }.getOrDefault(emptyList()).distinct().take(3)
        val found = linkedMapOf<MusicService, String>()
        for (id in ids) {
            val rel = getMusicBrainz("https://musicbrainz.org/ws/2/release/$id?inc=url-rels&fmt=json", "album check") ?: continue
            val rels = runCatching { JSONObject(rel).optJSONArray("relations") }.getOrNull() ?: continue
            for (j in 0 until rels.length()) {
                val link = rels.optJSONObject(j)?.optJSONObject("url")?.optString("resource").orEmpty()
                val host = runCatching { URI(link).host?.lowercase(Locale.ROOT) }.getOrNull() ?: continue
                when {
                    host.endsWith("tidal.com") -> found.putIfAbsent(MusicService.TIDAL, link)
                    host.startsWith("music.amazon.") -> found.putIfAbsent(MusicService.AMAZON_MUSIC, link)
                }
            }
            if (found.size == 2) break
        }
        return found
    }

    private fun closest(name: String, query: SongQuery, candidates: List<MatchCandidate>): String {
        if (candidates.isEmpty()) return "$name returned no songs"
        val top = candidates.first()
        return "no confident match in ${candidates.size} results; top was ${describe(top, query)}"
    }

    private fun describe(c: MatchCandidate, query: SongQuery): String {
        val delta = if (c.durationMs > 0 && query.durationMs > 0) {
            val s = (c.durationMs - query.durationMs) / 1000
            " (${if (s >= 0) "+" else ""}${s}s)"
        } else ""
        return "\"${c.title}\" by ${c.artist}$delta"
    }

    private fun lastFailure(host: String): String =
        calls.lastOrNull { it.host == host }?.let { if (it.status == null) it.note.ifEmpty { "no answer" } else "HTTP ${it.status}" } ?: "no answer"

    // As SongLinkRepository.getMusicBrainz: one request a second, shared by every song.
    private suspend fun getMusicBrainz(url: String): String? = getMusicBrainz(url, "app")

    private suspend fun getMusicBrainz(url: String, note: String): String? {
        mbGate.withLock {
            val waitMs = (nextMb - System.nanoTime()) / 1_000_000
            if (waitMs >= 0) delay(waitMs + 1)
            nextMb = System.nanoTime() + 1_100_000_000L
        }
        return get(url, MUSICBRAINZ_AGENT, note)
    }

    private suspend fun get(url: String, agent: String, note: String): String? {
        val t0 = System.nanoTime()
        val host = runCatching { URI(url).host }.getOrDefault("?")
        return try {
            val request = HttpRequest.newBuilder(URI(url))
                .timeout(Duration.ofSeconds(7))
                .header("Accept", "application/json")
                .header("User-Agent", agent)
                .GET().build()
            val response = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
                client.send(request, HttpResponse.BodyHandlers.ofString())
            }
            record(Call(host, response.statusCode(), (System.nanoTime() - t0) / 1_000_000, note))
            if (response.statusCode() in 200..299) response.body() else null
        } catch (e: Exception) {
            record(Call(host, null, (System.nanoTime() - t0) / 1_000_000, e.javaClass.simpleName))
            null
        }
    }

    private suspend fun record(call: Call) = callLock.withLock { calls += call }

    companion object {
        private const val USER_AGENT = "Koda Android (https://github.com/Ivorisnoob/Koda)"
        private const val MUSICBRAINZ_AGENT = "Koda-share-link-bench/1.0 ( https://github.com/Ivorisnoob/Koda )"
        private val mbGate = Mutex()
        private var nextMb = System.nanoTime()
        private val client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build()
    }
}

fun readSongs(file: File): List<BenchSong> = file.readLines()
    .map { it.trimEnd() }
    .filter { it.isNotEmpty() && !it.startsWith("#") }
    .map { line ->
        val cols = line.split('\t')
        require(cols.size >= 4) { "Expected kind, title, artists, length in: $line" }
        val (m, s) = cols[3].split(':').map(String::toLong)
        BenchSong(
            kind = cols[0],
            title = cols[1],
            artists = cols[2].split(';').map(String::trim).filter(String::isNotEmpty),
            durationMs = (m * 60 + s) * 1000,
            isUpload = cols.getOrNull(4) == "upload",
        )
    }

object Report {
    private val services = listOf(
        MusicService.SPOTIFY, MusicService.APPLE_MUSIC, MusicService.DEEZER, MusicService.TIDAL, MusicService.AMAZON_MUSIC,
    )

    fun summary(results: List<SongResult>): String = buildString {
        appendLine("| Service | Exact link | Search link | Not found | Median time |")
        appendLine("|---|---|---|---|---|")
        for (service in services) {
            val rows = results.mapNotNull { it.rows[service] }
            val found = rows.count { it.outcome == Outcome.FOUND }
            val search = rows.count { it.outcome == Outcome.SEARCH }
            val missing = rows.count { it.outcome == Outcome.MISSING }
            val median = rows.map { it.ms }.sorted().let { if (it.isEmpty()) 0 else it[it.size / 2] }
            appendLine("| ${service.short} | $found/${rows.size} | $search | $missing | ${"%.1f".format(median / 1000.0)} s |")
        }
        val withAlbum = results.count { it.albumLinks.isNotEmpty() }
        appendLine()
        appendLine("Songs with an ISRC: ${results.count { it.isrc != null }}/${results.size}. " +
            "Songs whose MusicBrainz releases carry a Tidal or Amazon album page: $withAlbum.")
    }

    fun markdown(results: List<SongResult>, country: String): String = buildString {
        appendLine("# Share link benchmark")
        appendLine()
        appendLine("Run ${Instant.now()}, iTunes country $country, ${results.size} songs. " +
            "\"found\" is an exact song page, \"search\" a search on the service, \"missing\" is what the sheet shows as Not found.")
        appendLine()
        append(summary(results))
        appendLine()
        appendLine("## Per song")
        appendLine()
        appendLine("| Song | Kind | ISRC | " + services.joinToString(" | ") { it.short } + " |")
        appendLine("|---|---|---|" + services.joinToString("") { "---|" })
        for (r in results) {
            append("| ${r.song.title.replace("|", "/")} | ${r.song.kind} | ${r.isrc ?: "none"} | ")
            appendLine(services.joinToString(" | ") { s -> r.rows[s]?.let { "${it.outcome.mark} ${"%.1f".format(it.ms / 1000.0)}s" } ?: "" } + " |")
        }
        appendLine()
        appendLine("## Details")
        for (r in results) {
            appendLine()
            appendLine("### ${r.song.title} - ${r.song.artists.joinToString(", ")}")
            for (s in services) {
                val row = r.rows[s] ?: continue
                val line = when (row.outcome) {
                    Outcome.FOUND -> "${row.url} (via ${row.how}; check it opens the song)"
                    Outcome.SEARCH -> "${row.url} (${row.how}${if (row.why.isNotEmpty()) "; exact link missing: ${row.why}" else ""})"
                    Outcome.MISSING -> "not found: ${row.why}"
                }
                appendLine("- ${s.short}: $line")
            }
            for ((s, url) in r.fallback) appendLine("- ${s.short} search fallback (proposed): $url")
            for ((s, url) in r.albumLinks) appendLine("- ${s.short} album page on MusicBrainz (not used by the app): $url")
            val slow = r.calls.filter { it.status != 200 }
            if (slow.isNotEmpty()) appendLine("- failed calls: " + slow.joinToString("; ") { "${it.host} ${it.status ?: it.note} (${it.ms} ms)" })
        }
    }

    fun csv(results: List<SongResult>): String = buildString {
        appendLine("title,kind,isrc,service,outcome,ms,url,how,why")
        for (r in results) for (s in services) {
            val row = r.rows[s] ?: continue
            appendLine(listOf(r.song.title, r.song.kind, r.isrc.orEmpty(), s.short, row.outcome.mark, row.ms.toString(),
                row.url.orEmpty(), row.how, row.why).joinToString(",") { "\"" + it.replace("\"", "\"\"") + "\"" })
        }
    }
}

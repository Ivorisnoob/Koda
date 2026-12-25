package com.ivor.ivormusic.data

import android.content.ContentUris
import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.MediaStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

class SongRepository(private val context: Context) {

    /**
     * Get all songs from the device, optionally filtering out excluded folders.
     * @param excludedFolders Set of folder paths to exclude from results
     * @param manualScan If true, bypass MediaStore and scan filesystem directly (OEM fix)
     */
    suspend fun getSongs(
        excludedFolders: Set<String> = emptySet(),
        manualScan: Boolean = false
    ): List<Song> = withContext(Dispatchers.IO) {
        if (manualScan) {
            return@withContext manualScanMutex.withLock { getSongsViaManualScan(excludedFolders) }
        }
        val songs = mutableListOf<Song>()
        val collection = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
            MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        } else {
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        }

        val projection = arrayOf(
            MediaStore.Audio.Media._ID,
            MediaStore.Audio.Media.TITLE,
            MediaStore.Audio.Media.ARTIST,
            MediaStore.Audio.Media.ALBUM,
            MediaStore.Audio.Media.DURATION,
            MediaStore.Audio.Media.ALBUM_ID,
            MediaStore.Audio.Media.DATA, // File path for folder filtering
            MediaStore.Audio.Media.DATE_ADDED, // Seconds since epoch, for "Recently added"
            MediaStore.Audio.Media.TRACK
        ) + if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R) {
            // API 30 columns: asking for them earlier fails the whole query,
            // so older phones order albums by TRACK alone.
            arrayOf(
                MediaStore.Audio.Media.CD_TRACK_NUMBER,
                MediaStore.Audio.Media.DISC_NUMBER,
                MediaStore.Audio.Media.GENRE
            )
        } else {
            emptyArray()
        }

        val selection = "${MediaStore.Audio.Media.IS_MUSIC} != 0"
        val sortOrder = "${MediaStore.Audio.Media.TITLE} ASC"

        // Before API 30 the genre is not a column of the audio table; it lives
        // in the Genres tables, keyed back to each song's id.
        val legacyGenres = if (android.os.Build.VERSION.SDK_INT < android.os.Build.VERSION_CODES.R) {
            readLegacyGenres()
        } else {
            emptyMap()
        }

        context.contentResolver.query(
            collection,
            projection,
            selection,
            null,
            sortOrder
        )?.use { cursor ->
            val idColumn = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media._ID)
            val titleColumn = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TITLE)
            val artistColumn = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ARTIST)
            val albumColumn = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM)
            val durationColumn = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DURATION)
            val albumIdColumn = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.ALBUM_ID)
            val dataColumn = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATA)
            val dateAddedColumn = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATE_ADDED)
            val trackColumn = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.TRACK)
            val cdTrackColumn = cursor.getColumnIndex(MediaStore.Audio.Media.CD_TRACK_NUMBER)
            val discColumn = cursor.getColumnIndex(MediaStore.Audio.Media.DISC_NUMBER)
            val genreColumn = cursor.getColumnIndex(MediaStore.Audio.Media.GENRE)

            while (cursor.moveToNext()) {
                val id = cursor.getLong(idColumn)
                val filePath = cursor.getString(dataColumn) ?: ""
                // MediaStore hands back null, blank or the literal
                // "<unknown>" for missing tags. Normalise at the boundary so
                // grouping, filtering and display all see one spelling; the
                // title falls back to the file name, never to another field.
                val title = normalizeLocalTitle(
                    cursor.getString(titleColumn),
                    File(filePath).nameWithoutExtension.takeIf { it.isNotBlank() } ?: "Untitled"
                )
                val artist = normalizeLocalArtist(cursor.getString(artistColumn))
                val album = normalizeLocalAlbum(cursor.getString(albumColumn))
                val duration = cursor.getLong(durationColumn)
                val albumId = cursor.getLong(albumIdColumn)
                // DATE_ADDED is seconds, not millis. 0 means the provider had
                // nothing, which is "unknown" rather than 1970.
                val dateAdded = cursor.getLong(dateAddedColumn).takeIf { it > 0 }?.times(1000L)
                val position = albumPosition(
                    encodedTrack = cursor.getInt(trackColumn).takeIf { !cursor.isNull(trackColumn) },
                    cdTrackNumber = if (cdTrackColumn >= 0) cursor.getString(cdTrackColumn) else null,
                    discNumber = if (discColumn >= 0) cursor.getString(discColumn) else null
                )

                // Check if this song's folder is excluded
                val parentFolder = File(filePath).parent ?: ""
                if (isExcludedFolder(parentFolder, excludedFolders)) continue

                val contentUri: Uri = ContentUris.withAppendedId(
                    MediaStore.Audio.Media.EXTERNAL_CONTENT_URI,
                    id
                )

                // An album id of 0 means MediaStore has no album row; the art
                // URI would point at nothing and every lookup would miss.
                val albumArtUri = if (albumId > 0) {
                    ContentUris.withAppendedId(
                        Uri.parse("content://media/external/audio/albumart"),
                        albumId
                    )
                } else {
                    null
                }

                songs.add(
                    Song.fromLocal(
                        id = id,
                        title = title,
                        artist = artist,
                        album = album,
                        duration = duration,
                        uri = contentUri,
                        albumArtUri = albumArtUri,
                        filePath = filePath,
                        dateAdded = dateAdded,
                        trackNumber = position.track,
                        discNumber = position.disc,
                        genre = if (genreColumn >= 0) cursor.getString(genreColumn) else legacyGenres[id]
                    )
                )
            }
        }
        // _ID is unique per row, so this only ever collapses one real case:
        // a file some OEMs index twice because it is reachable by two paths.
        // Rows whose DATA the provider withheld keep their own identity rather
        // than merging into one another.
        songs.distinctBy { song -> song.filePath?.takeIf { it.isNotBlank() } ?: "id:${song.id}" }
    }
    
    /**
     * Song id to genre tag from the pre-API-30 Genres tables. A song in more
     * than one genre gets them joined with ";", which [parseGenreTag] splits again.
     * Best effort: some OEM providers have no or broken genre tables, and a
     * library without genres is still a library.
     */
    private fun readLegacyGenres(): Map<Long, String> {
        val result = mutableMapOf<Long, MutableList<String>>()
        try {
            val genres = mutableListOf<Pair<Long, String>>()
            context.contentResolver.query(
                MediaStore.Audio.Genres.EXTERNAL_CONTENT_URI,
                arrayOf(MediaStore.Audio.Genres._ID, MediaStore.Audio.Genres.NAME),
                null,
                null,
                null
            )?.use { cursor ->
                val idColumn = cursor.getColumnIndexOrThrow(MediaStore.Audio.Genres._ID)
                val nameColumn = cursor.getColumnIndexOrThrow(MediaStore.Audio.Genres.NAME)
                while (cursor.moveToNext()) {
                    val name = cursor.getString(nameColumn)?.trim()
                    if (!name.isNullOrEmpty()) genres.add(cursor.getLong(idColumn) to name)
                }
            }
            genres.forEach { (genreId, name) ->
                context.contentResolver.query(
                    MediaStore.Audio.Genres.Members.getContentUri("external", genreId),
                    arrayOf(MediaStore.Audio.Genres.Members.AUDIO_ID),
                    null,
                    null,
                    null
                )?.use { cursor ->
                    val audioColumn = cursor.getColumnIndexOrThrow(MediaStore.Audio.Genres.Members.AUDIO_ID)
                    while (cursor.moveToNext()) {
                        result.getOrPut(cursor.getLong(audioColumn)) { mutableListOf() }.add(name)
                    }
                }
            }
        } catch (_: RuntimeException) {
            return emptyMap()
        }
        return result.mapValues { (_, names) -> names.distinct().joinToString(";") }
    }

    /**
     * Get all unique folders that contain music files.
     * Used for the folder exclusion UI.
     */
    suspend fun getAvailableFolders(): List<FolderInfo> = withContext(Dispatchers.IO) {
        val folders = mutableMapOf<String, Int>()
        val collection = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
            MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL)
        } else {
            MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        }

        val projection = arrayOf(
            MediaStore.Audio.Media.DATA
        )

        val selection = "${MediaStore.Audio.Media.IS_MUSIC} != 0"

        context.contentResolver.query(
            collection,
            projection,
            selection,
            null,
            null
        )?.use { cursor ->
            val dataColumn = cursor.getColumnIndexOrThrow(MediaStore.Audio.Media.DATA)

            while (cursor.moveToNext()) {
                val filePath = cursor.getString(dataColumn) ?: continue
                val parentFolder = File(filePath).parent ?: continue
                folders[parentFolder] = (folders[parentFolder] ?: 0) + 1
            }
        }
        
        folders.map { (path, count) -> 
            FolderInfo(
                path = path,
                displayName = File(path).name,
                songCount = count
            )
        }.sortedBy { it.displayName.lowercase() }
    }

    /**
     * The library as the last folder scan left it, less any file that has gone
     * since: what to show while [getSongs] looks for changes. Empty before the
     * first scan. The MediaStore path has no need of it, being one query.
     */
    suspend fun lastManualScan(excludedFolders: Set<String>): List<Song> = withContext(Dispatchers.IO) {
        LocalScanIndex(scanIndexFile).all.mapNotNull { entry ->
            val file = File(entry.path)
            if (isExcludedFolder(file.parent.orEmpty(), excludedFolders) || !file.exists()) null
            else manualSong(file, entry, entry.modified)
        }.finishManualScan()
    }

    private val scanIndexFile get() = File(context.noBackupFilesDir, "local_scan_index.json")

    /** Tags read since the index was last saved. Only touched under [manualScanMutex]. */
    private var unsavedReads = 0

    /**
     * Manual filesystem scan to bypass MediaStore restrictions on HyperOS/OEMs.
     */
    private fun getSongsViaManualScan(excludedFolders: Set<String>): List<Song> {
        val songs = mutableListOf<Song>()
        val index = LocalScanIndex(scanIndexFile)
        unsavedReads = 0
        // See resolveScanRoots: these three candidates are aliases of one tree
        // on most devices, and walking them all listed every song twice.
        val rootPaths = resolveScanRoots(
            listOf(System.getenv("EXTERNAL_STORAGE"), "/storage/emulated/0", "/sdcard")
        ) { path -> runCatching { File(path).canonicalPath }.getOrNull() }

        val audioExtensions = setOf("mp3", "m4a", "wav", "flac", "ogg", "aac", "opus")

        // Canonical directories already walked. A second root that turns out to
        // share a subtree, and a symlink pointing back up its own tree, are the
        // same problem: without this the latter recurses until the stack goes.
        val visited = mutableSetOf<String>()
        rootPaths.forEach { root ->
            val rootFile = File(root)
            if (rootFile.exists() && rootFile.isDirectory) {
                scanDir(rootFile, songs, excludedFolders, audioExtensions, visited, index)
            }
        }
        // An excluded folder's files stay in the index while they exist, so
        // bringing the folder back does not read them all again.
        val found = songs.mapNotNullTo(HashSet()) { it.filePath }
        index.all.forEach { if (it.path !in found && File(it.path).exists()) found.add(it.path) }
        val forgot = index.retain(found)
        if (forgot || unsavedReads > 0) index.save()
        return songs.finishManualScan()
    }

    private fun List<Song>.finishManualScan(): List<Song> =
        // Keyed by canonical path rather than by id: id is a 32-bit hash of the
        // path, so a hash collision here would silently drop somebody's song.
        this
            .distinctBy { song -> song.filePath?.let(::canonicalOrSelf) ?: song.id }
            // No MediaStore album here to give a cover, so each file's own picture is it.
            .map { song -> song.filePath?.let { song.copy(albumArtUri = LocalArtwork.uriForFile(it)) } ?: song }
            .sortedBy { it.title.lowercase() }

    private fun canonicalOrSelf(path: String): String =
        runCatching { File(path).canonicalPath }.getOrDefault(path)

    private fun scanDir(
        dir: File,
        results: MutableList<Song>,
        excludedFolders: Set<String>,
        extensions: Set<String>,
        visited: MutableSet<String>,
        index: LocalScanIndex
    ) {
        // Skip hidden folders, and anything inside an excluded one - the
        // MediaStore path has always excluded subfolders too.
        if (dir.name.startsWith(".")) return
        val canonical = runCatching { dir.canonicalPath }.getOrNull() ?: dir.absolutePath
        if (isExcludedFolder(canonical, excludedFolders)) return
        if (!visited.add(canonical)) return

        // Skip common Android system/data dirs
        val name = dir.name.lowercase()
        if (name == "android" || name == "data" || name == "obb") return

        val files = dir.listFiles() ?: return
        for (file in files) {
            if (file.isDirectory) {
                scanDir(file, results, excludedFolders, extensions, visited, index)
            } else if (file.isFile) {
                val ext = file.extension.lowercase()
                if (ext in extensions) {
                    val size = file.length()
                    val modified = file.lastModified()
                    val known = index.find(file.absolutePath, size, modified)
                    val tags = known ?: readManualMetadata(file, size, modified)?.also {
                        index.put(it)
                        // Kept as it goes: closing Koda during a long first
                        // scan must not throw away what it has read.
                        if (++unsavedReads >= SAVE_EVERY_READS) {
                            index.save()
                            unsavedReads = 0
                        }
                    }
                    results.add(manualSong(file, tags, modified))
                }
            }
        }
    }

    private fun manualSong(file: File, tags: ScannedFile?, modified: Long) = Song(
        id = file.absolutePath.hashCode().toString(),
        title = normalizeLocalTitle(
            tags?.title,
            file.nameWithoutExtension.takeIf { it.isNotBlank() } ?: "Untitled"
        ),
        artist = normalizeLocalArtist(tags?.artist),
        album = tags?.album?.trim().takeUnless { isUnknownAlbum(it) }
            ?: file.parentFile?.name?.trim()?.takeIf { it.isNotEmpty() } ?: UNKNOWN_ALBUM,
        duration = tags?.durationMs ?: 0L,
        uri = Uri.fromFile(file),
        source = SongSource.LOCAL,
        filePath = file.absolutePath,
        // No MediaStore here, so mtime is the best proxy available
        dateAdded = modified.takeIf { it > 0 },
        trackNumber = tags?.track,
        discNumber = tags?.disc,
        genre = tags?.genre
    )

    private fun readManualMetadata(file: File, size: Long, modified: Long): ScannedFile? {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(file.absolutePath)
            val position = albumPosition(
                encodedTrack = null,
                cdTrackNumber = retriever.extractMetadata(
                    MediaMetadataRetriever.METADATA_KEY_CD_TRACK_NUMBER
                ),
                discNumber = retriever.extractMetadata(
                    MediaMetadataRetriever.METADATA_KEY_DISC_NUMBER
                )
            )
            ScannedFile(
                path = file.absolutePath,
                size = size,
                modified = modified,
                title = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)
                    ?.takeIf { it.isNotBlank() },
                artist = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)
                    ?.takeIf { it.isNotBlank() },
                album = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM)
                    ?.takeIf { it.isNotBlank() },
                durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                    ?.toLongOrNull()
                    ?.takeIf { it > 0 },
                track = position.track,
                disc = position.disc,
                genre = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_GENRE)
                    ?.trim()
                    ?.takeIf { it.isNotEmpty() }
            )
        } catch (_: RuntimeException) {
            null
        } finally {
            retriever.release()
        }
    }

    private companion object {
        const val SAVE_EVERY_READS = 200

        /** One folder scan at a time, across instances: they share the index file. */
        val manualScanMutex = Mutex()
    }
}

/**
 * The distinct storage trees a manual scan should walk.
 *
 * [scar] The candidate list is three aliases of the same place. On nearly
 * every device `EXTERNAL_STORAGE` is `/sdcard`, which is a symlink chain onto
 * `/storage/emulated/0`, so a plain `distinct()` on the strings removes only
 * the literal repeat and leaves two roots pointing at one tree. Every file was
 * then scanned twice, and the pass that was supposed to catch that deduplicated
 * by `absolutePath.hashCode()` - and the two visits have genuinely different
 * absolute paths, so nothing collapsed. The result was every song on the device
 * listed exactly twice, with every artist and album count doubled to match.
 * That is the duplicate-songs report, and it only reached the people who turned
 * the OEM manual scan on.
 *
 * Canonicalising is also what makes folder exclusions work here at all: the
 * excluded paths come from `getAvailableFolders`, which reads MediaStore's DATA
 * column and therefore stores `/storage/emulated/0/...`, so a scan walking
 * `/sdcard/...` could never match one.
 *
 * [canonicalize] is injected so this can be tested without real symlinks; it
 * answers null for a path that cannot be resolved, which falls back to the
 * candidate itself rather than dropping a root that may still exist.
 */
internal fun resolveScanRoots(
    candidates: List<String?>,
    canonicalize: (String) -> String?
): List<String> {
    val roots = mutableListOf<String>()
    val seen = mutableSetOf<String>()
    for (candidate in candidates) {
        val path = candidate?.trim()?.takeIf { it.isNotEmpty() } ?: continue
        val resolved = canonicalize(path) ?: path
        if (seen.add(resolved)) roots.add(resolved)
    }
    return roots
}

/**
 * Whether [folder] sits inside one of [excluded], which is what "exclude this
 * folder" has always meant on the MediaStore path. The manual scan used an
 * exact-equality check instead, so excluding a folder there left every one of
 * its subfolders still playing.
 */
internal fun isExcludedFolder(folder: String, excluded: Set<String>): Boolean =
    excluded.any { it.isNotBlank() && (folder == it || folder.startsWith("$it/")) }

/**
 * Information about a folder containing music files.
 */
data class FolderInfo(
    val path: String,
    val displayName: String,
    val songCount: Int
)

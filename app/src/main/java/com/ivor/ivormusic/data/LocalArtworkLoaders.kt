package com.ivor.ivormusic.data

import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import androidx.media3.common.util.BitmapLoader
import androidx.media3.common.util.UnstableApi
import coil3.ImageLoader
import coil3.decode.DataSource
import coil3.decode.ImageSource
import coil3.fetch.FetchResult
import coil3.fetch.Fetcher
import coil3.fetch.SourceFetchResult
import coil3.request.Options
import coil3.toAndroidUri
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.ListeningExecutorService
import com.google.common.util.concurrent.MoreExecutors
import java.io.ByteArrayInputStream
import java.io.FileNotFoundException
import java.util.concurrent.Executors
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okio.buffer
import okio.source

/**
 * Coil's side of [LocalArtwork]: in-app covers, the colours taken from them,
 * the playback notification's own artwork and the widgets all load through the
 * app's one ImageLoader, so registering this covers them all.
 *
 * It takes only `koda-art:` URIs and MediaStore album art URIs, and returns
 * null for anything else so Coil's own fetchers handle it as before. An album
 * art URI is opened exactly as Coil would open it; only when MediaStore has no
 * picture for the album are its files read.
 */
class LocalArtworkFetcher(
    private val context: Context,
    private val uri: Uri,
    private val options: Options,
) : Fetcher {

    override suspend fun fetch(): FetchResult = withContext(Dispatchers.IO) {
        if (LocalArtwork.isFileArt(uri)) {
            val picture = LocalArtwork.readFileArt(uri)
                ?: throw FileNotFoundException("No embedded picture in ${uri.path}")
            return@withContext picture.toResult()
        }
        val fromMediaStore = try {
            context.contentResolver.openInputStream(uri)
        } catch (_: FileNotFoundException) {
            // MediaStore's answer when it has no picture for the album.
            null
        } catch (_: SecurityException) {
            null
        }
        if (fromMediaStore != null) {
            return@withContext SourceFetchResult(
                source = ImageSource(fromMediaStore.source().buffer(), options.fileSystem),
                mimeType = null,
                dataSource = DataSource.DISK,
            )
        }
        val albumId = LocalArtwork.mediaStoreAlbumId(uri)
            ?: throw FileNotFoundException(uri.toString())
        val picture = LocalArtwork.readAlbumArt(context, albumId)
            ?: throw FileNotFoundException("No picture for album $albumId")
        picture.toResult()
    }

    // Read from the array in place rather than copied into a Buffer: covers
    // can run to megabytes.
    private fun ByteArray.toResult() = SourceFetchResult(
        source = ImageSource(ByteArrayInputStream(this).source().buffer(), options.fileSystem),
        mimeType = null,
        dataSource = DataSource.DISK,
    )

    class Factory(private val context: Context) : Fetcher.Factory<coil3.Uri> {
        // Coil maps every android.net.Uri to its own type before asking a fetcher.
        override fun create(data: coil3.Uri, options: Options, imageLoader: ImageLoader): Fetcher? {
            val uri = data.toAndroidUri()
            return if (LocalArtwork.isFileArt(uri) || LocalArtwork.mediaStoreAlbumId(uri) != null) {
                LocalArtworkFetcher(context.applicationContext, uri, options)
            } else {
                null
            }
        }
    }
}

/**
 * Media3's side of [LocalArtwork], wrapped around the music session's own
 * loader in MusicService: the media session asks its bitmap loader
 * for the cover the notification, the lock screen and Android Auto's now
 * playing show. Everything goes to [delegate] as before; a `koda-art:` URI is
 * read here, and a MediaStore album art URI that fails is retried from the
 * album's files.
 */
@UnstableApi
class LocalArtworkBitmapLoader(
    context: Context,
    private val delegate: BitmapLoader,
) : BitmapLoader {

    private val context = context.applicationContext

    override fun supportsMimeType(mimeType: String): Boolean = delegate.supportsMimeType(mimeType)

    override fun decodeBitmap(data: ByteArray): ListenableFuture<Bitmap> = delegate.decodeBitmap(data)

    override fun loadBitmap(uri: Uri): ListenableFuture<Bitmap> {
        if (LocalArtwork.isFileArt(uri)) {
            return decodeLater { LocalArtwork.readFileArt(uri) }
        }
        val albumId = LocalArtwork.mediaStoreAlbumId(uri) ?: return delegate.loadBitmap(uri)
        return Futures.catchingAsync(
            delegate.loadBitmap(uri),
            Exception::class.java,
            { decodeLater { LocalArtwork.readAlbumArt(context, albumId) } },
            MoreExecutors.directExecutor(),
        )
    }

    /** Reads off the session's thread, then decodes with the delegate's own size limit. */
    private fun decodeLater(read: () -> ByteArray?): ListenableFuture<Bitmap> {
        val bytes = reader.submit<ByteArray> {
            read() ?: throw FileNotFoundException("No embedded picture")
        }
        return Futures.transformAsync(bytes, delegate::decodeBitmap, MoreExecutors.directExecutor())
    }

    private companion object {
        /** One thread: the session asks for one cover at a time. */
        val reader: ListeningExecutorService by lazy {
            MoreExecutors.listeningDecorator(
                Executors.newSingleThreadExecutor { runnable ->
                    Thread(runnable, "KodaLocalArtwork").apply { isDaemon = true }
                }
            )
        }
    }
}

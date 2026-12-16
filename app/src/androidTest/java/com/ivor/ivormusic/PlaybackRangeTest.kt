package com.ivor.ivormusic

import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.test.platform.app.InstrumentationRegistry
import com.ivor.ivormusic.data.NetworkPolicy
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.*
import org.junit.Test
import java.io.File

@UnstableApi
class PlaybackRangeTest {
    @Test fun seekThenReadFromCache() {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val dir = File(context.cacheDir, "range-test-${System.nanoTime()}")
        val db = StandaloneDatabaseProvider(context)
        val cache = SimpleCache(dir, LeastRecentlyUsedCacheEvictor(1024 * 1024), db)
        var hits = 0
        val client = NetworkPolicy.builder("Fixture").addInterceptor { chain ->
            hits++
            val request = chain.request()
            assertEquals("bytes=3-5", request.header("Range"))
            assertEquals("fixture", request.header("User-Agent"))
            Response.Builder().request(request).protocol(Protocol.HTTP_1_1)
                .code(206).message("Partial Content").header("content-range", "bytes 3-5/10")
                .body("def".toResponseBody()).build()
        }.build()
        try {
            val factory = CacheDataSource.Factory().setCache(cache)
                .setUpstreamDataSourceFactory(OkHttpDataSource.Factory(client))
            repeat(2) {
                val source = factory.createDataSource()
                try {
                    source.open(DataSpec.Builder().setUri("https://fixture.invalid/audio")
                        .setHttpRequestHeaders(mapOf("User-Agent" to "fixture"))
                        .setPosition(3).setLength(3).build())
                    val bytes = ByteArray(3)
                    assertEquals(3, source.read(bytes, 0, 3))
                    assertEquals("def", String(bytes))
                } finally { source.close() }
            }
            assertEquals(1, hits)
        } finally {
            cache.release()
            SimpleCache.delete(dir, db)
            db.close()
        }
    }
}

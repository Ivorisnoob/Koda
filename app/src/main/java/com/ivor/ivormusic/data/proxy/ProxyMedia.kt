package com.ivor.ivormusic.data.proxy

import android.content.Context
import com.ivor.ivormusic.data.NetworkPolicy
import androidx.media3.common.util.BitmapLoader
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DataSourceBitmapLoader
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.session.MediaSession

/** Media3 pieces that fetch on their own, pointed through Koda's proxy routing. */
@UnstableApi
object ProxyMedia {

    /**
     * The artwork loader for a media session: the notification, the lock
     * screen and Android Auto get their covers from it. Media3's own default,
     * with the same size limit, but fetching through [NetworkPolicy.media]
     * so covers follow the proxy like everything else.
     */
    fun sessionBitmapLoader(context: Context): BitmapLoader =
        DataSourceBitmapLoader.Builder(context)
            .setDataSourceFactory(DefaultDataSource.Factory(context, NetworkPolicy.media(8_000, 8_000)))
            // Media3's own setting: room for the decoder's power-of-two step,
            // which the session then scales down precisely.
            .setMaximumOutputDimension(MediaSession.getBitmapDimensionLimit(context) * 2 - 1)
            .build()
}

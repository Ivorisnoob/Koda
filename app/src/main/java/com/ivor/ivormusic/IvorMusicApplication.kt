package com.ivor.ivormusic

import android.app.Application
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.network.cachecontrol.CacheControlCacheStrategy
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.request.addLastModifiedToFileCacheKey
import com.ivor.ivormusic.data.CrashReporter
import com.ivor.ivormusic.data.LocalVideoThumbnail
import com.ivor.ivormusic.data.LocalVideoThumbnailFetcher
import com.ivor.ivormusic.data.proxy.KodaProxy
import com.ivor.ivormusic.data.proxy.buildThroughProxy
import okhttp3.OkHttpClient

class IvorMusicApplication : Application(), SingletonImageLoader.Factory {

    /**
     * The proxy goes in before anything else runs, content providers
     * included: every OkHttp client copies the process's proxy selector when
     * it is built, so this is the one moment that catches them all.
     */
    override fun attachBaseContext(base: android.content.Context) {
        super.attachBaseContext(base)
        KodaProxy.install(base)
    }

    override fun onCreate() {
        super.onCreate()
        // Installed before anything else can crash, so the bug reporter has a
        // file to offer on the next launch. It wraps - never replaces - the
        // platform handler.
        CrashReporter.install(this)
        // Reconcile the persisted periodic job with the user's current opt-in.
        // The setting handler does the same immediately when the value changes.
        com.ivor.ivormusic.work.UploadCheckWorker.sync(this)
        com.ivor.ivormusic.work.ScheduledBackupWorker.sync(this)
        // Discord Rich Presence (no-ops until the user turns it on in Settings
        // AND the Discord app is installed and signed in).
        // Observes playback state only; it can never affect audio delivery,
        // and every failure stays contained so a missing Discord install
        // cannot reach startup.
        com.ivor.ivormusic.presence.DiscordPresenceManager.start(this)
        // Keep offline: albums and playlists whose songs this device keeps
        // downloaded, songs added later included, marked here or (with Koda
        // Cloud) on another device. Before Koda Cloud, which hands it marks.
        com.ivor.ivormusic.data.OfflineKeeper.start(this)
        // Finishes a profile switch Koda was closed in the middle of; says
        // nothing otherwise. Off the main thread: it opens the account store.
        Thread { com.ivor.ivormusic.data.ProfileSettings.follow(this) }.start()
        // Koda Cloud: nothing happens until the active profile has an account,
        // and a build without the native client says so in Settings instead.
        com.ivor.ivormusic.cloud.KodaCloud.start(this)
        // Its live connection (other devices on now, remote control, Play
        // here) runs while Koda is on screen or playing.
        com.ivor.ivormusic.cloud.CloudLive.start(this)
        // Friends, on a server and with a client that have them; nothing otherwise.
        com.ivor.ivormusic.cloud.CloudFriends.start(this)
        // The Koda profile's face and name as the card friends see.
        com.ivor.ivormusic.cloud.CloudCard.start(this)
        // Videos kept for a quick replay when Koda was last closed.
        com.ivor.ivormusic.data.CacheManager.tidyAtStart(this)
        // A new proxy is a new address to YouTube: stream addresses resolved
        // under the old one may be refused, and an open live connection keeps
        // going the old way until it is replaced.
        KodaProxy.addRouteListener {
            com.ivor.ivormusic.data.VideoStreamResolutionCache.dropResolved()
            com.ivor.ivormusic.cloud.CloudLive.routeChanged()
        }
        registerActivityLifecycleCallbacks(object : ActivityLifecycleCallbacks {
            /** Activities between onStart and onStop: above zero, Koda is on screen. */
            private var visible = 0

            override fun onActivityStarted(activity: android.app.Activity) {
                com.ivor.ivormusic.cloud.KodaCloud.becameActive()
                if (visible++ == 0) {
                    com.ivor.ivormusic.cloud.CloudLive.foregroundChanged(true)
                    com.ivor.ivormusic.cloud.CloudFriends.foregroundChanged(true)
                    com.ivor.ivormusic.ui.festive.FestiveIcon.onForeground(activity)
                }
            }
            override fun onActivityCreated(activity: android.app.Activity, savedInstanceState: android.os.Bundle?) {}
            override fun onActivityResumed(activity: android.app.Activity) {}
            override fun onActivityPaused(activity: android.app.Activity) {}
            override fun onActivityStopped(activity: android.app.Activity) {
                visible = (visible - 1).coerceAtLeast(0)
                if (visible == 0) {
                    com.ivor.ivormusic.cloud.CloudLive.foregroundChanged(false)
                    com.ivor.ivormusic.cloud.CloudFriends.foregroundChanged(false)
                    // The launcher icon is only swapped once Koda is off
                    // screen; a rotation stops the activity too, and is not that.
                    if (!activity.isChangingConfigurations) {
                        com.ivor.ivormusic.ui.festive.FestiveIcon.onBackground(activity)
                    }
                }
            }
            override fun onActivitySaveInstanceState(activity: android.app.Activity, outState: android.os.Bundle) {}
            override fun onActivityDestroyed(activity: android.app.Activity) {}
        })
    }

    /**
     * The one Coil loader for the whole process. AsyncImage and every direct
     * ImageRequest (artwork color extraction, notification artwork, downloads)
     * resolve to this instance through Context.imageLoader, so they share one
     * memory cache, one disk cache and one connection pool instead of each
     * call site building its own loader.
     *
     * The network fetcher is Coil's own, built through the proxy routing. It
     * honours Cache-Control, and a file's cache key carries its last-modified
     * time: Coil 3 dropped both defaults, and without them a replaced picture
     * at the same address keeps showing the old one.
     */
    @OptIn(coil3.annotation.ExperimentalCoilApi::class)
    override fun newImageLoader(context: PlatformContext): ImageLoader =
        ImageLoader.Builder(this)
            .diskCache { com.ivor.ivormusic.data.CacheManager.pictureDiskCache(this) }
            .addLastModifiedToFileCacheKey(true)
            .components {
                add(
                    OkHttpNetworkFetcherFactory(
                        callFactory = { OkHttpClient.Builder().buildThroughProxy() },
                        cacheStrategy = { CacheControlCacheStrategy() },
                    )
                )
                add(LocalVideoThumbnailFetcher.Factory(this@IvorMusicApplication))
                add(LocalVideoThumbnailFetcher.ThumbnailKeyer())
                // Device songs' cover URIs only, opened as Coil would open them,
                // falling back to the picture inside the files when Android's
                // media library has none. Any other image resolves as before.
                add(com.ivor.ivormusic.data.LocalArtworkFetcher.Factory(this@IvorMusicApplication))
            }
            .build()
}

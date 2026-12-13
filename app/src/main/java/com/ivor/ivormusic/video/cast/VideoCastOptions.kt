package com.ivor.ivormusic.video.cast

import android.content.Context
import androidx.annotation.Keep
import com.google.android.gms.cast.CastMediaControlIntent
import com.google.android.gms.cast.framework.CastOptions
import com.google.android.gms.cast.framework.OptionsProvider
import com.google.android.gms.cast.framework.SessionProvider
import com.google.android.gms.cast.framework.media.CastMediaOptions
import com.google.android.gms.cast.framework.media.NotificationOptions
import com.ivor.ivormusic.MainActivity

@Keep
class VideoCastOptions : OptionsProvider {
    override fun getCastOptions(context: Context): CastOptions = CastOptions.Builder()
        .setReceiverApplicationId(CastMediaControlIntent.DEFAULT_MEDIA_RECEIVER_APPLICATION_ID)
        .setEnableReconnectionService(true)
        .setResumeSavedSession(true)
        // A file grant is tied to a particular receiver address.
        .setSessionTransferEnabled(false)
        .setCastMediaOptions(
            CastMediaOptions.Builder()
                .setMediaSessionEnabled(true)
                .setNotificationOptions(
                    NotificationOptions.Builder()
                        .setTargetActivityClassName(MainActivity::class.java.name)
                        .build()
                )
                .build()
        )
        .build()

    override fun getAdditionalSessionProviders(context: Context): List<SessionProvider> = emptyList()
}

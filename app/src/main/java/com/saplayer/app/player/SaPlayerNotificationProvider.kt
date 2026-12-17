package com.saplayer.app.player

import android.content.Context
import androidx.annotation.OptIn
import androidx.annotation.StringRes
import androidx.media3.common.MediaMetadata
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import com.saplayer.app.R

/**
 * Default Media3 media notification with the sleep timer status appended to the content text,
 * mirroring the remaining time shown on the Now Playing screen (FR-7.4).
 */
@OptIn(UnstableApi::class)
class SaPlayerNotificationProvider(
    context: Context,
    channelId: String,
    @StringRes channelNameRes: Int,
    private val sleepTimerTextProvider: () -> String?,
) : DefaultMediaNotificationProvider(
    context.applicationContext,
    object : DefaultMediaNotificationProvider.NotificationIdProvider {
        override fun getNotificationId(mediaSession: MediaSession): Int =
            DefaultMediaNotificationProvider.DEFAULT_NOTIFICATION_ID
    },
    channelId,
    channelNameRes,
) {

    init {
        setSmallIcon(R.drawable.ic_stat_saplayer)
    }

    override fun getNotificationContentText(metadata: MediaMetadata): CharSequence? {
        val baseText = super.getNotificationContentText(metadata)
        val sleepTimerText = sleepTimerTextProvider()
        if (sleepTimerText.isNullOrBlank()) return baseText
        if (baseText.isNullOrBlank()) return sleepTimerText
        return "$baseText • $sleepTimerText"
    }
}

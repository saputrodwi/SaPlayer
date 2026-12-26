package com.saplayer.app.player

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.util.Log
import android.util.LruCache
import android.view.View
import android.widget.RemoteViews
import androidx.annotation.OptIn
import androidx.annotation.StringRes
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.IconCompat
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.CommandButton
import androidx.media3.session.MediaNotification
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaStyleNotificationHelper
import androidx.media3.session.SessionCommand
import com.google.common.collect.ImmutableList
import com.saplayer.app.R
import com.saplayer.app.domain.NotificationButton
import com.saplayer.app.domain.NotificationPolicy
import com.saplayer.app.domain.NotificationThemeRules
import com.saplayer.app.domain.model.NotificationStyle
import kotlin.math.min

/**
 * Media notification provider for SaPlayer (M6, FR-N1–FR-N4).
 *
 * [NotificationStyle.STANDARD] mirrors the Media3 default notification (previous / play-pause /
 * next). [NotificationStyle.RICH] adds custom compact and expanded layouts with the real cover
 * art, a themed background, a progress bar, up to five actions (shuffle, previous, play-pause,
 * next, repeat), and a small equalizer that the service advances only while playing, rich style,
 * and battery saver is off. Custom RemoteViews are best effort: any failure falls back to the
 * standard MediaStyle notification so playback controls never disappear.
 */
@OptIn(UnstableApi::class)
class SaPlayerNotificationProvider(
    context: Context,
    private val channelId: String,
    @StringRes private val channelNameRes: Int,
    private val artworkLoader: NotificationArtworkLoader,
    private val statusProvider: () -> NotificationStatus,
) : MediaNotification.Provider {

    /** Snapshot of everything the notification needs; computed by the service on each refresh. */
    data class NotificationStatus(
        val style: NotificationStyle = NotificationStyle.STANDARD,
        val dynamicColor: Boolean = true,
        val showOnLockScreen: Boolean = true,
        val showShuffleButton: Boolean = true,
        val showRepeatButton: Boolean = true,
        val accentColor: Long = 0xFF0D63FFL,
        val gradientStart: Long = 0xFF0D63FFL,
        val gradientEnd: Long = 0xFF00C9A7L,
        val sleepTimerText: String? = null,
        val isPlaying: Boolean = false,
        val animateEqualizer: Boolean = false,
        val shuffleEnabled: Boolean = false,
        val repeatMode: RepeatMode = RepeatMode.OFF,
    )

    private val appContext = context.applicationContext
    private val notificationManager =
        appContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
    private val loadingArtworkKeys = HashSet<String>()
    private val fallbackCoverCache = LruCache<String, Bitmap>(12)
    private val neutralCoverCache = LruCache<String, Bitmap>(4)
    private val roundedCoverCache = LruCache<String, Bitmap>(12)
    private val equalizerCache = LruCache<String, Bitmap>(16)
    private var channelReady = false

    @Volatile
    private var notificationUpdatesAllowed = true

    /** Prevents late artwork callbacks from re-posting a notification after teardown. */
    fun stopNotificationUpdates() {
        notificationUpdatesAllowed = false
    }

    override fun createNotification(
        mediaSession: MediaSession,
        mediaButtonPreferences: ImmutableList<CommandButton>,
        actionFactory: MediaNotification.ActionFactory,
        onNotificationChangedCallback: MediaNotification.Provider.Callback,
    ): MediaNotification {
        ensureNotificationChannel()
        return buildNotification(
            mediaSession = mediaSession,
            actionFactory = actionFactory,
            callback = onNotificationChangedCallback,
            allowArtworkLoad = true,
        )
    }

    override fun handleCustomCommand(session: MediaSession, action: String, extras: Bundle): Boolean =
        when (action) {
            ACTION_TOGGLE_SHUFFLE -> {
                val player = session.player
                player.shuffleModeEnabled = !player.shuffleModeEnabled
                true
            }
            ACTION_TOGGLE_REPEAT -> {
                cycleRepeat(session.player)
                true
            }
            else -> false
        }

    private fun buildNotification(
        mediaSession: MediaSession,
        actionFactory: MediaNotification.ActionFactory,
        callback: MediaNotification.Provider.Callback,
        allowArtworkLoad: Boolean,
    ): MediaNotification {
        val status = statusProvider()
        val player = mediaSession.player
        val metadata = player.mediaMetadata
        val localUri = player.currentMediaItem?.localConfiguration?.uri
        val artworkLookup = artworkLoader.lookup(metadata, localUri)
        val artwork = (artworkLookup as? NotificationArtworkLoader.Lookup.Ready)?.artwork
        val artworkLoading = artworkLookup == NotificationArtworkLoader.Lookup.NotLoaded
        if (allowArtworkLoad && artworkLoading) {
            requestArtwork(mediaSession, metadata, localUri, actionFactory, callback)
        }

        val rich = status.style == NotificationStyle.RICH
        val accent = artwork?.accentColor ?: status.accentColor
        val background = NotificationThemeRules.richBackground(accent, status.dynamicColor)
        val buttons = NotificationPolicy.expandedButtons(
            style = status.style,
            showShuffle = status.showShuffleButton,
            showRepeat = status.showRepeatButton,
        )
        val actions = buildActions(mediaSession, actionFactory, buttons, status)
        val compactIndices = buttons.indices.filter { buttons[it].isCompactAction() }

        val title = metadata.title?.toString()?.takeIf { it.isNotBlank() }
            ?: appContext.getString(R.string.unknown_title)
        val contentText = buildContentText(metadata, status.sleepTimerText)
        val album = metadata.albumTitle?.toString()?.takeIf { it.isNotBlank() }

        val builder = NotificationCompat.Builder(appContext, channelId)
        val styleAndViews = createMediaStyle(
            mediaSession = mediaSession,
            rich = rich,
            buttons = buttons,
            actions = actions,
            status = status,
            background = background,
            title = title,
            contentText = contentText,
            album = album,
            player = player,
            artwork = artwork,
            artworkLoading = artworkLoading,
            compactIndices = compactIndices,
        )
        styleAndViews.views?.let { (compact, expanded) ->
            builder.setCustomContentView(compact)
            builder.setCustomBigContentView(expanded)
        }
        builder.setStyle(styleAndViews.style)

        actions.forEach(builder::addAction)
        builder
            .setContentTitle(title)
            .setContentText(contentText)
            .setContentIntent(mediaSession.sessionActivity)
            .setDeleteIntent(
                actionFactory.createMediaActionPendingIntent(
                    mediaSession,
                    Player.COMMAND_STOP.toLong(),
                ),
            )
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setShowWhen(false)
            .setSmallIcon(R.drawable.ic_stat_saplayer)
            .setCategory(NotificationCompat.CATEGORY_TRANSPORT)
            .setVisibility(
                if (status.showOnLockScreen) {
                    NotificationCompat.VISIBILITY_PUBLIC
                } else {
                    NotificationCompat.VISIBILITY_SECRET
                },
            )
            .setOngoing(false)
            .setLargeIcon(
                artwork?.bitmap ?: if (artworkLoading) {
                    neutralCover(LARGE_ICON_DP)
                } else {
                    fallbackCover(LARGE_ICON_DP, status.gradientStart, status.gradientEnd)
                },
            )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            builder.setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
        }
        if (status.dynamicColor) {
            builder.setColor(accent.toInt()).setColorized(true)
        }

        val notification: Notification = builder.build()
        return MediaNotification(DEFAULT_NOTIFICATION_ID, notification)
    }

    private data class StyleAndViews(
        val style: MediaStyleNotificationHelper.MediaStyle,
        val views: Pair<RemoteViews, RemoteViews>? = null,
    )

    /**
     * Builds the MediaStyle, adding custom RemoteViews for the rich style. If custom views cannot
     * be created the standard MediaStyle is used, so playback controls never disappear (FR-N3).
     */
    private fun createMediaStyle(
        mediaSession: MediaSession,
        rich: Boolean,
        buttons: List<NotificationButton>,
        actions: List<NotificationCompat.Action>,
        status: NotificationStatus,
        background: Long,
        title: String,
        contentText: String,
        album: String?,
        player: Player,
        artwork: NotificationArtworkLoader.Artwork?,
        artworkLoading: Boolean,
        compactIndices: List<Int>,
    ): StyleAndViews {
        if (rich) {
            try {
                val contentIntent = mediaSession.sessionActivity
                val compact = buildCompactView(
                    contentIntent = contentIntent,
                    buttons = buttons,
                    actions = actions,
                    status = status,
                    background = background,
                    title = title,
                    contentText = contentText,
                    artwork = artwork,
                    artworkLoading = artworkLoading,
                )
                val expanded = buildExpandedView(
                    contentIntent = contentIntent,
                    buttons = buttons,
                    actions = actions,
                    status = status,
                    background = background,
                    title = title,
                    contentText = contentText,
                    album = album,
                    player = player,
                    artwork = artwork,
                    artworkLoading = artworkLoading,
                )
                val style = MediaStyleNotificationHelper.DecoratedMediaCustomViewStyle(mediaSession)
                style.setShowActionsInCompactView(*compactIndices.toIntArray())
                return StyleAndViews(style, compact to expanded)
            } catch (e: Exception) {
                Log.w(TAG, "Custom notification views failed; using standard MediaStyle", e)
            }
        }
        val style = MediaStyleNotificationHelper.MediaStyle(mediaSession)
        style.setShowActionsInCompactView(*compactIndices.toIntArray())
        return StyleAndViews(style)
    }

    private fun buildCompactView(
        contentIntent: PendingIntent?,
        buttons: List<NotificationButton>,
        actions: List<NotificationCompat.Action>,
        status: NotificationStatus,
        background: Long,
        title: String,
        contentText: String,
        artwork: NotificationArtworkLoader.Artwork?,
        artworkLoading: Boolean,
    ): RemoteViews {
        val views = RemoteViews(appContext.packageName, R.layout.notification_compact)
        contentIntent?.let { views.setOnClickPendingIntent(R.id.notif_compact_root, it) }
        views.setInt(R.id.notif_compact_root, "setBackgroundColor", background.toInt())
        views.setImageViewBitmap(
            R.id.notif_compact_cover,
            displayCover(
                artwork = artwork,
                artworkLoading = artworkLoading,
                sizeDp = COMPACT_COVER_DP,
                gradientStart = status.gradientStart,
                gradientEnd = status.gradientEnd,
            ),
        )
        views.setTextViewText(R.id.notif_compact_title, title)
        views.setTextViewText(R.id.notif_compact_text, contentText)
        bindAction(views, R.id.notif_compact_prev, buttons, actions, NotificationButton.PREVIOUS, status)
        bindPlayPause(views, R.id.notif_compact_play_pause, buttons, actions, status)
        bindAction(views, R.id.notif_compact_next, buttons, actions, NotificationButton.NEXT, status)
        return views
    }

    private fun buildExpandedView(
        contentIntent: PendingIntent?,
        buttons: List<NotificationButton>,
        actions: List<NotificationCompat.Action>,
        status: NotificationStatus,
        background: Long,
        title: String,
        contentText: String,
        album: String?,
        player: Player,
        artwork: NotificationArtworkLoader.Artwork?,
        artworkLoading: Boolean,
    ): RemoteViews {
        val views = RemoteViews(appContext.packageName, R.layout.notification_expanded)
        contentIntent?.let { views.setOnClickPendingIntent(R.id.notif_expanded_root, it) }
        views.setInt(R.id.notif_expanded_root, "setBackgroundColor", background.toInt())
        views.setImageViewBitmap(
            R.id.notif_cover,
            displayCover(
                artwork = artwork,
                artworkLoading = artworkLoading,
                sizeDp = EXPANDED_COVER_DP,
                gradientStart = status.gradientStart,
                gradientEnd = status.gradientEnd,
            ),
        )
        views.setTextViewText(R.id.notif_title, title)
        views.setTextViewText(R.id.notif_text, contentText)
        if (album != null) {
            views.setTextViewText(R.id.notif_album, album)
            views.setViewVisibility(R.id.notif_album, View.VISIBLE)
        } else {
            views.setViewVisibility(R.id.notif_album, View.GONE)
        }

        val duration = player.duration.takeIf { it > 0L } ?: 0L
        val position = player.currentPosition.coerceAtLeast(0L)
        val progress = if (duration > 0L) {
            ((position.toDouble() / duration.toDouble()) * 100.0).toInt().coerceIn(0, 100)
        } else {
            0
        }
        views.setProgressBar(R.id.notif_progress, 100, progress, false)

        if (status.isPlaying) {
            val frame = if (status.animateEqualizer) {
                ((SystemClock.uptimeMillis() / EQUALIZER_FRAME_MS) % EQUALIZER_FRAMES.size).toInt()
            } else {
                0
            }
            views.setImageViewBitmap(R.id.notif_equalizer, equalizerBitmap(frame))
            views.setViewVisibility(R.id.notif_equalizer, View.VISIBLE)
        } else {
            views.setViewVisibility(R.id.notif_equalizer, View.GONE)
        }

        val hasShuffle = buttons.contains(NotificationButton.SHUFFLE)
        views.setViewVisibility(
            R.id.notif_shuffle,
            if (hasShuffle) View.VISIBLE else View.GONE,
        )
        if (hasShuffle) {
            views.setImageViewResource(
                R.id.notif_shuffle,
                notificationShuffleIconRes(status.shuffleEnabled),
            )
            bindAction(
                views,
                R.id.notif_shuffle,
                buttons,
                actions,
                NotificationButton.SHUFFLE,
                status,
            )
        }

        val hasRepeat = buttons.contains(NotificationButton.REPEAT)
        views.setViewVisibility(
            R.id.notif_repeat,
            if (hasRepeat) View.VISIBLE else View.GONE,
        )
        if (hasRepeat) {
            views.setImageViewResource(
                R.id.notif_repeat,
                notificationRepeatIconRes(status.repeatMode),
            )
            bindAction(
                views,
                R.id.notif_repeat,
                buttons,
                actions,
                NotificationButton.REPEAT,
                status,
            )
        }

        bindAction(views, R.id.notif_prev, buttons, actions, NotificationButton.PREVIOUS, status)
        bindPlayPause(views, R.id.notif_play_pause, buttons, actions, status)
        bindAction(views, R.id.notif_next, buttons, actions, NotificationButton.NEXT, status)
        return views
    }

    private fun bindPlayPause(
        views: RemoteViews,
        viewId: Int,
        buttons: List<NotificationButton>,
        actions: List<NotificationCompat.Action>,
        status: NotificationStatus,
    ) {
        val index = buttons.indexOf(NotificationButton.PLAY_PAUSE)
        actions.getOrNull(index)?.actionIntent?.let { intent ->
            views.setOnClickPendingIntent(viewId, intent)
        }
        views.setImageViewResource(
            viewId,
            if (status.isPlaying) R.drawable.ic_pause else R.drawable.ic_play,
        )
        views.setContentDescription(
            viewId,
            appContext.getString(
                if (status.isPlaying) R.string.action_pause else R.string.action_play,
            ),
        )
    }

    private fun bindAction(
        views: RemoteViews,
        viewId: Int,
        buttons: List<NotificationButton>,
        actions: List<NotificationCompat.Action>,
        button: NotificationButton,
        status: NotificationStatus,
    ) {
        val index = buttons.indexOf(button)
        if (index >= 0) {
            actions.getOrNull(index)?.actionIntent?.let { intent ->
                views.setOnClickPendingIntent(viewId, intent)
            }
        }
        when (button) {
            NotificationButton.SHUFFLE -> views.setContentDescription(
                viewId,
                appContext.getString(shuffleDescriptionRes(status.shuffleEnabled)),
            )
            NotificationButton.REPEAT -> views.setContentDescription(
                viewId,
                appContext.getString(repeatDescriptionRes(status.repeatMode)),
            )
            else -> Unit
        }
    }

    private fun buildActions(
        mediaSession: MediaSession,
        actionFactory: MediaNotification.ActionFactory,
        buttons: List<NotificationButton>,
        status: NotificationStatus,
    ): List<NotificationCompat.Action> = buttons.map { button ->
        when (button) {
            NotificationButton.SHUFFLE -> actionFactory.createCustomActionFromCustomCommandButton(
                mediaSession,
                customCommandButton(
                    iconRes = notificationShuffleIconRes(status.shuffleEnabled),
                    titleRes = shuffleDescriptionRes(status.shuffleEnabled),
                    command = TOGGLE_SHUFFLE_COMMAND,
                ),
            )
            NotificationButton.REPEAT -> actionFactory.createCustomActionFromCustomCommandButton(
                mediaSession,
                customCommandButton(
                    iconRes = notificationRepeatIconRes(status.repeatMode),
                    titleRes = repeatDescriptionRes(status.repeatMode),
                    command = TOGGLE_REPEAT_COMMAND,
                ),
            )
            NotificationButton.PREVIOUS -> actionFactory.createMediaAction(
                mediaSession,
                IconCompat.createWithResource(appContext, R.drawable.ic_sa_skip_previous),
                appContext.getString(R.string.action_previous),
                Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM,
            )
            NotificationButton.PLAY_PAUSE -> actionFactory.createMediaAction(
                mediaSession,
                IconCompat.createWithResource(
                    appContext,
                    if (status.isPlaying) R.drawable.ic_pause else R.drawable.ic_play,
                ),
                appContext.getString(
                    if (status.isPlaying) R.string.action_pause else R.string.action_play,
                ),
                Player.COMMAND_PLAY_PAUSE,
            )
            NotificationButton.NEXT -> actionFactory.createMediaAction(
                mediaSession,
                IconCompat.createWithResource(appContext, R.drawable.ic_sa_skip_next),
                appContext.getString(R.string.action_next),
                Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM,
            )
        }
    }

    private fun customCommandButton(
        iconRes: Int,
        titleRes: Int,
        command: SessionCommand,
    ): CommandButton = CommandButton.Builder()
        .setIconResId(iconRes)
        .setDisplayName(appContext.getString(titleRes))
        .setSessionCommand(command)
        .build()

    private fun requestArtwork(
        mediaSession: MediaSession,
        metadata: MediaMetadata,
        localUri: Uri?,
        actionFactory: MediaNotification.ActionFactory,
        callback: MediaNotification.Provider.Callback,
    ) {
        val key = artworkLoader.sourceKey(metadata, localUri) ?: return
        synchronized(loadingArtworkKeys) {
            if (!loadingArtworkKeys.add(key)) return
        }
        artworkLoader.load(metadata, localUri) { _ ->
            synchronized(loadingArtworkKeys) {
                loadingArtworkKeys.remove(key)
            }
            if (!notificationUpdatesAllowed) return@load
            val player = mediaSession.player
            val currentKey = artworkLoader.sourceKey(
                player.mediaMetadata,
                player.currentMediaItem?.localConfiguration?.uri,
            )
            if (currentKey != key) return@load
            try {
                callback.onNotificationChanged(
                    buildNotification(
                        mediaSession = mediaSession,
                        actionFactory = actionFactory,
                        callback = callback,
                        allowArtworkLoad = false,
                    ),
                )
            } catch (e: Exception) {
                Log.w(TAG, "Could not refresh notification with artwork", e)
            }
        }
    }

    private fun buildContentText(metadata: MediaMetadata, sleepTimerText: String?): String {
        val artist = metadata.artist?.toString()?.takeIf { it.isNotBlank() }
        val sleep = sleepTimerText?.takeIf { it.isNotBlank() }
        return listOfNotNull(artist, sleep).joinToString(" • ")
    }

    private fun cycleRepeat(player: Player) {
        player.repeatMode = player.repeatMode.toRepeatMode().next().toPlayerRepeatMode()
    }

    private fun displayCover(
        artwork: NotificationArtworkLoader.Artwork?,
        artworkLoading: Boolean,
        sizeDp: Int,
        gradientStart: Long,
        gradientEnd: Long,
    ): Bitmap {
        if (artwork == null) {
            return if (artworkLoading) {
                neutralCover(sizeDp)
            } else {
                fallbackCover(sizeDp, gradientStart, gradientEnd)
            }
        }
        val key = "${System.identityHashCode(artwork.bitmap)}:$sizeDp"
        roundedCoverCache.get(key)?.let { return it }
        val rounded = roundedCover(artwork.bitmap, COVER_CORNER_RADIUS_RATIO)
        roundedCoverCache.put(key, rounded)
        return rounded
    }

    private fun roundedCover(source: Bitmap, radiusRatio: Float): Bitmap {
        val side = min(source.width, source.height)
        if (side <= 0) return source
        val square = if (source.width == side && source.height == side) {
            source
        } else {
            Bitmap.createBitmap(
                source,
                (source.width - side) / 2,
                (source.height - side) / 2,
                side,
                side,
            )
        }
        val output = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(output)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.shader = BitmapShader(square, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
        val radius = side * radiusRatio
        canvas.drawRoundRect(
            RectF(0f, 0f, side.toFloat(), side.toFloat()),
            radius,
            radius,
            paint,
        )
        return output
    }

    private fun neutralCover(sizeDp: Int): Bitmap {
        val density = appContext.resources.displayMetrics.density
        val sizePx = (sizeDp * density).toInt().coerceAtLeast(8)
        val key = "neutral:$sizePx"
        neutralCoverCache.get(key)?.let { return it }
        val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.color = NEUTRAL_COVER_COLOR.toInt()
        val radius = sizePx * COVER_CORNER_RADIUS_RATIO
        canvas.drawRoundRect(
            RectF(0f, 0f, sizePx.toFloat(), sizePx.toFloat()),
            radius,
            radius,
            paint,
        )
        neutralCoverCache.put(key, bitmap)
        return bitmap
    }

    private fun fallbackCover(sizeDp: Int, startColor: Long, endColor: Long): Bitmap {
        val density = appContext.resources.displayMetrics.density
        val sizePx = (sizeDp * density).toInt().coerceAtLeast(8)
        val key = "$sizePx:$startColor:$endColor"
        fallbackCoverCache.get(key)?.let { return it }
        val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.shader = LinearGradient(
            0f,
            0f,
            sizePx.toFloat(),
            sizePx.toFloat(),
            startColor.toInt(),
            endColor.toInt(),
            Shader.TileMode.CLAMP,
        )
        val radius = sizePx * COVER_CORNER_RADIUS_RATIO
        canvas.drawRoundRect(
            RectF(0f, 0f, sizePx.toFloat(), sizePx.toFloat()),
            radius,
            radius,
            paint,
        )
        val glyph = ContextCompat.getDrawable(appContext, R.drawable.ic_sa_song)
        if (glyph != null) {
            val glyphSize = (sizePx * COVER_GLYPH_RATIO).toInt()
            val left = (sizePx - glyphSize) / 2
            glyph.setBounds(left, left, left + glyphSize, left + glyphSize)
            glyph.setTint(RICH_ON_BACKGROUND)
            glyph.draw(canvas)
        }
        fallbackCoverCache.put(key, bitmap)
        return bitmap
    }

    private fun equalizerBitmap(frameIndex: Int): Bitmap {
        val density = appContext.resources.displayMetrics.density
        val widthPx = (EQUALIZER_WIDTH_DP * density).toInt().coerceAtLeast(8)
        val heightPx = (EQUALIZER_HEIGHT_DP * density).toInt().coerceAtLeast(8)
        val key = "${widthPx}x$heightPx:$frameIndex"
        equalizerCache.get(key)?.let { return it }
        val bitmap = Bitmap.createBitmap(widthPx, heightPx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG)
        paint.color = RICH_ON_BACKGROUND
        val levels = EQUALIZER_FRAMES[frameIndex % EQUALIZER_FRAMES.size]
        val barCount = levels.size
        val gap = widthPx * 0.16f / (barCount - 1).coerceAtLeast(1)
        val barWidth = (widthPx - gap * (barCount - 1)) / barCount
        val radius = barWidth / 2f
        for (index in 0 until barCount) {
            val barHeight = (heightPx * levels[index]).coerceAtLeast(barWidth)
            val left = index * (barWidth + gap)
            val top = heightPx - barHeight
            canvas.drawRoundRect(
                RectF(left, top, left + barWidth, heightPx.toFloat()),
                radius,
                radius,
                paint,
            )
        }
        equalizerCache.put(key, bitmap)
        return bitmap
    }

    private fun ensureNotificationChannel() {
        if (channelReady) return
        if (notificationManager.getNotificationChannel(channelId) == null) {
            val channel = NotificationChannel(
                channelId,
                appContext.getString(channelNameRes),
                NotificationManager.IMPORTANCE_LOW,
            )
            channel.setShowBadge(false)
            notificationManager.createNotificationChannel(channel)
        }
        channelReady = true
    }

    private fun NotificationButton.isCompactAction(): Boolean =
        this == NotificationButton.PREVIOUS ||
            this == NotificationButton.PLAY_PAUSE ||
            this == NotificationButton.NEXT

    companion object {
        private const val TAG = "SaPlayerNotification"

        /** Notification id used for the single media notification (matches Media3's default). */
        const val DEFAULT_NOTIFICATION_ID = 1001

        /** Group key so the media notification is not auto-grouped with other notifications. */
        const val GROUP_KEY = "com.saplayer.app.media"

        const val ACTION_TOGGLE_SHUFFLE = "com.saplayer.app.action.TOGGLE_SHUFFLE"
        const val ACTION_TOGGLE_REPEAT = "com.saplayer.app.action.TOGGLE_REPEAT"

        val TOGGLE_SHUFFLE_COMMAND = SessionCommand(ACTION_TOGGLE_SHUFFLE, Bundle.EMPTY)
        val TOGGLE_REPEAT_COMMAND = SessionCommand(ACTION_TOGGLE_REPEAT, Bundle.EMPTY)

        private const val RICH_ON_BACKGROUND = 0xFFFFFFFF.toInt()
        private const val EQUALIZER_FRAME_MS = NotificationPolicy.EQUALIZER_FRAME_MS
        private const val EQUALIZER_WIDTH_DP = 28
        private const val EQUALIZER_HEIGHT_DP = 22
        private const val COMPACT_COVER_DP = 40
        private const val EXPANDED_COVER_DP = 64
        private const val LARGE_ICON_DP = 128
        private const val COVER_CORNER_RADIUS_RATIO = 0.22f
        private const val COVER_GLYPH_RATIO = 0.46f
        private const val NEUTRAL_COVER_COLOR = 0xFF2E3136L

        /** Four looping equalizer frames; each value is a bar height fraction (0..1). */
        private val EQUALIZER_FRAMES = arrayOf(
            floatArrayOf(0.35f, 0.95f, 0.55f, 0.75f),
            floatArrayOf(0.90f, 0.40f, 1.00f, 0.50f),
            floatArrayOf(0.50f, 0.80f, 0.35f, 0.95f),
            floatArrayOf(1.00f, 0.50f, 0.70f, 0.40f),
        )

        /**
         * Media button preferences published to the session so system UIs and Bluetooth controls
         * show the same actions as the notification (FR-N2).
         */
        fun mediaButtonPreferences(
            context: Context,
            style: NotificationStyle,
            showShuffle: Boolean,
            showRepeat: Boolean,
            shuffleEnabled: Boolean = false,
            repeatMode: RepeatMode = RepeatMode.OFF,
        ): List<CommandButton> =
            NotificationPolicy.expandedButtons(style, showShuffle, showRepeat).map { button ->
                when (button) {
                    NotificationButton.SHUFFLE -> CommandButton.Builder()
                        .setIconResId(notificationShuffleIconRes(shuffleEnabled))
                        .setDisplayName(context.getString(shuffleDescriptionRes(shuffleEnabled)))
                        .setSessionCommand(TOGGLE_SHUFFLE_COMMAND)
                        .build()
                    NotificationButton.PREVIOUS -> CommandButton.Builder()
                        .setIconResId(R.drawable.ic_sa_skip_previous)
                        .setDisplayName(context.getString(R.string.action_previous))
                        .setPlayerCommand(Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM)
                        .build()
                    NotificationButton.PLAY_PAUSE -> CommandButton.Builder()
                        .setIconResId(R.drawable.ic_play)
                        .setDisplayName(context.getString(R.string.action_play))
                        .setPlayerCommand(Player.COMMAND_PLAY_PAUSE)
                        .build()
                    NotificationButton.NEXT -> CommandButton.Builder()
                        .setIconResId(R.drawable.ic_sa_skip_next)
                        .setDisplayName(context.getString(R.string.action_next))
                        .setPlayerCommand(Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM)
                        .build()
                    NotificationButton.REPEAT -> CommandButton.Builder()
                        .setIconResId(notificationRepeatIconRes(repeatMode))
                        .setDisplayName(context.getString(repeatDescriptionRes(repeatMode)))
                        .setSessionCommand(TOGGLE_REPEAT_COMMAND)
                        .build()
                }
            }
    }
}

private fun notificationShuffleIconRes(enabled: Boolean): Int =
    if (enabled) R.drawable.ic_notif_shuffle_on else R.drawable.ic_notif_shuffle_off

private fun notificationRepeatIconRes(repeatMode: RepeatMode): Int = when (repeatMode) {
    RepeatMode.OFF -> R.drawable.ic_notif_repeat_off
    RepeatMode.ALL -> R.drawable.ic_notif_repeat_all
    RepeatMode.ONE -> R.drawable.ic_notif_repeat_one
}

@StringRes
private fun shuffleDescriptionRes(enabled: Boolean): Int =
    if (enabled) R.string.action_shuffle_on else R.string.action_shuffle_off

@StringRes
private fun repeatDescriptionRes(repeatMode: RepeatMode): Int = when (repeatMode) {
    RepeatMode.OFF -> R.string.action_repeat_off
    RepeatMode.ALL -> R.string.action_repeat_all
    RepeatMode.ONE -> R.string.action_repeat_one
}

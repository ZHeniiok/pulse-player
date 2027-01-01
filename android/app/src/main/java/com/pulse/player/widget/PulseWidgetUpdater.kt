package com.pulse.player.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.view.View
import android.widget.RemoteViews
import com.pulse.player.MainActivity
import com.pulse.player.R
import com.pulse.player.data.Track
import com.pulse.player.data.TrackRepository
import com.pulse.player.player.PersistedQueueSnapshot
import com.pulse.player.player.QueueRestorePlanner
import com.pulse.player.ui.i18n.CopyText
import com.pulse.player.ui.i18n.playerLanguage
import java.io.File
import java.util.concurrent.Executor

object PulseWidgetUpdater {
    private const val QUEUE_PREFS_NAME = "pulse_playback_queue_prefs"
    private const val KEY_QUEUE_SNAPSHOT = "queue_snapshot_v1"
    private const val COVER_MIN_WIDTH_DP = 240

    private data class LiveWidgetState(
        val title: String?,
        val artist: String?,
        val artworkUriString: String?,
        val hasTrack: Boolean,
        val isPlaying: Boolean
    )

    @Volatile
    private var latestLiveState: LiveWidgetState? = null

    fun clearLiveState() {
        latestLiveState = null
    }

    fun widgetIds(context: Context): IntArray {
        val manager = AppWidgetManager.getInstance(context.applicationContext) ?: return IntArray(0)
        val component = ComponentName(context.applicationContext, PulseWidgetProvider::class.java)
        return runCatching { manager.getAppWidgetIds(component) }.getOrDefault(IntArray(0))
    }

    fun hasWidgets(context: Context): Boolean = widgetIds(context).isNotEmpty()

    fun updateAllFromServiceAsync(
        context: Context,
        executor: Executor,
        title: String?,
        artist: String?,
        artworkUriString: String?,
        hasTrack: Boolean,
        isPlaying: Boolean,
        forceDetachedThread: Boolean = false
    ) {
        val appContext = context.applicationContext
        val ids = widgetIds(appContext)
        if (ids.isEmpty()) return

        if (forceDetachedThread) {
            clearLiveState()
        } else {
            latestLiveState = if (hasTrack && !title.isNullOrBlank()) {
                LiveWidgetState(
                    title = title,
                    artist = artist,
                    artworkUriString = artworkUriString,
                    hasTrack = true,
                    isPlaying = isPlaying
                )
            } else {
                null
            }
        }

        val task = Runnable {
            updateWidgets(
                context = appContext,
                appWidgetIds = ids,
                title = title,
                artist = artist,
                artworkUriString = artworkUriString,
                hasTrack = hasTrack,
                isPlaying = isPlaying
            )
        }

        if (forceDetachedThread) {
            Thread(task, "pulse-widget-stop").apply {
                isDaemon = true
                start()
            }
        } else {
            runCatching { executor.execute(task) }
        }
    }

    fun updateWidgetsFromSnapshot(context: Context, appWidgetIds: IntArray) {
        val appContext = context.applicationContext
        if (appWidgetIds.isEmpty()) return
        val live = latestLiveState
        if (live != null && live.hasTrack && !live.title.isNullOrBlank()) {
            updateWidgets(
                context = appContext,
                appWidgetIds = appWidgetIds,
                title = live.title,
                artist = live.artist,
                artworkUriString = live.artworkUriString,
                hasTrack = true,
                isPlaying = live.isPlaying
            )
            return
        }
        val fallback = readFallbackTrack(appContext)
        updateWidgets(
            context = appContext,
            appWidgetIds = appWidgetIds,
            title = fallback?.title,
            artist = fallback?.artist,
            artworkUriString = fallback?.artworkPath?.let { path ->
                val f = File(path)
                if (f.exists() && f.isFile && f.length() > 0L) Uri.fromFile(f).toString() else null
            },
            hasTrack = fallback != null,
            isPlaying = false
        )
    }

    fun updateWidgets(
        context: Context,
        appWidgetIds: IntArray,
        title: String?,
        artist: String?,
        artworkUriString: String?,
        hasTrack: Boolean,
        isPlaying: Boolean
    ) {
        val appContext = context.applicationContext
        if (appWidgetIds.isEmpty()) return
        val manager = AppWidgetManager.getInstance(appContext) ?: return
        val lang = appContext.playerLanguage

        val emptyTitle = CopyText.WidgetEmptyTitle.text(lang)
        val emptySubtitle = CopyText.WidgetEmptySubtitle.text(lang)
        val unknownArtist = CopyText.Artist.text(lang)
        val playDesc = CopyText.Play.text(lang)
        val nextDesc = CopyText.Next.text(lang)
        val configDesc = CopyText.WidgetConfigTitle.text(lang)
        val openDesc = CopyText.WidgetOpenApp.text(lang)

        // Decode artwork once off-main only if at least one widget wants cover art and is wide enough
        val configs = appWidgetIds.associateWith { WidgetPreferences.load(appContext, it) }
        val widths = appWidgetIds.associateWith { id ->
            val options = runCatching { manager.getAppWidgetOptions(id) }.getOrNull()
            options?.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 180) ?: 180
        }
        val needsArt = hasTrack && !artworkUriString.isNullOrBlank() && appWidgetIds.any { id ->
            WidgetLogic.isValidWidgetId(id) &&
                (configs[id]?.showCover == true) &&
                ((widths[id] ?: 180) >= COVER_MIN_WIDTH_DP)
        }
        val artBitmap = if (needsArt) decodeSampledLocalArt(appContext, artworkUriString) else null

        for (appWidgetId in appWidgetIds) {
            if (!WidgetLogic.isValidWidgetId(appWidgetId)) continue
            val config = configs[appWidgetId] ?: WidgetConfig()
            val minWidthDp = widths[appWidgetId] ?: 180
            val variant = WidgetLogic.selectVariant(minWidthDp)
            val layoutRes = when (variant) {
                WidgetLayoutVariant.WIDE -> R.layout.widget_pulse_wide
                WidgetLayoutVariant.COMPACT -> R.layout.widget_pulse_compact
            }
            val effectiveConfig = if (minWidthDp < COVER_MIN_WIDTH_DP && config.showCover) {
                config.copy(showCover = false)
            } else {
                config
            }

            val display = WidgetLogic.resolveDisplayState(
                title = title,
                artist = artist,
                artworkUriString = artworkUriString,
                hasTrack = hasTrack,
                isPlaying = isPlaying,
                config = effectiveConfig,
                emptyTitle = emptyTitle,
                emptySubtitle = emptySubtitle,
                unknownArtist = unknownArtist
            )

            val views = RemoteViews(appContext.packageName, layoutRes)

            val bgRes = when (display.theme) {
                WidgetTheme.DARK -> R.drawable.widget_bg_dark
                WidgetTheme.OLED -> R.drawable.widget_bg_oled
                WidgetTheme.VIOLET -> R.drawable.widget_bg_violet
            }
            views.setInt(R.id.widget_root, "setBackgroundResource", bgRes)

            views.setTextViewText(R.id.widget_title, display.title)
            views.setTextViewText(R.id.widget_artist, display.artist)

            if (display.showCover) {
                views.setViewVisibility(R.id.widget_art_container, View.VISIBLE)
                if (display.hasTrack && artBitmap != null) {
                    views.setViewPadding(R.id.widget_art, 0, 0, 0, 0)
                    views.setImageViewBitmap(R.id.widget_art, artBitmap)
                } else {
                    val padDp = if (variant == WidgetLayoutVariant.WIDE) 12 else 10
                    val padPx = (padDp * appContext.resources.displayMetrics.density).toInt()
                    views.setViewPadding(R.id.widget_art, padPx, padPx, padPx, padPx)
                    views.setImageViewResource(R.id.widget_art, R.drawable.ic_widget_music_note)
                }
            } else {
                views.setViewVisibility(R.id.widget_art_container, View.GONE)
            }

            val playIcon = if (display.isPlaying) R.drawable.ic_widget_pause else R.drawable.ic_widget_play
            views.setImageViewResource(R.id.widget_play_pause, playIcon)

            views.setContentDescription(R.id.widget_content, openDesc)
            views.setContentDescription(R.id.widget_play_pause, playDesc)
            views.setContentDescription(R.id.widget_next, nextDesc)
            views.setContentDescription(R.id.widget_settings, configDesc)

            views.setOnClickPendingIntent(
                R.id.widget_content,
                createOpenAppPendingIntent(appContext, appWidgetId)
            )
            views.setOnClickPendingIntent(
                R.id.widget_play_pause,
                createActionPendingIntent(appContext, appWidgetId, WidgetAction.PLAY_PAUSE)
            )
            views.setOnClickPendingIntent(
                R.id.widget_next,
                createActionPendingIntent(appContext, appWidgetId, WidgetAction.NEXT)
            )
            views.setOnClickPendingIntent(
                R.id.widget_settings,
                createConfigPendingIntent(appContext, appWidgetId)
            )

            runCatching { manager.updateAppWidget(appWidgetId, views) }
        }
    }

    private fun createActionPendingIntent(
        context: Context,
        appWidgetId: Int,
        action: WidgetAction
    ): PendingIntent {
        val intent = Intent(context, PulseWidgetActionReceiver::class.java).apply {
            this.action = action.actionString
            data = Uri.parse("pulse-widget://$appWidgetId/${action.name.lowercase()}")
            putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
        }
        return PendingIntent.getBroadcast(
            context,
            WidgetLogic.requestCode(appWidgetId, action),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun createOpenAppPendingIntent(
        context: Context,
        appWidgetId: Int
    ): PendingIntent {
        val intent = Intent(context, MainActivity::class.java).apply {
            action = WidgetAction.OPEN_APP.actionString
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        return PendingIntent.getActivity(
            context,
            WidgetLogic.requestCode(appWidgetId, WidgetAction.OPEN_APP),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    private fun createConfigPendingIntent(
        context: Context,
        appWidgetId: Int
    ): PendingIntent {
        val intent = Intent(context, PulseWidgetConfigActivity::class.java).apply {
            action = AppWidgetManager.ACTION_APPWIDGET_CONFIGURE
            data = Uri.parse("pulse-widget://$appWidgetId/configure")
            putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, appWidgetId)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        return PendingIntent.getActivity(
            context,
            WidgetLogic.requestCode(appWidgetId, WidgetAction.CONFIGURE),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    internal fun readFallbackTrack(context: Context): Track? {
        val prefs = context.applicationContext.getSharedPreferences(QUEUE_PREFS_NAME, Context.MODE_PRIVATE)
        val snapshot = PersistedQueueSnapshot.decode(prefs.getString(KEY_QUEUE_SNAPSHOT, null)) ?: return null
        val available = runCatching {
            TrackRepository(context.applicationContext).tracks.value.filter { track ->
                val file = File(track.audioPath)
                file.exists() && file.isFile && file.length() > 0L
            }
        }.getOrDefault(emptyList())

        val plan = QueueRestorePlanner.planRestore(
            snapshot = snapshot,
            availableTracks = available,
            hasLivePlayerItems = false,
            hasUserSelection = false,
            alreadyRestored = false
        ) ?: return null
        return plan.tracks.getOrNull(plan.startIndex)
    }

    internal fun decodeSampledLocalArt(context: Context, uriString: String?): Bitmap? {
        if (uriString.isNullOrBlank()) return null
        val uri = runCatching { Uri.parse(uriString) }.getOrNull() ?: return null
        val maxDim = WidgetLogic.MAX_WIDGET_ART_PX
        return runCatching {
            when (uri.scheme?.lowercase()) {
                "file", null -> {
                    val path = uri.path ?: return@runCatching null
                    val file = File(path)
                    if (!file.exists() || !file.isFile) return@runCatching null
                    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    BitmapFactory.decodeFile(file.absolutePath, bounds)
                    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null
                    val options = BitmapFactory.Options().apply {
                        inSampleSize = WidgetLogic.calculateInSampleSize(bounds.outWidth, bounds.outHeight, maxDim)
                        inPreferredConfig = Bitmap.Config.ARGB_8888
                    }
                    BitmapFactory.decodeFile(file.absolutePath, options)
                }
                "content" -> {
                    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    context.contentResolver.openInputStream(uri)?.use { stream ->
                        BitmapFactory.decodeStream(stream, null, bounds)
                    }
                    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null
                    val options = BitmapFactory.Options().apply {
                        inSampleSize = WidgetLogic.calculateInSampleSize(bounds.outWidth, bounds.outHeight, maxDim)
                        inPreferredConfig = Bitmap.Config.ARGB_8888
                    }
                    context.contentResolver.openInputStream(uri)?.use { stream ->
                        BitmapFactory.decodeStream(stream, null, options)
                    }
                }
                else -> null
            }
        }.getOrNull()
    }
}

// SPDX-License-Identifier: GPL-3.0-or-later
package dev.viagaralauncher.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import android.os.PowerManager
import android.os.SystemClock
import android.view.View
import android.widget.RemoteViews
import dev.viagaralauncher.MainActivity
import dev.viagaralauncher.R
import dev.viagaralauncher.media.NowPlaying
import dev.viagaralauncher.media.NowPlayingBus
import dev.viagaralauncher.media.openNowPlayingApp
import dev.viagaralauncher.visualizer.AudioVisualizerManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

/**
 * Full-featured Android home screen widget for Now Playing, featuring album artwork,
 * track/artist labels, real-time playback progress bar, previous / play-pause / next
 * controls, and a live glowing audio visualizer waveform rendered across the background.
 */
class NowPlayingAppWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(
        context: Context,
        appWidgetManager: AppWidgetManager,
        appWidgetIds: IntArray,
    ) {
        updateAll(context, appWidgetManager, appWidgetIds)
        ensureTickerState(context)
    }

    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        ensureTickerState(context)
    }

    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        stopTicker()
    }

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        val controller = NowPlayingBus.state.value?.controller
        when (intent.action) {
            ACTION_PREV -> {
                runCatching { controller?.transportControls?.skipToPrevious() }
                syncFromBus(context)
            }

            ACTION_PLAY_PAUSE -> {
                val playing = NowPlayingBus.state.value?.isPlaying == true
                runCatching {
                    if (playing) controller?.transportControls?.pause()
                    else controller?.transportControls?.play()
                }
                syncFromBus(context)
            }

            ACTION_NEXT -> {
                runCatching { controller?.transportControls?.skipToNext() }
                syncFromBus(context)
            }

            ACTION_OPEN -> {
                val np = NowPlayingBus.state.value
                if (np != null) {
                    openNowPlayingApp(context)
                } else {
                    runCatching {
                        context.startActivity(
                            Intent(context, MainActivity::class.java).apply {
                                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                            },
                        )
                    }
                }
            }
        }
    }

    companion object {
        private const val ACTION_PREV = "dev.viagaralauncher.widget.ACTION_NP_PREV"
        private const val ACTION_PLAY_PAUSE = "dev.viagaralauncher.widget.ACTION_NP_PLAY_PAUSE"
        private const val ACTION_NEXT = "dev.viagaralauncher.widget.ACTION_NP_NEXT"
        private const val ACTION_OPEN = "dev.viagaralauncher.widget.ACTION_NP_OPEN"

        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        private var tickerJob: Job? = null
        private var phaseStep = 0f

        fun syncFromBus(context: Context) {
            val appCtx = context.applicationContext
            runCatching {
                val mgr = AppWidgetManager.getInstance(appCtx)
                val ids = mgr.getAppWidgetIds(ComponentName(appCtx, NowPlayingAppWidgetProvider::class.java))
                if (ids.isNotEmpty()) {
                    updateAll(appCtx, mgr, ids)
                    ensureTickerState(appCtx)
                } else {
                    stopTicker()
                }
            }
        }

        private fun ensureTickerState(context: Context) {
            val appCtx = context.applicationContext
            val mgr = AppWidgetManager.getInstance(appCtx)
            val ids = runCatching {
                mgr.getAppWidgetIds(ComponentName(appCtx, NowPlayingAppWidgetProvider::class.java))
            }.getOrElse { intArrayOf() }
            val playing = NowPlayingBus.state.value?.isPlaying == true

            if (ids.isEmpty() || !playing) {
                stopTicker()
                return
            }

            if (tickerJob?.isActive == true) return
            tickerJob = scope.launch {
                while (isActive) {
                    delay(420L)
                    val pm = appCtx.getSystemService(Context.POWER_SERVICE) as? PowerManager
                    if (pm != null && !pm.isInteractive) continue
                    val curIds = runCatching {
                        mgr.getAppWidgetIds(ComponentName(appCtx, NowPlayingAppWidgetProvider::class.java))
                    }.getOrElse { intArrayOf() }
                    val np = NowPlayingBus.state.value
                    if (curIds.isEmpty() || np == null || !np.isPlaying) {
                        stopTicker()
                        break
                    }
                    phaseStep += 0.55f
                    updateAll(appCtx, mgr, curIds)
                }
            }
        }

        private fun stopTicker() {
            tickerJob?.cancel()
            tickerJob = null
        }

        private fun updateAll(
            context: Context,
            appWidgetManager: AppWidgetManager,
            appWidgetIds: IntArray,
        ) {
            val np = NowPlayingBus.state.value
            val visualizerBitmap = renderVisualizerBitmap(np, phaseStep)
            val roundedArt = np?.art?.let { createRoundedArtBitmap(it, 120, 24f) }

            for (id in appWidgetIds) {
                val views = RemoteViews(context.packageName, R.layout.now_playing_app_widget)
                views.setImageViewBitmap(R.id.np_widget_visualizer_bg, visualizerBitmap)

                if (np != null) {
                    views.setTextViewText(
                        R.id.np_widget_title,
                        np.title.ifBlank { context.getString(R.string.now_playing_unknown_title) },
                    )
                    val artistText = np.artist.ifBlank { context.getString(R.string.now_playing_widget_name) }
                    views.setTextViewText(R.id.np_widget_artist, artistText)

                    if (roundedArt != null) {
                        views.setImageViewBitmap(R.id.np_widget_art, roundedArt)
                    } else {
                        views.setImageViewResource(R.id.np_widget_art, R.drawable.ic_music_note_widget)
                    }

                    views.setImageViewResource(
                        R.id.np_widget_play_pause,
                        if (np.isPlaying) R.drawable.ic_media_pause else R.drawable.ic_media_play,
                    )

                    if (np.durationMs > 0L) {
                        val elapsed = if (np.isPlaying) {
                            ((SystemClock.elapsedRealtime() - np.lastUpdateTime).coerceAtLeast(0L) * np.speed).toLong()
                        } else {
                            0L
                        }
                        val pos = (np.positionMs + elapsed).coerceIn(0L, np.durationMs)
                        val progress = ((pos.toFloat() / np.durationMs.toFloat()) * 1000f).toInt().coerceIn(0, 1000)
                        views.setViewVisibility(R.id.np_widget_progress, View.VISIBLE)
                        views.setProgressBar(R.id.np_widget_progress, 1000, progress, false)
                    } else {
                        views.setViewVisibility(R.id.np_widget_progress, View.GONE)
                    }
                } else {
                    views.setTextViewText(R.id.np_widget_title, context.getString(R.string.now_playing_widget_name))
                    views.setTextViewText(R.id.np_widget_artist, context.getString(R.string.now_playing_widget_idle))
                    views.setImageViewResource(R.id.np_widget_art, R.drawable.ic_music_note_widget)
                    views.setImageViewResource(R.id.np_widget_play_pause, R.drawable.ic_media_play)
                    views.setViewVisibility(R.id.np_widget_progress, View.GONE)
                }

                views.setOnClickPendingIntent(R.id.np_widget_prev, broadcastPending(context, ACTION_PREV, 101))
                views.setOnClickPendingIntent(R.id.np_widget_play_pause, broadcastPending(context, ACTION_PLAY_PAUSE, 102))
                views.setOnClickPendingIntent(R.id.np_widget_next, broadcastPending(context, ACTION_NEXT, 103))
                val openPending = broadcastPending(context, ACTION_OPEN, 104)
                views.setOnClickPendingIntent(R.id.np_widget_art, openPending)
                views.setOnClickPendingIntent(R.id.np_widget_info, openPending)

                runCatching { appWidgetManager.updateAppWidget(id, views) }
            }
        }

        private fun broadcastPending(context: Context, action: String, reqCode: Int): PendingIntent {
            val intent = Intent(context, NowPlayingAppWidgetProvider::class.java).apply {
                this.action = action
            }
            return PendingIntent.getBroadcast(
                context,
                reqCode,
                intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
        }

        private fun createRoundedArtBitmap(source: Bitmap, sizePx: Int, radiusPx: Float): Bitmap {
            val output = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(output)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG)
            val shader = BitmapShader(source, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
            val scale = maxOf(sizePx.toFloat() / source.width, sizePx.toFloat() / source.height)
            val dx = (sizePx - source.width * scale) * 0.5f
            val dy = (sizePx - source.height * scale) * 0.5f
            val matrix = Matrix().apply {
                setScale(scale, scale)
                postTranslate(dx, dy)
            }
            shader.setLocalMatrix(matrix)
            paint.shader = shader
            canvas.drawRoundRect(RectF(0f, 0f, sizePx.toFloat(), sizePx.toFloat()), radiusPx, radiusPx, paint)
            return output
        }

        private fun renderVisualizerBitmap(np: NowPlaying?, phase: Float): Bitmap {
            val w = 420
            val h = 140
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)

            val accent = extractAccentColor(np?.art)
            val r = Color.red(accent)
            val g = Color.green(accent)
            val b = Color.blue(accent)

            // Soft ambient artwork tint gradient behind widget content
            val bgGrad = LinearGradient(
                0f, 0f, w.toFloat(), h.toFloat(),
                intArrayOf(
                    Color.argb(95, r, g, b),
                    Color.argb(40, r, g, b),
                    Color.argb(18, 20, 23, 28),
                ),
                null,
                Shader.TileMode.CLAMP,
            )
            val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { shader = bgGrad }
            canvas.drawRoundRect(RectF(0f, 0f, w.toFloat(), h.toFloat()), 44f, 44f, bgPaint)

            val frame = AudioVisualizerManager.frameFlow.value
            val barCount = 24
            val gap = 6f
            val sidePad = 20f
            val barW = ((w - sidePad * 2f) - gap * (barCount - 1)) / barCount
            val barPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    0f, h * 0.25f, 0f, h.toFloat(),
                    Color.argb(145, r, g, b),
                    Color.argb(35, r, g, b),
                    Shader.TileMode.CLAMP,
                )
            }

            val isPlaying = np?.isPlaying == true
            for (i in 0 until barCount) {
                val level = when {
                    frame.hasAudio && frame.bands.isNotEmpty() -> {
                        val bandIdx = ((i.toFloat() / barCount) * frame.bands.size)
                            .toInt()
                            .coerceIn(0, frame.bands.lastIndex)
                        frame.bands[bandIdx].coerceIn(0.08f, 1f)
                    }
                    isPlaying -> {
                        val wave1 = sin((i * 0.55f + phase).toDouble()).toFloat()
                        val wave2 = sin((i * 0.92f - phase * 1.4f + PI / 3).toDouble()).toFloat()
                        (0.26f + 0.34f * abs(wave1) + 0.22f * abs(wave2)).coerceIn(0.12f, 0.92f)
                    }
                    else -> 0.08f
                }

                val barH = (h * 0.62f * level).coerceAtLeast(8f)
                val left = sidePad + i * (barW + gap)
                val top = h - barH - 6f
                val bottom = h - 6f
                canvas.drawRoundRect(
                    RectF(left, top, left + barW, bottom),
                    barW * 0.5f,
                    barW * 0.5f,
                    barPaint,
                )
            }

            return bmp
        }

        private fun extractAccentColor(art: Bitmap?): Int {
            if (art == null) return Color.rgb(138, 180, 248)
            val scaled = Bitmap.createScaledBitmap(art, 8, 8, true)
            var sumR = 0L
            var sumG = 0L
            var sumB = 0L
            var count = 0
            for (y in 0 until scaled.height) {
                for (x in 0 until scaled.width) {
                    val c = scaled.getPixel(x, y)
                    val lum = (Color.red(c) * 299 + Color.green(c) * 587 + Color.blue(c) * 114) / 1000
                    if (lum in 35..235) {
                        sumR += Color.red(c)
                        sumG += Color.green(c)
                        sumB += Color.blue(c)
                        count++
                    }
                }
            }
            if (count == 0) return Color.rgb(138, 180, 248)
            val avgR = (sumR / count).toInt().coerceIn(80, 255)
            val avgG = (sumG / count).toInt().coerceIn(80, 255)
            val avgB = (sumB / count).toInt().coerceIn(80, 255)
            return Color.rgb(avgR, avgG, avgB)
        }
    }
}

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
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.os.PowerManager
import android.os.SystemClock
import android.widget.RemoteViews
import dev.viagaralauncher.MainActivity
import dev.viagaralauncher.R
import dev.viagaralauncher.media.NowPlaying
import dev.viagaralauncher.media.NowPlayingBus
import dev.viagaralauncher.media.openNowPlayingApp
import dev.viagaralauncher.visualizer.AudioVisualizerManager
import dev.viagaralauncher.visualizer.VisualizerFrame
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.min
import kotlin.math.sin

/**
 * Transparent home screen widget for Now Playing mirroring Viagara's minimalist design:
 * rounded album artwork, track/artist labels, Previous / Play-Pause / Next controls,
 * Material Expressive wavy scrubber, and the exact 14-band dual-channel SDWMP3_CN VuMixer
 * background spectrum visualizer with floating peaks.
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
        private var wavePhase = 0f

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
                    delay(90L)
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
                    wavePhase = (wavePhase + 0.42f) % (2f * PI.toFloat())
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
            val density = context.resources.displayMetrics.density
            val np = NowPlayingBus.state.value
            val frame = AudioVisualizerManager.frameFlow.value
            val visualizerBitmap = renderVuMixerVisualizerBitmap(frame, density)
            val roundedArt = np?.art?.let { createRoundedArtBitmap(it, 120, 16f) }

            val progressFraction = if (np != null && np.durationMs > 0L) {
                val elapsed = if (np.isPlaying) {
                    ((SystemClock.elapsedRealtime() - np.lastUpdateTime).coerceAtLeast(0L) * np.speed).toLong()
                } else {
                    0L
                }
                val pos = (np.positionMs + elapsed).coerceIn(0L, np.durationMs)
                (pos.toFloat() / np.durationMs.toFloat()).coerceIn(0f, 1f)
            } else {
                0f
            }
            val wavyBitmap = renderWavyProgressBitmap(
                fraction = progressFraction,
                isPlaying = np?.isPlaying == true,
                isIndeterminate = np != null && np.durationMs <= 0L,
                phase = wavePhase,
                density = density,
            )

            for (id in appWidgetIds) {
                val views = RemoteViews(context.packageName, R.layout.now_playing_app_widget)
                views.setImageViewBitmap(R.id.np_widget_visualizer_bg, visualizerBitmap)
                views.setImageViewBitmap(R.id.np_widget_progress_wave, wavyBitmap)

                if (np != null) {
                    views.setTextViewText(
                        R.id.np_widget_title,
                        np.title.ifBlank { context.getString(R.string.now_playing_unknown_title) },
                    )
                    views.setTextViewText(
                        R.id.np_widget_artist,
                        np.artist.ifBlank { context.getString(R.string.now_playing_widget_name) },
                    )
                    if (roundedArt != null) {
                        views.setImageViewBitmap(R.id.np_widget_art, roundedArt)
                    } else {
                        views.setImageViewResource(R.id.np_widget_art, R.drawable.ic_music_note_widget)
                    }
                    views.setImageViewResource(
                        R.id.np_widget_play_pause,
                        if (np.isPlaying) R.drawable.ic_media_pause else R.drawable.ic_media_play,
                    )
                } else {
                    views.setTextViewText(R.id.np_widget_title, context.getString(R.string.now_playing_widget_name))
                    views.setTextViewText(R.id.np_widget_artist, context.getString(R.string.now_playing_widget_idle))
                    views.setImageViewResource(R.id.np_widget_art, R.drawable.ic_music_note_widget)
                    views.setImageViewResource(R.id.np_widget_play_pause, R.drawable.ic_media_play)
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

        /**
         * Renders the exact SDWMP3_CN VuMixer 14 dual-channel spectrum strips + floating peak
         * blocks onto a transparent canvas matching AudioVisualizerView.kt.
         */
        private fun renderVuMixerVisualizerBitmap(frame: VisualizerFrame, density: Float): Bitmap {
            val w = (340f * density).toInt().coerceAtLeast(340)
            val h = (84f * density).toInt().coerceAtLeast(84)
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            if (!frame.hasAudio || frame.bands.isEmpty()) return bmp

            val canvas = Canvas(bmp)
            val bands = frame.bands
            val peaks = frame.peaks
            val strips = bands.size

            val gap = 3.5f * density
            val stripW = ((w - gap * (strips - 1) - gap * 2f) / strips).coerceAtLeast(3f * density)
            val cr = stripW * 0.4f
            val half = (stripW / 2f - 1f * density).coerceAtLeast(1.5f * density)
            val peakBlockHeight = 3f * density
            val peakCr = 1.5f * density

            val totalWidth = strips * stripW + (strips - 1) * gap
            val startX = (w - totalWidth) / 2f
            val bottomMargin = 4f * density
            val baselineY = h - bottomMargin
            val maxBarHeight = (baselineY - 4f * density).coerceAtLeast(stripW)

            val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(4, 255, 255, 255) }
            val barPaint = Paint(Paint.ANTI_ALIAS_FLAG)
            val peakPaint = Paint(Paint.ANTI_ALIAS_FLAG)

            for (i in 0 until strips) {
                val v = bands[i]
                val pk = peaks[i]
                val x = startX + i * (stripW + gap)
                val rx = x + stripW / 2f + 1f * density

                canvas.drawRoundRect(
                    RectF(x, baselineY - maxBarHeight, x + half, baselineY),
                    cr, cr, trackPaint,
                )
                canvas.drawRoundRect(
                    RectF(rx, baselineY - maxBarHeight, rx + half, baselineY),
                    cr, cr, trackPaint,
                )

                val lh = (v * maxBarHeight).coerceAtLeast(0f)
                if (lh > 1f) {
                    val alpha = ((0.35f + v * 0.65f).coerceIn(0.2f, 0.95f) * 255f).toInt()
                    barPaint.color = Color.argb(alpha, 168, 199, 250)
                    canvas.drawRoundRect(RectF(x, baselineY - lh, x + half, baselineY), cr, cr, barPaint)
                }

                val pkH = (pk * maxBarHeight).coerceAtLeast(0f)
                if (pk > 0.03f && pkH > 2f) {
                    val peakTop = (baselineY - pkH - 2f * density).coerceAtLeast(0f)
                    peakPaint.color = Color.argb((0.88f * 255f).toInt(), 208, 188, 255)
                    canvas.drawRoundRect(RectF(x, peakTop, x + half, peakTop + peakBlockHeight), peakCr, peakCr, peakPaint)
                }

                val rv = v * 0.92f
                val rh = (rv * maxBarHeight).coerceAtLeast(0f)
                if (rh > 1f) {
                    val rAlpha = (((0.35f + rv * 0.65f) * 0.9f).coerceIn(0.18f, 0.85f) * 255f).toInt()
                    barPaint.color = Color.argb(rAlpha, 168, 199, 250)
                    canvas.drawRoundRect(RectF(rx, baselineY - rh, rx + half, baselineY), cr, cr, barPaint)
                }

                val rpk = (pk * 0.92f).coerceIn(0f, 1f)
                val rpkH = (rpk * maxBarHeight).coerceAtLeast(0f)
                if (rpk > 0.03f && rpkH > 2f) {
                    val rPeakTop = (baselineY - rpkH - 2f * density).coerceAtLeast(0f)
                    peakPaint.color = Color.argb((0.78f * 255f).toInt(), 208, 188, 255)
                    canvas.drawRoundRect(RectF(rx, rPeakTop, rx + half, rPeakTop + peakBlockHeight), peakCr, peakCr, peakPaint)
                }
            }

            return bmp
        }

        private fun renderWavyProgressBitmap(
            fraction: Float,
            isPlaying: Boolean,
            isIndeterminate: Boolean,
            phase: Float,
            density: Float,
        ): Bitmap {
            val w = (320f * density).toInt().coerceAtLeast(320)
            val h = (14f * density).toInt().coerceAtLeast(14)
            val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bmp)
            val midY = h / 2f
            val strokePx = 3f * density
            val waveLengthPx = 26f * density
            val maxAmplitudePx = 3.2f * density

            val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(51, 255, 255, 255)
                strokeWidth = strokePx
                strokeCap = Paint.Cap.ROUND
            }
            val activePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(217, 255, 255, 255)
                strokeWidth = strokePx
                strokeCap = Paint.Cap.ROUND
                strokeJoin = Paint.Join.ROUND
                style = Paint.Style.STROKE
            }
            val thumbPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(217, 255, 255, 255)
            }

            val wf = w.toFloat()
            val progressX = if (isIndeterminate) wf else (wf * fraction).coerceIn(0f, wf)

            if (!isIndeterminate && progressX < wf) {
                canvas.drawLine(progressX, midY, wf, midY, trackPaint)
            }
            if (progressX > 0f) {
                if (!isPlaying) {
                    canvas.drawLine(0f, midY, progressX, midY, activePaint)
                } else {
                    val path = Path().apply { moveTo(0f, midY) }
                    val k = (2f * PI.toFloat()) / waveLengthPx
                    var x = 0f
                    val step = 3f
                    while (x <= progressX) {
                        val distToEdge = min(x, progressX - x)
                        val envelope = (distToEdge / (waveLengthPx * 0.4f)).coerceIn(0f, 1f)
                        val y = midY + maxAmplitudePx * envelope * sin((k * x - phase).toDouble()).toFloat()
                        path.lineTo(x, y)
                        x += step
                    }
                    path.lineTo(progressX, midY)
                    canvas.drawPath(path, activePaint)
                }

                if (!isIndeterminate) {
                    val tw = 4f * density
                    val th = 11f * density
                    val tx = progressX.coerceIn(tw / 2f, (wf - tw / 2f).coerceAtLeast(tw / 2f))
                    canvas.drawRoundRect(
                        RectF(tx - tw / 2f, midY - th / 2f, tx + tw / 2f, midY + th / 2f),
                        tw / 2f, tw / 2f, thumbPaint,
                    )
                }
            }
            return bmp
        }
    }
}

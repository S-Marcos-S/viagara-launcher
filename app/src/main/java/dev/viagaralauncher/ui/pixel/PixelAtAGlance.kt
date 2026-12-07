// SPDX-License-Identifier: GPL-3.0-or-later
package dev.viagaralauncher.ui.pixel

import android.text.format.DateFormat
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.viagaralauncher.R
import dev.viagaralauncher.agenda.AgendaActivity
import dev.viagaralauncher.agenda.AgendaRecurrenceService
import dev.viagaralauncher.agenda.AgendaRepository
import dev.viagaralauncher.media.NowPlaying
import dev.viagaralauncher.media.NowPlayingBus
import dev.viagaralauncher.media.openNowPlayingApp
import kotlinx.coroutines.delay
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Date
import java.util.Locale

private sealed interface AtAGlanceSubtitle {
    data class Event(val activity: AgendaActivity, val timeText: String?) : AtAGlanceSubtitle
    data class Media(val nowPlaying: NowPlaying) : AtAGlanceSubtitle
    data object Idle : AtAGlanceSubtitle
}

/**
 * Pixel-style "At a Glance" header anchored at the top of the first workspace page.
 * Displays the current localized date along with the next upcoming Viagara Agenda
 * activity for today or active Now Playing media controls.
 */
@Composable
fun PixelAtAGlance(
    contentColor: Color,
    nowPlayingEnabled: Boolean,
    onOpenAgenda: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val agendaRepo = remember(context) { AgendaRepository(context.applicationContext) }
    val allActivities by agendaRepo.activities.collectAsState(initial = emptyList())
    val recurrenceService = remember { AgendaRecurrenceService() }
    val nowPlaying by NowPlayingBus.state.collectAsState()

    var currentDate by remember { mutableStateOf(LocalDate.now()) }
    var currentTime by remember { mutableStateOf(LocalTime.now()) }

    LaunchedEffect(Unit) {
        while (true) {
            currentDate = LocalDate.now()
            currentTime = LocalTime.now()
            delay(30_000L)
        }
    }

    val locale = remember { Locale.getDefault() }
    val formattedDate = remember(currentDate, locale) {
        val pattern = DateFormat.getBestDateTimePattern(locale, "EEEMMMd")
        val date = Date.from(currentDate.atStartOfDay(ZoneId.systemDefault()).toInstant())
        DateFormat.format(pattern, date).toString().replaceFirstChar {
            if (it.isLowerCase()) it.titlecase(locale) else it.toString()
        }
    }

    val nextTodayEvent = remember(allActivities, currentDate, currentTime) {
        val todayEvents = recurrenceService.getActivitiesForDate(
            targetDate = currentDate,
            allActivities = allActivities,
            includeNotes = false,
        ).filter { !it.isCompleted }

        val timedUpcoming = todayEvents
            .filter { !it.isAllDay && it.startTime != null && !it.startTime.isBefore(currentTime.minusMinutes(15)) }
            .sortedBy { it.startTime }
            .firstOrNull()

        timedUpcoming ?: todayEvents.firstOrNull { it.isAllDay } ?: todayEvents.firstOrNull()
    }

    val timeFormatter = remember { DateTimeFormatter.ofPattern("HH:mm") }
    val subtitle: AtAGlanceSubtitle = remember(nextTodayEvent, nowPlaying, nowPlayingEnabled) {
        when {
            nowPlayingEnabled && nowPlaying != null && nowPlaying!!.isPlaying && nowPlaying!!.title.isNotBlank() ->
                AtAGlanceSubtitle.Media(nowPlaying!!)
            nextTodayEvent != null -> {
                val t = nextTodayEvent.startTime?.takeIf { !nextTodayEvent.isAllDay }?.format(timeFormatter)
                AtAGlanceSubtitle.Event(nextTodayEvent, t)
            }
            nowPlayingEnabled && nowPlaying != null && nowPlaying!!.title.isNotBlank() ->
                AtAGlanceSubtitle.Media(nowPlaying!!)
            else -> AtAGlanceSubtitle.Idle
        }
    }

    val textShadow = remember(contentColor) {
        val darkText = (contentColor.red * 0.299f + contentColor.green * 0.587f + contentColor.blue * 0.114f) < 0.5f
        Shadow(
            color = if (darkText) Color.White.copy(alpha = 0.25f) else Color.Black.copy(alpha = 0.45f),
            offset = Offset(0f, 1.5f),
            blurRadius = 4f,
        )
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = {
                    when (subtitle) {
                        is AtAGlanceSubtitle.Media -> openNowPlayingApp(context)
                        else -> onOpenAgenda()
                    }
                },
            )
            .padding(horizontal = 4.dp, vertical = 4.dp),
        verticalArrangement = Arrangement.Center,
    ) {
        Text(
            text = formattedDate,
            style = MaterialTheme.typography.headlineSmall.copy(
                fontSize = 21.sp,
                fontWeight = FontWeight.Medium,
                letterSpacing = (-0.3).sp,
                shadow = textShadow,
            ),
            color = contentColor,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )

        Spacer(modifier = Modifier.height(4.dp))

        AnimatedContent(
            targetState = subtitle,
            transitionSpec = { fadeIn() togetherWith fadeOut() },
            label = "atAGlanceSubtitle",
        ) { state ->
            when (state) {
                is AtAGlanceSubtitle.Event -> {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = onOpenAgenda,
                        ),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CalendarToday,
                            contentDescription = null,
                            tint = contentColor.copy(alpha = 0.85f),
                            modifier = Modifier.size(14.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        val label = buildString {
                            if (state.timeText != null) {
                                append(state.timeText)
                                append(" • ")
                            }
                            append(state.activity.title)
                        }
                        Text(
                            text = label,
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Normal,
                                shadow = textShadow,
                            ),
                            color = contentColor.copy(alpha = 0.9f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                is AtAGlanceSubtitle.Media -> {
                    val np = state.nowPlaying
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.MusicNote,
                            contentDescription = null,
                            tint = contentColor.copy(alpha = 0.85f),
                            modifier = Modifier.size(14.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        val trackText = if (np.artist.isNotBlank()) "${np.title} — ${np.artist}" else np.title
                        Text(
                            text = trackText,
                            style = MaterialTheme.typography.bodyMedium.copy(
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Normal,
                                shadow = textShadow,
                            ),
                            color = contentColor.copy(alpha = 0.9f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f, fill = false),
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = contentColor.copy(alpha = 0.16f),
                            modifier = Modifier.clickable {
                                runCatching {
                                    if (np.isPlaying) np.controller.transportControls.pause()
                                    else np.controller.transportControls.play()
                                }
                            },
                        ) {
                            Icon(
                                imageVector = if (np.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = stringResource(R.string.now_playing_play_pause),
                                tint = contentColor,
                                modifier = Modifier
                                    .padding(horizontal = 6.dp, vertical = 2.dp)
                                    .size(14.dp),
                            )
                        }
                    }
                }

                AtAGlanceSubtitle.Idle -> {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(
                            imageVector = Icons.Rounded.CalendarToday,
                            contentDescription = null,
                            tint = contentColor.copy(alpha = 0.65f),
                            modifier = Modifier.size(13.dp),
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = stringResource(R.string.pixel_at_a_glance_empty),
                            style = MaterialTheme.typography.bodySmall.copy(
                                fontSize = 13.sp,
                                shadow = textShadow,
                            ),
                            color = contentColor.copy(alpha = 0.72f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
        }
    }
}

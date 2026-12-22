// SPDX-License-Identifier: GPL-3.0-or-later
package dev.viagaralauncher.ui.pixel

import android.text.format.DateFormat
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CalendarToday
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.viagaralauncher.R
import dev.viagaralauncher.agenda.AgendaActivity
import dev.viagaralauncher.agenda.AgendaRecurrenceService
import dev.viagaralauncher.agenda.AgendaRepository
import dev.viagaralauncher.media.NowPlayingBus
import dev.viagaralauncher.media.openNowPlayingApp
import dev.viagaralauncher.service.HapticUtil
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Date
import java.util.Locale

private val AT_A_GLANCE_TIME_FORMATTER: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

/**
 * Immutable display-only card models for At a Glance.
 * Stores strictly rendered scalar values (never raw NowPlaying with changing playback position
 * or Binder-parceled album art Bitmaps) so periodic playback ticks never cause flicker.
 */
internal sealed interface AtAGlancePage {
    val key: String

    @Immutable
    data class Event(
        val id: String,
        val title: String,
        val timeText: String?,
        val isAllDay: Boolean,
    ) : AtAGlancePage {
        override val key: String get() = "event_$id"
    }

    @Immutable
    data class Media(
        val title: String,
        val artist: String,
        val isPlaying: Boolean,
    ) : AtAGlancePage {
        override val key: String get() = "media"
    }

    @Immutable
    data object Idle : AtAGlancePage {
        override val key: String get() = "idle"
    }
}

internal fun buildAtAGlancePages(
    todayEvents: List<AgendaActivity>,
    currentTime: LocalTime,
    nowPlayingTitle: String?,
    nowPlayingArtist: String?,
    nowPlayingIsPlaying: Boolean,
    nowPlayingEnabled: Boolean,
    maxEvents: Int = 5,
): List<AtAGlancePage> {
    val activeEvents = todayEvents.filter { !it.isCompleted }
    val upcomingTimed = activeEvents
        .filter { !it.isAllDay && it.startTime != null && !it.startTime.isBefore(currentTime.minusMinutes(15)) }
        .sortedBy { it.startTime }
    val allDayEvents = activeEvents.filter { it.isAllDay }
    val orderedEvents = (upcomingTimed + allDayEvents)
        .ifEmpty { activeEvents }
        .distinctBy { it.id }
        .take(maxEvents.coerceAtLeast(1))

    val eventPages = orderedEvents.map { activity ->
        val timeText = activity.startTime
            ?.takeIf { !activity.isAllDay }
            ?.format(AT_A_GLANCE_TIME_FORMATTER)
        AtAGlancePage.Event(
            id = activity.id,
            title = activity.title,
            timeText = timeText,
            isAllDay = activity.isAllDay,
        )
    }

    val cleanTitle = nowPlayingTitle.orEmpty().trim()
    val cleanArtist = nowPlayingArtist.orEmpty().trim()
    val mediaPage = if (nowPlayingEnabled && (cleanTitle.isNotEmpty() || cleanArtist.isNotEmpty())) {
        AtAGlancePage.Media(
            title = cleanTitle,
            artist = cleanArtist,
            isPlaying = nowPlayingIsPlaying,
        )
    } else {
        null
    }

    return when {
        mediaPage != null && mediaPage.isPlaying -> listOf(mediaPage) + eventPages
        mediaPage != null -> eventPages + mediaPage
        eventPages.isNotEmpty() -> eventPages
        else -> listOf(AtAGlancePage.Idle)
    }
}

/**
 * Pixel-style movable "At a Glance" widget displaying the localized date and a horizontally
 * swipeable strip of available contextual info (upcoming Viagara Agenda events and active
 * Now Playing media).
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PixelAtAGlance(
    contentColor: Color,
    nowPlayingEnabled: Boolean,
    onOpenAgenda: () -> Unit,
    modifier: Modifier = Modifier,
    hapticsEnabled: Boolean = true,
    isResizing: Boolean = false,
    isPreviewGhost: Boolean = false,
    onHoldingChanged: (Boolean) -> Unit = {},
    onLongPressMenu: () -> Unit = {},
    onDragStarted: (rootPoint: Offset, widthPx: Float, heightPx: Float, grabOffsetFromCenterPx: Offset) -> Unit = { _, _, _, _ -> },
    onDragEnded: () -> Unit = {},
) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val view = LocalView.current
    val viewConfig = LocalViewConfiguration.current
    val scope = rememberCoroutineScope()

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

    val todayEvents = remember(allActivities, currentDate) {
        recurrenceService.getActivitiesForDate(
            targetDate = currentDate,
            allActivities = allActivities,
            includeNotes = false,
        )
    }

    // Extract only rendered media scalars so playback position/timestamp/bitmap updates
    // never invalidate `pages` or trigger visual flicker.
    val npTitle = nowPlaying?.title
    val npArtist = nowPlaying?.artist
    val npPlaying = nowPlaying?.isPlaying == true

    val pages = remember(todayEvents, currentTime, npTitle, npArtist, npPlaying, nowPlayingEnabled) {
        buildAtAGlancePages(
            todayEvents = todayEvents,
            currentTime = currentTime,
            nowPlayingTitle = npTitle,
            nowPlayingArtist = npArtist,
            nowPlayingIsPlaying = npPlaying,
            nowPlayingEnabled = nowPlayingEnabled,
        )
    }

    val pagerState = rememberPagerState(
        initialPage = 0,
        pageCount = { pages.size.coerceAtLeast(1) },
    )

    // Keep pager index within bounds if available pages shrink (e.g. media session ends)
    LaunchedEffect(pages.size) {
        val lastValid = (pages.size - 1).coerceAtLeast(0)
        if (pagerState.currentPage > lastValid) {
            pagerState.scrollToPage(lastValid)
        }
    }

    // Subtle haptic tick when user swipes between At a Glance cards
    var lastSettledPage by remember { mutableIntStateOf(0) }
    LaunchedEffect(pagerState.settledPage, pages.size) {
        val settled = pagerState.settledPage.coerceIn(0, (pages.size - 1).coerceAtLeast(0))
        if (settled != lastSettledPage) {
            lastSettledPage = settled
            if (!isPreviewGhost && pages.size > 1) {
                HapticUtil.tick(view, hapticsEnabled)
            }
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

    var rootBounds by remember { mutableStateOf(Rect.Zero) }
    var dateBottomInWindow by remember { mutableFloatStateOf(0f) }
    var isHolding by remember { mutableStateOf(false) }
    val dragThresholdPx = with(density) { 10.dp.toPx() }

    val holdScale by animateFloatAsState(
        targetValue = if (isHolding) 1.03f else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMedium,
        ),
        label = "atAGlanceHoldScale",
    )

    val latestPages by rememberUpdatedState(pages)
    val latestIsResizing by rememberUpdatedState(isResizing)
    val latestHaptics by rememberUpdatedState(hapticsEnabled)
    val latestOnOpenAgenda by rememberUpdatedState(onOpenAgenda)
    val latestOnHoldingChanged by rememberUpdatedState(onHoldingChanged)
    val latestOnLongPressMenu by rememberUpdatedState(onLongPressMenu)
    val latestOnDragStarted by rememberUpdatedState(onDragStarted)
    val latestOnDragEnded by rememberUpdatedState(onDragEnded)

    val gestureModifier = if (isPreviewGhost) {
        Modifier
    } else {
        Modifier.pointerInput(Unit) {
            awaitEachGesture {
                val down = awaitFirstDown(requireUnconsumed = false)
                val outcome = awaitLongPressOutcome(
                    down = down,
                    longPressTimeoutMillis = viewConfig.longPressTimeoutMillis,
                    touchSlop = viewConfig.touchSlop,
                    pass = PointerEventPass.Main,
                    shouldCancel = { latestIsResizing },
                )

                when (outcome) {
                    TileGestureOutcome.TAP -> {
                        val tapYInWindow = rootBounds.top + down.position.y
                        val tappedDateArea = dateBottomInWindow > 0f && tapYInWindow <= dateBottomInWindow
                        val activePage = latestPages.getOrNull(pagerState.currentPage)
                        if (!tappedDateArea && activePage is AtAGlancePage.Media) {
                            openNowPlayingApp(context)
                        } else {
                            latestOnOpenAgenda()
                        }
                        return@awaitEachGesture
                    }

                    TileGestureOutcome.MOVED -> return@awaitEachGesture
                    TileGestureOutcome.LONG_PRESS -> Unit
                }

                HapticUtil.tick(view, latestHaptics)
                isHolding = true
                latestOnHoldingChanged(true)
                var maxDragDist = 0f
                var handedOffToRoot = false
                var endedCleanly = false

                try {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Initial)
                        val change = event.changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) {
                            endedCleanly = true
                            isHolding = false
                            latestOnHoldingChanged(false)
                            if (handedOffToRoot) latestOnDragEnded() else latestOnLongPressMenu()
                            break
                        }
                        val dist = (change.position - down.position).getDistance()
                        if (dist > maxDragDist) maxDragDist = dist
                        change.consume()

                        if (maxDragDist >= dragThresholdPx) {
                            handedOffToRoot = true
                            endedCleanly = true
                            isHolding = false
                            latestOnHoldingChanged(false)
                            val bounds = rootBounds
                            val currentRoot = Offset(
                                bounds.left + change.position.x,
                                bounds.top + change.position.y,
                            )
                            val grabOffset = if (bounds != Rect.Zero) {
                                currentRoot - bounds.center
                            } else {
                                Offset.Zero
                            }
                            latestOnDragStarted(currentRoot, bounds.width, bounds.height, grabOffset)
                            break
                        }
                    }
                } finally {
                    isHolding = false
                    latestOnHoldingChanged(false)
                    if (!endedCleanly && handedOffToRoot) {
                        latestOnDragEnded()
                    }
                }
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .onGloballyPositioned { rootBounds = it.boundsInWindow() }
            .then(gestureModifier)
            .graphicsLayer {
                scaleX = holdScale
                scaleY = holdScale
            }
            .padding(horizontal = 4.dp, vertical = 4.dp),
        contentAlignment = Alignment.CenterStart,
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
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
                modifier = Modifier.onGloballyPositioned { coords ->
                    dateBottomInWindow = coords.boundsInWindow().bottom
                },
            )

            Spacer(modifier = Modifier.height(4.dp))

            HorizontalPager(
                state = pagerState,
                beyondViewportPageCount = 1,
                userScrollEnabled = !isPreviewGhost && !isResizing && !isHolding && pages.size > 1,
                key = { idx -> pages.getOrNull(idx)?.key ?: idx },
                modifier = Modifier.fillMaxWidth(),
            ) { pageIdx ->
                when (val page = pages.getOrNull(pageIdx) ?: AtAGlancePage.Idle) {
                    is AtAGlancePage.Event -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CalendarToday,
                                contentDescription = null,
                                tint = contentColor.copy(alpha = 0.85f),
                                modifier = Modifier.size(14.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            val label = buildString {
                                if (page.timeText != null) {
                                    append(page.timeText)
                                    append(" • ")
                                }
                                append(page.title)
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

                    is AtAGlancePage.Media -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Icon(
                                imageVector = if (page.isPlaying) Icons.Rounded.MusicNote else Icons.Rounded.Pause,
                                contentDescription = null,
                                tint = contentColor.copy(alpha = if (page.isPlaying) 0.88f else 0.72f),
                                modifier = Modifier.size(14.dp),
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            val trackLabel = when {
                                page.title.isNotEmpty() && page.artist.isNotEmpty() -> "${page.title} • ${page.artist}"
                                page.title.isNotEmpty() -> page.title
                                else -> page.artist
                            }
                            Text(
                                text = trackLabel,
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Normal,
                                    shadow = textShadow,
                                ),
                                color = contentColor.copy(alpha = if (page.isPlaying) 0.92f else 0.78f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    AtAGlancePage.Idle -> {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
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

            if (pages.size > 1) {
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        enabled = !isPreviewGhost && !isResizing,
                        onClick = {
                            val nextPage = (pagerState.currentPage + 1) % pages.size
                            scope.launch { pagerState.animateScrollToPage(nextPage) }
                        },
                    ),
                ) {
                    repeat(pages.size) { idx ->
                        val isActive = pagerState.currentPage == idx
                        val pillWidth by animateDpAsState(
                            targetValue = if (isActive) 14.dp else 5.dp,
                            animationSpec = spring(
                                dampingRatio = 0.78f,
                                stiffness = Spring.StiffnessMediumLow,
                            ),
                            label = "atAGlanceDotWidth",
                        )
                        Box(
                            modifier = Modifier
                                .width(pillWidth)
                                .height(4.dp)
                                .clip(CircleShape)
                                .background(
                                    contentColor.copy(alpha = if (isActive) 0.9f else 0.35f),
                                ),
                        )
                    }
                }
            }
        }
    }
}

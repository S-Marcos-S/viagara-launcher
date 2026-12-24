// SPDX-License-Identifier: GPL-3.0-or-later
package dev.viagaralauncher.agenda

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Assignment
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Repeat
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import dev.viagaralauncher.R
import dev.viagaralauncher.ui.theme.LocalGlassThemeActive
import dev.viagaralauncher.ui.theme.dynamicBorderColor
import dev.viagaralauncher.ui.theme.dynamicSurfaceColor
import dev.viagaralauncher.ui.theme.glass.GlassDialogContainer
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.roundToInt

private enum class AgendaFilter(val label: String) {
    ALL("Todos"),
    PAST("Anteriores"),
    TASK("Tarefas"),
    EVENT("Eventos"),
    NOTE("Notas"),
    BIRTHDAY("Aniversários"),
    COMPLETED("Concluídas")
}

private const val DEFAULT_PAST_LOOKBACK_DAYS = 30
private const val PAST_LOOKBACK_STEP_DAYS = 30

private fun parseLocalDateSafe(dateStr: String): LocalDate? {
    val clean = dateStr.trim()
    if (clean.length < 10) return null
    return runCatching { LocalDate.parse(clean.substring(0, 10)) }.getOrNull()
}

/**
 * Collects all agenda occurrences strictly before [today]:
 * - All non-recurring active activities in the past (no age limit).
 * - All past completed activities when [showCompletedInline] is enabled (no age limit).
 * - Recurring occurrences and annual birthdays within `[today - lookbackDays, today - 1]`.
 */
internal fun collectPastAgendaOccurrences(
    rawActivities: List<AgendaActivity>,
    completedActivities: List<AgendaActivity>,
    today: LocalDate,
    lookbackDays: Int = DEFAULT_PAST_LOOKBACK_DAYS,
    hideRecurring: Boolean = false,
    showCompletedInline: Boolean = true,
    recurrenceService: AgendaRecurrenceService = AgendaRecurrenceService()
): List<AgendaActivity> {
    val yesterday = today.minusDays(1)
    val pastStart = today.minusDays(lookbackDays.coerceAtLeast(1).toLong())
    val list = mutableListOf<AgendaActivity>()

    rawActivities.forEach { baseAct ->
        if (!baseAct.showInCalendar) return@forEach
        if (baseAct.location?.startsWith("JSON_IMPORTED_") == true) return@forEach

        if (baseAct.activityType == AgendaActivityType.BIRTHDAY) {
            val baseDate = parseLocalDateSafe(baseAct.date) ?: return@forEach
            for (candidateYear in pastStart.year..yesterday.year) {
                val targetDay = minOf(
                    baseDate.dayOfMonth,
                    LocalDate.of(candidateYear, baseDate.month, 1).lengthOfMonth()
                )
                val occDate = LocalDate.of(candidateYear, baseDate.month, targetDay)
                if (!occDate.isBefore(pastStart) && !occDate.isAfter(yesterday) &&
                    !baseAct.excludedDates.contains(occDate.toString())
                ) {
                    list.add(
                        if (occDate.isEqual(baseDate)) baseAct
                        else baseAct.copy(id = "${baseAct.id}_$occDate", date = occDate.toString())
                    )
                }
            }
            return@forEach
        }

        val isRecurring = recurrenceService.isRecurring(baseAct)
        if (isRecurring) {
            if (!hideRecurring) {
                list.addAll(recurrenceService.generateRecurringInstances(baseAct, pastStart, yesterday))
            }
        } else {
            val actDate = parseLocalDateSafe(baseAct.date)
            if (actDate != null && actDate.isBefore(today)) {
                list.add(if (baseAct.date == actDate.toString()) baseAct else baseAct.copy(date = actDate.toString()))
            }
        }
    }

    if (showCompletedInline) {
        completedActivities.forEach { comp ->
            if (comp.location?.startsWith("JSON_IMPORTED_") == true) return@forEach
            val d = parseLocalDateSafe(comp.date)
            if (d != null && d.isBefore(today)) {
                list.add(if (comp.date == d.toString()) comp else comp.copy(date = d.toString()))
            }
        }
    }

    return list
}

/**
 * Groups past agenda activities strictly before [today], ordered newest date first
 * (yesterday at the top) with deduplicated and prioritized items within each day.
 */
internal fun groupPastAgendaActivitiesByDate(
    activities: List<AgendaActivity>,
    today: LocalDate
): Map<LocalDate, List<AgendaActivity>> {
    return activities
        .mapNotNull { act ->
            val d = parseLocalDateSafe(act.date) ?: return@mapNotNull null
            if (!d.isBefore(today)) return@mapNotNull null
            d to act
        }
        .groupBy({ it.first }, { it.second })
        .toSortedMap(compareByDescending { it })
        .mapValues { (_, items) ->
            items.distinctBy { it.id }.sortedWith(
                compareBy<AgendaActivity> { it.isCompleted }
                    .thenBy { if (it.isCompleted) it.lastModified else 0L }
                    .thenByDescending { it.categoryColor.toIntOrNull() ?: 0 }
                    .thenBy { it.startTime ?: LocalTime.MAX }
                    .thenBy { it.title }
            )
        }
}

/**
 * Collects holidays and commemorative dates in `[today - lookbackDays, today - 1]`,
 * ordered newest date first.
 */
internal fun collectPastCalendarInfoByDate(
    today: LocalDate,
    lookbackDays: Int = DEFAULT_PAST_LOOKBACK_DAYS
): Map<LocalDate, List<AgendaHolidayInfo>> {
    val map = sortedMapOf<LocalDate, List<AgendaHolidayInfo>>(compareByDescending { it })
    val pastStart = today.minusDays(lookbackDays.coerceAtLeast(1).toLong())
    var d = today.minusDays(1)
    while (!d.isBefore(pastStart)) {
        val infos = AgendaCalendarInfoRepository.getAllInfoForDate(
            date = d,
            includeHolidays = true
        )
        if (infos.isNotEmpty()) {
            map[d] = infos
        }
        d = d.minusDays(1)
    }
    return map
}

@Composable
fun AgendaBottomSheet(
    isVisible: Boolean,
    onDismiss: () -> Unit,
    topPaddingDp: Dp = 0.dp,
    openCreateTaskTrigger: Boolean = false,
    onConsumeCreateTaskTrigger: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val repository = remember { AgendaRepository(context) }
    val recurrenceService = remember { AgendaRecurrenceService() }
    val searchService = remember(recurrenceService) { AgendaSearchService(recurrenceService) }
    val scope = rememberCoroutineScope()
    val lifecycleOwner = LocalLifecycleOwner.current
    val isGlassActive = LocalGlassThemeActive.current

    val rawActivities by repository.activities.collectAsState(initial = emptyList())
    val completedActivities by repository.completedActivities.collectAsState(initial = emptyList())
    val hideRecurring by repository.hideRecurring.collectAsState(initial = false)
    val showCompletedInline by repository.showCompletedInline.collectAsState(initial = true)

    var selectedFilter by remember { mutableStateOf(AgendaFilter.ALL) }
    var showPastDays by remember { mutableStateOf(false) }
    var pastLookbackDays by remember { mutableIntStateOf(DEFAULT_PAST_LOOKBACK_DAYS) }
    var isSearchOpen by remember { mutableStateOf(false) }
    var searchQuery by remember { mutableStateOf("") }
    var editingActivity by remember { mutableStateOf<AgendaActivity?>(null) }
    var isCreatingNew by remember { mutableStateOf(false) }
    var createInitialType by remember { mutableStateOf(AgendaActivityType.TASK) }
    var selectedHolidayInfo by remember { mutableStateOf<AgendaHolidayInfo?>(null) }
    var pendingCompleteActivity by remember { mutableStateOf<AgendaActivity?>(null) }
    var pendingDeleteActivity by remember { mutableStateOf<AgendaActivity?>(null) }
    var expandedItemId by remember { mutableStateOf<String?>(null) }
    var syncStatus by remember { mutableStateOf(AgendaSyncStatus.NOT_INSTALLED) }

    var dragOffsetY by remember { mutableFloatStateOf(0f) }

    BackHandler(enabled = isVisible) {
        if (isSearchOpen) {
            isSearchOpen = false
            searchQuery = ""
        } else {
            onDismiss()
        }
    }

    fun refreshSyncAndRollover(showToast: Boolean = false) {
        scope.launch {
            repository.performRollover()
            val status = AgendaSyncService(context).syncWithLocalFileWithStatus(notifyBigCalendar = false)
            syncStatus = status
            if (showToast) {
                val msg = when (status) {
                    AgendaSyncStatus.PERMISSION_REQUIRED ->
                        context.getString(R.string.agenda_sync_permission_prompt)
                    AgendaSyncStatus.NOT_INSTALLED ->
                        context.getString(R.string.agenda_sync_big_calendar_missing)
                    AgendaSyncStatus.AWAITING_BIG_CALENDAR ->
                        context.getString(R.string.agenda_sync_open_big_calendar_hint)
                    AgendaSyncStatus.BIG_CALENDAR_OUTDATED ->
                        context.getString(R.string.agenda_sync_big_calendar_outdated)
                    AgendaSyncStatus.ERROR -> {
                        val detail = AgendaSyncService.lastSyncErrorDetail
                        if (!detail.isNullOrBlank()) {
                            "${context.getString(R.string.agenda_sync_error)} ($detail)"
                        } else {
                            context.getString(R.string.agenda_sync_error)
                        }
                    }
                    AgendaSyncStatus.SUCCESS -> {
                        val count = repository.activities.first().size
                        context.getString(R.string.agenda_sync_success_count, count)
                    }
                }
                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
            }
        }
    }

    LaunchedEffect(isVisible) {
        if (isVisible) {
            dragOffsetY = 0f
            isSearchOpen = false
            searchQuery = ""
            showPastDays = false
            pastLookbackDays = DEFAULT_PAST_LOOKBACK_DAYS
            refreshSyncAndRollover(showToast = false)
        }
    }

    LaunchedEffect(isVisible, openCreateTaskTrigger) {
        if (isVisible && openCreateTaskTrigger) {
            createInitialType = AgendaActivityType.TASK
            editingActivity = null
            isCreatingNew = true
            onConsumeCreateTaskTrigger()
        }
    }

    DisposableEffect(lifecycleOwner, isVisible) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME && isVisible) {
                refreshSyncAndRollover(showToast = false)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val today = remember(isVisible) { LocalDate.now() }
    val futureLimit = remember(today) { today.plusDays(60) }
    val currentHour = remember(isVisible) { LocalTime.now().hour }
    val greetingText = when (currentHour) {
        in 5..11 -> stringResource(R.string.agenda_greeting_morning)
        in 12..17 -> stringResource(R.string.agenda_greeting_afternoon)
        else -> stringResource(R.string.agenda_greeting_evening)
    }

    val searchableCalendarInfos = remember(isSearchOpen, today) {
        if (isSearchOpen) {
            AgendaCalendarInfoRepository.getAllSearchableCalendarInfos(today.year)
        } else {
            emptyList()
        }
    }

    val searchResults = remember(
        isSearchOpen,
        searchQuery,
        rawActivities,
        completedActivities,
        searchableCalendarInfos,
        today
    ) {
        if (isSearchOpen && searchQuery.isNotBlank()) {
            searchService.search(
                query = searchQuery,
                activeActivities = rawActivities,
                completedActivities = completedActivities,
                calendarInfos = searchableCalendarInfos,
                today = today
            )
        } else {
            emptyList()
        }
    }

    val allOccurrences = remember(rawActivities, today, hideRecurring) {
        val list = mutableListOf<AgendaActivity>()
        rawActivities.forEach { baseAct ->
            if (!baseAct.showInCalendar) return@forEach
            if (baseAct.location?.startsWith("JSON_IMPORTED_") == true) return@forEach

            if (baseAct.activityType == AgendaActivityType.BIRTHDAY) {
                val baseDate = parseLocalDateSafe(baseAct.date) ?: return@forEach
                for (yearOffset in 0..1) {
                    val candidateYear = today.year + yearOffset
                    val targetDay = minOf(baseDate.dayOfMonth, LocalDate.of(candidateYear, baseDate.month, 1).lengthOfMonth())
                    val occDate = LocalDate.of(candidateYear, baseDate.month, targetDay)
                    if (!occDate.isBefore(today) && !occDate.isAfter(futureLimit) &&
                        !baseAct.excludedDates.contains(occDate.toString())
                    ) {
                        list.add(
                            if (occDate.isEqual(baseDate)) baseAct
                            else baseAct.copy(id = "${baseAct.id}_$occDate", date = occDate.toString())
                        )
                    }
                }
                return@forEach
            }

            val isRecurring = recurrenceService.isRecurring(baseAct)
            if (isRecurring) {
                if (!hideRecurring) {
                    list.addAll(recurrenceService.generateRecurringInstances(baseAct, today, futureLimit))
                }
            } else {
                val actDate = parseLocalDateSafe(baseAct.date)
                if (actDate != null && !actDate.isBefore(today) && !actDate.isAfter(futureLimit)) {
                    list.add(if (baseAct.date == actDate.toString()) baseAct else baseAct.copy(date = actDate.toString()))
                }
            }
        }
        list
    }

    val filteredActivities = remember(allOccurrences, completedActivities, selectedFilter, showCompletedInline, today, futureLimit) {
        val inlineCompleted = if (showCompletedInline && selectedFilter != AgendaFilter.COMPLETED) {
            completedActivities.filter { comp ->
                val d = parseLocalDateSafe(comp.date)
                d != null && !d.isBefore(today) && !d.isAfter(futureLimit)
            }
        } else {
            emptyList()
        }

        when (selectedFilter) {
            AgendaFilter.ALL -> allOccurrences + inlineCompleted
            AgendaFilter.PAST -> emptyList()
            AgendaFilter.TASK -> (allOccurrences + inlineCompleted).filter { it.activityType == AgendaActivityType.TASK }
            AgendaFilter.EVENT -> (allOccurrences + inlineCompleted).filter { it.activityType == AgendaActivityType.EVENT }
            AgendaFilter.NOTE -> (allOccurrences + inlineCompleted).filter { it.activityType == AgendaActivityType.NOTE }
            AgendaFilter.BIRTHDAY -> (allOccurrences + inlineCompleted).filter { it.activityType == AgendaActivityType.BIRTHDAY }
            AgendaFilter.COMPLETED -> completedActivities
        }
    }

    val calendarInfoByDate = remember(today, selectedFilter) {
        val map = sortedMapOf<LocalDate, List<AgendaHolidayInfo>>()
        if (selectedFilter == AgendaFilter.ALL) {
            var d = today
            while (!d.isAfter(futureLimit)) {
                val infos = AgendaCalendarInfoRepository.getAllInfoForDate(
                    date = d,
                    includeHolidays = true
                )
                if (infos.isNotEmpty()) {
                    map[d] = infos
                }
                d = d.plusDays(1)
            }
        }
        map
    }

    val groupedActivitiesByDate = remember(filteredActivities, today, selectedFilter) {
        if (selectedFilter == AgendaFilter.COMPLETED) {
            filteredActivities
                .groupBy { parseLocalDateSafe(it.date) ?: today }
                .toSortedMap(compareByDescending { it })
                .mapValues { (_, items) ->
                    items.distinctBy { it.id }.sortedByDescending { it.lastModified }
                }
        } else {
            filteredActivities
                .groupBy { parseLocalDateSafe(it.date) ?: today }
                .filterKeys { !it.isBefore(today) }
                .toSortedMap(compareBy { it })
                .mapValues { (_, items) ->
                    items.distinctBy { it.id }.sortedWith(
                        compareBy<AgendaActivity> { it.isCompleted }
                            .thenBy { if (it.isCompleted) it.lastModified else 0L }
                            .thenByDescending { it.categoryColor.toIntOrNull() ?: 0 }
                            .thenBy { it.startTime ?: LocalTime.MAX }
                            .thenBy { it.title }
                    )
                }
        }
    }

    val allDisplayDates = remember(groupedActivitiesByDate, calendarInfoByDate, selectedFilter) {
        if (selectedFilter == AgendaFilter.COMPLETED) {
            groupedActivitiesByDate.keys.toList()
        } else {
            (groupedActivitiesByDate.keys + calendarInfoByDate.keys).toSortedSet().toList()
        }
    }

    val pastOccurrences = remember(
        rawActivities,
        completedActivities,
        today,
        pastLookbackDays,
        hideRecurring,
        showCompletedInline
    ) {
        collectPastAgendaOccurrences(
            rawActivities = rawActivities,
            completedActivities = completedActivities,
            today = today,
            lookbackDays = pastLookbackDays,
            hideRecurring = hideRecurring,
            showCompletedInline = showCompletedInline,
            recurrenceService = recurrenceService
        )
    }

    val filteredPastActivities = remember(pastOccurrences, selectedFilter) {
        when (selectedFilter) {
            AgendaFilter.ALL, AgendaFilter.PAST -> pastOccurrences
            AgendaFilter.TASK -> pastOccurrences.filter { it.activityType == AgendaActivityType.TASK }
            AgendaFilter.EVENT -> pastOccurrences.filter { it.activityType == AgendaActivityType.EVENT }
            AgendaFilter.NOTE -> pastOccurrences.filter { it.activityType == AgendaActivityType.NOTE }
            AgendaFilter.BIRTHDAY -> pastOccurrences.filter { it.activityType == AgendaActivityType.BIRTHDAY }
            AgendaFilter.COMPLETED -> emptyList()
        }
    }

    val pastCalendarInfoByDate = remember(today, pastLookbackDays, selectedFilter) {
        if (selectedFilter == AgendaFilter.ALL || selectedFilter == AgendaFilter.PAST) {
            collectPastCalendarInfoByDate(today = today, lookbackDays = pastLookbackDays)
        } else {
            emptyMap()
        }
    }

    val groupedPastActivitiesByDate = remember(filteredPastActivities, today) {
        groupPastAgendaActivitiesByDate(filteredPastActivities, today)
    }

    val allPastDisplayDates = remember(groupedPastActivitiesByDate, pastCalendarInfoByDate) {
        (groupedPastActivitiesByDate.keys + pastCalendarInfoByDate.keys)
            .toSortedSet(compareByDescending { it })
            .toList()
    }

    val pastActivitiesCount = remember(groupedPastActivitiesByDate) {
        groupedPastActivitiesByDate.values.sumOf { it.size }
    }

    val colorScheme = MaterialTheme.colorScheme

    AnimatedVisibility(
        visible = isVisible,
        enter = fadeIn(animationSpec = tween(durationMillis = 200, easing = FastOutSlowInEasing)),
        exit = fadeOut(animationSpec = tween(durationMillis = 180, easing = FastOutLinearInEasing)),
        modifier = modifier
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(colorScheme.scrim.copy(alpha = 0.45f))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onDismiss
                )
        ) {
            AnimatedVisibility(
                visible = isVisible,
                enter = expandVertically(
                    expandFrom = Alignment.Top,
                    animationSpec = spring(
                        dampingRatio = 0.82f,
                        stiffness = Spring.StiffnessMediumLow
                    )
                ) + fadeIn(animationSpec = tween(durationMillis = 200)),
                exit = shrinkVertically(
                    shrinkTowards = Alignment.Top,
                    animationSpec = tween(durationMillis = 220, easing = FastOutLinearInEasing)
                ) + fadeOut(animationSpec = tween(durationMillis = 160)),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = maxOf(topPaddingDp, 8.dp))
                    .padding(horizontal = 10.dp)
                    .fillMaxHeight()
                    .align(Alignment.TopCenter)
            ) {
                GlassDialogContainer(
                    modifier = Modifier
                        .fillMaxSize()
                        .offset { IntOffset(0, dragOffsetY.coerceAtLeast(-300f).roundToInt()) }
                        .draggable(
                            state = rememberDraggableState { delta ->
                                dragOffsetY = (dragOffsetY + delta).coerceAtMost(0f)
                            },
                            orientation = Orientation.Vertical,
                            onDragStopped = { velocity ->
                                if (velocity < -400f || dragOffsetY < -120f) {
                                    onDismiss()
                                }
                                dragOffsetY = 0f
                            }
                        )
                        .pointerInput(Unit) {
                            awaitEachGesture {
                                while (true) {
                                    val event = awaitPointerEvent(PointerEventPass.Initial)
                                    if (event.changes.none { it.pressed }) break
                                }
                            }
                        }
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {}
                        ),
                    cornerRadiusDp = 24.dp,
                    isGlassActive = isGlassActive,
                ) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .navigationBarsPadding()
                                .padding(bottom = 16.dp)
                        ) {
                            // Drag Handle
                            Box(
                                modifier = Modifier
                                    .align(Alignment.CenterHorizontally)
                                    .padding(top = 10.dp, bottom = 6.dp)
                                    .width(36.dp)
                                    .height(4.dp)
                                    .clip(CircleShape)
                                    .background(colorScheme.onSurfaceVariant.copy(alpha = 0.35f))
                            )

                            // Header
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 20.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = greetingText,
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Medium,
                                    color = colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )

                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                                ) {
                                    // Search Toggle Button
                                    IconButton(
                                        onClick = {
                                            isSearchOpen = !isSearchOpen
                                            if (!isSearchOpen) searchQuery = ""
                                        },
                                        modifier = Modifier.size(34.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Search,
                                            contentDescription = stringResource(R.string.agenda_search),
                                            tint = if (isSearchOpen) colorScheme.primary else colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(19.dp)
                                        )
                                    }

                                    if (AgendaSyncService.isBigCalendarInstalled(context)) {
                                        IconButton(
                                            onClick = { refreshSyncAndRollover(showToast = true) },
                                            modifier = Modifier.size(34.dp)
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Sync,
                                                contentDescription = stringResource(R.string.agenda_sync_now),
                                                tint = if (syncStatus == AgendaSyncStatus.PERMISSION_REQUIRED) {
                                                    colorScheme.error
                                                } else {
                                                    colorScheme.primary
                                                },
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    }

                                    // Minimalist Toggle for Inline Completed Activities
                                    IconButton(
                                        onClick = {
                                            scope.launch {
                                                repository.setShowCompletedInline(!showCompletedInline)
                                            }
                                        },
                                        modifier = Modifier.size(34.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.CheckCircle,
                                            contentDescription = if (showCompletedInline) "Ocultar concluídas na lista" else "Mostrar concluídas na lista",
                                            tint = if (showCompletedInline) colorScheme.primary else colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }

                                    // Minimalist Icon-Only Toggle for Recurring Activities
                                    Surface(
                                        shape = CircleShape,
                                        color = if (hideRecurring) {
                                            colorScheme.primaryContainer
                                        } else {
                                            dynamicSurfaceColor(alpha = 0.42f)
                                        },
                                        contentColor = if (hideRecurring) colorScheme.primary else colorScheme.onSurfaceVariant,
                                        border = if (!hideRecurring) BorderStroke(1.dp, dynamicBorderColor(alpha = 0.25f)) else null,
                                        modifier = Modifier
                                            .size(34.dp)
                                            .clip(CircleShape)
                                            .clickable {
                                                scope.launch {
                                                    repository.setHideRecurring(!hideRecurring)
                                                }
                                            }
                                    ) {
                                        Box(
                                            modifier = Modifier.fillMaxSize(),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Repeat,
                                                contentDescription = if (hideRecurring) "Exibindo apenas pontuais" else "Ocultar recorrentes",
                                                modifier = Modifier.size(18.dp),
                                                tint = if (hideRecurring) colorScheme.primary else colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                                            )
                                        }
                                    }

                                    IconButton(
                                        onClick = onDismiss,
                                        modifier = Modifier.size(34.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Close,
                                            contentDescription = "Fechar",
                                            tint = colorScheme.onSurfaceVariant,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                            }

                            // Storage Permission Banner when Big Calendar is installed without All Files Access
                            if (syncStatus == AgendaSyncStatus.PERMISSION_REQUIRED) {
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = colorScheme.errorContainer.copy(alpha = 0.85f),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 20.dp, vertical = 4.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Warning,
                                            contentDescription = null,
                                            tint = colorScheme.onErrorContainer,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Text(
                                            text = stringResource(R.string.agenda_sync_permission_prompt),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = colorScheme.onErrorContainer,
                                            modifier = Modifier.weight(1f)
                                        )
                                            TextButton(
                                            onClick = {
                                                runCatching {
                                                    context.startActivity(AgendaSyncService.createStoragePermissionIntent(context))
                                                }
                                            }
                                        ) {
                                            Text(
                                                text = stringResource(R.string.agenda_sync_grant_permission),
                                                fontWeight = FontWeight.Bold,
                                                color = colorScheme.onErrorContainer
                                            )
                                        }
                                    }
                                }
                            } else if (syncStatus == AgendaSyncStatus.BIG_CALENDAR_OUTDATED) {
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = colorScheme.primaryContainer.copy(alpha = 0.72f),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 20.dp, vertical = 4.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Sync,
                                            contentDescription = null,
                                            tint = colorScheme.onPrimaryContainer,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Text(
                                            text = stringResource(R.string.agenda_sync_big_calendar_outdated),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = colorScheme.onPrimaryContainer,
                                            modifier = Modifier.weight(1f)
                                        )
                                        TextButton(
                                            onClick = {
                                                runCatching {
                                                    context.startActivity(AgendaSyncService.createBigCalendarReleasesIntent())
                                                }
                                            }
                                        ) {
                                            Text(
                                                text = stringResource(R.string.agenda_sync_update_app),
                                                fontWeight = FontWeight.Bold,
                                                color = colorScheme.onPrimaryContainer
                                            )
                                        }
                                    }
                                }
                            } else if (syncStatus == AgendaSyncStatus.AWAITING_BIG_CALENDAR) {
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = colorScheme.primaryContainer.copy(alpha = 0.72f),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 20.dp, vertical = 4.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Sync,
                                            contentDescription = null,
                                            tint = colorScheme.onPrimaryContainer,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Text(
                                            text = stringResource(R.string.agenda_sync_awaiting_big_calendar),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = colorScheme.onPrimaryContainer,
                                            modifier = Modifier.weight(1f)
                                        )
                                        TextButton(
                                            onClick = {
                                                AgendaSyncService.createLaunchBigCalendarIntent(context)?.let { intent ->
                                                    runCatching { context.startActivity(intent) }
                                                }
                                            }
                                        ) {
                                            Text(
                                                text = stringResource(R.string.agenda_sync_open_app),
                                                fontWeight = FontWeight.Bold,
                                                color = colorScheme.onPrimaryContainer
                                            )
                                        }
                                    }
                                }
                            }

                            if (isSearchOpen) {
                                AgendaSearchInputBar(
                                    query = searchQuery,
                                    onQueryChange = { searchQuery = it },
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 20.dp, vertical = 6.dp)
                                )

                                when {
                                    searchQuery.isBlank() -> {
                                        Column(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .weight(1f)
                                                .padding(horizontal = 32.dp),
                                            horizontalAlignment = Alignment.CenterHorizontally,
                                            verticalArrangement = Arrangement.Center
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Search,
                                                contentDescription = null,
                                                modifier = Modifier.size(56.dp),
                                                tint = colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                                            )
                                            Spacer(modifier = Modifier.height(14.dp))
                                            Text(
                                                text = stringResource(R.string.agenda_search_type_prompt),
                                                style = MaterialTheme.typography.titleMedium,
                                                fontWeight = FontWeight.SemiBold,
                                                color = colorScheme.onSurface
                                            )
                                            Spacer(modifier = Modifier.height(6.dp))
                                            Text(
                                                text = stringResource(R.string.agenda_search_hints),
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
                                                textAlign = TextAlign.Center
                                            )
                                        }
                                    }
                                    searchResults.isEmpty() -> {
                                        Box(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .weight(1f)
                                                .padding(horizontal = 32.dp),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Text(
                                                text = stringResource(R.string.agenda_search_no_results, searchQuery.trim()),
                                                style = MaterialTheme.typography.bodyMedium,
                                                color = colorScheme.onSurfaceVariant,
                                                textAlign = TextAlign.Center
                                            )
                                        }
                                    }
                                    else -> {
                                        Text(
                                            text = stringResource(R.string.agenda_search_results_count, searchResults.size),
                                            style = MaterialTheme.typography.labelLarge,
                                            fontWeight = FontWeight.SemiBold,
                                            color = colorScheme.primary,
                                            modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp)
                                        )

                                        LazyColumn(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .weight(1f),
                                            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 88.dp),
                                            verticalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            items(
                                                items = searchResults,
                                                key = { result ->
                                                    when (result) {
                                                        is AgendaSearchService.ResultItem.ActivityResult ->
                                                            "search_act_${result.activity.id}_${result.displayDate}_${result.activity.isCompleted}"
                                                        is AgendaSearchService.ResultItem.HolidayResult ->
                                                            "search_info_${result.info.type}_${result.info.date}_${result.info.name}"
                                                    }
                                                }
                                            ) { result ->
                                                when (result) {
                                                    is AgendaSearchService.ResultItem.ActivityResult -> {
                                                        val activity = result.activity
                                                        val isExpanded = expandedItemId == activity.id
                                                        val dateLabel = result.displayDate?.let { formatSearchDateLabel(it, today) }
                                                        AgendaItemRow(
                                                            activity = activity,
                                                            isExpanded = isExpanded,
                                                            dateBadge = dateLabel,
                                                            onToggleExpand = {
                                                                expandedItemId = if (isExpanded) null else activity.id
                                                            },
                                                            onEdit = {
                                                                expandedItemId = null
                                                                editingActivity = activity
                                                            },
                                                            onToggleChecklistLine = { lineIdx ->
                                                                val currentDesc = activity.description ?: return@AgendaItemRow
                                                                val updatedDesc = AgendaChecklistHelper.toggleLine(currentDesc, lineIdx)
                                                                scope.launch {
                                                                    repository.updateActivityDescription(activity, updatedDesc)
                                                                }
                                                            },
                                                            onComplete = {
                                                                expandedItemId = null
                                                                if (AgendaChecklistHelper.hasUncheckedChecklistItems(activity.description)) {
                                                                    pendingCompleteActivity = activity
                                                                } else {
                                                                    scope.launch {
                                                                        repository.markAsCompleted(activity.id)
                                                                    }
                                                                }
                                                            },
                                                            onRevert = {
                                                                expandedItemId = null
                                                                scope.launch {
                                                                    repository.markAsIncomplete(activity)
                                                                }
                                                            },
                                                            onRequestDelete = {
                                                                expandedItemId = null
                                                                pendingDeleteActivity = activity
                                                            }
                                                        )
                                                    }
                                                    is AgendaSearchService.ResultItem.HolidayResult -> {
                                                        CalendarInfoRow(
                                                            info = result.info,
                                                            dateLabel = result.displayDate?.let { formatSearchDateLabel(it, today) },
                                                            onClick = { selectedHolidayInfo = result.info }
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            } else {
                                // Filter Chips Row
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 6.dp),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    items(AgendaFilter.entries) { filter ->
                                        val chipLabel = if (filter == AgendaFilter.PAST) {
                                            stringResource(R.string.agenda_filter_past)
                                        } else {
                                            filter.label
                                        }
                                        FilterChip(
                                            label = chipLabel,
                                            selected = selectedFilter == filter,
                                            onClick = { selectedFilter = filter }
                                        )
                                    }
                                }

                                // Content
                                val isPastOnlyFilter = selectedFilter == AgendaFilter.PAST
                                val hasPastContent = allPastDisplayDates.isNotEmpty()
                                val showInlinePastToggle =
                                    selectedFilter != AgendaFilter.COMPLETED && !isPastOnlyFilter && (hasPastContent || showPastDays)

                                if (isPastOnlyFilter && !hasPastContent) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .weight(1f)
                                            .padding(horizontal = 32.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.History,
                                            contentDescription = null,
                                            modifier = Modifier.size(56.dp),
                                            tint = colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                                        )
                                        Spacer(modifier = Modifier.height(14.dp))
                                        Text(
                                            text = stringResource(R.string.agenda_past_days_empty),
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = colorScheme.onSurface
                                        )
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = stringResource(R.string.agenda_past_days_empty_hint),
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                                            textAlign = TextAlign.Center
                                        )
                                        Spacer(modifier = Modifier.height(12.dp))
                                        TextButton(onClick = { pastLookbackDays += PAST_LOOKBACK_STEP_DAYS }) {
                                            Text(text = stringResource(R.string.agenda_past_load_more))
                                        }
                                    }
                                } else if (!isPastOnlyFilter && allDisplayDates.isEmpty() && !showInlinePastToggle) {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .weight(1f)
                                            .padding(horizontal = 32.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.Assignment,
                                            contentDescription = null,
                                            modifier = Modifier.size(56.dp),
                                            tint = colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                                        )
                                        Spacer(modifier = Modifier.height(14.dp))
                                        Text(
                                            text = if (selectedFilter == AgendaFilter.COMPLETED) {
                                                "Nenhuma atividade concluída"
                                            } else {
                                                "Nenhum compromisso agendado"
                                            },
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.SemiBold,
                                            color = colorScheme.onSurface
                                        )
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = "Toque no botão + abaixo para adicionar uma nova tarefa ou evento.",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                                            textAlign = TextAlign.Center
                                        )
                                    }
                                } else {
                                    LazyColumn(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .weight(1f),
                                        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 88.dp),
                                        verticalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        if (selectedFilter != AgendaFilter.COMPLETED && !isPastOnlyFilter) {
                                            item(key = "new_event_row") {
                                                NewAgendaEventRow(
                                                    onClick = {
                                                        createInitialType = when (selectedFilter) {
                                                            AgendaFilter.EVENT -> AgendaActivityType.EVENT
                                                            AgendaFilter.NOTE -> AgendaActivityType.NOTE
                                                            AgendaFilter.BIRTHDAY -> AgendaActivityType.BIRTHDAY
                                                            else -> AgendaActivityType.TASK
                                                        }
                                                        isCreatingNew = true
                                                    }
                                                )
                                            }
                                        }

                                        if (showInlinePastToggle) {
                                            item(key = "past_days_toggle") {
                                                PastDaysToggleRow(
                                                    expanded = showPastDays,
                                                    count = pastActivitiesCount,
                                                    onToggle = { showPastDays = !showPastDays }
                                                )
                                            }
                                        }

                                        if (isPastOnlyFilter || (showInlinePastToggle && showPastDays)) {
                                            allPastDisplayDates.forEach { date ->
                                                val infosForDate = pastCalendarInfoByDate[date].orEmpty()
                                                val itemsForDate = groupedPastActivitiesByDate[date].orEmpty()
                                                if (infosForDate.isEmpty() && itemsForDate.isEmpty()) return@forEach

                                                item(key = "past_header_$date") {
                                                    AgendaDateHeader(date = date, today = today)
                                                }

                                                items(
                                                    items = infosForDate,
                                                    key = { info -> "past_info_${date}_${info.type}_${info.name}" }
                                                ) { info ->
                                                    CalendarInfoRow(
                                                        info = info,
                                                        onClick = { selectedHolidayInfo = info }
                                                    )
                                                }

                                                items(
                                                    items = itemsForDate,
                                                    key = { "past_${selectedFilter.name}_${date}_${it.id}_${it.isCompleted}" }
                                                ) { activity ->
                                                    val isExpanded = expandedItemId == activity.id
                                                    AgendaItemRow(
                                                        activity = activity,
                                                        isExpanded = isExpanded,
                                                        onToggleExpand = {
                                                            expandedItemId = if (isExpanded) null else activity.id
                                                        },
                                                        onEdit = {
                                                            expandedItemId = null
                                                            editingActivity = activity
                                                        },
                                                        onToggleChecklistLine = { lineIdx ->
                                                            val currentDesc = activity.description ?: return@AgendaItemRow
                                                            val updatedDesc = AgendaChecklistHelper.toggleLine(currentDesc, lineIdx)
                                                            scope.launch {
                                                                repository.updateActivityDescription(activity, updatedDesc)
                                                            }
                                                        },
                                                        onComplete = {
                                                            expandedItemId = null
                                                            if (AgendaChecklistHelper.hasUncheckedChecklistItems(activity.description)) {
                                                                pendingCompleteActivity = activity
                                                            } else {
                                                                scope.launch {
                                                                    repository.markAsCompleted(activity.id)
                                                                }
                                                            }
                                                        },
                                                        onRevert = {
                                                            expandedItemId = null
                                                            scope.launch {
                                                                repository.markAsIncomplete(activity)
                                                            }
                                                        },
                                                        onRequestDelete = {
                                                            expandedItemId = null
                                                            pendingDeleteActivity = activity
                                                        }
                                                    )
                                                }
                                            }

                                            item(key = "past_load_more") {
                                                PastLoadMoreRow(
                                                    onClick = { pastLookbackDays += PAST_LOOKBACK_STEP_DAYS }
                                                )
                                            }

                                            if (!isPastOnlyFilter && allDisplayDates.isNotEmpty()) {
                                                item(key = "upcoming_section_divider") {
                                                    UpcomingSectionDivider()
                                                }
                                            }
                                        }

                                        if (!isPastOnlyFilter) {
                                            if (allDisplayDates.isEmpty()) {
                                                item(key = "empty_upcoming_hint") {
                                                    Text(
                                                        text = "Nenhum compromisso agendado",
                                                        style = MaterialTheme.typography.bodyMedium,
                                                        color = colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                                                        textAlign = TextAlign.Center,
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .padding(vertical = 28.dp)
                                                    )
                                                }
                                            } else {
                                                allDisplayDates.forEach { date ->
                                                    val infosForDate = calendarInfoByDate[date].orEmpty()
                                                    val itemsForDate = groupedActivitiesByDate[date].orEmpty()
                                                    if (infosForDate.isEmpty() && itemsForDate.isEmpty()) return@forEach

                                                    item(key = "header_$date") {
                                                        AgendaDateHeader(date = date, today = today)
                                                    }

                                                    items(
                                                        items = infosForDate,
                                                        key = { info -> "info_${date}_${info.type}_${info.name}" }
                                                    ) { info ->
                                                        CalendarInfoRow(
                                                            info = info,
                                                            onClick = { selectedHolidayInfo = info }
                                                        )
                                                    }

                                                    items(
                                                        items = itemsForDate,
                                                        key = { "${selectedFilter.name}_${date}_${it.id}_${it.isCompleted}" }
                                                    ) { activity ->
                                                        val isExpanded = expandedItemId == activity.id
                                                        AgendaItemRow(
                                                            activity = activity,
                                                            isExpanded = isExpanded,
                                                            onToggleExpand = {
                                                                expandedItemId = if (isExpanded) null else activity.id
                                                            },
                                                            onEdit = {
                                                                expandedItemId = null
                                                                editingActivity = activity
                                                            },
                                                            onToggleChecklistLine = { lineIdx ->
                                                                val currentDesc = activity.description ?: return@AgendaItemRow
                                                                val updatedDesc = AgendaChecklistHelper.toggleLine(currentDesc, lineIdx)
                                                                scope.launch {
                                                                    repository.updateActivityDescription(activity, updatedDesc)
                                                                }
                                                            },
                                                            onComplete = {
                                                                expandedItemId = null
                                                                if (AgendaChecklistHelper.hasUncheckedChecklistItems(activity.description)) {
                                                                    pendingCompleteActivity = activity
                                                                } else {
                                                                    scope.launch {
                                                                        repository.markAsCompleted(activity.id)
                                                                    }
                                                                }
                                                            },
                                                            onRevert = {
                                                                expandedItemId = null
                                                                scope.launch {
                                                                    repository.markAsIncomplete(activity)
                                                                }
                                                            },
                                                            onRequestDelete = {
                                                                expandedItemId = null
                                                                pendingDeleteActivity = activity
                                                            }
                                                        )
                                                    }
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // Floating Action Button to Add
                        FloatingActionButton(
                            onClick = {
                                createInitialType = when (selectedFilter) {
                                    AgendaFilter.EVENT -> AgendaActivityType.EVENT
                                    AgendaFilter.NOTE -> AgendaActivityType.NOTE
                                    AgendaFilter.BIRTHDAY -> AgendaActivityType.BIRTHDAY
                                    else -> AgendaActivityType.TASK
                                }
                                isCreatingNew = true
                            },
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .navigationBarsPadding()
                                .padding(end = 24.dp, bottom = 24.dp),
                            containerColor = colorScheme.primary,
                            contentColor = colorScheme.onPrimary
                        ) {
                            Icon(Icons.Default.Add, contentDescription = "Criar agendamento")
                        }
                    }
                }
            }
        }
    }

    // Sheet for Creating or Editing
    if (isCreatingNew || editingActivity != null) {
        CreateAgendaSheet(
            activityToEdit = editingActivity,
            initialActivityType = createInitialType,
            onDismissRequest = {
                isCreatingNew = false
                editingActivity = null
            },
            onSaveActivity = { saved ->
                scope.launch {
                    repository.saveActivity(saved)
                }
                isCreatingNew = false
                editingActivity = null
            },
            onDeleteActivity = { toDelete ->
                scope.launch {
                    repository.deleteActivity(toDelete.id)
                }
                isCreatingNew = false
                editingActivity = null
            },
            onRevertCompletedActivity = { toRevert ->
                scope.launch {
                    repository.markAsIncomplete(toRevert)
                }
                isCreatingNew = false
                editingActivity = null
            }
        )
    }

    // Holiday / Commemorative Date Info Dialog
    selectedHolidayInfo?.let { info ->
        CalendarInfoDialog(
            info = info,
            onDismiss = { selectedHolidayInfo = null }
        )
    }

    // Delete Confirmation Dialog matching Big Calendar
    pendingDeleteActivity?.let { target ->
        Dialog(
            onDismissRequest = { pendingDeleteActivity = null },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(colorScheme.scrim.copy(alpha = 0.45f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = { pendingDeleteActivity = null }
                    ),
                contentAlignment = Alignment.Center
            ) {
                GlassDialogContainer(
                    modifier = Modifier
                        .fillMaxWidth(0.88f)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {}
                        ),
                    cornerRadiusDp = 24.dp,
                    isGlassActive = isGlassActive,
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.agenda_delete_confirm_title),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = colorScheme.onSurface
                        )
                        Text(
                            text = stringResource(R.string.agenda_delete_confirm_message, target.title),
                            style = MaterialTheme.typography.bodyMedium,
                            color = colorScheme.onSurfaceVariant
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End
                        ) {
                            TextButton(onClick = { pendingDeleteActivity = null }) {
                                Text(stringResource(R.string.action_cancel))
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Button(
                                onClick = {
                                    val deleteId = target.id
                                    pendingDeleteActivity = null
                                    scope.launch {
                                        repository.deleteActivity(deleteId)
                                    }
                                },
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = colorScheme.error,
                                    contentColor = colorScheme.onError
                                )
                            ) {
                                Text(stringResource(R.string.agenda_delete_confirm_action))
                            }
                        }
                    }
                }
            }
        }
    }

    // Pending Checklist Items Confirmation Dialog (Glass-themed)
    pendingCompleteActivity?.let { task ->
        Dialog(
            onDismissRequest = { pendingCompleteActivity = null },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(colorScheme.scrim.copy(alpha = 0.45f))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = { pendingCompleteActivity = null }
                    ),
                contentAlignment = Alignment.Center
            ) {
                GlassDialogContainer(
                    modifier = Modifier
                        .fillMaxWidth(0.88f)
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null,
                            onClick = {}
                        ),
                    cornerRadiusDp = 24.dp,
                    isGlassActive = isGlassActive,
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(20.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = stringResource(R.string.agenda_pending_items_title),
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = colorScheme.onSurface
                        )
                        Text(
                            text = stringResource(R.string.agenda_pending_items_message),
                            style = MaterialTheme.typography.bodyMedium,
                            color = colorScheme.onSurfaceVariant
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End
                        ) {
                            TextButton(onClick = { pendingCompleteActivity = null }) {
                                Text(stringResource(R.string.action_cancel))
                            }
                            Spacer(modifier = Modifier.width(8.dp))
                            Button(
                                onClick = {
                                    val targetId = task.id
                                    pendingCompleteActivity = null
                                    scope.launch {
                                        repository.markAsCompleted(targetId)
                                    }
                                },
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text(stringResource(R.string.agenda_pending_items_confirm))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FilterChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Surface(
        shape = CircleShape,
        color = if (selected) {
            MaterialTheme.colorScheme.primary
        } else {
            dynamicSurfaceColor(alpha = 0.42f)
        },
        contentColor = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
        border = if (!selected) BorderStroke(1.dp, dynamicBorderColor(alpha = 0.25f)) else null,
        modifier = Modifier
            .clip(CircleShape)
            .clickable(onClick = onClick)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
        )
    }
}

@Composable
private fun AgendaDateHeader(date: LocalDate, today: LocalDate) {
    val difference = ChronoUnit.DAYS.between(today, date).toInt()
    val relativeDay = when (difference) {
        0 -> "Hoje"
        1 -> "Amanhã"
        -1 -> "Ontem"
        else -> if (difference > 0) "em $difference dias" else "há ${-difference} dias"
    }

    val locale = Locale("pt", "BR")
    val pattern = if (date.year != today.year) "EEE, d 'de' MMM 'de' yyyy" else "EEE, d 'de' MMM"
    val formattedDate = try {
        date.format(DateTimeFormatter.ofPattern(pattern, locale))
            .replaceFirstChar { if (it.isLowerCase()) it.titlecase(locale) else it.toString() }
    } catch (_: Exception) {
        date.toString()
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 14.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = formattedDate,
            fontSize = 16.sp,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = relativeDay,
            fontSize = 13.sp,
            color = if (difference == 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1
        )
    }
}

@Composable
private fun PastDaysToggleRow(
    expanded: Boolean,
    count: Int,
    onToggle: () -> Unit
) {
    val colorScheme = MaterialTheme.colorScheme
    val label = if (count > 0) {
        stringResource(R.string.agenda_past_days_count, count)
    } else {
        stringResource(R.string.agenda_past_days_title)
    }

    Surface(
        shape = RoundedCornerShape(12.dp),
        color = if (expanded) {
            colorScheme.primaryContainer.copy(alpha = 0.45f)
        } else {
            dynamicSurfaceColor(alpha = 0.36f)
        },
        border = BorderStroke(
            width = 1.dp,
            color = if (expanded) {
                colorScheme.primary.copy(alpha = 0.35f)
            } else {
                dynamicBorderColor(alpha = 0.22f)
            }
        ),
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
            .clip(RoundedCornerShape(12.dp))
            .clickable(role = Role.Button, onClick = onToggle)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Default.History,
                contentDescription = null,
                tint = if (expanded) colorScheme.primary else colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = if (expanded) colorScheme.primary else colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f)
            )
            Icon(
                imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                contentDescription = null,
                tint = if (expanded) colorScheme.primary else colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
private fun PastLoadMoreRow(onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp, bottom = 4.dp),
        contentAlignment = Alignment.Center
    ) {
        TextButton(onClick = onClick) {
            Text(
                text = stringResource(R.string.agenda_past_load_more),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Medium
            )
        }
    }
}

@Composable
private fun UpcomingSectionDivider() {
    val colorScheme = MaterialTheme.colorScheme
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        HorizontalDivider(
            modifier = Modifier.weight(1f),
            color = dynamicBorderColor(alpha = 0.35f)
        )
        Text(
            text = stringResource(R.string.agenda_upcoming_section),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = colorScheme.primary
        )
        HorizontalDivider(
            modifier = Modifier.weight(1f),
            color = dynamicBorderColor(alpha = 0.35f)
        )
    }
}

private fun formatSearchDateLabel(date: LocalDate, today: LocalDate): String {
    val diff = ChronoUnit.DAYS.between(today, date).toInt()
    val relative = when (diff) {
        0 -> "Hoje"
        1 -> "Amanhã"
        -1 -> "Ontem"
        else -> null
    }
    val formatted = date.format(DateTimeFormatter.ofPattern("dd/MM/yyyy"))
    return if (relative != null) "$relative · $formatted" else formatted
}

@Composable
private fun AgendaSearchInputBar(
    query: String,
    onQueryChange: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val focusRequester = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    val colorScheme = MaterialTheme.colorScheme

    LaunchedEffect(Unit) {
        focusRequester.requestFocus()
    }

    OutlinedTextField(
        value = query,
        onValueChange = onQueryChange,
        modifier = modifier.focusRequester(focusRequester),
        placeholder = {
            Text(
                text = stringResource(R.string.agenda_search_placeholder),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        },
        leadingIcon = {
            Icon(
                imageVector = Icons.Default.Search,
                contentDescription = stringResource(R.string.agenda_search),
                tint = colorScheme.onSurfaceVariant
            )
        },
        trailingIcon = {
            if (query.isNotEmpty()) {
                IconButton(onClick = { onQueryChange("") }) {
                    Icon(
                        imageVector = Icons.Default.Clear,
                        contentDescription = stringResource(R.string.agenda_search_clear),
                        tint = colorScheme.onSurfaceVariant
                    )
                }
            }
        },
        singleLine = true,
        keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.Text,
            imeAction = ImeAction.Search
        ),
        keyboardActions = KeyboardActions(
            onSearch = { focusManager.clearFocus() }
        ),
        shape = RoundedCornerShape(14.dp),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = colorScheme.primary,
            unfocusedBorderColor = dynamicBorderColor(alpha = 0.35f),
            focusedContainerColor = dynamicSurfaceColor(alpha = 0.45f),
            unfocusedContainerColor = dynamicSurfaceColor(alpha = 0.35f)
        )
    )
}

@Composable
private fun CalendarInfoRow(
    info: AgendaHolidayInfo,
    onClick: () -> Unit,
    dateLabel: String? = null
) {
    val accentColor = when (info.type) {
        AgendaHolidayType.NATIONAL -> Color(0xFFE53935)
        AgendaHolidayType.COMMEMORATIVE -> Color(0xFFFF9800)
    }

    val typeLabel = when (info.type) {
        AgendaHolidayType.NATIONAL -> stringResource(R.string.agenda_national_holiday_badge)
        AgendaHolidayType.COMMEMORATIVE -> stringResource(R.string.agenda_commemorative_badge)
    }

    Surface(
        shape = RoundedCornerShape(14.dp),
        color = accentColor.copy(alpha = 0.14f),
        border = BorderStroke(1.dp, accentColor.copy(alpha = 0.28f)),
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(role = Role.Button, onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .height(28.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(accentColor)
            )
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = info.name,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = accentColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (dateLabel != null) "$typeLabel · $dateLabel" else typeLabel,
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Icon(
                imageVector = Icons.Default.AutoAwesome,
                contentDescription = null,
                tint = accentColor.copy(alpha = 0.85f),
                modifier = Modifier.size(16.dp)
            )
        }
    }
}

@Composable
private fun NewAgendaEventRow(onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(16.dp))
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(modifier = Modifier.width(24.dp), contentAlignment = Alignment.Center) {
            Icon(
                imageVector = Icons.Default.Add,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp)
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = "Novo agendamento",
            color = MaterialTheme.colorScheme.primary,
            fontWeight = FontWeight.SemiBold,
            fontSize = 15.sp
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AgendaItemRow(
    activity: AgendaActivity,
    isExpanded: Boolean,
    dateBadge: String? = null,
    onToggleExpand: () -> Unit,
    onEdit: () -> Unit,
    onToggleChecklistLine: (Int) -> Unit,
    onComplete: () -> Unit,
    onRevert: () -> Unit,
    onRequestDelete: () -> Unit
) {
    val indicatorColor = when (activity.categoryColor) {
        "1" -> Color.White
        "2" -> Color.Blue
        "3" -> Color.Yellow
        "4" -> Color.Red
        else -> {
            runCatching {
                Color(android.graphics.Color.parseColor(activity.categoryColor))
            }.getOrElse {
                when (activity.activityType) {
                    AgendaActivityType.BIRTHDAY -> Color(0xFFFF9800)
                    AgendaActivityType.NOTE -> Color(0xFF9C27B0)
                    else -> MaterialTheme.colorScheme.secondary
                }
            }
        }
    }

    val hasDescription = !activity.description.isNullOrBlank()

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
        shape = RoundedCornerShape(10.dp),
        color = dynamicSurfaceColor(alpha = 0.45f),
        border = BorderStroke(1.dp, dynamicBorderColor(alpha = 0.22f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .animateContentSize()
                .combinedClickable(
                    onClick = onToggleExpand,
                    onLongClick = onEdit
                )
        ) {
            Row(
                modifier = Modifier.padding(start = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val barModifier = if (indicatorColor == Color.White) {
                    Modifier
                        .width(4.dp)
                        .height(36.dp)
                        .background(indicatorColor, shape = RoundedCornerShape(2.dp))
                        .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(2.dp))
                } else {
                    Modifier
                        .width(4.dp)
                        .height(36.dp)
                        .background(indicatorColor, shape = RoundedCornerShape(2.dp))
                }

                Box(modifier = barModifier)

                Spacer(modifier = Modifier.width(12.dp))

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .padding(vertical = 12.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (activity.isCompleted) {
                            Icon(
                                imageVector = Icons.Default.CheckCircle,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier
                                    .padding(end = 6.dp)
                                    .size(18.dp)
                            )
                        }
                        Text(
                            text = activity.title,
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.SemiBold,
                            textDecoration = if (activity.isCompleted) TextDecoration.LineThrough else TextDecoration.None,
                            color = if (activity.isCompleted) {
                                MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
                            } else {
                                MaterialTheme.colorScheme.onSurface
                            },
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    val timeText = when {
                        activity.startTime != null && activity.endTime != null ->
                            "às ${activity.startTime.format(DateTimeFormatter.ofPattern("HH:mm"))}–${activity.endTime.format(DateTimeFormatter.ofPattern("HH:mm"))}"
                        activity.startTime != null ->
                            "às ${activity.startTime.format(DateTimeFormatter.ofPattern("HH:mm"))}"
                        activity.isAllDay -> "Dia todo"
                        else -> null
                    }
                    val subtitleParts = buildList {
                        if (dateBadge != null) add(dateBadge)
                        if (timeText != null) add(timeText)
                        if (!activity.recurrenceRule.isNullOrBlank() && activity.recurrenceRule != "NONE") add("Recorrente")
                        when (activity.visibility) {
                            AgendaVisibilityLevel.MEDIUM -> add("Visibilidade média")
                            AgendaVisibilityLevel.HIGH -> add("Alta visibilidade")
                            AgendaVisibilityLevel.LOW -> Unit
                        }
                    }

                    if (subtitleParts.isNotEmpty()) {
                        Text(
                            text = subtitleParts.joinToString(" · "),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    if (!isExpanded && hasDescription) {
                        Text(
                            text = activity.description!!.replace("\n", " · "),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                Icon(
                    imageVector = if (isExpanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = if (isExpanded) "Recolher" else "Expandir",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(end = 14.dp)
                )
            }

            if (isExpanded) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 24.dp, end = 16.dp, bottom = 12.dp)
                ) {
                    if (hasDescription) {
                        InteractiveChecklistDescription(
                            description = activity.description!!,
                            onToggleLine = onToggleChecklistLine,
                            modifier = Modifier.padding(bottom = 12.dp)
                        )
                    }

                    Row(
                        horizontalArrangement = Arrangement.End,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        if (!activity.isCompleted) {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier
                                    .height(40.dp)
                                    .width(80.dp)
                                    .clickable { onComplete() }
                            ) {
                                Box(
                                    modifier = Modifier.fillMaxSize(),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Text(
                                        text = stringResource(R.string.agenda_ok_button),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = MaterialTheme.colorScheme.onPrimary,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        } else {
                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.secondaryContainer,
                                modifier = Modifier
                                    .height(40.dp)
                                    .width(56.dp)
                                    .clickable { onRevert() }
                            ) {
                                Box(
                                    modifier = Modifier.fillMaxSize(),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.Undo,
                                        contentDescription = "Reverter conclusão",
                                        tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.width(8.dp))

                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier
                                .height(40.dp)
                                .width(80.dp)
                                .clickable { onRequestDelete() }
                        ) {
                            Box(
                                modifier = Modifier.fillMaxSize(),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = stringResource(R.string.agenda_del_button),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onError,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun InteractiveChecklistDescription(
    description: String,
    onToggleLine: (Int) -> Unit,
    modifier: Modifier = Modifier
) {
    val lines = remember(description) { description.split("\n") }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        lines.forEachIndexed { index, line ->
            val match = AgendaChecklistHelper.CHECKLIST_REGEX.matchEntire(line)
            if (match != null) {
                val isChecked = match.groupValues[1].equals("x", ignoreCase = true)
                val content = match.groupValues[2]

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .clickable { onToggleLine(index) }
                        .padding(vertical = 2.dp)
                ) {
                    Checkbox(
                        checked = isChecked,
                        onCheckedChange = null,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = content,
                        style = MaterialTheme.typography.bodyMedium,
                        textDecoration = if (isChecked) TextDecoration.LineThrough else TextDecoration.None,
                        color = if (isChecked) MaterialTheme.colorScheme.onSurface.copy(alpha = 0.5f) else MaterialTheme.colorScheme.onSurface
                    )
                }
            } else {
                Text(
                    text = line,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(vertical = 2.dp)
                )
            }
        }
    }
}

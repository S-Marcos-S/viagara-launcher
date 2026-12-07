// SPDX-License-Identifier: GPL-3.0-or-later
package dev.viagaralauncher.agenda

import java.text.Normalizer
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlin.math.abs
import kotlin.math.min

/**
 * Unified search service modeled after Big Calendar's SearchService, enhanced with
 * diacritic stripping, Portuguese phonetic equivalence, and bounded Damerau-Levenshtein
 * typo tolerance so queries like "sao pedro" match "São Pedro" reliably.
 */
class AgendaSearchService(
    private val recurrenceService: AgendaRecurrenceService = AgendaRecurrenceService()
) {

    sealed class ResultItem {
        abstract val sortTier: Int
        abstract val editPenalty: Int
        abstract val sortDate: LocalDate?
        abstract val title: String

        data class ActivityResult(
            val activity: AgendaActivity,
            val displayDate: LocalDate?,
            override val sortTier: Int,
            override val editPenalty: Int,
            override val sortDate: LocalDate? = displayDate,
            override val title: String = activity.title
        ) : ResultItem()

        data class HolidayResult(
            val info: AgendaHolidayInfo,
            val displayDate: LocalDate?,
            override val sortTier: Int,
            override val editPenalty: Int,
            override val sortDate: LocalDate? = displayDate,
            override val title: String = info.name
        ) : ResultItem()
    }

    fun search(
        query: String,
        activeActivities: List<AgendaActivity>,
        completedActivities: List<AgendaActivity>,
        calendarInfos: List<AgendaHolidayInfo>,
        today: LocalDate = LocalDate.now()
    ): List<ResultItem> {
        if (query.isBlank()) return emptyList()

        val parsedDateQuery = parseDateQuery(query)
        val combinedActivities = buildSearchableActivities(activeActivities, completedActivities, parsedDateQuery)

        if (parsedDateQuery != null) {
            return searchByDate(parsedDateQuery, combinedActivities, calendarInfos, today)
        }

        val normalizedQuery = normalizeForSearch(query)
        if (normalizedQuery.isEmpty()) return emptyList()
        val queryTokens = normalizedQuery.split(' ').filter { it.isNotEmpty() }

        val results = mutableListOf<ResultItem>()

        combinedActivities.forEach { activity ->
            val match = evaluateMatch(
                normalizedQuery = normalizedQuery,
                queryTokens = queryTokens,
                primaryText = activity.title,
                secondaryTexts = listOfNotNull(
                    activity.description,
                    activity.location,
                    activityTypeLabel(activity.activityType)
                )
            ) ?: return@forEach

            val (resolvedActivity, displayDate) = resolveActivityAndDate(activity, today)
            results.add(
                ResultItem.ActivityResult(
                    activity = resolvedActivity,
                    displayDate = displayDate,
                    sortTier = match.tier,
                    editPenalty = match.penalty
                )
            )
        }

        val deduplicatedInfos = deduplicateCalendarInfos(calendarInfos)
        deduplicatedInfos.forEach { info ->
            val match = evaluateMatch(
                normalizedQuery = normalizedQuery,
                queryTokens = queryTokens,
                primaryText = info.name,
                secondaryTexts = listOfNotNull(info.summary, holidayTypeLabel(info.type))
            ) ?: return@forEach

            val displayDate = resolveHolidayDisplayDate(info.date, today)
            results.add(
                ResultItem.HolidayResult(
                    info = info.copy(date = displayDate?.toString() ?: info.date),
                    displayDate = displayDate,
                    sortTier = match.tier,
                    editPenalty = match.penalty
                )
            )
        }

        return results.sortedWith(
            compareBy<ResultItem> { it.sortTier }
                .thenBy { it.editPenalty }
                .thenBy { item ->
                    item.sortDate?.let { abs(ChronoUnit.DAYS.between(today, it)) } ?: Long.MAX_VALUE
                }
                .thenBy { normalizeForSearch(it.title) }
        )
    }

    private fun buildSearchableActivities(
        activeActivities: List<AgendaActivity>,
        completedActivities: List<AgendaActivity>,
        parsedDateQuery: LocalDate?
    ): List<AgendaActivity> {
        val seenIds = HashSet<String>(activeActivities.size + completedActivities.size)
        val merged = mutableListOf<AgendaActivity>()

        // Active items take precedence cleanly without JSON_IMPORTED duplicates
        activeActivities.forEach { act ->
            if (act.location?.startsWith("JSON_IMPORTED_") == true) return@forEach
            if (parsedDateQuery == null && !act.showInCalendar) return@forEach
            if (seenIds.add(act.id)) {
                merged.add(act)
            }
        }
        completedActivities.forEach { comp ->
            if (comp.location?.startsWith("JSON_IMPORTED_") == true) return@forEach
            if (seenIds.add(comp.id)) {
                merged.add(comp)
            }
        }
        return merged
    }

    private fun searchByDate(
        targetDate: LocalDate,
        activities: List<AgendaActivity>,
        calendarInfos: List<AgendaHolidayInfo>,
        today: LocalDate
    ): List<ResultItem> {
        val targetDateStr = targetDate.toString()
        val monthDayKey = targetDate.format(DateTimeFormatter.ofPattern("MM-dd"))
        val results = mutableListOf<ResultItem>()
        val activeNonCompleted = activities.filter { !it.isCompleted }
        val completed = activities.filter { it.isCompleted }

        // Resolve both single and recurring occurrences on targetDate (including NOTES)
        recurrenceService.getActivitiesForDate(
            targetDate = targetDate,
            allActivities = activeNonCompleted,
            includeNotes = true
        ).forEach { occ ->
            results.add(
                ResultItem.ActivityResult(
                    activity = occ,
                    displayDate = targetDate,
                    sortTier = 0,
                    editPenalty = 0
                )
            )
        }

        completed.forEach { comp ->
            if (comp.date == targetDateStr) {
                results.add(
                    ResultItem.ActivityResult(
                        activity = comp,
                        displayDate = targetDate,
                        sortTier = 1,
                        editPenalty = 0
                    )
                )
            }
        }

        calendarInfos.forEach { info ->
            if (info.date == targetDateStr || info.date == monthDayKey) {
                results.add(
                    ResultItem.HolidayResult(
                        info = info.copy(date = targetDateStr),
                        displayDate = targetDate,
                        sortTier = 2,
                        editPenalty = 0
                    )
                )
            }
        }

        return results.sortedWith(
            compareBy<ResultItem> { it.sortTier }
                .thenBy { normalizeForSearch(it.title) }
        )
    }

    private fun deduplicateCalendarInfos(infos: List<AgendaHolidayInfo>): List<AgendaHolidayInfo> {
        val seen = HashSet<String>()
        val out = mutableListOf<AgendaHolidayInfo>()
        infos.forEach { info ->
            val key = "${normalizeForSearch(info.name)}_${info.type}_${info.date.takeLast(5)}"
            if (seen.add(key)) {
                out.add(info)
            }
        }
        return out
    }

    private fun resolveActivityAndDate(activity: AgendaActivity, today: LocalDate): Pair<AgendaActivity, LocalDate?> {
        val baseDate = parseLocalDateSafe(activity.date) ?: return activity to null
        if (activity.isCompleted) return activity to baseDate

        if (activity.activityType == AgendaActivityType.BIRTHDAY) {
            val currentYearOcc = safeDateInYear(today.year, baseDate.monthValue, baseDate.dayOfMonth)
            val targetDate = if (currentYearOcc != null && !currentYearOcc.isBefore(today) &&
                !activity.excludedDates.contains(currentYearOcc.toString())
            ) {
                currentYearOcc
            } else {
                safeDateInYear(today.year + 1, baseDate.monthValue, baseDate.dayOfMonth) ?: baseDate
            }
            val occ = if (targetDate == baseDate) activity else activity.copy(
                id = "${activity.id}_$targetDate",
                date = targetDate.toString()
            )
            return occ to targetDate
        }

        if (recurrenceService.isRecurring(activity)) {
            val upcoming = recurrenceService.generateRecurringInstances(
                activity,
                today,
                today.plusYears(1)
            ).minWithOrNull(
                compareBy<AgendaActivity> { parseLocalDateSafe(it.date) ?: LocalDate.MAX }
                    .thenBy { it.startTime }
            )
            if (upcoming != null) {
                return upcoming to parseLocalDateSafe(upcoming.date)
            }
            return activity to baseDate
        }

        return activity to baseDate
    }

    private fun resolveHolidayDisplayDate(dateStr: String, today: LocalDate): LocalDate? {
        val clean = dateStr.trim()
        if (clean.length == 5 && clean[2] == '-') {
            val month = clean.substring(0, 2).toIntOrNull() ?: return null
            val day = clean.substring(3, 5).toIntOrNull() ?: return null
            val thisYear = safeDateInYear(today.year, month, day) ?: return null
            return if (!thisYear.isBefore(today)) {
                thisYear
            } else {
                safeDateInYear(today.year + 1, month, day) ?: thisYear
            }
        }
        return parseLocalDateSafe(clean)
    }

    private fun safeDateInYear(year: Int, month: Int, day: Int): LocalDate? {
        return runCatching {
            val maxDay = LocalDate.of(year, month, 1).lengthOfMonth()
            LocalDate.of(year, month, min(day, maxDay))
        }.getOrNull()
    }

    private fun parseLocalDateSafe(dateStr: String): LocalDate? {
        val clean = dateStr.trim()
        if (clean.length < 10) return null
        return runCatching { LocalDate.parse(clean.substring(0, 10)) }.getOrNull()
    }

    private fun activityTypeLabel(type: AgendaActivityType): String = when (type) {
        AgendaActivityType.EVENT -> "evento"
        AgendaActivityType.TASK -> "tarefa"
        AgendaActivityType.BIRTHDAY -> "aniversario"
        AgendaActivityType.NOTE -> "nota"
    }

    private fun holidayTypeLabel(type: AgendaHolidayType): String = when (type) {
        AgendaHolidayType.SAINT -> "santo catolico"
        AgendaHolidayType.NATIONAL -> "feriado nacional"
        AgendaHolidayType.COMMEMORATIVE -> "data comemorativa"
    }

    private data class MatchScore(val tier: Int, val penalty: Int)

    private fun evaluateMatch(
        normalizedQuery: String,
        queryTokens: List<String>,
        primaryText: String,
        secondaryTexts: List<String>
    ): MatchScore? {
        val normPrimary = normalizeForSearch(primaryText)
        val secondaryJoined = secondaryTexts.joinToString(" ") { normalizeForSearch(it) }.trim()

        // Tier 0: exact normalized prefix on title
        if (normPrimary.startsWith(normalizedQuery)) {
            return MatchScore(tier = 0, penalty = 0)
        }
        // Tier 1: exact normalized substring anywhere in title
        if (normPrimary.contains(normalizedQuery)) {
            return MatchScore(tier = 1, penalty = 0)
        }
        // Tier 2: exact normalized substring in description/location/type/summary
        if (secondaryJoined.isNotEmpty() && secondaryJoined.contains(normalizedQuery)) {
            return MatchScore(tier = 2, penalty = 0)
        }

        // Tier 3: Tokenized, phonetic & typo-tolerant matching across primary + secondary words
        val combinedText = "$normPrimary $secondaryJoined".trim()
        val primaryTokens = normPrimary.split(' ').filter { it.isNotEmpty() }
        val allCandidateTokens = combinedText.split(' ').filter { it.isNotEmpty() }
        if (allCandidateTokens.isEmpty()) return null

        var totalPenalty = 0
        var primaryTokenHits = 0

        for (qToken in queryTokens) {
            var bestTokenPenalty = Int.MAX_VALUE
            var hitInPrimary = false

            for (cToken in allCandidateTokens) {
                val p = matchTokenPenalty(qToken, cToken) ?: continue
                if (p < bestTokenPenalty) {
                    bestTokenPenalty = p
                    hitInPrimary = primaryTokens.contains(cToken)
                }
                if (bestTokenPenalty == 0 && hitInPrimary) break
            }

            if (bestTokenPenalty == Int.MAX_VALUE) {
                return null
            }
            totalPenalty += bestTokenPenalty
            if (hitInPrimary) primaryTokenHits++
        }

        val tier = if (primaryTokenHits == queryTokens.size && totalPenalty == 0) 1
        else if (primaryTokenHits > 0) 2
        else 3
        return MatchScore(tier = tier, penalty = totalPenalty + (queryTokens.size - primaryTokenHits))
    }

    private fun matchTokenPenalty(queryToken: String, candidateToken: String): Int? {
        if (candidateToken == queryToken) return 0
        if (candidateToken.startsWith(queryToken)) return 0
        if (queryToken.length >= 3 && candidateToken.contains(queryToken)) return 1

        // Phonetic Portuguese equivalence (catches grammatical confusions like "ascento"/"assento",
        // "caza"/"casa", "aniverssario"/"aniversario", "pharmacia"/"farmacia", "ezame"/"exame")
        if (queryToken.length >= 3) {
            val qPhon = normalizePhoneticPt(queryToken)
            val cPhon = normalizePhoneticPt(candidateToken)
            if (qPhon == cPhon || cPhon.startsWith(qPhon)) return 1
        }

        // Bounded Damerau-Levenshtein fuzzy distance for genuine typos (e.g. "pedor" -> "pedro")
        val maxDistance = when {
            queryToken.length <= 3 -> 0
            queryToken.length <= 6 -> 1
            else -> 2
        }
        if (maxDistance == 0) return null

        // Check against candidate token itself or prefix of candidate of similar length
        if (abs(queryToken.length - candidateToken.length) <= maxDistance) {
            val dist = damerauLevenshtein(queryToken, candidateToken, maxDistance)
            if (dist <= maxDistance) return dist + 1
        }
        if (candidateToken.length > queryToken.length + 1) {
            val prefix = candidateToken.substring(0, min(candidateToken.length, queryToken.length))
            val dist = damerauLevenshtein(queryToken, prefix, maxDistance)
            if (dist <= maxDistance) return dist + 2
        }
        return null
    }

    companion object {
        private val COMBINING_MARKS_REGEX = Regex("\\p{InCombiningDiacriticalMarks}+")
        private val NON_ALNUM_REGEX = Regex("[^a-z0-9]+")

        fun normalizeForSearch(text: String): String {
            if (text.isBlank()) return ""
            val decomposed = Normalizer.normalize(text.lowercase(Locale.ROOT), Normalizer.Form.NFD)
            val withoutAccents = COMBINING_MARKS_REGEX.replace(decomposed, "")
            return NON_ALNUM_REGEX.replace(withoutAccents, " ").trim()
        }

        /**
         * Reduces common Portuguese spelling ambiguities while preserving word structure.
         */
        fun normalizePhoneticPt(token: String): String {
            var s = normalizeForSearch(token)
            if (s.isEmpty()) return s
            // Replace common silent 'h' and digraphs
            if (s.startsWith("h")) s = s.drop(1)
            s = s.replace("ph", "f")
                .replace("ch", "x")
                .replace("sh", "x")
                .replace("qu", "k")
                .replace("sc", "s")
                .replace("xc", "s")
                .replace("ce", "se")
                .replace("ci", "si")
                .replace("ca", "ka")
                .replace("co", "ko")
                .replace("cu", "ku")
                .replace("z", "s")
                .replace("y", "i")
                .replace("w", "u")
                .replace("m", "n")
            // Collapse repeated consecutive characters (e.g., "ss" -> "s", "rr" -> "r")
            val sb = StringBuilder(s.length)
            var prev = '\u0000'
            for (ch in s) {
                if (ch != prev) {
                    sb.append(ch)
                    prev = ch
                }
            }
            return sb.toString()
        }

        /**
         * Optimal String Alignment / restricted Damerau-Levenshtein distance with early cutoff.
         */
        fun damerauLevenshtein(a: String, b: String, maxAllowed: Int): Int {
            val n = a.length
            val m = b.length
            if (abs(n - m) > maxAllowed) return maxAllowed + 1
            if (n == 0) return m
            if (m == 0) return n

            val dp = Array(n + 1) { IntArray(m + 1) }
            for (i in 0..n) dp[i][0] = i
            for (j in 0..m) dp[0][j] = j

            for (i in 1..n) {
                var rowMin = Int.MAX_VALUE
                for (j in 1..m) {
                    val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                    var value = min(
                        min(dp[i - 1][j] + 1, dp[i][j - 1] + 1),
                        dp[i - 1][j - 1] + cost
                    )
                    if (i > 1 && j > 1 && a[i - 1] == b[j - 2] && a[i - 2] == b[j - 1]) {
                        value = min(value, dp[i - 2][j - 2] + 1)
                    }
                    dp[i][j] = value
                    if (value < rowMin) rowMin = value
                }
                if (rowMin > maxAllowed) return maxAllowed + 1
            }
            return dp[n][m]
        }

        fun parseDateQuery(dateQuery: String): LocalDate? {
            val normalizedQuery = dateQuery.trim()
            return try {
                when {
                    normalizedQuery.matches(Regex("\\d{1,2}/\\d{1,2}")) -> {
                        val parts = normalizedQuery.split("/")
                        LocalDate.of(LocalDate.now().year, parts[1].toInt(), parts[0].toInt())
                    }
                    normalizedQuery.matches(Regex("\\d{1,2}/\\d{1,2}/\\d{4}")) -> {
                        val parts = normalizedQuery.split("/")
                        LocalDate.of(parts[2].toInt(), parts[1].toInt(), parts[0].toInt())
                    }
                    normalizedQuery.matches(Regex("\\d{1,2}-\\d{1,2}")) -> {
                        val parts = normalizedQuery.split("-")
                        LocalDate.of(LocalDate.now().year, parts[1].toInt(), parts[0].toInt())
                    }
                    normalizedQuery.matches(Regex("\\d{1,2}-\\d{1,2}-\\d{4}")) -> {
                        val parts = normalizedQuery.split("-")
                        LocalDate.of(parts[2].toInt(), parts[1].toInt(), parts[0].toInt())
                    }
                    else -> null
                }
            } catch (_: Exception) {
                null
            }
        }
    }
}

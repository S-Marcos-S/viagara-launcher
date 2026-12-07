// SPDX-License-Identifier: GPL-3.0-or-later
package dev.viagaralauncher.agenda

import android.content.Context
import android.util.Log
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import dev.viagaralauncher.widget.AgendaListWidgetProvider
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.LocalTime

private val Context.agendaDataStore: DataStore<Preferences> by preferencesDataStore(name = "viagara_agenda_prefs")

class AgendaRepository(private val context: Context) {

    private object Keys {
        val ACTIVITIES_JSON = stringPreferencesKey("agenda_activities")
        val COMPLETED_JSON = stringPreferencesKey("agenda_completed_activities")
        val DELETED_IDS_JSON = stringPreferencesKey("agenda_deleted_ids")
        val DELETED_TIMESTAMPS_JSON = stringPreferencesKey("agenda_deleted_timestamps")
        val HIDE_RECURRING = booleanPreferencesKey("agenda_hide_recurring")
        val SHOW_SAINTS = booleanPreferencesKey("agenda_show_saints")
        val SHOW_HOLIDAYS = booleanPreferencesKey("agenda_show_holidays")
    }

    private val recurrenceService = AgendaRecurrenceService()
    private val notificationService by lazy { AgendaNotificationService(context) }

    val hideRecurring: Flow<Boolean> = context.agendaDataStore.data.map { prefs ->
        prefs[Keys.HIDE_RECURRING] ?: false
    }

    val showSaints: Flow<Boolean> = context.agendaDataStore.data.map { prefs ->
        prefs[Keys.SHOW_SAINTS] ?: true
    }

    val showHolidays: Flow<Boolean> = context.agendaDataStore.data.map { prefs ->
        prefs[Keys.SHOW_HOLIDAYS] ?: true
    }

    suspend fun setHideRecurring(hide: Boolean) {
        context.agendaDataStore.edit { prefs ->
            prefs[Keys.HIDE_RECURRING] = hide
        }
    }

    suspend fun setShowSaints(show: Boolean) {
        context.agendaDataStore.edit { prefs ->
            prefs[Keys.SHOW_SAINTS] = show
        }
    }

    suspend fun setShowHolidays(show: Boolean) {
        context.agendaDataStore.edit { prefs ->
            prefs[Keys.SHOW_HOLIDAYS] = show
        }
    }

    val activities: Flow<List<AgendaActivity>> = context.agendaDataStore.data.map { prefs ->
        val jsonStr = prefs[Keys.ACTIVITIES_JSON] ?: "[]"
        parseActivitiesJson(jsonStr)
    }

    val completedActivities: Flow<List<AgendaActivity>> = context.agendaDataStore.data.map { prefs ->
        val jsonStr = prefs[Keys.COMPLETED_JSON] ?: "[]"
        parseActivitiesJson(jsonStr)
    }

    val deletedActivityIds: Flow<Set<String>> = context.agendaDataStore.data.map { prefs ->
        val jsonStr = prefs[Keys.DELETED_IDS_JSON] ?: "[]"
        parseDeletedIds(jsonStr)
    }

    val deletedActivityTimestamps: Flow<Map<String, Long>> = context.agendaDataStore.data.map { prefs ->
        val jsonStr = prefs[Keys.DELETED_TIMESTAMPS_JSON] ?: "{}"
        parseDeletedTimestamps(jsonStr)
    }

    private fun parseDeletedIds(jsonStr: String): Set<String> {
        return try {
            val jsonArray = JSONArray(jsonStr)
            val set = mutableSetOf<String>()
            for (i in 0 until jsonArray.length()) {
                val str = jsonArray.optString(i)
                if (str.isNotBlank()) set.add(str)
            }
            set
        } catch (_: Exception) {
            emptySet()
        }
    }

    private fun deletedIdsToJson(ids: Set<String>): String {
        val jsonArray = JSONArray()
        ids.forEach { jsonArray.put(it) }
        return jsonArray.toString()
    }

    private fun parseDeletedTimestamps(jsonStr: String): Map<String, Long> {
        return try {
            val obj = JSONObject(jsonStr)
            val map = mutableMapOf<String, Long>()
            val keys = obj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                map[k] = obj.optLong(k, 0L)
            }
            map
        } catch (_: Exception) {
            emptyMap()
        }
    }

    private fun deletedTimestampsToJson(map: Map<String, Long>): String {
        val obj = JSONObject()
        map.forEach { (k, v) -> obj.put(k, v) }
        return obj.toString()
    }

    private fun parseActivitiesJson(jsonStr: String): List<AgendaActivity> {
        return try {
            val jsonArray = JSONArray(jsonStr)
            val list = mutableListOf<AgendaActivity>()
            for (i in 0 until jsonArray.length()) {
                val obj = jsonArray.getJSONObject(i)
                list.add(AgendaActivity.fromJson(obj))
            }
            list
        } catch (_: Exception) {
            emptyList()
        }
    }

    private fun activitiesToJson(list: List<AgendaActivity>): String {
        val jsonArray = JSONArray()
        list.forEach { jsonArray.put(it.toJson()) }
        return jsonArray.toString()
    }

    suspend fun exportAgendaJson(): String {
        val active = activities.first()
            .filter { it.location?.startsWith("JSON_IMPORTED_") != true }
        val completed = completedActivities.first()
            .filter { it.location?.startsWith("JSON_IMPORTED_") != true }
        val deleted = deletedActivityIds.first()
        val deletedTimestamps = deletedActivityTimestamps.first()
        val root = JSONObject().apply {
            put("backupVersion", "1.1")
            put("appVersion", "ViagaraLauncher")
            put("createdAt", LocalDate.now().toString())
            put("activities", JSONArray().apply { active.forEach { put(it.toJson()) } })
            put("completedActivities", JSONArray().apply { completed.forEach { put(it.toJson()) } })
            put("deletedActivities", JSONArray().apply { deleted.forEach { put(it) } })
            put("deletedActivityTimestamps", JSONObject().apply {
                deletedTimestamps.forEach { (id, ts) ->
                    if (id in deleted && ts > 0L) put(id, ts)
                }
            })
        }
        return root.toString()
    }

    suspend fun importAgendaJson(jsonStr: String): Int {
        val trimmed = jsonStr.trim { it <= ' ' || it == '\u0000' }
        if (trimmed.isEmpty() || !trimmed.startsWith("{")) {
            Log.w("AgendaRepository", "Invalid JSON payload for agenda import")
            return 0
        }

        val root = try {
            JSONObject(trimmed)
        } catch (e: Exception) {
            Log.e("AgendaRepository", "Failed to parse agenda JSON: ${e.message}")
            return 0
        }

        val activeArr = root.optJSONArray("activities") ?: JSONArray()
        val compArr = root.optJSONArray("completedActivities") ?: JSONArray()

        val parsedActive = mutableListOf<ParsedSyncActivity>()
        for (i in 0 until activeArr.length()) {
            val obj = activeArr.optJSONObject(i) ?: continue
            runCatching {
                ParsedSyncActivity(
                    activity = parseAgendaActivityFromAny(obj),
                    hasRolloverKey = obj.has("rollover")
                )
            }.getOrNull()?.let { parsedActive.add(it) }
        }

        val parsedComp = mutableListOf<ParsedSyncActivity>()
        for (i in 0 until compArr.length()) {
            val obj = compArr.optJSONObject(i) ?: continue
            runCatching {
                ParsedSyncActivity(
                    activity = parseAgendaActivityFromAny(obj),
                    hasRolloverKey = obj.has("rollover")
                )
            }.getOrNull()?.let { parsedComp.add(it) }
        }

        val parsedDeletedIds = mutableSetOf<String>()
        val deletedArr = root.optJSONArray("deletedActivities")
        if (deletedArr != null) {
            for (i in 0 until deletedArr.length()) {
                val optObj = deletedArr.optJSONObject(i)
                if (optObj != null) {
                    val origObj = optObj.optJSONObject("originalActivity")
                    val origId = origObj?.optString("id") ?: optObj.optString("id")
                    if (!origId.isNullOrEmpty() && origId != "null") parsedDeletedIds.add(origId)
                } else {
                    val strId = deletedArr.optString(i)
                    if (!strId.isNullOrEmpty() && strId != "null") parsedDeletedIds.add(strId)
                }
            }
        }

        lateinit var mergeResult: AgendaMergeResult

        context.agendaDataStore.edit { prefs ->
            val curActive = parseActivitiesJson(prefs[Keys.ACTIVITIES_JSON] ?: "[]")
            val curComp = parseActivitiesJson(prefs[Keys.COMPLETED_JSON] ?: "[]")
            val curDeleted = parseDeletedIds(prefs[Keys.DELETED_IDS_JSON] ?: "[]")
            val curDeletedTs = parseDeletedTimestamps(prefs[Keys.DELETED_TIMESTAMPS_JSON] ?: "{}")

            mergeResult = mergeAgendaStates(
                curActive = curActive,
                curComp = curComp,
                curDeletedIds = curDeleted,
                curDeletedTimestamps = curDeletedTs,
                parsedActive = parsedActive,
                parsedComp = parsedComp,
                parsedDeletedIds = parsedDeletedIds
            )

            prefs[Keys.ACTIVITIES_JSON] = activitiesToJson(mergeResult.active)
            prefs[Keys.COMPLETED_JSON] = activitiesToJson(mergeResult.completed)
            prefs[Keys.DELETED_IDS_JSON] = deletedIdsToJson(mergeResult.deletedIds)
            prefs[Keys.DELETED_TIMESTAMPS_JSON] = deletedTimestampsToJson(mergeResult.deletedTimestamps)
        }

        mergeResult.newlyCompleted.forEach { act ->
            notificationService.cancelActivityNotifications(act)
        }
        mergeResult.active.forEach { act ->
            if (act.notificationSettings.isEnabled &&
                act.notificationSettings.notificationType != AgendaNotificationType.NONE &&
                !act.isCompleted
            ) {
                notificationService.scheduleNotification(act)
            }
        }

        AgendaListWidgetProvider.notifyDataChanged(context)
        return if (mergeResult.importedCount > 0) mergeResult.importedCount else (parsedActive.size + parsedComp.size)
    }

    suspend fun saveActivity(activity: AgendaActivity) {
        val now = System.currentTimeMillis()
        val updatedActivity = activity.copy(
            lastModified = now,
            showInCalendar = if (activity.isCompleted) false else true
        )

        context.agendaDataStore.edit { prefs ->
            if (updatedActivity.isCompleted) {
                val compList = parseActivitiesJson(prefs[Keys.COMPLETED_JSON] ?: "[]").toMutableList()
                val idx = compList.indexOfFirst { it.id == updatedActivity.id }
                if (idx != -1) {
                    compList[idx] = updatedActivity
                } else {
                    compList.add(updatedActivity)
                }
                prefs[Keys.COMPLETED_JSON] = activitiesToJson(compList)

                val activeList = parseActivitiesJson(prefs[Keys.ACTIVITIES_JSON] ?: "[]").toMutableList()
                if (activeList.removeAll { it.id == updatedActivity.id }) {
                    prefs[Keys.ACTIVITIES_JSON] = activitiesToJson(activeList)
                }
            } else {
                val current = parseActivitiesJson(prefs[Keys.ACTIVITIES_JSON] ?: "[]").toMutableList()
                val sig = updatedActivity.toSignature()
                val existingIndex = current.indexOfFirst { it.id == updatedActivity.id }
                val existingSigIndex = if (existingIndex == -1) current.indexOfFirst { it.toSignature() == sig } else -1

                if (existingIndex != -1) {
                    current[existingIndex] = updatedActivity
                } else if (existingSigIndex != -1) {
                    current[existingSigIndex] = updatedActivity.copy(id = current[existingSigIndex].id)
                } else {
                    current.add(updatedActivity)
                }
                prefs[Keys.ACTIVITIES_JSON] = activitiesToJson(current)

                val compList = parseActivitiesJson(prefs[Keys.COMPLETED_JSON] ?: "[]").toMutableList()
                if (compList.removeAll { it.id == updatedActivity.id }) {
                    prefs[Keys.COMPLETED_JSON] = activitiesToJson(compList)
                }
            }

            // Ensure saved ID is not retained in deleted sets
            val deletedIds = parseDeletedIds(prefs[Keys.DELETED_IDS_JSON] ?: "[]").toMutableSet()
            val deletedTs = parseDeletedTimestamps(prefs[Keys.DELETED_TIMESTAMPS_JSON] ?: "{}").toMutableMap()
            if (deletedIds.remove(updatedActivity.id)) {
                deletedTs.remove(updatedActivity.id)
                prefs[Keys.DELETED_IDS_JSON] = deletedIdsToJson(deletedIds)
                prefs[Keys.DELETED_TIMESTAMPS_JSON] = deletedTimestampsToJson(deletedTs)
            }
        }

        if (!updatedActivity.isCompleted &&
            updatedActivity.notificationSettings.isEnabled &&
            updatedActivity.notificationSettings.notificationType != AgendaNotificationType.NONE
        ) {
            notificationService.scheduleNotification(updatedActivity)
        } else {
            notificationService.cancelActivityNotifications(updatedActivity)
        }

        AgendaListWidgetProvider.notifyDataChanged(context)
        triggerSyncIfAvailable()
    }

    suspend fun saveAllActivities(activitiesToSave: List<AgendaActivity>) {
        val now = System.currentTimeMillis()
        context.agendaDataStore.edit { prefs ->
            val current = parseActivitiesJson(prefs[Keys.ACTIVITIES_JSON] ?: "[]").toMutableList()
            val sigMap = current.associateBy { it.toSignature() }.toMutableMap()

            activitiesToSave.forEach { activity ->
                val updatedActivity = activity.copy(lastModified = maxOf(activity.lastModified, now))
                val sig = updatedActivity.toSignature()
                val existingIndex = current.indexOfFirst { it.id == updatedActivity.id }
                val existingBySig = if (existingIndex == -1) sigMap[sig] else null

                if (existingIndex != -1) {
                    current[existingIndex] = updatedActivity
                    sigMap[sig] = updatedActivity
                } else if (existingBySig != null) {
                    val idx = current.indexOfFirst { it.id == existingBySig.id }
                    if (idx != -1) {
                        current[idx] = updatedActivity.copy(id = existingBySig.id)
                        sigMap[sig] = current[idx]
                    }
                } else {
                    current.add(updatedActivity)
                    sigMap[sig] = updatedActivity
                }
            }
            prefs[Keys.ACTIVITIES_JSON] = activitiesToJson(current)
        }

        AgendaListWidgetProvider.notifyDataChanged(context)
        triggerSyncIfAvailable()
    }

    suspend fun updateActivityDescription(activity: AgendaActivity, newDescription: String) {
        val baseId = splitInstanceId(activity.id)?.first ?: activity.id
        val allActivities = if (activity.isCompleted) completedActivities.first() else activities.first()
        val target = allActivities.find { it.id == activity.id }
            ?: allActivities.find { it.id == baseId }
            ?: activity
        val updated = target.copy(
            description = newDescription.takeIf { it.isNotBlank() },
            lastModified = System.currentTimeMillis()
        )
        saveActivity(updated)
    }

    suspend fun deleteActivity(activityId: String) {
        val currentList = activities.first()
        val instanceParts = splitInstanceId(activityId)
        val baseId = instanceParts?.first
        val activity = currentList.find { it.id == activityId } ?: baseId?.let { b -> currentList.find { it.id == b } }
        val now = System.currentTimeMillis()

        context.agendaDataStore.edit { prefs ->
            val activeList = parseActivitiesJson(prefs[Keys.ACTIVITIES_JSON] ?: "[]").toMutableList()
            val compList = parseActivitiesJson(prefs[Keys.COMPLETED_JSON] ?: "[]").toMutableList()

            val isCompletedInstanceOfActiveSeries =
                compList.any { it.id == activityId } &&
                    baseId != null &&
                    activeList.any { it.id == baseId }

            if (isCompletedInstanceOfActiveSeries) {
                // Deleting a single completed recurring occurrence keeps the future recurring series intact
                compList.removeAll { it.id == activityId }
            } else {
                activeList.removeAll { it.id == activityId || (baseId != null && it.id == baseId) }
                compList.removeAll {
                    it.id == activityId || (baseId == null && it.id.startsWith("${activityId}_"))
                }
            }

            prefs[Keys.ACTIVITIES_JSON] = activitiesToJson(activeList)
            prefs[Keys.COMPLETED_JSON] = activitiesToJson(compList)

            val deletedIds = parseDeletedIds(prefs[Keys.DELETED_IDS_JSON] ?: "[]").toMutableSet()
            val deletedTs = parseDeletedTimestamps(prefs[Keys.DELETED_TIMESTAMPS_JSON] ?: "{}").toMutableMap()
            deletedIds.add(activityId)
            deletedTs[activityId] = now
            if (baseId != null && !isCompletedInstanceOfActiveSeries) {
                deletedIds.add(baseId)
                deletedTs[baseId] = now
            }
            prefs[Keys.DELETED_IDS_JSON] = deletedIdsToJson(deletedIds)
            prefs[Keys.DELETED_TIMESTAMPS_JSON] = deletedTimestampsToJson(deletedTs)
        }

        if (activity != null) {
            notificationService.cancelActivityNotifications(activity)
        } else {
            notificationService.cancelNotification(activityId)
        }

        AgendaListWidgetProvider.notifyDataChanged(context)
        triggerSyncIfAvailable()
    }

    suspend fun markAsCompleted(activityId: String) {
        val allActivities = activities.first()
        val now = System.currentTimeMillis()
        val instanceParts = splitInstanceId(activityId)

        if (instanceParts != null) {
            val (baseId, instanceDate) = instanceParts
            val baseActivity = allActivities.find { it.id == baseId }

            if (baseActivity != null && (recurrenceService.isRecurring(baseActivity) ||
                    baseActivity.activityType == AgendaActivityType.BIRTHDAY)
            ) {
                val instanceToComplete = baseActivity.copy(
                    id = activityId,
                    date = instanceDate,
                    isCompleted = true,
                    showInCalendar = false,
                    lastModified = now
                )

                addCompletedActivity(instanceToComplete)

                val updatedExcludedDates = (baseActivity.excludedDates + instanceDate).distinct()
                val updatedBase = baseActivity.copy(
                    excludedDates = updatedExcludedDates,
                    lastModified = now
                )
                saveActivity(updatedBase)

                notificationService.cancelNotification(activityId)
                return
            }
        }

        val activity = allActivities.find { it.id == activityId }
        if (activity != null) {
            if (recurrenceService.isRecurring(activity)) {
                val instanceToComplete = activity.copy(
                    id = "${activity.id}_${activity.date}",
                    isCompleted = true,
                    showInCalendar = false,
                    lastModified = now
                )
                addCompletedActivity(instanceToComplete)
                val updatedBase = activity.copy(
                    excludedDates = (activity.excludedDates + activity.date).distinct(),
                    lastModified = now
                )
                saveActivity(updatedBase)
                notificationService.cancelNotification(instanceToComplete.id)
            } else {
                val completed = activity.copy(
                    isCompleted = true,
                    showInCalendar = false,
                    lastModified = now
                )
                addCompletedActivity(completed)
                deleteActiveOnly(activity.id)
                notificationService.cancelActivityNotifications(activity)
                AgendaListWidgetProvider.notifyDataChanged(context)
                triggerSyncIfAvailable()
            }
        }
    }

    suspend fun markAsIncomplete(activity: AgendaActivity) {
        val now = System.currentTimeMillis()
        removeCompletedActivity(activity.id)

        val instanceParts = splitInstanceId(activity.id)
        if (instanceParts != null) {
            val (baseId, instanceDate) = instanceParts
            val allActivities = activities.first()
            val baseActivity = allActivities.find { it.id == baseId }
            if (baseActivity != null) {
                val updatedExcludedDates = baseActivity.excludedDates - instanceDate
                saveActivity(
                    baseActivity.copy(
                        isCompleted = false,
                        showInCalendar = true,
                        excludedDates = updatedExcludedDates,
                        lastModified = now
                    )
                )
                return
            }
            saveActivity(
                activity.copy(
                    id = baseId,
                    date = instanceDate,
                    isCompleted = false,
                    showInCalendar = true,
                    recurrenceRule = null,
                    lastModified = now
                )
            )
            return
        }

        saveActivity(activity.copy(isCompleted = false, showInCalendar = true, lastModified = now))
    }

    private suspend fun addCompletedActivity(activity: AgendaActivity) {
        val sig = activity.toSignature()
        context.agendaDataStore.edit { prefs ->
            val compList = parseActivitiesJson(prefs[Keys.COMPLETED_JSON] ?: "[]").toMutableList()
            compList.removeAll { it.id == activity.id || it.toSignature() == sig }
            compList.add(activity)
            prefs[Keys.COMPLETED_JSON] = activitiesToJson(compList)
        }
    }

    private suspend fun removeCompletedActivity(activityId: String) {
        context.agendaDataStore.edit { prefs ->
            val compList = parseActivitiesJson(prefs[Keys.COMPLETED_JSON] ?: "[]").toMutableList()
            compList.removeAll { it.id == activityId }
            prefs[Keys.COMPLETED_JSON] = activitiesToJson(compList)
        }
    }

    private suspend fun deleteActiveOnly(activityId: String) {
        context.agendaDataStore.edit { prefs ->
            val activeList = parseActivitiesJson(prefs[Keys.ACTIVITIES_JSON] ?: "[]").toMutableList()
            activeList.removeAll { it.id == activityId }
            prefs[Keys.ACTIVITIES_JSON] = activitiesToJson(activeList)
        }
    }

    suspend fun performRollover(): Int {
        val today = LocalDate.now()
        val now = System.currentTimeMillis()
        val allActivities = activities.first()
        val modifiedList = mutableListOf<AgendaActivity>()

        allActivities.forEach { act ->
            if (!act.rollover || act.isCompleted) return@forEach
            if (recurrenceService.isRecurring(act)) return@forEach
            try {
                val actDate = LocalDate.parse(act.date)
                if (actDate.isBefore(today)) {
                    notificationService.cancelActivityNotifications(act)
                    val rolledOver = act.copy(
                        date = today.toString(),
                        lastModified = now
                    )
                    modifiedList.add(rolledOver)
                }
            } catch (_: Exception) {
            }
        }

        if (modifiedList.isNotEmpty()) {
            saveAllActivities(modifiedList)
            modifiedList.forEach { updated ->
                if (updated.notificationSettings.isEnabled &&
                    updated.notificationSettings.notificationType != AgendaNotificationType.NONE
                ) {
                    val triggerTime = notificationService.getNotificationTriggerTimeMillis(updated)
                    if (triggerTime > System.currentTimeMillis()) {
                        notificationService.scheduleNotification(updated)
                    } else {
                        notificationService.showNotification(updated)
                    }
                }
            }
        }
        return modifiedList.size
    }

    private suspend fun triggerSyncIfAvailable() {
        runCatching {
            AgendaSyncService(context).writeSyncFile(notifyBigCalendar = true)
        }
    }

    companion object {
        private val INSTANCE_ID_REGEX = Regex("^(.+)_(\\d{4}-\\d{2}-\\d{2})(?:_.*)?$")

        internal fun splitInstanceId(id: String): Pair<String, String>? {
            val match = INSTANCE_ID_REGEX.matchEntire(id) ?: return null
            return match.groupValues[1] to match.groupValues[2]
        }

        private data class ActivitySignature(
            val title: String,
            val date: String,
            val startTime: String?,
            val endTime: String?,
            val isAllDay: Boolean,
            val activityType: String,
            val recurrenceRule: String
        )

        private fun AgendaActivity.toSignature() = ActivitySignature(
            title = title.trim().lowercase(),
            date = date,
            startTime = startTime?.toString(),
            endTime = endTime?.toString(),
            isAllDay = isAllDay,
            activityType = activityType.name,
            recurrenceRule = recurrenceRule?.trim()?.lowercase() ?: ""
        )

        data class ParsedSyncActivity(
            val activity: AgendaActivity,
            val hasRolloverKey: Boolean
        )

        data class AgendaMergeResult(
            val active: List<AgendaActivity>,
            val completed: List<AgendaActivity>,
            val deletedIds: Set<String>,
            val deletedTimestamps: Map<String, Long>,
            val newlyCompleted: List<AgendaActivity>,
            val importedCount: Int
        )

        internal fun normalizeCategoryColor(rawColor: String): String {
            val trimmed = rawColor.trim()
            if (trimmed in listOf("1", "2", "3", "4")) return trimmed
            val normalizedHex = trimmed.uppercase().let {
                if (it.startsWith("#") && it.length == 9) {
                    // Strip alpha channel from #AARRGGBB -> #RRGGBB for priority matching
                    "#" + it.substring(3)
                } else {
                    it
                }
            }
            return when (normalizedHex) {
                "#2196F3", "#3B82F6", "#42A5F5", "#1976D2", "#0000FF" -> "2"
                "#FFC107", "#F59E0B", "#FBBF24", "#FFFF00", "#FFA000" -> "3"
                "#F44336", "#EF4444", "#E53935", "#FF0000" -> "4"
                "#FFFFFF", "#000000" -> "1"
                else -> if (trimmed.startsWith("#")) trimmed else "1"
            }
        }

        internal fun parseAgendaActivityFromAny(obj: JSONObject): AgendaActivity {
            val activity = AgendaActivity.fromJson(obj)
            return activity.copy(categoryColor = normalizeCategoryColor(activity.categoryColor))
        }

        internal fun mergeAgendaStates(
            curActive: List<AgendaActivity>,
            curComp: List<AgendaActivity>,
            curDeletedIds: Set<String>,
            curDeletedTimestamps: Map<String, Long>,
            parsedActive: List<ParsedSyncActivity>,
            parsedComp: List<ParsedSyncActivity>,
            parsedDeletedIds: Set<String>,
            now: Long = System.currentTimeMillis()
        ): AgendaMergeResult {
            val mergedActive = curActive.toMutableList()
            val mergedComp = curComp.toMutableList()
            val mergedDeleted = curDeletedIds.toMutableSet()
            val mergedDeletedTs = curDeletedTimestamps.toMutableMap()
            val newlyCompleted = mutableListOf<AgendaActivity>()
            var importedCount = 0

            val parsedActiveById = parsedActive.associateBy { it.activity.id }

            // 1. Apply remote deletions (for items not actively restored with a newer timestamp)
            parsedDeletedIds.forEach { delId ->
                val remoteActive = parsedActiveById[delId]?.activity
                if (remoteActive == null) {
                    mergedDeleted.add(delId)
                    mergedDeletedTs.putIfAbsent(delId, now)
                }
            }

            // 2. Check if any locally deleted item was genuinely restored/edited after local deletion
            parsedActive.forEach { parsed ->
                val act = parsed.activity
                if (act.id in mergedDeleted) {
                    val deletedAt = mergedDeletedTs[act.id] ?: 0L
                    if (act.lastModified > deletedAt && act.id !in parsedDeletedIds) {
                        mergedDeleted.remove(act.id)
                        mergedDeletedTs.remove(act.id)
                    }
                }
            }

            fun isDeleted(id: String): Boolean {
                return id in mergedDeleted || (id.contains("_") && id.split("_")[0] in mergedDeleted)
            }

            mergedActive.removeAll { isDeleted(it.id) }
            mergedComp.removeAll { isDeleted(it.id) }

            // 3. Process incoming active items (comparing against both curActive and curComp)
            parsedActive.forEach { parsed ->
                val item = parsed.activity
                if (isDeleted(item.id)) return@forEach

                val sig = item.toSignature()
                val activeIdx = mergedActive.indexOfFirst { it.id == item.id }
                    .takeIf { it != -1 } ?: mergedActive.indexOfFirst { it.toSignature() == sig }
                val compIdx = mergedComp.indexOfFirst { it.id == item.id }
                    .takeIf { it != -1 } ?: mergedComp.indexOfFirst { it.toSignature() == sig }

                if (activeIdx != -1) {
                    val existing = mergedActive[activeIdx]
                    if (item.lastModified >= existing.lastModified) {
                        mergedActive[activeIdx] = item.copy(
                            id = existing.id,
                            rollover = if (parsed.hasRolloverKey) item.rollover else existing.rollover
                        )
                    }
                } else if (compIdx != -1) {
                    val existingComp = mergedComp[compIdx]
                    if (item.lastModified > existingComp.lastModified) {
                        mergedComp.removeAt(compIdx)
                        mergedActive.add(
                            item.copy(
                                isCompleted = false,
                                showInCalendar = true,
                                rollover = if (parsed.hasRolloverKey) item.rollover else existingComp.rollover
                            )
                        )
                        importedCount++
                    }
                } else {
                    mergedActive.add(item)
                    importedCount++
                }
            }

            // 4. Process incoming completed items (comparing against both curComp and curActive)
            parsedComp.forEach { parsed ->
                val item = parsed.activity.copy(isCompleted = true, showInCalendar = false)
                if (isDeleted(item.id)) return@forEach

                val sig = item.toSignature()
                val compIdx = mergedComp.indexOfFirst { it.id == item.id }
                    .takeIf { it != -1 } ?: mergedComp.indexOfFirst { it.toSignature() == sig }
                val activeIdx = mergedActive.indexOfFirst { it.id == item.id }
                    .takeIf { it != -1 } ?: mergedActive.indexOfFirst { it.toSignature() == sig }

                if (compIdx != -1) {
                    val existing = mergedComp[compIdx]
                    if (item.lastModified >= existing.lastModified) {
                        mergedComp[compIdx] = item.copy(
                            id = existing.id,
                            rollover = if (parsed.hasRolloverKey) item.rollover else existing.rollover
                        )
                    }
                } else if (activeIdx != -1) {
                    val existingActive = mergedActive[activeIdx]
                    if (item.lastModified >= existingActive.lastModified) {
                        mergedActive.removeAt(activeIdx)
                        val completedItem = item.copy(
                            id = existingActive.id,
                            rollover = if (parsed.hasRolloverKey) item.rollover else existingActive.rollover
                        )
                        mergedComp.add(completedItem)
                        newlyCompleted.add(existingActive)
                        importedCount++
                    }
                } else {
                    mergedComp.add(item)
                    importedCount++
                }
            }

            return AgendaMergeResult(
                active = mergedActive,
                completed = mergedComp,
                deletedIds = mergedDeleted,
                deletedTimestamps = mergedDeletedTs,
                newlyCompleted = newlyCompleted,
                importedCount = importedCount
            )
        }
    }
}

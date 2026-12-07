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
        val SHOW_COMPLETED_INLINE = booleanPreferencesKey("agenda_show_completed_inline")
    }

    private val recurrenceService = AgendaRecurrenceService()
    private val notificationService by lazy { AgendaNotificationService(context) }

    val hideRecurring: Flow<Boolean> = context.agendaDataStore.data.map { prefs ->
        prefs[Keys.HIDE_RECURRING] ?: false
    }

    val showSaints: Flow<Boolean> = context.agendaDataStore.data.map { prefs ->
        prefs[Keys.SHOW_SAINTS] ?: true
    }

    val showCompletedInline: Flow<Boolean> = context.agendaDataStore.data.map { prefs ->
        prefs[Keys.SHOW_COMPLETED_INLINE] ?: true
    }

    suspend fun setShowCompletedInline(show: Boolean) {
        context.agendaDataStore.edit { prefs ->
            prefs[Keys.SHOW_COMPLETED_INLINE] = show
        }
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
        val prefsSnapshot = context.agendaDataStore.data.first()
        val active = parseActivitiesJson(prefsSnapshot[Keys.ACTIVITIES_JSON] ?: "[]")
            .filter { it.location?.startsWith("JSON_IMPORTED_") != true }
        val completed = parseActivitiesJson(prefsSnapshot[Keys.COMPLETED_JSON] ?: "[]")
            .filter { it.location?.startsWith("JSON_IMPORTED_") != true }
        val deleted = parseDeletedIds(prefsSnapshot[Keys.DELETED_IDS_JSON] ?: "[]")
        val deletedTimestamps = parseDeletedTimestamps(prefsSnapshot[Keys.DELETED_TIMESTAMPS_JSON] ?: "{}")
        val settings = AgendaSettingsSnapshot(
            hideRecurring = prefsSnapshot[Keys.HIDE_RECURRING] ?: false,
            showSaints = prefsSnapshot[Keys.SHOW_SAINTS] ?: true,
            showHolidays = prefsSnapshot[Keys.SHOW_HOLIDAYS] ?: true,
            showCompletedInline = prefsSnapshot[Keys.SHOW_COMPLETED_INLINE] ?: true
        )
        return buildExportJson(active, completed, deleted, deletedTimestamps, settings)
    }

    /**
     * Replaces local agenda state with a backed-up snapshot, restoring recurring series,
     * exclusions, completed items, agenda settings, rollover state, alarms, widgets, and sync.
     */
    suspend fun restoreAgendaSnapshotJson(jsonStr: String): Int {
        val snapshot = parseAgendaBackupSnapshot(jsonStr)
            ?: throw IllegalArgumentException("Invalid agenda snapshot payload")

        var previousToCancel: List<AgendaActivity> = emptyList()

        context.agendaDataStore.edit { prefs ->
            val oldActive = parseActivitiesJson(prefs[Keys.ACTIVITIES_JSON] ?: "[]")
            val oldComp = parseActivitiesJson(prefs[Keys.COMPLETED_JSON] ?: "[]")
            previousToCancel = oldActive + oldComp

            prefs[Keys.ACTIVITIES_JSON] = activitiesToJson(snapshot.active)
            prefs[Keys.COMPLETED_JSON] = activitiesToJson(snapshot.completed)
            prefs[Keys.DELETED_IDS_JSON] = deletedIdsToJson(snapshot.deletedIds)
            prefs[Keys.DELETED_TIMESTAMPS_JSON] = deletedTimestampsToJson(snapshot.deletedTimestamps)

            snapshot.settings?.let { settings ->
                prefs[Keys.HIDE_RECURRING] = settings.hideRecurring
                prefs[Keys.SHOW_SAINTS] = settings.showSaints
                prefs[Keys.SHOW_HOLIDAYS] = settings.showHolidays
                prefs[Keys.SHOW_COMPLETED_INLINE] = settings.showCompletedInline
            }
        }

        previousToCancel.forEach { old ->
            notificationService.cancelActivityNotifications(old)
        }

        performRollover()

        val currentActive = activities.first()
        currentActive.forEach { act ->
            if (!act.isCompleted &&
                act.notificationSettings.isEnabled &&
                act.notificationSettings.notificationType != AgendaNotificationType.NONE
            ) {
                notificationService.scheduleNotification(act)
            }
        }
        notificationService.scheduleMidnightRollover()
        AgendaListWidgetProvider.notifyDataChanged(context)
        triggerSyncIfAvailable()

        return snapshot.active.size + snapshot.completed.size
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
        notificationService.scheduleMidnightRollover()

        AgendaListWidgetProvider.notifyDataChanged(context)
        return if (mergeResult.importedCount > 0) mergeResult.importedCount else (parsedActive.size + parsedComp.size)
    }

    suspend fun saveActivity(activity: AgendaActivity) {
        val now = System.currentTimeMillis()
        var targetNotificationActivity: AgendaActivity? = null
        var previousNotificationActivity: AgendaActivity? = null
        var removedInstanceIdToCancel: String? = null

        context.agendaDataStore.edit { prefs ->
            val activeList = parseActivitiesJson(prefs[Keys.ACTIVITIES_JSON] ?: "[]").toMutableList()
            val compList = parseActivitiesJson(prefs[Keys.COMPLETED_JSON] ?: "[]").toMutableList()
            val deletedIds = parseDeletedIds(prefs[Keys.DELETED_IDS_JSON] ?: "[]").toMutableSet()
            val deletedTs = parseDeletedTimestamps(prefs[Keys.DELETED_TIMESTAMPS_JSON] ?: "{}").toMutableMap()

            val resolution = resolveActivityForSave(activeList, compList, activity, now)
            prefs[Keys.ACTIVITIES_JSON] = activitiesToJson(resolution.active)
            prefs[Keys.COMPLETED_JSON] = activitiesToJson(resolution.completed)

            if (deletedIds.remove(resolution.savedActivity.id)) {
                deletedTs.remove(resolution.savedActivity.id)
                prefs[Keys.DELETED_IDS_JSON] = deletedIdsToJson(deletedIds)
                prefs[Keys.DELETED_TIMESTAMPS_JSON] = deletedTimestampsToJson(deletedTs)
            }

            targetNotificationActivity = resolution.savedActivity
            previousNotificationActivity = resolution.previousBaseActivity
            removedInstanceIdToCancel = resolution.instanceIdToCancel
        }

        removedInstanceIdToCancel?.let { notificationService.cancelNotification(it) }
        previousNotificationActivity?.let { notificationService.cancelActivityNotifications(it) }
        targetNotificationActivity?.let { saved ->
            if (!saved.isCompleted &&
                saved.notificationSettings.isEnabled &&
                saved.notificationSettings.notificationType != AgendaNotificationType.NONE
            ) {
                notificationService.scheduleNotification(saved)
            } else {
                notificationService.cancelActivityNotifications(saved)
            }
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
        val now = System.currentTimeMillis()
        var cancelWholeActivity: AgendaActivity? = null

        context.agendaDataStore.edit { prefs ->
            val activeList = parseActivitiesJson(prefs[Keys.ACTIVITIES_JSON] ?: "[]")
            val compList = parseActivitiesJson(prefs[Keys.COMPLETED_JSON] ?: "[]")
            val deletedIds = parseDeletedIds(prefs[Keys.DELETED_IDS_JSON] ?: "[]")
            val deletedTs = parseDeletedTimestamps(prefs[Keys.DELETED_TIMESTAMPS_JSON] ?: "{}")

            val plan = computeDeletePlan(activeList, compList, deletedIds, deletedTs, activityId, now)
            cancelWholeActivity = plan.wholeActivityToCancel

            prefs[Keys.ACTIVITIES_JSON] = activitiesToJson(plan.active)
            prefs[Keys.COMPLETED_JSON] = activitiesToJson(plan.completed)
            prefs[Keys.DELETED_IDS_JSON] = deletedIdsToJson(plan.deletedIds)
            prefs[Keys.DELETED_TIMESTAMPS_JSON] = deletedTimestampsToJson(plan.deletedTimestamps)
        }

        val whole = cancelWholeActivity
        if (whole != null) {
            notificationService.cancelActivityNotifications(whole)
        } else {
            notificationService.cancelNotification(activityId)
        }

        AgendaListWidgetProvider.notifyDataChanged(context)
        triggerSyncIfAvailable()
    }

    suspend fun markAsCompleted(activityId: String) {
        val now = System.currentTimeMillis()
        var cancelledNotificationId: String? = null
        var cancelledWholeActivity: AgendaActivity? = null
        var changed = false

        context.agendaDataStore.edit { prefs ->
            val activeList = parseActivitiesJson(prefs[Keys.ACTIVITIES_JSON] ?: "[]")
            val compList = parseActivitiesJson(prefs[Keys.COMPLETED_JSON] ?: "[]")
            val plan = computeCompletionPlan(activeList, compList, activityId, now) ?: return@edit

            prefs[Keys.ACTIVITIES_JSON] = activitiesToJson(plan.active)
            prefs[Keys.COMPLETED_JSON] = activitiesToJson(plan.completed)
            cancelledNotificationId = plan.notificationIdToCancel
            cancelledWholeActivity = plan.wholeActivityToCancel
            changed = true
        }

        if (!changed) return

        cancelledWholeActivity?.let { notificationService.cancelActivityNotifications(it) }
        cancelledNotificationId?.let { notificationService.cancelNotification(it) }

        AgendaListWidgetProvider.notifyDataChanged(context)
        triggerSyncIfAvailable()
    }

    suspend fun markAsIncomplete(activity: AgendaActivity) {
        val now = System.currentTimeMillis()
        var activityToSchedule: AgendaActivity? = null

        context.agendaDataStore.edit { prefs ->
            val activeList = parseActivitiesJson(prefs[Keys.ACTIVITIES_JSON] ?: "[]")
            val compList = parseActivitiesJson(prefs[Keys.COMPLETED_JSON] ?: "[]")
            val plan = computeRevertPlan(activeList, compList, activity, now)

            prefs[Keys.ACTIVITIES_JSON] = activitiesToJson(plan.active)
            prefs[Keys.COMPLETED_JSON] = activitiesToJson(plan.completed)
            activityToSchedule = plan.restoredActivity
        }

        activityToSchedule?.let { restored ->
            if (restored.notificationSettings.isEnabled &&
                restored.notificationSettings.notificationType != AgendaNotificationType.NONE
            ) {
                notificationService.scheduleNotification(restored)
            }
        }

        AgendaListWidgetProvider.notifyDataChanged(context)
        triggerSyncIfAvailable()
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

    internal data class ParsedInstanceId(
        val baseId: String,
        val date: String,
        val time: String? = null
    )

    internal data class SaveResolutionResult(
        val active: List<AgendaActivity>,
        val completed: List<AgendaActivity>,
        val savedActivity: AgendaActivity,
        val previousBaseActivity: AgendaActivity? = null,
        val instanceIdToCancel: String? = null
    )

    internal data class CompletionPlanResult(
        val active: List<AgendaActivity>,
        val completed: List<AgendaActivity>,
        val completedItem: AgendaActivity,
        val notificationIdToCancel: String? = null,
        val wholeActivityToCancel: AgendaActivity? = null
    )

    internal data class RevertPlanResult(
        val active: List<AgendaActivity>,
        val completed: List<AgendaActivity>,
        val restoredActivity: AgendaActivity
    )

    internal data class DeletePlanResult(
        val active: List<AgendaActivity>,
        val completed: List<AgendaActivity>,
        val deletedIds: Set<String>,
        val deletedTimestamps: Map<String, Long>,
        val wholeActivityToCancel: AgendaActivity?
    )

    internal data class ParsedSyncActivity(
        val activity: AgendaActivity,
        val hasRolloverKey: Boolean
    )

    internal data class AgendaSettingsSnapshot(
        val hideRecurring: Boolean = false,
        val showSaints: Boolean = true,
        val showHolidays: Boolean = true,
        val showCompletedInline: Boolean = true
    )

    internal data class AgendaBackupSnapshot(
        val active: List<AgendaActivity>,
        val completed: List<AgendaActivity>,
        val deletedIds: Set<String>,
        val deletedTimestamps: Map<String, Long>,
        val settings: AgendaSettingsSnapshot? = null
    )

    internal data class AgendaMergeResult(
        val active: List<AgendaActivity>,
        val completed: List<AgendaActivity>,
        val deletedIds: Set<String>,
        val deletedTimestamps: Map<String, Long>,
        val newlyCompleted: List<AgendaActivity>,
        val importedCount: Int
    )

    companion object {
        private val INSTANCE_ID_REGEX = Regex("^(.+)_(\\d{4}-\\d{2}-\\d{2})(?:_(\\d{2}:\\d{2}))?$")
        private val TIME_FORMATTER = java.time.format.DateTimeFormatter.ofPattern("HH:mm")

        internal fun buildExportJson(
            active: List<AgendaActivity>,
            completed: List<AgendaActivity>,
            deletedIds: Set<String>,
            deletedTimestamps: Map<String, Long>,
            settings: AgendaSettingsSnapshot? = null
        ): String {
            val root = JSONObject().apply {
                put("backupVersion", "1.1")
                put("appVersion", "ViagaraLauncher")
                put("createdAt", LocalDate.now().toString())
                put("activities", JSONArray().apply { active.forEach { put(it.toJson()) } })
                put("completedActivities", JSONArray().apply { completed.forEach { put(it.toJson()) } })
                put("deletedActivities", JSONArray().apply { deletedIds.forEach { put(it) } })
                put("deletedActivityTimestamps", JSONObject().apply {
                    deletedTimestamps.forEach { (id, ts) ->
                        if (id in deletedIds && ts > 0L) put(id, ts)
                    }
                })
                if (settings != null) {
                    put("agendaSettings", JSONObject().apply {
                        put("hideRecurring", settings.hideRecurring)
                        put("showSaints", settings.showSaints)
                        put("showHolidays", settings.showHolidays)
                        put("showCompletedInline", settings.showCompletedInline)
                    })
                }
            }
            return root.toString()
        }

        internal fun parseAgendaBackupSnapshot(jsonStr: String): AgendaBackupSnapshot? {
            val trimmed = jsonStr.trim { it <= ' ' || it == '\u0000' }
            if (trimmed.isEmpty() || !trimmed.startsWith("{")) return null

            val root = try {
                JSONObject(trimmed)
            } catch (_: Exception) {
                return null
            }

            val activeArr = root.optJSONArray("activities") ?: JSONArray()
            val compArr = root.optJSONArray("completedActivities") ?: JSONArray()

            val parsedActive = mutableListOf<AgendaActivity>()
            for (i in 0 until activeArr.length()) {
                val obj = activeArr.optJSONObject(i) ?: continue
                runCatching { parseAgendaActivityFromAny(obj) }
                    .getOrNull()
                    ?.takeIf { it.id.isNotBlank() }
                    ?.let { parsedActive.add(it) }
            }

            val parsedComp = mutableListOf<AgendaActivity>()
            for (i in 0 until compArr.length()) {
                val obj = compArr.optJSONObject(i) ?: continue
                runCatching {
                    parseAgendaActivityFromAny(obj).copy(isCompleted = true, showInCalendar = false)
                }
                    .getOrNull()
                    ?.takeIf { it.id.isNotBlank() }
                    ?.let { parsedComp.add(it) }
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

            val parsedDeletedTs = mutableMapOf<String, Long>()
            val tsObj = root.optJSONObject("deletedActivityTimestamps")
            if (tsObj != null) {
                val keys = tsObj.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    val v = tsObj.optLong(k, 0L)
                    if (k in parsedDeletedIds && v > 0L) {
                        parsedDeletedTs[k] = v
                    }
                }
            }

            val settingsObj = root.optJSONObject("agendaSettings")
            val parsedSettings = settingsObj?.let {
                AgendaSettingsSnapshot(
                    hideRecurring = it.optBoolean("hideRecurring", false),
                    showSaints = it.optBoolean("showSaints", true),
                    showHolidays = it.optBoolean("showHolidays", true),
                    showCompletedInline = it.optBoolean("showCompletedInline", true)
                )
            }

            return AgendaBackupSnapshot(
                active = parsedActive,
                completed = parsedComp,
                deletedIds = parsedDeletedIds,
                deletedTimestamps = parsedDeletedTs,
                settings = parsedSettings
            )
        }

        internal fun parseInstanceId(id: String): ParsedInstanceId? {
            val match = INSTANCE_ID_REGEX.matchEntire(id) ?: return null
            val timeStr = match.groupValues.getOrNull(3)?.takeIf { it.isNotBlank() }
            return ParsedInstanceId(
                baseId = match.groupValues[1],
                date = match.groupValues[2],
                time = timeStr
            )
        }

        internal fun splitInstanceId(id: String): Pair<String, String>? {
            val parsed = parseInstanceId(id) ?: return null
            return parsed.baseId to parsed.date
        }

        private fun isRecurringSeries(activity: AgendaActivity): Boolean {
            val rule = activity.recurrenceRule ?: return false
            return rule.isNotEmpty() && rule != "NONE"
        }

        private fun isHourlySeries(activity: AgendaActivity): Boolean {
            val rule = activity.recurrenceRule ?: return false
            return rule == "HOURLY" || rule.startsWith("FREQ=HOURLY")
        }

        /**
         * Resolves saving an activity. When editing a recurring occurrence (`baseId_yyyy-MM-dd[_HH:mm]`),
         * updates the underlying base series in place rather than duplicating a new series.
         */
        internal fun resolveActivityForSave(
            curActive: List<AgendaActivity>,
            curComp: List<AgendaActivity>,
            candidate: AgendaActivity,
            now: Long = System.currentTimeMillis()
        ): SaveResolutionResult {
            val activeList = curActive.toMutableList()
            val compList = curComp.toMutableList()
            val parsed = parseInstanceId(candidate.id)

            if (!candidate.isCompleted && parsed != null) {
                val baseIdx = activeList.indexOfFirst { it.id == parsed.baseId }
                if (baseIdx != -1) {
                    val baseActivity = activeList[baseIdx]
                    val normalizedRule = candidate.recurrenceRule?.takeIf { it.isNotBlank() && it != "NONE" }
                    val updatedBase = baseActivity.copy(
                        title = candidate.title,
                        description = candidate.description,
                        startTime = candidate.startTime,
                        endTime = candidate.endTime,
                        isAllDay = candidate.isAllDay,
                        location = candidate.location,
                        categoryColor = candidate.categoryColor,
                        activityType = candidate.activityType,
                        recurrenceRule = normalizedRule,
                        notificationSettings = candidate.notificationSettings,
                        visibility = candidate.visibility,
                        showInCalendar = candidate.showInCalendar,
                        rollover = candidate.rollover,
                        lastModified = now
                    )
                    activeList[baseIdx] = updatedBase
                    return SaveResolutionResult(
                        active = activeList,
                        completed = compList,
                        savedActivity = updatedBase,
                        previousBaseActivity = baseActivity,
                        instanceIdToCancel = candidate.id
                    )
                }
            }

            val updatedActivity = candidate.copy(
                lastModified = now,
                showInCalendar = if (candidate.isCompleted) false else candidate.showInCalendar
            )

            if (updatedActivity.isCompleted) {
                val idx = compList.indexOfFirst { it.id == updatedActivity.id }
                if (idx != -1) compList[idx] = updatedActivity else compList.add(updatedActivity)
                activeList.removeAll { it.id == updatedActivity.id }
            } else {
                val sig = updatedActivity.toSignature()
                val existingIndex = activeList.indexOfFirst { it.id == updatedActivity.id }
                val existingSigIndex = if (existingIndex == -1) activeList.indexOfFirst { it.toSignature() == sig } else -1

                if (existingIndex != -1) {
                    activeList[existingIndex] = updatedActivity
                } else if (existingSigIndex != -1) {
                    activeList[existingSigIndex] = updatedActivity.copy(id = activeList[existingSigIndex].id)
                } else {
                    activeList.add(updatedActivity)
                }
                compList.removeAll { it.id == updatedActivity.id }
            }

            return SaveResolutionResult(
                active = activeList,
                completed = compList,
                savedActivity = updatedActivity
            )
        }

        /**
         * Completes only the targeted occurrence of a recurring activity/birthday, or moves a
         * non-recurring item to completed.
         */
        internal fun computeCompletionPlan(
            curActive: List<AgendaActivity>,
            curComp: List<AgendaActivity>,
            activityId: String,
            now: Long = System.currentTimeMillis()
        ): CompletionPlanResult? {
            val activeList = curActive.toMutableList()
            val compList = curComp.toMutableList()
            val parsed = parseInstanceId(activityId)

            if (parsed != null) {
                val baseIdx = activeList.indexOfFirst { it.id == parsed.baseId }
                if (baseIdx != -1) {
                    val baseActivity = activeList[baseIdx]
                    val supportsOccurrence = isRecurringSeries(baseActivity) ||
                        baseActivity.activityType == AgendaActivityType.BIRTHDAY
                    if (supportsOccurrence) {
                        val hourly = isHourlySeries(baseActivity)
                        val parsedTime = parsed.time?.let { runCatching { LocalTime.parse(it) }.getOrNull() }
                        val resolvedTime = parsedTime ?: baseActivity.startTime
                        val timeStr = resolvedTime?.format(TIME_FORMATTER) ?: "00:00"
                        val normalizedInstanceId = if (hourly) {
                            "${baseActivity.id}_${parsed.date}_$timeStr"
                        } else {
                            "${baseActivity.id}_${parsed.date}"
                        }

                        val instanceToComplete = baseActivity.copy(
                            id = normalizedInstanceId,
                            date = parsed.date,
                            startTime = resolvedTime,
                            isCompleted = true,
                            showInCalendar = false,
                            lastModified = now
                        )
                        val sig = instanceToComplete.toSignature()
                        compList.removeAll { it.id == normalizedInstanceId || it.id == activityId || it.toSignature() == sig }
                        compList.add(instanceToComplete)

                        val updatedBase = if (hourly) {
                            baseActivity.copy(
                                excludedInstances = (baseActivity.excludedInstances + normalizedInstanceId).distinct(),
                                lastModified = now
                            )
                        } else {
                            baseActivity.copy(
                                excludedDates = (baseActivity.excludedDates + parsed.date).distinct(),
                                lastModified = now
                            )
                        }
                        activeList[baseIdx] = updatedBase

                        return CompletionPlanResult(
                            active = activeList,
                            completed = compList,
                            completedItem = instanceToComplete,
                            notificationIdToCancel = activityId
                        )
                    }
                }
            }

            val idx = activeList.indexOfFirst { it.id == activityId }
            if (idx == -1) return null
            val activity = activeList[idx]

            return if (isRecurringSeries(activity) || activity.activityType == AgendaActivityType.BIRTHDAY) {
                val hourly = isHourlySeries(activity)
                val timeStr = activity.startTime?.format(TIME_FORMATTER) ?: "00:00"
                val instanceId = if (hourly) {
                    "${activity.id}_${activity.date}_$timeStr"
                } else {
                    "${activity.id}_${activity.date}"
                }

                val instanceToComplete = activity.copy(
                    id = instanceId,
                    isCompleted = true,
                    showInCalendar = false,
                    lastModified = now
                )
                val sig = instanceToComplete.toSignature()
                compList.removeAll { it.id == instanceId || it.toSignature() == sig }
                compList.add(instanceToComplete)

                val updatedBase = if (hourly) {
                    activity.copy(
                        excludedInstances = (activity.excludedInstances + instanceId).distinct(),
                        lastModified = now
                    )
                } else {
                    activity.copy(
                        excludedDates = (activity.excludedDates + activity.date).distinct(),
                        lastModified = now
                    )
                }
                activeList[idx] = updatedBase

                CompletionPlanResult(
                    active = activeList,
                    completed = compList,
                    completedItem = instanceToComplete,
                    notificationIdToCancel = instanceId
                )
            } else {
                val completed = activity.copy(
                    isCompleted = true,
                    showInCalendar = false,
                    lastModified = now
                )
                val sig = completed.toSignature()
                compList.removeAll { it.id == completed.id || it.toSignature() == sig }
                compList.add(completed)
                activeList.removeAt(idx)

                CompletionPlanResult(
                    active = activeList,
                    completed = compList,
                    completedItem = completed,
                    wholeActivityToCancel = activity
                )
            }
        }

        /**
         * Reverts a completed activity or single completed recurring occurrence back to active state.
         */
        internal fun computeRevertPlan(
            curActive: List<AgendaActivity>,
            curComp: List<AgendaActivity>,
            target: AgendaActivity,
            now: Long = System.currentTimeMillis()
        ): RevertPlanResult {
            val activeList = curActive.toMutableList()
            val compList = curComp.toMutableList()
            compList.removeAll { it.id == target.id }

            val parsed = parseInstanceId(target.id)
            if (parsed != null) {
                val baseIdx = activeList.indexOfFirst { it.id == parsed.baseId }
                if (baseIdx != -1) {
                    val baseActivity = activeList[baseIdx]
                    val timeStr = parsed.time ?: target.startTime?.format(TIME_FORMATTER) ?: "00:00"
                    val hourlyInstanceId = "${parsed.baseId}_${parsed.date}_$timeStr"
                    val updatedBase = baseActivity.copy(
                        isCompleted = false,
                        showInCalendar = true,
                        excludedDates = if (isHourlySeries(baseActivity)) {
                            baseActivity.excludedDates
                        } else {
                            baseActivity.excludedDates - parsed.date
                        },
                        excludedInstances = baseActivity.excludedInstances - target.id - hourlyInstanceId,
                        lastModified = now
                    )
                    activeList[baseIdx] = updatedBase
                    return RevertPlanResult(
                        active = activeList,
                        completed = compList,
                        restoredActivity = updatedBase
                    )
                }

                val restoredStandalone = target.copy(
                    id = parsed.baseId,
                    date = parsed.date,
                    isCompleted = false,
                    showInCalendar = true,
                    recurrenceRule = null,
                    lastModified = now
                )
                val sig = restoredStandalone.toSignature()
                if (activeList.none { it.id == restoredStandalone.id || it.toSignature() == sig }) {
                    activeList.add(restoredStandalone)
                }
                return RevertPlanResult(
                    active = activeList,
                    completed = compList,
                    restoredActivity = restoredStandalone
                )
            }

            val restored = target.copy(
                isCompleted = false,
                showInCalendar = true,
                lastModified = now
            )
            val existingIdx = activeList.indexOfFirst { it.id == restored.id }
            if (existingIdx != -1) {
                activeList[existingIdx] = restored
            } else {
                activeList.add(restored)
            }
            return RevertPlanResult(
                active = activeList,
                completed = compList,
                restoredActivity = restored
            )
        }

        /**
         * Deletes an active series (including its completed children) OR deletes only a single
         * completed recurring occurrence without disturbing the active series.
         */
        internal fun computeDeletePlan(
            curActive: List<AgendaActivity>,
            curComp: List<AgendaActivity>,
            curDeletedIds: Set<String>,
            curDeletedTs: Map<String, Long>,
            activityId: String,
            now: Long = System.currentTimeMillis()
        ): DeletePlanResult {
            val activeList = curActive.toMutableList()
            val compList = curComp.toMutableList()
            val deletedIds = curDeletedIds.toMutableSet()
            val deletedTs = curDeletedTs.toMutableMap()

            val parsed = parseInstanceId(activityId)
            val baseId = parsed?.baseId
            val targetBaseOrSelf = activeList.find { it.id == activityId }
                ?: baseId?.let { b -> activeList.find { it.id == b } }

            val isCompletedInstanceOfActiveSeries =
                compList.any { it.id == activityId } &&
                    baseId != null &&
                    activeList.any { it.id == baseId }

            if (isCompletedInstanceOfActiveSeries) {
                compList.removeAll { it.id == activityId }
            } else {
                activeList.removeAll { it.id == activityId || (baseId != null && it.id == baseId) }
                compList.removeAll {
                    it.id == activityId || (baseId == null && it.id.startsWith("${activityId}_"))
                }
            }

            deletedIds.add(activityId)
            deletedTs[activityId] = now
            if (baseId != null && !isCompletedInstanceOfActiveSeries) {
                deletedIds.add(baseId)
                deletedTs[baseId] = now
            }

            return DeletePlanResult(
                active = activeList,
                completed = compList,
                deletedIds = deletedIds,
                deletedTimestamps = deletedTs,
                wholeActivityToCancel = if (isCompletedInstanceOfActiveSeries) null else targetBaseOrSelf
            )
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
                val itemIsInstance = parseInstanceId(item.id) != null
                val activeIdx = mergedActive.indexOfFirst { it.id == item.id }
                    .takeIf { it != -1 } ?: if (!itemIsInstance) {
                        mergedActive.indexOfFirst { it.toSignature() == sig }
                    } else {
                        -1
                    }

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

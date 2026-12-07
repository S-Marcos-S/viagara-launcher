// SPDX-License-Identifier: GPL-3.0-or-later
package dev.viagaralauncher.agenda

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import android.util.Log
import dev.viagaralauncher.widget.AgendaListWidgetProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.time.LocalDateTime

enum class AgendaSyncStatus {
    SUCCESS,
    NOT_INSTALLED,
    PERMISSION_REQUIRED,
    ERROR
}

class AgendaSyncService(private val context: Context) {

    private val repository = AgendaRepository(context)

    companion object {
        private const val TAG = "AgendaSyncService"
        private const val SYNC_FILE_NAME = "TBCalendar_Sync_Data.json"
        private const val BIG_CALENDAR_PKG = "com.mss.thebigcalendar"
        const val ACTION_BIG_CALENDAR_SYNC_UPDATED = "com.mss.thebigcalendar.SYNC_DATA_UPDATED"
        const val ACTION_LAUNCHER_SYNC_UPDATED = "dev.viagaralauncher.SYNC_DATA_UPDATED"

        private val syncMutex = Mutex()

        fun isBigCalendarInstalled(context: Context): Boolean {
            return try {
                context.packageManager.getPackageInfo(BIG_CALENDAR_PKG, 0)
                true
            } catch (_: Exception) {
                false
            }
        }

        fun hasStoragePermission(context: Context): Boolean {
            return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                Environment.isExternalStorageManager()
            } else {
                true
            }
        }

        fun createStoragePermissionIntent(context: Context): Intent {
            return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION).apply {
                    data = Uri.parse("package:${context.packageName}")
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            } else {
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                    data = Uri.parse("package:${context.packageName}")
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                }
            }
        }

        fun getSyncFile(): File {
            val docsDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS)
            val appDir = File(docsDir, "TheBigCalendar")
            if (!appDir.exists()) {
                appDir.mkdirs()
            }
            return File(appDir, SYNC_FILE_NAME)
        }
    }

    suspend fun syncWithLocalFile(notifyBigCalendar: Boolean = false): Boolean {
        return syncWithLocalFileWithStatus(notifyBigCalendar) == AgendaSyncStatus.SUCCESS
    }

    suspend fun syncWithLocalFileWithStatus(notifyBigCalendar: Boolean = false): AgendaSyncStatus =
        withContext(Dispatchers.IO) {
            if (!isBigCalendarInstalled(context)) {
                return@withContext AgendaSyncStatus.NOT_INSTALLED
            }
            if (!hasStoragePermission(context)) {
                Log.w(TAG, "All files access permission required to sync with Big Calendar")
                return@withContext AgendaSyncStatus.PERMISSION_REQUIRED
            }

            syncMutex.withLock {
                try {
                    val file = getSyncFile()
                    if (file.exists() && file.canRead() && file.length() > 0) {
                        val content = file.readText(Charsets.UTF_8)
                        val cleanContent = content.trim { it <= ' ' || it == '\u0000' }
                        if (cleanContent.isNotEmpty() && (cleanContent.startsWith("{") || cleanContent.startsWith("["))) {
                            try {
                                repository.importAgendaJson(cleanContent)
                            } catch (e: Exception) {
                                Log.w(TAG, "Corrupted sync file ignored during import: ${e.message}")
                            }
                        } else {
                            Log.w(TAG, "Empty or invalid sync file detected (${file.length()} bytes)")
                        }
                    }

                    // Write merged state back to shared sync file
                    val wrote = writeSyncFileInternal(notifyBigCalendar = notifyBigCalendar)
                    AgendaListWidgetProvider.notifyDataChanged(context)
                    if (wrote) AgendaSyncStatus.SUCCESS else AgendaSyncStatus.ERROR
                } catch (e: SecurityException) {
                    Log.e(TAG, "Storage permission error during sync: ${e.message}", e)
                    AgendaSyncStatus.PERMISSION_REQUIRED
                } catch (e: Exception) {
                    Log.e(TAG, "Error syncing local file with Big Calendar: ${e.message}", e)
                    AgendaSyncStatus.ERROR
                }
            }
        }

    suspend fun writeSyncFile(notifyBigCalendar: Boolean = false): Boolean =
        withContext(Dispatchers.IO) {
            if (!isBigCalendarInstalled(context) || !hasStoragePermission(context)) {
                return@withContext false
            }
            syncMutex.withLock {
                writeSyncFileInternal(notifyBigCalendar = notifyBigCalendar)
            }
        }

    private suspend fun writeSyncFileInternal(notifyBigCalendar: Boolean): Boolean {
        return try {
            val file = getSyncFile()
            val parentDir = file.parentFile
            if (parentDir != null && !parentDir.exists()) {
                parentDir.mkdirs()
            }

            val active = repository.activities.first()
                .filter { it.location?.startsWith("JSON_IMPORTED_") != true }
            val completed = repository.completedActivities.first()
                .filter { it.location?.startsWith("JSON_IMPORTED_") != true }
            val deleted = repository.deletedActivityIds.first()

            val root = JSONObject().apply {
                put("backupVersion", "1.1")
                put("appVersion", "ViagaraLauncher")
                put("createdAt", LocalDateTime.now().toString())
                put("activities", JSONArray().apply { active.forEach { put(it.toJson()) } })
                put("completedActivities", JSONArray().apply { completed.forEach { put(it.toJson()) } })
                put("deletedActivities", JSONArray().apply { deleted.forEach { put(it) } })
            }

            val jsonString = root.toString()
            val tempFile = File(file.parentFile, "${file.name}.tmp")
            FileOutputStream(tempFile).use { fos ->
                fos.write(jsonString.toByteArray(Charsets.UTF_8))
                fos.flush()
                try {
                    fos.fd.sync()
                } catch (_: Exception) {
                }
            }
            if (tempFile.exists() && tempFile.length() > 0) {
                if (file.exists()) {
                    file.delete()
                }
                tempFile.renameTo(file)
            }

            if (notifyBigCalendar) {
                val broadcastIntent = Intent(ACTION_BIG_CALENDAR_SYNC_UPDATED).apply {
                    setPackage(BIG_CALENDAR_PKG)
                }
                context.sendBroadcast(broadcastIntent)
            }
            true
        } catch (e: Exception) {
            Log.e(TAG, "Error writing sync file: ${e.message}", e)
            false
        }
    }
}

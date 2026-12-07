// SPDX-License-Identifier: GPL-3.0-or-later
package dev.viagaralauncher.agenda

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import android.provider.Settings
import android.util.Log
import dev.viagaralauncher.widget.AgendaListWidgetProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.io.RandomAccessFile

enum class AgendaSyncStatus {
    SUCCESS,
    NOT_INSTALLED,
    PERMISSION_REQUIRED,
    AWAITING_BIG_CALENDAR,
    ERROR
}

class AgendaSyncService(private val context: Context) {

    private val repository = AgendaRepository(context)

    companion object {
        private const val TAG = "AgendaSyncService"
        private const val SYNC_FILE_NAME = "TBCalendar_Sync_Data.json"
        private const val BIG_CALENDAR_PKG = "com.mss.thebigcalendar"
        private const val SYNC_PROVIDER_AUTHORITY = "com.mss.thebigcalendar.syncprovider"
        private val SYNC_PROVIDER_URI: Uri = Uri.parse("content://$SYNC_PROVIDER_AUTHORITY")
        private const val METHOD_SYNC = "sync"
        private const val KEY_SYNC_JSON = "sync_json"
        private const val KEY_MERGED_JSON = "merged_json"
        private const val KEY_SUCCESS = "success"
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

        fun createLaunchBigCalendarIntent(context: Context): Intent? {
            return context.packageManager.getLaunchIntentForPackage(BIG_CALENDAR_PKG)?.apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
        }

        fun getSyncFile(): File {
            val docsDir = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS)
            val appDir = File(docsDir, "TheBigCalendar")
            return File(appDir, SYNC_FILE_NAME)
        }

        /**
         * On Android 10+, files in Documents/ are owned in MediaStore by the creating app.
         * Since Big Calendar may run without MANAGE_EXTERNAL_STORAGE, it can only read/write
         * TBCalendar_Sync_Data.json if com.mss.thebigcalendar owns the file.
         */
        @Suppress("InlinedApi")
        internal fun isSyncFileOwnedBySelf(context: Context, file: File): Boolean {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return false
            return runCatching {
                val projection = arrayOf(
                    MediaStore.MediaColumns.OWNER_PACKAGE_NAME,
                    MediaStore.MediaColumns.DATA
                )
                val selection = "${MediaStore.MediaColumns.DISPLAY_NAME} = ?"
                val selectionArgs = arrayOf(file.name)
                context.contentResolver.query(
                    MediaStore.Files.getContentUri("external"),
                    projection,
                    selection,
                    selectionArgs,
                    null
                )?.use { cursor ->
                    val ownerCol = cursor.getColumnIndex(MediaStore.MediaColumns.OWNER_PACKAGE_NAME)
                    val dataCol = cursor.getColumnIndex(MediaStore.MediaColumns.DATA)
                    while (cursor.moveToNext()) {
                        val path = if (dataCol >= 0) cursor.getString(dataCol) else null
                        if (path == null || path == file.absolutePath) {
                            val owner = if (ownerCol >= 0) cursor.getString(ownerCol) else null
                            if (owner == context.packageName) return@runCatching true
                        }
                    }
                }
                false
            }.getOrDefault(false)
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

            syncMutex.withLock {
                // Prefer direct two-way ContentProvider sync (requires no shared storage permissions)
                val providerResult = syncViaContentProviderInternal()
                if (providerResult == true) {
                    AgendaListWidgetProvider.notifyDataChanged(context)
                    return@withContext AgendaSyncStatus.SUCCESS
                }
                if (providerResult == false) {
                    return@withContext AgendaSyncStatus.ERROR
                }

                // Fallback for older Big Calendar builds without LauncherSyncProvider
                if (!hasStoragePermission(context)) {
                    Log.w(TAG, "All files access permission required to sync with Big Calendar")
                    return@withContext AgendaSyncStatus.PERMISSION_REQUIRED
                }

                try {
                    val file = getSyncFile()

                    if (!file.exists()) {
                        // Let Big Calendar create the file so it retains MediaStore ownership
                        return@withContext AgendaSyncStatus.AWAITING_BIG_CALENDAR
                    }

                    if (file.canRead() && file.length() > 0) {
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

                    // If Viagara previously created/replaced the sync file, remove it after importing
                    // so Big Calendar can recreate it with com.mss.thebigcalendar MediaStore ownership.
                    if (isSyncFileOwnedBySelf(context, file)) {
                        Log.i(TAG, "Removing launcher-owned sync file so Big Calendar can own it")
                        file.delete()
                        File(file.parentFile, "${file.name}.tmp").takeIf { it.exists() }?.delete()
                        AgendaListWidgetProvider.notifyDataChanged(context)
                        return@withContext AgendaSyncStatus.AWAITING_BIG_CALENDAR
                    }

                    val wrote = writeSyncFileInPlaceInternal(file, notifyBigCalendar = notifyBigCalendar)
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
            if (!isBigCalendarInstalled(context)) {
                return@withContext false
            }
            syncMutex.withLock {
                val providerResult = syncViaContentProviderInternal()
                if (providerResult == true) {
                    return@withContext true
                }
                if (providerResult == false || !hasStoragePermission(context)) {
                    return@withContext false
                }
                val file = getSyncFile()
                if (!file.exists() || isSyncFileOwnedBySelf(context, file)) {
                    // Never create or replace the file from Viagara so Big Calendar keeps ownership
                    return@withContext false
                }
                writeSyncFileInPlaceInternal(file, notifyBigCalendar = notifyBigCalendar)
            }
        }

    /**
     * Synchronizes directly with Big Calendar via exported ContentProvider.
     * Returns true on success, false if provider returned an error, or null when unavailable.
     */
    private suspend fun syncViaContentProviderInternal(): Boolean? {
        return try {
            val payload = repository.exportAgendaJson()
            val args = Bundle().apply {
                putString(KEY_SYNC_JSON, payload)
            }
            val reply = context.contentResolver.call(SYNC_PROVIDER_URI, METHOD_SYNC, null, args)
                ?: return null
            if (!reply.getBoolean(KEY_SUCCESS, false)) {
                Log.w(TAG, "Big Calendar ContentProvider sync returned error: ${reply.getString("error")}")
                return false
            }
            val mergedJson = reply.getString(KEY_MERGED_JSON)
            if (!mergedJson.isNullOrBlank()) {
                repository.importAgendaJson(mergedJson)
            }
            true
        } catch (_: IllegalArgumentException) {
            // Provider authority not yet exposed (older Big Calendar build)
            null
        } catch (e: Exception) {
            Log.w(TAG, "ContentProvider sync unavailable: ${e.message}")
            null
        }
    }

    /**
     * Overwrites the existing sync file in-place without unlinking/renaming it so that
     * Big Calendar's MediaStore ownership (OWNER_PACKAGE_NAME) is preserved on Android 11+.
     */
    private suspend fun writeSyncFileInPlaceInternal(file: File, notifyBigCalendar: Boolean): Boolean {
        return try {
            val jsonPayload = repository.exportAgendaJson()
            val bytes = jsonPayload.toByteArray(Charsets.UTF_8)
            RandomAccessFile(file, "rw").use { raf ->
                raf.setLength(0L)
                raf.write(bytes)
                try {
                    raf.fd.sync()
                } catch (_: Exception) {
                }
            }

            if (notifyBigCalendar) {
                val broadcastIntent = Intent(ACTION_BIG_CALENDAR_SYNC_UPDATED).apply {
                    setPackage(BIG_CALENDAR_PKG)
                }
                context.sendBroadcast(broadcastIntent)
            }
            true
        } catch (e: Exception) {
            Log.e(TAG, "Error writing sync file in place: ${e.message}", e)
            false
        }
    }
}

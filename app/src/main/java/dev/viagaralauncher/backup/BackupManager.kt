// SPDX-License-Identifier: GPL-3.0-or-later
package dev.viagaralauncher.backup

import android.app.WallpaperManager
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.net.Uri
import android.provider.DocumentsContract
import androidx.core.content.FileProvider
import dev.viagaralauncher.BuildConfig
import dev.viagaralauncher.agenda.AgendaRepository
import dev.viagaralauncher.battery.DrainNotificationManager
import dev.viagaralauncher.data.Prefs
import dev.viagaralauncher.network.NetSpeedSettings
import dev.viagaralauncher.network.SpeedMonitorService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

object BackupManager {
    const val BACKUP_EXTENSION = ".viagarabackup"
    const val LEGACY_BACKUP_EXTENSION = ".victoriabackup"
    private const val META_ENTRY = "meta.json"
    private const val PREFS_ENTRY = "preferences.json"
    private const val WALLPAPER_ENTRY = "wallpaper.png"
    private const val AGENDA_ENTRY = "agenda.json"
    private const val EXTRA_SETTINGS_ENTRY = "extra_settings.json"
    private const val DAILY_HISTORY_ENTRY = "daily_history.json"
    private const val ANOMALY_HISTORY_ENTRY = "anomaly_history.json"

    private val autoBackupMutex = Mutex()

    fun getBackupsDir(context: Context): File {
        val dir = File(context.filesDir, "backups")
        if (!dir.exists()) dir.mkdirs()
        return dir
    }

    /**
     * Persists read and write permissions for a selected tree directory URI.
     */
    fun takePersistablePermission(context: Context, treeUri: Uri): Boolean {
        return runCatching {
            val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            context.contentResolver.takePersistableUriPermission(treeUri, flags)
            true
        }.getOrDefault(false)
    }

    /**
     * Checks whether we still hold valid persisted permissions for the directory URI.
     */
    fun hasFolderPermission(context: Context, treeUri: Uri): Boolean {
        return runCatching {
            context.contentResolver.persistedUriPermissions.any {
                it.uri == treeUri && it.isWritePermission && it.isReadPermission
            }
        }.getOrDefault(false)
    }

    /**
     * Retrieves a human-readable display name for the selected folder.
     */
    fun getFolderDisplayName(context: Context, treeUri: Uri): String {
        return runCatching {
            val docId = DocumentsContract.getTreeDocumentId(treeUri)
            val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
            context.contentResolver.query(
                docUri,
                arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME),
                null,
                null,
                null,
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                    if (idx != -1) cursor.getString(idx) else null
                } else null
            }
        }.getOrNull() ?: treeUri.lastPathSegment?.substringAfterLast(':') ?: "Pasta Selecionada"
    }

    /**
     * Extracts current wallpaper bitmap if accessible.
     */
    fun extractWallpaperBitmap(context: Context): Bitmap? {
        val wallpaperManager = WallpaperManager.getInstance(context)
        return runCatching {
            val drawable = wallpaperManager.drawable ?: wallpaperManager.peekDrawable() ?: return null
            if (drawable is BitmapDrawable && drawable.bitmap != null) {
                drawable.bitmap
            } else {
                val width = drawable.intrinsicWidth.takeIf { it > 0 } ?: 1080
                val height = drawable.intrinsicHeight.takeIf { it > 0 } ?: 1920
                val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                val canvas = Canvas(bitmap)
                drawable.setBounds(0, 0, canvas.width, canvas.height)
                drawable.draw(canvas)
                bitmap
            }
        }.getOrNull()
    }

    /**
     * Creates a full backup containing all preferences, agenda items, and optionally the wallpaper into the user-selected folder.
     */
    suspend fun createBackup(
        context: Context,
        prefs: Prefs,
        folderUriStr: String?,
        type: BackupType = BackupType.MANUAL,
        includeWallpaper: Boolean = true,
        maxKeep: Int = 5,
    ): Result<BackupItem> = withContext(Dispatchers.IO) {
        runCatching {
            if (folderUriStr.isNullOrBlank()) {
                throw IllegalStateException("Destination folder not selected")
            }
            val treeUri = Uri.parse(folderUriStr)
            val now = System.currentTimeMillis()
            val dateFormat = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US)
            val prettyFormat = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.getDefault())
            val dateStr = dateFormat.format(Date(now))
            val prettyDateStr = prettyFormat.format(Date(now))

            val prefix = if (type == BackupType.AUTOMATIC) "viagara_autobackup_" else "viagara_backup_"
            val fileName = "$prefix$dateStr$BACKUP_EXTENSION"

            val docId = DocumentsContract.getTreeDocumentId(treeUri)
            val parentDocUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
            val docUri = DocumentsContract.createDocument(
                context.contentResolver,
                parentDocUri,
                "application/octet-stream",
                fileName,
            ) ?: throw IllegalStateException("Could not create backup file in selected folder")

            // 1. Export DataStore preferences to JSON
            val preferencesJson = prefs.exportAllPreferencesJson()
            val prefCount = runCatching {
                JSONObject(preferencesJson).optJSONArray("preferences")?.length() ?: 0
            }.getOrDefault(0)

            // 2. Export Agenda activities & settings to JSON
            val agendaRepo = AgendaRepository(context)
            val agendaJson = agendaRepo.exportAgendaJson()
            val agendaCount = runCatching {
                val root = JSONObject(agendaJson)
                (root.optJSONArray("activities")?.length() ?: 0) +
                    (root.optJSONArray("completedActivities")?.length() ?: 0)
            }.getOrDefault(0)

            // 3. Export peripheral module settings (battery notification & net speed monitor)
            val extraSettingsJson = exportExtraSettingsJson(context)

            // 4. Extract wallpaper if requested
            val wallpaperBitmap = if (includeWallpaper) extractWallpaperBitmap(context) else null
            val hasWallpaper = wallpaperBitmap != null

            // 5. Build metadata
            val meta = BackupMeta(
                versionCode = BuildConfig.VERSION_CODE,
                versionName = BuildConfig.VERSION_NAME,
                timestamp = now,
                formattedDate = prettyDateStr,
                hasWallpaper = hasWallpaper,
                type = type,
                preferenceCount = prefCount,
                agendaCount = agendaCount,
            )
            val metaJson = JSONObject().apply {
                put("versionCode", meta.versionCode)
                put("versionName", meta.versionName)
                put("timestamp", meta.timestamp)
                put("formattedDate", meta.formattedDate)
                put("hasWallpaper", meta.hasWallpaper)
                put("type", meta.type.name)
                put("preferenceCount", meta.preferenceCount)
                put("agendaCount", meta.agendaCount)
            }.toString()

            // 6. Write zip archive to OutputStream
            context.contentResolver.openOutputStream(docUri)?.use { os ->
                ZipOutputStream(os).use { zos ->
                    // Entry 1: meta.json
                    zos.putNextEntry(ZipEntry(META_ENTRY))
                    zos.write(metaJson.toByteArray(Charsets.UTF_8))
                    zos.closeEntry()

                    // Entry 2: preferences.json
                    zos.putNextEntry(ZipEntry(PREFS_ENTRY))
                    zos.write(preferencesJson.toByteArray(Charsets.UTF_8))
                    zos.closeEntry()

                    // Entry 3: agenda.json
                    zos.putNextEntry(ZipEntry(AGENDA_ENTRY))
                    zos.write(agendaJson.toByteArray(Charsets.UTF_8))
                    zos.closeEntry()

                    // Entry 4: extra_settings.json
                    zos.putNextEntry(ZipEntry(EXTRA_SETTINGS_ENTRY))
                    zos.write(extraSettingsJson.toByteArray(Charsets.UTF_8))
                    zos.closeEntry()

                    // Entry 5: wallpaper.png
                    if (wallpaperBitmap != null) {
                        zos.putNextEntry(ZipEntry(WALLPAPER_ENTRY))
                        val baos = ByteArrayOutputStream()
                        wallpaperBitmap.compress(Bitmap.CompressFormat.PNG, 90, baos)
                        zos.write(baos.toByteArray())
                        zos.closeEntry()
                    }
                }
            } ?: throw IllegalStateException("Could not open output stream for created backup")

            // 7. Prune old Viagara backups in the tree folder (newest-first, never deleting this one)
            pruneOldBackupsInTree(context, treeUri, maxKeep, protectedUri = docUri)

            // 7. Query size
            val size = getDocumentSize(context, docUri)

            BackupItem(
                uri = docUri,
                displayName = fileName,
                meta = meta,
                sizeBytes = size,
                formattedSize = formatFileSize(size),
                lastModified = now,
            )
        }
    }

    /**
     * Restores preferences, agenda and wallpaper from a backup file.
     */
    suspend fun restoreBackup(
        context: Context,
        prefs: Prefs,
        backupFile: File,
    ): Result<BackupMeta> = withContext(Dispatchers.IO) {
        runCatching {
            FileInputStream(backupFile).use { fis ->
                restoreFromInputStream(context, prefs, fis)
            }
        }
    }

    /**
     * Restores preferences, agenda and wallpaper from a content URI.
     */
    suspend fun restoreBackupFromUri(
        context: Context,
        prefs: Prefs,
        uri: Uri,
    ): Result<BackupMeta> = withContext(Dispatchers.IO) {
        runCatching {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                restoreFromInputStream(context, prefs, stream)
            } ?: throw IllegalStateException("Could not open input stream from URI")
        }
    }

    private const val MAX_BACKUP_ARCHIVE_BYTES = 32L * 1024L * 1024L
    private const val MAX_ZIP_TEXT_ENTRY_BYTES = 8L * 1024L * 1024L
    private const val MAX_ZIP_WALLPAPER_BYTES = 24L * 1024L * 1024L

    private suspend fun restoreFromInputStream(
        context: Context,
        prefs: Prefs,
        inputStream: InputStream,
    ): BackupMeta {
        val bytes = dev.viagaralauncher.security.SecurityValidators.readStreamBounded(
            inputStream,
            MAX_BACKUP_ARCHIVE_BYTES,
        )
        if (bytes.size < 4) {
            throw IllegalArgumentException("Arquivo de backup vazio ou inválido")
        }

        val isZip = bytes[0] == 0x50.toByte() && bytes[1] == 0x4B.toByte() && bytes[2] == 0x03.toByte() && bytes[3] == 0x04.toByte()

        if (!isZip) {
            // Check if plain JSON (e.g. BigCalendar backup)
            val jsonText = bytes.toString(Charsets.UTF_8).trim()
            if (jsonText.startsWith("{")) {
                val rootJson = JSONObject(jsonText)
                if (rootJson.has("activities") || rootJson.has("completedActivities")) {
                    val agendaRepo = AgendaRepository(context)
                    val importedCount = agendaRepo.importAgendaJson(jsonText)
                    return BackupMeta(
                        versionCode = 1,
                        versionName = "BigCalendar",
                        timestamp = System.currentTimeMillis(),
                        formattedDate = rootJson.optString("createdAt", ""),
                        hasWallpaper = false,
                        type = BackupType.MANUAL,
                        preferenceCount = 0,
                        agendaCount = importedCount,
                    )
                }
            }
            throw IllegalArgumentException("Formato de backup não reconhecido")
        }

        var meta: BackupMeta? = null
        var preferencesJson: String? = null
        var agendaJson: String? = null
        var extraSettingsJson: String? = null
        var wallpaperBytes: ByteArray? = null

        ZipInputStream(ByteArrayInputStream(bytes)).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                when (entry.name) {
                    META_ENTRY -> {
                        val text = dev.viagaralauncher.security.SecurityValidators
                            .readStreamBounded(zis, MAX_ZIP_TEXT_ENTRY_BYTES)
                            .toString(Charsets.UTF_8)
                        val json = JSONObject(text)
                        meta = BackupMeta(
                            versionCode = json.optInt("versionCode", 1),
                            versionName = json.optString("versionName", ""),
                            timestamp = json.optLong("timestamp", 0L),
                            formattedDate = json.optString("formattedDate", ""),
                            hasWallpaper = json.optBoolean("hasWallpaper", false),
                            type = BackupType.fromName(json.optString("type")),
                            preferenceCount = json.optInt("preferenceCount", json.optInt("itemCount", 0)),
                            agendaCount = json.optInt("agendaCount", 0),
                        )
                    }
                    PREFS_ENTRY -> {
                        preferencesJson = dev.viagaralauncher.security.SecurityValidators
                            .readStreamBounded(zis, MAX_ZIP_TEXT_ENTRY_BYTES)
                            .toString(Charsets.UTF_8)
                    }
                    AGENDA_ENTRY -> {
                        agendaJson = dev.viagaralauncher.security.SecurityValidators
                            .readStreamBounded(zis, MAX_ZIP_TEXT_ENTRY_BYTES)
                            .toString(Charsets.UTF_8)
                    }
                    EXTRA_SETTINGS_ENTRY -> {
                        extraSettingsJson = dev.viagaralauncher.security.SecurityValidators
                            .readStreamBounded(zis, MAX_ZIP_TEXT_ENTRY_BYTES)
                            .toString(Charsets.UTF_8)
                    }
                    DAILY_HISTORY_ENTRY,
                    ANOMALY_HISTORY_ENTRY -> {
                        // Legacy entries ignored gracefully
                    }
                    WALLPAPER_ENTRY -> {
                        wallpaperBytes = dev.viagaralauncher.security.SecurityValidators
                            .readStreamBounded(zis, MAX_ZIP_WALLPAPER_BYTES)
                    }
                }
                zis.closeEntry()
                entry = zis.nextEntry
            }
        }

        // Apply preferences
        var prefCount = 0
        if (preferencesJson != null) {
            prefCount = prefs.importPreferencesJson(preferencesJson)
        } else {
            throw IllegalArgumentException("No preferences.json found in backup archive")
        }

        // Apply peripheral module settings (network speed & battery monitor) if present
        if (extraSettingsJson != null) {
            importExtraSettingsJson(context, extraSettingsJson)
        }

        // Replace agenda state cleanly from snapshot, restoring recurring series, alerts & settings
        var importedAgendaCount = 0
        if (agendaJson != null) {
            val agendaRepo = AgendaRepository(context)
            importedAgendaCount = agendaRepo.restoreAgendaSnapshotJson(agendaJson)
        }

        if (meta != null) {
            meta = meta.copy(preferenceCount = prefCount, agendaCount = importedAgendaCount)
        }

        // Apply wallpaper if present
        if (wallpaperBytes != null) {
            runCatching {
                val bitmap = BitmapFactory.decodeByteArray(wallpaperBytes, 0, wallpaperBytes.size)
                if (bitmap != null) {
                    val wallpaperManager = WallpaperManager.getInstance(context)
                    wallpaperManager.setBitmap(bitmap)
                }
            }
        }

        return meta ?: BackupMeta(
            versionCode = BuildConfig.VERSION_CODE,
            versionName = BuildConfig.VERSION_NAME,
            timestamp = System.currentTimeMillis(),
            formattedDate = "",
            hasWallpaper = wallpaperBytes != null,
            type = BackupType.MANUAL,
            preferenceCount = prefCount,
            agendaCount = importedAgendaCount,
        )
    }

    /**
     * Lists backup files. If folderUriStr is provided and valid, lists from that SAF tree folder.
     */
    fun listBackups(context: Context, folderUriStr: String?): List<BackupItem> {
        if (folderUriStr.isNullOrBlank()) return emptyList()

        val treeUri = runCatching { Uri.parse(folderUriStr) }.getOrNull() ?: return emptyList()
        val list = listBackupsInTree(context, treeUri)

        return list.sortedByDescending { it.meta?.timestamp ?: it.lastModified }
    }

    /**
     * Lists backups in a SAF tree directory.
     */
    private fun listBackupsInTree(context: Context, treeUri: Uri): List<BackupItem> {
        val list = mutableListOf<BackupItem>()
        runCatching {
            val docId = DocumentsContract.getTreeDocumentId(treeUri)
            val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, docId)
            context.contentResolver.query(
                childrenUri,
                arrayOf(
                    DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                    DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                    DocumentsContract.Document.COLUMN_SIZE,
                    DocumentsContract.Document.COLUMN_LAST_MODIFIED,
                ),
                null,
                null,
                null,
            )?.use { cursor ->
                val idCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                val nameCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                val sizeCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_SIZE)
                val modCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_LAST_MODIFIED)

                while (cursor.moveToNext()) {
                    val name = cursor.getString(nameCol) ?: continue
                    if (name.endsWith(BACKUP_EXTENSION) || name.endsWith(LEGACY_BACKUP_EXTENSION) || name.endsWith(".zip") || name.endsWith(".json")) {
                        val childDocId = cursor.getString(idCol)
                        val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, childDocId)
                        val size = if (sizeCol != -1) cursor.getLong(sizeCol) else 0L
                        val mod = if (modCol != -1) cursor.getLong(modCol) else 0L
                        val meta = readMetaFromUri(context, docUri)
                        list.add(
                            BackupItem(
                                uri = docUri,
                                displayName = name,
                                meta = meta,
                                sizeBytes = size,
                                formattedSize = formatFileSize(size),
                                lastModified = meta?.timestamp ?: mod,
                            )
                        )
                    }
                }
            }
        }
        return list.sortedByDescending { it.meta?.timestamp ?: it.lastModified }
    }

    /**
     * Reads metadata without buffering full wallpaper/media entries into memory.
     */
    fun readMetaFromUri(context: Context, uri: Uri): BackupMeta? {
        return runCatching {
            context.contentResolver.openInputStream(uri)?.use { rawStream ->
                val bis = BufferedInputStream(rawStream, 8192)
                bis.mark(8)
                val header = ByteArray(4)
                val read = bis.read(header)
                bis.reset()

                if (read == 4 &&
                    header[0] == 0x50.toByte() &&
                    header[1] == 0x4B.toByte() &&
                    header[2] == 0x03.toByte() &&
                    header[3] == 0x04.toByte()
                ) {
                    ZipInputStream(bis).use { zis ->
                        var entry = zis.nextEntry
                        while (entry != null) {
                            if (entry.name == META_ENTRY) {
                                val text = dev.viagaralauncher.security.SecurityValidators
                                    .readStreamBounded(zis, MAX_ZIP_TEXT_ENTRY_BYTES)
                                    .toString(Charsets.UTF_8)
                                val json = JSONObject(text)
                                return BackupMeta(
                                    versionCode = json.optInt("versionCode", 1),
                                    versionName = json.optString("versionName", ""),
                                    timestamp = json.optLong("timestamp", 0L),
                                    formattedDate = json.optString("formattedDate", ""),
                                    hasWallpaper = json.optBoolean("hasWallpaper", false),
                                    type = BackupType.fromName(json.optString("type")),
                                    preferenceCount = json.optInt("preferenceCount", json.optInt("itemCount", 0)),
                                    agendaCount = json.optInt("agendaCount", 0),
                                )
                            }
                            zis.closeEntry()
                            entry = zis.nextEntry
                        }
                    }
                } else {
                    val jsonText = dev.viagaralauncher.security.SecurityValidators
                        .readStreamBounded(bis, MAX_ZIP_TEXT_ENTRY_BYTES)
                        .toString(Charsets.UTF_8)
                        .trim()
                    if (jsonText.startsWith("{")) {
                        val rootJson = JSONObject(jsonText)
                        if (rootJson.has("activities") || rootJson.has("completedActivities")) {
                            val activeCount = rootJson.optJSONArray("activities")?.length() ?: 0
                            val compCount = rootJson.optJSONArray("completedActivities")?.length() ?: 0
                            return BackupMeta(
                                versionCode = 1,
                                versionName = "BigCalendar",
                                timestamp = System.currentTimeMillis(),
                                formattedDate = rootJson.optString("createdAt", ""),
                                hasWallpaper = false,
                                type = BackupType.MANUAL,
                                preferenceCount = 0,
                                agendaCount = activeCount + compCount,
                            )
                        }
                    }
                }
            }
            null
        }.getOrNull()
    }

    /**
     * Deletes a backup item.
     */
    fun deleteBackup(context: Context, item: BackupItem): Boolean {
        return runCatching {
            DocumentsContract.deleteDocument(context.contentResolver, item.uri)
        }.getOrElse {
            if (item.file != null) item.file.delete() else false
        }
    }

    /**
     * Shares a backup item via Android system share sheet.
     */
    fun shareBackup(context: Context, item: BackupItem) {
        runCatching {
            val intent = Intent(Intent.ACTION_SEND).apply {
                type = "application/zip"
                putExtra(Intent.EXTRA_STREAM, item.uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(Intent.createChooser(intent, item.displayName).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
    }

    internal data class PruneCandidate(
        val id: String,
        val displayName: String,
        val timestamp: Long,
        val isViagaraArchive: Boolean,
    )

    internal fun selectPruneIds(
        candidates: List<PruneCandidate>,
        maxKeep: Int,
        protectedId: String? = null,
    ): List<String> {
        if (maxKeep <= 0) return emptyList()
        val eligible = candidates
            .filter { it.isViagaraArchive }
            .sortedByDescending { it.timestamp }
        if (eligible.size <= maxKeep) return emptyList()
        return eligible
            .drop(maxKeep)
            .filter { it.id != protectedId }
            .map { it.id }
    }

    /**
     * Enforces the maximum retention limit of Viagara backup archives in a tree folder,
     * keeping the [maxKeep] newest archives and leaving unrelated JSON/files untouched.
     */
    private fun pruneOldBackupsInTree(
        context: Context,
        treeUri: Uri,
        maxKeep: Int,
        protectedUri: Uri? = null,
    ) {
        if (maxKeep <= 0) return
        runCatching {
            val backups = listBackupsInTree(context, treeUri)
            val protectedStr = protectedUri?.toString()
            val candidates = backups.map { item ->
                val isArchive = item.displayName.endsWith(BACKUP_EXTENSION) ||
                    item.displayName.endsWith(LEGACY_BACKUP_EXTENSION) ||
                    (item.displayName.endsWith(".zip") && item.meta != null)
                PruneCandidate(
                    id = item.uri.toString(),
                    displayName = item.displayName,
                    timestamp = item.meta?.timestamp ?: item.lastModified,
                    isViagaraArchive = isArchive,
                )
            }
            val idsToDelete = selectPruneIds(candidates, maxKeep, protectedStr).toSet()
            backups.filter { it.uri.toString() in idsToDelete }.forEach { item ->
                runCatching {
                    DocumentsContract.deleteDocument(context.contentResolver, item.uri)
                }
            }
        }
    }

    internal fun exportExtraSettingsJson(context: Context): String {
        val root = JSONObject()
        root.put("net_speed", exportSharedPrefsMap(context, "net_speed_indicator_prefs"))
        root.put("battery_prefs", exportSharedPrefsMap(context, "battery_prefs"))
        return root.toString()
    }

    internal fun importExtraSettingsJson(context: Context, jsonStr: String) {
        val root = runCatching { JSONObject(jsonStr) }.getOrNull() ?: return
        root.optJSONObject("net_speed")?.let {
            importSharedPrefsMap(context, "net_speed_indicator_prefs", it)
        }
        root.optJSONObject("battery_prefs")?.let {
            importSharedPrefsMap(context, "battery_prefs", it)
        }

        // Reconcile long-running helper services with the restored settings
        if (NetSpeedSettings(context).isEnabled) {
            SpeedMonitorService.start(context)
        } else {
            SpeedMonitorService.stop(context)
        }

        val batteryNotifEnabled = DrainNotificationManager.isNotificationEnabled(context)
        val drainManager = DrainNotificationManager.getInstance(context)
        if (batteryNotifEnabled) {
            drainManager.startNotification()
        } else {
            drainManager.stopNotification()
        }
    }

    private fun exportSharedPrefsMap(context: Context, prefsName: String): JSONObject {
        val sp = context.getSharedPreferences(prefsName, Context.MODE_PRIVATE)
        val out = JSONObject()
        for ((k, v) in sp.all) {
            val entry = JSONObject()
            when (v) {
                is Boolean -> {
                    entry.put("type", "BOOLEAN")
                    entry.put("value", v)
                }
                is Int -> {
                    entry.put("type", "INT")
                    entry.put("value", v)
                }
                is Long -> {
                    entry.put("type", "LONG")
                    entry.put("value", v)
                }
                is Float -> {
                    entry.put("type", "FLOAT")
                    entry.put("value", v.toDouble())
                }
                is String -> {
                    entry.put("type", "STRING")
                    entry.put("value", v)
                }
                is Set<*> -> {
                    entry.put("type", "STRING_SET")
                    val arr = JSONArray()
                    v.forEach { if (it is String) arr.put(it) }
                    entry.put("value", arr)
                }
                else -> continue
            }
            out.put(k, entry)
        }
        return out
    }

    private fun importSharedPrefsMap(context: Context, prefsName: String, json: JSONObject) {
        val editor = context.getSharedPreferences(prefsName, Context.MODE_PRIVATE).edit()
        val keys = json.keys()
        while (keys.hasNext()) {
            val k = keys.next()
            val entry = json.optJSONObject(k) ?: continue
            when (entry.optString("type")) {
                "BOOLEAN" -> editor.putBoolean(k, entry.optBoolean("value"))
                "INT" -> editor.putInt(k, entry.optInt("value"))
                "LONG" -> editor.putLong(k, entry.optLong("value"))
                "FLOAT" -> editor.putFloat(k, entry.optDouble("value").toFloat())
                "STRING" -> editor.putString(k, entry.optString("value"))
                "STRING_SET" -> {
                    val arr = entry.optJSONArray("value")
                    if (arr != null) {
                        val set = mutableSetOf<String>()
                        for (i in 0 until arr.length()) {
                            set.add(arr.optString(i))
                        }
                        editor.putStringSet(k, set)
                    }
                }
            }
        }
        editor.apply()
    }

    private fun getDocumentSize(context: Context, docUri: Uri): Long {
        return runCatching {
            context.contentResolver.query(
                docUri,
                arrayOf(DocumentsContract.Document.COLUMN_SIZE),
                null,
                null,
                null,
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_SIZE)
                    if (idx != -1) cursor.getLong(idx) else 0L
                } else 0L
            } ?: 0L
        }.getOrDefault(0L)
    }

    /**
     * Checks if an automatic backup is due and runs it if enabled and destination folder is set.
     * Protected by [autoBackupMutex] so concurrent triggers never create duplicate backups.
     */
    suspend fun checkAndRunAutoBackup(context: Context, prefs: Prefs) = withContext(Dispatchers.IO) {
        autoBackupMutex.withLock {
            runCatching {
                val enabled = prefs.autoBackupEnabled.first()
                if (!enabled) return@runCatching

                val folderUriStr = prefs.backupFolderUri.first()
                if (folderUriStr.isNullOrBlank()) return@runCatching

                val treeUri = Uri.parse(folderUriStr)
                if (!hasFolderPermission(context, treeUri)) return@runCatching

                val freq = prefs.autoBackupFrequency.first()
                val lastTime = prefs.lastAutoBackupTimestamp.first()
                val intervalMillis = freq.days * 24L * 60L * 60L * 1000L
                val now = System.currentTimeMillis()

                if (now - lastTime >= intervalMillis) {
                    val includeWallpaper = prefs.backupIncludeWallpaper.first()
                    val maxKeep = prefs.backupMaxKeep.first()
                    val result = createBackup(
                        context = context,
                        prefs = prefs,
                        folderUriStr = folderUriStr,
                        type = BackupType.AUTOMATIC,
                        includeWallpaper = includeWallpaper,
                        maxKeep = maxKeep,
                    )
                    if (result.isSuccess) {
                        prefs.setLastAutoBackupTimestamp(now)
                    }
                }
            }
        }
    }

    fun formatFileSize(bytes: Long): String {
        return when {
            bytes < 1024 -> "$bytes B"
            bytes < 1024 * 1024 -> String.format(Locale.US, "%.1f KB", bytes / 1024f)
            else -> String.format(Locale.US, "%.1f MB", bytes / (1024f * 1024f))
        }
    }
}

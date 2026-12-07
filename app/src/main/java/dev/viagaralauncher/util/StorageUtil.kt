// SPDX-License-Identifier: GPL-3.0-or-later
package dev.viagaralauncher.util

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import kotlin.math.log10
import kotlin.math.pow

data class StorageStats(
    val cacheSizeBytes: Long,
    val totalSizeBytes: Long,
) {
    val formattedCacheSize: String get() = StorageUtil.formatFileSize(cacheSizeBytes)
    val formattedTotalSize: String get() = StorageUtil.formatFileSize(totalSizeBytes)
}

object StorageUtil {

    fun calculateDirSize(dir: File?): Long {
        if (dir == null || !dir.exists()) return 0L
        var size = 0L
        val files = dir.listFiles() ?: return 0L
        for (file in files) {
            size += if (file.isDirectory) calculateDirSize(file) else file.length()
        }
        return size
    }

    suspend fun getStorageStats(context: Context): StorageStats = withContext(Dispatchers.IO) {
        val wallpaperCacheDir = File(context.cacheDir, "wallpaper_cache")
        val cacheSize = calculateDirSize(wallpaperCacheDir) + calculateDirSize(context.externalCacheDir)
        val totalCache = calculateDirSize(context.cacheDir) + calculateDirSize(context.externalCacheDir)
        val filesSize = calculateDirSize(context.filesDir)
        StorageStats(
            cacheSizeBytes = cacheSize,
            totalSizeBytes = totalCache + filesSize,
        )
    }

    suspend fun clearWallpaperCache(context: Context): Boolean = withContext(Dispatchers.IO) {
        var success = true
        fun deleteRecursively(dir: File?): Boolean {
            if (dir == null || !dir.exists()) return true
            val files = dir.listFiles() ?: return true
            for (file in files) {
                val ok = if (file.isDirectory) deleteRecursively(file) else file.delete()
                if (!ok) success = false
            }
            return success
        }
        deleteRecursively(File(context.cacheDir, "wallpaper_cache"))
        deleteRecursively(context.externalCacheDir)
        success
    }

    fun formatFileSize(bytes: Long): String {
        if (bytes <= 0L) return "0 B"
        val units = arrayOf("B", "KB", "MB", "GB")
        val digitGroups = (log10(bytes.toDouble()) / log10(1024.0)).toInt().coerceIn(0, units.size - 1)
        val value = bytes / 1024.0.pow(digitGroups.toDouble())
        return if (digitGroups == 0) {
            "$bytes B"
        } else {
            String.format(Locale.getDefault(), "%.1f %s", value, units[digitGroups])
        }
    }
}

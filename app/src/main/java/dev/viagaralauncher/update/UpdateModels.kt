// SPDX-License-Identifier: GPL-3.0-or-later
package dev.viagaralauncher.update

import android.net.Uri
import dev.viagaralauncher.BuildConfig

sealed class DownloadStatus {
    object Idle : DownloadStatus()
    data class Downloading(val progressPercent: Int) : DownloadStatus()
    data class Finished(val fileUri: Uri?) : DownloadStatus()
    object InstallingRoot : DownloadStatus()
    data class Failed(val error: String) : DownloadStatus()
}

data class UpdateInfo(
    val hasUpdate: Boolean,
    val tagName: String,
    val releaseName: String,
    val commitSha: String?,
    val versionName: String? = null,
    val changelog: String,
    val apkDownloadUrl: String,
    val apkSize: Long,
    val publishedAtMs: Long,
) {
    val displayVersion: String
        get() {
            val v = versionName?.trim()
            return when {
                !v.isNullOrBlank() -> if (v.startsWith("v", ignoreCase = true)) v else "v$v"
                tagName.isNotBlank() && !tagName.equals("latest", ignoreCase = true) -> {
                    if (tagName.startsWith("v", ignoreCase = true)) tagName else "v$tagName"
                }
                else -> "v${BuildConfig.VERSION_NAME}"
            }
        }
}

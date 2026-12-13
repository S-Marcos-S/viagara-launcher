// SPDX-License-Identifier: GPL-3.0-or-later
package dev.viagaralauncher.update

import android.content.Context
import android.net.Uri
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * No-op self-updater stub for the F-Droid flavor.
 * Updates for F-Droid builds are handled exclusively by the F-Droid client.
 */
object UpdateManager {
    const val ACTION_OPEN_UPDATE_CHANGELOG = "dev.viagaralauncher.action.OPEN_UPDATE_CHANGELOG"
    const val EXTRA_OPEN_UPDATE = "dev.viagaralauncher.extra.OPEN_UPDATE"

    private val _updateAvailable = MutableStateFlow<UpdateInfo?>(null)
    val updateAvailable: StateFlow<UpdateInfo?> = _updateAvailable.asStateFlow()

    private val _downloadStatus = MutableStateFlow<DownloadStatus>(DownloadStatus.Idle)
    val downloadStatus: StateFlow<DownloadStatus> = _downloadStatus.asStateFlow()

    private val _showChangelogRequested = MutableStateFlow(false)
    val showChangelogRequested: StateFlow<Boolean> = _showChangelogRequested.asStateFlow()

    fun init(context: Context) = Unit

    fun requestShowUpdateChangelog() = Unit

    fun dismissChangelogRequest() = Unit

    fun dismissCurrentUpdate() = Unit

    fun isUpdateDismissed(info: UpdateInfo): Boolean = true

    fun resetDismissed() = Unit

    fun maybeNotifyUpdateAvailable(context: Context, update: UpdateInfo) = Unit

    fun showUpdateNotification(context: Context, update: UpdateInfo) = Unit

    fun cancelUpdateNotification(context: Context) = Unit

    fun checkForUpdates(coroutineScope: CoroutineScope, force: Boolean = false, context: Context? = null) = Unit

    fun startDownload(
        context: Context,
        update: UpdateInfo,
        autoInstallWithRoot: Boolean = false,
    ) = Unit

    fun promptInstall(context: Context, uri: Uri) = Unit

    fun installUpdate(context: Context, uri: Uri, useRoot: Boolean = false) = Unit

    fun installViaRoot(context: Context, uri: Uri) = Unit

    fun cleanupDownloadedApk(context: Context, force: Boolean = false) = Unit
}

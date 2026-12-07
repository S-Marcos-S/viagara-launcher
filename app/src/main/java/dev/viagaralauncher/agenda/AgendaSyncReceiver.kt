// SPDX-License-Identifier: GPL-3.0-or-later
package dev.viagaralauncher.agenda

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import dev.viagaralauncher.widget.AgendaListWidgetProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Receives sync notifications broadcast by Big Calendar when its local data changes.
 */
class AgendaSyncReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != AgendaSyncService.ACTION_LAUNCHER_SYNC_UPDATED) return

        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                AgendaSyncService(context).syncWithLocalFileWithStatus(notifyBigCalendar = false)
                AgendaListWidgetProvider.notifyDataChanged(context)
            } catch (e: Exception) {
                Log.e("AgendaSyncReceiver", "Failed to process Big Calendar sync broadcast", e)
            } finally {
                pendingResult.finish()
            }
        }
    }
}

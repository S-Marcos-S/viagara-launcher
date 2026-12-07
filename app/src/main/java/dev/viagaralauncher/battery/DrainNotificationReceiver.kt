// SPDX-License-Identifier: GPL-3.0-or-later
package dev.viagaralauncher.battery

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import dev.viagaralauncher.network.NetSpeedSettings
import dev.viagaralauncher.network.SpeedMonitorService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Receiver for protected system battery/boot broadcasts.
 */
class DrainNotificationReceiver : BroadcastReceiver() {
    companion object {
        const val ACTION_RESET = "dev.viagaralauncher.battery.ACTION_RESET"
    }

    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_POWER_CONNECTED -> {
                val tracker = AdvancedDrainTracker.getInstance(context)
                tracker.onPowerConnected()
            }
            Intent.ACTION_POWER_DISCONNECTED -> {
                val tracker = AdvancedDrainTracker.getInstance(context)
                tracker.onPowerDisconnected()
                DrainNotificationManager.getInstance(context).updateNow()
            }
            Intent.ACTION_BOOT_COMPLETED -> {
                val pendingResult = goAsync()
                CoroutineScope(SupervisorJob() + Dispatchers.Default).launch {
                    try {
                        val tracker = AdvancedDrainTracker.getInstance(context)
                        val prefs = context.getSharedPreferences("battery_prefs", Context.MODE_PRIVATE)
                        val resetOnReboot = prefs.getBoolean("auto_reset_reboot_enabled", true)
                        if (resetOnReboot) {
                            tracker.clearSavedSession()
                            tracker.resetSession()
                        } else {
                            tracker.restoreSession()
                        }
                        DrainNotificationManager.getInstance(context).updateNow()
                        if (NetSpeedSettings(context).isEnabled) {
                            SpeedMonitorService.start(context)
                        }
                    } finally {
                        pendingResult.finish()
                    }
                }
            }
        }
    }
}

/**
 * Non-exported receiver dedicated to internal notification action PendingIntents.
 */
class DrainActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != DrainNotificationReceiver.ACTION_RESET) return
        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.Default).launch {
            try {
                val tracker = AdvancedDrainTracker.getInstance(context)
                tracker.resetSession()
                DrainNotificationManager.getInstance(context).updateNow()
            } finally {
                pendingResult.finish()
            }
        }
    }
}

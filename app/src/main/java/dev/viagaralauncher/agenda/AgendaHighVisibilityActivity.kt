// SPDX-License-Identifier: GPL-3.0-or-later
package dev.viagaralauncher.agenda

import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Alarm
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp

/**
 * Full-screen urgent reminder activity triggered for HIGH visibility agenda items.
 * Completion and snooze actions operate strictly on the exact [EXTRA_ACTIVITY_ID] instance.
 */
class AgendaHighVisibilityActivity : ComponentActivity() {

    companion object {
        const val EXTRA_ACTIVITY_DESCRIPTION = "activity_description"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                    WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
            )
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        val activityId = intent.getStringExtra(AgendaNotificationService.EXTRA_ACTIVITY_ID) ?: ""
        val title = intent.getStringExtra(AgendaNotificationService.EXTRA_ACTIVITY_TITLE) ?: "Lembrete"
        val date = intent.getStringExtra(AgendaNotificationService.EXTRA_ACTIVITY_DATE) ?: ""
        val time = intent.getStringExtra(AgendaNotificationService.EXTRA_ACTIVITY_TIME) ?: ""
        val description = intent.getStringExtra(EXTRA_ACTIVITY_DESCRIPTION) ?: ""

        setContent {
            MaterialTheme {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(MaterialTheme.colorScheme.scrim.copy(alpha = 0.90f))
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = MaterialTheme.colorScheme.surface,
                        tonalElevation = 6.dp,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                imageVector = Icons.Default.Alarm,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.error,
                                modifier = Modifier.size(44.dp)
                            )
                            Spacer(modifier = Modifier.height(14.dp))
                            Text(
                                text = title,
                                style = MaterialTheme.typography.headlineSmall,
                                fontWeight = FontWeight.Bold,
                                textAlign = TextAlign.Center,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            val scheduleText = buildString {
                                if (date.isNotBlank()) append(date)
                                if (time.isNotBlank()) {
                                    if (isNotEmpty()) append(" · ")
                                    append(time)
                                }
                            }
                            if (scheduleText.isNotBlank()) {
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = scheduleText,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            if (description.isNotBlank()) {
                                Spacer(modifier = Modifier.height(12.dp))
                                Text(
                                    text = description,
                                    style = MaterialTheme.typography.bodyMedium,
                                    textAlign = TextAlign.Center,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(modifier = Modifier.height(24.dp))

                            Button(
                                onClick = {
                                    if (activityId.isNotBlank()) {
                                        sendBroadcast(
                                            Intent(this@AgendaHighVisibilityActivity, AgendaActionReceiver::class.java).apply {
                                                action = AgendaNotificationService.ACTION_DISMISS
                                                putExtra(AgendaNotificationService.EXTRA_ACTIVITY_ID, activityId)
                                            }
                                        )
                                        (getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager)
                                            .cancel(activityId.hashCode())
                                    }
                                    finish()
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp),
                                shape = RoundedCornerShape(12.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary)
                            ) {
                                Icon(Icons.Default.Check, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.size(8.dp))
                                Text("Concluir", fontWeight = FontWeight.Bold)
                            }

                            Spacer(modifier = Modifier.height(10.dp))

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = {
                                        snoozeAndFinish(activityId, 5)
                                    },
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Text("Adiar 5m")
                                }
                                OutlinedButton(
                                    onClick = {
                                        snoozeAndFinish(activityId, 30)
                                    },
                                    modifier = Modifier.weight(1f),
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Text("Adiar 30m")
                                }
                            }

                            Spacer(modifier = Modifier.height(6.dp))
                            TextButton(onClick = { finish() }) {
                                Text("Fechar")
                            }
                        }
                    }
                }
            }
        }
    }

    private fun snoozeAndFinish(activityId: String, minutes: Int) {
        if (activityId.isNotBlank()) {
            sendBroadcast(
                Intent(this, AgendaActionReceiver::class.java).apply {
                    action = AgendaNotificationService.ACTION_SNOOZE
                    putExtra(AgendaNotificationService.EXTRA_ACTIVITY_ID, activityId)
                    putExtra("snooze_minutes", minutes)
                }
            )
            (getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager)
                .cancel(activityId.hashCode())
        }
        finish()
    }
}

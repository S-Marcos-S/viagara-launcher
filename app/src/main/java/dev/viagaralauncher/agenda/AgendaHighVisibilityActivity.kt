// SPDX-License-Identifier: GPL-3.0-or-later
package dev.viagaralauncher.agenda

import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.graphics.Color as AndroidColor
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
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
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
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
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import dev.viagaralauncher.ViagaraApp
import dev.viagaralauncher.data.AppFont
import dev.viagaralauncher.data.Prefs
import dev.viagaralauncher.ui.theme.LocalGlassThemeActive
import dev.viagaralauncher.ui.theme.ViagaraTheme
import dev.viagaralauncher.ui.theme.dynamicBorderColor
import dev.viagaralauncher.ui.theme.glass.GlassDialogContainer
import dev.viagaralauncher.ui.theme.glass.WallpaperGlassProvider
import dev.viagaralauncher.ui.theme.toFontFamily

/**
 * Full-screen urgent reminder activity triggered for HIGH visibility agenda items.
 * Completion and snooze actions operate strictly on the exact [EXTRA_ACTIVITY_ID] instance.
 */
class AgendaHighVisibilityActivity : ComponentActivity() {

    companion object {
        const val EXTRA_ACTIVITY_DESCRIPTION = "activity_description"
    }

    private var activeIntent by mutableStateOf<Intent?>(null)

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

        // Extend edge-to-edge behind status bar, display cutout, and navigation bar so no transparent strip remains.
        WindowCompat.setDecorFitsSystemWindows(window, false)
        @Suppress("DEPRECATION")
        window.statusBarColor = AndroidColor.TRANSPARENT
        @Suppress("DEPRECATION")
        window.navigationBarColor = AndroidColor.TRANSPARENT
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val lp = window.attributes
            lp.layoutInDisplayCutoutMode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            } else {
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            }
            window.attributes = lp
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isStatusBarContrastEnforced = false
            window.isNavigationBarContrastEnforced = false
        }

        activeIntent = intent
        val prefs = (application as? ViagaraApp)?.prefs

        setContent {
            val resolvedPrefs = prefs ?: remember { Prefs(this@AgendaHighVisibilityActivity) }
            val font by resolvedPrefs.font.collectAsState(initial = AppFont.SYSTEM)
            val activeThemeId by resolvedPrefs.activeThemeId.collectAsState(initial = "system_dynamic")
            val systemDark = isSystemInDarkTheme()

            val currentIntent = activeIntent ?: intent
            val activityId = currentIntent.getStringExtra(AgendaNotificationService.EXTRA_ACTIVITY_ID) ?: ""
            val title = currentIntent.getStringExtra(AgendaNotificationService.EXTRA_ACTIVITY_TITLE) ?: "Lembrete"
            val date = currentIntent.getStringExtra(AgendaNotificationService.EXTRA_ACTIVITY_DATE) ?: ""
            val time = currentIntent.getStringExtra(AgendaNotificationService.EXTRA_ACTIVITY_TIME) ?: ""
            val description = currentIntent.getStringExtra(EXTRA_ACTIVITY_DESCRIPTION) ?: ""

            ViagaraTheme(font = font, activeThemeId = activeThemeId) {
                val colorScheme = MaterialTheme.colorScheme
                val isGlassActive = LocalGlassThemeActive.current
                val isLightAppearance = when (activeThemeId) {
                    "light_clean" -> true
                    "oled_black", "dark_modern" -> false
                    else -> !systemDark
                }

                SideEffect {
                    val controller = WindowCompat.getInsetsController(window, window.decorView)
                    controller.isAppearanceLightStatusBars = isLightAppearance
                    controller.isAppearanceLightNavigationBars = isLightAppearance
                }

                val backdropColor = when {
                    activeThemeId == "oled_black" -> Color.Black.copy(alpha = 0.94f)
                    isGlassActive -> {
                        if (systemDark) {
                            lerp(Color.Black, colorScheme.primary, 0.08f).copy(alpha = 0.72f)
                        } else {
                            lerp(colorScheme.surface, colorScheme.primary, 0.10f).copy(alpha = 0.62f)
                        }
                    }
                    isLightAppearance -> {
                        lerp(colorScheme.surfaceContainerLowest, colorScheme.primary, 0.06f).copy(alpha = 0.92f)
                    }
                    else -> {
                        lerp(colorScheme.surfaceContainerLowest, colorScheme.primary, 0.08f).copy(alpha = 0.93f)
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(backdropColor)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .systemBarsPadding()
                            .padding(24.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        GlassDialogContainer(
                            modifier = Modifier
                                .fillMaxWidth()
                                .widthIn(max = 460.dp),
                            cornerRadiusDp = 28.dp
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .verticalScroll(rememberScrollState())
                                    .padding(24.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(64.dp)
                                        .clip(CircleShape)
                                        .background(colorScheme.errorContainer.copy(alpha = 0.85f)),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Alarm,
                                        contentDescription = null,
                                        tint = colorScheme.onErrorContainer,
                                        modifier = Modifier.size(34.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.height(16.dp))
                                Text(
                                    text = title,
                                    style = MaterialTheme.typography.headlineSmall.copy(
                                        fontFamily = font.toFontFamily()
                                    ),
                                    fontWeight = FontWeight.Bold,
                                    textAlign = TextAlign.Center,
                                    color = colorScheme.onSurface
                                )
                                val scheduleText = buildString {
                                    if (date.isNotBlank()) append(date)
                                    if (time.isNotBlank()) {
                                        if (isNotEmpty()) append(" · ")
                                        append(time)
                                    }
                                }
                                if (scheduleText.isNotBlank()) {
                                    Spacer(modifier = Modifier.height(10.dp))
                                    Surface(
                                        shape = RoundedCornerShape(999.dp),
                                        color = colorScheme.primaryContainer.copy(alpha = 0.45f),
                                        border = BorderStroke(1.dp, dynamicBorderColor(alpha = 0.25f))
                                    ) {
                                        Text(
                                            text = scheduleText,
                                            style = MaterialTheme.typography.labelLarge,
                                            color = colorScheme.primary,
                                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                                        )
                                    }
                                }
                                if (description.isNotBlank()) {
                                    Spacer(modifier = Modifier.height(14.dp))
                                    Text(
                                        text = description,
                                        style = MaterialTheme.typography.bodyLarge,
                                        textAlign = TextAlign.Center,
                                        color = colorScheme.onSurfaceVariant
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
                                    shape = RoundedCornerShape(14.dp),
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = colorScheme.primary,
                                        contentColor = colorScheme.onPrimary
                                    )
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
                                        shape = RoundedCornerShape(12.dp),
                                        border = BorderStroke(1.dp, dynamicBorderColor(alpha = 0.45f)),
                                        colors = ButtonDefaults.outlinedButtonColors(
                                            contentColor = colorScheme.onSurface
                                        )
                                    ) {
                                        Text("Adiar 5m")
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            snoozeAndFinish(activityId, 30)
                                        },
                                        modifier = Modifier.weight(1f),
                                        shape = RoundedCornerShape(12.dp),
                                        border = BorderStroke(1.dp, dynamicBorderColor(alpha = 0.45f)),
                                        colors = ButtonDefaults.outlinedButtonColors(
                                            contentColor = colorScheme.onSurface
                                        )
                                    ) {
                                        Text("Adiar 30m")
                                    }
                                }

                                Spacer(modifier = Modifier.height(6.dp))
                                TextButton(
                                    onClick = { finish() },
                                    colors = ButtonDefaults.textButtonColors(
                                        contentColor = colorScheme.onSurfaceVariant
                                    )
                                ) {
                                    Text("Fechar")
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        activeIntent = intent
    }

    override fun onResume() {
        super.onResume()
        WallpaperGlassProvider.refreshWallpaper(this)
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

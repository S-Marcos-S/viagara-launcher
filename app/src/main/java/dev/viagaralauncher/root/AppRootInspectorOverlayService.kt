// SPDX-License-Identifier: GPL-3.0-or-later
package dev.viagaralauncher.root

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.PixelFormat
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.ViewConfiguration
import android.view.WindowManager
import android.widget.FrameLayout
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.app.NotificationCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import dev.viagaralauncher.MainActivity
import dev.viagaralauncher.R
import dev.viagaralauncher.ViagaraApp
import dev.viagaralauncher.data.AppFont
import dev.viagaralauncher.data.AppInfo
import dev.viagaralauncher.data.IconShape
import dev.viagaralauncher.data.IconThemeRepository
import dev.viagaralauncher.data.ThemedIconStyle
import dev.viagaralauncher.network.SpeedMonitorService
import dev.viagaralauncher.ui.applist.AppRootInspectorPanelContent
import dev.viagaralauncher.ui.common.AppIcon
import dev.viagaralauncher.ui.common.IconConfig
import dev.viagaralauncher.ui.common.LocalIconConfig
import dev.viagaralauncher.ui.theme.ViagaraTheme
import dev.viagaralauncher.ui.theme.dynamicSurfaceColor
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import java.util.Locale
import kotlin.math.hypot
import kotlin.math.roundToInt

/**
 * Floating system-wide overlay service for the Root App Inspector.
 * Supports collapsing into a draggable floating bubble and expanding back into the full
 * monitoring panel on top of any other app.
 */
class AppRootInspectorOverlayService :
    Service(),
    LifecycleOwner,
    ViewModelStoreOwner,
    SavedStateRegistryOwner {

    companion object {
        private const val CHANNEL_ID = "root_inspector_overlay_channel"
        private const val NOTIFICATION_ID = 2150

        private const val ACTION_START = "dev.viagaralauncher.root.ACTION_START_INSPECTOR_OVERLAY"
        private const val ACTION_STOP = "dev.viagaralauncher.root.ACTION_STOP_INSPECTOR_OVERLAY"
        private const val ACTION_TOGGLE = "dev.viagaralauncher.root.ACTION_TOGGLE_INSPECTOR_OVERLAY"

        private const val EXTRA_COMPONENT = "extra_component"
        private const val EXTRA_PACKAGE = "extra_package"
        private const val EXTRA_DISPLAY_NAME = "extra_display_name"

        fun start(
            context: Context,
            componentFlatten: String,
            packageName: String,
            displayName: String,
        ) {
            val intent = Intent(context, AppRootInspectorOverlayService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_COMPONENT, componentFlatten)
                putExtra(EXTRA_PACKAGE, packageName)
                putExtra(EXTRA_DISPLAY_NAME, displayName)
            }
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }
            } catch (_: Exception) {
            }
        }

        fun stop(context: Context) {
            val intent = Intent(context, AppRootInspectorOverlayService::class.java).apply {
                action = ACTION_STOP
            }
            try {
                context.startService(intent)
            } catch (_: Exception) {
            }
        }
    }

    private val lifecycleRegistry = LifecycleRegistry(this)
    private val store = ViewModelStore()
    private val savedStateRegistryController = SavedStateRegistryController.create(this)

    override val lifecycle: Lifecycle get() = lifecycleRegistry
    override val viewModelStore: ViewModelStore get() = store
    override val savedStateRegistry: SavedStateRegistry get() = savedStateRegistryController.savedStateRegistry

    private lateinit var windowManager: WindowManager
    private var rootContainer: FrameLayout? = null
    private var layoutParams: WindowManager.LayoutParams? = null

    private val targetAppState = mutableStateOf<AppInfo?>(null)
    private val displayNameState = mutableStateOf("")
    private val isExpandedState = mutableStateOf(false)

    private var bubbleX: Int = 0
    private var bubbleY: Int = 0
    private var hasCustomBubblePos = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        savedStateRegistryController.performRestore(null)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_CREATE)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_START)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_RESUME)

        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        ensureNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_TOGGLE -> {
                if (targetAppState.value != null) {
                    setExpanded(!isExpandedState.value)
                }
                return START_STICKY
            }
            else -> {
                if (!Settings.canDrawOverlays(this)) {
                    stopSelf()
                    return START_NOT_STICKY
                }
                val pkg = intent?.getStringExtra(EXTRA_PACKAGE)
                val compRaw = intent?.getStringExtra(EXTRA_COMPONENT)
                val label = intent?.getStringExtra(EXTRA_DISPLAY_NAME)
                if (!pkg.isNullOrBlank()) {
                    val comp = compRaw?.let { ComponentName.unflattenFromString(it) }
                        ?: ComponentName(pkg, "")
                    targetAppState.value = AppInfo(componentName = comp, label = label ?: pkg)
                    displayNameState.value = label ?: pkg
                    isExpandedState.value = false
                    startForegroundCompat(displayNameState.value)
                    ensureOverlayAttached()
                    applyWindowMode(expanded = false)
                } else if (targetAppState.value == null) {
                    stopSelf()
                    return START_NOT_STICKY
                }
            }
        }
        return START_STICKY
    }

    private fun startForegroundCompat(appLabel: String) {
        val notification = buildNotification(appLabel)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE,
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun ensureNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(NotificationManager::class.java) ?: return
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.root_inspector_overlay_notif_title),
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                setShowBadge(false)
            }
            nm.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(appLabel: String): Notification {
        val toggleIntent = Intent(this, AppRootInspectorOverlayService::class.java).apply {
            action = ACTION_TOGGLE
        }
        val togglePending = PendingIntent.getService(
            this,
            0,
            toggleIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val stopIntent = Intent(this, AppRootInspectorOverlayService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPending = PendingIntent.getService(
            this,
            1,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(getString(R.string.root_inspector_overlay_notif_title))
            .setContentText(getString(R.string.root_inspector_overlay_notif_text, appLabel))
            .setOngoing(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(togglePending)
            .addAction(0, getString(R.string.root_inspector_overlay_stop), stopPending)
            .build()
    }

    private fun ensureOverlayAttached() {
        if (rootContainer != null) return

        val metrics = resources.displayMetrics
        val density = metrics.density
        val bubbleSizePx = (64f * density).roundToInt()
        if (!hasCustomBubblePos) {
            bubbleX = (metrics.widthPixels - bubbleSizePx - (12f * density).roundToInt()).coerceAtLeast(0)
            bubbleY = (metrics.heightPixels / 3).coerceAtLeast(0)
            hasCustomBubblePos = true
        }

        val windowType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }

        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            windowType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or Gravity.START
            x = bubbleX
            y = bubbleY
        }
        layoutParams = params

        val touchSlop = ViewConfiguration.get(this).scaledTouchSlop.toFloat()

        // FrameLayout handles raw screen-coordinate dragging in bubble mode without Compose drag jitter,
        // and intercepts Back key presses to collapse the expanded window back to the floating bubble.
        val container = object : FrameLayout(this) {
            private var startWindowX = 0
            private var startWindowY = 0
            private var startRawX = 0f
            private var startRawY = 0f
            private var isDragging = false

            override fun dispatchKeyEvent(event: KeyEvent): Boolean {
                if (event.keyCode == KeyEvent.KEYCODE_BACK && event.action == KeyEvent.ACTION_UP && isExpandedState.value) {
                    setExpanded(false)
                    return true
                }
                return super.dispatchKeyEvent(event)
            }

            override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
                if (isExpandedState.value) return false
                when (ev.actionMasked) {
                    MotionEvent.ACTION_DOWN -> {
                        startWindowX = params.x
                        startWindowY = params.y
                        startRawX = ev.rawX
                        startRawY = ev.rawY
                        isDragging = false
                    }
                    MotionEvent.ACTION_MOVE -> {
                        val dx = ev.rawX - startRawX
                        val dy = ev.rawY - startRawY
                        if (hypot(dx.toDouble(), dy.toDouble()) > touchSlop) {
                            isDragging = true
                            return true
                        }
                    }
                }
                return false
            }

            override fun onTouchEvent(event: MotionEvent): Boolean {
                if (isExpandedState.value) return super.onTouchEvent(event)
                when (event.actionMasked) {
                    MotionEvent.ACTION_MOVE -> {
                        if (isDragging) {
                            val screenW = resources.displayMetrics.widthPixels
                            val screenH = resources.displayMetrics.heightPixels
                            val maxX = (screenW - width.coerceAtLeast(bubbleSizePx)).coerceAtLeast(0)
                            val maxY = (screenH - height.coerceAtLeast(bubbleSizePx)).coerceAtLeast(0)
                            val newX = (startWindowX + (event.rawX - startRawX)).roundToInt().coerceIn(0, maxX)
                            val newY = (startWindowY + (event.rawY - startRawY)).roundToInt().coerceIn(0, maxY)
                            bubbleX = newX
                            bubbleY = newY
                            params.x = newX
                            params.y = newY
                            runCatching { windowManager.updateViewLayout(this, params) }
                        }
                        return true
                    }
                    MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                        isDragging = false
                        return true
                    }
                }
                return super.onTouchEvent(event)
            }
        }

        container.setViewTreeLifecycleOwner(this)
        container.setViewTreeViewModelStoreOwner(this)
        container.setViewTreeSavedStateRegistryOwner(this)

        val composeView = ComposeView(this).apply {
            setContent {
                OverlayContent()
            }
        }
        container.addView(composeView)
        rootContainer = container

        runCatching {
            windowManager.addView(container, params)
        }.onFailure {
            stopSelf()
        }
    }

    private fun setExpanded(expanded: Boolean) {
        if (isExpandedState.value == expanded) return
        isExpandedState.value = expanded
        applyWindowMode(expanded)
    }

    private fun applyWindowMode(expanded: Boolean) {
        val container = rootContainer ?: return
        val params = layoutParams ?: return
        val metrics = resources.displayMetrics

        if (expanded) {
            params.width = (metrics.widthPixels * 0.94f).roundToInt()
            params.height = (metrics.heightPixels * 0.80f).roundToInt()
            params.gravity = Gravity.CENTER
            params.x = 0
            params.y = 0
            params.flags = WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_DIM_BEHIND
            params.dimAmount = 0.45f
        } else {
            params.width = WindowManager.LayoutParams.WRAP_CONTENT
            params.height = WindowManager.LayoutParams.WRAP_CONTENT
            params.gravity = Gravity.TOP or Gravity.START
            params.x = bubbleX
            params.y = bubbleY
            params.flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
            params.dimAmount = 0f
        }

        runCatching { windowManager.updateViewLayout(container, params) }
    }

    @Composable
    private fun OverlayContent() {
        val app = targetAppState.value ?: return
        val label = displayNameState.value
        val expanded = isExpandedState.value

        val viagaraApp = applicationContext as? ViagaraApp
        val font by (viagaraApp?.prefs?.font?.collectAsState(initial = AppFont.SYSTEM)
            ?: remember { mutableStateOf(AppFont.SYSTEM) })
        val activeThemeId by (viagaraApp?.prefs?.activeThemeId?.collectAsState(initial = "system_dynamic")
            ?: remember { mutableStateOf("system_dynamic") })
        val iconPackPackage by (viagaraApp?.prefs?.iconPackPackage?.collectAsState(initial = null)
            ?: remember { mutableStateOf(null) })
        val iconOverrides by (viagaraApp?.prefs?.iconOverrides?.collectAsState(initial = emptyMap())
            ?: remember { mutableStateOf(emptyMap()) })
        val themedIcons by (viagaraApp?.prefs?.themedIcons?.collectAsState(initial = false)
            ?: remember { mutableStateOf(false) })
        val themedIconStyle by (viagaraApp?.prefs?.themedIconStyle?.collectAsState(initial = ThemedIconStyle.MATERIAL_YOU)
            ?: remember { mutableStateOf(ThemedIconStyle.MATERIAL_YOU) })
        val remoteIconThemeId by (viagaraApp?.prefs?.remoteIconThemeId?.collectAsState(initial = null)
            ?: remember { mutableStateOf(null) })
        val remoteIconThemes by IconThemeRepository.themes.collectAsState()
        val activeRemoteIconTheme = remember(remoteIconThemeId, remoteIconThemes) {
            remoteIconThemeId?.let { id -> remoteIconThemes.firstOrNull { it.id == id } }
        }
        val iconShape by (viagaraApp?.prefs?.iconShape?.collectAsState(initial = IconShape.MATERIAL_YOU)
            ?: remember { mutableStateOf(IconShape.MATERIAL_YOU) })

        val iconConfig = remember(iconPackPackage, iconOverrides, themedIcons, themedIconStyle, iconShape, activeRemoteIconTheme) {
            IconConfig(iconPackPackage, iconOverrides, themedIcons, themedIconStyle, iconShape, activeRemoteIconTheme)
        }

        ViagaraTheme(font = font, activeThemeId = activeThemeId) {
            CompositionLocalProvider(LocalIconConfig provides iconConfig) {
                if (expanded) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        AppRootInspectorPanelContent(
                            app = app,
                            displayName = label,
                            onDismissRequest = { stopSelf() },
                            onMinimizeRequest = { setExpanded(false) },
                            isFloatingOverlay = true,
                            onOpenNetworkMonitor = {
                                setExpanded(false)
                                runCatching {
                                    startActivity(
                                        Intent(this@AppRootInspectorOverlayService, MainActivity::class.java).apply {
                                            action = SpeedMonitorService.ACTION_OPEN_NETWORK_STATS
                                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                                        },
                                    )
                                }
                            },
                        )
                    }
                } else {
                    FloatingInspectorBubble(
                        app = app,
                        onExpand = { setExpanded(true) },
                    )
                }
            }
        }
    }

    @Composable
    private fun FloatingInspectorBubble(
        app: AppInfo,
        onExpand: () -> Unit,
    ) {
        val colorScheme = MaterialTheme.colorScheme
        var liveData by remember(app.packageName) { mutableStateOf<AppInspectionData?>(null) }

        LaunchedEffect(app.packageName) {
            while (isActive) {
                AppRootInspector.inspectApp(this@AppRootInspectorOverlayService, app.packageName)
                    .onSuccess { liveData = it }
                delay(2500L)
            }
        }

        val statusColor = when (liveData?.status) {
            AppProcessStatus.FOREGROUND -> Color(0xFF10B981)
            AppProcessStatus.BACKGROUND -> Color(0xFF3B82F6)
            else -> colorScheme.outline.copy(alpha = 0.65f)
        }

        val ramBadge = liveData?.let {
            if (it.ramTotalMb >= 1024.0) {
                String.format(Locale.US, "%.1fG", it.ramTotalMb / 1024.0)
            } else {
                String.format(Locale.US, "%.0fM", it.ramTotalMb)
            }
        }

        Box(
            modifier = Modifier
                .wrapContentSize()
                .padding(4.dp)
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = onExpand,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Box(contentAlignment = Alignment.BottomEnd) {
                    Surface(
                        modifier = Modifier
                            .size(56.dp)
                            .clip(CircleShape)
                            .border(2.dp, statusColor, CircleShape),
                        shape = CircleShape,
                        color = dynamicSurfaceColor().copy(alpha = 0.94f),
                        shadowElevation = 8.dp,
                    ) {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center,
                        ) {
                            AppIcon(
                                app = app,
                                sizeDp = 34,
                                modifier = Modifier.clip(CircleShape),
                            )
                        }
                    }

                    // Live status indicator dot
                    Box(
                        modifier = Modifier
                            .offset(x = (-1).dp, y = (-1).dp)
                            .size(13.dp)
                            .clip(CircleShape)
                            .background(dynamicSurfaceColor())
                            .padding(2.dp)
                            .clip(CircleShape)
                            .background(statusColor),
                    )
                }

                if (ramBadge != null) {
                    Box(
                        modifier = Modifier
                            .offset(y = (-6).dp)
                            .clip(RoundedCornerShape(8.dp))
                            .background(dynamicSurfaceColor().copy(alpha = 0.96f))
                            .border(1.dp, statusColor.copy(alpha = 0.6f), RoundedCornerShape(8.dp))
                            .padding(horizontal = 5.dp, vertical = 1.dp),
                    ) {
                        Text(
                            text = ramBadge,
                            color = colorScheme.onSurface,
                            fontSize = 8.5.sp,
                            fontWeight = FontWeight.Bold,
                            fontFamily = FontFamily.Monospace,
                            maxLines = 1,
                        )
                    }
                }
            }
        }
    }

    override fun onDestroy() {
        rootContainer?.let { container ->
            runCatching { windowManager.removeViewImmediate(container) }
        }
        rootContainer = null
        layoutParams = null
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_PAUSE)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_STOP)
        lifecycleRegistry.handleLifecycleEvent(Lifecycle.Event.ON_DESTROY)
        store.clear()
        super.onDestroy()
    }
}

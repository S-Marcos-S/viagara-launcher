// SPDX-License-Identifier: GPL-3.0-or-later
package dev.viagaralauncher.ui.transition

import android.app.Activity
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Color as AndroidColor
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.PorterDuff
import android.graphics.Rect
import android.graphics.RectF
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.Message
import android.os.Messenger
import android.os.SystemClock
import android.util.Log
import android.view.Gravity
import android.view.SurfaceControl
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import dev.viagaralauncher.ui.common.findCachedIconBitmapForPackage
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.lang.ref.WeakReference
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong

/**
 * Pure Kotlin integer bounds so exit-target resolution stays 100% unit-testable on the JVM.
 */
data class TransitionBounds(
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int,
) {
    val width: Int get() = (right - left).coerceAtLeast(0)
    val height: Int get() = (bottom - top).coerceAtLeast(0)
    val isEmpty: Boolean get() = width <= 0 || height <= 0

    fun intersectsScreen(screenWidth: Int, screenHeight: Int): Boolean =
        !isEmpty &&
            right > 0 &&
            bottom > 0 &&
            left < screenWidth &&
            top < screenHeight

    fun toAndroidRect(): Rect = Rect(left, top, right, bottom)
    fun toAndroidRectF(): RectF = RectF(left.toFloat(), top.toFloat(), right.toFloat(), bottom.toFloat())

    companion object {
        fun fromAndroidRect(rect: Rect): TransitionBounds =
            TransitionBounds(rect.left, rect.top, rect.right, rect.bottom)
    }
}

enum class TargetSurface {
    /** Always-visible dock icon on the conventional home screen. */
    DOCK,
    /** Visible standalone app icon on the active home screen page (or Niagara Favorites). */
    HOME_ICON,
    /** Visible folder icon on the active home screen page (or Dock) containing the app. */
    HOME_FOLDER,
}

data class RegisteredIconTarget(
    val targetId: String,
    val packageName: String,
    val componentKey: String? = null,
    val surface: TargetSurface,
    val page: Int = 0,
    val bounds: TransitionBounds,
    val alwaysVisible: Boolean = surface == TargetSurface.DOCK,
    val folderContainerId: String? = null,
)

enum class ReturnAnimationKind {
    /** App icon (or its visible folder) is on the active home screen -> morph directly into icon. */
    TO_ICON,
    /** App is not visible on the active home screen -> close cleanly toward bottom of screen. */
    TO_BOTTOM,
}

data class ResolvedExitTarget(
    val kind: ReturnAnimationKind,
    val targetId: String?,
    val bounds: TransitionBounds,
    val surface: TargetSurface? = null,
    val folderContainerId: String? = null,
)

data class ReturnTransitionEvent(
    val id: Long,
    val packageName: String,
    val kind: ReturnAnimationKind,
    val targetId: String?,
    val targetBounds: TransitionBounds,
    val fromGestureContract: Boolean,
    val surface: TargetSurface? = null,
    val folderContainerId: String? = null,
)

/**
 * Coordinates professional return-to-home app exit transitions:
 * - Implements the full AOSP Launcher3 `GestureNavContract` handshake (`EXTRA_ICON_POSITION`,
 *   translucent `SurfaceControl` icon crossfade on Android 11+, and proper `Message` finish callback).
 * - Maintains a live, visibility-scoped registry of Home / Dock / Folder targets (never polluted by
 *   transient App Drawer or Search coordinates).
 * - Resolves targets strictly in priority order: visible Home/Dock icon -> visible Home/Dock folder
 *   containing the app -> bottom-center edge of the screen.
 * - Emits reactive return events for Compose workspace depth settle, icon spring landing, and
 *   fallback bottom-closing choreography on 3-button navigation or OEMs without GestureNavContract.
 */
object AppLaunchTransitionManager {
    private const val TAG = "AppTransition"

    // GestureNavContract protocol constants from AOSP Launcher3
    const val EXTRA_GESTURE_CONTRACT = "gesture_nav_contract_v1"
    const val EXTRA_ICON_POSITION = "gesture_nav_contract_icon_position"
    const val EXTRA_ICON_SURFACE = "gesture_nav_contract_surface_control"
    const val EXTRA_REMOTE_CALLBACK = "android.intent.extra.REMOTE_CALLBACK"
    const val EXTRA_ON_FINISH_CALLBACK = "gesture_nav_contract_finish_callback"
    const val EXTRA_ENABLE_GESTURE_CONTRACT = "gesture_nav_contract_enable"
    const val EXTRA_COMPONENT_NAME = "android.intent.extra.COMPONENT_NAME"
    const val EXTRA_USER = "android.intent.extra.USER"

    private const val MSG_ANIMATION_FINISHED = 0
    private const val FINISH_SAFETY_TIMEOUT_MS = 550L
    private const val RECENT_CONTRACT_WINDOW_MS = 450L
    private const val MIN_EXTERNAL_PAUSE_MS = 140L

    private val mainHandler = Handler(Looper.getMainLooper())
    private val eventIdCounter = AtomicLong(0L)

    /** Live visibility-scoped Home / Dock / Folder targets keyed by targetId. */
    private val registeredTargets = ConcurrentHashMap<String, RegisteredIconTarget>()

    @Volatile
    private var activeHomePage: Int = 0

    @Volatile
    private var lastLaunchedPackage: String? = null

    @Volatile
    private var lastLaunchedComponentKey: String? = null

    @Volatile
    private var lastLaunchTimeMs: Long = 0L

    @Volatile
    private var lastPauseTimeMs: Long = 0L

    @Volatile
    private var lastContractHandledAtMs: Long = 0L

    @Volatile
    private var isLauncherForeground: Boolean = false

    @Volatile
    private var pendingResetHomePage: Boolean = false

    private val _hiddenTargetId = MutableStateFlow<String?>(null)
    /** Target ID temporarily hidden under the SystemUI floating icon surface during crossfade. */
    val hiddenTargetId: StateFlow<String?> = _hiddenTargetId.asStateFlow()

    private val _returnEvent = MutableStateFlow<ReturnTransitionEvent?>(null)
    /** Latest return-to-home transition event consumed by HomeScreen / PixelHomeScreen. */
    val returnEvent: StateFlow<ReturnTransitionEvent?> = _returnEvent.asStateFlow()

    private var activeSurfaceOverlay: FloatingIconSurfaceSession? = null
    private val safetyCleanupRunnable = Runnable { clearActiveSurfaceSession() }

    /** Static Messenger wrapped inside a Message for AOSP EXTRA_ON_FINISH_CALLBACK. */
    private val finishMessenger = Messenger(
        Handler(Looper.getMainLooper()) { msg ->
            if (msg.what == MSG_ANIMATION_FINISHED) {
                Log.d(TAG, "GestureNav finish callback received")
                // Keep overlay one extra frame so the underlying Compose icon renders seamlessly.
                mainHandler.postDelayed({ clearActiveSurfaceSession() }, 16L)
                true
            } else {
                false
            }
        },
    )

    fun setActiveHomePage(page: Int) {
        activeHomePage = page.coerceAtLeast(0)
    }

    fun registerTarget(
        targetId: String,
        packageName: String,
        componentKey: String? = null,
        surface: TargetSurface,
        page: Int = 0,
        bounds: Rect,
        alwaysVisible: Boolean = surface == TargetSurface.DOCK,
        folderContainerId: String? = null,
    ) {
        val tb = TransitionBounds.fromAndroidRect(bounds)
        if (tb.isEmpty) return
        registeredTargets[targetId] = RegisteredIconTarget(
            targetId = targetId,
            packageName = packageName,
            componentKey = componentKey,
            surface = surface,
            page = page,
            bounds = tb,
            alwaysVisible = alwaysVisible,
            folderContainerId = folderContainerId,
        )
    }

    /**
     * Computes the exact target rect for a member app inside a 2x2 preview folder icon.
     * - Apps at indices 0..3 map directly to their visible quadrant mini-icon (matching PixelFolderIcon 14% inset).
     * - Overflow apps (index >= 4) or folders with a custom single icon map cleanly to the folder's inner center.
     */
    fun computeFolderPreviewSubBounds(
        folderIconBounds: TransitionBounds,
        memberIndex: Int,
        hasCustomIcon: Boolean = false,
    ): TransitionBounds {
        if (folderIconBounds.isEmpty) return folderIconBounds
        val w = folderIconBounds.width
        val h = folderIconBounds.height
        if (!hasCustomIcon && memberIndex in 0..3) {
            val padX = (w * 0.14f).toInt()
            val padY = (h * 0.14f).toInt()
            val innerW = (w - padX * 2).coerceAtLeast(2)
            val innerH = (h - padY * 2).coerceAtLeast(2)
            val col = memberIndex % 2
            val row = memberIndex / 2
            val halfW = innerW / 2
            val halfH = innerH / 2
            val qLeft = folderIconBounds.left + padX + col * halfW
            val qTop = folderIconBounds.top + padY + row * halfH
            val qRight = (qLeft + halfW).coerceAtMost(folderIconBounds.right)
            val qBottom = (qTop + halfH).coerceAtMost(folderIconBounds.bottom)
            return TransitionBounds(qLeft, qTop, qRight, qBottom)
        }
        val insetX = (w * 0.16f).toInt()
        val insetY = (h * 0.16f).toInt()
        return TransitionBounds(
            left = folderIconBounds.left + insetX,
            top = folderIconBounds.top + insetY,
            right = (folderIconBounds.right - insetX).coerceAtLeast(folderIconBounds.left + insetX + 1),
            bottom = (folderIconBounds.bottom - insetY).coerceAtLeast(folderIconBounds.top + insetY + 1),
        )
    }

    fun computeFolderPreviewSubRect(
        folderIconRect: Rect,
        memberIndex: Int,
        hasCustomIcon: Boolean = false,
    ): Rect = computeFolderPreviewSubBounds(
        folderIconBounds = TransitionBounds.fromAndroidRect(folderIconRect),
        memberIndex = memberIndex,
        hasCustomIcon = hasCustomIcon,
    ).toAndroidRect()

    fun unregisterTarget(targetId: String) {
        registeredTargets.remove(targetId)
    }

    fun unregisterTargetsByPrefix(prefix: String) {
        registeredTargets.keys.removeIf { it.startsWith(prefix) }
    }

    fun clearAllTargets() {
        registeredTargets.clear()
    }

    /**
     * Backward-compatible shim; transient overlays should no longer call this so drawer/search
     * coordinates never hijack return-to-home animations.
     */
    fun updateIconBounds(packageName: String, bounds: Rect) {
        val tb = TransitionBounds.fromAndroidRect(bounds)
        if (tb.isEmpty) return
        registeredTargets["legacy_$packageName"] = RegisteredIconTarget(
            targetId = "legacy_$packageName",
            packageName = packageName,
            componentKey = null,
            surface = TargetSurface.HOME_ICON,
            page = activeHomePage,
            bounds = tb,
        )
    }

    fun onAppLaunched(
        packageName: String,
        bounds: Rect? = null,
        componentKey: String? = null,
    ) {
        lastLaunchedPackage = packageName
        lastLaunchedComponentKey = componentKey
        lastLaunchTimeMs = SystemClock.elapsedRealtime()
    }

    fun onHomeIntentReceived() {
        // Only jump back to workspace page 0 when HOME is pressed while already on the launcher.
        // Returning from an external app keeps the user on the page where that app/folder lives.
        pendingResetHomePage = isLauncherForeground
    }

    fun consumeShouldResetHomePage(): Boolean {
        val reset = pendingResetHomePage
        pendingResetHomePage = false
        return reset
    }

    fun onLauncherPause() {
        isLauncherForeground = false
        lastPauseTimeMs = SystemClock.elapsedRealtime()
        clearActiveSurfaceSession()
    }

    /**
     * Computes a clean lower-center exit target matching AOSP SwipeUpAnimationLogic's hotseat-level
     * anchor so SystemUI's RectFSpringAnim uses smooth center-tracked physics (closing from the
     * center of the screen downward rather than arcing from the top).
     */
    internal fun computeBottomExitBounds(
        screenWidth: Int,
        screenHeight: Int,
        density: Float,
        navBarHeightPx: Int = 0,
    ): TransitionBounds {
        val safeW = screenWidth.coerceAtLeast(1)
        val safeH = screenHeight.coerceAtLeast(1)
        val safeDensity = density.coerceAtLeast(1f)
        val iconPx = (52f * safeDensity).toInt().coerceIn(1, minOf(safeW, safeH))
        val cx = safeW / 2
        val hotseatOffsetPx = (88f * safeDensity).toInt()
        val maxCenterY = (safeH - iconPx / 2).coerceAtLeast(iconPx / 2)
        val minCenterY = (safeH * 0.76f).toInt().coerceAtMost(maxCenterY)
        val centerY = (safeH - navBarHeightPx.coerceAtLeast(0) - hotseatOffsetPx)
            .coerceIn(minCenterY, maxCenterY)
        val top = (centerY - iconPx / 2).coerceIn(0, (safeH - iconPx).coerceAtLeast(0))
        val bottom = (top + iconPx).coerceAtMost(safeH)
        return TransitionBounds(
            left = (cx - iconPx / 2).coerceAtLeast(0),
            top = top,
            right = (cx + iconPx / 2).coerceAtMost(safeW),
            bottom = bottom,
        )
    }

    /**
     * Deterministic target resolution:
     * 1. Visible Home / Dock icon matching exact componentKey
     * 2. Visible Home / Dock icon matching packageName
     * 3. Visible Home / Dock folder containing the app
     * 4. Bottom-center screen edge fallback (`ReturnAnimationKind.TO_BOTTOM`)
     */
    internal fun resolveExitTarget(
        packageName: String?,
        componentKey: String?,
        activePage: Int,
        screenWidth: Int,
        screenHeight: Int,
        density: Float,
        navBarHeightPx: Int = 0,
        targets: Collection<RegisteredIconTarget> = registeredTargets.values,
    ): ResolvedExitTarget {
        val cleanPkg = packageName?.trim().orEmpty()
        val cleanComp = componentKey?.trim().orEmpty()

        if (cleanPkg.isNotEmpty() || cleanComp.isNotEmpty()) {
            val visibleTargets = targets.filter { target ->
                (target.alwaysVisible || target.surface == TargetSurface.DOCK || target.page == activePage) &&
                    target.bounds.intersectsScreen(screenWidth, screenHeight)
            }

            // Priority 1: Direct Home/Dock icon with exact componentKey match
            if (cleanComp.isNotEmpty()) {
                val exactDirect = visibleTargets
                    .filter {
                        (it.surface == TargetSurface.HOME_ICON || it.surface == TargetSurface.DOCK) &&
                            it.componentKey == cleanComp
                    }
                    .minByOrNull { if (it.surface == TargetSurface.HOME_ICON) 0 else 1 }
                if (exactDirect != null) {
                    return ResolvedExitTarget(
                        kind = ReturnAnimationKind.TO_ICON,
                        targetId = exactDirect.targetId,
                        bounds = exactDirect.bounds,
                        surface = exactDirect.surface,
                        folderContainerId = exactDirect.folderContainerId,
                    )
                }
            }

            // Priority 2: Direct Home/Dock icon with packageName match
            if (cleanPkg.isNotEmpty()) {
                val pkgDirect = visibleTargets
                    .filter {
                        (it.surface == TargetSurface.HOME_ICON || it.surface == TargetSurface.DOCK) &&
                            it.packageName == cleanPkg
                    }
                    .minByOrNull { if (it.surface == TargetSurface.HOME_ICON) 0 else 1 }
                if (pkgDirect != null) {
                    return ResolvedExitTarget(
                        kind = ReturnAnimationKind.TO_ICON,
                        targetId = pkgDirect.targetId,
                        bounds = pkgDirect.bounds,
                        surface = pkgDirect.surface,
                        folderContainerId = pkgDirect.folderContainerId,
                    )
                }
            }

            // Priority 3: Visible Home/Dock folder containing the app
            val folderMatch = visibleTargets.firstOrNull { target ->
                target.surface == TargetSurface.HOME_FOLDER &&
                    ((cleanComp.isNotEmpty() && target.componentKey == cleanComp) ||
                        (cleanPkg.isNotEmpty() && target.packageName == cleanPkg))
            }
            if (folderMatch != null) {
                return ResolvedExitTarget(
                    kind = ReturnAnimationKind.TO_ICON,
                    targetId = folderMatch.targetId,
                    bounds = folderMatch.bounds,
                    surface = folderMatch.surface,
                    folderContainerId = folderMatch.folderContainerId,
                )
            }
        }

        // Priority 4: App not visible on active home screen -> close toward bottom of screen
        return ResolvedExitTarget(
            kind = ReturnAnimationKind.TO_BOTTOM,
            targetId = null,
            bounds = computeBottomExitBounds(
                screenWidth = screenWidth,
                screenHeight = screenHeight,
                density = density,
                navBarHeightPx = navBarHeightPx,
            ),
            surface = null,
        )
    }

    /**
     * Handles the AOSP `GestureNavContract` intent sent by SystemUI during a swipe-to-home gesture.
     */
    fun handleGestureContract(activity: Activity, intent: Intent?): Boolean {
        if (intent == null) return false
        val extras = intent.getBundleExtra(EXTRA_GESTURE_CONTRACT) ?: return false
        intent.removeExtra(EXTRA_GESTURE_CONTRACT)

        if (!extras.getBoolean(EXTRA_ENABLE_GESTURE_CONTRACT, true)) {
            return false
        }

        @Suppress("DEPRECATION")
        val componentName = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            extras.getParcelable(EXTRA_COMPONENT_NAME, ComponentName::class.java)
        } else {
            extras.getParcelable(EXTRA_COMPONENT_NAME)
        }

        @Suppress("DEPRECATION")
        val callback = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            extras.getParcelable(EXTRA_REMOTE_CALLBACK, Message::class.java)
        } else {
            extras.getParcelable(EXTRA_REMOTE_CALLBACK)
        }

        val replyMessenger = callback?.replyTo ?: return false
        val pkg = componentName?.packageName ?: lastLaunchedPackage
        val compKey = componentName?.flattenToShortString() ?: lastLaunchedComponentKey

        val (screenW, screenH) = getRealScreenSize(activity)
        val dm = activity.resources.displayMetrics
        val navBarPx = getNavigationBarHeightPx(activity)
        val resolved = resolveExitTarget(
            packageName = pkg,
            componentKey = compKey,
            activePage = activeHomePage,
            screenWidth = screenW,
            screenHeight = screenH,
            density = dm.density,
            navBarHeightPx = navBarPx,
        )

        lastContractHandledAtMs = SystemClock.elapsedRealtime()
        clearActiveSurfaceSession()

        val (winOffsetX, winOffsetY) = getWindowScreenOffset(activity)
        val screenTargetRectF = if (resolved.kind == ReturnAnimationKind.TO_ICON) {
            RectF(
                (resolved.bounds.left + winOffsetX).toFloat(),
                (resolved.bounds.top + winOffsetY).toFloat(),
                (resolved.bounds.right + winOffsetX).toFloat(),
                (resolved.bounds.bottom + winOffsetY).toFloat(),
            )
        } else {
            resolved.bounds.toAndroidRectF()
        }

        val sent = sendContractReply(
            replyMessenger = replyMessenger,
            originalCallback = callback,
            targetRectF = screenTargetRectF,
            surfaceControl = null,
        )

        // On Android 11+, attach a translucent SurfaceView with the app's cached icon so SystemUI
        // crossfades the shrinking app window seamlessly into either the direct icon or the folder slot.
        // For folders we keep the underlying folder tile visible (hideTargetId = null) while flying the
        // app icon cleanly into its mini-icon quadrant.
        if (sent &&
            resolved.kind == ReturnAnimationKind.TO_ICON &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
            !pkg.isNullOrBlank()
        ) {
            val iconBitmap = findCachedIconBitmapForPackage(
                context = activity,
                packageName = pkg,
                px = resolved.bounds.width.coerceAtLeast(1),
            )
            if (iconBitmap != null) {
                attachFloatingIconSurface(
                    activity = activity,
                    hideTargetId = if (resolved.surface == TargetSurface.HOME_FOLDER) null else resolved.targetId,
                    windowBounds = resolved.bounds,
                    screenTargetRectF = screenTargetRectF,
                    iconBitmap = iconBitmap,
                    replyMessenger = replyMessenger,
                    originalCallback = callback,
                )
            }
        }

        emitReturnEvent(
            packageName = pkg.orEmpty(),
            resolved = resolved,
            fromGestureContract = true,
        )
        return sent
    }

    /**
     * Called from MainActivity.onResume(). Emits a synchronized Compose return choreography
     * when returning from an external app on 3-button nav or OEMs that strip GestureNavContract.
     */
    fun onLauncherResume(activity: Activity) {
        isLauncherForeground = true
        val now = SystemClock.elapsedRealtime()
        val pausedDuration = if (lastPauseTimeMs > 0L) now - lastPauseTimeMs else 0L
        val handledContractRecently = (now - lastContractHandledAtMs) < RECENT_CONTRACT_WINDOW_MS

        if (!handledContractRecently && pausedDuration >= MIN_EXTERNAL_PAUSE_MS) {
            val (screenW, screenH) = getRealScreenSize(activity)
            val dm = activity.resources.displayMetrics
            val navBarPx = getNavigationBarHeightPx(activity)
            val recentLaunch = (now - lastLaunchTimeMs) < 10 * 60 * 1000L
            val pkg = if (recentLaunch) lastLaunchedPackage else null
            val compKey = if (recentLaunch) lastLaunchedComponentKey else null

            val resolved = resolveExitTarget(
                packageName = pkg,
                componentKey = compKey,
                activePage = activeHomePage,
                screenWidth = screenW,
                screenHeight = screenH,
                density = dm.density,
                navBarHeightPx = navBarPx,
            )
            emitReturnEvent(
                packageName = pkg.orEmpty(),
                resolved = resolved,
                fromGestureContract = false,
            )
        }

        lastPauseTimeMs = 0L
    }

    fun onLauncherDestroy() {
        clearActiveSurfaceSession()
    }

    private fun emitReturnEvent(
        packageName: String,
        resolved: ResolvedExitTarget,
        fromGestureContract: Boolean,
    ) {
        _returnEvent.value = ReturnTransitionEvent(
            id = eventIdCounter.incrementAndGet(),
            packageName = packageName,
            kind = resolved.kind,
            targetId = resolved.targetId,
            targetBounds = resolved.bounds,
            fromGestureContract = fromGestureContract,
            surface = resolved.surface,
            folderContainerId = resolved.folderContainerId,
        )
    }

    private fun sendContractReply(
        replyMessenger: Messenger,
        originalCallback: Message,
        targetRectF: RectF,
        surfaceControl: SurfaceControl?,
    ): Boolean {
        val finishMsg = Message.obtain().apply {
            replyTo = finishMessenger
            what = MSG_ANIMATION_FINISHED
        }
        val result = Bundle().apply {
            putParcelable(EXTRA_ICON_POSITION, targetRectF)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                putParcelable(EXTRA_ICON_SURFACE, surfaceControl)
            }
            putParcelable(EXTRA_ON_FINISH_CALLBACK, finishMsg)
        }
        val response = Message.obtain().apply {
            copyFrom(originalCallback)
            data = result
        }
        return try {
            replyMessenger.send(response)
            Log.d(
                TAG,
                "Replied GestureNavContract pos=$targetRectF surface=${surfaceControl != null}",
            )
            true
        } catch (e: Exception) {
            Log.w(TAG, "Failed to reply to GestureNavContract", e)
            false
        }
    }

    private fun attachFloatingIconSurface(
        activity: Activity,
        hideTargetId: String?,
        windowBounds: TransitionBounds,
        screenTargetRectF: RectF,
        iconBitmap: Bitmap,
        replyMessenger: Messenger,
        originalCallback: Message,
    ) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return
        val decor = activity.window?.decorView as? ViewGroup ?: return

        val surfaceView = SurfaceView(activity).apply {
            setZOrderOnTop(true)
            holder.setFormat(PixelFormat.TRANSLUCENT)
        }
        val lp = FrameLayout.LayoutParams(windowBounds.width, windowBounds.height).apply {
            gravity = Gravity.TOP or Gravity.START
            leftMargin = windowBounds.left
            topMargin = windowBounds.top
        }

        val session = FloatingIconSurfaceSession(
            parentRef = WeakReference(decor),
            surfaceView = surfaceView,
            iconBitmap = iconBitmap,
            targetRectF = screenTargetRectF,
            replyMessenger = replyMessenger,
            originalCallback = Message.obtain().apply { copyFrom(originalCallback) },
        )
        activeSurfaceOverlay = session
        _hiddenTargetId.value = hideTargetId

        surfaceView.holder.addCallback(session)
        decor.addView(surfaceView, lp)

        mainHandler.removeCallbacks(safetyCleanupRunnable)
        mainHandler.postDelayed(safetyCleanupRunnable, FINISH_SAFETY_TIMEOUT_MS)
    }

    private fun clearActiveSurfaceSession() {
        mainHandler.removeCallbacks(safetyCleanupRunnable)
        _hiddenTargetId.value = null
        activeSurfaceOverlay?.detach()
        activeSurfaceOverlay = null
    }

    private fun getRealScreenSize(activity: Activity): Pair<Int, Int> {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bounds = runCatching { activity.windowManager.currentWindowMetrics.bounds }.getOrNull()
            if (bounds != null && bounds.width() > 0 && bounds.height() > 0) {
                return bounds.width() to bounds.height()
            }
        }
        val dm = activity.resources.displayMetrics
        return dm.widthPixels to dm.heightPixels
    }

    private fun getWindowScreenOffset(activity: Activity): Pair<Int, Int> {
        val decor = activity.window?.decorView ?: return 0 to 0
        val loc = IntArray(2)
        decor.getLocationOnScreen(loc)
        return loc[0] to loc[1]
    }

    private fun getNavigationBarHeightPx(context: Context): Int {
        val resId = context.resources.getIdentifier("navigation_bar_height", "dimen", "android")
        return if (resId > 0) context.resources.getDimensionPixelSize(resId) else 0
    }

    private class FloatingIconSurfaceSession(
        private val parentRef: WeakReference<ViewGroup>,
        private val surfaceView: SurfaceView,
        private val iconBitmap: Bitmap,
        private val targetRectF: RectF,
        private val replyMessenger: Messenger,
        private val originalCallback: Message,
    ) : SurfaceHolder.Callback {

        private val drawPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        @Volatile
        private var detached = false

        override fun surfaceCreated(holder: SurfaceHolder) {
            if (detached) return
            drawIcon(holder)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                val sc = surfaceView.surfaceControl
                if (sc != null && sc.isValid) {
                    sendContractReply(
                        replyMessenger = replyMessenger,
                        originalCallback = originalCallback,
                        targetRectF = targetRectF,
                        surfaceControl = sc,
                    )
                }
            }
        }

        override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
            if (!detached) drawIcon(holder)
        }

        override fun surfaceDestroyed(holder: SurfaceHolder) = Unit

        private fun drawIcon(holder: SurfaceHolder) {
            val canvas = runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    holder.lockHardwareCanvas()
                } else {
                    holder.lockCanvas()
                }
            }.getOrNull() ?: return
            try {
                canvas.drawColor(AndroidColor.TRANSPARENT, PorterDuff.Mode.CLEAR)
                val dst = Rect(0, 0, canvas.width, canvas.height)
                canvas.drawBitmap(iconBitmap, null, dst, drawPaint)
            } finally {
                runCatching { holder.unlockCanvasAndPost(canvas) }
            }
        }

        fun detach() {
            if (detached) return
            detached = true
            surfaceView.holder.removeCallback(this)
            parentRef.get()?.let { parent ->
                runCatching { parent.removeView(surfaceView) }
            }
        }
    }
}

/**
 * Shared Compose helper that drives the subtle workspace zoom-in settle when returning from any app.
 */
@Composable
fun rememberHomeReturnScale(): Float {
    val event by AppLaunchTransitionManager.returnEvent.collectAsState()
    val scale = remember { Animatable(1f) }

    LaunchedEffect(event?.id) {
        val current = event ?: return@LaunchedEffect
        scale.snapTo(if (current.kind == ReturnAnimationKind.TO_ICON) 1.028f else 1.036f)
        scale.animateTo(
            targetValue = 1f,
            animationSpec = spring(
                dampingRatio = 0.90f,
                stiffness = 540f,
            ),
        )
    }
    return scale.value
}

/**
 * Shared Compose helper returning `(alpha, scale)` for a specific home/dock icon target:
 * - Hides the icon (`alpha = 0f`) while SystemUI crossfades the floating SurfaceControl over it.
 * - Plays a crisp spring landing settle (`0.84f -> 1.0f`) when the app closes into this icon.
 */
@Composable
fun rememberIconReturnVisuals(targetId: String): Pair<Float, Float> {
    val hiddenId by AppLaunchTransitionManager.hiddenTargetId.collectAsState()
    val event by AppLaunchTransitionManager.returnEvent.collectAsState()
    val landingScale = remember { Animatable(1f) }
    val isHidden = hiddenId == targetId

    LaunchedEffect(event?.id, isHidden) {
        val current = event ?: return@LaunchedEffect
        if (current.kind == ReturnAnimationKind.TO_ICON && current.targetId == targetId && !isHidden) {
            landingScale.snapTo(0.86f)
            landingScale.animateTo(
                targetValue = 1f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = 560f,
                ),
            )
        }
    }

    return (if (isHidden) 0f else 1f) to landingScale.value
}

/**
 * Shared Compose helper that plays a subtle tactile "receive & settle" spring pulse on a folder
 * icon / mini-cluster whenever one of its member apps closes back into it.
 */
@Composable
fun rememberFolderReturnPulse(folderContainerId: String): Float {
    val event by AppLaunchTransitionManager.returnEvent.collectAsState()
    val pulseScale = remember { Animatable(1f) }

    LaunchedEffect(event?.id) {
        val current = event ?: return@LaunchedEffect
        if (current.kind == ReturnAnimationKind.TO_ICON && current.folderContainerId == folderContainerId) {
            if (current.fromGestureContract) {
                // Slight beat so the folder absorbs the impact as the closing app window arrives.
                delay(45L)
            }
            pulseScale.snapTo(0.92f)
            pulseScale.animateTo(
                targetValue = 1f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = 500f,
                ),
            )
        }
    }

    return pulseScale.value
}

/**
 * Lightweight fallback bottom-closing animation overlay for 3-button navigation or OEMs that
 * do not deliver GestureNavContract. Contracts cleanly from the true center of the screen toward
 * the lower-center rather than dropping from the top edge.
 */
@Composable
fun HomeReturnBottomExitOverlay(modifier: Modifier = Modifier) {
    val event by AppLaunchTransitionManager.returnEvent.collectAsState()
    val progress = remember { Animatable(1f) }
    val isDark = isSystemInDarkTheme()
    val surfaceColor = MaterialTheme.colorScheme.surfaceContainerHigh

    val activeBottomFallback = event?.takeIf {
        it.kind == ReturnAnimationKind.TO_BOTTOM && !it.fromGestureContract
    }

    LaunchedEffect(activeBottomFallback?.id) {
        if (activeBottomFallback == null) {
            progress.snapTo(1f)
            return@LaunchedEffect
        }
        progress.snapTo(0f)
        progress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 200, easing = FastOutSlowInEasing),
        )
    }

    if (activeBottomFallback != null && progress.value < 0.995f) {
        val cornerDp = (24f + 16f * progress.value).dp
        val cardColor = if (isDark) {
            surfaceColor.copy(alpha = 0.24f)
        } else {
            Color.White.copy(alpha = 0.28f)
        }
        Box(
            modifier = modifier
                .fillMaxSize()
                .graphicsLayer {
                    val p = progress.value
                    // Start centered in the screen (scale 0.64 around TransformOrigin.Center) and
                    // contract smoothly down toward the lower-center edge.
                    val s = 0.64f - (0.40f * p)
                    scaleX = s
                    scaleY = s
                    translationY = size.height * (0.26f * p)
                    alpha = (1f - p) * (1f - p)
                    transformOrigin = TransformOrigin(0.5f, 0.5f)
                }
                .clip(RoundedCornerShape(cornerDp))
                .background(cardColor),
        )
    }
}

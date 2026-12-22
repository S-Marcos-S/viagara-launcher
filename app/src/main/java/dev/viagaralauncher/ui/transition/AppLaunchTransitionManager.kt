// SPDX-License-Identifier: GPL-3.0-or-later
package dev.viagaralauncher.ui.transition

import android.app.Activity
import android.content.ComponentName
import android.content.Context
import android.content.Intent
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
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import dev.viagaralauncher.ui.common.findCachedIconBitmapForPackage
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong
import kotlin.math.abs
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Pure Kotlin integer bounds so exit-target resolution and flight math stay 100% JVM unit-testable.
 */
data class TransitionBounds(
    val left: Int,
    val top: Int,
    val right: Int,
    val bottom: Int,
) {
    val width: Int get() = (right - left).coerceAtLeast(0)
    val height: Int get() = (bottom - top).coerceAtLeast(0)
    val centerX: Float get() = (left + right) * 0.5f
    val centerY: Float get() = (top + bottom) * 0.5f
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
    /** Visible standalone app icon on the active home screen page (or Niagara Favorites / direct flexible folder slot). */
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
    /** App icon (or its visible folder) is on the active home screen -> fly from center directly into target. */
    TO_ICON,
    /** App is not visible on the active home screen -> close cleanly from center downward toward bottom. */
    TO_BOTTOM,
}

enum class ReturnFlightDirection {
    UP_LEFT,
    UP_CENTER,
    UP_RIGHT,
    DOWN_LEFT,
    DOWN_CENTER,
    DOWN_RIGHT,
}

data class ReturnFlightPoint(
    val centerX: Float,
    val centerY: Float,
    val width: Float,
    val height: Float,
)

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
 * Coordinates center-origin return-to-home app exit transitions:
 * - Steers AOSP `GestureNavContract` to a true center-screen handoff rectangle so SystemUI closes
 *   the live app window into the exact middle of the display rather than dropping vertically from
 *   the top edge.
 * - Maintains a live, visibility-scoped registry of Home / Dock / Folder targets (including 2x2
 *   folder preview sub-slots and direct-launch slots inside expanded flexible folders).
 * - Drives a synchronized single-vector X+Y Compose flight (`HomeReturnTransitionOverlay`) directly
 *   from the center of the screen into the target: diagonal `/` (lower-left / upper-right),
 *   diagonal `\` (lower-right / upper-left), straight down `|` (center-lower), or upward `↑`
 *   whenever the icon sits in the upper half of the screen.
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
    private const val RECENT_CONTRACT_WINDOW_MS = 450L
    private const val MIN_EXTERNAL_PAUSE_MS = 140L

    private val eventIdCounter = AtomicLong(0L)
    private val folderImpactCounter = AtomicLong(0L)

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
    /** Target ID temporarily hidden while the flying return icon is en route to its slot. */
    val hiddenTargetId: StateFlow<String?> = _hiddenTargetId.asStateFlow()

    private val _returnEvent = MutableStateFlow<ReturnTransitionEvent?>(null)
    /** Latest return-to-home transition event consumed by HomeScreen / PixelHomeScreen. */
    val returnEvent: StateFlow<ReturnTransitionEvent?> = _returnEvent.asStateFlow()

    private val _folderImpactEvent = MutableStateFlow<Pair<Long, String>?>(null)
    /** Emitted at the exact moment a returning app enters a folder container to trigger its receive pulse. */
    val folderImpactEvent: StateFlow<Pair<Long, String>?> = _folderImpactEvent.asStateFlow()

    /** Static Messenger wrapped inside a Message for AOSP EXTRA_ON_FINISH_CALLBACK. */
    private val finishMessenger = Messenger(
        Handler(Looper.getMainLooper()) { msg ->
            if (msg.what == MSG_ANIMATION_FINISHED) {
                Log.d(TAG, "GestureNav center handoff finished")
                true
            } else {
                false
            }
        },
    )

    fun setActiveHomePage(page: Int) {
        activeHomePage = page.coerceAtLeast(0)
    }

    fun setHiddenTarget(targetId: String?) {
        _hiddenTargetId.value = targetId
    }

    fun clearHiddenTarget(expectedTargetId: String? = null) {
        if (expectedTargetId == null || _hiddenTargetId.value == expectedTargetId) {
            _hiddenTargetId.value = null
        }
    }

    fun notifyFolderImpact(folderContainerId: String?) {
        if (folderContainerId.isNullOrBlank()) return
        _folderImpactEvent.value = folderImpactCounter.incrementAndGet() to folderContainerId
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
        _hiddenTargetId.value = null
    }

    /**
     * Computes a square target strictly centered on the display `(screenW/2, screenH/2)` to hand
     * back to SystemUI's `GestureNavContract`. Because it lies in the middle third of the screen,
     * SystemUI's `RectFSpringAnim` stays in `TRACKING_CENTER` and contracts the real app window
     * cleanly into the exact center before Viagara's diagonal/upward icon flight takes over.
     */
    internal fun computeCenterHandoffBounds(
        screenWidth: Int,
        screenHeight: Int,
        density: Float,
    ): TransitionBounds {
        val safeW = screenWidth.coerceAtLeast(1)
        val safeH = screenHeight.coerceAtLeast(1)
        val safeDensity = density.coerceAtLeast(1f)
        val sizePx = (96f * safeDensity).toInt().coerceIn(1, minOf(safeW, safeH) / 2)
        val cx = safeW / 2
        val cy = safeH / 2
        return TransitionBounds(
            left = (cx - sizePx / 2).coerceAtLeast(0),
            top = (cy - sizePx / 2).coerceAtLeast(0),
            right = (cx + sizePx / 2).coerceAtMost(safeW),
            bottom = (cy + sizePx / 2).coerceAtMost(safeH),
        )
    }

    /**
     * Computes a clean lower-center exit target for apps not present on the active home screen.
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
     * Classifies the flight vector from screen center `(W/2, H/2)` to [targetBounds]:
     * - Upper half (`targetCenterY < H/2`) flies UPWARD (diagonal up-left, straight up, or up-right).
     * - Lower half (`targetCenterY >= H/2`) flies DOWNWARD (diagonal `/` left, straight `|` center, or `\` right).
     */
    internal fun computeReturnFlightDirection(
        screenWidth: Int,
        screenHeight: Int,
        targetBounds: TransitionBounds,
    ): ReturnFlightDirection {
        val centerX = screenWidth * 0.5f
        val centerY = screenHeight * 0.5f
        val dx = targetBounds.centerX - centerX
        val dy = targetBounds.centerY - centerY
        val horizontalDeadzone = screenWidth * 0.08f
        val isUp = dy < 0f
        return when {
            abs(dx) <= horizontalDeadzone -> if (isUp) ReturnFlightDirection.UP_CENTER else ReturnFlightDirection.DOWN_CENTER
            dx < 0f -> if (isUp) ReturnFlightDirection.UP_LEFT else ReturnFlightDirection.DOWN_LEFT
            else -> if (isUp) ReturnFlightDirection.UP_RIGHT else ReturnFlightDirection.DOWN_RIGHT
        }
    }

    /**
     * Interpolates a synchronized single-vector flight from the exact center of the screen
     * `(containerWidth/2, containerHeight/2)` directly to [targetBounds]. Because X and Y share
     * the exact same [progress], the path is strictly diagonal `/` or `\`, straight down `|`, or
     * strictly upward `↑` with zero premature horizontal snap or top-of-screen drop.
     */
    internal fun interpolateReturnFlight(
        containerWidth: Float,
        containerHeight: Float,
        startSizePx: Float,
        targetBounds: TransitionBounds,
        progress: Float,
    ): ReturnFlightPoint {
        val p = progress.coerceIn(0f, 1f)
        val startX = containerWidth * 0.5f
        val startY = containerHeight * 0.5f
        val endX = targetBounds.centerX
        val endY = targetBounds.centerY
        val endW = targetBounds.width.toFloat().coerceAtLeast(1f)
        val endH = targetBounds.height.toFloat().coerceAtLeast(1f)
        return ReturnFlightPoint(
            centerX = startX + (endX - startX) * p,
            centerY = startY + (endY - startY) * p,
            width = startSizePx + (endW - startSizePx) * p,
            height = startSizePx + (endH - startSizePx) * p,
        )
    }

    /**
     * Deterministic target resolution:
     * 1. Visible Home / Dock icon matching exact componentKey
     * 2. Visible Home / Dock icon matching packageName
     * 3. Visible Home / Dock folder containing the app
     * 4. Bottom-center screen fallback (`ReturnAnimationKind.TO_BOTTOM`)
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

        // Priority 4: App not visible on active home screen -> close cleanly downward from center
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
     * Replies with a true center-screen handoff rect so SystemUI shrinks the live app window cleanly
     * into the middle of the display, while Viagara's Compose overlay flies the app icon from the
     * exact center along a crisp diagonal (`/` or `\`), straight-down (`|`), or upward (`↑`) vector.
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
        _hiddenTargetId.value = null

        val centerHandoff = computeCenterHandoffBounds(
            screenWidth = screenW,
            screenHeight = screenH,
            density = dm.density,
        )
        val sent = sendContractReply(
            replyMessenger = replyMessenger,
            originalCallback = callback,
            targetRectF = centerHandoff.toAndroidRectF(),
        )

        emitReturnEvent(
            packageName = pkg.orEmpty(),
            resolved = resolved,
            fromGestureContract = true,
        )
        return sent
    }

    /**
     * Called from MainActivity.onResume(). Emits the same synchronized center-origin return flight
     * when returning via 3-button nav, Back button, or OEMs that strip GestureNavContract.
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
        _hiddenTargetId.value = null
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
    ): Boolean {
        val finishMsg = Message.obtain().apply {
            replyTo = finishMessenger
            what = MSG_ANIMATION_FINISHED
        }
        val result = Bundle().apply {
            putParcelable(EXTRA_ICON_POSITION, targetRectF)
            putParcelable(EXTRA_ON_FINISH_CALLBACK, finishMsg)
        }
        val response = Message.obtain().apply {
            copyFrom(originalCallback)
            data = result
        }
        return try {
            replyMessenger.send(response)
            Log.d(TAG, "Replied GestureNavContract center-handoff pos=$targetRectF")
            true
        } catch (e: Exception) {
            Log.w(TAG, "Failed to reply to GestureNavContract", e)
            false
        }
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

    private fun getNavigationBarHeightPx(context: Context): Int {
        val resId = context.resources.getIdentifier("navigation_bar_height", "dimen", "android")
        return if (resId > 0) context.resources.getDimensionPixelSize(resId) else 0
    }
}

private val ReturnFlightEasing = CubicBezierEasing(0.18f, 0.90f, 0.26f, 1.0f)

/**
 * Shared Compose helper that drives the subtle workspace zoom-in settle when returning from any app.
 */
@Composable
fun rememberHomeReturnScale(): Float {
    val event by AppLaunchTransitionManager.returnEvent.collectAsState()
    val scale = remember { Animatable(1f) }

    LaunchedEffect(event?.id) {
        val current = event ?: return@LaunchedEffect
        scale.snapTo(if (current.kind == ReturnAnimationKind.TO_ICON) 1.024f else 1.030f)
        scale.animateTo(
            targetValue = 1f,
            animationSpec = spring(
                dampingRatio = 0.90f,
                stiffness = 520f,
            ),
        )
    }
    return scale.value
}

/**
 * Shared Compose helper returning `(alpha, scale)` for a specific direct home/dock icon target:
 * - Hides the resting icon (`alpha = 0f`) while the flying return icon travels from screen center.
 * - Plays a crisp micro-settle (`0.93f -> 1.0f`) at the exact frame the flying icon lands in place.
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
            landingScale.snapTo(0.93f)
            landingScale.animateTo(
                targetValue = 1f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = 580f,
                ),
            )
        }
    }

    return (if (isHidden) 0f else 1f) to landingScale.value
}

/**
 * Shared Compose helper that plays a subtle tactile "receive & settle" spring pulse on a folder
 * icon / mini-cluster at the exact moment a returning app flies into it.
 */
@Composable
fun rememberFolderReturnPulse(folderContainerId: String): Float {
    val impact by AppLaunchTransitionManager.folderImpactEvent.collectAsState()
    val pulseScale = remember { Animatable(1f) }

    LaunchedEffect(impact?.first) {
        val current = impact ?: return@LaunchedEffect
        if (current.second == folderContainerId) {
            pulseScale.snapTo(0.91f)
            pulseScale.animateTo(
                targetValue = 1f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = 520f,
                ),
            )
        }
    }

    return pulseScale.value
}

/**
 * Full-screen touch-through Compose overlay rendering the center-origin return flight for every
 * app exit (both gesture navigation and 3-button / Back returns):
 * - Starts strictly at the exact center of the screen `(W/2, H/2)` right as the app closes.
 * - Flies along a single synchronized X+Y vector directly to the target icon or folder sub-slot:
 *   diagonal `/` (left-below / right-above), diagonal `\` (right-below / left-above), straight
 *   down `|` (center-below), or strictly UPWARD `↑` when the icon is in the upper half of the screen.
 * - For apps not visible on the active home screen (`TO_BOTTOM`), contracts smoothly from the
 *   center of the screen straight down toward the lower-center edge.
 */
@Composable
fun HomeReturnTransitionOverlay(modifier: Modifier = Modifier) {
    val context = LocalContext.current
    val density = LocalDensity.current
    val event by AppLaunchTransitionManager.returnEvent.collectAsState()
    val isDark = isSystemInDarkTheme()
    val surfaceColor = MaterialTheme.colorScheme.surfaceContainerHigh

    var overlaySize by remember { mutableStateOf(IntSize.Zero) }
    var overlayWindowOffset by remember { mutableStateOf(Offset.Zero) }
    var activeEvent by remember { mutableStateOf<ReturnTransitionEvent?>(null) }
    val progress = remember { Animatable(1f) }

    val iconBitmap = remember(event?.id, event?.packageName) {
        val pkg = event?.packageName?.takeIf { it.isNotBlank() } ?: return@remember null
        val iconPx = with(density) { 96.dp.roundToPx() }.coerceAtLeast(64)
        findCachedIconBitmapForPackage(context = context, packageName = pkg, px = iconPx)?.asImageBitmap()
    }

    DisposableEffect(Unit) {
        onDispose { AppLaunchTransitionManager.clearHiddenTarget() }
    }

    LaunchedEffect(event?.id) {
        val current = event ?: return@LaunchedEffect
        activeEvent = current
        val hideDirectTarget = current.kind == ReturnAnimationKind.TO_ICON &&
            current.surface != TargetSurface.HOME_FOLDER
        if (hideDirectTarget) {
            AppLaunchTransitionManager.setHiddenTarget(current.targetId)
        } else {
            AppLaunchTransitionManager.clearHiddenTarget()
        }

        progress.snapTo(0f)
        try {
            if (current.fromGestureContract) {
                // Brief handoff beat while SystemUI pulls the live app window into screen center.
                delay(42L)
            }
            val durationMs = if (current.kind == ReturnAnimationKind.TO_ICON) 275 else 235
            var folderNotified = false
            progress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = durationMs, easing = ReturnFlightEasing),
            ) {
                if (!folderNotified &&
                    current.kind == ReturnAnimationKind.TO_ICON &&
                    current.surface == TargetSurface.HOME_FOLDER &&
                    value >= 0.84f
                ) {
                    folderNotified = true
                    AppLaunchTransitionManager.notifyFolderImpact(current.folderContainerId)
                }
            }
            if (!folderNotified &&
                current.kind == ReturnAnimationKind.TO_ICON &&
                current.surface == TargetSurface.HOME_FOLDER
            ) {
                AppLaunchTransitionManager.notifyFolderImpact(current.folderContainerId)
            }
        } finally {
            if (hideDirectTarget) {
                AppLaunchTransitionManager.clearHiddenTarget(current.targetId)
            }
            if (activeEvent?.id == current.id) {
                activeEvent = null
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .onGloballyPositioned { coords ->
                if (coords.isAttached) {
                    overlaySize = coords.size
                    overlayWindowOffset = coords.positionInWindow()
                }
            },
    ) {
        val flying = activeEvent
        val p = progress.value
        if (flying != null && p < 0.998f && overlaySize.width > 0 && overlaySize.height > 0) {
            val localTargetBounds = TransitionBounds(
                left = (flying.targetBounds.left - overlayWindowOffset.x).roundToInt(),
                top = (flying.targetBounds.top - overlayWindowOffset.y).roundToInt(),
                right = (flying.targetBounds.right - overlayWindowOffset.x).roundToInt(),
                bottom = (flying.targetBounds.bottom - overlayWindowOffset.y).roundToInt(),
            )
            val minStartPx = with(density) {
                if (flying.kind == ReturnAnimationKind.TO_ICON) 104.dp.toPx() else 108.dp.toPx()
            }
            val targetMaxDim = maxOf(localTargetBounds.width, localTargetBounds.height).toFloat()
            val startSizePx = maxOf(minStartPx, targetMaxDim * 1.85f)

            val point = AppLaunchTransitionManager.interpolateReturnFlight(
                containerWidth = overlaySize.width.toFloat(),
                containerHeight = overlaySize.height.toFloat(),
                startSizePx = startSizePx,
                targetBounds = localTargetBounds,
                progress = p,
            )

            val widthDp = with(density) { point.width.coerceAtLeast(1f).toDp() }
            val heightDp = with(density) { point.height.coerceAtLeast(1f).toDp() }
            val topLeftX = (point.centerX - point.width * 0.5f).roundToInt()
            val topLeftY = (point.centerY - point.height * 0.5f).roundToInt()

            val pieceAlpha = when {
                flying.kind == ReturnAnimationKind.TO_BOTTOM -> {
                    val fadeIn = (p / 0.08f).coerceIn(0.65f, 1f)
                    val fadeOut = (1f - p).coerceIn(0f, 1f).pow(1.25f)
                    fadeIn * fadeOut
                }
                flying.surface == TargetSurface.HOME_FOLDER -> {
                    val fadeIn = (p / 0.10f).coerceIn(0.75f, 1f)
                    val tuckOut = if (p > 0.84f) (1f - (p - 0.84f) / 0.16f).coerceIn(0f, 1f) else 1f
                    fadeIn * tuckOut
                }
                else -> (p / 0.09f).coerceIn(0.80f, 1f)
            }

            // Soft app-window aura dissolves smoothly in the first half of the flight, leaving the crisp pure icon.
            val shellAlpha = if (flying.kind == ReturnAnimationKind.TO_ICON) {
                (1f - (p / 0.52f).coerceIn(0f, 1f)) * (if (isDark) 0.30f else 0.36f)
            } else {
                (1f - p).coerceIn(0f, 1f) * (if (isDark) 0.34f else 0.42f)
            }
            val shellCornerDp = with(density) { (minOf(point.width, point.height) * 0.28f).toDp() }
            val shellColor = if (isDark) surfaceColor else Color.White
            val elevationDp = ((1f - p) * 12f).coerceAtLeast(0f).dp

            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .offset { IntOffset(topLeftX, topLeftY) }
                    .size(width = widthDp, height = heightDp)
                    .graphicsLayer { alpha = pieceAlpha },
            ) {
                if (shellAlpha > 0.01f) {
                    val shellShape = RoundedCornerShape(shellCornerDp)
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .shadow(elevation = elevationDp, shape = shellShape, clip = false)
                            .clip(shellShape)
                            .background(shellColor.copy(alpha = shellAlpha)),
                    )
                }
                if (iconBitmap != null) {
                    Image(
                        bitmap = iconBitmap,
                        contentDescription = null,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    val fallbackShape = RoundedCornerShape(shellCornerDp)
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .clip(fallbackShape)
                            .background(shellColor.copy(alpha = if (isDark) 0.32f else 0.40f)),
                    )
                }
            }
        }
    }
}

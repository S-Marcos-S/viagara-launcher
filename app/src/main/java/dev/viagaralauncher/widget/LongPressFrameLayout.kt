// SPDX-License-Identifier: GPL-3.0-or-later
package dev.viagaralauncher.widget

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewGroup
import android.widget.AbsListView
import android.widget.FrameLayout
import kotlin.math.abs

/**
 * Wraps an embedded AppWidgetHostView so a genuine long-press (finger held still) starts
 * drag/edit mode even over scrollable or clickable child views (such as ListView or buttons
 * inside large widgets), while ordinary taps and internal widget scrolls pass through untouched.
 */
class LongPressFrameLayout(context: Context) : FrameLayout(context) {

    /** x/y are the press position in this view's local pixel coordinates. */
    var onLongPress: ((x: Float, y: Float) -> Unit)? = null

    /** Called with local view pixel coordinates once long-press drag starts and moves. */
    var onLongPressDragStart: ((x: Float, y: Float) -> Unit)? = null
    var onLongPressDragMove: ((x: Float, y: Float) -> Unit)? = null
    var onLongPressDragEnd: (() -> Unit)? = null
    var onLongPressDragCancel: (() -> Unit)? = null

    /**
     * When true, this widget is hosted inside a vertical Widget Stack pager. Vertical swipes
     * belong to the stack pager, so inner views must not lock parent interception until a
     * long-press drag actually fires.
     */
    var insideVerticalStack: Boolean = false

    /**
     * When true, this widget is hosted inside a horizontal Widget Stack pager (Minimalist home).
     * Horizontal swipes belong to the stack pager, while vertically scrollable widgets (such as
     * the agenda list) may still claim vertical scrolling until a horizontal swipe is detected.
     */
    var insideHorizontalStack: Boolean = false

    private val mainHandler = Handler(Looper.getMainLooper())
    private val touchSlop: Float = ViewConfiguration.get(context).scaledTouchSlop.toFloat()
    private val touchSlopSq: Float = touchSlop * touchSlop
    private val longPressTimeoutMs: Long = ViewConfiguration.getLongPressTimeout().toLong()

    private var activePointerId = MotionEvent.INVALID_POINTER_ID
    private var downTimeMs = 0L
    private var downX = 0f
    private var downY = 0f
    private var lastX = 0f
    private var lastY = 0f
    private var longPressPending = false
    private var longPressFired = false
    private var dispatchingSyntheticCancel = false
    private var touchInScrollableVertical = false
    private var touchInScrollableHorizontal = false
    private var disallowInterceptActive = false
    private var scrollAxisLocked = false
    private var horizontalAxisLocked = false

    private val longPressRunnable = Runnable {
        if (!longPressPending) return@Runnable
        longPressPending = false
        longPressFired = true
        disallowInterceptActive = true
        parent?.requestDisallowInterceptTouchEvent(true)
        dispatchCancelToChildren()
        onLongPress?.invoke(lastX, lastY)
        onLongPressDragStart?.invoke(lastX, lastY)
    }

    private fun cancelPendingLongPress() {
        longPressPending = false
        mainHandler.removeCallbacks(longPressRunnable)
    }

    private fun resetScrollTracking() {
        touchInScrollableVertical = false
        touchInScrollableHorizontal = false
        disallowInterceptActive = false
        scrollAxisLocked = false
        horizontalAxisLocked = false
    }

    override fun requestDisallowInterceptTouchEvent(disallowIntercept: Boolean) {
        if (disallowIntercept && !longPressFired) {
            if (insideVerticalStack && !touchInScrollableVertical) return
            if (insideHorizontalStack && horizontalAxisLocked) return
        }
        super.requestDisallowInterceptTouchEvent(disallowIntercept)
    }

    /**
     * Returns true if a visible child at local coordinates ([x], [y]) can currently scroll
     * vertically in the drag direction implied by [deltaY].
     */
    fun canChildScrollVerticallyAt(x: Float, y: Float, deltaY: Float): Boolean {
        val direction = when {
            deltaY < 0f -> 1   // Finger moving up -> scroll content down
            deltaY > 0f -> -1  // Finger moving down -> scroll content up
            else -> return false
        }
        return hasScrollableTargetInDirection(this, x, y, direction)
    }

    private fun hasScrollableTargetInDirection(
        view: View,
        x: Float,
        y: Float,
        direction: Int,
    ): Boolean {
        if (view.visibility != View.VISIBLE) return false
        if (view is ViewGroup) {
            val localX = x + view.scrollX
            val localY = y + view.scrollY
            for (i in view.childCount - 1 downTo 0) {
                val child = view.getChildAt(i)
                if (child.visibility != View.VISIBLE) continue
                if (localX >= child.left && localX < child.right &&
                    localY >= child.top && localY < child.bottom
                ) {
                    if (hasScrollableTargetInDirection(child, localX - child.left, localY - child.top, direction)) {
                        return true
                    }
                }
            }
        }
        if (view.canScrollVertically(direction)) return true
        if (view is AbsListView && view.canScrollList(direction)) return true
        return false
    }

    private fun hasScrollableTarget(
        view: View,
        x: Float,
        y: Float,
        vertical: Boolean,
    ): Boolean {
        if (view.visibility != View.VISIBLE) return false
        if (view is ViewGroup) {
            val localX = x + view.scrollX
            val localY = y + view.scrollY
            for (i in view.childCount - 1 downTo 0) {
                val child = view.getChildAt(i)
                if (child.visibility != View.VISIBLE) continue
                if (localX >= child.left && localX < child.right &&
                    localY >= child.top && localY < child.bottom
                ) {
                    if (hasScrollableTarget(child, localX - child.left, localY - child.top, vertical)) {
                        return true
                    }
                }
            }
        }
        if (vertical) {
            if (view.canScrollVertically(1) || view.canScrollVertically(-1)) return true
            if (view is AbsListView) {
                if (view.canScrollList(1) || view.canScrollList(-1)) return true
                val count = view.adapter?.count ?: 0
                if (count > 0 && count > view.childCount) return true
                if (view.childCount > 0) {
                    val firstChild = view.getChildAt(0)
                    val lastChild = view.getChildAt(view.childCount - 1)
                    if (view.firstVisiblePosition > 0 ||
                        firstChild.top < view.paddingTop ||
                        lastChild.bottom > view.height - view.paddingBottom
                    ) {
                        return true
                    }
                }
            }
        } else if (view.canScrollHorizontally(1) || view.canScrollHorizontally(-1)) {
            return true
        }
        return false
    }

    private fun dispatchCancelToChildren() {
        val now = SystemClock.uptimeMillis()
        val cancelEv = MotionEvent.obtain(downTimeMs, now, MotionEvent.ACTION_CANCEL, lastX, lastY, 0)
        dispatchingSyntheticCancel = true
        try {
            super.dispatchTouchEvent(cancelEv)
        } finally {
            dispatchingSyntheticCancel = false
            cancelEv.recycle()
        }
    }

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        if (dispatchingSyntheticCancel) {
            return super.dispatchTouchEvent(ev)
        }

        when (ev.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                cancelPendingLongPress()
                resetScrollTracking()
                longPressFired = false
                activePointerId = ev.getPointerId(0)
                downTimeMs = ev.downTime
                downX = ev.x
                downY = ev.y
                lastX = ev.x
                lastY = ev.y
                // Claim parent interception up front when touching a scrollable child (e.g. ListView)
                // so Compose vertical drag/drawer handlers do not steal ACTION_MOVE before the child scrolls.
                touchInScrollableVertical = hasScrollableTarget(this, ev.x, ev.y, vertical = true)
                touchInScrollableHorizontal = if (insideHorizontalStack || insideVerticalStack) {
                    false
                } else {
                    hasScrollableTarget(this, ev.x, ev.y, vertical = false)
                }
                disallowInterceptActive = touchInScrollableVertical || touchInScrollableHorizontal
                if (disallowInterceptActive) {
                    parent?.requestDisallowInterceptTouchEvent(true)
                }
                longPressPending = true
                mainHandler.postDelayed(longPressRunnable, longPressTimeoutMs)
                return super.dispatchTouchEvent(ev)
            }

            MotionEvent.ACTION_POINTER_DOWN -> {
                if (!longPressFired) {
                    cancelPendingLongPress()
                }
                return if (longPressFired) true else super.dispatchTouchEvent(ev)
            }

            MotionEvent.ACTION_MOVE -> {
                val idx = ev.findPointerIndex(activePointerId).let { if (it >= 0) it else 0 }
                lastX = ev.getX(idx)
                lastY = ev.getY(idx)

                if (longPressFired) {
                    onLongPressDragMove?.invoke(lastX, lastY)
                    return true
                }

                val dx = lastX - downX
                val dy = lastY - downY
                if (longPressPending && dx * dx + dy * dy > touchSlopSq) {
                    cancelPendingLongPress()
                }

                if (!scrollAxisLocked) {
                    val absDx = abs(dx)
                    val absDy = abs(dy)
                    val isHorizontalSwipe = absDx > touchSlop && absDx > absDy * 1.15f
                    if (isHorizontalSwipe) {
                        scrollAxisLocked = true
                        horizontalAxisLocked = true
                        // Release parent interception for horizontal swipes over vertically-only scrollable
                        // widgets (and all widgets inside a horizontal stack) so pagers can flip pages cleanly.
                        if ((insideHorizontalStack || !touchInScrollableHorizontal) && disallowInterceptActive) {
                            disallowInterceptActive = false
                            parent?.requestDisallowInterceptTouchEvent(false)
                        }
                        if (insideHorizontalStack) {
                            dispatchCancelToChildren()
                            return false
                        }
                    } else if (absDy > touchSlop && absDy > absDx * 1.15f) {
                        scrollAxisLocked = true
                    }
                } else if (insideHorizontalStack && horizontalAxisLocked) {
                    return false
                }
                return super.dispatchTouchEvent(ev)
            }

            MotionEvent.ACTION_POINTER_UP -> {
                if (longPressFired) {
                    val upIdx = ev.actionIndex
                    if (ev.getPointerId(upIdx) == activePointerId) {
                        longPressFired = false
                        activePointerId = MotionEvent.INVALID_POINTER_ID
                        resetScrollTracking()
                        onLongPressDragEnd?.invoke()
                    }
                    return true
                }
                return super.dispatchTouchEvent(ev)
            }

            MotionEvent.ACTION_UP -> {
                val wasHorizontalStackSwipe = insideHorizontalStack && horizontalAxisLocked
                cancelPendingLongPress()
                resetScrollTracking()
                val idx = ev.findPointerIndex(activePointerId).let { if (it >= 0) it else 0 }
                lastX = ev.getX(idx)
                lastY = ev.getY(idx)
                activePointerId = MotionEvent.INVALID_POINTER_ID
                if (longPressFired) {
                    longPressFired = false
                    onLongPressDragEnd?.invoke()
                    return true
                }
                if (wasHorizontalStackSwipe) {
                    return false
                }
                return super.dispatchTouchEvent(ev)
            }

            MotionEvent.ACTION_CANCEL -> {
                cancelPendingLongPress()
                resetScrollTracking()
                activePointerId = MotionEvent.INVALID_POINTER_ID
                if (longPressFired) {
                    longPressFired = false
                    (onLongPressDragCancel ?: onLongPressDragEnd)?.invoke()
                    return true
                }
                return super.dispatchTouchEvent(ev)
            }
        }

        return if (longPressFired) true else super.dispatchTouchEvent(ev)
    }

    override fun onInterceptTouchEvent(ev: MotionEvent): Boolean = longPressFired

    override fun onTouchEvent(event: MotionEvent): Boolean = true

    override fun onDetachedFromWindow() {
        cancelPendingLongPress()
        resetScrollTracking()
        if (longPressFired) {
            longPressFired = false
            activePointerId = MotionEvent.INVALID_POINTER_ID
            (onLongPressDragCancel ?: onLongPressDragEnd)?.invoke()
        }
        super.onDetachedFromWindow()
    }
}

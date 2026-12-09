// SPDX-License-Identifier: GPL-3.0-or-later
package dev.viagaralauncher.widget

import android.content.Context
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.MotionEvent
import android.view.ViewConfiguration
import android.widget.FrameLayout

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

    private val mainHandler = Handler(Looper.getMainLooper())
    private val touchSlopSq: Float = ViewConfiguration.get(context).scaledTouchSlop.let { (it * it).toFloat() }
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

    private val longPressRunnable = Runnable {
        if (!longPressPending) return@Runnable
        longPressPending = false
        longPressFired = true
        parent?.requestDisallowInterceptTouchEvent(true)
        dispatchCancelToChildren()
        onLongPress?.invoke(lastX, lastY)
        onLongPressDragStart?.invoke(lastX, lastY)
    }

    private fun cancelPendingLongPress() {
        longPressPending = false
        mainHandler.removeCallbacks(longPressRunnable)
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
                longPressFired = false
                activePointerId = ev.getPointerId(0)
                downTimeMs = ev.downTime
                downX = ev.x
                downY = ev.y
                lastX = ev.x
                lastY = ev.y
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

                if (longPressPending) {
                    val dx = lastX - downX
                    val dy = lastY - downY
                    if (dx * dx + dy * dy > touchSlopSq) {
                        cancelPendingLongPress()
                    }
                }
                return super.dispatchTouchEvent(ev)
            }

            MotionEvent.ACTION_POINTER_UP -> {
                if (longPressFired) {
                    val upIdx = ev.actionIndex
                    if (ev.getPointerId(upIdx) == activePointerId) {
                        longPressFired = false
                        activePointerId = MotionEvent.INVALID_POINTER_ID
                        onLongPressDragEnd?.invoke()
                    }
                    return true
                }
                return super.dispatchTouchEvent(ev)
            }

            MotionEvent.ACTION_UP -> {
                cancelPendingLongPress()
                val idx = ev.findPointerIndex(activePointerId).let { if (it >= 0) it else 0 }
                lastX = ev.getX(idx)
                lastY = ev.getY(idx)
                activePointerId = MotionEvent.INVALID_POINTER_ID
                if (longPressFired) {
                    longPressFired = false
                    onLongPressDragEnd?.invoke()
                    return true
                }
                return super.dispatchTouchEvent(ev)
            }

            MotionEvent.ACTION_CANCEL -> {
                cancelPendingLongPress()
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
        super.onDetachedFromWindow()
    }
}

// SPDX-License-Identifier: GPL-3.0-or-later
package dev.viagaralauncher.widget

import android.content.Context
import android.view.GestureDetector
import android.view.MotionEvent
import android.widget.FrameLayout

/**
 * Wraps an embedded AppWidgetHostView so a genuine long-press (finger held still) opens our
 * edit menu, while an ordinary tap or drag still reaches the widget underneath untouched.
 *
 * A plain Compose pointerInput long-press detector can't do this: once it starts tracking a
 * gesture it owns the whole touch stream, so the widget's own buttons (play/pause, a weather
 * tap-to-open) would stop working. This mirrors how scrollable containers arbitrate gestures
 * with their children: don't intercept on ACTION_DOWN, keep watching via onInterceptTouchEvent,
 * and only steal the stream once our own long-press timer actually fires.
 */
class LongPressFrameLayout(context: Context) : FrameLayout(context) {

    /** x/y are the press position in this view's local pixel coordinates. */
    var onLongPress: ((x: Float, y: Float) -> Unit)? = null

    /** Called with local view pixel coordinates once long-press drag starts and moves. */
    var onLongPressDragStart: ((x: Float, y: Float) -> Unit)? = null
    var onLongPressDragMove: ((x: Float, y: Float) -> Unit)? = null
    var onLongPressDragEnd: (() -> Unit)? = null
    var onLongPressDragCancel: (() -> Unit)? = null

    private var longPressFired = false
    private var lastX = 0f
    private var lastY = 0f

    private val gestureDetector = GestureDetector(
        context,
        object : GestureDetector.SimpleOnGestureListener() {
            override fun onLongPress(e: MotionEvent) {
                longPressFired = true
                onLongPress?.invoke(e.x, e.y)
                onLongPressDragStart?.invoke(e.x, e.y)
            }
        },
    )

    override fun dispatchTouchEvent(ev: MotionEvent): Boolean {
        lastX = ev.x
        lastY = ev.y
        if (ev.actionMasked == MotionEvent.ACTION_DOWN) {
            parent?.requestDisallowInterceptTouchEvent(true)
            longPressFired = false
        }
        val handled = super.dispatchTouchEvent(ev)
        if (longPressFired) {
            when (ev.actionMasked) {
                MotionEvent.ACTION_MOVE -> onLongPressDragMove?.invoke(lastX, lastY)
                MotionEvent.ACTION_UP -> {
                    longPressFired = false
                    onLongPressDragEnd?.invoke()
                }
                MotionEvent.ACTION_CANCEL -> {
                    longPressFired = false
                    (onLongPressDragCancel ?: onLongPressDragEnd)?.invoke()
                }
            }
        }
        return handled
    }

    override fun onInterceptTouchEvent(ev: MotionEvent): Boolean {
        if (ev.actionMasked == MotionEvent.ACTION_DOWN) {
            longPressFired = false
        }
        gestureDetector.onTouchEvent(ev)
        return longPressFired
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        gestureDetector.onTouchEvent(event)
        if (event.actionMasked == MotionEvent.ACTION_UP || event.actionMasked == MotionEvent.ACTION_CANCEL) {
            longPressFired = false
        }
        return true
    }
}
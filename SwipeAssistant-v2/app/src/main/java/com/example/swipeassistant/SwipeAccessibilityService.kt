package com.example.swipeassistant

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Path
import android.os.Build
import android.view.accessibility.AccessibilityEvent

class SwipeAccessibilityService : AccessibilityService() {
    companion object {
        const val ACTION_SWIPE_ONCE = "com.example.swipeassistant.SWIPE_ONCE"
        private const val TINDER_PACKAGE = "com.tinder"
        private const val INTERNAL_PERMISSION =
            "com.example.swipeassistant.permission.INTERNAL_BROADCAST"
    }

    private val requestLock = Any()
    private var swipePending = false
    private var receiverRegistered = false

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == ACTION_SWIPE_ONCE) {
                synchronized(requestLock) {
                    // A boolean queue intentionally coalesces rapid taps into one gesture.
                    swipePending = true
                }
            }
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        val filter = IntentFilter(ACTION_SWIPE_ONCE)
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            registerReceiver(receiver, filter, INTERNAL_PERMISSION, null)
        }
        receiverRegistered = true
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event?.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        if (event.packageName?.toString() != TINDER_PACKAGE) return

        val shouldSwipe = synchronized(requestLock) {
            if (swipePending) {
                swipePending = false
                true
            } else {
                false
            }
        }
        if (shouldSwipe) performSingleRightSwipe()
    }

    private fun performSingleRightSwipe() {
        val metrics = resources.displayMetrics
        val path = Path().apply {
            moveTo(metrics.widthPixels * 0.28f, metrics.heightPixels * 0.52f)
            lineTo(metrics.widthPixels * 0.78f, metrics.heightPixels * 0.52f)
        }
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0, 350))
            .build()

        dispatchGesture(gesture, null, null)
    }

    override fun onInterrupt() {
        synchronized(requestLock) { swipePending = false }
    }

    override fun onDestroy() {
        if (receiverRegistered) {
            try { unregisterReceiver(receiver) } catch (_: IllegalArgumentException) { }
            receiverRegistered = false
        }
        synchronized(requestLock) { swipePending = false }
        super.onDestroy()
    }
}

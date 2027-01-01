package com.example.swipeassistant

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Path
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.accessibility.AccessibilityEvent

class SwipeAccessibilityService : AccessibilityService() {
    companion object {
        const val ACTION_START_AUTO = "com.example.swipeassistant.START_AUTO"
        const val ACTION_STOP_AUTO = "com.example.swipeassistant.STOP_AUTO"
        private const val TINDER_PACKAGE = "com.tinder"
        private const val INTERNAL_PERMISSION =
            "com.example.swipeassistant.permission.INTERNAL_BROADCAST"
        private const val SWIPE_INTERVAL_MS = 6000L
    }

    private val handler = Handler(Looper.getMainLooper())
    private val requestLock = Any()
    private var autoSwipeRequested = false
    private var tinderIsForeground = false
    private var receiverRegistered = false

    private val swipeLoop = object : Runnable {
        override fun run() {
            if (!autoSwipeRequested || !tinderIsForeground) return
            performSingleRightSwipe()
            handler.postDelayed(this, SWIPE_INTERVAL_MS)
        }
    }

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                ACTION_START_AUTO -> {
                    autoSwipeRequested = true
                    if (tinderIsForeground) scheduleLoopNow()
                }
                ACTION_STOP_AUTO -> stopAutomaticSwiping()
            }
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        val filter = IntentFilter().apply {
            addAction(ACTION_START_AUTO)
            addAction(ACTION_STOP_AUTO)
        }
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            registerReceiver(receiver, filter, INTERNAL_PERMISSION, null)
        }
        receiverRegistered = true
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event?.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val isTinder = event.packageName?.toString() == TINDER_PACKAGE
        tinderIsForeground = isTinder

        if (!isTinder) {
            handler.removeCallbacks(swipeLoop)
            return
        }
        if (autoSwipeRequested) scheduleLoopNow()
    }

    private fun scheduleLoopNow() {
        handler.removeCallbacks(swipeLoop)
        handler.postDelayed(swipeLoop, 1500L)
    }

    private fun stopAutomaticSwiping() {
        autoSwipeRequested = false
        handler.removeCallbacks(swipeLoop)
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
        stopAutomaticSwiping()
    }

    override fun onDestroy() {
        stopAutomaticSwiping()
        if (receiverRegistered) {
            try { unregisterReceiver(receiver) } catch (_: IllegalArgumentException) { }
            receiverRegistered = false
        }
        super.onDestroy()
    }
}

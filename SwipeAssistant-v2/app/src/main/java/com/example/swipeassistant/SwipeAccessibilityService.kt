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
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo

class SwipeAccessibilityService : AccessibilityService() {
    companion object {
        const val ACTION_START_AUTO = "com.example.swipeassistant.START_AUTO"
        const val ACTION_STOP_AUTO = "com.example.swipeassistant.STOP_AUTO"
        const val ACTION_UPDATE_INTERVAL = "com.example.swipeassistant.UPDATE_INTERVAL"
        const val EXTRA_INTERVAL = "interval_ms"
        private const val TAG = "SwipeAssistant"
        private const val TINDER_PACKAGE = "com.tinder"
        private const val INTERNAL_PERMISSION = "com.example.swipeassistant.permission.INTERNAL_BROADCAST"
        private const val DEFAULT_INTERVAL_MS = 500L
        private const val MIN_INTERVAL_MS = 350L
        private const val MAX_INTERVAL_MS = 30000L
        private const val PREFS = "swipe_assistant"
        private const val KEY_HISTORY = "swipe_history"
    }

    private val handler = Handler(Looper.getMainLooper())
    private var autoSwipeRequested = false
    private var tinderIsForeground = false
    private var receiverRegistered = false
    private var gestureInProgress = false
    private var swipeIntervalMs = DEFAULT_INTERVAL_MS

    private val swipeLoop = object : Runnable {
        override fun run() {
            if (!autoSwipeRequested || !tinderIsForeground) return
            if (!gestureInProgress) performSingleRightSwipe()
            handler.postDelayed(this, swipeIntervalMs)
        }
    }

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                ACTION_START_AUTO -> {
                    swipeIntervalMs = intent.getLongExtra(EXTRA_INTERVAL, DEFAULT_INTERVAL_MS)
                        .coerceIn(MIN_INTERVAL_MS, MAX_INTERVAL_MS)
                    autoSwipeRequested = true
                    if (tinderIsForeground) scheduleLoopNow()
                    Log.i(TAG, "Auto-swipe requested; Tinder foreground=$tinderIsForeground")
                }
                ACTION_UPDATE_INTERVAL -> {
                    swipeIntervalMs = intent.getLongExtra(EXTRA_INTERVAL, DEFAULT_INTERVAL_MS)
                        .coerceIn(MIN_INTERVAL_MS, MAX_INTERVAL_MS)
                    if (autoSwipeRequested && tinderIsForeground) scheduleLoopNow()
                }
                ACTION_STOP_AUTO -> stopAutomaticSwiping()
            }
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        swipeIntervalMs = getSharedPreferences(PREFS, MODE_PRIVATE)
            .getInt("interval_ms", 500).toLong()
        val filter = IntentFilter().apply {
            addAction(ACTION_START_AUTO)
            addAction(ACTION_STOP_AUTO)
            addAction(ACTION_UPDATE_INTERVAL)
        }
        if (Build.VERSION.SDK_INT >= 33) {
            registerReceiver(receiver, filter, Context.RECEIVER_NOT_EXPORTED)
        } else {
            registerReceiver(receiver, filter, INTERNAL_PERMISSION, null)
        }
        receiverRegistered = true
        Log.i(TAG, "Accessibility service connected")
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        if (event.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED &&
            event.eventType != AccessibilityEvent.TYPE_WINDOWS_CHANGED) return

        val packageName = event.packageName?.toString()
        val isTinder = packageName == TINDER_PACKAGE
        if (tinderIsForeground != isTinder) {
            tinderIsForeground = isTinder
            Log.i(TAG, "Tinder foreground=$tinderIsForeground package=$packageName")
        }
        if (!isTinder) {
            handler.removeCallbacks(swipeLoop)
            return
        }
        if (autoSwipeRequested) scheduleLoopNow()
    }

    private fun scheduleLoopNow() {
        handler.removeCallbacks(swipeLoop)
        handler.postDelayed(swipeLoop, 1200L)
    }

    private fun stopAutomaticSwiping() {
        autoSwipeRequested = false
        handler.removeCallbacks(swipeLoop)
        Log.i(TAG, "Auto-swipe stopped")
    }

    private fun performSingleRightSwipe() {
        if (gestureInProgress || !autoSwipeRequested || !tinderIsForeground) return

        val metrics = resources.displayMetrics
        val width = metrics.widthPixels.toFloat()
        val height = metrics.heightPixels.toFloat()

        // Start over the centre area of the profile card and move clearly to the right.
        val path = Path().apply {
            moveTo(width * 0.42f, height * 0.50f)
            lineTo(width * 0.94f, height * 0.50f)
        }
        // Capture the profile currently on screen BEFORE swiping; after the gesture
        // completes Tinder may already have advanced to the next profile.
        val profileBeforeSwipe = captureVisibleProfileDetails()
        val gesture = GestureDescription.Builder()
            .addStroke(GestureDescription.StrokeDescription(path, 0, 220L))
            .build()

        gestureInProgress = true
        val accepted = dispatchGesture(gesture, object : GestureResultCallback() {
            override fun onCompleted(gestureDescription: GestureDescription?) {
                gestureInProgress = false
                recordCompletedSwipe(profileBeforeSwipe)
                Log.d(TAG, "Right-swipe gesture completed")
            }

            override fun onCancelled(gestureDescription: GestureDescription?) {
                gestureInProgress = false
                Log.w(TAG, "Right-swipe gesture cancelled")
            }
        }, null)

        if (!accepted) {
            gestureInProgress = false
            Log.w(TAG, "Android rejected swipe gesture dispatch")
        }
    }

    private fun captureVisibleProfileDetails(): Pair<String, String> {
        val texts = mutableListOf<String>()
        fun walk(node: AccessibilityNodeInfo?) {
            if (node == null) return
            val value = (node.text?.toString() ?: node.contentDescription?.toString())
                ?.trim()?.replace(Regex("\\s+"), " ")
            if (!value.isNullOrBlank() && value.length <= 100 && value !in texts) texts.add(value)
            for (i in 0 until node.childCount) walk(node.getChild(i))
        }
        try { walk(rootInActiveWindow) } catch (e: Exception) {
            Log.w(TAG, "Could not read visible Tinder profile text", e)
        }
        val filtered = texts.filterNot {
            it.equals("like", true) || it.equals("nope", true) ||
            it.equals("super like", true) || it.equals("boost", true) ||
            it.equals("rewind", true) || it.equals("share", true) ||
            it.equals("report", true) || it.equals("block", true)
        }
        // Tinder may not expose profile fields through its accessibility tree.
        // Keep uncertain fields blank rather than mislabel unrelated UI text.
        val name = filtered.firstOrNull { it.matches(Regex("^[\\p{L}][\\p{L} .'-]{1,39}(,?\\s*\\d{2})?$")) } ?: ""
        val location = filtered.firstOrNull {
            it != name && (it.contains("km", true) || it.contains("miles", true) ||
                it.contains("away", true) || it.contains(" • "))
        } ?: ""
        return Pair(name, location)
    }

    private fun recordCompletedSwipe(profile: Pair<String, String>) {
        val prefs = getSharedPreferences(PREFS, MODE_PRIVATE)
        val old = prefs.getString(KEY_HISTORY, "") ?: ""
        val safeName = profile.first.replace("|", " ").replace("\\n", " ")
        val safeLocation = profile.second.replace("|", " ").replace("\\n", " ")
        val entry = "${System.currentTimeMillis()}|$safeName|$safeLocation"
        val lines = old.lines().filter { it.isNotBlank() }
        prefs.edit().putString(KEY_HISTORY, (lines + entry).joinToString("\\n")).apply()
    }

    override fun onInterrupt() {
        stopAutomaticSwiping()
    }

    override fun onDestroy() {
        stopAutomaticSwiping()
        if (receiverRegistered) {
            try {
                unregisterReceiver(receiver)
            } catch (_: IllegalArgumentException) {
            }
            receiverRegistered = false
        }
        super.onDestroy()
    }
}

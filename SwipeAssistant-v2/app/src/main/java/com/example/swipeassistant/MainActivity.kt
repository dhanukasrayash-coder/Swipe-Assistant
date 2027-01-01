package com.example.swipeassistant

import android.app.Activity
import android.content.ComponentName
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.ViewGroup
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : Activity() {
    private val prefs by lazy { getSharedPreferences(PREFS, MODE_PRIVATE) }
    private var intervalMs = 500

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        intervalMs = prefs.getInt(KEY_INTERVAL_MS, prefs.getInt(KEY_INTERVAL_SECONDS, 6) * 1000).coerceIn(350, 30000)
        showHome()
    }

    private fun baseLayout(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER_HORIZONTAL
        setPadding(32, 36, 32, 28)
    }

    private fun addButton(layout: LinearLayout, label: String, action: () -> Unit) {
        layout.addView(Button(this).apply {
            text = label
            setOnClickListener { action() }
        }, LinearLayout.LayoutParams(-1, -2).apply { topMargin = 10 })
    }

    private fun showHome() {
        val layout = baseLayout()
        layout.addView(TextView(this).apply {
            text = "Swipe Assistant"
            textSize = 27f
            gravity = Gravity.CENTER
        })
        layout.addView(TextView(this).apply {
            text = "Automatic right swipe pauses when Tinder is not in the foreground."
            textSize = 15f
            gravity = Gravity.CENTER
            setPadding(0, 18, 0, 18)
        })
        addButton(layout, "ENABLE ACCESSIBILITY SERVICE") {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }
        addButton(layout, "START AUTO SWIPE") { startAutomaticSwiping() }
        addButton(layout, "STOP AUTO SWIPE") { stopAutomaticSwiping() }

        val intervalLabel = TextView(this).apply {
            textSize = 19f
            gravity = Gravity.CENTER
            setPadding(0, 22, 0, 4)
        }
        fun refreshInterval() { intervalLabel.text = "Swipe interval: $intervalMs ms (${String.format(Locale.US, "%.2f", 1000.0 / intervalMs)} swipes/sec max)" }
        refreshInterval()
        layout.addView(intervalLabel)
        val controls = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        controls.addView(Button(this).apply {
            text = "−  50 ms"
            setOnClickListener {
                intervalMs = (intervalMs - 50).coerceAtLeast(350)
                saveInterval()
                refreshInterval()
            }
        }, LinearLayout.LayoutParams(0, -2, 1f))
        controls.addView(Button(this).apply {
            text = "+  50 ms"
            setOnClickListener {
                intervalMs = (intervalMs + 50).coerceAtMost(30000)
                saveInterval()
                refreshInterval()
            }
        }, LinearLayout.LayoutParams(0, -2, 1f).apply { leftMargin = 8 })
        layout.addView(controls)
        layout.addView(TextView(this).apply {
            text = "Set 350 ms to 30 seconds. 500 ms targets about 2 swipes/sec; 350 ms targets about 2.8/sec. Tinder may process profiles more slowly."
            textSize = 12f
            gravity = Gravity.CENTER
            setPadding(0, 8, 0, 10)
        })
        addButton(layout, "VIEW SWIPE HISTORY") { showHistory() }
        setContentView(layout)
    }

    private fun saveInterval() {
        prefs.edit().putInt(KEY_INTERVAL_MS, intervalMs).apply()
        sendBroadcast(Intent(SwipeAccessibilityService.ACTION_UPDATE_INTERVAL)
            .setPackage(packageName).putExtra(SwipeAccessibilityService.EXTRA_INTERVAL, intervalMs.toLong()))
    }

    private fun showHistory() {
        val root = baseLayout()
        root.addView(TextView(this).apply {
            text = "Swipe History"
            textSize = 26f
            gravity = Gravity.CENTER
        })
        val entries = (prefs.getString(KEY_HISTORY, "") ?: "")
            .lines().mapNotNull { line ->
                val parts = line.split("|", limit = 3)
                val timestamp = parts.firstOrNull()?.trim()?.toLongOrNull() ?: return@mapNotNull null
                Triple(timestamp, parts.getOrNull(1).orEmpty(), parts.getOrNull(2).orEmpty())
            }.reversed()
        root.addView(TextView(this).apply {
            text = "Total completed swipes: ${entries.size}"
            textSize = 17f
            gravity = Gravity.CENTER
            setPadding(0, 12, 0, 12)
        })

        val list = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(4, 4, 4, 4)
        }
        if (entries.isEmpty()) {
            list.addView(TextView(this).apply {
                text = "No completed swipes recorded yet."
                textSize = 15f
                gravity = Gravity.CENTER
                setPadding(0, 24, 0, 24)
            })
        } else {
            entries.forEachIndexed { index, timestamp ->
                list.addView(TextView(this).apply {
                    text = "${entries.size - index}.  " +
                        SimpleDateFormat("dd MMM yyyy, hh:mm:ss a", Locale.getDefault()).format(Date(timestamp)) +
                        "\\nName: " + (entries[index].second.ifBlank { "Not available from Tinder accessibility data" }) +
                        "\\nLocation: " + (entries[index].third.ifBlank { "Not available from Tinder accessibility data" }) +
                        "\\nRight-swipe gesture completed"
                    textSize = 14f
                    setPadding(8, 11, 8, 11)
                })
                if (index != entries.lastIndex) {
                    list.addView(android.view.View(this).apply {
                        setBackgroundColor(0xFFE0E0E0.toInt())
                    }, LinearLayout.LayoutParams(-1, 1))
                }
            }
        }
        val scroll = ScrollView(this).apply {
            isFillViewport = true
            addView(list, ViewGroup.LayoutParams(-1, -2))
        }
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))
        addButton(root, "CLEAR HISTORY") {
            prefs.edit().remove(KEY_HISTORY).apply()
            Toast.makeText(this, "Swipe history cleared.", Toast.LENGTH_SHORT).show()
            showHistory()
        }
        addButton(root, "BACK") { showHome() }
        setContentView(root)
    }

    private fun startAutomaticSwiping() {
        if (!isOurAccessibilityServiceEnabled()) {
            Toast.makeText(this, "Enable Swipe Assistant in Android Accessibility settings first.", Toast.LENGTH_LONG).show()
            return
        }
        val launchIntent = packageManager.getLaunchIntentForPackage(TINDER_PACKAGE)
        if (launchIntent == null) {
            Toast.makeText(this, "Tinder is not installed.", Toast.LENGTH_LONG).show()
            return
        }
        sendBroadcast(Intent(SwipeAccessibilityService.ACTION_START_AUTO).setPackage(packageName)
            .putExtra(SwipeAccessibilityService.EXTRA_INTERVAL, intervalMs.toLong()))
        launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        Handler(Looper.getMainLooper()).postDelayed({ startActivity(launchIntent) }, 300)
        Toast.makeText(this, "Automatic swiping started.", Toast.LENGTH_LONG).show()
    }

    private fun stopAutomaticSwiping() {
        sendBroadcast(Intent(SwipeAccessibilityService.ACTION_STOP_AUTO).setPackage(packageName))
        Toast.makeText(this, "Automatic swiping stopped.", Toast.LENGTH_SHORT).show()
    }

    private fun isOurAccessibilityServiceEnabled(): Boolean {
        val enabled = Settings.Secure.getInt(contentResolver, Settings.Secure.ACCESSIBILITY_ENABLED, 0) == 1
        if (!enabled) return false
        val enabledServices = Settings.Secure.getString(contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES) ?: return false
        val component = ComponentName(this, SwipeAccessibilityService::class.java).flattenToString()
        return enabledServices.split(':').any { it.equals(component, ignoreCase = true) }
    }

    companion object {
        private const val TINDER_PACKAGE = "com.tinder"
        private const val PREFS = "swipe_assistant"
        private const val KEY_INTERVAL_MS = "interval_ms"
        private const val KEY_INTERVAL_SECONDS = "interval_seconds"
        private const val KEY_HISTORY = "swipe_history"
    }
}

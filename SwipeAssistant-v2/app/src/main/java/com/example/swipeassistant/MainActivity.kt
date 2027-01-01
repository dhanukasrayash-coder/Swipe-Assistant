package com.example.swipeassistant

import android.app.Activity
import android.content.ComponentName
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : Activity() {
    private val prefs by lazy { getSharedPreferences(PREFS, MODE_PRIVATE) }
    private var intervalSeconds = 6

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        intervalSeconds = prefs.getInt(KEY_INTERVAL, 6).coerceIn(2, 30)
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
        fun refreshInterval() { intervalLabel.text = "Swipe interval: $intervalSeconds seconds" }
        refreshInterval()
        layout.addView(intervalLabel)
        val controls = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        controls.addView(Button(this).apply {
            text = "−  Decrease"
            setOnClickListener {
                intervalSeconds = (intervalSeconds - 1).coerceAtLeast(2)
                saveInterval()
                refreshInterval()
            }
        }, LinearLayout.LayoutParams(0, -2, 1f))
        controls.addView(Button(this).apply {
            text = "+  Increase"
            setOnClickListener {
                intervalSeconds = (intervalSeconds + 1).coerceAtMost(30)
                saveInterval()
                refreshInterval()
            }
        }, LinearLayout.LayoutParams(0, -2, 1f).apply { leftMargin = 8 })
        layout.addView(controls)
        layout.addView(TextView(this).apply {
            text = "Choose between 2 and 30 seconds. A longer interval means slower swiping."
            textSize = 12f
            gravity = Gravity.CENTER
            setPadding(0, 8, 0, 10)
        })
        addButton(layout, "VIEW SWIPE HISTORY") { showHistory() }
        setContentView(layout)
    }

    private fun saveInterval() {
        prefs.edit().putInt(KEY_INTERVAL, intervalSeconds).apply()
        sendBroadcast(Intent(SwipeAccessibilityService.ACTION_UPDATE_INTERVAL)
            .setPackage(packageName).putExtra(SwipeAccessibilityService.EXTRA_INTERVAL, intervalSeconds * 1000L))
    }

    private fun showHistory() {
        val layout = baseLayout()
        layout.addView(TextView(this).apply {
            text = "Swipe History"
            textSize = 26f
            gravity = Gravity.CENTER
        })
        val entries = prefs.getString(KEY_HISTORY, "")!!.lines().filter { it.isNotBlank() }.reversed()
        layout.addView(TextView(this).apply {
            text = "Total swipe gestures sent: ${entries.size}"
            textSize = 17f
            gravity = Gravity.CENTER
            setPadding(0, 18, 0, 18)
        })
        if (entries.isEmpty()) {
            layout.addView(TextView(this).apply {
                text = "No swipes recorded yet."
                textSize = 15f
                gravity = Gravity.CENTER
            })
        } else {
            entries.take(500).forEachIndexed { index, entry ->
                val timestamp = entry.toLongOrNull()
                val display = timestamp?.let {
                    SimpleDateFormat("dd MMM yyyy, hh:mm:ss a", Locale.getDefault()).format(Date(it))
                } ?: entry
                layout.addView(TextView(this).apply {
                    text = "${entries.size - index}.  $display  •  Right swipe sent"
                    textSize = 14f
                    setPadding(8, 10, 8, 10)
                })
            }
        }
        addButton(layout, "CLEAR HISTORY") {
            prefs.edit().remove(KEY_HISTORY).apply()
            Toast.makeText(this, "Swipe history cleared.", Toast.LENGTH_SHORT).show()
            showHistory()
        }
        addButton(layout, "BACK") { showHome() }
        setContentView(layout)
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
            .putExtra(SwipeAccessibilityService.EXTRA_INTERVAL, intervalSeconds * 1000L))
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
        private const val KEY_INTERVAL = "interval_seconds"
        private const val KEY_HISTORY = "swipe_history"
    }
}

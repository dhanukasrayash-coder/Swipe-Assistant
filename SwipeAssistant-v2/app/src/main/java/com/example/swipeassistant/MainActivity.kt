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

class MainActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(36, 48, 36, 48)
        }

        layout.addView(TextView(this).apply {
            text = "Swipe Assistant 3.0"
            textSize = 26f
            gravity = Gravity.CENTER
        })

        layout.addView(TextView(this).apply {
            text = "Start automatic right-swiping in Tinder. Swiping pauses when Tinder is not in the foreground. Return here and tap STOP to end it."
            textSize = 16f
            gravity = Gravity.CENTER
            setPadding(0, 24, 0, 24)
        })

        layout.addView(Button(this).apply {
            text = "Enable Accessibility Service"
            setOnClickListener {
                startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            }
        })

        layout.addView(Button(this).apply {
            text = "START AUTO SWIPE"
            setOnClickListener { startAutomaticSwiping() }
        })

        layout.addView(Button(this).apply {
            text = "STOP AUTO SWIPE"
            setOnClickListener { stopAutomaticSwiping() }
        })

        layout.addView(TextView(this).apply {
            text = "Swipe interval: approximately 6 seconds. Only starts after Tinder opens. Stop by returning to this app and tapping STOP, or by leaving Tinder."
            textSize = 13f
            gravity = Gravity.CENTER
            setPadding(0, 24, 0, 0)
        })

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

        sendBroadcast(
            Intent(SwipeAccessibilityService.ACTION_START_AUTO).setPackage(packageName)
        )
        launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        Handler(Looper.getMainLooper()).postDelayed({
            startActivity(launchIntent)
        }, 300)
        Toast.makeText(this, "Automatic swiping started. Return here and tap STOP to end.", Toast.LENGTH_LONG).show()
    }

    private fun stopAutomaticSwiping() {
        sendBroadcast(
            Intent(SwipeAccessibilityService.ACTION_STOP_AUTO).setPackage(packageName)
        )
        Toast.makeText(this, "Automatic swiping stopped.", Toast.LENGTH_SHORT).show()
    }

    private fun isOurAccessibilityServiceEnabled(): Boolean {
        val enabled = Settings.Secure.getInt(
            contentResolver,
            Settings.Secure.ACCESSIBILITY_ENABLED,
            0
        ) == 1
        if (!enabled) return false

        val enabledServices = Settings.Secure.getString(
            contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ) ?: return false
        val ourComponent = ComponentName(this, SwipeAccessibilityService::class.java).flattenToString()
        return enabledServices.split(':').any { it.equals(ourComponent, ignoreCase = true) }
    }

    companion object {
        private const val TINDER_PACKAGE = "com.tinder"
    }
}

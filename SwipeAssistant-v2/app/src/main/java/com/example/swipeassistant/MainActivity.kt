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
            text = "Swipe Assistant 2.1"
            textSize = 26f
            gravity = Gravity.CENTER
        })

        layout.addView(TextView(this).apply {
            text = "Tap once to open Tinder and request exactly one right-swipe. No automatic or repeated swiping."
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
            text = "Open Tinder & Swipe Right Once"
            setOnClickListener { requestOneSwipe() }
        })

        layout.addView(TextView(this).apply {
            text = "Only use this when you personally choose to like the currently visible profile."
            textSize = 13f
            gravity = Gravity.CENTER
            setPadding(0, 24, 0, 0)
        })

        setContentView(layout)
    }

    private fun requestOneSwipe() {
        val launchIntent = packageManager.getLaunchIntentForPackage(TINDER_PACKAGE)
        if (launchIntent == null) {
            Toast.makeText(this, "Tinder is not installed.", Toast.LENGTH_LONG).show()
            return
        }

        if (!isOurAccessibilityServiceEnabled()) {
            Toast.makeText(this, "Enable Swipe Assistant in Android Accessibility settings first.", Toast.LENGTH_LONG).show()
            return
        }

        sendBroadcast(
            Intent(SwipeAccessibilityService.ACTION_SWIPE_ONCE)
                .setPackage(packageName)
        )
        launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        // Give the accessibility service time to receive the private one-shot request
        // before Tinder's foreground window event arrives.
        Handler(Looper.getMainLooper()).postDelayed({
            startActivity(launchIntent)
        }, 300)
        Toast.makeText(this, "One swipe requested. Tinder will open first.", Toast.LENGTH_SHORT).show()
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

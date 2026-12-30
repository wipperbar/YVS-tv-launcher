// === [БЛОК 1: ПЕРЕХВАТ КНОПКИ «ДОМИК» И АВТОЗАПУСК ПРИ ВКЛЮЧЕНИИ ТВ] ===
package com.yvs.tvlauncher

import android.accessibilityservice.AccessibilityService
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Handler
import android.os.Looper
import android.view.KeyEvent
import android.view.accessibility.AccessibilityEvent

class HomeButtonService : AccessibilityService() {

    private val handler = Handler(Looper.getMainLooper())
    private var lastTriggerTime = 0L

    private val stockLaunchers = setOf(
        "com.google.android.tvlauncher",
        "com.google.android.apps.tv.launcherx",
        "com.mitv.tvhome.atv",
        "com.xiaomi.mitv.tvhome",
        "com.xiaomi.tv.launcher"
    )

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == Intent.ACTION_SCREEN_ON || intent?.action == Intent.ACTION_USER_PRESENT) {
                triggerHomeWithRetry()
            }
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_USER_PRESENT)
        }
        registerReceiver(screenReceiver, filter)
    }

    override fun onDestroy() {
        try {
            unregisterReceiver(screenReceiver)
        } catch (_: Exception) {
        }
        super.onDestroy()
    }

    override fun onKeyEvent(event: KeyEvent): Boolean {
        if (event.keyCode == KeyEvent.KEYCODE_HOME) {
            if (event.action == KeyEvent.ACTION_UP) {
                triggerHomeWithRetry()
            }
            return true
        }
        return super.onKeyEvent(event)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val pkg = event?.packageName?.toString() ?: return
        if (stockLaunchers.contains(pkg)) {
            val now = System.currentTimeMillis()
            if (now - lastTriggerTime > 350L) {
                lastTriggerTime = now
                triggerHomeWithRetry()
            }
        }
    }

    override fun onInterrupt() {
    }

    private fun triggerHomeWithRetry() {
        launchOwnHome()
        handler.postDelayed({ launchOwnHome() }, 180L)
        handler.postDelayed({ launchOwnHome() }, 450L)
    }

    private fun launchOwnHome() {
        try {
            val intent = Intent(this, MainActivity::class.java).apply {
                action = Intent.ACTION_MAIN
                addCategory(Intent.CATEGORY_HOME)
                addFlags(
                    Intent.FLAG_ACTIVITY_NEW_TASK or
                        Intent.FLAG_ACTIVITY_SINGLE_TOP or
                        Intent.FLAG_ACTIVITY_CLEAR_TOP or
                        Intent.FLAG_ACTIVITY_REORDER_TO_FRONT
                )
            }
            startActivity(intent)
        } catch (_: Exception) {
        }
    }
}
// === [КОНЕЦ БЛОКА 1] ===

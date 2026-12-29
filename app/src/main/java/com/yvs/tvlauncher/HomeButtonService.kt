// === [БЛОК 1: СЛУЖБА ПЕРЕХВАТА КНОПКИ «ДОМИК» (ACCESSIBILITY SERVICE)] ===
package com.yvs.tvlauncher

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.view.KeyEvent
import android.view.accessibility.AccessibilityEvent

class HomeButtonService : AccessibilityService() {

    private val stockLaunchers = setOf(
        "com.google.android.tvlauncher",
        "com.google.android.apps.tv.launcherx",
        "com.mitv.tvhome.atv",
        "com.xiaomi.mitv.tvhome"
    )

    override fun onKeyEvent(event: KeyEvent): Boolean {
        if (event.keyCode == KeyEvent.KEYCODE_HOME && event.action == KeyEvent.ACTION_UP) {
            launchOwnHome()
            return true
        }
        return super.onKeyEvent(event)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val pkg = event?.packageName?.toString() ?: return
        // Если нажали "Домик" и система открыла штатную оболочку Xiaomi/Google — сразу перекрываем её своим лаунчером
        if (event.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED && stockLaunchers.contains(pkg)) {
            launchOwnHome()
        }
    }

    override fun onInterrupt() {
    }

    private fun launchOwnHome() {
        val intent = Intent(this, MainActivity::class.java).apply {
            action = Intent.ACTION_MAIN
            addCategory(Intent.CATEGORY_HOME)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        startActivity(intent)
    }
}
// === [КОНЕЦ БЛОКА 1] ===

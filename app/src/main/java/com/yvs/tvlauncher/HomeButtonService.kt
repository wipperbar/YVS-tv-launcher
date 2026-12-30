// === [БЛОК 1: ЗАЩИЩЕННЫЙ ПЕРЕХВАТ ДОМИКА И АВТОЗАПУСК НА XIAOMI TV] ===
package com.yvs.tvlauncher

import android.accessibilityservice.AccessibilityService
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.accessibility.AccessibilityEvent

class HomeButtonService : AccessibilityService() {

    private val handler = Handler(Looper.getMainLooper())
    private var lastTriggerTime = 0L

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            val act = intent?.action ?: return
            if (act == Intent.ACTION_SCREEN_ON || act == Intent.ACTION_USER_PRESENT) {
                triggerHomeWithRetry()
            }
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        promoteToForeground()
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_USER_PRESENT)
        }
        try {
            registerReceiver(screenReceiver, filter)
        } catch (_: Exception) {
        }
        // Сразу при включении службы открываем наш лаунчер
        triggerHomeWithRetry()
    }

    override fun onDestroy() {
        try {
            unregisterReceiver(screenReceiver)
        } catch (_: Exception) {
        }
        super.onDestroy()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val eventPkg = event?.packageName?.toString() ?: ""
        val rootPkg = try { rootInActiveWindow?.packageName?.toString() ?: "" } catch (_: Exception) { "" }

        if (isStockHomePackage(eventPkg) || isStockHomePackage(rootPkg)) {
            val now = System.currentTimeMillis()
            if (now - lastTriggerTime > 250L) {
                lastTriggerTime = now
                triggerHomeWithRetry()
            }
        }
    }

    private fun isStockHomePackage(pkg: String): Boolean {
        if (pkg.isBlank() || pkg == packageName) return false
        return pkg.contains("tvlauncher", ignoreCase = true) ||
            pkg.contains("launcherx", ignoreCase = true) ||
            pkg.contains("tvhome", ignoreCase = true) ||
            pkg == "com.android.tv.launcher"
    }

    override fun onInterrupt() {
    }

    private fun promoteToForeground() {
        try {
            val channelId = "yvs_home_guard"
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                val channel = NotificationChannel(
                    channelId,
                    "YVS Launcher Service",
                    NotificationManager.IMPORTANCE_MIN
                )
                nm.createNotificationChannel(channel)
                val notif = Notification.Builder(this, channelId)
                    .setContentTitle("YVS TV Launcher")
                    .setContentText("Служба кнопки Домик активна")
                    .setSmallIcon(android.R.drawable.ic_menu_compass)
                    .build()
                startForeground(101, notif)
            }
        } catch (_: Exception) {
        }
    }

    private fun triggerHomeWithRetry() {
        launchOwnHome()
        handler.postDelayed({ launchOwnHome() }, 150L)
        handler.postDelayed({ launchOwnHome() }, 400L)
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


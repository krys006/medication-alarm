package com.krys006.medicationalarm

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat
import com.krys006.medicationalarm.alarm.AlarmScheduler

/**
 * Something the phone must allow for alarms to ring.
 * @property allowed null when Android has no way to tell
 * @property request a runtime permission to ask for, before falling back to [screens]
 */
class Permission(
    val name: String, val why: String, val allowed: Boolean?, val button: String = "Allow",
    val request: String? = null, val screens: List<Intent>,
)

object Permissions {
    @SuppressLint("BatteryLife")
    fun list(c: Context): List<Permission> = buildList {
        val self = Uri.parse("package:${c.packageName}")
        val details = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, self)
        add(
            Permission(
                "Notifications", "Shows the alarm on your screen", NotificationManagerCompat.from(c).areNotificationsEnabled(),
                request = if (Build.VERSION.SDK_INT >= 33) Manifest.permission.POST_NOTIFICATIONS else null,
                screens = listOf(Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, c.packageName), details),
            ),
        )
        if (Build.VERSION.SDK_INT >= 31) add(
            Permission(
                "Exact alarms", "Rings at the minute, not later", AlarmScheduler.exactAllowed(c),
                screens = listOf(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, self), details),
            ),
        )
        if (Build.VERSION.SDK_INT >= 34) {
            val allowed = c.getSystemService(NotificationManager::class.java).canUseFullScreenIntent()
            if (!allowed) add(
                Permission(
                    "Full-screen alarm", "Opens the alarm over the lock screen", false,
                    screens = listOf(Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, self), details),
                ),
            )
        }
        add(
            Permission(
                "Run in background", "Keeps alarms on when the app is closed",
                c.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(c.packageName),
                screens = listOf(
                    Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS, self),
                    Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS), details,
                ),
            ),
        )
        if (Build.MANUFACTURER.lowercase() in setOf("xiaomi", "redmi", "poco")) {
            add(
                Permission(
                    "Autostart", "Xiaomi phones need this on so alarms survive a restart", null, "Open",
                    screens = listOf(
                        Intent().setComponent(
                            ComponentName("com.miui.securitycenter", "com.miui.permcenter.autostart.AutoStartManagementActivity"),
                        ),
                        details,
                    ),
                ),
            )
            add(
                Permission(
                    "Show on Lock screen", "Under Other permissions, allow it and pop-ups in the background", null, "Open",
                    screens = listOf(
                        Intent("miui.intent.action.APP_PERM_EDITOR").putExtra("extra_pkgname", c.packageName), details,
                    ),
                ),
            )
        }
        if (c.getSystemService(AudioManager::class.java).getStreamVolume(AudioManager.STREAM_ALARM) == 0) add(
            Permission(
                "Alarm volume", "It's at zero, so alarms would only vibrate", false, "Raise",
                screens = listOf(Intent(Settings.ACTION_SOUND_SETTINGS)),
            ),
        )
    }

    fun open(c: Context, p: Permission) {
        for (i in p.screens) if (runCatching { c.startActivity(i) }.isSuccess) return
    }
}

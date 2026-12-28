package com.krys006.medicationalarm.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.PowerManager
import androidx.core.content.ContextCompat
import com.krys006.medicationalarm.App
import com.krys006.medicationalarm.domain.Dose
import com.krys006.medicationalarm.domain.DoseStatus
import com.krys006.medicationalarm.domain.Engine
import java.time.ZoneId

/** Alarms from the phone, and the buttons on the notification. */
class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = App.of(context)
        when (intent.action) {
            RING -> {
                app.change()
                val now = System.currentTimeMillis()
                if (Engine.ringing(app.store.data.value, now, ZoneId.systemDefault()).isNotEmpty()) {
                    startService(context, AlarmService.RING)
                }
            }
            REMIND -> {
                app.change()
                Notifier.comingUp(context, app.store.data.value)
            }
            TEST -> startService(context, AlarmService.TEST)
            TAKE -> dose(intent)?.let { d -> app.change { data, now, z -> Engine.mark(data, d, DoseStatus.TAKEN, now, z) } }
            SNOOZE -> dose(intent)?.let { d -> app.change { data, now, _ -> Engine.snooze(data, d, now) } }
        }
    }

    private fun startService(context: Context, action: String) {
        // Keeps the phone awake until the service has started.
        context.getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "MedicationAlarm:start").acquire(10_000)
        ContextCompat.startForegroundService(context, Intent(context, AlarmService::class.java).setAction(action))
    }

    private fun dose(intent: Intent): Dose? {
        val key = intent.getStringExtra("key") ?: return null
        return Dose(intent.getLongExtra("id", 0), key, intent.getLongExtra("due", 0))
    }

    companion object {
        const val RING = "com.krys006.medicationalarm.RING"
        const val REMIND = "com.krys006.medicationalarm.REMIND"
        const val TEST = "com.krys006.medicationalarm.TEST"
        const val TAKE = "com.krys006.medicationalarm.TAKE"
        const val SNOOZE = "com.krys006.medicationalarm.SNOOZE"
    }
}

/** Android forgets alarms after a restart or an app update, so they are set again here. */
class SystemReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action in ACTIONS) App.of(context).change(ringSoon = true)
    }

    private companion object {
        val ACTIONS = setOf(
            Intent.ACTION_LOCKED_BOOT_COMPLETED, Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIME_CHANGED, Intent.ACTION_TIMEZONE_CHANGED,
            "android.app.action.SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED",
        )
    }
}

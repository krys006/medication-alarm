package com.krys006.medicationalarm.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.krys006.medicationalarm.MainActivity
import com.krys006.medicationalarm.domain.AppData
import com.krys006.medicationalarm.domain.Engine
import java.time.ZoneId

/** Hands the next ringing moment to Android. There is always at most one, plus one reminder and a test alarm. */
object AlarmScheduler {

    fun sync(context: Context, data: AppData, now: Long, zone: ZoneId, ringSoon: Boolean) {
        val waiting = ringSoon && Engine.ringing(data, now, zone).isNotEmpty()
        val next = if (waiting) now + 5_000 else Engine.nextAlarm(data, now, zone)
        val intent = pending(context, AlarmReceiver.RING)
        if (next == null) manager(context).cancel(intent) else set(context, next, intent)

        val soon = Engine.nextReminder(data, now, zone)
        val remind = pending(context, AlarmReceiver.REMIND)
        when {
            soon == null -> manager(context).cancel(remind)
            // Not an alarm clock, so the phone's status bar keeps showing the real alarm time.
            exactAllowed(context) -> manager(context).setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, soon, remind)
            else -> manager(context).setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, soon, remind)
        }
    }

    fun testIn(context: Context, millis: Long) =
        set(context, System.currentTimeMillis() + millis, pending(context, AlarmReceiver.TEST))

    fun exactAllowed(context: Context): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.S || manager(context).canScheduleExactAlarms()

    private fun set(context: Context, at: Long, intent: PendingIntent) {
        val m = manager(context)
        if (exactAllowed(context)) {
            // The same call clock apps use: exact, and it works while the phone is dozing.
            val show = PendingIntent.getActivity(
                context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE,
            )
            m.setAlarmClock(AlarmManager.AlarmClockInfo(at, show), intent)
        } else {
            m.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, intent)
        }
    }

    private fun manager(context: Context) = context.getSystemService(AlarmManager::class.java)

    private fun pending(context: Context, action: String) = PendingIntent.getBroadcast(
        context, 0,
        // Goes ahead of other apps' work, so the alarm is on time even while the phone is busy starting up.
        Intent(context, AlarmReceiver::class.java).setAction(action).addFlags(Intent.FLAG_RECEIVER_FOREGROUND),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
}

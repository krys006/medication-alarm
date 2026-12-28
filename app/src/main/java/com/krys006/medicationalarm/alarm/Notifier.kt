package com.krys006.medicationalarm.alarm

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.text.format.DateFormat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.krys006.medicationalarm.MainActivity
import com.krys006.medicationalarm.R
import com.krys006.medicationalarm.domain.AppData
import com.krys006.medicationalarm.domain.Dose
import com.krys006.medicationalarm.domain.Engine
import com.krys006.medicationalarm.domain.Format
import java.time.ZoneId

object Notifier {
    const val ID = 1
    const val SOON_ID = 2
    private const val CHANNEL = "alarm"
    private const val QUIET = "alarm_open"
    private const val SOON = "coming_up"

    fun createChannels(context: Context) {
        val channel = NotificationChannel(CHANNEL, "Medicine alarms", NotificationManager.IMPORTANCE_HIGH).apply {
            description = "Shows the alarm when it's time for a dose"
            // The alarm service plays the sound itself, at alarm volume.
            setSound(null, null)
            enableVibration(false)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }
        val quiet = NotificationChannel(QUIET, "Alarm already on screen", NotificationManager.IMPORTANCE_LOW).apply {
            description = "Stays in the list while the full-screen alarm is open"
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }
        val soon = NotificationChannel(SOON, "Coming up", NotificationManager.IMPORTANCE_HIGH).apply {
            description = "A reminder shortly before each alarm"
        }
        context.getSystemService(NotificationManager::class.java).createNotificationChannels(listOf(channel, quiet, soon))
    }

    fun cancel(context: Context) = NotificationManagerCompat.from(context).cancel(ID)

    /** Tells the person an alarm will ring soon, with a countdown. */
    fun comingUp(context: Context, data: AppData, again: Boolean = false) {
        val now = System.currentTimeMillis()
        val zone = ZoneId.systemDefault()
        val doses = Engine.upcoming(data, now, zone)
        val d = doses.firstOrNull() ?: return NotificationManagerCompat.from(context).cancel(SOON_ID)
        val m = data.medicines.first { it.id == d.medicineId }
        val f = Format(zone, DateFormat.is24HourFormat(context))
        val names = doses.map { x -> data.medicines.first { it.id == x.medicineId }.name }.distinct()
        val open = PendingIntent.getActivity(
            context, 3, Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK), PendingIntent.FLAG_IMMUTABLE,
        )
        val b = NotificationCompat.Builder(context, SOON)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(context.getColor(R.color.brand))
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setContentTitle("${names.joinToString(" and ")} at ${f.time(d.dueAt)}")
            .setContentText("Your alarm will ring soon. " + if (names.size == 1) listOf(m.dose, m.note).filter { it.isNotBlank() }.joinToString(", ") else "")
            .setWhen(d.dueAt).setShowWhen(true).setUsesChronometer(true).setChronometerCountDown(true)
            .setTimeoutAfter(d.dueAt - now)
            .setOnlyAlertOnce(again)
            .setAutoCancel(true)
            .setContentIntent(open)
        if (doses.size == 1) b.addAction(0, "I took it now", answer(context, AlarmReceiver.TAKE, d, 2))
        context.getSystemService(NotificationManager::class.java).notify(SOON_ID, b.build())
    }

    /** Keeps a reminder that is already showing true, or removes it once its dose is answered or moved. */
    fun refreshComingUp(context: Context, data: AppData) {
        val showing = context.getSystemService(NotificationManager::class.java).activeNotifications.any { it.id == SOON_ID }
        if (showing) comingUp(context, data, again = true)
    }

    /** [quiet] once the full-screen alarm is open, so no pop-up covers it. */
    fun alarm(context: Context, data: AppData, doses: List<Dose>, quiet: Boolean = false): Notification {
        val f = Format(ZoneId.systemDefault(), DateFormat.is24HourFormat(context))
        val d = doses.firstOrNull()
        val m = data.medicines.find { it.id == d?.medicineId }
        val b = base(context, test = false, quiet)
        if (d == null || m == null) return b.setContentTitle("Medication Alarm").build()
        val more = if (doses.size > 1) " and ${doses.size - 1} more" else ""
        b.setContentTitle("Time for ${m.name}$more")
        b.setContentText((listOf(m.dose, m.note).filter { it.isNotBlank() } + "due at ${f.time(d.dueAt)}").joinToString(", "))
        if (doses.size == 1) {
            b.addAction(0, "I took it", answer(context, AlarmReceiver.TAKE, d))
            b.addAction(0, "Snooze 10 min", answer(context, AlarmReceiver.SNOOZE, d))
        }
        return b.build()
    }

    fun test(context: Context, quiet: Boolean = false): Notification = base(context, test = true, quiet)
        .setContentTitle("Test alarm").setContentText("Your alarms can ring.").build()

    @SuppressLint("FullScreenIntentPolicy")
    private fun base(context: Context, test: Boolean, quiet: Boolean): NotificationCompat.Builder {
        val open = PendingIntent.getActivity(
            context, if (test) 2 else 1, AlarmActivity.intent(context, test),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(context, if (quiet) QUIET else CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(context.getColor(R.color.brand))
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(if (quiet) NotificationCompat.PRIORITY_LOW else NotificationCompat.PRIORITY_MAX)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setOngoing(true)
            .setContentIntent(open)
            .apply { if (!quiet) setFullScreenIntent(open, true) }
    }

    private fun answer(context: Context, action: String, d: Dose, request: Int = 1) = PendingIntent.getBroadcast(
        context, request,
        Intent(context, AlarmReceiver::class.java).setAction(action)
            .putExtra("id", d.medicineId).putExtra("key", d.key).putExtra("due", d.dueAt),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
}

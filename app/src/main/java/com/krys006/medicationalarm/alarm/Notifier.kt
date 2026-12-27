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
import com.krys006.medicationalarm.R
import com.krys006.medicationalarm.domain.AppData
import com.krys006.medicationalarm.domain.Dose
import com.krys006.medicationalarm.domain.Format
import java.time.ZoneId

object Notifier {
    const val ID = 1
    private const val CHANNEL = "alarm"

    fun createChannel(context: Context) {
        val channel = NotificationChannel(CHANNEL, "Medicine alarms", NotificationManager.IMPORTANCE_HIGH).apply {
            description = "Shows the alarm when it's time for a dose"
            // The alarm service plays the sound itself, at alarm volume.
            setSound(null, null)
            enableVibration(false)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
    }

    fun cancel(context: Context) = NotificationManagerCompat.from(context).cancel(ID)

    fun alarm(context: Context, data: AppData, doses: List<Dose>): Notification {
        val f = Format(ZoneId.systemDefault(), DateFormat.is24HourFormat(context))
        val d = doses.firstOrNull()
        val m = data.medicines.find { it.id == d?.medicineId }
        val b = base(context, test = false)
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

    fun test(context: Context): Notification = base(context, test = true)
        .setContentTitle("Test alarm").setContentText("Your alarms can ring.").build()

    @SuppressLint("FullScreenIntentPolicy")
    private fun base(context: Context, test: Boolean): NotificationCompat.Builder {
        val open = PendingIntent.getActivity(
            context, if (test) 2 else 1, AlarmActivity.intent(context, test),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(context.getColor(R.color.brand))
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setOngoing(true)
            .setContentIntent(open)
            .setFullScreenIntent(open, true)
    }

    private fun answer(context: Context, action: String, d: Dose) = PendingIntent.getBroadcast(
        context, 1,
        Intent(context, AlarmReceiver::class.java).setAction(action)
            .putExtra("id", d.medicineId).putExtra("key", d.key).putExtra("due", d.dueAt),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
}

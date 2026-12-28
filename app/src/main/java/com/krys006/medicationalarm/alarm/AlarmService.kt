package com.krys006.medicationalarm.alarm

import android.app.Notification
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import android.provider.Settings
import android.util.Log
import androidx.core.app.ServiceCompat
import com.krys006.medicationalarm.App
import com.krys006.medicationalarm.R
import com.krys006.medicationalarm.domain.Dose
import com.krys006.medicationalarm.domain.Engine
import com.krys006.medicationalarm.domain.MINUTE
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectIndexed
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch
import java.time.ZoneId

/** Rings and vibrates until every waiting dose is answered or the ring times out. */
class AlarmService : Service() {
    private val scope = MainScope()
    private var job: Job? = null
    private var player: MediaPlayer? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private val app get() = App.of(this)

    override fun onBind(intent: Intent?) = null

    private fun waiting(): List<Dose> =
        Engine.ringing(app.store.data.value, System.currentTimeMillis(), ZoneId.systemDefault())

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == STOP_TEST && !testing) {
            stopSelf()
            return START_NOT_STICKY
        }
        if (intent?.action == STOP_TEST) {
            quit(keepNotification = false)
            return START_NOT_STICKY
        }
        val doses = waiting()
        // A real dose always wins over a test.
        testing = intent?.action == TEST && doses.isEmpty()
        // Android only opens the full-screen alarm for a new notification, not for an updated one.
        Notifier.cancel(this)
        goForeground(if (testing) Notifier.test(this) else Notifier.alarm(this, app.store.data.value, doses))
        if (!testing && doses.isEmpty()) {
            quit(keepNotification = false)
            return START_NOT_STICKY
        }
        ring()
        // While the phone is in use Android turns the full-screen alarm into a pop-up, unless the
        // person has allowed this app to show over other apps. Then it can open by itself.
        if (app.visible || Settings.canDrawOverlays(this)) startActivity(AlarmActivity.intent(this, testing).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))

        job?.cancel()
        job = scope.launch {
            val test = testing
            launch {
                var quiet = false
                combine(app.store.data, AlarmActivity.onScreen) { data, open -> data to open }.collectIndexed { i, (data, open) ->
                    val left = waiting()
                    if (!test && left.isEmpty()) {
                        quit(keepNotification = false)
                    } else if (i > 0 || open) {
                        // The pop-up has done its job once the alarm itself is on screen.
                        quiet = quiet || open
                        val n = if (test) Notifier.test(this@AlarmService, quiet) else Notifier.alarm(this@AlarmService, data, left, quiet)
                        getSystemService(NotificationManager::class.java).notify(Notifier.ID, n)
                    }
                }
            }
            val again = app.store.data.value.settings.ringAgainMinutes
            delay(if (testing) MINUTE else if (again == 0) 5 * MINUTE else 2 * MINUTE)
            // Quiet until the next ring. The notification stays so the dose can still be answered.
            quit(keepNotification = !testing)
        }
        return START_NOT_STICKY
    }

    private fun goForeground(n: Notification) {
        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                startForeground(Notifier.ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_SYSTEM_EXEMPTED)
            } else {
                startForeground(Notifier.ID, n)
            }
        } catch (e: Exception) {
            Log.e("MedicationAlarm", "Could not start in the foreground", e)
            getSystemService(NotificationManager::class.java).notify(Notifier.ID, n)
        }
    }

    private fun ring() {
        silence()
        ringing.value = true
        wakeLock = getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "MedicationAlarm:ring")
            .apply { acquire(6 * MINUTE) }
        val sound = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        @Suppress("DEPRECATION")
        getSystemService(Vibrator::class.java)
            ?.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 800, 600), 0), sound)

        // The phone's own alarm sound, or the built-in one if that is set to silent or can't be read yet.
        val own = Uri.parse("android.resource://$packageName/${R.raw.alarm}")
        val phone = runCatching { RingtoneManager.getActualDefaultRingtoneUri(this, RingtoneManager.TYPE_ALARM) }.getOrNull()
        player = listOfNotNull(phone, own).firstNotNullOfOrNull { uri ->
            val p = MediaPlayer()
            try {
                p.setAudioAttributes(sound)
                p.setDataSource(this, uri)
                p.isLooping = true
                p.prepare()
                p.start()
                p
            } catch (e: Exception) {
                Log.w("MedicationAlarm", "Could not play $uri", e)
                p.release()
                null
            }
        }
    }

    private fun silence() {
        ringing.value = false
        player?.release()
        player = null
        getSystemService(Vibrator::class.java)?.cancel()
        wakeLock?.let { if (it.isHeld) it.release() }
        wakeLock = null
    }

    private fun quit(keepNotification: Boolean) {
        silence()
        testing = false
        ServiceCompat.stopForeground(
            this, if (keepNotification) ServiceCompat.STOP_FOREGROUND_DETACH else ServiceCompat.STOP_FOREGROUND_REMOVE,
        )
        stopSelf()
    }

    override fun onDestroy() {
        silence()
        testing = false
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        const val RING = "ring"
        const val TEST = "test"
        const val STOP_TEST = "stop_test"

        private val ringing = MutableStateFlow(false)
        val isRinging: StateFlow<Boolean> get() = ringing

        @Volatile
        var testing = false
            private set
    }
}

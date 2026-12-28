package com.krys006.medicationalarm.alarm

import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.text.format.DateFormat
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.krys006.medicationalarm.App
import com.krys006.medicationalarm.domain.Format
import com.krys006.medicationalarm.ui.AlarmPage
import com.krys006.medicationalarm.ui.AppTheme
import com.krys006.medicationalarm.ui.TestAlarmPage
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.time.ZoneId

/** The full-screen alarm. It shows over the lock screen. */
class AlarmActivity : ComponentActivity() {
    private var test by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(SystemBarStyle.dark(Color.TRANSPARENT), SystemBarStyle.dark(Color.TRANSPARENT))
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON)
        }
        test = intent.getBooleanExtra("test", false)
        val app = App.of(this)
        setContent {
            val ringing by AlarmService.isRinging.collectAsStateWithLifecycle()
            LaunchedEffect(ringing) {
                val flag = WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
                if (ringing) window.addFlags(flag) else window.clearFlags(flag)
            }
            AppTheme(dark = true) {
                val f = Format(ZoneId.systemDefault(), DateFormat.is24HourFormat(this))
                if (test) {
                    TestAlarmPage(f) {
                        startService(Intent(this, AlarmService::class.java).setAction(AlarmService.STOP_TEST))
                        finish()
                    }
                } else {
                    val data by app.store.data.collectAsStateWithLifecycle()
                    AlarmPage(data, f, change = { app.change(block = it) }, close = ::finish)
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        shown.value = true
    }

    override fun onStop() {
        shown.value = false
        super.onStop()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        test = intent.getBooleanExtra("test", false)
    }

    companion object {
        private val shown = MutableStateFlow(false)

        /** True while the full-screen alarm can be seen. */
        val onScreen: StateFlow<Boolean> get() = shown

        fun intent(context: Context, test: Boolean = false): Intent =
            Intent(context, AlarmActivity::class.java).putExtra("test", test)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }
}

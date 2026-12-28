package com.krys006.medicationalarm

import android.app.Application
import android.content.Context
import com.krys006.medicationalarm.alarm.AlarmScheduler
import com.krys006.medicationalarm.alarm.AlarmService
import com.krys006.medicationalarm.alarm.Notifier
import com.krys006.medicationalarm.data.Store
import com.krys006.medicationalarm.domain.AppData
import com.krys006.medicationalarm.domain.Engine
import java.time.ZoneId

class App : Application() {
    lateinit var store: Store
        private set

    /** True while the main screen is showing. */
    var visible = false

    override fun onCreate() {
        super.onCreate()
        store = Store(this)
        Notifier.createChannels(this)
    }

    /**
     * The only way data changes. Every change is saved, then the next alarm is set again,
     * so the saved data and the phone's alarm can never disagree.
     */
    fun change(ringSoon: Boolean = false, block: (AppData, Long, ZoneId) -> AppData = { d, _, _ -> d }) {
        val now = System.currentTimeMillis()
        val zone = ZoneId.systemDefault()
        store.edit { Engine.settle(block(it, now, zone), now, zone) }
        val data = store.data.value
        AlarmScheduler.sync(this, data, now, zone, ringSoon)
        if (!AlarmService.testing && Engine.ringing(data, now, zone).isEmpty()) Notifier.cancel(this)
        Notifier.refreshComingUp(this, data)
    }

    companion object {
        fun of(context: Context): App = context.applicationContext as App
    }
}

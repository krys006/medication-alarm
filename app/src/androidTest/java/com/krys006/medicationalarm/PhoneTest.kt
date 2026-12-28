package com.krys006.medicationalarm

import android.app.AlarmManager
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioManager
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import com.krys006.medicationalarm.alarm.AlarmService
import com.krys006.medicationalarm.alarm.SystemReceiver
import com.krys006.medicationalarm.data.Store
import com.krys006.medicationalarm.domain.*
import org.junit.After
import org.junit.Assert.*
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/** Runs the real app on a phone: real alarms, real sound, real screens. */
@RunWith(AndroidJUnit4::class)
class PhoneTest {
    private val inst = InstrumentationRegistry.getInstrumentation()
    private val context = inst.targetContext
    private val app = App.of(context)
    private val phone = UiDevice.getInstance(inst)
    private val zone = ZoneId.systemDefault()
    private val data get() = app.store.data.value
    private fun nextClock(): Long? = context.getSystemService(AlarmManager::class.java).nextAlarmClock?.triggerTime

    @Before fun start() {
        shell("mkdir -p /data/local/tmp/shots")
        shell("pm grant ${context.packageName} android.permission.POST_NOTIFICATIONS")
        shell("appops set ${context.packageName} SYSTEM_ALERT_WINDOW allow")
        shell("cmd deviceidle whitelist +${context.packageName}")
        phone.wakeUp()
        shell("wm dismiss-keyguard")
        reset(AppData(settings = AppSettings(setupDone = true)))
    }

    @After fun stop() {
        reset(AppData(settings = AppSettings(setupDone = true)))
        waitFor("quiet") { !AlarmService.isRinging.value }
        phone.pressHome()
    }

    private fun shell(c: String) = phone.executeShellCommand(c)
    private fun shot(name: String) { Thread.sleep(700); shell("screencap -p /data/local/tmp/shots/$name.png") }
    private fun reset(d: AppData) = inst.runOnMainSync { app.change { _, _, _ -> d } }
    private fun waitFor(what: String, seconds: Int = 30, ok: () -> Boolean) {
        val end = System.currentTimeMillis() + seconds * 1000
        while (!ok()) { if (System.currentTimeMillis() > end) { shot("timeout-${what.filter { it.isLetter() }}"); fail("Timed out waiting for: $what") }; Thread.sleep(200) }
    }
    private fun find(text: String) = phone.wait(Until.findObject(By.pkg(context.packageName).text(text)), 15_000)
        ?: run { shot("failed-looking-for-${text.filter { it.isLetter() }}"); throw AssertionError("Not on screen: $text") }
    private fun tap(text: String) = find(text).click()
    private fun tapLabel(label: String) =
        (phone.wait(Until.findObject(By.desc(label)), 15_000) ?: throw AssertionError("No button: $label")).click()
    private fun openApp() {
        context.startActivity(Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
    }
    private fun soundPlaying() = context.getSystemService(AudioManager::class.java).activePlaybackConfigurations
        .any { it.audioAttributes.usage == AudioAttributes.USAGE_ALARM }

    /** Adds a medicine whose next dose is due in [seconds]. */
    private fun dueIn(seconds: Long, name: String = "Amoxicillin") {
        val first = LocalDateTime.now().plusSeconds(seconds).truncatedTo(ChronoUnit.SECONDS)
        val draft = Draft(name, "1 capsule", "After food", first.toString(), Repeat(RepeatKind.HOURS, 8), 7)
        inst.runOnMainSync { app.change { d, t, z -> Engine.add(d, draft, t, z) } }
    }

    @Test fun firstRunThenAddingAMedicineSetsARealAlarm() {
        reset(AppData())
        openApp()
        find("Make sure your alarms can ring"); shot("01-setup")
        tap("Add my first medicine")
        find("Save and set alarms").click()
        find("Type the name of the medicine.")
        tapLabel("Name")
        shell("input text Amoxicillin")
        find("Amoxicillin"); shot("02-typed")
        phone.pressBack()
        find("Every 8 hours"); shot("02-add")
        tap("Weekdays"); find("Pick the days it should ring"); tapLabel("Monday"); find("Your alarms will ring at"); shot("03-add-weekdays")
        tap("Hours")
        tap("Save and set alarms")
        find("Amoxicillin"); find("All doses today")
        val m = data.medicines.single()
        assertEquals("Amoxicillin", m.name)
        assertEquals(DoseStatus.TAKEN, data.records.single().status)
        assertEquals("the phone's alarm must be 8 hours after the first dose", Schedule.firstDoseAt(m, zone) + 8 * HOUR, nextClock())
    }

    @Test fun alarmRingsOverTheLockScreenAndTakenStopsIt() {
        dueIn(8)
        phone.pressHome()
        phone.sleep()
        waitFor("the alarm") { AlarmService.isRinging.value }
        waitFor("the sound") { soundPlaying() }
        find("Time for your medicine"); find("After food")
        assertTrue("the screen must turn on", phone.isScreenOn)
        shot("04-alarm")
        tap("I took it")
        waitFor("quiet") { !AlarmService.isRinging.value && !soundPlaying() }
        assertEquals(DoseStatus.TAKEN, data.records.single().status)
        phone.wait(Until.findObject(By.textStartsWith("Your next Amoxicillin alarm")), 5_000) ?: fail("No confirmation")
        shot("05-taken")
        assertEquals(Schedule.firstDoseAt(data.medicines.single(), zone) + 8 * HOUR, nextClock())
        tap("Done")
    }

    private fun useAnotherApp() {
        context.startActivity(Intent(android.provider.Settings.ACTION_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK))
        phone.wait(Until.hasObject(By.pkg("com.android.settings")), 15_000)
    }
    private fun notification(id: Int) = context.getSystemService(android.app.NotificationManager::class.java)
        .activeNotifications.find { it.id == id }?.notification

    @Test fun opensFullScreenByItselfWhileAnotherAppIsInUse() {
        useAnotherApp()
        dueIn(8)
        waitFor("the alarm") { AlarmService.isRinging.value }
        find("Time for your medicine"); find("I took it earlier")
        Thread.sleep(1500); shot("21-over-another-app")
        waitFor("the pop-up to step aside") { notification(1)?.channelId == "alarm_open" }
        tap("I took it"); tap("Done")
        assertEquals(DoseStatus.TAKEN, data.records.single().status)
    }

    @Test fun withoutThatPermissionItStillRingsAsAPopUp() {
        shell("appops set ${context.packageName} SYSTEM_ALERT_WINDOW deny")
        useAnotherApp()
        dueIn(8)
        waitFor("the alarm") { AlarmService.isRinging.value }
        waitFor("the notification") { notification(1)?.channelId == "alarm" }
        openApp()
        openAlarm()
        tap("Skip this dose")
        tap("Done")
        phone.wait(Until.findObject(By.text("Make them full screen")), 15_000) ?: fail("No tip on Today")
        shot("22-tip")
        tap("No, thanks")
        waitFor("tip hidden") { data.settings.hideFullScreenTip }
    }

    @Test fun remindsBeforeTheAlarmAndCanBeAnsweredThere() {
        reset(AppData(settings = AppSettings(setupDone = true, remindBefore = 5)))
        useAnotherApp()
        dueIn(5 * 60 + 12)
        val due = Schedule.firstDoseAt(data.medicines.single(), zone)
        assertEquals("the clock still shows the alarm, not the reminder", due, nextClock())
        waitFor("the reminder", 60) { notification(2) != null }
        shot("23-reminder")
        assertTrue(System.currentTimeMillis() < due - 4 * MINUTE)
        assertFalse(AlarmService.isRinging.value)
        val n = notification(2)!!
        assertEquals("I took it now", n.actions.single().title)
        n.actions.single().actionIntent.send()
        waitFor("answered") { data.records.singleOrNull()?.status == DoseStatus.TAKEN }
        waitFor("reminder gone") { notification(2) == null }
        assertEquals(due + 8 * HOUR, nextClock())
    }

    @Test fun snoozeAndTookItEarlier() {
        dueIn(6)
        waitFor("the alarm") { AlarmService.isRinging.value }
        openAlarm()
        tap("Snooze 10 min")
        waitFor("quiet") { !AlarmService.isRinging.value }
        val until = data.snoozes.single().until
        assertEquals(until, nextClock())
        tap("Undo")
        find("I took it earlier").click()
        find("When did you take it?"); shot("06-earlier")
        tap("1 hour ago")
        tap("Save this time")
        waitFor("saved") { data.records.isNotEmpty() }
        val taken = data.records.single().takenAt!!
        assertTrue(System.currentTimeMillis() - taken in HOUR - MINUTE..HOUR + MINUTE)
    }

    /** With the phone unlocked Android shows a notification first; this opens the alarm from it. */
    private fun openAlarm() {
        if (phone.wait(Until.hasObject(By.pkg(context.packageName).text("I took it earlier")), 4_000)) return
        context.startActivity(com.krys006.medicationalarm.alarm.AlarmActivity.intent(context))
    }

    @Test fun aLateDoseMovesTheRealAlarmAndShowsInHistory() {
        // Due 46 minutes ago, so it is still waiting for an answer.
        val first = LocalDateTime.now().minusHours(8).minusMinutes(46).truncatedTo(ChronoUnit.MINUTES)
        inst.runOnMainSync {
            app.change { d, t, z -> Engine.add(d, Draft("Amoxicillin", "1 capsule", "", first.toString(), Repeat(RepeatKind.HOURS, 8), 7), t, z) }
        }
        val original = Schedule.firstDoseAt(data.medicines.single(), zone) + 16 * HOUR
        openApp()
        find("Due now")
        val due = Engine.open(data, System.currentTimeMillis(), zone).single().dueAt
        tapLabel("Amoxicillin at " + Format(zone, android.text.format.DateFormat.is24HourFormat(context)).time(due))
        find("Did you take this dose?"); tap("Yes, I took it")
        find("When did you take it?"); tap("Save this time")
        phone.wait(Until.findObject(By.textStartsWith("Next alarm")), 10_000) ?: fail("The new time wasn't shown")
        shot("07-moved")
        val r = data.records.last()
        assertTrue(minutesLate(r.takenAt!!, r.dueAt) in 46..48)
        assertEquals("8 hours after it was taken", r.takenAt!! / MINUTE * MINUTE + 8 * HOUR, nextClock())
        assertTrue(nextClock()!! > original)
        tap("OK")
        tap("Calendar"); tap("History")
        phone.wait(Until.findObject(By.textEndsWith("min late")), 10_000) ?: fail("Not in history")
        tapLabel("Missed, 0"); find("No missed doses.")
        tapLabel("Late, 1")
        // Taking the answer back restores the first schedule.
        phone.findObject(By.textEndsWith("min late")).click()
        tap("Remove the mark")
        waitFor("undone") { Engine.anchor(data, 1) == null }
        assertEquals(original, Engine.nextDose(data, System.currentTimeMillis(), zone)!!.dueAt)
    }

    @Test fun skippingKeepsTheTimesAndRemembersWhy() {
        dueIn(6)
        waitFor("the alarm") { AlarmService.isRinging.value }
        openAlarm()
        tap("Skip this dose")
        tap("Ran out"); shot("08-skipped")
        waitFor("reason saved") { data.records.single().reason == "Ran out" }
        assertEquals(Schedule.firstDoseAt(data.medicines.single(), zone) + 8 * HOUR, nextClock())
        tap("Done")
        openApp()
        tap("Calendar"); tap("History")
        phone.wait(Until.findObject(By.textEndsWith("ran out")), 10_000) ?: fail("Reason not in history")
    }

    @Test fun twoMedicinesAreAskedOneAfterTheOther() {
        val first = LocalDateTime.now().plusSeconds(8).truncatedTo(ChronoUnit.SECONDS).toString()
        inst.runOnMainSync {
            app.change { d, t, z ->
                listOf("Iron", "Vitamin D").fold(d) { x, n -> Engine.add(x, Draft(n, "1 tablet", "", first, Repeat(RepeatKind.DAYS, 1), 0), t, z) }
            }
        }
        waitFor("the alarm") { AlarmService.isRinging.value }
        openAlarm()
        find("Time for your medicine, 1 of 2")
        tap("I took it")
        assertTrue("still ringing for the second one", AlarmService.isRinging.value)
        tap("Next medicine")
        tap("Skip this dose")
        waitFor("quiet") { !AlarmService.isRinging.value }
        assertEquals(setOf(DoseStatus.TAKEN, DoseStatus.SKIPPED), data.records.map { it.status }.toSet())
    }

    @Test fun ringsAgainForANewNotificationWhenUnanswered() {
        // A dose that came due 4 minutes and 50 seconds ago rings again 10 seconds from now.
        val now = System.currentTimeMillis()
        val first = LocalDateTime.now().minusHours(8).minusMinutes(4).minusSeconds(50).truncatedTo(ChronoUnit.SECONDS)
        inst.runOnMainSync {
            app.change { d, t, z -> Engine.add(d, Draft("Iron", "", "", first.toString(), Repeat(RepeatKind.HOURS, 8), 0), t, z) }
        }
        assertTrue(nextClock()!! - now in 5_000..12_000)
        phone.pressHome(); phone.sleep()
        waitFor("the alarm") { AlarmService.isRinging.value }
        find("Time for your medicine")
        tap("Skip this dose")
    }

    @Test fun restartAndUpdateSetTheAlarmAgain() {
        dueIn(3600)
        val expected = nextClock()
        assertNotNull(expected)
        for (action in listOf(Intent.ACTION_LOCKED_BOOT_COMPLETED, Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED)) {
            // Forget the alarm, the way Android does.
            val pi = android.app.PendingIntent.getBroadcast(
                context, 0,
                Intent(context, com.krys006.medicationalarm.alarm.AlarmReceiver::class.java)
                    .setAction(com.krys006.medicationalarm.alarm.AlarmReceiver.RING),
                android.app.PendingIntent.FLAG_IMMUTABLE,
            )
            context.getSystemService(AlarmManager::class.java).cancel(pi)
            waitFor("alarm forgotten") { nextClock() == null }
            inst.runOnMainSync { SystemReceiver().onReceive(context, Intent(action)) }
            waitFor("alarm set again after $action") { nextClock() == expected }
        }
    }

    @Test fun savedDataSurvivesClosingTheApp() {
        dueIn(3600)
        assertEquals(data, Store(context).data.value)
    }

    @Test fun everyPageWorksInBothThemes() {
        val t = System.currentTimeMillis()
        fun first(daysAgo: Long, time: String) = LocalDateTime.now().minusDays(daysAgo).toLocalDate().toString() + "T" + time
        var d = AppData(settings = AppSettings(setupDone = true))
        val hours = LocalDateTime.now().minusHours(1).truncatedTo(ChronoUnit.MINUTES).toString()
        listOf(
            Draft("Amoxicillin", "1 capsule", "After food", hours, Repeat(RepeatKind.HOURS, 8), 7),
            Draft("Cetirizine", "1 tablet", "", first(6, "00:01"), Repeat(RepeatKind.DAYS, 1), 0),
            Draft("Vitamin D", "1 tablet", "With breakfast", first(20, "23:58"), Repeat(RepeatKind.DAYS, 1), 0),
            Draft("Iron", "1 tablet", "", first(3, "23:59"), Repeat(RepeatKind.WEEKDAYS, weekdays = setOf(1, 3, 5)), 0),
        ).forEach { d = Engine.add(d, it, t, zone) }
        d = Engine.setPaused(d, 4, true, t, zone)
        // A few days of history
        val done = Engine.days(d.copy(medicines = d.medicines.map { it.copy(activeFrom = t - 3 * DAY) }), java.time.LocalDate.now().minusDays(2), java.time.LocalDate.now(), zone)
            .values.flatten().filter { it.status == null && it.dose.dueAt < t - HOUR }
        done.forEachIndexed { i, x ->
            d = when (i % 4) {
                0 -> Engine.mark(d, x.dose, DoseStatus.TAKEN, x.dose.dueAt + 2 * MINUTE, zone)
                1 -> Engine.mark(d, x.dose, DoseStatus.TAKEN, x.dose.dueAt + 50 * MINUTE, zone)
                2 -> Engine.explain(Engine.mark(d, x.dose, DoseStatus.SKIPPED, x.dose.dueAt + 4 * MINUTE, zone), x.dose, "Felt sick")
                else -> Engine.mark(d, x.dose, DoseStatus.MISSED, t, zone)
            }
        }
        for (dark in listOf(false, true)) {
            reset(d.copy(settings = d.settings.copy(dark = dark)))
            openApp()
            val tag = if (dark) "dark" else "light"
            find("All doses today"); shot("10-today-$tag")
            // Double-dose check
            phone.findObjects(By.descStartsWith("Vitamin D at")).first().click()
            find("This dose isn't due yet"); shot("11-double-$tag")
            tap("Wait for the alarm")
            phone.findObjects(By.descStartsWith("Amoxicillin at")).first().click()
            find("Already marked as taken")
            tap("Keep it")
            tap("Calendar"); find("Sun"); shot("12-calendar-$tag")
            tap("History"); phone.wait(Until.findObject(By.descStartsWith("Late, ")), 10_000) ?: fail("No history"); shot("17-history-$tag"); tap("Month"); find("Sun")
            tapLabel("Next month"); Thread.sleep(500); shot("13-next-month-$tag")
            tap("Medicines"); find("Paused, no alarms"); shot("14-medicines-$tag")
            tapLabel("Edit Amoxicillin"); find("Save changes"); shot("15-edit-$tag"); tapLabel("Back")
            tap("Settings"); find("Theme"); shot("16-settings-$tag")
        }
        tap("Light")
        waitFor("light theme") { !data.settings.dark }
        tapLabel("Add medicine")
        find("Save and set alarms")
        tapLabel("Back")
    }

    @Test fun backupFileCanBeSavedAndRestored() {
        dueIn(3600)
        val before = data.medicines
        openApp()
        tap("Settings"); tap("Save backup")
        val save = phone.wait(Until.findObject(By.text(java.util.regex.Pattern.compile("(?i)save")).clickable(true)), 20_000)
        if (save == null) { shot("failed-save"); fail("No save button") }
        save.click()
        waitFor("backup saved") {
            // The phone's file window ignores taps while it is still loading.
            Thread.sleep(1500)
            if (data.settings.lastBackupAt == null) runCatching { save.click() }
            data.settings.lastBackupAt != null
        }
        phone.wait(Until.findObject(By.textStartsWith("Last backup: today")), 10_000) ?: fail("Backup time not shown")

        reset(AppData(settings = AppSettings(setupDone = true)))
        assertNull(nextClock())
        tap("Restore"); find("Restore a backup?"); tap("Choose file")
        val file = phone.wait(Until.findObject(By.textStartsWith("medication-alarm-backup")), 20_000)
        if (file == null) { shot("failed-restore"); fail("Backup not listed") }
        file.click()
        waitFor("restored") { data.medicines.isNotEmpty() }
        assertEquals(before.map { it.name to it.repeat }, data.medicines.map { it.name to it.repeat })
        find("Restored. Your alarms are set.")
        assertNotNull("alarms are set again", nextClock())
    }

    @Test fun testAlarmRings() {
        reset(AppData())
        openApp()
        tap("Try a test alarm")
        waitFor("the test alarm") { AlarmService.isRinging.value }
        find("Your alarm works"); shot("20-test")
        tap("Stop")
        waitFor("quiet") { !AlarmService.isRinging.value }
        assertTrue(data.records.isEmpty())
    }
}

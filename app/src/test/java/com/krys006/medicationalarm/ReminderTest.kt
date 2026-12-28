package com.krys006.medicationalarm

import com.krys006.medicationalarm.domain.*
import com.krys006.medicationalarm.domain.DoseStatus.*
import org.junit.Assert.*
import org.junit.Test

/** The notification shortly before an alarm. */
class ReminderTest {
    private val z = MANILA
    private val draft = Draft("Amoxicillin", "1 capsule", "", "2026-12-27T11:45", Repeat(RepeatKind.HOURS, 8), 0)
    private val start = at("2026-12-27T11:50")
    private val data = Engine.add(AppData(), draft, start, z)
    private fun AppData.before(minutes: Int) = copy(settings = settings.copy(remindBefore = minutes))
    private fun AppData.next(t: Long) = Engine.nextReminder(this, t, z)

    @Test fun tenMinutesBeforeUnlessChanged() {
        assertEquals(at("2026-12-27T19:35"), data.next(start))
        assertEquals(at("2026-12-27T19:40"), data.before(5).next(start))
        assertEquals(at("2026-12-27T18:45"), data.before(60).next(start))
    }

    @Test fun offMeansNone() {
        assertNull(data.before(0).next(start))
        assertTrue(Engine.upcoming(data.before(0), at("2026-12-27T19:44"), z).isEmpty())
    }

    @Test fun eachDoseIsRemindedOnce() {
        val first = data.next(start)!!
        assertEquals(1, Engine.upcoming(data, first, z).size)
        assertEquals(at("2026-12-28T03:35"), data.next(first))
    }

    @Test fun theAlarmItselfDoesNotChange() =
        assertEquals(Engine.nextAlarm(data.before(0), start, z), Engine.nextAlarm(data.before(30), start, z))

    @Test fun noReminderOnceTheDoseIsAnsweredOrDue() {
        val t = at("2026-12-27T19:36")
        val taken = Engine.mark(data, Engine.upcoming(data, t, z).single(), TAKEN, t, z)
        assertTrue(Engine.upcoming(taken, t, z).isEmpty())
        assertEquals(at("2026-12-28T03:35"), taken.next(t))
        assertTrue(Engine.upcoming(data, at("2026-12-27T19:45"), z).isEmpty())
    }

    @Test fun itFollowsAlarmsMovedByALateDose() {
        val due = at("2026-12-27T19:45")
        val late = Engine.mark(data, Engine.open(data, due, z).single(), TAKEN, at("2026-12-27T20:30"), z)
        assertEquals(at("2026-12-28T04:20"), late.next(at("2026-12-27T20:30")))
    }

    @Test fun pausedMedicinesAreNotReminded() =
        assertNull(Engine.setPaused(data, 1, true, start, z).next(start))

    @Test fun medicinesAtTheSameTimeShareOneReminder() {
        val two = Engine.add(data, draft.copy(name = "Iron"), start, z)
        assertEquals(2, Engine.upcoming(two, two.next(start)!!, z).size)
    }

    @Test fun aReminderLongerThanTheIntervalStillWorks() {
        val hourly = Engine.add(AppData(), draft.copy(repeat = Repeat(RepeatKind.HOURS, 1)), start, z).before(60)
        assertEquals(at("2026-12-27T12:45"), hourly.next(start))
        assertEquals(at("2026-12-27T13:45"), hourly.next(at("2026-12-27T12:45")))
    }

    @Test fun olderBackupsGetTenMinutes() =
        assertEquals(10, Codec.decode(javaClass.getResource("/backup-v1.json")!!.readText()).settings.remindBefore)
}

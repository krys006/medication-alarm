package com.krys006.medicationalarm

import com.krys006.medicationalarm.domain.*
import com.krys006.medicationalarm.domain.DoseStatus.*
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

class EngineTest {
    private val z = MANILA
    private val draft = Draft("Amoxicillin", "1 capsule", "After food", "2026-12-27T11:45", Repeat(RepeatKind.HOURS, 8), 7)
    private val start = at("2026-12-27T11:50")
    private val due = at("2026-12-27T19:45")
    private val data = Engine.add(AppData(), draft, start, z)

    private fun daily(name: String, time: String) = Draft(name, "", "", "2026-12-26T$time", Repeat(RepeatKind.DAYS, 1), 0)
    private fun AppData.ringingAt(t: Long) = Engine.ringing(this, t, z)

    // Adding
    @Test fun firstDoseIsRecordedAsTaken() {
        val r = data.records.single()
        assertEquals(TAKEN, r.status); assertEquals(at("2026-12-27T11:45"), r.takenAt); assertTrue(r.first)
    }
    @Test fun nextAlarmIsEightHoursAfterTheFirstDose() = assertEquals(due, Engine.nextAlarm(data, start, z))
    @Test fun aFutureFirstDoseRingsAndIsNotMarkedTaken() {
        val d = Engine.add(AppData(), draft.copy(firstDose = "2026-12-27T15:00"), start, z)
        assertTrue(d.records.isEmpty())
        assertEquals(at("2026-12-27T15:00"), Engine.nextAlarm(d, start, z))
        assertEquals(1, d.ringingAt(at("2026-12-27T15:00")).size)
    }
    @Test fun aDoseDueMinutesBeforeSetupStillRings() {
        val now = at("2026-12-27T19:50")
        val d = Engine.settle(Engine.add(AppData(), draft, now, z), now, z)
        assertEquals(due, d.ringingAt(now).single().dueAt)
    }
    @Test fun oldDosesBeforeSetupAreNotMissed() {
        val now = at("2026-12-29T09:00")
        val d = Engine.settle(Engine.add(AppData(), draft, now, z), now, z)
        assertEquals(1, d.records.size)
    }
    @Test fun badDraftsAreExplained() {
        assertNotNull(Engine.problem(draft.copy(name = "  ")))
        assertNotNull(Engine.problem(draft.copy(repeat = Repeat(RepeatKind.WEEKDAYS))))
        assertNull(Engine.problem(draft))
    }

    // Ringing again
    @Test fun ringsAgainEveryFiveMinutesForAnHour() {
        val rings = generateSequence(Engine.nextAlarm(data, due, z)) { Engine.nextAlarm(data, it, z) }
            .takeWhile { it < due + 2 * HOUR }.toList()
        assertEquals((1..11).map { due + it * 5 * MINUTE }, rings)
    }
    @Test fun everyTenMinutesAndOffAreRespected() {
        val ten = data.copy(settings = AppSettings(ringAgainMinutes = 10))
        assertEquals(due + 10 * MINUTE, Engine.nextAlarm(ten, due, z))
        val off = data.copy(settings = AppSettings(ringAgainMinutes = 0))
        assertEquals(at("2026-12-28T03:45"), Engine.nextAlarm(off, due, z))
    }
    @Test fun unansweredDoseBecomesMissedAfterAnHour() {
        assertEquals(data, Engine.settle(data, due + 59 * MINUTE, z))
        val d = Engine.settle(data, due + HOUR, z)
        assertEquals(MISSED, d.records.last().status)
        assertTrue(d.ringingAt(due + HOUR).isEmpty())
        assertEquals(at("2026-12-28T03:45"), Engine.nextAlarm(d, due + HOUR, z))
    }
    @Test fun everyMissedDoseIsRecordedWhenThePhoneWasOff() {
        val d = Engine.settle(data, at("2026-12-29T09:00"), z)
        assertEquals(5, d.records.count { it.status == MISSED })
    }

    // Answers
    @Test fun takenStopsTheAlarmAndKeepsTheSchedule() {
        val d = Engine.mark(data, data.ringingAt(due).single(), TAKEN, due + 20 * MINUTE)
        assertTrue(d.ringingAt(due + 20 * MINUTE).isEmpty())
        assertEquals("a late dose must not move later alarms", at("2026-12-28T03:45"), Engine.nextAlarm(d, due + 20 * MINUTE, z))
    }
    @Test fun skippedIsNotTaken() {
        val d = Engine.mark(data, data.ringingAt(due).single(), SKIPPED, due)
        assertNull(d.records.last().takenAt)
        assertEquals(at("2026-12-27T11:45"), Engine.lastTaken(d, 1)?.takenAt)
    }
    @Test fun markingTwiceKeepsOneRecord() {
        val dose = data.ringingAt(due).single()
        val d = Engine.mark(Engine.mark(data, dose, SKIPPED, due), dose, TAKEN, due)
        assertEquals(1, d.records.count { it.key == dose.key })
    }
    @Test fun aDoseTakenEarlyDoesNotRing() {
        val dose = Engine.nextDose(data, start, z)!!
        val d = Engine.mark(data, dose, TAKEN, start)
        assertTrue(d.ringingAt(due).isEmpty())
        assertEquals("8 hours after it was taken", at("2026-12-27T19:50"), Engine.nextAlarm(d, start, z))
    }
    @Test fun undoWithinTheHourBringsTheAlarmBack() {
        val dose = data.ringingAt(due).single()
        val d = Engine.unmark(Engine.mark(data, dose, TAKEN, due), dose, due + MINUTE)
        assertEquals(1, d.ringingAt(due + MINUTE).size)
    }
    @Test fun undoOfAnOldDoseBecomesMissed() {
        val dose = data.ringingAt(due).single()
        val d = Engine.unmark(Engine.mark(data, dose, TAKEN, due), dose, due + 3 * HOUR)
        assertEquals(MISSED, d.records.single { it.key == dose.key }.status)
    }

    @Test fun aTimeTakenEarlierIsNeverInTheFuture() {
        val now = at("2026-12-28T00:20")
        assertEquals(at("2026-12-28T00:10"), Engine.pastTime(now, 0, 10, z))
        assertEquals(at("2026-12-27T23:50"), Engine.pastTime(now, 23, 50, z))
    }

    // Snooze
    @Test fun snoozeIsQuietThenRings() {
        val d = Engine.snooze(data, data.ringingAt(due).single(), due)
        assertTrue(d.ringingAt(due + 9 * MINUTE).isEmpty())
        assertEquals(due + 10 * MINUTE, Engine.nextAlarm(d, due, z))
        assertEquals(1, d.ringingAt(due + 10 * MINUTE).size)
        assertEquals(due + 15 * MINUTE, Engine.nextAlarm(d, due + 10 * MINUTE, z))
    }
    @Test fun snoozingLateInTheHourDoesNotLoseTheDose() {
        val late = due + 58 * MINUTE
        val d = Engine.snooze(data, data.ringingAt(late).single(), late)
        assertEquals(d, Engine.settle(d, late + 9 * MINUTE, z))
        assertEquals(1, d.ringingAt(late + 10 * MINUTE).size)
    }

    // Several medicines
    @Test fun twoMedicinesAtTheSameTimeBothRing() {
        val now = at("2026-12-26T09:00")
        val two = Engine.add(Engine.add(AppData(), daily("A", "08:00"), now, z), daily("B", "08:00"), now, z)
        val t = at("2026-12-27T08:00")
        assertEquals(2, two.ringingAt(t).size)
        val one = Engine.mark(two, two.ringingAt(t).first(), TAKEN, t)
        assertEquals(1, one.ringingAt(t).size)
    }

    // Pausing, editing, deleting
    @Test fun pausedNeverRingsAndResumingDoesNotCatchUp() {
        val off = Engine.setPaused(data, 1, true, start, z)
        assertNull(Engine.nextAlarm(off, start, z))
        val later = at("2026-12-28T12:00")
        val on = Engine.settle(Engine.setPaused(Engine.settle(off, later, z), 1, false, later, z), later, z)
        assertEquals(1, on.records.size)
        assertEquals(at("2026-12-28T19:45"), Engine.nextAlarm(on, later, z))
    }
    @Test fun editingOnlyTheNoteChangesNoTimes() {
        val d = Engine.edit(data, 1, draft.copy(note = "With water"), start, z)
        assertEquals("With water", d.medicines.single().note)
        assertEquals(data.records, d.records)
        assertEquals(due, Engine.nextAlarm(d, start, z))
    }
    @Test fun editingTheRepeatChangesLaterAlarmsButNotHistory() {
        val now = at("2026-12-27T21:00")
        val old = Engine.mark(data, data.ringingAt(due).single(), TAKEN, due)
        val d = Engine.edit(old, 1, draft.copy(repeat = Repeat(RepeatKind.HOURS, 12)), now, z)
        assertEquals(old.records, d.records)
        assertEquals(at("2026-12-27T23:45"), Engine.nextAlarm(d, now, z))
    }
    @Test fun correctingTheFirstDoseMovesItsRecord() {
        val d = Engine.edit(data, 1, draft.copy(firstDose = "2026-12-27T11:30"), start, z)
        assertEquals(at("2026-12-27T11:30"), d.records.single().dueAt)
        assertEquals(at("2026-12-27T19:30"), Engine.nextAlarm(d, start, z))
    }
    @Test fun movingADailyTimeJustAfterTakingItDoesNotRingAgain() {
        val d0 = Engine.add(AppData(), daily("Vitamin D", "08:00"), at("2026-12-26T09:00"), z)
        val t = at("2026-12-27T08:00")
        val taken = Engine.mark(d0, d0.ringingAt(t).single(), TAKEN, t)
        val now = at("2026-12-27T08:30")
        assertTrue(Engine.edit(taken, 1, daily("Vitamin D", "08:15"), now, z).ringingAt(now).isEmpty())
    }
    @Test fun deletingStopsAlarmsAndKeepsHistory() {
        val d = Engine.delete(data, 1)
        assertNull(Engine.nextAlarm(d, start, z))
        assertEquals(1, Engine.days(d, LocalDate.of(2026, 12, 27), LocalDate.of(2026, 12, 27), z).values.flatten().size)
    }
    @Test fun aNewMedicineNeverReusesADeletedId() {
        val d = Engine.add(Engine.delete(data, 1), draft, start, z)
        assertEquals(2, d.medicines.single().id)
    }

    // Course end
    @Test fun nothingRingsAfterTheCourseEnds() {
        val end = at("2027-01-03T03:45")
        val d = Engine.mark(Engine.settle(data, end, z), Engine.settle(data, end, z).ringingAt(end).single(), TAKEN, end)
        assertNull(Engine.nextAlarm(d, end, z))
    }

    // Wrong clock
    @Test fun aWrongFutureClockRepairsItself() {
        val broken = Engine.settle(data, at("2027-06-01T00:00"), z)
        val fixed = Engine.settle(broken, start, z)
        assertEquals(1, fixed.records.size)
        assertEquals(due, Engine.nextAlarm(fixed, start, z))
        val added = Engine.add(AppData(), draft, at("2030-01-01T00:00"), z)
        assertEquals(due, Engine.nextAlarm(Engine.settle(added, start, z), start, z))
    }

    // Travel
    @Test fun aDailyDoseAlreadyTakenDoesNotRingAgainAfterFlying() {
        val d0 = Engine.add(AppData(), daily("Vitamin D", "08:00"), at("2026-12-26T09:00"), z)
        val t = at("2026-12-27T08:00")
        val taken = Engine.mark(d0, d0.ringingAt(t).single(), TAKEN, t)
        val dubai = java.time.ZoneId.of("Asia/Dubai")
        assertTrue(Engine.ringing(taken, at("2026-12-27T08:00", dubai), dubai).isEmpty())
    }

    // Calendar and preview
    @Test fun calendarShowsTheWholeCourse() {
        val days = Engine.days(data, LocalDate.of(2026, 12, 1), LocalDate.of(2027, 1, 31), z)
        assertEquals(2, days[LocalDate.of(2026, 12, 27)]?.size)
        assertEquals(3, days[LocalDate.of(2026, 12, 28)]?.size)
        assertEquals(1, days[LocalDate.of(2027, 1, 3)]?.size)
        assertNull(days[LocalDate.of(2027, 1, 4)])
        assertNull(days[LocalDate.of(2026, 12, 26)])
    }
    @Test fun previewMatchesTheRealAlarms() {
        val shown = Engine.preview(draft, start, z)
        assertEquals(listOf(at("2026-12-27T11:45"), due, at("2026-12-28T03:45"), at("2026-12-28T11:45")), shown)
        assertEquals(shown[1], Engine.nextAlarm(data, start, z))
    }
    @Test fun restoringAnOldBackupDoesNotInventMissedDoses() {
        val now = at("2026-12-30T09:00")
        val d = Engine.settle(Engine.restored(data, now), now, z)
        assertEquals(1, d.records.size)
        assertEquals(at("2026-12-30T11:45"), Engine.nextAlarm(d, now, z))
    }
}

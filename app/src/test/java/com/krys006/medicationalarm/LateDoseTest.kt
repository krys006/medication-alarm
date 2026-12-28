package com.krys006.medicationalarm

import com.krys006.medicationalarm.domain.*
import com.krys006.medicationalarm.domain.DoseStatus.*
import org.junit.Assert.*
import org.junit.Test
import java.time.LocalDate

/** "Every X hours" counts from the time a dose was really taken. */
class LateDoseTest {
    private val z = MANILA
    private val draft = Draft("Amoxicillin", "1 capsule", "", "2026-12-27T11:45", Repeat(RepeatKind.HOURS, 8), 7)
    private val start = at("2026-12-27T11:50")
    private val due = at("2026-12-27T19:45")
    private val data = Engine.add(AppData(), draft, start, z)

    private fun AppData.next(t: String) = Engine.nextAlarm(this, at(t), z)
    private fun AppData.dose(t: Long) = Engine.open(this, t, z).last()
    private fun AppData.take(dose: Dose, t: String) = Engine.mark(this, dose, TAKEN, at(t), z)
    /** Takes the 7:45 PM dose at [t]. */
    private fun takenAt(t: String, from: AppData = data) = from.take(from.dose(due), t)
    private fun allDoses(d: AppData) =
        Engine.days(d, LocalDate.of(2026, 12, 27), LocalDate.of(2027, 1, 31), z).values.flatten()

    @Test fun lateMovesEveryLaterAlarm() {
        val d = takenAt("2026-12-27T20:30")
        assertEquals(at("2026-12-28T04:30"), d.next("2026-12-27T20:30"))
        assertEquals(at("2026-12-28T12:30"), Engine.nextDose(d, at("2026-12-28T04:30"), z)!!.dueAt)
        assertEquals(45 * MINUTE, Engine.moved(d, data.dose(due)))
    }

    @Test fun earlyMovesThemToo() {
        val d = data.take(Engine.nextDose(data, start, z)!!, "2026-12-27T19:00")
        assertEquals(at("2026-12-28T03:00"), d.next("2026-12-27T19:00"))
        assertEquals(-45 * MINUTE, Engine.moved(d, data.dose(due)))
    }

    @Test fun upToThirtyMinutesKeepsTheTimes() {
        for (t in listOf("2026-12-27T19:45", "2026-12-27T19:50", "2026-12-27T20:15")) {
            assertEquals(t, at("2026-12-28T03:45"), takenAt(t).next(t))
        }
        assertEquals(at("2026-12-28T04:16"), takenAt("2026-12-27T20:16").next("2026-12-27T20:16"))
    }

    @Test fun theNextAlarmIsNeverSoonerThanEightHoursAfterAMovedDose() {
        for (minutes in 31L..600L step 7) {
            val t = due + minutes * MINUTE
            val open = Engine.settle(data, t, z)
            val d = Engine.mark(open, Dose(1, "h$due", due), TAKEN, t, z)
            val moved = Engine.moved(d, Dose(1, "h$due", due)) != null
            if (moved) assertEquals(t + 8 * HOUR, Engine.nextAlarm(d, t, z))
        }
    }

    @Test fun skippedAndMissedKeepTheTimes() {
        val skipped = Engine.mark(data, data.dose(due), SKIPPED, at("2026-12-27T20:40"), z)
        assertEquals(at("2026-12-28T03:45"), skipped.next("2026-12-27T20:40"))
        val missed = Engine.settle(data, at("2026-12-27T21:00"), z)
        assertEquals(at("2026-12-28T03:45"), missed.next("2026-12-27T21:00"))
    }

    @Test fun aMissedDoseTakenAfterAllMovesTheAlarms() {
        val missed = Engine.settle(data, at("2026-12-27T21:00"), z)
        val d = missed.take(Dose(1, "h$due", due), "2026-12-27T22:00")
        assertEquals(at("2026-12-28T06:00"), d.next("2026-12-27T22:00"))
        assertEquals(1, d.records.count { it.dueAt == due })
    }

    @Test fun secondsAreDroppedSoTheAlarmRingsOnTheMinute() {
        val d = Engine.mark(data, data.dose(due), TAKEN, at("2026-12-27T20:30") + 42_000, z)
        assertEquals(at("2026-12-28T04:30"), d.next("2026-12-27T20:31"))
    }

    @Test fun lateTwiceAddsUp() {
        val one = takenAt("2026-12-27T20:30")
        val dose = one.dose(at("2026-12-28T04:30"))
        assertEquals(at("2026-12-28T04:30"), dose.dueAt)
        val two = one.take(dose, "2026-12-28T05:30")
        assertEquals(at("2026-12-28T13:30"), two.next("2026-12-28T05:30"))
        assertEquals(105 * MINUTE, Engine.anchor(two, 1)!!.shift)
    }

    @Test fun anOnTimeDoseAfterALateOneKeepsTheNewTimes() {
        val one = takenAt("2026-12-27T20:30")
        val two = one.take(one.dose(at("2026-12-28T04:30")), "2026-12-28T04:33")
        assertEquals(at("2026-12-28T12:30"), two.next("2026-12-28T04:33"))
    }

    @Test fun aSevenDayCourseKeepsItsTwentyOneDoses() {
        assertEquals(21, allDoses(data).size)
        assertEquals(21, allDoses(takenAt("2026-12-27T20:30")).size)
        assertEquals(at("2027-01-03T04:30"), allDoses(takenAt("2026-12-27T20:30")).last().dose.dueAt)
        val one = takenAt("2026-12-27T20:30")
        val two = one.take(one.dose(at("2026-12-28T04:30")), "2026-12-28T09:30")
        assertEquals(21, allDoses(two).size)
    }

    @Test fun undoPutsTheAlarmsBack() {
        val d = Engine.unmark(takenAt("2026-12-27T20:30"), data.dose(due), at("2026-12-27T20:31"))
        assertEquals(data.copy(records = d.records), d)
        assertEquals(1, Engine.ringing(d, at("2026-12-27T20:31"), z).size)
        val dose = Engine.mark(d, data.dose(due), SKIPPED, at("2026-12-27T20:32"), z)
        assertEquals(at("2026-12-28T03:45"), dose.next("2026-12-27T20:32"))
    }

    @Test fun correctingTheTimeMovesFromTheCorrectedTime() {
        val d = takenAt("2026-12-27T20:30").take(data.dose(due), "2026-12-27T21:00")
        assertEquals(at("2026-12-28T05:00"), d.next("2026-12-27T21:00"))
        assertEquals(75 * MINUTE, Engine.anchor(d, 1)!!.shift)
        val onTime = takenAt("2026-12-27T20:30").take(data.dose(due), "2026-12-27T19:50")
        assertEquals(at("2026-12-28T03:45"), onTime.next("2026-12-27T21:00"))
    }

    @Test fun correctingAnOldDoseIsOnlyHistory() {
        val later = Engine.settle(data, at("2026-12-28T05:00"), z)
        val d = later.take(Dose(1, "h$due", due), "2026-12-27T21:30")
        assertNull(Engine.moved(d, Dose(1, "h$due", due)))
        assertEquals(at("2026-12-28T11:45"), d.next("2026-12-28T05:00"))
    }

    @Test fun answeringSoLateThatTheNextOneIsAlsoDueReplacesIt() {
        // 3:45 AM is ringing when the 7:45 PM dose is entered as taken at 8:30 PM.
        val now = at("2026-12-28T03:50")
        val open = Engine.settle(data, now, z)
        assertEquals(1, Engine.ringing(open, now, z).size)
        val d = open.take(Dose(1, "h$due", due), "2026-12-27T20:30")
        assertTrue(Engine.ringing(d, now, z).isEmpty())
        assertEquals(at("2026-12-28T04:30"), d.next("2026-12-28T03:50"))
    }

    @Test fun earlierUnansweredDosesAreKeptAsMissed() {
        val hourly = Engine.add(AppData(), draft.copy(repeat = Repeat(RepeatKind.HOURS, 1), endDays = 0), start, z)
        val second = Dose(1, "h${at("2026-12-27T13:45")}", at("2026-12-27T13:45"))
        val snoozed = Engine.snooze(hourly, Engine.open(hourly, at("2026-12-27T12:45"), z).last(), at("2026-12-27T13:40"))
        val d = Engine.mark(snoozed, second, TAKEN, at("2026-12-27T14:20"), z)
        assertEquals(MISSED, d.records.single { it.dueAt == at("2026-12-27T12:45") }.status)
        assertTrue(d.snoozes.isEmpty())
        assertEquals(at("2026-12-27T15:20"), d.next("2026-12-27T14:20"))
    }

    @Test fun theSwitchKeepsTheOriginalTimes() {
        val keep = Engine.add(AppData(), draft.copy(moveLater = false), start, z)
        assertEquals(at("2026-12-28T03:45"), takenAt("2026-12-27T20:30", keep).next("2026-12-27T20:30"))
    }

    @Test fun turningTheSwitchOffLeavesTheCurrentTimesAlone() {
        val d = takenAt("2026-12-27T20:30")
        val off = Engine.edit(d, 1, draft.copy(moveLater = false), at("2026-12-27T21:00"), z)
        assertEquals(at("2026-12-28T04:30"), off.next("2026-12-27T21:00"))
        val late = off.take(off.dose(at("2026-12-28T04:30")), "2026-12-28T05:20")
        assertEquals(at("2026-12-28T12:30"), late.next("2026-12-28T05:20"))
    }

    @Test fun dailyMedicinesKeepTheirClockTime() {
        val d0 = Engine.add(AppData(), draft.copy(firstDose = "2026-12-26T08:00", repeat = Repeat(RepeatKind.DAYS, 1)), at("2026-12-26T09:00"), z)
        val d = d0.take(d0.dose(at("2026-12-27T08:00")), "2026-12-27T11:00")
        assertEquals(at("2026-12-28T08:00"), d.next("2026-12-27T11:00"))
    }

    @Test fun changingTheHoursCountsFromTheLateDose() {
        val d = Engine.edit(takenAt("2026-12-27T20:30"), 1, draft.copy(repeat = Repeat(RepeatKind.HOURS, 6)), at("2026-12-27T21:00"), z)
        assertEquals(at("2026-12-28T02:30"), d.next("2026-12-27T21:00"))
    }

    @Test fun correctingTheFirstDoseStartsTheScheduleOver() {
        val d = Engine.edit(takenAt("2026-12-27T20:30"), 1, draft.copy(firstDose = "2026-12-27T12:00"), at("2026-12-27T21:00"), z)
        assertNull(Engine.anchor(d, 1))
        assertEquals(at("2026-12-28T04:00"), d.next("2026-12-27T21:00"))
    }

    @Test fun pausingKeepsTheMovedTimes() {
        val t = at("2026-12-27T21:00")
        val d = Engine.setPaused(Engine.setPaused(takenAt("2026-12-27T20:30"), 1, true, t, z), 1, false, t, z)
        assertEquals(at("2026-12-28T04:30"), d.next("2026-12-27T21:00"))
    }

    @Test fun aMovedDoseRingsAgainSnoozesAndIsMissedLikeAnyOther() {
        val d = takenAt("2026-12-27T20:30")
        val t = at("2026-12-28T04:30")
        assertEquals(1, Engine.ringing(d, t, z).size)
        assertEquals(t + 5 * MINUTE, Engine.nextAlarm(d, t, z))
        assertEquals(t + 10 * MINUTE, Engine.nextAlarm(Engine.snooze(d, d.dose(t), t), t, z))
        val missed = Engine.settle(d, t + HOUR, z)
        assertEquals(MISSED, missed.records.last().status)
        assertEquals(at("2026-12-28T12:30"), Engine.nextAlarm(missed, t + HOUR, z))
    }

    @Test fun oneMedicineNeverMovesAnother() {
        val two = Engine.add(data, draft.copy(name = "Ibuprofen"), start, z)
        val dose = Engine.open(two, due, z).first { it.medicineId == 1L }
        val d = Engine.mark(two, dose, TAKEN, at("2026-12-27T20:30"), z)
        assertEquals(at("2026-12-28T03:45"), Engine.nextDose(d, at("2026-12-27T20:30"), z, 2)!!.dueAt)
    }

    @Test fun movedAlarmsSurviveABackup() {
        val now = at("2026-12-27T21:00")
        val d = Engine.restored(Codec.decode(Codec.encode(takenAt("2026-12-27T20:30"))), now)
        assertEquals(at("2026-12-28T04:30"), Engine.nextAlarm(d, now, z))
    }

    @Test fun previewShowsTheMovedAlarmsWhenEditing() {
        val d = takenAt("2026-12-27T20:30")
        val now = at("2026-12-27T21:00")
        val shown = Engine.preview(draft, now, z, d, d.medicines.single())
        assertEquals(Engine.nextAlarm(d, now, z), shown[1])
        val changed = draft.copy(firstDose = "2026-12-27T12:00")
        assertEquals(at("2026-12-28T04:00"), Engine.preview(changed, now, z, d, d.medicines.single())[1])
    }

    @Test fun anOlderDoseIsCorrectedOnItsOwnDay() {
        val now = at("2026-12-29T09:00")
        assertEquals(at("2026-12-27T20:30"), Engine.timeNear(due, now, 20, 30, z))
        assertEquals(at("2026-12-28T01:10"), Engine.timeNear(due, now, 1, 10, z))
        assertEquals(at("2026-12-26T23:00"), Engine.timeNear(at("2026-12-27T00:30"), now, 23, 0, z))
        assertEquals(at("2026-12-27T12:00"), Engine.timeNear(due, at("2026-12-27T20:00"), 12, 0, z))
        assertEquals(at("2026-12-26T23:00"), Engine.timeNear(due, at("2026-12-27T20:00"), 23, 0, z))
    }

    // History
    @Test fun historyListsEverythingNewestFirst() {
        var d = takenAt("2026-12-27T20:30")
        d = Engine.mark(d, d.dose(at("2026-12-28T04:30")), SKIPPED, at("2026-12-28T04:34"), z)
        d = Engine.explain(d, Engine.history(d).first().dose, "Felt sick")
        d = Engine.settle(d, at("2026-12-28T14:00"), z)
        assertEquals(listOf(MISSED, SKIPPED, TAKEN, TAKEN), Engine.history(d).map { it.status })
        assertEquals(1, Engine.history(d, HistoryFilter.LATE).size)
        assertEquals(1, Engine.history(d, HistoryFilter.SKIPPED).size)
        assertEquals(1, Engine.history(d, HistoryFilter.MISSED).size)
        assertTrue(Engine.history(d, medicineId = 9).isEmpty())
        val f = Format(z, false)
        assertEquals(
            listOf("Missed, no answer", "Skipped at 4:34 AM, felt sick", "Taken at 8:30 PM, 45 min late", "Taken, first dose"),
            Engine.history(d).map { f.outcome(it.record!!) },
        )
    }

    @Test fun aReasonCanBeClearedAndOnlyBelongsToSkippedDoses() {
        val taken = takenAt("2026-12-27T19:50")
        assertEquals(taken, Engine.explain(taken, data.dose(due), "Ran out"))
        val skipped = Engine.explain(Engine.mark(data, data.dose(due), SKIPPED, due, z), data.dose(due), "Ran out")
        assertEquals("", Engine.explain(skipped, data.dose(due), "").records.last().reason)
    }

    @Test fun aDoseTakenAfterMidnightShowsItsDate() {
        val missed = Engine.settle(data, at("2026-12-27T21:00"), z)
        val d = missed.take(Dose(1, "h$due", due), "2026-12-28T00:50")
        assertEquals("Taken at 12:50 AM on Dec 28, 5 hr 5 min late", Format(z, false).outcome(d.records.last()))
    }
}

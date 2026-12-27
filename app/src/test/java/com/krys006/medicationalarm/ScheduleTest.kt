package com.krys006.medicationalarm

import com.krys006.medicationalarm.domain.*
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

val MANILA: ZoneId = ZoneId.of("Asia/Manila")
fun at(text: String, zone: ZoneId = MANILA): Long = LocalDateTime.parse(text).atZone(zone).toInstant().toEpochMilli()

fun medicine(
    first: String = "2026-12-27T11:45",
    repeat: Repeat = Repeat(RepeatKind.HOURS, 8),
    endDays: Int = 0,
    zone: ZoneId = MANILA,
) = Medicine(1, "Amoxicillin", "1 capsule", "After food", first, zone.id, repeat, endDays)

class ScheduleTest {
    private fun times(m: Medicine, from: String, n: Int, zone: ZoneId = MANILA) =
        Schedule.occurrences(m, at(from, zone), zone).take(n).map { it.dueAt }.toList()

    @Test fun everyEightHoursCountsFromTheFirstDose() = assertEquals(
        listOf(at("2026-12-27T11:45"), at("2026-12-27T19:45"), at("2026-12-28T03:45"), at("2026-12-28T11:45")),
        times(medicine(), "2026-12-27T00:00", 4),
    )

    @Test fun startingLaterKeepsTheSameRhythm() = assertEquals(
        listOf(at("2027-02-10T03:45"), at("2027-02-10T11:45")),
        times(medicine(), "2027-02-09T19:46", 2),
    )

    @Test fun aDoseExactlyAtTheStartIsIncluded() =
        assertEquals(at("2026-12-27T19:45"), times(medicine(), "2026-12-27T19:45", 1).single())

    @Test fun hoursThatDoNotDivideTheDayDriftAsExpected() = assertEquals(
        listOf(at("2026-12-27T11:45"), at("2026-12-27T18:45"), at("2026-12-28T01:45"), at("2026-12-28T08:45")),
        times(medicine(repeat = Repeat(RepeatKind.HOURS, 7)), "2026-12-27T00:00", 4),
    )

    @Test fun sevenDaysOfEightHoursIsTwentyOneDoses() {
        val all = Schedule.occurrences(medicine(endDays = 7), 0, MANILA).toList()
        assertEquals(21, all.size)
        assertEquals(at("2027-01-03T03:45"), all.last().dueAt)
    }

    @Test fun everyTwoDaysKeepsTheClockTime() = assertEquals(
        listOf(at("2026-12-29T11:45"), at("2026-12-31T11:45"), at("2027-01-02T11:45")),
        times(medicine(repeat = Repeat(RepeatKind.DAYS, 2)), "2026-12-28T00:00", 3),
    )

    @Test fun fiveDailyDosesThenItStops() =
        assertEquals(5, Schedule.occurrences(medicine(repeat = Repeat(RepeatKind.DAYS, 1), endDays = 5), 0, MANILA).count())

    // December 27, 2026 is a Sunday.
    @Test fun weekdaysIncludeTheFirstDoseThenOnlyTheChosenDays() = assertEquals(
        listOf(at("2026-12-27T11:45"), at("2026-12-28T11:45"), at("2026-12-30T11:45"), at("2027-01-01T11:45")),
        times(medicine(repeat = Repeat(RepeatKind.WEEKDAYS, weekdays = setOf(1, 3, 5))), "2026-12-01T00:00", 4),
    )

    @Test fun noWeekdaysNeverLoopsForever() =
        assertEquals(1, Schedule.occurrences(medicine(repeat = Repeat(RepeatKind.WEEKDAYS)), 0, MANILA).count())

    @Test fun dailyDoseKeepsItsClockTimeAcrossDaylightSaving() {
        val ny = ZoneId.of("America/New_York")
        val m = medicine("2027-03-13T08:00", Repeat(RepeatKind.DAYS, 1), zone = ny)
        assertEquals(listOf(at("2027-03-13T08:00", ny), at("2027-03-14T08:00", ny)), times(m, "2027-03-13T00:00", 2, ny))
    }

    @Test fun hourlyDosesCountRealHoursAfterTravel() {
        val tokyo = ZoneId.of("Asia/Tokyo")
        val inTokyo = Schedule.occurrences(medicine(), at("2026-12-27T12:00"), tokyo).first()
        assertEquals(at("2026-12-27T19:45"), inTokyo.dueAt)
    }

    @Test fun dailyDoseKeepsItsKeyAfterTravel() {
        val m = medicine(repeat = Repeat(RepeatKind.DAYS, 1))
        val home = Schedule.occurrences(m, 0, MANILA).take(3).map { it.key }.toList()
        val away = Schedule.occurrences(m, 0, ZoneId.of("Asia/Tokyo")).take(3).map { it.key }.toList()
        assertEquals(home, away)
        assertTrue(home.toSet().size == 3)
    }
}

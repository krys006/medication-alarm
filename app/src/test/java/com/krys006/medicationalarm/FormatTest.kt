package com.krys006.medicationalarm

import com.krys006.medicationalarm.domain.*
import org.junit.Assert.*
import org.junit.Test

class FormatTest {
    private val f = Format(MANILA, h24 = false)
    private val now = at("2026-12-27T11:50")

    @Test fun times() {
        assertEquals("7:45 PM", f.time(at("2026-12-27T19:45")))
        assertEquals("7:45" to "PM", f.timeParts(at("2026-12-27T19:45")))
        assertEquals("19:45" to "", Format(MANILA, h24 = true).timeParts(at("2026-12-27T19:45")))
    }

    @Test fun days() {
        assertEquals("today", f.day(at("2026-12-27T23:59"), now))
        assertEquals("tomorrow", f.day(at("2026-12-28T00:00"), now))
        assertEquals("yesterday", f.day(at("2026-12-26T21:00"), now))
        assertEquals("Tue, Dec 29", f.day(at("2026-12-29T08:00"), now))
    }

    @Test fun moments() {
        assertEquals("today at 11:45 AM", f.moment(at("2026-12-27T11:45"), now))
        assertEquals("on Mon, Dec 7 at 11:58 PM", f.moment(at("2026-12-07T23:58"), now))
    }

    @Test fun countdown() {
        assertEquals("in 7 hours 55 minutes", Format.countdown(7 * HOUR + 55 * MINUTE))
        assertEquals("in 1 hour", Format.countdown(HOUR))
        assertEquals("in 1 minute", Format.countdown(20_000))
        assertEquals("in 2 days 1 hour", Format.countdown(2 * DAY + HOUR))
        assertEquals("now", Format.countdown(0))
    }

    @Test fun rules() {
        assertEquals("1 capsule, every 8 hours, 7 days", Format.rule(medicine(endDays = 7)))
        assertEquals("Every day", Format.rule(medicine(repeat = Repeat(RepeatKind.DAYS, 1)).copy(dose = "")))
        assertEquals("Sun, Mon, Fri", Format.repeat(Repeat(RepeatKind.WEEKDAYS, weekdays = setOf(5, 1, 7))))
    }

    @Test fun versions() {
        assertTrue(Versions.isNewer("v1.1.0", "1.0.0"))
        assertTrue(Versions.isNewer("v1.10.0", "1.9.0"))
        assertFalse(Versions.isNewer("v1.0.0", "1.0.0"))
        assertFalse(Versions.isNewer("v1.0", "1.0.1"))
        assertFalse(Versions.isNewer("nonsense", "1.0.0"))
    }
}

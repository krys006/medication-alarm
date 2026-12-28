package com.krys006.medicationalarm.domain

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

/** Words and numbers shown on screen. */
class Format(val zone: ZoneId, val h24: Boolean) {
    private val clock = DateTimeFormatter.ofPattern(if (h24) "HH:mm" else "h:mm a", Locale.US)

    fun time(at: Long): String = Instant.ofEpochMilli(at).atZone(zone).format(clock)

    /** "7:45" and "PM", so the screens can draw them in different sizes. */
    fun timeParts(at: Long): Pair<String, String> =
        time(at).split(" ").let { it[0] to it.getOrElse(1) { "" } }

    fun date(at: Long): LocalDate = Instant.ofEpochMilli(at).atZone(zone).toLocalDate()

    /** "today", "tomorrow", "yesterday" or "Tue, Dec 29". */
    fun day(at: Long, now: Long): String {
        val d = date(at)
        val today = date(now)
        return when (d) {
            today -> "today"
            today.plusDays(1) -> "tomorrow"
            today.minusDays(1) -> "yesterday"
            else -> d.format(DateTimeFormatter.ofPattern("EEE, MMM d", Locale.US))
        }
    }

    /** "today at 7:45 PM" or "on Tue, Dec 29 at 7:45 PM". */
    fun moment(at: Long, now: Long): String = day(at, now).let { if (", " in it) "on $it" else it } + " at " + time(at)

    /** "Taken at 8:30 PM, 45 min late", "Skipped at 9:04 PM, felt sick" or "Missed, no answer". */
    fun outcome(r: DoseRecord): String = when (r.status) {
        DoseStatus.TAKEN -> {
            val at = r.takenAt ?: r.dueAt
            val off = minutesLate(at, r.dueAt)
            val far = off > MOVE_AFTER || off < -MOVE_AFTER
            when {
                r.first && off == 0L -> "Taken, first dose"
                far -> "Taken ${near(at, r.dueAt)}, ${span(off * MINUTE)} ${if (off > 0) "late" else "early"}"
                else -> "Taken ${near(at, r.dueAt)}"
            }
        }
        DoseStatus.SKIPPED -> "Skipped" + (r.answeredAt?.let { " " + near(it, r.dueAt) } ?: "") +
            if (r.reason.isBlank()) "" else ", " + r.reason.replaceFirstChar { it.lowercase() }
        DoseStatus.MISSED -> "Missed, no answer"
    }

    /** The clock time, with the date only when it isn't the day the dose was due. */
    private fun near(at: Long, dueAt: Long) =
        "at " + time(at) + if (date(at) == date(dueAt)) "" else " on " + date(at).format(DateTimeFormatter.ofPattern("MMM d", Locale.US))

    fun longDate(d: LocalDate): String = d.format(DateTimeFormatter.ofPattern("EEEE, MMMM d", Locale.US))

    companion object {
        fun countdown(ms: Long): String {
            val minutes = (ms + MINUTE - 1) / MINUTE
            val d = minutes / 1440
            val h = minutes / 60 % 24
            val m = minutes % 60
            fun n(v: Long, unit: String) = if (v == 1L) "1 $unit" else "$v ${unit}s"
            return when {
                minutes <= 0 -> "now"
                d > 0 -> "in " + n(d, "day") + if (h > 0) " " + n(h, "hour") else ""
                h > 0 -> "in " + n(h, "hour") + if (m > 0) " " + n(m, "minute") else ""
                else -> "in " + n(m, "minute")
            }
        }

        /** "45 min", "1 hr" or "2 hr 5 min", ignoring the sign. */
        fun span(ms: Long): String {
            val m = kotlin.math.abs(ms) / MINUTE
            return listOfNotNull(if (m >= 60) "${m / 60} hr" else null, if (m % 60 > 0 || m < 60) "${m % 60} min" else null).joinToString(" ")
        }

        fun repeat(r: Repeat): String = when (r.kind) {
            RepeatKind.HOURS -> if (r.every == 1) "every hour" else "every ${r.every} hours"
            RepeatKind.DAYS -> if (r.every == 1) "every day" else "every ${r.every} days"
            RepeatKind.WEEKDAYS -> if (r.weekdays.size == 7) "every day" else
                (listOf(7) + (1..6)).filter { it in r.weekdays }
                    .joinToString(", ") { DayOfWeek.of(it).getDisplayName(TextStyle.SHORT, Locale.US) }
        }

        fun rule(m: Medicine): String =
            listOfNotNull(m.dose.ifBlank { null }, repeat(m.repeat), if (m.endDays > 0) "${m.endDays} days" else null)
                .joinToString(", ").replaceFirstChar { it.uppercase() }
    }
}

object Versions {
    /** True when [found], such as "v1.2.0", is newer than [current]. */
    fun isNewer(found: String, current: String): Boolean {
        fun parts(v: String): List<Int>? =
            v.trim().removePrefix("v").split(".").map { it.toIntOrNull() }.takeIf { null !in it }?.filterNotNull()
        val a = parts(found) ?: return false
        val b = parts(current) ?: return false
        for (i in 0 until maxOf(a.size, b.size)) {
            val x = a.getOrElse(i) { 0 }
            val y = b.getOrElse(i) { 0 }
            if (x != y) return x > y
        }
        return false
    }
}

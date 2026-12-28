package com.krys006.medicationalarm.domain

import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.temporal.ChronoUnit

const val MINUTE = 60_000L
const val HOUR = 60 * MINUTE
const val DAY = 24 * HOUR

/**
 * Works out dose times. Everything counts from the first dose, or, for "every X hours", from the
 * last dose that was taken well off its time.
 */
object Schedule {

    fun firstDoseAt(m: Medicine, zone: ZoneId): Long {
        val z = if (m.repeat.kind == RepeatKind.HOURS) zoneOf(m.zone, zone) else zone
        return LocalDateTime.parse(m.firstDose).atZone(z).toInstant().toEpochMilli()
    }

    /** Doses due at or after [from], earliest first. May never end, so always limit it. */
    fun occurrences(m: Medicine, from: Long, zone: ZoneId, anchor: Anchor? = null): Sequence<Dose> =
        if (m.repeat.kind == RepeatKind.HOURS) hourly(m, from, zone, anchor) else byDate(m, from, zone)

    private fun hourly(m: Medicine, from: Long, zone: ZoneId, anchor: Anchor?): Sequence<Dose> {
        val first = firstDoseAt(m, zone)
        val step = m.repeat.every.coerceAtLeast(1) * HOUR
        // Whole minutes, so an alarm shown as 4:30 rings at 4:30.
        val start = if (anchor == null) first else anchor.takenAt / MINUTE * MINUTE + step
        // A moved course ends later by the same amount, so it keeps its number of doses.
        val end = if (m.endDays > 0) first + m.endDays * DAY + (anchor?.shift ?: 0) else Long.MAX_VALUE
        val prefix = if (anchor == null) "h" else "m${anchor.dueAt}-"
        val n = if (from <= start) 0 else (from - start + step - 1) / step
        return generateSequence(start + n * step) { it + step }
            .takeWhile { it < end }
            .map { Dose(m.id, "$prefix$it", it) }
    }

    private fun byDate(m: Medicine, from: Long, zone: ZoneId): Sequence<Dose> {
        val first = LocalDateTime.parse(m.firstDose)
        val start = first.toLocalDate()
        val time = first.toLocalTime()
        val fromDate = Instant.ofEpochMilli(from).atZone(zone).toLocalDate()
        val daysIn = ChronoUnit.DAYS.between(start, fromDate).coerceAtLeast(0)

        val dates: Sequence<LocalDate> = if (m.repeat.kind == RepeatKind.DAYS) {
            val every = m.repeat.every.coerceAtLeast(1).toLong()
            generateSequence(daysIn / every * every) { it + every }.map { start.plusDays(it) }
        } else if (m.repeat.weekdays.isEmpty()) {
            sequenceOf(start)
        } else {
            generateSequence(daysIn) { it + 1 }.map { start.plusDays(it) }
                .filter { it == start || it.dayOfWeek.value in m.repeat.weekdays }
        }
        val end = if (m.endDays > 0) start.plusDays(m.endDays.toLong()) else null
        return dates
            .takeWhile { end == null || it < end }
            .map { Dose(m.id, "d${it}T$time", it.atTime(time).atZone(zone).toInstant().toEpochMilli()) }
            .dropWhile { it.dueAt < from }
    }

    private fun zoneOf(id: String, fallback: ZoneId): ZoneId =
        runCatching { ZoneId.of(id) }.getOrDefault(fallback)
}

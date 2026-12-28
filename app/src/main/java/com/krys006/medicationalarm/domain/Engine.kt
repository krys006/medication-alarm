package com.krys006.medicationalarm.domain

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** How long an unanswered dose stays open before it counts as missed. */
const val RING_WINDOW = 60 * MINUTE
const val SNOOZE = 10 * MINUTE

/**
 * A dose taken more than this far from its time moves the later "every X hours" alarms.
 * Hospitals use 30 minutes either side as the limit for medicines where timing matters most
 * (ISMP Acute Care Guidelines for Timely Administration of Scheduled Medications).
 */
const val MOVE_AFTER = 30 // minutes

/** Whole minutes between the clock times, so 8:15:40 for a 7:45 dose is 30 minutes late. */
fun minutesLate(takenAt: Long, dueAt: Long): Long = takenAt / MINUTE - dueAt / MINUTE

/** One line in a day's list. [status] is null while there is no answer yet. */
data class DayDose(
    val dose: Dose,
    val name: String,
    val doseText: String,
    val status: DoseStatus?,
    val takenAt: Long?,
    val record: DoseRecord? = null,
)

enum class HistoryFilter(val label: String, val accepts: (DoseRecord) -> Boolean) {
    ALL("All", { true }),
    LATE("Late", { it.status == DoseStatus.TAKEN && it.takenAt != null && minutesLate(it.takenAt, it.dueAt) > MOVE_AFTER }),
    SKIPPED("Skipped", { it.status == DoseStatus.SKIPPED }),
    MISSED("Missed", { it.status == DoseStatus.MISSED }),
}

/** What the Add medicine form collects. */
data class Draft(
    val name: String,
    val dose: String,
    val note: String,
    val firstDose: String,
    val repeat: Repeat,
    val endDays: Int,
    val moveLater: Boolean = true,
)

/**
 * All the rules of the app, as plain functions from old data to new data.
 * Nothing here touches Android, so every rule can be tested on its own.
 */
object Engine {

    private fun answered(data: AppData): Set<Pair<Long, String>> =
        data.records.mapTo(HashSet()) { it.medicineId to it.key }

    /** The last dose that moved this medicine's alarms, or null while they follow the first dose. */
    fun anchor(data: AppData, medicineId: Long): Anchor? =
        data.records.filter { it.medicineId == medicineId && it.shift != null && it.takenAt != null }
            .maxByOrNull { it.dueAt }?.let { Anchor(it.dueAt, it.takenAt!!, it.shift!!) }

    private fun planned(data: AppData, m: Medicine, from: Long, zone: ZoneId): Sequence<Dose> =
        Schedule.occurrences(m, from, zone, anchor(data, m.id))

    private fun snoozeOf(data: AppData, d: Dose): Long? =
        data.snoozes.find { it.medicineId == d.medicineId && it.key == d.key }?.until

    private fun ringBase(data: AppData, d: Dose): Long = snoozeOf(data, d) ?: d.dueAt

    private fun deadline(data: AppData, d: Dose): Long = ringBase(data, d) + RING_WINDOW

    /** Doses that are due and have no answer, oldest first. */
    fun open(data: AppData, now: Long, zone: ZoneId): List<Dose> {
        val done = answered(data)
        return data.medicines.filter { !it.paused }.flatMap { m ->
            planned(data, m, m.activeFrom, zone)
                .takeWhile { it.dueAt <= now }
                .filter { (it.medicineId to it.key) !in done }
                .toList()
        }.sortedBy { it.dueAt }
    }

    /**
     * Records unanswered doses as missed once their hour is up. Also repairs data written while
     * the phone's clock was wrongly set to the future.
     */
    fun settle(data: AppData, now: Long, zone: ZoneId): AppData {
        val sane = data.copy(
            medicines = data.medicines.map { if (it.activeFrom > now) it.copy(activeFrom = now) else it },
            records = data.records.filterNot { it.status == DoseStatus.MISSED && it.dueAt > now },
        )
        val late = open(sane, now, zone).filter { now >= deadline(sane, it) }
        val result = if (late.isEmpty()) sane else miss(sane, late)
        return if (result == data) data else result
    }

    private fun miss(data: AppData, doses: List<Dose>): AppData {
        val byId = data.medicines.associateBy { it.id }
        val added = doses.mapNotNull { d ->
            byId[d.medicineId]?.let { DoseRecord(d.medicineId, d.key, d.dueAt, DoseStatus.MISSED, null, it.name, it.dose) }
        }
        val gone = doses.mapTo(HashSet()) { it.medicineId to it.key }
        return data.copy(
            records = data.records + added,
            snoozes = data.snoozes.filterNot { (it.medicineId to it.key) in gone },
        )
    }

    /** Doses the alarm should be asking about right now. */
    fun ringing(data: AppData, now: Long, zone: ZoneId): List<Dose> =
        open(data, now, zone).filter { ringBase(data, it) <= now && now < deadline(data, it) }

    /** The next moment after [now] when the phone has to ring, or null. */
    fun nextAlarm(data: AppData, now: Long, zone: ZoneId): Long? {
        val again = data.settings.ringAgainMinutes * MINUTE
        val repeats = open(data, now, zone).mapNotNull { d ->
            val base = ringBase(data, d)
            when {
                base > now -> base
                again <= 0 -> null
                else -> (base + ((now - base) / again + 1) * again).takeIf { it < deadline(data, d) }
            }
        }
        return (repeats + listOfNotNull(nextDose(data, now, zone)?.dueAt)).minOrNull()
    }

    /** The next unanswered dose in the future. */
    fun nextDose(data: AppData, now: Long, zone: ZoneId, medicineId: Long? = null): Dose? {
        val done = answered(data)
        return data.medicines
            .filter { !it.paused && (medicineId == null || it.id == medicineId) }
            .mapNotNull { m ->
                planned(data, m, maxOf(m.activeFrom, now + 1), zone)
                    .firstOrNull { (it.medicineId to it.key) !in done }
            }
            .minByOrNull { it.dueAt }
    }

    /** Unanswered doses close enough for the "coming up" notification. */
    fun upcoming(data: AppData, now: Long, zone: ZoneId): List<Dose> {
        val done = answered(data)
        val until = now + data.settings.remindBefore * MINUTE
        return data.medicines.filter { !it.paused }.flatMap { m ->
            planned(data, m, maxOf(m.activeFrom, now + 1), zone).takeWhile { it.dueAt <= until }
                .filter { (it.medicineId to it.key) !in done }.toList()
        }.sortedBy { it.dueAt }
    }

    /** The next moment after [now] to show that notification, or null. */
    fun nextReminder(data: AppData, now: Long, zone: ZoneId): Long? {
        val before = data.settings.remindBefore * MINUTE
        if (before <= 0) return null
        return nextDose(data, now + before, zone)?.let { it.dueAt - before }
    }

    fun lastTaken(data: AppData, medicineId: Long): DoseRecord? =
        data.records.filter { it.medicineId == medicineId && it.status == DoseStatus.TAKEN }
            .maxByOrNull { it.takenAt ?: it.dueAt }

    // ---- Answers ----

    fun mark(data: AppData, d: Dose, status: DoseStatus, at: Long, zone: ZoneId = ZoneId.systemDefault()): AppData {
        val old = data.records.find { it.medicineId == d.medicineId && it.key == d.key }
        val m = data.medicines.find { it.id == d.medicineId }
        val name = m?.name ?: old?.name ?: return data
        var rest = data.copy(
            records = data.records.filterNot { it.medicineId == d.medicineId && it.key == d.key },
            snoozes = data.snoozes.filterNot { it.medicineId == d.medicineId && it.key == d.key },
        )
        val off = minutesLate(at, d.dueAt)
        val moves = m != null && m.moveLater && m.repeat.kind == RepeatKind.HOURS && status == DoseStatus.TAKEN &&
            (off > MOVE_AFTER || off < -MOVE_AFTER) &&
            // Correcting an old dose is only history: later doses have already been answered.
            rest.records.none { it.medicineId == d.medicineId && it.dueAt > d.dueAt }
        var shift: Long? = null
        if (moves) {
            shift = (anchor(rest, d.medicineId)?.shift ?: 0) + at / MINUTE * MINUTE - d.dueAt
            // Earlier doses without an answer would drop off the moved schedule, so they go into history first.
            val done = answered(rest)
            val skippedOver = planned(rest, m!!, m.activeFrom, zone).takeWhile { it.dueAt < d.dueAt }
                .filter { (it.medicineId to it.key) !in done }.toList()
            rest = miss(rest, skippedOver).let { r -> r.copy(snoozes = r.snoozes.filterNot { it.medicineId == d.medicineId }) }
        }
        val record = DoseRecord(
            d.medicineId, d.key, d.dueAt, status, if (status == DoseStatus.TAKEN) at else null,
            name, m?.dose ?: old?.dose.orEmpty(), old?.first ?: false, shift,
            answeredAt = if (status == DoseStatus.SKIPPED) at else null,
        )
        return rest.copy(records = rest.records + record)
    }

    /** How far this dose moved the later alarms, or null if it didn't. */
    fun moved(data: AppData, d: Dose): Long? =
        data.records.find { it.medicineId == d.medicineId && it.key == d.key }
            ?.takeIf { it.shift != null && it.takenAt != null }?.let { it.takenAt!! / MINUTE * MINUTE - it.dueAt }

    /** Notes why a dose was skipped. An empty [reason] clears it. */
    fun explain(data: AppData, d: Dose, reason: String): AppData = data.copy(
        records = data.records.map {
            if (it.medicineId == d.medicineId && it.key == d.key && it.status == DoseStatus.SKIPPED) it.copy(reason = reason) else it
        },
    )

    /** Takes back an answer. A dose that is too old to ring again becomes missed instead. */
    fun unmark(data: AppData, d: Dose, now: Long): AppData {
        val m = data.medicines.find { it.id == d.medicineId }
        val canRing = m != null && !m.paused && d.dueAt >= m.activeFrom && now < d.dueAt + RING_WINDOW
        if (!canRing) return mark(data, d, DoseStatus.MISSED, now)
        return data.copy(
            records = data.records.filterNot { it.medicineId == d.medicineId && it.key == d.key },
            snoozes = data.snoozes.filterNot { it.medicineId == d.medicineId && it.key == d.key },
        )
    }

    /** A clock time that has already passed: today if possible, otherwise yesterday. */
    fun pastTime(now: Long, hour: Int, minute: Int, zone: ZoneId): Long {
        val today = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        fun on(d: LocalDate) = d.atTime(hour, minute).atZone(zone).toInstant().toEpochMilli()
        return on(today).takeIf { it <= now } ?: on(today.minusDays(1))
    }

    /** The [hour]:[minute] closest to when a dose was due, but never in the future. For correcting older doses. */
    fun timeNear(dueAt: Long, now: Long, hour: Int, minute: Int, zone: ZoneId): Long {
        val day = Instant.ofEpochMilli(dueAt).atZone(zone).toLocalDate()
        return (-1L..1L).map { day.plusDays(it).atTime(hour, minute).atZone(zone).toInstant().toEpochMilli() }
            .filter { it <= now }.minBy { kotlin.math.abs(it - dueAt) }
    }

    fun snooze(data: AppData, d: Dose, now: Long): AppData = data.copy(
        snoozes = data.snoozes.filterNot { it.medicineId == d.medicineId && it.key == d.key } +
            Snooze(d.medicineId, d.key, now + SNOOZE),
    )

    // ---- Medicines ----

    fun problem(draft: Draft): String? = when {
        draft.name.isBlank() -> "Type the name of the medicine."
        draft.repeat.kind == RepeatKind.WEEKDAYS && draft.repeat.weekdays.isEmpty() -> "Pick at least one weekday."
        else -> null
    }

    private fun Draft.toMedicine(id: Long, zone: ZoneId) = Medicine(
        id, name.trim(), dose.trim(), note.trim(), firstDose, zone.id, repeat, endDays, moveLater = moveLater,
    )

    fun add(data: AppData, draft: Draft, now: Long, zone: ZoneId): AppData {
        val m = draft.toMedicine(data.nextId, zone)
        val first = Schedule.firstDoseAt(m, zone)
        // A dose that came due within the last hour still rings, so setting up late misses nothing.
        val active = if (first <= now) maxOf(first + 1, now - RING_WINDOW + 1) else now
        val added = data.copy(nextId = data.nextId + 1, medicines = data.medicines + m.copy(activeFrom = active))
        return recordFirst(added, m, now, zone)
    }

    private fun recordFirst(data: AppData, m: Medicine, now: Long, zone: ZoneId): AppData {
        val d = Schedule.occurrences(m, Long.MIN_VALUE / 2, zone).first()
        if (d.dueAt > now || data.records.any { it.medicineId == m.id && it.key == d.key }) return data
        return data.copy(
            records = data.records + DoseRecord(m.id, d.key, d.dueAt, DoseStatus.TAKEN, d.dueAt, m.name, m.dose, first = true),
        )
    }

    fun edit(data: AppData, id: Long, draft: Draft, now: Long, zone: ZoneId): AppData {
        val old = data.medicines.find { it.id == id } ?: return data
        val new = draft.toMedicine(id, zone).copy(paused = old.paused, activeFrom = old.activeFrom)
        val sameTimes = old.firstDose == new.firstDose && old.repeat == new.repeat && old.endDays == new.endDays
        if (sameTimes) return data.replace(new.copy(zone = old.zone))

        val closed = closePast(data, old, now, zone).replace(new.copy(activeFrom = now))
        if (old.firstDose == new.firstDose) return closed
        // A corrected first dose starts the schedule over, so earlier moves no longer apply.
        val moved = closed.copy(
            records = closed.records.filterNot { it.medicineId == id && it.first }
                .map { if (it.medicineId == id) it.copy(shift = null) else it },
        )
        return recordFirst(moved, new, now, zone)
    }

    /** Fixes everything already due into history, so a new schedule cannot rewrite the past. */
    private fun closePast(data: AppData, m: Medicine, now: Long, zone: ZoneId): AppData =
        miss(data, open(data, now, zone).filter { it.medicineId == m.id })
            .let { d -> d.copy(snoozes = d.snoozes.filterNot { it.medicineId == m.id }) }

    fun setPaused(data: AppData, id: Long, paused: Boolean, now: Long, zone: ZoneId): AppData {
        val m = data.medicines.find { it.id == id } ?: return data
        if (m.paused == paused) return data
        return if (paused) closePast(data, m, now, zone).replace(m.copy(paused = true))
        else data.replace(m.copy(paused = false, activeFrom = now))
    }

    /** Past doses stay in the calendar. */
    fun delete(data: AppData, id: Long): AppData = data.copy(
        medicines = data.medicines.filterNot { it.id == id },
        snoozes = data.snoozes.filterNot { it.medicineId == id },
    )

    private fun AppData.replace(m: Medicine) = copy(medicines = medicines.map { if (it.id == m.id) m else it })

    /** Doses between the backup and now are unknown, so they are not counted as missed. */
    fun restored(backup: AppData, now: Long): AppData = backup.copy(
        medicines = backup.medicines.map { it.copy(activeFrom = now) },
        snoozes = emptyList(),
        settings = backup.settings.copy(setupDone = true),
    )

    // ---- Lists for the screens ----

    /** History for the past and the schedule for the future, for days [from] to [to], both included. */
    fun days(data: AppData, from: LocalDate, to: LocalDate, zone: ZoneId): Map<LocalDate, List<DayDose>> {
        val start = from.atStartOfDay(zone).toInstant().toEpochMilli()
        val end = to.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        val done = answered(data)
        val past = data.records.filter { it.dueAt in start until end }.map { r ->
            dayDose(r)
        }
        val planned = data.medicines.filter { !it.paused }.flatMap { m ->
            planned(data, m, maxOf(m.activeFrom, start), zone)
                .takeWhile { it.dueAt < end }
                .filter { (it.medicineId to it.key) !in done }
                .map { DayDose(it, m.name, m.dose, null, null) }
                .toList()
        }
        return (past + planned).sortedWith(compareBy({ it.dose.dueAt }, { it.name }))
            .groupBy { Instant.ofEpochMilli(it.dose.dueAt).atZone(zone).toLocalDate() }
    }

    private fun dayDose(r: DoseRecord) =
        DayDose(Dose(r.medicineId, r.key, r.dueAt), r.name, r.dose, r.status, r.takenAt, r)

    /** Every recorded dose, newest first. */
    fun history(data: AppData, filter: HistoryFilter = HistoryFilter.ALL, medicineId: Long = 0): List<DayDose> =
        data.records.filter { (medicineId == 0L || it.medicineId == medicineId) && filter.accepts(it) }
            .sortedByDescending { it.dueAt }.map(::dayDose)

    /** The first dose, then the next alarms, for the form's preview. [old] is the medicine being edited. */
    fun preview(draft: Draft, now: Long, zone: ZoneId, data: AppData = AppData(), old: Medicine? = null, count: Int = 4): List<Long> {
        val m = draft.toMedicine(0, zone).let { if (old != null && old.firstDose == it.firstDose) it.copy(zone = old.zone) else it }
        val first = Schedule.firstDoseAt(m, zone)
        val anchor = old?.takeIf { it.firstDose == draft.firstDose }?.let { anchor(data, it.id) }
        val from = if (old == null) now - RING_WINDOW + 1 else now
        val next = Schedule.occurrences(m, maxOf(first + 1, from), zone, anchor).take(count - 1)
        return listOf(first) + next.map { it.dueAt }
    }
}

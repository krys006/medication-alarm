package com.krys006.medicationalarm.domain

import kotlinx.serialization.Serializable

/**
 * Everything the app remembers. The same structure is used for the file on the phone and for
 * backups. When a saved field changes meaning or name, raise [DATA_VERSION] and add a step to
 * [Codec.migrations]. Adding a new field only needs a default value.
 */
const val DATA_VERSION = 1

@Serializable
data class AppData(
    val version: Int = DATA_VERSION,
    val nextId: Long = 1,
    val medicines: List<Medicine> = emptyList(),
    val records: List<DoseRecord> = emptyList(),
    val snoozes: List<Snooze> = emptyList(),
    val settings: AppSettings = AppSettings(),
)

@Serializable
enum class RepeatKind { HOURS, DAYS, WEEKDAYS }

/** [weekdays] uses 1 for Monday to 7 for Sunday. */
@Serializable
data class Repeat(val kind: RepeatKind, val every: Int = 1, val weekdays: Set<Int> = emptySet())

/**
 * @property firstDose local date and time, such as 2026-12-27T11:45
 * @property zone time zone where the first dose was taken; "every X hours" counts real hours from it
 * @property endDays stop this many days after the first dose, 0 for no end
 * @property moveLater for "every X hours": a dose taken well off its time moves the later alarms
 * @property activeFrom doses due before this moment are not expected to have an answer
 */
@Serializable
data class Medicine(
    val id: Long,
    val name: String,
    val dose: String = "",
    val note: String = "",
    val firstDose: String,
    val zone: String,
    val repeat: Repeat,
    val endDays: Int = 0,
    val paused: Boolean = false,
    val activeFrom: Long = 0,
    val moveLater: Boolean = true,
)

@Serializable
enum class DoseStatus { TAKEN, SKIPPED, MISSED }

/**
 * What happened to one dose. The name is copied so history survives edits and deletions.
 *
 * @property shift set when this dose moved the later alarms: how far, in total, the schedule is
 * now from the one that started at the first dose
 * @property answeredAt when the person tapped Skip
 */
@Serializable
data class DoseRecord(
    val medicineId: Long,
    val key: String,
    val dueAt: Long,
    val status: DoseStatus,
    val takenAt: Long? = null,
    val name: String,
    val dose: String = "",
    val first: Boolean = false,
    val shift: Long? = null,
    val answeredAt: Long? = null,
    val reason: String = "",
)

@Serializable
data class Snooze(val medicineId: Long, val key: String, val until: Long)

@Serializable
data class AppSettings(
    val dark: Boolean = false,
    val ringAgainMinutes: Int = 5,
    /** Minutes before an alarm to show a notification, or 0 for none. */
    val remindBefore: Int = 10,
    val hideFullScreenTip: Boolean = false,
    val lastBackupAt: Long? = null,
    val setupDone: Boolean = false,
)

/** Later "every X hours" doses count from [takenAt], the time dose [dueAt] was really taken. */
data class Anchor(val dueAt: Long, val takenAt: Long, val shift: Long)

/** One dose at one moment. [key] stays the same if the phone changes time zone. */
data class Dose(val medicineId: Long, val key: String, val dueAt: Long)

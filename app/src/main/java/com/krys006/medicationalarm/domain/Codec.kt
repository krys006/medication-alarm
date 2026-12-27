package com.krys006.medicationalarm.domain

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.decodeFromJsonElement
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.time.LocalDateTime

class BadBackup(message: String) : Exception(message)

/** Reads and writes the saved file. Old versions are upgraded step by step, never wiped. */
object Codec {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true; prettyPrint = true }

    /** migrations[1] turns version 1 into version 2, and so on. */
    val migrations: Map<Int, (JsonObject) -> JsonObject> = emptyMap()

    fun encode(data: AppData): String = json.encodeToString(AppData.serializer(), data.copy(version = DATA_VERSION))

    fun decode(text: String): AppData = decode(text, migrations, DATA_VERSION)

    internal fun decode(text: String, steps: Map<Int, (JsonObject) -> JsonObject>, target: Int): AppData {
        try {
            var root = json.parseToJsonElement(text).jsonObject
            if ("medicines" !in root) throw BadBackup("This file isn't a Medication Alarm backup.")
            var version = root["version"]?.jsonPrimitive?.int ?: throw BadBackup("This file isn't a Medication Alarm backup.")
            if (version > target) throw BadBackup("This backup is from a newer version. Update the app first.")
            while (version < target) {
                root = steps[version]?.invoke(root) ?: throw BadBackup("This backup is too old to read.")
                version++
                root = JsonObject(root + ("version" to JsonPrimitive(version)))
            }
            val data = json.decodeFromJsonElement<AppData>(root)
            data.medicines.forEach { m ->
                LocalDateTime.parse(m.firstDose)
                require(m.repeat.every >= 1 && m.repeat.weekdays.all { it in 1..7 })
            }
            val highest = (data.medicines.map { it.id } + data.records.map { it.medicineId }).maxOrNull() ?: 0
            return data.copy(nextId = maxOf(data.nextId, highest + 1))
        } catch (e: BadBackup) {
            throw e
        } catch (e: Exception) {
            throw BadBackup("This file is damaged or isn't a Medication Alarm backup.")
        }
    }
}

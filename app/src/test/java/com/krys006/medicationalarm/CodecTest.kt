package com.krys006.medicationalarm

import com.krys006.medicationalarm.domain.*
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.*
import org.junit.Test

class CodecTest {
    private val v1 = javaClass.getResource("/backup-v1.json")!!.readText()

    private fun failsToRead(text: String): String = try {
        Codec.decode(text); throw AssertionError("should not be readable")
    } catch (e: BadBackup) { e.message!! }

    @Test fun savingAndReadingGivesTheSameData() {
        val data = Codec.decode(v1)
        assertEquals(data, Codec.decode(Codec.encode(data)))
    }

    /** Keep this file and this test forever: it proves version 1 backups still open. */
    @Test fun version1BackupStillOpens() {
        val data = Codec.decode(v1)
        assertEquals(listOf("Amoxicillin", "Iron"), data.medicines.map { it.name })
        assertEquals(setOf(1, 3, 5), data.medicines[1].repeat.weekdays)
        assertTrue(data.settings.dark)
        assertEquals(DATA_VERSION, data.version)
    }

    @Test fun dosesSavedByVersion1KeepTheirSchedule() {
        val data = Codec.decode(v1)
        assertTrue("late doses move alarms from now on", data.medicines.all { it.moveLater })
        assertNull(Engine.anchor(data, 1))
        assertEquals(at("2026-12-27T19:45"), Engine.nextAlarm(data, at("2026-12-27T12:00"), MANILA))
    }

    @Test fun missingNewFieldsGetDefaultsAndUnknownOnesAreIgnored() {
        val data = Codec.decode("""{"version":1,"somethingNew":5,"medicines":[{"id":4,"name":"A","firstDose":"2026-12-27T11:45","zone":"Asia/Manila","repeat":{"kind":"DAYS"}}]}""")
        assertEquals(5, data.nextId)
        assertEquals(AppSettings(), data.settings)
    }

    @Test fun oldVersionsAreUpgradedStepByStep() {
        val steps = mapOf<Int, (JsonObject) -> JsonObject>(
            1 to { o -> JsonObject(o + ("medicines" to o.getValue("medicines"))) },
            2 to { o -> JsonObject(o - "records") },
        )
        val data = Codec.decode(v1, steps, 3)
        assertEquals(3, data.version)
        assertTrue(data.records.isEmpty())
    }

    @Test fun wrongFilesAreRefusedWithAReason() {
        assertTrue(failsToRead("hello").contains("damaged"))
        assertTrue(failsToRead("{}").contains("isn't"))
        assertTrue(failsToRead(v1.replace("\"version\": 1", "\"version\": 99")).contains("newer"))
        assertTrue(failsToRead(v1.take(300)).contains("damaged"))
        assertTrue(failsToRead(v1.replace("2026-12-27T11:45", "yesterday")).contains("damaged"))
    }
}

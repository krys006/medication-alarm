package com.krys006.medicationalarm

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.krys006.medicationalarm.domain.*
import org.junit.Assert.assertEquals
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit

/** Used by scripts/phone-tests.sh around a real restart and a real update. Skipped in normal runs. */
@RunWith(AndroidJUnit4::class)
class RestartSteps {
    private val step = InstrumentationRegistry.getArguments().getString("step")
    private val inst = InstrumentationRegistry.getInstrumentation()
    private val app = App.of(inst.targetContext)

    @Test fun before() {
        assumeTrue(step == "before")
        val first = LocalDateTime.now().plusHours(6).truncatedTo(ChronoUnit.MINUTES).toString()
        inst.runOnMainSync {
            app.change { _, t, z ->
                Engine.add(AppData(settings = AppSettings(setupDone = true)), Draft("Iron", "", "", first, Repeat(RepeatKind.HOURS, 8), 0), t, z)
            }
        }
    }

    @Test fun after() {
        assumeTrue(step == "after")
        assertEquals("Iron", app.store.data.value.medicines.single().name)
    }
}

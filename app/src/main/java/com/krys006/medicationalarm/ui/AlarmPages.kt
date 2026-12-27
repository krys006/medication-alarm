package com.krys006.medicationalarm.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.krys006.medicationalarm.R
import com.krys006.medicationalarm.alarm.AlarmService
import com.krys006.medicationalarm.domain.*
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.ZoneId

private val Night = Color(0xFF00363A)
private val NightButton = Color(0xFF0B5D5E)
private val Mint = Color(0xFF8FF0E6)
private val Pale = Color(0xFFCBE8E7)

typealias Change = ((AppData, Long, ZoneId) -> AppData) -> Unit

private class Result(val title: String, val body: String, val dose: Dose)

/** Fills the screen, spreads its parts out, and scrolls if large text needs more room. */
@Composable
private fun NightPage(content: @Composable ColumnScope.() -> Unit) = BoxWithConstraints(
    Modifier.fillMaxSize().background(Night).safeDrawingPadding(), Alignment.TopCenter,
) {
    val height = maxHeight
    Column(
        Modifier.widthIn(max = 560.dp).verticalScroll(rememberScrollState()).heightIn(min = height)
            .padding(horizontal = 24.dp, vertical = 24.dp),
        Arrangement.SpaceBetween, content = content,
    )
}

@Composable
private fun NightButton(text: String, modifier: Modifier = Modifier, onClick: () -> Unit) =
    BigButton(text, modifier, height = 60.dp, radius = 20.dp, background = NightButton, color = Color.White, onClick = onClick)

@Composable
fun AlarmPage(data: AppData, f: Format, change: Change, close: () -> Unit) {
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var picking by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<Result?>(null) }
    val sounding by AlarmService.isRinging.collectAsState()

    LaunchedEffect(sounding) {
        // A new ring replaces an old "Done" message.
        if (sounding) result = null
        while (true) { now = System.currentTimeMillis(); delay(5_000) }
    }

    val doses = Engine.ringing(data, now, f.zone)
    val dose = doses.firstOrNull()
    val done = result

    fun after(d: Dose, status: String, title: String) {
        val t = System.currentTimeMillis()
        val next = Engine.nextDose(data, maxOf(t, d.dueAt), f.zone, d.medicineId)
        val name = data.medicines.find { it.id == d.medicineId }?.name.orEmpty()
        val nextText = next?.let { "${f.time(it.dueAt)} ${f.day(it.dueAt, t)}" }
        result = Result(
            title,
            when {
                status == "snoozed" -> "$name will ring again in 10 minutes. Later alarms stay the same."
                nextText == null -> "That was the last $name dose on this schedule."
                else -> "Your next $name alarm is at $nextText."
            },
            d,
        )
    }

    when {
        done != null -> NightPage {
            Spacer(Modifier.height(1.dp))
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Heading(done.title, 38, color = Color.White)
                Txt(done.body, 18, color = Pale, line = 1.5f)
            }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                BigButton(
                    if (doses.isEmpty()) "Done" else "Next medicine", Modifier.fillMaxWidth(), height = 64.dp, size = 18,
                    radius = 22.dp, background = Mint, color = Night,
                ) { if (doses.isEmpty()) close() else result = null }
                BigButton("Undo", Modifier.fillMaxWidth(), background = Color.Transparent, color = Color.White) {
                    change { d, t, _ -> Engine.unmark(d, done.dose, t) }
                    now = System.currentTimeMillis()
                    result = null
                }
            }
        }

        dose == null -> LaunchedEffect(Unit) { close() }

        picking -> TookItPage(
            data.medicines.find { it.id == dose.medicineId }, dose, f, justNow = false, onBack = { picking = false },
        ) { at ->
            picking = false
            after(dose, "taken", "Taken at ${f.time(at)}")
            change { d, _, _ -> Engine.mark(d, dose, DoseStatus.TAKEN, at) }
        }

        else -> {
            val m = data.medicines.first { it.id == dose.medicineId }
            val last = Engine.lastTaken(data, m.id)?.takenAt
            NightPage {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Txt(if (doses.size > 1) "Time for your medicine, 1 of ${doses.size}" else "Time for your medicine", 18, color = Pale)
                    val (clock, half) = f.timeParts(dose.dueAt)
                    Row {
                        Txt(clock, 80, 500, Color.White, Modifier.alignByBaseline(), line = 1.1f)
                        Txt(" $half", 30, 500, Color.White, Modifier.alignByBaseline())
                    }
                    val again = data.settings.ringAgainMinutes
                    if (again > 0) Txt("Rings again in $again minutes if you don't answer", 15, color = Pale)
                }
                Column(Modifier.fillMaxWidth().padding(vertical = 16.dp), Arrangement.spacedBy(6.dp), Alignment.CenterHorizontally) {
                    Image(painterResource(R.drawable.capsule), null, Modifier.size(160.dp))
                    Spacer(Modifier.height(8.dp))
                    Heading(m.name, 32, color = Color.White)
                    if (m.dose.isNotBlank()) Txt(m.dose, 18, color = Pale)
                    if (last != null) Txt("Last taken ${f.day(last, now)} at ${f.time(last)}", 15, color = Pale, align = TextAlign.Center)
                    if (m.note.isNotBlank()) Box(
                        Modifier.padding(top = 6.dp).clip(RoundedCornerShape(14.dp)).background(Mint).padding(16.dp, 8.dp),
                    ) { Txt(m.note, 17, 500, Night, align = TextAlign.Center) }
                }
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    BigButton("I took it", Modifier.fillMaxWidth(), height = 76.dp, size = 22, radius = 26.dp, background = Mint, color = Night) {
                        after(dose, "taken", "Taken at ${f.time(System.currentTimeMillis())}")
                        change { d, t, _ -> Engine.mark(d, dose, DoseStatus.TAKEN, t) }
                    }
                    NightButton("I took it earlier", Modifier.fillMaxWidth()) { picking = true }
                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        NightButton("Snooze 10 min", Modifier.weight(1f)) {
                            after(dose, "snoozed", "Snoozed until ${f.time(System.currentTimeMillis() + SNOOZE)}")
                            change { d, t, _ -> Engine.snooze(d, dose, t) }
                        }
                        NightButton("Skip this dose", Modifier.weight(1f)) {
                            after(dose, "skipped", "Dose skipped")
                            change { d, t, _ -> Engine.mark(d, dose, DoseStatus.SKIPPED, t) }
                        }
                    }
                }
            }
        }
    }
}

/** Asks when a dose was really taken. */
@Composable
fun TookItPage(m: Medicine?, dose: Dose, f: Format, justNow: Boolean, onBack: () -> Unit, onSave: (Long) -> Unit) {
    val now = remember { System.currentTimeMillis() }
    val choices = if (justNow) listOf("Just now" to 0L, "30 min ago" to 30 * MINUTE, "1 hour ago" to HOUR)
    else listOf("15 min ago" to 15 * MINUTE, "30 min ago" to 30 * MINUTE, "1 hour ago" to HOUR)
    var at by remember { mutableLongStateOf(now - choices[if (justNow) 0 else 1].second) }
    var clock by remember { mutableStateOf(false) }
    BackHandler(onBack = onBack)

    NightPage {
        Spacer(Modifier.height(1.dp))
        Column(Modifier.padding(vertical = 24.dp), Arrangement.spacedBy(28.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Heading("When did you take it?", 32, color = Color.White)
                Txt(listOfNotNull(m?.name, m?.dose?.ifBlank { null }, "due at ${f.time(dose.dueAt)}").joinToString(", "), 17, color = Pale)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                choices.forEach { (label, ago) ->
                    val on = at == now - ago
                    BigButton(
                        label, Modifier.weight(1f), height = 60.dp, size = 14,
                        background = if (on) Mint else NightButton, color = if (on) Night else Color.White,
                    ) { at = now - ago }
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Txt("Or set the exact time", 15, 500, Color.White)
                Box(
                    Modifier.fillMaxWidth().heightIn(min = 64.dp).clip(RoundedCornerShape(18.dp)).background(Color.White)
                        .border(1.dp, Mint, RoundedCornerShape(18.dp))
                        .clickable(role = Role.Button, onClickLabel = "Set the exact time") { clock = true }.padding(18.dp, 14.dp),
                    Alignment.CenterStart,
                ) { Txt(f.time(at) + if (f.day(at, now) == "today") "" else ", ${f.day(at, now)}", 22, 500, Night) }
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            BigButton("Save this time", Modifier.fillMaxWidth(), height = 64.dp, size = 18, radius = 22.dp, background = Mint, color = Night) { onSave(at) }
            BigButton("Back", Modifier.fillMaxWidth(), background = Color.Transparent, color = Color.White, onClick = onBack)
        }
    }
    if (clock) TimeDialog(
        Instant.ofEpochMilli(at).atZone(f.zone).toLocalTime(), f.h24,
        onPick = { at = Engine.pastTime(now, it.hour, it.minute, f.zone); clock = false }, onClose = { clock = false },
    )
}

@Composable
fun TestAlarmPage(f: Format, stop: () -> Unit) = NightPage {
    val now = remember { System.currentTimeMillis() }
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Txt("Test alarm", 18, color = Pale)
        val (clock, half) = f.timeParts(now)
        Row {
            Txt(clock, 80, 500, Color.White, Modifier.alignByBaseline(), line = 1.1f)
            Txt(" $half", 30, 500, Color.White, Modifier.alignByBaseline())
        }
    }
    Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(10.dp), Alignment.CenterHorizontally) {
        Image(painterResource(R.drawable.capsule), null, Modifier.size(176.dp))
        Heading("Your alarm works", 30, color = Color.White)
        Txt("If it was too quiet, raise the alarm volume on your phone.", 17, color = Pale, align = TextAlign.Center)
    }
    BigButton("Stop", Modifier.fillMaxWidth(), height = 76.dp, size = 22, radius = 26.dp, background = Mint, color = Night, onClick = stop)
}

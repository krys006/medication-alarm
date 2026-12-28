package com.krys006.medicationalarm.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.krys006.medicationalarm.R
import com.krys006.medicationalarm.domain.*

/** A warning at the top of Today, with the button that fixes it. */
class Notice(val text: String, val button: String, val dismiss: (() -> Unit)? = null, val fix: () -> Unit)

@Composable
fun TodayPage(data: AppData, now: Long, f: Format, notice: Notice?, onAdd: () -> Unit, onAnswer: () -> Unit, onDose: (DayDose) -> Unit) {
    val p = LocalPalette.current
    val today = f.date(now)
    Page {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Heading("Today", 32)
            Txt(f.longDate(today), 15, color = p.muted)
        }
        if (notice != null) Card(color = p.soft) {
            Column(Modifier.padding(16.dp), Arrangement.spacedBy(12.dp)) {
                Txt(notice.text, 15, 500, p.onSoft)
                BigButton(notice.button, Modifier.fillMaxWidth(), height = 48.dp, onClick = notice.fix)
                notice.dismiss?.let { BigButton("No, thanks", Modifier.fillMaxWidth(), main = false, height = 48.dp, onClick = it) }
            }
        }
        if (data.medicines.isEmpty()) Card {
            Column(Modifier.padding(24.dp), Arrangement.spacedBy(8.dp)) {
                Heading("No medicines yet", 22)
                Txt("Add one and the app will set its alarms from your first dose.", 16, color = p.muted, line = 1.5f)
                Spacer(Modifier.height(8.dp))
                BigButton("Add medicine", Modifier.fillMaxWidth(), onClick = onAdd)
            }
        } else Hero(data, now, f, onAnswer)

        val doses = Engine.days(data, today, today, f.zone)[today].orEmpty()
        if (data.medicines.isNotEmpty() || doses.isNotEmpty()) Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Heading("All doses today")
            Card {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                    if (doses.isEmpty()) Txt("Nothing to take today.", 15, color = p.muted, modifier = Modifier.padding(vertical = 18.dp))
                    doses.forEachIndexed { i, d ->
                        if (i > 0) HorizontalDivider(color = p.line)
                        DoseRow(d, now, f) { onDose(d) }
                    }
                }
            }
        }
    }
}

@Composable
private fun Hero(data: AppData, now: Long, f: Format, onAnswer: () -> Unit) {
    val p = LocalPalette.current
    val due = Engine.ringing(data, now, f.zone).firstOrNull()
    val snoozed = data.snoozes.filter { it.until > now }.minByOrNull { it.until }
    val next = due ?: Engine.nextDose(data, now, f.zone)
    val useSnooze = due == null && snoozed != null && (next == null || snoozed.until < next.dueAt)
    val id = if (useSnooze) snoozed!!.medicineId else next?.medicineId
    val at = if (useSnooze) snoozed!!.until else next?.dueAt
    val m = data.medicines.find { it.id == id }

    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(28.dp)).background(p.hero).padding(24.dp),
        Arrangement.spacedBy(18.dp),
    ) {
        if (m == null || at == null) {
            Txt("No alarms coming up", 22, 500, Color.White)
            return@Column
        }
        Column {
            Txt(if (due != null) "Due now" else if (useSnooze) "Snoozed until" else "Next alarm", 15, color = p.heroMuted)
            val (clock, half) = f.timeParts(at)
            Row {
                Txt(clock, 50, 500, Color.White, Modifier.alignByBaseline(), line = 1.15f)
                Txt(" $half", 24, 500, Color.White, Modifier.alignByBaseline())
            }
            if (due == null) Txt(Format.countdown(at - now), 15, color = p.heroMuted)
        }
        Row(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(p.heroInner).padding(16.dp, 14.dp),
            Arrangement.spacedBy(14.dp), Alignment.CenterVertically,
        ) {
            Icon(R.drawable.ic_pill, p.accent, 28.dp)
            Column {
                Txt(m.name, 18, 500, Color.White)
                val about = listOf(m.dose, m.note).filter { it.isNotBlank() }.joinToString(", ").ifBlank { Format.repeat(m.repeat) }
                Txt(about, 14, color = p.heroMuted)
            }
        }
        if (due != null) BigButton("Answer", Modifier.fillMaxWidth(), background = p.accent, color = Color(0xFF00363A), onClick = onAnswer)
    }
}

fun statusText(d: DayDose, now: Long, f: Format): String? = when (d.status) {
    DoseStatus.TAKEN -> d.takenAt?.takeIf { it - d.dose.dueAt !in -5 * MINUTE..5 * MINUTE }
        ?.let { "Taken at ${f.time(it)}" } ?: "Taken"
    DoseStatus.SKIPPED -> "Skipped"
    DoseStatus.MISSED -> "Missed"
    null -> if (d.dose.dueAt <= now) "Due now" else null
}

@Composable
private fun DoseRow(d: DayDose, now: Long, f: Format, onTap: () -> Unit) {
    val p = LocalPalette.current
    val taken = d.status == DoseStatus.TAKEN
    val status = statusText(d, now, f)
    Row(
        Modifier.fillMaxWidth().heightIn(min = 68.dp)
            .toggleable(taken, role = Role.Checkbox) { onTap() }
            .semantics { contentDescription = "${d.name} at ${f.time(d.dose.dueAt)}"; stateDescription = status ?: "Not due yet" },
        Arrangement.spacedBy(10.dp), Alignment.CenterVertically,
    ) {
        Txt(f.time(d.dose.dueAt), 15, 500, modifier = Modifier.widthIn(min = 76.dp))
        Column(Modifier.weight(1f).padding(vertical = 8.dp)) {
            Txt(d.name, 16, 500)
            val note = listOfNotNull(d.doseText.ifBlank { null }, status).joinToString(" · ")
            if (note.isNotEmpty()) Txt(note, 13, color = p.muted)
        }
        Box(
            Modifier.size(30.dp).clip(CircleShape).background(if (taken) p.main else Color.Transparent)
                .border(2.dp, if (taken) p.main else p.off, CircleShape),
            Alignment.Center,
        ) { if (taken) Icon(R.drawable.ic_check, p.onMain, 18.dp) }
    }
}

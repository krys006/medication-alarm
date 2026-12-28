package com.krys006.medicationalarm.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.krys006.medicationalarm.R
import com.krys006.medicationalarm.domain.*
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale

/** Adds a medicine, or edits [old]. */
@Composable
fun EditPage(old: Medicine?, data: AppData, f: Format, onBack: () -> Unit, onSave: (Draft) -> Unit, onDelete: () -> Unit) {
    val p = LocalPalette.current
    val now = remember { System.currentTimeMillis() }
    val nowLocal = remember { Instant.ofEpochMilli(now).atZone(f.zone).toLocalDateTime().withSecond(0).withNano(0) }

    var name by rememberSaveable { mutableStateOf(old?.name ?: "") }
    var dose by rememberSaveable { mutableStateOf(old?.dose ?: "") }
    var note by rememberSaveable { mutableStateOf(old?.note ?: "") }
    var first by rememberSaveable { mutableStateOf(old?.firstDose ?: nowLocal.toString()) }
    var kind by rememberSaveable { mutableStateOf(old?.repeat?.kind ?: RepeatKind.HOURS) }
    var hours by rememberSaveable { mutableIntStateOf(old?.repeat?.takeIf { it.kind == RepeatKind.HOURS }?.every ?: 8) }
    var days by rememberSaveable { mutableIntStateOf(old?.repeat?.takeIf { it.kind == RepeatKind.DAYS }?.every ?: 1) }
    var weekdays by rememberSaveable { mutableStateOf(old?.repeat?.weekdays?.toList() ?: emptyList()) }
    var end by rememberSaveable { mutableIntStateOf(old?.endDays ?: 0) }
    var moveLater by rememberSaveable { mutableStateOf(old?.moveLater ?: true) }
    var pickDate by rememberSaveable { mutableStateOf(false) }
    var pickTime by rememberSaveable { mutableStateOf(false) }
    var problem by rememberSaveable { mutableStateOf<String?>(null) }
    var deleting by rememberSaveable { mutableStateOf(false) }

    val at = LocalDateTime.parse(first)
    val repeat = when (kind) {
        RepeatKind.HOURS -> Repeat(kind, hours)
        RepeatKind.DAYS -> Repeat(kind, days)
        RepeatKind.WEEKDAYS -> Repeat(kind, 1, weekdays.toSet())
    }
    val draft = Draft(name, dose, note, first, repeat, end, moveLater)
    BackHandler(onBack = onBack)

    Box(Modifier.fillMaxSize().background(p.ground)) {
        Column(Modifier.align(Alignment.TopCenter).widthIn(max = 560.dp).fillMaxSize().safeDrawingPadding()) {
            Row(Modifier.padding(start = 8.dp, end = 20.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(48.dp).clip(CircleShape).clickable(role = Role.Button, onClick = onBack), Alignment.Center,
                ) { Icon(R.drawable.ic_back, p.ink, label = "Back") }
                Heading(if (old == null) "Add medicine" else "Edit medicine", 24)
            }
            Column(
                Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(20.dp, 8.dp),
                Arrangement.spacedBy(14.dp),
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Field("Name", name, Modifier.weight(3f)) { name = it; problem = null }
                    Field("Dose (optional)", dose, Modifier.weight(2f), max = 30) { dose = it }
                }
                Field("Note shown on the alarm (optional)", note, hint = "Such as: with water", max = 80) { note = it }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Txt(if (at > nowLocal) "When will you take the first dose?" else "When did you take the first dose?", 14, 500)
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        PickField("Change the date", at.toLocalDate().format(DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.US)), Modifier.weight(1f)) { pickDate = true }
                        PickField("Change the time", f.time(at.atZone(f.zone).toInstant().toEpochMilli()), Modifier.weight(1f)) { pickTime = true }
                    }
                }

                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Txt("Repeat by", 14, 500)
                    Card {
                        Column(Modifier.padding(10.dp), Arrangement.spacedBy(12.dp)) {
                            Row(
                                Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(p.soft).padding(4.dp),
                                Arrangement.spacedBy(4.dp),
                            ) {
                                listOf(RepeatKind.HOURS to "Hours", RepeatKind.DAYS to "Days", RepeatKind.WEEKDAYS to "Weekdays").forEach { (k, label) ->
                                    val on = kind == k
                                    Box(
                                        Modifier.weight(1f).heightIn(min = 48.dp).clip(RoundedCornerShape(11.dp))
                                            .background(if (on) p.main else Color.Transparent)
                                            .selectable(on, role = Role.Tab) { kind = k; problem = null },
                                        Alignment.Center,
                                    ) { Txt(label, 15, 500, if (on) p.onMain else p.onSoft) }
                                }
                            }
                            if (kind == RepeatKind.WEEKDAYS) Weekdays(weekdays) { weekdays = it; problem = null }
                            else Stepper(repeat) { step ->
                                if (kind == RepeatKind.HOURS) hours = (hours + step).coerceIn(1, 72) else days = (days + step).coerceIn(1, 90)
                            }
                            if (kind == RepeatKind.HOURS) {
                                HorizontalDivider(color = p.line)
                                Row(Modifier.fillMaxWidth().padding(start = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Txt("If I take it late", 14, 500, modifier = Modifier.weight(1f))
                                    Choice(listOf(true to "Move later alarms", false to "Keep the times"), moveLater) { moveLater = it }
                                }
                                Txt(
                                    if (moveLater) "More than 30 minutes late or early, the next alarm counts from when you took it."
                                    else "Alarms stay at their times, even after a late dose.",
                                    13, color = p.muted, modifier = Modifier.padding(start = 6.dp, end = 6.dp, bottom = 4.dp),
                                )
                            }
                        }
                    }
                }

                Preview(Engine.preview(draft, now, f.zone, data, old), now, f, needsDays = kind == RepeatKind.WEEKDAYS && weekdays.isEmpty())

                Row(
                    Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(p.card).padding(start = 16.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
                    Arrangement.SpaceBetween, Alignment.CenterVertically,
                ) {
                    Txt("Stop after", 15, 500)
                    val options = (listOf(0, 3, 5, 7, 10, 14, 21, 30) + end).distinct().sorted()
                    Choice(options.map { it to if (it == 0) "No end date" else "$it days" }, end) { end = it }
                }
                if (old != null) BigButton("Delete this medicine", Modifier.fillMaxWidth(), main = false) { deleting = true }
            }
            Column(Modifier.padding(20.dp, 10.dp), Arrangement.spacedBy(8.dp)) {
                problem?.let { Txt(it, 15, 500, modifier = Modifier.fillMaxWidth(), align = TextAlign.Center) }
                BigButton(if (old == null) "Save and set alarms" else "Save changes", Modifier.fillMaxWidth(), size = 17) {
                    problem = Engine.problem(draft)
                    if (problem == null) onSave(draft)
                }
            }
        }
        if (deleting) Sheet(
            "Delete ${old?.name}?", "Its alarms will stop. Doses you already answered stay in the calendar.",
            "Keep it", "Delete", onMain = { deleting = false }, onSecond = { deleting = false; onDelete() }, onClose = { deleting = false },
        )
    }
    if (pickDate) DateDialog(at.toLocalDate(), { d: LocalDate -> first = at.with(d).toString() }) { pickDate = false }
    if (pickTime) TimeDialog(at.toLocalTime(), f.h24, { t: LocalTime -> first = at.with(t).toString(); pickTime = false }) { pickTime = false }
}

@Composable
private fun Stepper(repeat: Repeat, onStep: (Int) -> Unit) = Row(
    Modifier.fillMaxWidth().padding(horizontal = 4.dp), Arrangement.SpaceBetween, Alignment.CenterVertically,
) {
    IconButtonBox(R.drawable.ic_remove, "Closer together", 52.dp) { onStep(-1) }
    Txt(Format.repeat(repeat).replaceFirstChar { it.uppercase() }, 21, 600, modifier = Modifier.weight(1f), align = TextAlign.Center)
    IconButtonBox(R.drawable.ic_add, "Further apart", 52.dp) { onStep(1) }
}

@Composable
private fun Weekdays(selected: List<Int>, onChange: (List<Int>) -> Unit) {
    val p = LocalPalette.current
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(4.dp)) {
        (listOf(7) + (1..6)).forEach { n ->
            val on = n in selected
            val day = DayOfWeek.of(n)
            Box(
                Modifier.weight(1f).heightIn(min = 52.dp).clip(RoundedCornerShape(14.dp)).background(if (on) p.main else p.soft)
                    .toggleable(on, role = Role.Checkbox) { onChange(if (on) selected - n else selected + n) }
                    .semantics { contentDescription = day.getDisplayName(TextStyle.FULL, Locale.US) },
                Alignment.Center,
            ) { Txt(day.getDisplayName(TextStyle.SHORT, Locale.US), 13, 500, if (on) p.onMain else p.onSoft, maxLines = 1) }
        }
    }
}

/** Shows the real alarm times before saving. */
@Composable
private fun Preview(times: List<Long>, now: Long, f: Format, needsDays: Boolean) {
    val p = LocalPalette.current
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(p.hero).padding(16.dp), Arrangement.spacedBy(14.dp),
    ) {
        val title = when {
            needsDays -> "Pick the days it should ring"
            times.size > 1 -> "Your alarms will ring at"
            else -> "No more alarms on this schedule"
        }
        Txt(title, 15, 500, Color.White)
        Row(Modifier.fillMaxWidth()) {
            times.forEachIndexed { i, t ->
                val day = if (i == 0) "First dose" else f.day(t, now).replaceFirstChar { it.uppercase() }.substringAfter(", ")
                Column(
                    Modifier.weight(1f).clearAndSetSemantics { contentDescription = "$day, ${f.time(t)}" }, Arrangement.spacedBy(8.dp),
                ) {
                    Box(Modifier.fillMaxWidth().height(14.dp), Alignment.CenterStart) {
                        if (i < times.lastIndex) Box(Modifier.fillMaxWidth().height(2.dp).background(Color(0xFF3F8584)))
                        Box(
                            Modifier.size(14.dp).clip(CircleShape).background(if (i == 0) p.accent else p.hero).border(2.dp, p.accent, CircleShape),
                        )
                    }
                    Column {
                        Txt(f.time(t), 13, 600, Color.White, maxLines = 1)
                        Txt(day, 12, color = p.heroMuted, maxLines = 1)
                    }
                }
            }
            repeat(4 - times.size) { Spacer(Modifier.weight(1f)) }
        }
    }
}

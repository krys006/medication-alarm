package com.krys006.medicationalarm.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.krys006.medicationalarm.R
import com.krys006.medicationalarm.domain.*
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

/** The month, or everything that happened, newest first. */
@Composable
fun CalendarPage(data: AppData, now: Long, f: Format, onDose: (DayDose) -> Unit) {
    var history by rememberSaveable { mutableStateOf(false) }
    val switch = @Composable { Segments(listOf(false to "Month", true to "History"), history) { history = it } }
    if (history) HistoryView(data, now, f, onDose, switch) else MonthView(data, now, f, switch)
}

@Composable
fun <T> Segments(options: List<Pair<T, String>>, selected: T, onPick: (T) -> Unit) {
    val p = LocalPalette.current
    Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(p.soft).padding(4.dp), Arrangement.spacedBy(4.dp)) {
        options.forEach { (value, label) ->
            val on = value == selected
            Box(
                Modifier.weight(1f).heightIn(min = 48.dp).clip(RoundedCornerShape(11.dp)).background(if (on) p.main else Color.Transparent)
                    .selectable(on, role = Role.Tab) { onPick(value) },
                Alignment.Center,
            ) { Txt(label, 15, 500, if (on) p.onMain else p.onSoft) }
        }
    }
}

/** Lets the calendar and the history show one medicine at a time. */
@Composable
private fun MedicineChips(data: AppData, only: Long, onPick: (Long) -> Unit) {
    if (data.medicines.size < 2) return
    val p = LocalPalette.current
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), Arrangement.spacedBy(6.dp)) {
        (listOf(0L to "All") + data.medicines.map { it.id to it.name }).forEach { (id, label) ->
            val on = only == id
            Box(
                Modifier.heightIn(min = 48.dp).clip(RoundedCornerShape(14.dp)).background(if (on) p.main else p.soft)
                    .selectable(on, role = Role.RadioButton) { onPick(id) }.padding(horizontal = 14.dp),
                Alignment.Center,
            ) { Txt(label, 14, 500, if (on) p.onMain else p.onSoft) }
        }
    }
}

@Composable
private fun HistoryView(data: AppData, now: Long, f: Format, onDose: (DayDose) -> Unit, switch: @Composable () -> Unit) {
    val p = LocalPalette.current
    var filter by rememberSaveable { mutableStateOf(HistoryFilter.ALL) }
    var picked by rememberSaveable { mutableLongStateOf(0L) }
    val only = if (data.medicines.any { it.id == picked }) picked else 0L
    val totals = remember(data.records, only) { HistoryFilter.entries.associateWith { Engine.history(data, it, only).size } }
    val days = remember(data.records, only, filter, f.zone) {
        Engine.history(data, filter, only).groupBy { f.date(it.dose.dueAt) }.toList()
    }
    val today = f.date(now)

    LazyColumn(
        Modifier.widthIn(max = 560.dp).fillMaxSize().windowInsetsPadding(WindowInsets.statusBars),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item { switch() }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                HistoryFilter.entries.forEach { x ->
                    val on = x == filter
                    val color = if (on) p.onMain else p.onSoft
                    Column(
                        Modifier.weight(1f).heightIn(min = 64.dp).clip(RoundedCornerShape(16.dp)).background(if (on) p.main else p.soft)
                            .selectable(on, role = Role.RadioButton) { filter = x }
                            .clearAndSetSemantics { contentDescription = "${x.label}, ${totals[x]}"; selected = on; onClick { filter = x; true } },
                        Arrangement.Center, Alignment.CenterHorizontally,
                    ) {
                        Txt("${totals[x]}", 20, 600, color, line = 1.3f)
                        Txt(x.label, 13, 500, color, maxLines = 1)
                    }
                }
            }
        }
        if (data.medicines.size > 1) item { MedicineChips(data, only) { picked = it } }
        if (days.isEmpty()) item {
            val text = when (filter) {
                HistoryFilter.ALL -> "Your doses will be listed here once you start answering alarms."
                HistoryFilter.LATE -> "No late doses."
                HistoryFilter.SKIPPED -> "No skipped doses."
                HistoryFilter.MISSED -> "No missed doses."
            }
            Txt(text, 15, color = p.muted, modifier = Modifier.padding(vertical = 12.dp))
        }
        days.forEach { (day, doses) ->
            item(key = day.toString()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Heading(if (day == today) "Today, " + f.longDate(day).substringAfter(", ") else f.longDate(day), 16)
                    Card {
                        Column(Modifier.padding(horizontal = 16.dp, vertical = 2.dp)) {
                            doses.forEachIndexed { i, d ->
                                if (i > 0) HorizontalDivider(color = p.line)
                                val r = d.record!!
                                Row(
                                    Modifier.fillMaxWidth().heightIn(min = 62.dp).clickable(onClickLabel = "Change") { onDose(d) }.padding(vertical = 8.dp),
                                    Arrangement.spacedBy(10.dp), Alignment.CenterVertically,
                                ) {
                                    Txt(f.time(d.dose.dueAt), 14, 500, modifier = Modifier.widthIn(min = 74.dp))
                                    Column(Modifier.weight(1f)) {
                                        Txt(d.name, 15, 500)
                                        val color = when {
                                            r.status == DoseStatus.MISSED -> p.missed
                                            HistoryFilter.LATE.accepts(r) -> p.late
                                            r.status == DoseStatus.TAKEN -> p.main
                                            else -> p.muted
                                        }
                                        Txt(f.outcome(r), 13, color = color)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MonthView(data: AppData, now: Long, f: Format, switch: @Composable () -> Unit) {
    val p = LocalPalette.current
    val today = f.date(now)
    var picked by rememberSaveable { mutableStateOf(today.toString()) }
    var only by rememberSaveable { mutableLongStateOf(0L) }
    val selected = LocalDate.parse(picked)
    val month = YearMonth.from(selected)
    val days = remember(data, month, only, today, f.zone) {
        Engine.days(data, month.atDay(1), month.atEndOfMonth(), f.zone)
            .mapValues { (_, list) -> list.filter { only == 0L || it.dose.medicineId == only } }
    }
    fun color(id: Long) = p.medicines[((id - 1) % p.medicines.size).toInt()]
    fun move(by: Long) {
        val m = month.plusMonths(by)
        picked = (if (m == YearMonth.from(today)) today else m.atDay(1)).toString()
    }

    Page(spacing = 12) {
        switch()
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            Heading(month.format(DateTimeFormatter.ofPattern("MMMM yyyy", Locale.US)), 25, Modifier.weight(1f))
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                IconButtonBox(R.drawable.ic_left, "Previous month") { move(-1) }
                IconButtonBox(R.drawable.ic_right, "Next month") { move(1) }
            }
        }
        MedicineChips(data, only) { only = it }
        Card {
            Column(Modifier.padding(horizontal = 8.dp, vertical = 12.dp)) {
                Row {
                    listOf("Sun", "Mon", "Tue", "Wed", "Thu", "Fri", "Sat").forEach {
                        Txt(it, 12, 500, p.muted, Modifier.weight(1f), TextAlign.Center)
                    }
                }
                val blanks = month.atDay(1).dayOfWeek.value % 7
                (0 until (blanks + month.lengthOfMonth() + 6) / 7).forEach { week ->
                    Row {
                        (0..6).forEach { col ->
                            val n = week * 7 + col - blanks + 1
                            if (n !in 1..month.lengthOfMonth()) Spacer(Modifier.weight(1f)) else {
                                val date = month.atDay(n)
                                Day(date, date == selected, date == today, days[date].orEmpty(), ::color, Modifier.weight(1f)) { picked = date.toString() }
                            }
                        }
                    }
                }
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Heading(if (selected == today) "Today, " + f.longDate(today).substringAfter(", ") else f.longDate(selected))
            val list = days[selected].orEmpty()
            if (list.isEmpty()) Txt("Nothing to take on this day.", 15, color = p.muted, modifier = Modifier.padding(vertical = 6.dp))
            list.groupBy { it.dose.medicineId }.forEach { (id, doses) ->
                Row(Modifier.padding(vertical = 7.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                    Box(Modifier.size(10.dp).clip(CircleShape).background(color(id)))
                    Column {
                        Txt(doses.last().name, 15, 500)
                        Txt(
                            doses.joinToString(", ") { d -> f.time(d.dose.dueAt) + (statusText(d, now, f)?.let { " (${it.replaceFirstChar(Char::lowercase)})" } ?: "") },
                            13, color = p.muted,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun Day(
    date: LocalDate, on: Boolean, today: Boolean, doses: List<DayDose>, color: (Long) -> Color, modifier: Modifier, onPick: () -> Unit,
) {
    val p = LocalPalette.current
    val label = date.format(DateTimeFormatter.ofPattern("MMMM d", Locale.US)) + ", " +
        doses.map { it.name }.distinct().joinToString(", ").ifEmpty { "nothing to take" }
    Column(
        modifier.heightIn(min = 46.dp).clip(RoundedCornerShape(14.dp)).background(if (on) p.main else Color.Transparent)
            .border(2.dp, if (today || on) p.main else Color.Transparent, RoundedCornerShape(14.dp))
            .selectable(on, role = Role.Button, onClick = onPick).semantics { contentDescription = label },
        Arrangement.spacedBy(3.dp, Alignment.CenterVertically), Alignment.CenterHorizontally,
    ) {
        Txt("${date.dayOfMonth}", 15, 500, if (on) p.onMain else p.ink, line = 1.2f)
        Row(Modifier.height(6.dp), Arrangement.spacedBy(3.dp)) {
            doses.map { it.dose.medicineId }.distinct().take(4).forEach {
                Box(Modifier.size(6.dp).clip(CircleShape).background(if (on) p.onMain else color(it)))
            }
        }
    }
}

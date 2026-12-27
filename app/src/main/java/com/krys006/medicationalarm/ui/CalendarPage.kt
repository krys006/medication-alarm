package com.krys006.medicationalarm.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.krys006.medicationalarm.R
import com.krys006.medicationalarm.domain.*
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun CalendarPage(data: AppData, now: Long, f: Format) {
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

    Page(spacing = 14) {
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            Heading(month.format(DateTimeFormatter.ofPattern("MMMM yyyy", Locale.US)), 25, Modifier.weight(1f))
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                IconButtonBox(R.drawable.ic_left, "Previous month") { move(-1) }
                IconButtonBox(R.drawable.ic_right, "Next month") { move(1) }
            }
        }
        if (data.medicines.size > 1) Row(
            Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), Arrangement.spacedBy(6.dp),
        ) {
            (listOf(0L to "All") + data.medicines.map { it.id to it.name }).forEach { (id, label) ->
                val on = only == id
                Box(
                    Modifier.heightIn(min = 48.dp).clip(RoundedCornerShape(14.dp)).background(if (on) p.main else p.soft)
                        .selectable(on, role = Role.RadioButton) { only = id }.padding(horizontal = 14.dp),
                    Alignment.Center,
                ) { Txt(label, 14, 500, if (on) p.onMain else p.onSoft) }
            }
        }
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

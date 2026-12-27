package com.krys006.medicationalarm.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.krys006.medicationalarm.domain.*

@Composable
fun MedicinesPage(data: AppData, now: Long, f: Format, onAdd: () -> Unit, onEdit: (Long) -> Unit, onPause: (Long, Boolean) -> Unit) {
    val p = LocalPalette.current
    Page {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Heading("Medicines", 32)
            if (data.medicines.isNotEmpty()) Txt("Switch off to pause its alarms", 15, color = p.muted)
        }
        if (data.medicines.isEmpty()) {
            Txt("You haven't added any medicines.", 16, color = p.muted)
            BigButton("Add medicine", Modifier.fillMaxWidth(), onClick = onAdd)
        }
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            data.medicines.forEach { m ->
                Card(color = if (m.paused) p.soft else p.card) {
                    Column(Modifier.padding(start = 18.dp, end = 16.dp, top = 14.dp, bottom = 4.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Heading(m.name, 18)
                                Txt(Format.rule(m), 14, color = p.muted)
                            }
                            Switch(
                                !m.paused, { onPause(m.id, !it) },
                                Modifier.semantics { contentDescription = "${m.name} alarms" },
                                colors = SwitchDefaults.colors(
                                    checkedTrackColor = p.main, checkedThumbColor = p.onMain,
                                    uncheckedTrackColor = p.soft, uncheckedThumbColor = p.off, uncheckedBorderColor = p.off,
                                ),
                            )
                        }
                        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                            val next = Engine.nextDose(data, now, f.zone, m.id)
                            val text = when {
                                m.paused -> "Paused, no alarms"
                                next == null -> "Finished"
                                else -> "Next: ${f.day(next.dueAt, now)}, ${f.time(next.dueAt)}"
                            }
                            Txt(text, 14, 500, if (m.paused || next == null) p.muted else p.main, Modifier.weight(1f))
                            Box(
                                Modifier.heightIn(min = 48.dp).widthIn(min = 56.dp).clip(RoundedCornerShape(12.dp))
                                    .clickable(role = Role.Button) { onEdit(m.id) }
                                    .semantics { contentDescription = "Edit ${m.name}" },
                                Alignment.Center,
                            ) { Txt("Edit", 14, 600, p.main) }
                        }
                    }
                }
            }
        }
    }
}

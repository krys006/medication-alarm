package com.krys006.medicationalarm.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.krys006.medicationalarm.BuildConfig
import com.krys006.medicationalarm.data.UpdateState
import com.krys006.medicationalarm.domain.AppSettings
import com.krys006.medicationalarm.domain.Format

@Composable
fun SettingsPage(
    s: AppSettings, now: Long, f: Format, message: String?, update: UpdateState,
    onDark: (Boolean) -> Unit, onAgain: (Int) -> Unit, onRemind: (Int) -> Unit, onPermissions: () -> Unit,
    onBackup: () -> Unit, onRestore: () -> Unit, onCheck: () -> Unit, onUpdate: (String) -> Unit,
) {
    val p = LocalPalette.current
    Page(spacing = 22) {
        Heading("Settings", 32)
        Section("Theme") {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                ThemeChoice("Light", LightPalette, !s.dark, Modifier.weight(1f)) { onDark(false) }
                ThemeChoice("Dark", DarkPalette, s.dark, Modifier.weight(1f)) { onDark(true) }
            }
        }
        Section("Alarms") {
            Card {
                Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 6.dp, top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Txt("Remind me before", 16, 500)
                        Txt(if (s.remindBefore == 0) "Only the alarm itself" else "A notification before each alarm", 14, color = p.muted)
                    }
                    Choice(listOf(0 to "Off", 5 to "5 min", 10 to "10 min", 15 to "15 min", 30 to "30 min", 60 to "1 hour"), s.remindBefore, onRemind)
                }
                Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 6.dp, top = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Txt("Ring again if missed", 16, 500)
                        Txt(if (s.ringAgainMinutes == 0) "Each alarm rings once" else "For up to 1 hour", 14, color = p.muted)
                    }
                    Choice(listOf(5 to "Every 5 min", 10 to "Every 10 min", 0 to "Off"), s.ringAgainMinutes, onAgain)
                }
                BigButton("Check permissions and test alarm", Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, bottom = 12.dp), main = false, height = 48.dp, size = 15, onClick = onPermissions)
            }
        }
        Section("Backup") {
            Card {
                Column(Modifier.padding(16.dp), Arrangement.spacedBy(14.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Txt(message ?: s.lastBackupAt?.let { "Last backup: ${f.day(it, now)}, ${f.time(it)}" } ?: "No backup yet", 16, 500)
                        Txt("Saves your medicines and history as one file, on your phone or in Google Drive.", 14, color = p.muted, line = 1.5f)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        BigButton("Save backup", Modifier.weight(1f), height = 52.dp, onClick = onBackup)
                        BigButton("Restore", Modifier.weight(1f), main = false, height = 52.dp, onClick = onRestore)
                    }
                }
            }
        }
        Section("App updates") {
            Card {
                Row(Modifier.padding(start = 16.dp, end = 12.dp, top = 12.dp, bottom = 12.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                    val (title, note) = when (update) {
                        is UpdateState.Ready -> "Version ${update.version} is ready" to "Your medicines and history stay."
                        UpdateState.Checking -> "Checking" to "You have version ${BuildConfig.VERSION_NAME}."
                        UpdateState.Latest -> "You're up to date" to "Version ${BuildConfig.VERSION_NAME}"
                        is UpdateState.Failed -> update.reason to "You have version ${BuildConfig.VERSION_NAME}."
                        UpdateState.Unknown -> "Version ${BuildConfig.VERSION_NAME}" to "Look for a newer version."
                    }
                    Column(Modifier.weight(1f)) {
                        Txt(title, 16, 500)
                        Txt(note, 14, color = p.muted)
                    }
                    if (update is UpdateState.Ready) BigButton("Update", height = 48.dp, size = 15) { onUpdate(update.url) }
                    else if (update != UpdateState.Checking) BigButton("Check", main = false, height = 48.dp, size = 15, onClick = onCheck)
                }
            }
        }
    }
}

@Composable
private fun Section(title: String, content: @Composable () -> Unit) =
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { Heading(title); content() }

@Composable
private fun ThemeChoice(label: String, t: Palette, on: Boolean, modifier: Modifier, onPick: () -> Unit) {
    val p = LocalPalette.current
    Column(
        modifier.clip(RoundedCornerShape(24.dp)).background(p.card)
            .border(2.5.dp, if (on) p.main else Color.Transparent, RoundedCornerShape(24.dp))
            .selectable(on, role = Role.RadioButton, onClick = onPick).padding(10.dp),
        Arrangement.spacedBy(6.dp),
    ) {
        Column(
            Modifier.fillMaxWidth().height(64.dp).clip(RoundedCornerShape(14.dp)).background(if (t === LightPalette) Color(0xFFDDE9E9) else t.ground).padding(12.dp),
            Arrangement.spacedBy(8.dp),
        ) {
            Box(Modifier.size(44.dp, 8.dp).clip(RoundedCornerShape(4.dp)).background(t.ink))
            Box(Modifier.fillMaxWidth().weight(1f).clip(RoundedCornerShape(8.dp)).background(LightPalette.main))
        }
        Txt(label, 16, 500, modifier = Modifier.fillMaxWidth(), align = TextAlign.Center)
    }
}

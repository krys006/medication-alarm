package com.krys006.medicationalarm.ui

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.krys006.medicationalarm.R

/** To add a page: add it here, then draw it in MainActivity. */
enum class Tab(val label: String, @DrawableRes val icon: Int) {
    TODAY("Today", R.drawable.ic_today),
    CALENDAR("Calendar", R.drawable.ic_calendar),
    MEDICINES("Medicines", R.drawable.ic_pill),
    SETTINGS("Settings", R.drawable.ic_settings),
}

/** The bottom bar with the current page above it. */
@Composable
fun Shell(tab: Tab, onTab: (Tab) -> Unit, onAdd: () -> Unit, content: @Composable () -> Unit) {
    val p = LocalPalette.current
    Column(Modifier.fillMaxSize().background(p.ground)) {
        Box(Modifier.weight(1f).fillMaxWidth(), Alignment.TopCenter) { content() }
        Row(
            Modifier.fillMaxWidth().background(p.card).windowInsetsPadding(WindowInsets.navigationBars).padding(horizontal = 6.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Tab.entries.forEach { t ->
                if (t == Tab.MEDICINES) Box(Modifier.weight(0.9f), Alignment.Center) {
                    Box(
                        Modifier.size(56.dp).clip(RoundedCornerShape(20.dp)).background(p.main).clickable(role = Role.Button, onClick = onAdd),
                        Alignment.Center,
                    ) { Icon(R.drawable.ic_add, p.onMain, 26.dp, "Add medicine") }
                }
                val color = if (t == tab) p.main else p.muted
                Column(
                    Modifier.weight(1f).heightIn(min = 56.dp).clip(RoundedCornerShape(16.dp)).selectable(t == tab, role = Role.Tab) { onTab(t) },
                    Arrangement.spacedBy(3.dp, Alignment.CenterVertically), Alignment.CenterHorizontally,
                ) {
                    Icon(t.icon, color)
                    Txt(t.label, 12, if (t == tab) 600 else 500, color, maxLines = 1)
                }
            }
        }
    }
}

/** A scrolling page with the app's margins. */
@Composable
fun Page(spacing: Int = 22, content: @Composable ColumnScope.() -> Unit) = Column(
    Modifier.widthIn(max = 560.dp).fillMaxSize().verticalScroll(rememberScrollState())
        .windowInsetsPadding(WindowInsets.statusBars).padding(start = 20.dp, end = 20.dp, top = 20.dp, bottom = 24.dp),
    Arrangement.spacedBy(spacing.dp), content = content,
)

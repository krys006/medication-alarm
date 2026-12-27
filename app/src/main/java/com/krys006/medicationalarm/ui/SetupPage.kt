package com.krys006.medicationalarm.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.krys006.medicationalarm.Permission
import kotlinx.coroutines.delay

@Composable
fun SetupPage(permissions: List<Permission>, firstRun: Boolean, onAllow: (Permission) -> Unit, onTest: () -> Unit, onDone: () -> Unit) {
    val p = LocalPalette.current
    var seconds by remember { mutableIntStateOf(0) }
    LaunchedEffect(seconds) { if (seconds > 0) { delay(1000); seconds-- } }
    if (!firstRun) BackHandler(onBack = onDone)

    BoxWithConstraints(Modifier.fillMaxSize().background(p.ground).safeDrawingPadding(), Alignment.TopCenter) {
        val height = maxHeight
        Column(
            Modifier.widthIn(max = 560.dp).verticalScroll(rememberScrollState()).heightIn(min = height).padding(20.dp, 28.dp),
            Arrangement.SpaceBetween,
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(24.dp)) {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Heading("Make sure your alarms can ring", 32)
                    Txt("Some phones silence or close apps to save battery. Allow these so your alarms ring on time.", 16, color = p.muted, line = 1.5f)
                }
                Card {
                    Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                        permissions.forEachIndexed { i, x ->
                            if (i > 0) HorizontalDivider(color = p.line)
                            Row(Modifier.padding(vertical = 14.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Heading(x.name, 16)
                                    Txt(x.why, 14, color = p.muted)
                                }
                                BigButton(
                                    if (x.allowed == true) "Allowed" else x.button, Modifier.widthIn(min = 92.dp), main = x.allowed != true,
                                    height = 48.dp, size = 14, enabled = x.allowed != true,
                                ) { onAllow(x) }
                            }
                        }
                    }
                }
            }
            Column(Modifier.padding(top = 24.dp), Arrangement.spacedBy(10.dp)) {
                if (seconds > 0) Txt("Lock your phone now to see it the way it will ring at night.", 15, 500, modifier = Modifier.padding(bottom = 4.dp))
                BigButton(if (seconds > 0) "Ringing in $seconds seconds" else "Try a test alarm", Modifier.fillMaxWidth(), main = false, enabled = seconds == 0) {
                    seconds = 10
                    onTest()
                }
                BigButton(if (firstRun) "Add my first medicine" else "Done", Modifier.fillMaxWidth(), size = 17, onClick = onDone)
            }
        }
    }
}

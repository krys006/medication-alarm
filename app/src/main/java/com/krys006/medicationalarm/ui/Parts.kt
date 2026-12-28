@file:OptIn(ExperimentalMaterial3Api::class)

package com.krys006.medicationalarm.ui

import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneOffset

@Composable
fun Txt(
    text: String, size: Int = 16, weight: Int = 400, color: Color = LocalPalette.current.ink,
    modifier: Modifier = Modifier, align: TextAlign? = null, line: Float = 1.4f, maxLines: Int = Int.MAX_VALUE,
) = Text(
    text, modifier, color = color, fontSize = size.sp, fontWeight = FontWeight(weight), fontFamily = Lexend,
    lineHeight = (size * line).sp, textAlign = align, maxLines = maxLines,
    letterSpacing = if (size >= 24) (-0.02 * size).sp else 0.sp,
)

@Composable
fun Heading(text: String, size: Int = 17, modifier: Modifier = Modifier, color: Color = LocalPalette.current.ink) =
    Txt(text, size, 600, color, modifier.semantics { heading() }, line = 1.25f)

@Composable
fun Icon(@DrawableRes id: Int, color: Color, size: Dp = 24.dp, label: String? = null) =
    androidx.compose.material3.Icon(painterResource(id), label, Modifier.size(size), tint = color)

@Composable
fun BigButton(
    text: String, modifier: Modifier = Modifier, main: Boolean = true, height: Dp = 56.dp, size: Int = 16, radius: Dp = 18.dp,
    background: Color = if (main) LocalPalette.current.main else LocalPalette.current.soft,
    color: Color = if (main) LocalPalette.current.onMain else LocalPalette.current.onSoft,
    enabled: Boolean = true, onClick: () -> Unit,
) = Box(
    modifier.heightIn(min = height).clip(RoundedCornerShape(radius)).background(background)
        .clickable(enabled, role = Role.Button, onClick = onClick).padding(horizontal = 12.dp, vertical = 8.dp),
    Alignment.Center,
) { Txt(text, size, 600, color, align = TextAlign.Center, line = 1.25f) }

@Composable
fun IconButtonBox(@DrawableRes icon: Int, label: String, size: Dp = 48.dp, background: Color = LocalPalette.current.soft, onClick: () -> Unit) =
    Box(
        Modifier.size(size).clip(RoundedCornerShape(15.dp)).background(background)
            .clickable(role = Role.Button, onClick = onClick),
        Alignment.Center,
    ) { Icon(icon, LocalPalette.current.onSoft, 22.dp, label) }

@Composable
fun Card(modifier: Modifier = Modifier, color: Color = LocalPalette.current.card, content: @Composable ColumnScope.() -> Unit) =
    Column(modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp)).background(color), content = content)

@Composable
fun Field(label: String, value: String, modifier: Modifier = Modifier, hint: String = "", max: Int = 60, onChange: (String) -> Unit) {
    val p = LocalPalette.current
    Column(modifier, Arrangement.spacedBy(6.dp)) {
        Txt(label, 14, 500)
        BasicTextField(
            value, { onChange(it.take(max)) },
            Modifier.fillMaxWidth().semantics { contentDescription = label },
            singleLine = true, cursorBrush = SolidColor(p.main),
            textStyle = androidx.compose.ui.text.TextStyle(p.ink, 16.sp, fontFamily = Lexend),
            keyboardOptions = KeyboardOptions(KeyboardCapitalization.Sentences),
            decorationBox = { inner ->
                Box(
                    Modifier.heightIn(min = 52.dp).clip(RoundedCornerShape(14.dp)).background(p.card)
                        .border(1.5.dp, p.border, RoundedCornerShape(14.dp)).padding(horizontal = 14.dp, vertical = 12.dp),
                    Alignment.CenterStart,
                ) {
                    if (value.isEmpty()) Txt(hint, 16, color = p.muted, maxLines = 1)
                    inner()
                }
            },
        )
    }
}

/** A button that looks like a field and shows a chosen value. */
@Composable
fun PickField(label: String, value: String, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val p = LocalPalette.current
    Box(
        modifier.heightIn(min = 52.dp).clip(RoundedCornerShape(14.dp)).background(p.card)
            .border(1.5.dp, p.border, RoundedCornerShape(14.dp))
            .clickable(role = Role.Button, onClickLabel = label, onClick = onClick).padding(horizontal = 14.dp, vertical = 12.dp),
        Alignment.CenterStart,
    ) { Txt(value, 16) }
}

/** A small menu for picking one of a few choices. */
@Composable
fun <T> Choice(options: List<Pair<T, String>>, selected: T, onPick: (T) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val p = LocalPalette.current
    Box {
        Row(
            Modifier.heightIn(min = 48.dp).clip(RoundedCornerShape(12.dp)).clickable(role = Role.DropdownList) { open = true }
                .padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) { Txt((options.find { it.first == selected }?.second ?: "") + "  ▾", 15, 500, p.main) }
        DropdownMenu(open, { open = false }, containerColor = p.card) {
            options.forEach { (value, text) ->
                DropdownMenuItem({ Txt(text, 16) }, { open = false; onPick(value) })
            }
        }
    }
}

/** A question that slides over the bottom of the screen. The safe answer is always the main button. */
@Composable
fun Sheet(title: String, body: String, main: String, second: String?, onMain: () -> Unit, onSecond: () -> Unit = {}, onClose: () -> Unit, extra: @Composable () -> Unit = {}) {
    val p = LocalPalette.current
    BackHandler(onBack = onClose)
    Box(
        Modifier.fillMaxSize().background(Color(0x9E00181A))
            .clickable(remember { MutableInteractionSource() }, null, onClickLabel = "Close", onClick = onClose),
        Alignment.BottomCenter,
    ) {
        Column(
            Modifier.widthIn(max = 560.dp).fillMaxWidth().clip(RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp)).background(p.card)
                .clickable(remember { MutableInteractionSource() }, null) {}
                .semantics { paneTitle = title }
                .navigationBarsPadding().padding(24.dp),
            Arrangement.spacedBy(20.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Heading(title, 24)
                Txt(body, 16, color = p.muted, line = 1.5f)
            }
            extra()
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                BigButton(main, Modifier.fillMaxWidth(), onClick = onMain)
                if (second != null) BigButton(second, Modifier.fillMaxWidth(), main = false, onClick = onSecond)
            }
        }
    }
}

@Composable
fun TimeDialog(start: LocalTime, h24: Boolean, onPick: (LocalTime) -> Unit, onClose: () -> Unit) {
    val state = rememberTimePickerState(start.hour, start.minute, h24)
    AlertDialog(
        onDismissRequest = onClose, containerColor = LocalPalette.current.card,
        confirmButton = { TextButton({ onPick(LocalTime.of(state.hour, state.minute)) }) { Text("OK") } },
        dismissButton = { TextButton(onClose) { Text("Cancel") } },
        text = { Box(Modifier.fillMaxWidth(), Alignment.Center) { TimePicker(state) } },
    )
}

@Composable
fun DateDialog(start: LocalDate, onPick: (LocalDate) -> Unit, onClose: () -> Unit) {
    val state = rememberDatePickerState(start.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli())
    DatePickerDialog(
        onDismissRequest = onClose,
        confirmButton = {
            TextButton({
                state.selectedDateMillis?.let { onPick(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()) }
                onClose()
            }) { Text("OK") }
        },
        dismissButton = { TextButton(onClose) { Text("Cancel") } },
    ) { DatePicker(state) }
}

@Composable
fun is24Hour(): Boolean = android.text.format.DateFormat.is24HourFormat(LocalContext.current)

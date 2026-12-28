package com.krys006.medicationalarm

import android.content.ActivityNotFoundException
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.krys006.medicationalarm.alarm.AlarmActivity
import com.krys006.medicationalarm.alarm.AlarmScheduler
import com.krys006.medicationalarm.data.UpdateState
import com.krys006.medicationalarm.data.Updates
import com.krys006.medicationalarm.domain.*
import com.krys006.medicationalarm.ui.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.ZoneId

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            val app = App.of(this)
            val data by app.store.data.collectAsStateWithLifecycle()
            val dark = data.settings.dark
            LaunchedEffect(dark) {
                val bars = if (dark) SystemBarStyle.dark(Color.TRANSPARENT) else SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                enableEdgeToEdge(bars, bars)
            }
            AppTheme(dark) { Root(app, data) }
        }
    }

    override fun onStart() {
        super.onStart()
        App.of(this).run { visible = true; change() }
    }

    override fun onStop() {
        App.of(this).visible = false
        super.onStop()
    }
}

@Composable
private fun Root(app: App, data: AppData) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var tab by rememberSaveable { mutableStateOf(Tab.TODAY) }
    // null: no form, 0: new medicine, otherwise the medicine being edited
    var editing by rememberSaveable { mutableStateOf<Long?>(null) }
    var checking by rememberSaveable { mutableStateOf(false) }
    var sheetFor by remember { mutableStateOf<DayDose?>(null) }
    var pickFor by remember { mutableStateOf<DayDose?>(null) }
    // After an answer that needs a follow-up: the alarms moved, or a dose was skipped
    var movedBy by remember { mutableStateOf<Dose?>(null) }
    var skipped by remember { mutableStateOf<Dose?>(null) }
    var restoring by rememberSaveable { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    var update by remember { mutableStateOf<UpdateState>(UpdateState.Unknown) }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    var permissions by remember { mutableStateOf(Permissions.list(context)) }
    val damaged by app.store.damaged.collectAsStateWithLifecycle()

    // Moves the clock on screen and records doses that have become missed.
    val owner = LocalLifecycleOwner.current
    LaunchedEffect(owner) {
        owner.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                now = System.currentTimeMillis()
                val d = app.store.data.value
                if (Engine.settle(d, now, ZoneId.systemDefault()) != d) app.change()
                delay(10_000)
            }
        }
    }
    LifecycleResumeEffect(Unit) {
        permissions = Permissions.list(context)
        onPauseOrDispose { }
    }
    LaunchedEffect(data) { now = System.currentTimeMillis() }
    val f = Format(ZoneId.systemDefault(), is24Hour())

    val askPermission = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { ok ->
        permissions = Permissions.list(context)
        if (!ok) permissions.firstOrNull { it.request != null }?.let { Permissions.open(context, it) }
    }
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri: Uri? ->
        if (uri != null) scope.launch {
            val at = System.currentTimeMillis()
            val copy = app.store.data.value.let { it.copy(settings = it.settings.copy(lastBackupAt = at)) }
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openOutputStream(uri, "wt")!!.use { it.write(Codec.encode(copy).encodeToByteArray()) }
                }.isSuccess
            }
            if (ok) app.change { d, _, _ -> d.copy(settings = d.settings.copy(lastBackupAt = at)) }
            message = if (ok) null else "The backup couldn't be saved. Try another place."
        }
    }
    val restore = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri: Uri? ->
        if (uri != null) scope.launch {
            message = try {
                val text = withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)!!.use { it.readBytes().decodeToString() }
                }
                val backup = Codec.decode(text)
                app.change { _, t, _ -> Engine.restored(backup, t) }
                app.store.damaged.value = false
                "Restored. Your alarms are set."
            } catch (e: BadBackup) {
                e.message
            } catch (_: Exception) {
                "That file couldn't be opened."
            }
        }
    }
    fun check() = scope.launch { update = UpdateState.Checking; update = Updates.check() }
    fun view(url: String) = try {
        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
    } catch (_: ActivityNotFoundException) {
        Toast.makeText(context, "No browser found", Toast.LENGTH_LONG).show()
    }

    val picked = pickFor
    val firstRun = !data.settings.setupDone
    when {
        firstRun || checking -> SetupPage(
            permissions, firstRun,
            onAllow = { p -> if (p.request != null) askPermission.launch(p.request) else Permissions.open(context, p) },
            onTest = { AlarmScheduler.testIn(context, 10_000) },
            onDone = {
                checking = false
                if (firstRun) {
                    app.change { d, _, _ -> d.copy(settings = d.settings.copy(setupDone = true)) }
                    editing = 0
                }
            },
        )
        picked != null -> TookItPage(
            data.medicines.find { it.id == picked.dose.medicineId }, picked.dose, f, justNow = true, onBack = { pickFor = null },
        ) { at ->
            app.change { d, _, z -> Engine.mark(d, picked.dose, DoseStatus.TAKEN, at, z) }
            pickFor = null
            if (Engine.moved(app.store.data.value, picked.dose) != null) movedBy = picked.dose
        }
        editing != null -> {
            val id = editing!!
            // A separate form for each medicine, so old text never carries over.
            key(id) {
                EditPage(
                    data.medicines.find { it.id == id }, data, f, onBack = { editing = null },
                    onSave = { draft ->
                        app.change { d, t, z -> if (id == 0L) Engine.add(d, draft, t, z) else Engine.edit(d, id, draft, t, z) }
                        editing = null
                        if (id == 0L) tab = Tab.TODAY
                    },
                    onDelete = { app.change { d, _, _ -> Engine.delete(d, id) }; editing = null },
                )
            }
        }
        else -> Box(Modifier.fillMaxSize()) {
            if (tab != Tab.TODAY) BackHandler { tab = Tab.TODAY }
            Shell(tab, { tab = it; message = null }, onAdd = { editing = 0 }) {
                when (tab) {
                    Tab.TODAY -> {
                        val notice = when {
                            damaged -> Notice("Your saved medicines couldn't be read. Restore a backup or add them again.", "Open Settings") { tab = Tab.SETTINGS }
                            data.medicines.isEmpty() -> null
                            permissions.any { it.allowed == false && !it.fullScreen } ->
                                Notice("Your alarms may not ring. A phone setting is blocking them.", "Fix it") { checking = true }
                            permissions.any { it.allowed == false } && !data.settings.hideFullScreenTip ->
                                Notice(
                                    "While you're using your phone, alarms show as a small pop-up. Allow one more setting to make them full screen.",
                                    "Make them full screen",
                                    dismiss = { app.change { d, _, _ -> d.copy(settings = d.settings.copy(hideFullScreenTip = true)) } },
                                ) { checking = true }
                            else -> null
                        }
                        TodayPage(
                            data, now, f, notice, onAdd = { editing = 0 },
                            onAnswer = { context.startActivity(AlarmActivity.intent(context)) }, onDose = { sheetFor = it },
                        )
                    }
                    Tab.CALENDAR -> CalendarPage(data, now, f, onDose = { sheetFor = it })
                    Tab.MEDICINES -> MedicinesPage(data, now, f, { editing = 0 }, { editing = it }) { id, paused ->
                        app.change { d, t, z -> Engine.setPaused(d, id, paused, t, z) }
                    }
                    Tab.SETTINGS -> SettingsPage(
                        data.settings, now, f, message, update,
                        onDark = { v -> app.change { d, _, _ -> d.copy(settings = d.settings.copy(dark = v)) } },
                        onAgain = { v -> app.change { d, _, _ -> d.copy(settings = d.settings.copy(ringAgainMinutes = v)) } },
                        onRemind = { v -> app.change { d, _, _ -> d.copy(settings = d.settings.copy(remindBefore = v)) } },
                        onPermissions = { checking = true },
                        onBackup = { save.launch("medication-alarm-backup-${f.date(now)}.json") },
                        onRestore = { restoring = true },
                        onCheck = { check() }, onUpdate = { view(it) },
                    )
                }
            }
            sheetFor?.let { d ->
                DoseSheet(
                    d, data, now, f, onClose = { sheetFor = null }, onTook = { sheetFor = null; pickFor = d },
                    onSkip = {
                        app.change { x, t, z -> Engine.mark(x, d.dose, DoseStatus.SKIPPED, t, z) }
                        sheetFor = null
                        skipped = d.dose
                    },
                    onUnmark = { app.change { x, t, _ -> Engine.unmark(x, d.dose, t) }; sheetFor = null },
                )
            }
            movedBy?.let { d ->
                val by = Engine.moved(data, d)
                val next = Engine.nextDose(data, now, f.zone, d.medicineId)
                val name = data.medicines.find { it.id == d.medicineId }?.name
                if (by == null || next == null || name == null) movedBy = null else Sheet(
                    "Next alarm ${f.moment(next.dueAt, now)}",
                    "$name moved ${movedText(by)}, so it still counts from when you took it.",
                    "OK", "Undo", onMain = { movedBy = null },
                    onSecond = { app.change { x, t, _ -> Engine.unmark(x, d, t) }; movedBy = null }, onClose = { movedBy = null },
                )
            }
            skipped?.let { d ->
                val record = data.records.find { it.medicineId == d.medicineId && it.key == d.key }
                val p = LocalPalette.current
                if (record?.status != DoseStatus.SKIPPED) skipped = null else Sheet(
                    "Dose skipped", "Later alarms stay the same.", "Done", null, onMain = { skipped = null }, onClose = { skipped = null },
                ) {
                    Reasons(record.reason, p.soft, p.onSoft, p.main, p.onMain) { why -> app.change { x, _, _ -> Engine.explain(x, d, why) } }
                }
            }
            if (restoring) Sheet(
                "Restore a backup?", "This replaces everything in the app now, then sets your alarms again.", "Cancel", "Choose file",
                onMain = { restoring = false }, onSecond = { restoring = false; restore.launch(arrayOf("*/*")) }, onClose = { restoring = false },
            )
        }
    }
}

/** What to ask when a dose on Today is tapped. This is where double doses are caught. */
@Composable
private fun DoseSheet(
    d: DayDose, data: AppData, now: Long, f: Format, onClose: () -> Unit, onTook: () -> Unit, onSkip: () -> Unit, onUnmark: () -> Unit,
) {
    val due = f.time(d.dose.dueAt) + if (f.date(d.dose.dueAt) == f.date(now)) "" else " on " + f.longDate(f.date(d.dose.dueAt)).substringAfter(", ")
    val last = Engine.lastTaken(data, d.dose.medicineId)?.takenAt
    val lastText = last?.let { "You last took ${d.name} ${f.moment(it, now)}. " }.orEmpty()
    when {
        d.status == DoseStatus.SKIPPED && f.date(d.dose.dueAt) != f.date(now) || data.medicines.none { it.id == d.dose.medicineId } -> Sheet(
            d.name, "Due at $due. " + (d.record?.let { f.outcome(it) } ?: ""), "Close", if (d.status == DoseStatus.TAKEN) null else "I did take it",
            onClose, onTook, onClose,
        )
        d.status == DoseStatus.TAKEN -> Sheet(
            "Already marked as taken",
            "Your $due dose of ${d.name} is recorded as taken at ${f.time(d.takenAt ?: d.dose.dueAt)}. Remove the mark only if you tapped it by mistake.",
            "Keep it", "Remove the mark", onClose, onUnmark, onClose,
        )
        d.dose.dueAt > now -> Sheet(
            "This dose isn't due yet", "${lastText}This dose is due at $due.",
            "Wait for the alarm", "I already took it", onClose, onTook, onClose,
        )
        else -> Sheet(
            "Did you take this dose?", "${d.name} was due at $due. $lastText".trim(),
            "Yes, I took it", if (d.status == null) "Skip this dose" else "Close",
            onTook, if (d.status == null) onSkip else onClose, onClose,
        )
    }
}

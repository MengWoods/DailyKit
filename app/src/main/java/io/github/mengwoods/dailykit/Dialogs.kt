package io.github.mengwoods.dailykit

import android.app.Application
import android.os.Bundle
import androidx.activity.*
import androidx.activity.compose.*
import androidx.activity.result.contract.ActivityResultContracts.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.animation.animateColorAsState
import androidx.compose.ui.unit.dp
import androidx.datastore.preferences.core.*
import androidx.lifecycle.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import java.time.*
import java.time.format.DateTimeFormatter
import java.util.Locale

import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.platform.LocalContext

@Composable
fun Edit(vm: StateModel, initial: Entry, delete: (() -> Unit)?, close: () -> Unit) {
    val e = initial
    val note = e.kind == "note"
    val event = e.kind == "event"
    val ctx = LocalContext.current
    val permission = rememberLauncherForActivityResult(RequestPermission()) {
        if (!it) {
            vm.draft = e.copy(flag = false)
            vm.messages.send("Allow notifications to receive reminders")
        }
    }
    fun update(next: Entry) {
        val changed = next.copy(updated = System.currentTimeMillis())
        vm.draft = changed
        if (note) vm.put(changed)
    }
    fun time(start: Boolean) {
        val t = LocalTime.parse(if (start) e.start else e.end)
        android.app.TimePickerDialog(ctx, { _, h, m ->
            val value = LocalTime.of(h, m).toString()
            update(if (start) e.copy(start = value) else e.copy(end = value))
        }, t.hour, t.minute, true).show()
    }
    Dialog(close, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        val background by animateColorAsState(tint(e.color), label = "Editor background")
        Surface(Modifier.fillMaxSize(), color = background, contentColor = MaterialTheme.colorScheme.onSurface) {
            Column(Modifier.safeDrawingPadding().imePadding().padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    TextButton(close) { Text(if (note) "Done" else "Cancel") }
                    Spacer(Modifier.weight(1f))
                    if (delete != null) IconButton(delete) { Icon(Icons.Default.Delete, "Delete event") }
                    if (note || e.kind == "list") FilterChip(e.flag, { update(e.copy(flag = !e.flag)) }, { Text(if (e.flag) "Pinned" else "Pin") })
                    if (!note) Button({
                        val saved = e.copy(title = e.title.trim())
                        vm.write { put(saved); if (event) vm.kit.schedule(saved) }
                        close()
                    }, enabled = e.title.isNotBlank() && (!event || e.start.isEmpty() || e.start < e.end)) { Text("Save") }
                }
                Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(vertical = 6.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    OutlinedTextField(e.title, { update(e.copy(title = it)) }, Modifier.fillMaxWidth(),
                        textStyle = MaterialTheme.typography.titleLarge, label = { Text("Title") }, singleLine = true)
                    if (e.kind != "item") ColorPicker(e.color) { update(e.copy(color = it)) }
                    if (event) {
                        val date = LocalDate.parse(e.day)
                        OutlinedButton({
                            android.app.DatePickerDialog(ctx, { _, y, m, d ->
                                update(e.copy(day = LocalDate.of(y, m + 1, d).toString()))
                            }, date.year, date.monthValue - 1, date.dayOfMonth).show()
                        }) { Text(e.day) }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(e.start.isEmpty(), { update(if (it) e.copy(start = "", end = "") else e.copy(start = "09:00", end = "10:00")) })
                            Text("All day")
                        }
                        if (e.start.isNotEmpty()) {
                            Row {
                                TextButton({ time(true) }) { Text("From ${e.start}") }
                                TextButton({ time(false) }) { Text("To ${e.end}") }
                            }
                            if (e.start >= e.end) Text("End time must be later on the same day.", color = MaterialTheme.colorScheme.error)
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(e.flag, {
                                update(e.copy(flag = it))
                                if (it && android.os.Build.VERSION.SDK_INT >= 33) permission.launch(android.Manifest.permission.POST_NOTIFICATIONS)
                            })
                            Text(if (e.start.isEmpty()) "Remind me around 09:00" else "Remind me around the start")
                        }
                    }
                    if (note || event) OutlinedTextField(e.body, { update(e.copy(body = it)) }, Modifier.fillMaxWidth(),
                        minLines = if (note) 10 else 3, label = { Text("Notes") })
                    if (note) Text("Created ${stamp(e.created)}\nEdited ${stamp(e.updated)}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
fun Settings(vm: StateModel, rows: List<Entry>, prefs: Preferences, close: () -> Unit) {
    val resolver = vm.kit.contentResolver
    val scope = rememberCoroutineScope()
    var pending by remember { mutableStateOf<List<Entry>?>(null) }
    var status by remember { mutableStateOf("") }
    val export = rememberLauncherForActivityResult(CreateDocument("application/json")) { uri ->
        if (uri != null) scope.launch {
            status = try {
                withContext(Dispatchers.IO) {
                    checkNotNull(resolver.openOutputStream(uri, "wt")).bufferedWriter().use { it.write(backup(rows)) }
                }
                "Backup saved"
            } catch (_: Exception) { "Export failed" }
        }
    }
    val import = rememberLauncherForActivityResult(OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            try {
                pending = withContext(Dispatchers.IO) {
                    checkNotNull(resolver.openInputStream(uri)).bufferedReader().use { restore(it.readText()) }
                }
            } catch (_: Exception) { status = "Cannot read this backup" }
        }
    }
    pending?.let { data ->
        Confirm("Replace all local data with ${data.size} records?", "Replace", { pending = null }) {
            vm.write {
                replace(data)
                rows.filter { it.kind == "event" }.forEach { vm.kit.schedule(it.copy(flag = false)) }
                data.filter { it.kind == "event" }.forEach { vm.kit.schedule(it) }
                vm.messages.send("Backup restored")
            }
            close()
        }
    }
    AlertDialog(close, title = { Text("Settings") }, text = {
        Column(Modifier.verticalScroll(rememberScrollState())) {
            Text("Appearance", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
            listOf("System", "Light", "Dark").forEach { choice ->
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth().clickable { vm.pref(themeKey, choice) }) {
                    RadioButton((prefs[themeKey] ?: "System") == choice, { vm.pref(themeKey, choice) })
                    Text(choice)
                }
            }
            HorizontalDivider()
            Text("Week layout", Modifier.padding(top = 12.dp), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
            listOf(true, false).forEach { fit ->
                Row(verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth().clickable { vm.pref(fitKey, fit) }) {
                    RadioButton((prefs[fitKey] ?: true) == fit, { vm.pref(fitKey, fit) })
                    Text(if (fit) "Fit to screen" else "Scrollable")
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Show current time", Modifier.weight(1f))
                Switch(prefs[nowKey] ?: true, { vm.pref(nowKey, it) })
            }
            HorizontalDivider()
            Text("Backup", Modifier.padding(top = 12.dp), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
            Text("Backups include notes, events and lists in plain text. Keep them private.", Modifier.padding(vertical = 12.dp))
            TextButton({ export.launch("DailyKit-${LocalDate.now()}.json") }) { Text("Export backup") }
            TextButton({ import.launch(arrayOf("*/*")) }) { Text("Import backup") }
            Text(status)
            Text("DailyKit 0.3.0", style = MaterialTheme.typography.labelMedium)
        }
    }, confirmButton = { TextButton(close) { Text("Done") } })
}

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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.datastore.preferences.core.*
import androidx.lifecycle.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.*
import java.time.*
import java.time.format.DateTimeFormatter
import java.util.Locale

import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.text.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign

@Composable
fun Agenda(vm: StateModel, events: List<Entry>, day: LocalDate, select: (LocalDate) -> Unit,
           wide: Boolean, fit: Boolean, showTime: Boolean, settings: () -> Unit,
           edit: (Entry) -> Unit, remove: (Entry) -> Unit) {
    var anchor by rememberSaveable(wide) { mutableStateOf(monday(day)) }
    val weeks = if (wide) 4 else 1
    val last = anchor.plusDays(weeks * 7L - 1)
    val fmt = DateTimeFormatter.ofPattern("MMM d", Locale.ENGLISH)
    val visible = events.filter { it.day in anchor.toString()..last.toString() }.sortedWith(compareBy({ it.day }, { it.start }))
    val state = rememberLazyListState()
    val scope = rememberCoroutineScope()
    fun jump(date: LocalDate) {
        select(date)
        anchor = monday(date)
        if (wide) scope.launch { state.scrollToItem(0) }
    }
    val compact = androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp < 500
    @Composable fun DateRange(modifier: Modifier) {
        Row(modifier, verticalAlignment = Alignment.CenterVertically) {
            IconButton({ jump(anchor.minusWeeks(weeks.toLong())) }) { Icon(Icons.Default.KeyboardArrowLeft, "Previous") }
            Text("${anchor.format(fmt)} – ${last.format(fmt)}, ${last.year}", Modifier.weight(1f), textAlign = TextAlign.Center)
            IconButton({ jump(anchor.plusWeeks(weeks.toLong())) }) { Icon(Icons.Default.KeyboardArrowRight, "Next") }
        }
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        TextButton({ jump(LocalDate.now()) }) { Text("Today") }
        if (compact) DateRange(Modifier.weight(1f)) else Spacer(Modifier.weight(1f))
        OutlinedButton({ vm.pref(wideKey, !wide) }, contentPadding = PaddingValues(horizontal = 10.dp)) {
            Text(if (wide) "Week" else "4 weeks")
        }
        IconButton({ edit(Entry(kind = "event", day = day.toString())) }) { Icon(Icons.Default.Add, "Add event") }
        IconButton(settings) { Icon(Icons.Default.Settings, "Settings") }
    }
    if (!compact) DateRange(Modifier.fillMaxWidth())
    if (!wide) {
        WeekGrid(anchor, day, visible, fit, showTime, select, edit) { jump(anchor.plusWeeks(it)) }
        return
    }
    LazyColumn(state = state, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        item {
            Row { "MTWTFSS".forEach { Text("$it", Modifier.weight(1f), textAlign = TextAlign.Center) } }
            repeat(weeks) { w ->
                Row {
                    repeat(7) { d ->
                        val date = anchor.plusDays(w * 7L + d)
                        val colors = MaterialTheme.colorScheme
                        Surface(onClick = {
                            select(date)
                            val index = visible.indexOfFirst { it.day >= date.toString() }
                            if (index >= 0) scope.launch { state.animateScrollToItem(index + 1) }
                        }, modifier = Modifier.weight(1f).height(48.dp), shape = MaterialTheme.shapes.medium,
                            color = when (date) {
                                day -> colors.primary
                                LocalDate.now() -> colors.secondaryContainer
                                else -> colors.surface
                            }) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                                Text(date.dayOfMonth.toString())
                                if (visible.any { it.day == date.toString() }) Box(Modifier.size(5.dp)
                                    .background(LocalContentColor.current, androidx.compose.foundation.shape.CircleShape))
                            }
                        }
                    }
                }
            }
            Text("New event on ${day.format(fmt)}", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(vertical = 8.dp))
            if (visible.isEmpty()) Text("No events in this period.")
        }
        items(visible, key = { it.id }) { e ->
            val date = LocalDate.parse(e.day).format(DateTimeFormatter.ofPattern("EEE, MMM d", Locale.ENGLISH))
            Tile(e.title, e.body, date + "   ·   " + if (e.start.isEmpty()) "All day" else "${e.start} – ${e.end}",
                e.color, { edit(e) }, { remove(e) })
        }
        item { Spacer(Modifier.height(96.dp)) }
    }
}

@Composable
fun Checklist(vm: StateModel, list: Entry, items: List<Entry>, remove: (Entry) -> Unit, edit: (Entry) -> Unit) {
    var input by rememberSaveable(list.id) { mutableStateOf("") }
    var clear by remember { mutableStateOf(false) }
    val sorted = items.sortedWith(compareBy({ it.flag }, { it.position }, { it.created }))
    val done = items.count { it.flag }
    fun add() {
        if (input.isBlank()) return
        vm.put(Entry(kind = "item", parent = list.id, title = input.trim(), position = (items.maxOfOrNull { it.position } ?: 0) + 1))
        input = ""
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("$done of ${items.size}", Modifier.weight(1f))
        TextButton({ vm.put(*items.map { it.copy(flag = false) }.toTypedArray()) }, enabled = done > 0) { Text("Reset") }
        TextButton({ clear = true }, enabled = done > 0) { Text("Clear done") }
    }
    if (clear) Confirm("Remove completed items?", "Clear", { clear = false }) {
        vm.write { clearDone(list.id) }
        clear = false
    }
    OutlinedTextField(input, { input = it }, Modifier.fillMaxWidth(), placeholder = { Text("Add item") },
        singleLine = true, keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { add() }),
        trailingIcon = { IconButton({ add() }) { Icon(Icons.Default.Add, "Add item") } })
    val state = rememberLazyListState()
    LazyColumn(state = state) {
        itemsIndexed(sorted, key = { _, e -> e.id }) { index, e ->
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.animateItem()) {
                Checkbox(e.flag, { vm.put(e.copy(flag = it)) })
                Text(e.title, Modifier.weight(1f).clickable { edit(e) }.padding(vertical = 12.dp),
                    textDecoration = if (e.flag) androidx.compose.ui.text.style.TextDecoration.LineThrough else null)
                IconButton({ remove(e) }) { Icon(Icons.Default.Delete, "Delete item") }
                Icon(Icons.Default.Menu, "Hold and drag to reorder", Modifier.size(44.dp).pointerInput(sorted) {
                    var offset = 0f
                    detectDragGesturesAfterLongPress(onDragStart = { offset = 0f }, onDragEnd = {
                        val layout = state.layoutInfo.visibleItemsInfo
                        val origin = layout.find { it.index == index } ?: return@detectDragGesturesAfterLongPress
                        val target = layout.filter { sorted[it.index].flag == e.flag }.minByOrNull {
                            kotlin.math.abs(it.offset - origin.offset - offset)
                        }?.index ?: index
                        val ordered = sorted.toMutableList()
                        ordered.add(target, ordered.removeAt(index))
                        vm.put(*ordered.mapIndexed { i, row -> row.copy(position = i) }.toTypedArray())
                    }) { change, delta -> change.consume(); offset += delta.y }
                }.padding(10.dp))
            }
        }
    }
}

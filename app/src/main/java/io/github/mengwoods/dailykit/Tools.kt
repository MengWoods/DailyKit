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
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.zIndex
import androidx.compose.ui.semantics.*
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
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
    val visible = remember(events, anchor, last) {
        val period = anchor.toString()..last.toString()
        events.filter { it.day in period }.sortedWith(compareBy({ it.day }, { it.start }))
    }
    val eventDays = remember(visible) { visible.mapTo(mutableSetOf()) { it.day } }
    val state = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val offset = remember { Animatable(0f) }
    var previous by remember { mutableStateOf(anchor) }
    var previousWide by remember { mutableStateOf(wide) }
    LaunchedEffect(anchor, wide) {
        if (previous != anchor || previousWide != wide) {
            offset.snapTo(if (anchor > previous || (anchor == previous && wide)) 1f else -1f)
            previousWide = wide
            previous = anchor
            offset.animateTo(0f, tween(210))
        }
    }
    fun jump(date: LocalDate) {
        select(date)
        anchor = monday(date)
        if (wide) scope.launch { state.scrollToItem(0) }
    }
    val compact = androidx.compose.ui.platform.LocalConfiguration.current.screenHeightDp < 500
    @Composable fun DateRange(modifier: Modifier) {
        Row(modifier, verticalAlignment = Alignment.CenterVertically) {
            IconButton({ jump(anchor.minusWeeks(weeks.toLong())) }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, "Previous") }
            Text("${anchor.format(fmt)} – ${last.format(fmt)}, ${last.year}", Modifier.weight(1f), style = MaterialTheme.typography.titleSmall, textAlign = TextAlign.Center)
            IconButton({ jump(anchor.plusWeeks(weeks.toLong())) }) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, "Next") }
        }
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        FilledTonalButton({ jump(LocalDate.now()) }) { Text("Today") }
        if (compact) DateRange(Modifier.weight(1f)) else Spacer(Modifier.weight(1f))
        OutlinedButton({ vm.pref(wideKey, !wide) }, contentPadding = PaddingValues(horizontal = 10.dp)) {
            Text(if (wide) "Week" else "4 weeks")
        }
        FilledIconButton({ edit(Entry(kind = "event", day = day.toString())) }) { Icon(Icons.Default.Add, "Add event") }
        IconButton(settings) { Icon(Icons.Default.Settings, "Settings") }
    }
    if (!compact) DateRange(Modifier.fillMaxWidth())
    Column(Modifier.fillMaxSize().graphicsLayer {
        translationX = size.width * .08f * offset.value
        alpha = 1f - .35f * kotlin.math.abs(offset.value)
    }) {
        if (!wide) {
            WeekGrid(anchor, day, visible, fit, showTime, select, edit) { jump(anchor.plusWeeks(it)) }
        } else LazyColumn(state = state, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            item {
                Row { listOf("Mo", "Tu", "We", "Th", "Fr", "Sa", "Su").forEach { Text(it, Modifier.weight(1f), style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center) } }
                Spacer(Modifier.height(6.dp))
                repeat(weeks) { w ->
                    Row {
                        repeat(7) { d ->
                            val date = anchor.plusDays(w * 7L + d)
                            val colors = MaterialTheme.colorScheme
                            Surface(onClick = {
                                select(date)
                                val index = visible.indexOfFirst { it.day >= date.toString() }
                                if (index >= 0) scope.launch { state.animateScrollToItem(index + 1) }
                            }, modifier = Modifier.weight(1f).height(48.dp).padding(2.dp).semantics {
                                contentDescription = date.format(DateTimeFormatter.ofPattern("EEEE, MMMM d, yyyy", Locale.ENGLISH))
                                selected = date == day
                            }, shape = MaterialTheme.shapes.medium,
                                color = when (date) {
                                    day -> colors.primary
                                    LocalDate.now() -> colors.secondaryContainer
                                    else -> colors.surface
                                }) {
                                Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                                    Text(date.dayOfMonth.toString())
                                    if (date.toString() in eventDays) Box(Modifier.size(5.dp)
                                        .background(LocalContentColor.current, androidx.compose.foundation.shape.CircleShape))
                                }
                            }
                        }
                    }
                }
                Text("Selected date · ${day.format(fmt)}", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(vertical = 8.dp))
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
}

@Composable
fun Checklist(vm: StateModel, list: Entry, items: List<Entry>, remove: (Entry) -> Unit, edit: (Entry) -> Unit) {
    var input by rememberSaveable(list.id) { mutableStateOf("") }
    var clear by remember { mutableStateOf(false) }
    val haptic = LocalHapticFeedback.current
    val sorted = remember(items) { items.sortedWith(compareBy({ it.flag }, { it.position }, { it.created })) }
    val done = items.count { it.flag }
    fun add() {
        if (input.isBlank()) return
        vm.put(Entry(kind = "item", parent = list.id, title = input.trim(), position = (items.maxOfOrNull { it.position } ?: 0) + 1))
        input = ""
    }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(end = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text("$done of ${items.size}", style = MaterialTheme.typography.labelLarge)
            Completion(done, items.size)
        }
        TextButton({ vm.put(*items.map { it.copy(flag = false) }.toTypedArray()) }, enabled = done > 0) { Text("Reset") }
        TextButton({ clear = true }, enabled = done > 0) { Text("Clear done") }
    }
    if (clear) Confirm("Remove completed items?", "Clear", { clear = false }) {
        vm.write { clearDone(list.id) }
        clear = false
    }
    Spacer(Modifier.height(8.dp))
    OutlinedTextField(input, { input = it }, Modifier.fillMaxWidth(), placeholder = { Text("Add item") },
        singleLine = true, keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { add() }),
        trailingIcon = { IconButton({ add() }, enabled = input.isNotBlank()) { Icon(Icons.Default.Add, "Add item") } })
    val state = rememberLazyListState()
    LazyColumn(state = state, contentPadding = PaddingValues(vertical = 8.dp)) {
        if (items.isEmpty()) item { EmptyState(Icons.Default.Add, "No items yet", "Type an item above and press Done to keep adding.") }
        itemsIndexed(sorted, key = { _, e -> e.id }) { index, e ->
            var dragging by remember(sorted) { mutableStateOf(false) }
            var offset by remember(sorted) { mutableFloatStateOf(0f) }
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.animateItem()
                .zIndex(if (dragging) 1f else 0f)
                .graphicsLayer { translationY = offset }
                .background(if (dragging) MaterialTheme.colorScheme.surfaceContainerHigh else tint(list.color),
                    MaterialTheme.shapes.small)) {
                Checkbox(e.flag, { vm.put(e.copy(flag = it)) })
                Text(e.title, Modifier.weight(1f).clickable { edit(e) }.padding(vertical = 12.dp),
                    color = if (e.flag) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                    textDecoration = if (e.flag) androidx.compose.ui.text.style.TextDecoration.LineThrough else null)
                IconButton({ remove(e) }) { Icon(Icons.Default.Delete, "Delete ${e.title}", Modifier.size(20.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant) }
                Icon(Icons.Default.Menu, "Hold and drag to reorder", Modifier.size(48.dp).pointerInput(sorted) {
                    detectDragGesturesAfterLongPress(onDragStart = {
                        dragging = true
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    }, onDragCancel = {
                        dragging = false
                        offset = 0f
                    }, onDragEnd = {
                        dragging = false
                        val distance = offset
                        offset = 0f
                        val layout = state.layoutInfo.visibleItemsInfo
                        val origin = layout.find { it.index == index } ?: return@detectDragGesturesAfterLongPress
                        val target = layout.filter { sorted.getOrNull(it.index)?.flag == e.flag }.minByOrNull {
                            kotlin.math.abs(it.offset - origin.offset - distance)
                        }?.index ?: index
                        if (target == index) return@detectDragGesturesAfterLongPress
                        val ordered = sorted.toMutableList()
                        ordered.add(target, ordered.removeAt(index))
                        vm.put(*ordered.mapIndexed { i, row -> row.copy(position = i) }.toTypedArray())
                    }) { change, delta -> change.consume(); offset += delta.y }
                }.padding(14.dp), tint = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

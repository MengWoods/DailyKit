package io.github.mengwoods.dailykit

import androidx.compose.foundation.*
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import java.time.LocalDate
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.ui.draw.clipToBounds
import java.time.LocalDateTime
import kotlinx.coroutines.delay

private data class Shade(val name: String, val light: Long, val dark: Long)
private val shades = listOf(
    Shade("Default", 0, 0),
    Shade("Mint", 0xFFBDEDDC, 0xFF154C41),
    Shade("Sky", 0xFFC9E5FF, 0xFF203F60),
    Shade("Lavender", 0xFFE2D6FF, 0xFF453465),
    Shade("Rose", 0xFFFFD1E0, 0xFF612F45),
    Shade("Peach", 0xFFFFDABE, 0xFF593522),
    Shade("Honey", 0xFFFFEDAA, 0xFF514315)
)

@Composable
fun tint(index: Int): Color {
    val scheme = MaterialTheme.colorScheme
    val shade = shades.getOrNull(index)
    return when {
        index == 0 || shade == null -> scheme.surface
        scheme.surface.luminance() < 0.5 -> Color(shade.dark)
        else -> Color(shade.light)
    }
}

@Composable
fun ColorPicker(index: Int, choose: (Int) -> Unit) {
    Text("Color · " + (shades.getOrNull(index) ?: shades.first()).name, style = MaterialTheme.typography.labelLarge)
    Row(Modifier.fillMaxWidth()) {
        shades.forEachIndexed { i, shade ->
            val diameter by animateDpAsState(if (i == index) 36.dp else 28.dp, tween(160), label = "Selected color")
            Box(Modifier.weight(1f).height(48.dp).clickable { choose(i) }
                .semantics { contentDescription = shade.name; selected = i == index },
                contentAlignment = Alignment.Center) {
                Box(Modifier.size(diameter).background(tint(i), CircleShape)
                    .border(if (index == i) 2.dp else 1.dp,
                        if (index == i) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                        CircleShape), contentAlignment = Alignment.Center) {
                    if (index == i) Icon(Icons.Default.Check, null, Modifier.size(18.dp))
                }
            }
        }
    }
}

private val gutter = 24.dp
private val hour = 72.dp

@Composable
fun WeekGrid(first: LocalDate, selected: LocalDate, events: List<Entry>, fit: Boolean, showTime: Boolean,
             select: (LocalDate) -> Unit, edit: (Entry) -> Unit, shift: (Long) -> Unit) {
    val days = List(7) { first.plusDays(it.toLong()) }
    val colors = MaterialTheme.colorScheme
    val byDay = events.groupBy { LocalDate.parse(it.day) }
    val scroll = rememberScrollState(with(LocalDensity.current) { (hour * 7).roundToPx() })
    var detail by remember { mutableStateOf<LocalDate?>(null) }
    val now by produceState(LocalDateTime.now()) {
        while (true) {
            value = LocalDateTime.now()
            delay(60000L - System.currentTimeMillis() % 60000L)
        }
    }
    fun open(date: LocalDate) {
        select(date)
        detail = date
    }
    detail?.let { date ->
        AlertDialog({ detail = null }, title = { Text(date.toString()) }, text = {
            LazyColumn(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                val rows = byDay[date].orEmpty()
                if (rows.isEmpty()) item { Text("No events") }
                items(rows) { e ->
                    Surface(onClick = { detail = null; edit(e) }, color = eventColor(e),
                        shape = MaterialTheme.shapes.small) {
                        Column(Modifier.fillMaxWidth().padding(10.dp)) {
                            Text(if (e.start.isEmpty()) "All day" else "${e.start} – ${e.end}",
                                style = MaterialTheme.typography.labelLarge)
                            Text(e.title)
                            if (e.body.isNotBlank()) Text(e.body, style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }
        }, confirmButton = {
            TextButton({ detail = null; edit(Entry(kind = "event", day = date.toString())) }) { Text("Add event") }
        }, dismissButton = { TextButton({ detail = null }) { Text("Close") } })
    }
    Column(Modifier.fillMaxSize().pointerInput(first) {
        var dx = 0f
        detectHorizontalDragGestures(onDragStart = { dx = 0f }, onDragEnd = {
            if (kotlin.math.abs(dx) >= 48.dp.toPx()) shift(if (dx < 0) 1L else -1L)
        }) { change, delta -> change.consume(); dx += delta }
    }) {
        Row(Modifier.fillMaxWidth().padding(start = gutter)) {
            days.forEach { date ->
                Column(Modifier.weight(1f).heightIn(min = 48.dp).semantics {
                    contentDescription = date.format(java.time.format.DateTimeFormatter.ofPattern("EEEE, MMMM d, yyyy", java.util.Locale.ENGLISH))
                    this.selected = selected == date
                }.clickable { open(date) }, horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(date.dayOfWeek.name.take(3), fontSize = 10.sp, lineHeight = 14.sp, maxLines = 1)
                    Box(Modifier.size(28.dp).background(when (date) {
                        selected -> colors.primary
                        now.toLocalDate() -> colors.secondaryContainer
                        else -> Color.Transparent
                    }, CircleShape), contentAlignment = Alignment.Center) {
                        Text(date.dayOfMonth.toString(), color = if (selected == date) colors.onPrimary else colors.onSurface, fontSize = 14.sp)
                    }
                }
            }
        }
        if (events.any { it.start.isEmpty() }) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("All", Modifier.width(gutter), fontSize = 10.sp)
                days.forEach { date ->
                    val all = byDay[date].orEmpty().filter { it.start.isEmpty() }
                    val modifier = Modifier.weight(1f).height(30.dp)
                    when (all.size) {
                        0 -> Box(modifier.clickable { select(date); edit(Entry(kind = "event", day = date.toString())) })
                        1 -> EventChip(all.first(), modifier, false, edit)
                        else -> Box(modifier.background(eventColor(all.first())).clickable { open(date) },
                            contentAlignment = Alignment.Center) { Text("${all.size}", fontSize = 12.sp) }
                    }
                }
            }
        }
        HorizontalDivider()
        val viewport = Modifier.weight(1f).fillMaxWidth()
        Column(if (fit) viewport else viewport.verticalScroll(scroll)) {
            BoxWithConstraints(if (fit) Modifier.fillMaxSize() else Modifier.fillMaxWidth().height(hour * 24)) {
                val height = maxHeight
                val width = (maxWidth - gutter) / 7
                fun y(minute: Int) = height * dayFraction(minute, fit)
                val labelHeight = with(LocalDensity.current) { 12.sp.toDp() }
                var lastLabel = (-100).dp
                for (h in 0..24) {
                    if (fit && (h in 1..5 || h == 23)) continue
                    val top = y(h * 60)
                    HorizontalDivider(Modifier.offset(y = top).padding(start = gutter), thickness = 0.5.dp)
                    val labelTop = (top - labelHeight / 2).coerceIn(0.dp, maxOf(0.dp, height - labelHeight))
                    if (labelTop >= lastLabel + labelHeight && (!fit || h == 24 || labelTop <= height - labelHeight * 2)) {
                        Text(h.toString().padStart(2, '0'), Modifier.offset(y = labelTop),
                            fontSize = 10.sp, lineHeight = 12.sp, color = colors.onSurfaceVariant)
                        lastLabel = labelTop
                    }
                }
                days.forEachIndexed { index, date ->
                    val rows = byDay[date].orEmpty()
                    val today = date == now.toLocalDate()
                    val bg = when {
                        today -> colors.primary.copy(alpha = 0.10f)
                        index >= 5 -> colors.onSurface.copy(alpha = 0.04f)
                        else -> Color.Transparent
                    }
                    Box(Modifier.offset(x = gutter + width * index).width(width).fillMaxHeight().clipToBounds()
                        .background(bg).pointerInput(date, fit) {
                            detectTapGestures { point ->
                                select(date)
                                edit(slot(date, halfHourAt(point.y / size.height, fit)))
                            }
                        }) {
                        VerticalDivider(thickness = 0.5.dp)
                        remember(rows) { layoutDay(rows) }.forEach { block ->
                            val lane = width / block.count
                            val top = y(block.top)
                            val size = maxOf(6.dp, y(block.bottom) - top)
                            EventChip(block.event, Modifier.offset(x = lane * block.lane, y = minOf(top, height - size))
                                .width(lane).height(size), size >= 36.dp, edit)
                        }
                        if (today && showTime) {
                            HorizontalDivider(Modifier.offset { IntOffset(0, y(now.hour * 60 + now.minute).roundToPx()) },
                                thickness = 2.dp, color = Color(0xFFE84242))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun eventColor(e: Entry) =
    if (e.color == 0) MaterialTheme.colorScheme.secondaryContainer else tint(e.color)

@Composable
private fun EventChip(e: Entry, modifier: Modifier, showStart: Boolean, edit: (Entry) -> Unit) {
    Column(modifier.padding(0.5.dp).background(eventColor(e), RoundedCornerShape(3.dp))
        .clickable { edit(e) }.clipToBounds().padding(horizontal = 2.dp)) {
        Text(e.title, fontSize = 11.sp, lineHeight = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (showStart) Text(e.start, fontSize = 10.sp, lineHeight = 12.sp, maxLines = 1)
    }
}

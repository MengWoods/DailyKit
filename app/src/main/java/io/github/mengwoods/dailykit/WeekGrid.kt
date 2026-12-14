package io.github.mengwoods.dailykit

import androidx.compose.foundation.*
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
            Box(Modifier.weight(1f).height(44.dp).clickable { choose(i) }
                .semantics { contentDescription = shade.name; selected = i == index },
                contentAlignment = Alignment.Center) {
                Box(Modifier.size(34.dp).background(tint(i), CircleShape)
                    .border(if (index == i) 2.dp else 1.dp,
                        if (index == i) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                        CircleShape), contentAlignment = Alignment.Center) {
                    if (index == i) Icon(Icons.Default.Check, null, Modifier.size(18.dp))
                }
            }
        }
    }
}

private val gutter = 36.dp
private val hour = 72.dp

@Composable
fun WeekGrid(first: LocalDate, selected: LocalDate, events: List<Entry>,
             select: (LocalDate) -> Unit, edit: (Entry) -> Unit) {
    val days = List(7) { first.plusDays(it.toLong()) }
    val colors = MaterialTheme.colorScheme
    val byDay = events.groupBy { LocalDate.parse(it.day) }
    val scroll = rememberScrollState(with(LocalDensity.current) { (hour * 7).roundToPx() })
    Row(Modifier.fillMaxWidth().padding(start = gutter)) {
        days.forEach { date ->
            val active = selected == date
            Column(Modifier.weight(1f).clickable { select(date) }, horizontalAlignment = Alignment.CenterHorizontally) {
                Text(date.dayOfWeek.name.take(3), fontSize = 10.sp, maxLines = 1)
                Box(Modifier.size(30.dp).background(when {
                    active -> colors.primary
                    date == LocalDate.now() -> colors.secondaryContainer
                    else -> Color.Transparent
                }, CircleShape), contentAlignment = Alignment.Center) {
                    Text(date.dayOfMonth.toString(), color = if (active) colors.onPrimary else colors.onSurface, fontSize = 14.sp)
                }
            }
        }
    }
    Row(Modifier.heightIn(max = 84.dp).verticalScroll(rememberScrollState()).height(IntrinsicSize.Min)) {
        Text("All\nday", Modifier.width(gutter), fontSize = 11.sp, lineHeight = 14.sp)
        days.forEach { date ->
            Column(Modifier.weight(1f).fillMaxHeight().heightIn(min = 34.dp)
                .border(0.5.dp, colors.outlineVariant).clickable {
                    select(date)
                    edit(Entry(kind = "event", day = date.toString()))
                }) {
                byDay[date].orEmpty().filter { it.start.isEmpty() }.forEach { e ->
                    EventChip(e, Modifier.fillMaxWidth().height(34.dp), edit)
                }
            }
        }
    }
    HorizontalDivider()
    Column(Modifier.verticalScroll(scroll)) {
        Row {
            Column(Modifier.width(gutter)) {
                repeat(24) { h ->
                    Text(h.toString().padStart(2, '0') + ":00", Modifier.height(hour),
                        fontSize = 10.sp, maxLines = 1, color = colors.onSurfaceVariant)
                }
            }
            days.forEach { date ->
                val rows = byDay[date].orEmpty()
                BoxWithConstraints(Modifier.weight(1f).height(hour * 24)
                    .background(if (date == LocalDate.now()) colors.primary.copy(alpha = 0.06f) else Color.Transparent)
                    .pointerInput(date) {
                        detectTapGestures { point ->
                            select(date)
                            edit(slot(date, (point.y / size.height * 48).toInt()))
                        }
                    }) {
                    val width = maxWidth
                    Column {
                        repeat(24) {
                            Box(Modifier.fillMaxWidth().height(hour).border(0.5.dp, colors.outlineVariant))
                        }
                    }
                    remember(rows) { layoutDay(rows) }.forEach { block ->
                        val laneWidth = width / block.count
                        EventChip(block.event, Modifier.offset(x = laneWidth * block.lane, y = hour * block.top / 60)
                            .width(laneWidth).height(hour * (block.bottom - block.top) / 60), edit)
                    }
                }
            }
        }
        Spacer(Modifier.height(96.dp))
    }
}

@Composable
private fun EventChip(e: Entry, modifier: Modifier, edit: (Entry) -> Unit) {
    val color = if (e.color == 0) MaterialTheme.colorScheme.secondaryContainer else tint(e.color)
    Column(modifier.padding(0.5.dp).background(color, RoundedCornerShape(4.dp))
        .clickable { edit(e) }.padding(2.dp)) {
        Text(e.title, fontSize = 11.sp, lineHeight = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
        if (e.start.isNotEmpty()) Text(e.start, fontSize = 10.sp, lineHeight = 12.sp, maxLines = 1)
    }
}

package io.github.mengwoods.dailykit

import java.time.LocalDate
import java.time.LocalTime

fun slot(date: LocalDate, halfHour: Int): Entry {
    val start = halfHour.coerceIn(0, 47) * 30
    fun clock(minute: Int) = LocalTime.ofSecondOfDay(minute * 60L).toString()
    return Entry(kind = "event", day = date.toString(), start = clock(start), end = clock(minOf(start + 60, 1439)))
}

data class Block(val event: Entry, val top: Int, val bottom: Int, val lane: Int, val count: Int)

// Group intersecting intervals, sharing a lane again as soon as its last event ends.
fun layoutDay(events: List<Entry>): List<Block> {
    val result = mutableListOf<Block>()
    val group = mutableListOf<Block>()
    val ends = mutableListOf<Int>()
    fun finish() {
        result.addAll(group.map { it.copy(count = ends.size) })
        group.clear()
        ends.clear()
    }
    for (event in events.filter { it.start.isNotEmpty() }.sortedBy { it.start }) {
        val top = LocalTime.parse(event.start).toSecondOfDay() / 60
        val bottom = maxOf(top + 18, LocalTime.parse(event.end).toSecondOfDay() / 60)
        if (ends.all { it <= top }) finish()
        val free = ends.indexOfFirst { it <= top }
        val lane = if (free < 0) ends.size else free
        if (free < 0) ends.add(bottom) else ends[lane] = bottom
        group.add(Block(event, top, bottom, lane, 1))
    }
    finish()
    return result
}

// Day boundaries in minutes and the corresponding percentage of the viewport.
private val stops = intArrayOf(0, 360, 480, 1080, 1320, 1440)
private val heights = intArrayOf(0, 8, 18, 76, 96, 100)

fun dayFraction(minute: Int, fit: Boolean): Float {
    val m = minute.coerceIn(0, 1440)
    if (!fit) return m / 1440f
    val i = stops.indexOfFirst { it >= m }.coerceAtLeast(1)
    val part = (m - stops[i - 1]).toFloat() / (stops[i] - stops[i - 1])
    return (heights[i - 1] + part * (heights[i] - heights[i - 1])) / 100f
}

fun halfHourAt(fraction: Float, fit: Boolean): Int =
    (47 downTo 0).firstOrNull { dayFraction(it * 30, fit) <= fraction } ?: 0

package io.github.mengwoods.dailykit

import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test

class ScheduleTest {
    private val date = LocalDate.parse("2026-12-14")

    @Test fun tapUsesSelectedDateAndHalfHour() {
        val event = slot(date, 17)
        assertEquals("2026-12-14", event.day)
        assertEquals("08:30", event.start)
        assertEquals("09:30", event.end)
        assertEquals("23:59", slot(date, 47).end)
    }

    @Test fun simultaneousEventsShareWidthAndAdjacentEventsReuseLanes() {
        val events = listOf(slot(date, 20), slot(date, 16), slot(date, 17), slot(date, 18),
            Entry(kind = "event", day = date.toString()))
        val blocks = layoutDay(events)
        assertEquals(listOf(2, 2, 2, 1), blocks.map { it.count })
        assertEquals(listOf(0, 1, 0, 0), blocks.map { it.lane })
        assertEquals(480, blocks.first().top)
        assertEquals(540, blocks.first().bottom)
    }

    @Test fun colorsAndPinsSurviveBackupAndLegacyRecordsUseDefault() {
        val rows = listOf(Entry(kind = "list", color = 3, flag = true),
            Entry(kind = "note", color = 1), slot(date, 3).copy(color = 6))
        val json = backup(rows)
        assertEquals(rows, restore(json))
        val legacy = org.json.JSONObject(json)
        val entries = legacy.getJSONArray("entries")
        for (i in rows.indices) entries.getJSONObject(i).remove("color")
        assertEquals(rows.map { it.copy(color = 0) }, restore(legacy.toString()))
    }
}

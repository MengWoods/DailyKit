package io.github.mengwoods.dailykit

import java.time.LocalDate
import org.junit.Assert.*
import org.junit.Test

class DataTest {
    @Test fun weeksCrossYears() {
        val first = monday(LocalDate.parse("2027-01-03"))
        assertEquals("2026-12-28", first.toString())
        assertEquals("2027-01-24", first.plusDays(27).toString())
        assertEquals(first, monday(first))
    }
    @Test fun backupRoundTrip() {
        val list = Entry(kind = "list", title = "Food")
        val data = listOf(list, Entry(kind = "item", parent = list.id, flag = true, title = "牛奶"),
            Entry(kind = "event", day = "2028-02-29", start = "09:00", end = "10:00"),
            Entry(kind = "note", body = "a\nb", flag = true))
        assertEquals(data, restore(backup(data)))
    }
    @Test fun rejectsBrokenData() {
        val note = Entry(kind = "note")
        for (data in listOf(listOf(note, note), listOf(Entry(kind = "item")),
            listOf(Entry(kind = "event", day = "2027-02-29")),
            listOf(Entry(kind = "event", day = "2027-02-28", start = "19:00", end = "18:00")))) {
            assertThrows(RuntimeException::class.java) { restore(backup(data)) }
        }
    }
}

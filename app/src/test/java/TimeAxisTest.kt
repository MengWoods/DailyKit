package io.github.mengwoods.dailykit

import org.junit.Assert.*
import org.junit.Test

class TimeAxisTest {
    @Test fun fitsEntireDayAtExpectedBoundaries() {
        val expected = mapOf(0 to 0f, 6 to .08f, 8 to .18f, 18 to .76f, 22 to .96f, 24 to 1f)
        expected.forEach { (hour, position) ->
            assertEquals(position, dayFraction(hour * 60, true), .00001f)
            assertEquals(hour / 24f, dayFraction(hour * 60, false), .00001f)
        }
    }

    @Test fun minutePositionsAndTapsAgreeInBothModes() {
        for (fit in listOf(false, true)) {
            for (minute in 0 until 1440) {
                val y = dayFraction(minute, fit)
                assertTrue(y < dayFraction(minute + 1, fit))
                assertEquals(minute / 30, halfHourAt(y, fit))
            }
            assertEquals(47, halfHourAt(1f, fit))
        }
    }

    @Test fun spanningEventsUseBothScales() {
        val morning = dayFraction(540, true) - dayFraction(300, true)
        assertEquals(.08f / 6 + .10f + .058f, morning, .00001f)
        val evening = dayFraction(1380, true) - dayFraction(1260, true)
        assertEquals(.07f, evening, .00001f)
    }
}

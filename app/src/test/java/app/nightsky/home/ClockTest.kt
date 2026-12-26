package app.nightsky.home

import org.junit.Assert.assertEquals
import org.junit.Test

class ClockTest {
    @Test fun clockHasFourDigitsAndAColon() {
        val rows = clockRows("02:56")
        // Four digits of 5, one colon of 1, four gaps.
        assertEquals(List(7) { 25 }, rows.map { it.length })
        assertEquals(listOf(2, 4), rows.indices.filter { rows[it][12] == '1' })
    }
}

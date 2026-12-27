package app.nightsky.home

import org.junit.Assert.assertEquals
import org.junit.Test

class ClockTest {
    @Test fun wordsFollowTheNearestFiveMinutes() {
        val said = listOf(10 to 0, 10 to 2, 10 to 3, 10 to 15, 10 to 30, 10 to 33, 10 to 45, 11 to 58, 23 to 40, 0 to 27, 12 to 57)
            .map { (h, m) -> ClockWords.say(h, m) }
        assertEquals(
            listOf(
                "It's ten o'clock", "It's ten o'clock", "It's five past ten", "It's quarter past ten", "It's half past ten",
                "It's twenty-five to eleven", "It's quarter to eleven", "It's twelve o'clock", "It's twenty to twelve",
                "It's twenty-five past twelve", "It's five to one",
            ),
            said,
        )
    }

    @Test fun clockHasFourDigitsAndAColon() {
        val rows = clockRows("02:56")
        // Four digits of 5, one colon of 1, four gaps.
        assertEquals(List(7) { 25 }, rows.map { it.length })
        assertEquals(listOf(2, 4), rows.indices.filter { rows[it][12] == '1' })
    }
}

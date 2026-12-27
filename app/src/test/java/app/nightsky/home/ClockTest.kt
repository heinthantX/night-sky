package app.nightsky.home

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ClockTest {
    @Test fun wordsSayTheExactMinute() {
        val said = listOf(1 to 9, 10 to 0, 10 to 1, 10 to 15, 10 to 20, 10 to 30, 10 to 31, 10 to 45, 11 to 59, 23 to 40, 0 to 27, 12 to 55)
            .map { (h, m) -> ClockWords.say(h, m).replace('\n', ' ') }
        assertEquals(
            listOf(
                "It's nine minutes past one", "It's ten o'clock", "It's one minute past ten", "It's quarter past ten", "It's twenty past ten",
                "It's half past ten", "It's twenty-nine minutes to eleven", "It's quarter to eleven", "It's one minute to twelve",
                "It's twenty to twelve", "It's twenty-seven minutes past twelve", "It's five to one",
            ),
            said,
        )
    }

    @Test fun everyMinuteHasItsOwnWordsOnTwoShortLines() {
        val all = (0 until 12 * 60).map { ClockWords.say(it / 60, it % 60) }
        assertEquals(all.size, all.toSet().size)
        assertEquals(all, (12 * 60 until 24 * 60).map { ClockWords.say(it / 60, it % 60) })
        all.forEach { said -> assertEquals(said, 2, said.lines().size); assertTrue(said, said.lines().all { it.length <= 21 }) }
    }

    @Test fun clockHasFourDigitsAndAColon() {
        val rows = clockRows("02:56")
        // Four digits of 5, one colon of 1, four gaps.
        assertEquals(List(7) { 25 }, rows.map { it.length })
        assertEquals(listOf(2, 4), rows.indices.filter { rows[it][12] == '1' })
    }
}

package app.nightsky.home

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ShortTimeTest {
    @Test fun theUsersTimeIsNeverLost() {
        assertEquals(60_000, ShortTime.save(null, 60_000))
        // Tapped again before it was brought back: what is on the phone now is ours, not the user's.
        assertEquals(60_000, ShortTime.save(60_000, ShortTime.MS))
        assertEquals(60_000, ShortTime.restore(60_000, ShortTime.MS))
    }

    @Test fun aTimeTheUserChoseMeanwhileStays() = assertNull(ShortTime.restore(60_000, 30_000))
    @Test fun nothingToDoWhenItIsAlreadyShortest() { assertNull(ShortTime.save(null, ShortTime.MS)); assertNull(ShortTime.restore(null, ShortTime.MS)) }
}

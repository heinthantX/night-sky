package app.nightsky.quiet

import app.nightsky.core.NotifyMode
import org.junit.Assert.assertEquals
import org.junit.Test

class SorterTest {
    private val chat = Incoming("chat", "msg", clearable = true, media = false, summary = false, alreadySilent = false)
    private fun act(n: Incoming, m: NotifyMode) = Sorter.act(n, m, setOf("dialer"))

    @Test fun eachChoice() = assertEquals(
        listOf(Action.LEAVE, Action.LEAVE, Action.REPOST_SILENT, Action.KEEP_FOR_DIGEST, Action.KEEP_IN_APP, Action.REMOVE),
        NotifyMode.entries.map { act(chat, it) },
    )

    @Test fun callsAlarmsMediaAndRunningTasksAreNeverTouched() {
        listOf(
            chat.copy(category = "call"), chat.copy(category = "alarm"), chat.copy(category = "navigation"),
            chat.copy(media = true), chat.copy(clearable = false), chat.copy(pkg = "dialer"),
        ).forEach { assertEquals(Action.LEAVE, act(it, NotifyMode.BLOCK)) }
    }

    @Test fun alreadySilentStaysAsItIs() = assertEquals(Action.LEAVE, act(chat.copy(alreadySilent = true), NotifyMode.SILENT))

    @Test fun groupSummaryIsNotKeptTwice() = assertEquals(Action.REMOVE, act(chat.copy(summary = true), NotifyMode.IN_APP))
}

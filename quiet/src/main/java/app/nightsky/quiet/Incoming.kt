package app.nightsky.quiet

import app.nightsky.core.NotifyMode

/** The facts about one notification that decide its fate; plain data, so the rules can be tested. */
data class Incoming(
    val pkg: String,
    val category: String?,
    val clearable: Boolean,
    val media: Boolean,
    val summary: Boolean,
    val alreadySilent: Boolean,
)

enum class Action { LEAVE, REPOST_SILENT, KEEP_FOR_DIGEST, KEEP_IN_APP, REMOVE }

object Sorter {
    /** Losing one of these could make the user miss a call, an alarm or a running task. */
    private val untouchable = setOf("call", "missed_call", "alarm", "transport", "navigation", "sys", "service", "stopwatch", "location_sharing")

    fun touches(n: Incoming, protected: Set<String>) =
        n.pkg !in protected && n.clearable && !n.media && n.category !in untouchable

    fun act(n: Incoming, mode: NotifyMode, protected: Set<String>): Action = when {
        !touches(n, protected) -> Action.LEAVE
        mode == NotifyMode.ALWAYS || mode == NotifyMode.RING -> Action.LEAVE
        mode == NotifyMode.SILENT && n.alreadySilent -> Action.LEAVE
        // The summary only repeats its children, which are handled one by one.
        n.summary || mode == NotifyMode.BLOCK -> Action.REMOVE
        mode == NotifyMode.SILENT -> Action.REPOST_SILENT
        mode == NotifyMode.DIGEST -> Action.KEEP_FOR_DIGEST
        else -> Action.KEEP_IN_APP
    }
}

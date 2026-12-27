package app.nightsky.core

/**
 * Tells a new app from one that was removed and installed again. Without this, deleting a sleeping app
 * and getting it back would be a way around its pause.
 */
object NewApps {
    private const val NEW_FOR_MS = 7 * 24 * 3_600_000L

    /** What is seen after a look at the phone. The first look only remembers: those apps were there before. */
    class Look(val seen: Map<String, Long>, val fresh: Set<String>)

    fun look(seen: Map<String, Long>, installed: Map<String, Long>, before: Set<String> = emptySet()): Look {
        val unknown = installed - seen.keys
        // An app that ever paused was here before, also when it is not on the phone at the first look.
        val old = before.filter { it !in seen && it !in unknown }.associateWith { 0L }
        return Look(seen + unknown + old, if (seen.isEmpty()) emptySet() else unknown.keys - before)
    }

    /** New means: installed for the first time ever, less than a week ago, after the user had set the app up. */
    fun isNew(firstSeen: Long?, installedAt: Long, startedAt: Long, now: Long) =
        firstSeen == installedAt && startedAt > 0 && installedAt > startedAt && now - installedAt < NEW_FOR_MS
}

package app.nightsky.core

/** One page of the full theme's home screen. Apps keep the user's order. */
data class HomePage(val id: String, val name: String, val apps: List<String>)

/** Where a lock screen shortcut goes: an app, or a page of the home screen. */
data class Link(val kind: Kind, val value: String) {
    enum class Kind { APP, PAGE }

    fun encode() = "${kind.name}:$value"

    companion object {
        fun decode(text: String): Link? {
            val kind = Kind.entries.firstOrNull { it.name == text.substringBefore(':') } ?: return null
            return text.substringAfter(':', "").takeIf { it.isNotEmpty() }?.let { Link(kind, it) }
        }
    }
}

object HomePages {
    const val MAX_PAGES = 6
    const val MAX_APPS = 8
    const val MAX_LINKS = 4

    fun encode(pages: List<HomePage>) = pages.joinToString("\n") { p ->
        listOf(p.id, p.name.replace('|', ' ').replace('\n', ' '), p.apps.joinToString(",")).joinToString("|")
    }

    fun decode(text: String): List<HomePage> = text.lines().mapNotNull { line ->
        val f = line.split('|')
        if (f.size != 3 || f[0].isEmpty()) null else HomePage(f[0], f[1], f[2].split(',').filter { it.isNotEmpty() })
    }

    /** The first guess: a few basics, the messaging apps, and tools. Only installed apps are used, each once. */
    fun defaults(names: Triple<String, String, String>, basics: List<String?>, installed: List<String>, tools: Set<String>): List<HomePage> {
        val main = basics.filterNotNull().filter { it in installed }.distinct().take(4)
        val chat = installed.filter { Sleepy.isMessaging(it) && it !in main }.take(MAX_APPS)
        val rest = installed.filter { it in tools && it !in main && it !in chat }.take(MAX_APPS)
        return listOf(
            HomePage("home", names.first, main), HomePage("messages", names.second, chat), HomePage("tools", names.third, rest),
        ).filter { it.id == "home" || it.apps.isNotEmpty() }
    }

    fun toggle(page: HomePage, pkg: String) = page.copy(
        apps = if (pkg in page.apps) page.apps - pkg else if (page.apps.size < MAX_APPS) page.apps + pkg else page.apps,
    )

    fun <T> move(list: List<T>, from: Int, to: Int): List<T> =
        if (from !in list.indices || to !in list.indices) list else list.toMutableList().apply { add(to, removeAt(from)) }

    /** Where a row lands when it is dragged [dy] from its place: it passes a neighbour once it is over half of it. */
    fun dropIndex(heights: List<Int>, from: Int, dy: Float): Int {
        val step = if (dy > 0) 1 else -1
        var to = from
        var left = kotlin.math.abs(dy)
        while (to + step in heights.indices && left > heights[to + step] / 2f) {
            to += step
            left -= heights[to]
        }
        return to
    }

    /** What the lock screen shows: the user's own list, or the first pages until there is one. */
    fun shortcuts(own: List<Link>?, pages: List<HomePage>) =
        alive(own ?: pages.take(MAX_LINKS).map { Link(Link.Kind.PAGE, it.id) }, pages)

    /** Shortcuts to a page that no longer exists are dropped. */
    fun alive(links: List<Link>, pages: List<HomePage>) =
        links.filter { l -> l.kind == Link.Kind.APP || pages.any { it.id == l.value } }
}

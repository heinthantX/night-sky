package app.nightsky.core

import java.net.URLDecoder
import java.net.URLEncoder

/** One page of the full theme's home screen. [apps] keeps the user's order; see [Link.entry] for what one can be. */
data class HomePage(val id: String, val name: String, val apps: List<String>)

/** A widget on a home page: Android's id for it, and its place and size on the page's grid. */
data class PageSlot(val id: Int, val x: Int, val y: Int, val w: Int, val h: Int) {
    val bottom get() = y + h
    fun hits(o: PageSlot) = id != o.id && x < o.x + o.w && o.x < x + w && y < o.bottom && o.y < bottom

    companion object {
        const val COLUMNS = 4
        const val MAX_ROWS = 6
        const val MAX_ON_PAGE = 8
        /** Heights in dp were saved up to version 1.3; one row of the grid is about this tall. */
        private const val OLD_ROW = 93

        fun encode(slots: List<PageSlot>) = slots.joinToString(",") { "${it.id}:${it.x}:${it.y}:${it.w}:${it.h}" }

        /** Also reads "id:height" of version 1.3: full-width rows in the same order. */
        fun decode(text: String): List<PageSlot> = text.split(',').fold(emptyList<PageSlot>()) { done, part ->
            val f = part.split(':').map { it.toIntOrNull() ?: return@fold done }
            val slot = when (f.size) {
                2 -> PageSlot(f[0], 0, done.maxOfOrNull { it.bottom } ?: 0, COLUMNS, Grid.rows(f[1], OLD_ROW))
                5 -> Grid.inside(PageSlot(f[0], f[1], f[2], f[3], f[4]))
                else -> return@fold done
            }
            if (done.any { it.id == slot.id }) done else done + slot
        }
    }
}

/** The four columns a page's widgets sit on. Rows are as many as needed. */
object Grid {
    /** Rows needed for a height, both in dp. */
    fun rows(height: Int, row: Int) = ((height + row / 2) / row.coerceAtLeast(1)).coerceIn(1, PageSlot.MAX_ROWS)

    /** Kept inside the four columns, whatever was asked. */
    fun inside(s: PageSlot): PageSlot {
        val w = s.w.coerceIn(1, PageSlot.COLUMNS)
        return s.copy(x = s.x.coerceIn(0, PageSlot.COLUMNS - w), y = s.y.coerceAtLeast(0), w = w, h = s.h.coerceIn(1, PageSlot.MAX_ROWS))
    }

    /** Puts [moved] exactly where it was dropped. Whatever it covers moves down, and empty rows close up. */
    fun drop(slots: List<PageSlot>, moved: PageSlot): List<PageSlot> {
        val m = inside(moved)
        val before = slots.firstOrNull { it.id == m.id }
        var others = slots.filter { it.id != m.id }.sortedWith(compareBy({ it.y }, { it.x }))
        // Moved down onto another one: that one takes the place that became free, so the two change places.
        if (before != null && m.y > before.y) others.filter { it.hits(m) }.forEach { s ->
            val rest = others.filter { it.id != s.id } + m
            val up = (0..s.y).map { s.copy(y = it) }.firstOrNull { at -> rest.none { it.hits(at) } } ?: return@forEach
            others = others.map { if (it.id == s.id) up else it }
        }
        val fixed = mutableListOf(m)
        others.sortedWith(compareBy({ it.y }, { it.x })).forEach { s ->
            var at = s
            while (true) at = at.copy(y = fixed.filter { it.hits(at) }.maxOfOrNull { it.bottom } ?: break)
            fixed += at
        }
        return close(fixed)
    }

    /** The first free place for a new widget, from the top. */
    fun add(slots: List<PageSlot>, id: Int, w: Int, h: Int): List<PageSlot> {
        val new = inside(PageSlot(id, 0, 0, w, h))
        val end = slots.maxOfOrNull { it.bottom } ?: 0
        for (y in 0..end) for (x in 0..PageSlot.COLUMNS - new.w) {
            val at = new.copy(x = x, y = y)
            if (slots.none { it.hits(at) }) return slots + at
        }
        return slots + new.copy(y = end)
    }

    fun remove(slots: List<PageSlot>, id: Int) = close(slots.filter { it.id != id })

    /** Rows without any widget would only be a hole in the page. */
    fun close(slots: List<PageSlot>): List<PageSlot> {
        val used = slots.flatMap { it.y until it.bottom }.toSortedSet().toList()
        return slots.map { it.copy(y = used.indexOf(it.y)) }.sortedWith(compareBy({ it.y }, { it.x }))
    }
}

/** Where a lock screen shortcut goes: an app, a page of the home screen, or one of an app's own shortcuts. */
data class Link(val kind: Kind, val value: String) {
    enum class Kind { APP, PAGE, SHORTCUT }

    fun encode() = "${kind.name}:$value"
    /** The app behind it, also for an app's own shortcut; null for a page. */
    val pkg: String? get() = if (kind == Kind.PAGE) null else value.substringBefore('/')
    val shortcutId: String? get() = if (kind == Kind.SHORTCUT) URLDecoder.decode(value.substringAfter('/'), "UTF-8") else null

    /** How it is written in a page or in the bottom row, where a plain package name has always meant the app. */
    val entry: String get() = if (kind == Kind.APP) value else encode()

    companion object {
        fun ofEntry(text: String): Link = decode(text) ?: Link(Kind.APP, text)

        fun decode(text: String): Link? {
            val kind = Kind.entries.firstOrNull { it.name == text.substringBefore(':') } ?: return null
            val value = text.substringAfter(':', "")
            if (value.isEmpty() || kind == Kind.SHORTCUT && (value.startsWith('/') || value.substringAfter('/', "").isEmpty())) return null
            return Link(kind, value)
        }

        /** An app names its shortcuts freely, so the name is escaped. */
        fun shortcut(pkg: String, id: String) = Link(Kind.SHORTCUT, "$pkg/" + URLEncoder.encode(id, "UTF-8"))

        /**
         * What Android must keep pinned after the links changed. It replaces an app's whole list each time,
         * so every touched app comes with all of its ids; an empty list frees the last one.
         */
        fun pins(before: List<Link>, after: List<Link>): Map<String, List<String>> =
            (before + after).filter { it.kind == Kind.SHORTCUT }.mapNotNull { it.pkg }.distinct()
                .associateWith { pkg -> after.filter { it.kind == Kind.SHORTCUT && it.pkg == pkg }.mapNotNull { it.shortcutId } }
    }
}

/** A place on the home screen that keeps apps and shortcuts: a page, or the bottom row. */
sealed interface Spot {
    data class Page(val id: String) : Spot
    data object Bottom : Spot
}

object HomePages {
    const val MAX_PAGES = 6
    const val MAX_APPS = 8
    const val MAX_LINKS = 4
    const val MAX_DOCK = 5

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

    /** Pins an app to the dock or takes it off; a full dock takes no more. */
    fun toggleDock(dock: List<String>, pkg: String) = if (pkg in dock) dock - pkg else if (dock.size < MAX_DOCK) dock + pkg else dock

    /** Every app shortcut in use anywhere; Android must keep all of them pinned, whichever place they are in. */
    fun shortcutsInUse(lock: List<Link>, dock: List<String>, pages: List<HomePage>) =
        (lock + (dock + pages.flatMap { it.apps }).map(Link::ofEntry)).filter { it.kind == Link.Kind.SHORTCUT }.distinct()

    /** The list once [entry] is let go at [index]: it is there once, and the others keep their order. */
    fun place(list: List<String>, entry: String, index: Int): List<String> =
        list.filter { it != entry }.let { l -> index.coerceIn(0, l.size).let { l.take(it) + entry + l.drop(it) } }

    fun fits(list: List<String>, entry: String, max: Int) = entry in list || list.size < max

    /** Which of [count] equal places along a line the finger is over; past the end is one more place. */
    fun placeAt(at: Float, start: Float, length: Float, count: Int): Int =
        if (count <= 0 || length <= 0f) 0 else kotlin.math.floor((at - start) / length * count).toInt().coerceIn(0, count)

    /**
     * The pages and the bottom row after something was dragged from [from] to [to]. No [from]: it is new here.
     * No [to]: it is taken off. A full place changes nothing. [here] tells what is still on the phone: only that
     * counts, or a removed app would hold a place nobody can see.
     */
    fun drop(pages: List<HomePage>, dock: List<String>, entry: String, from: Spot?, to: Spot?, index: Int, here: (String) -> Boolean): Pair<List<HomePage>, List<String>> {
        fun change(spot: Spot, max: Int, list: List<String>): List<String> = when (spot) {
            to -> list.filter(here).let { if (fits(it, entry, max)) place(it, entry, index) else return list }
            from -> list - entry
            else -> list
        }
        val target = when (to) {
            is Spot.Page -> pages.firstOrNull { it.id == to.id }?.let { fits(it.apps.filter(here), entry, MAX_APPS) } ?: false
            Spot.Bottom -> fits(dock.filter(here), entry, MAX_DOCK)
            null -> true
        }
        if (!target) return pages to dock
        return pages.map { it.copy(apps = change(Spot.Page(it.id), MAX_APPS, it.apps)) } to change(Spot.Bottom, MAX_DOCK, dock)
    }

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
        links.filter { l -> l.kind != Link.Kind.PAGE || pages.any { it.id == l.value } }
}

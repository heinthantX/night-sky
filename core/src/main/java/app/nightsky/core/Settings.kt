package app.nightsky.core

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Every user setting. [rev] goes up on each change, so widgets, wallpaper and screens can follow it. */
class Settings(private val kv: Kv) {
    private val _rev = MutableStateFlow(0L)
    val rev: StateFlow<Long> get() = _rev
    internal fun bump() { _rev.value++ }

    private fun int(key: String, default: Int) = kv.get(key)?.toIntOrNull() ?: default
    private fun set(key: String, value: Any) { kv.put(key to value.toString()); bump() }
    private inline fun <reified E : Enum<E>> enum(key: String, default: E) =
        kv.get(key)?.let { v -> enumValues<E>().firstOrNull { it.name == v } } ?: default

    /** False until the user has reviewed the allowed list and pressed Start. */
    var running: Boolean get() = kv.get("running") == "true"; set(v) = set("running", v)
    var firstPause: Int get() = int("first", 10); set(v) = set("first", v.coerceIn(0, Rules.MAX_WAIT))
    var stepPause: Int get() = int("step", 10); set(v) = set("step", v.coerceIn(0, Rules.MAX_WAIT))
    var minutesInside: Int get() = int("mins", 5); set(v) = set("mins", v.coerceIn(1, 240))
    /** Skips per day, or [Rules.UNLIMITED]. */
    var skipLimit: Int get() = int("skips", 2)
        set(v) = set("skips", if (v == Rules.UNLIMITED) v else v.coerceIn(0, Rules.MAX_SKIPS))

    fun extra(part: Part): Int = int("extra_${part.name}", 0)
    fun setExtra(part: Part, seconds: Int) = set("extra_${part.name}", seconds.coerceIn(0, Rules.MAX_WAIT))

    /** Keys of the photos and drawings the user added, oldest first. */
    val ownPictures: List<Picture> get() = kv.get("own_pictures").orEmpty().split(',').filter { it.isNotEmpty() }.map(::Picture)
    private fun known(key: String) = kv.get(key)?.let(::Picture)?.takeIf { it.scene != null || it in ownPictures }

    var picture: Picture get() = known("scene") ?: Picture(Scene.AURORA); set(v) = set("scene", v.key)
    /** A picture of its own for the lock screen; null shows the one of the home screen. */
    var lockPicture: Picture? get() = known("lock_scene"); set(v) { kv.put("lock_scene" to v?.key); bump() }

    fun addOwnPicture(p: Picture) {
        val ticked = kv.get("shuffle_scenes")?.let { it to (shufflePictures + p) }
        kv.put("own_pictures" to (ownPictures + p).distinct().joinToString(",") { it.key })
        if (ticked != null) shufflePictures = ticked.second else bump()
    }
    /** Where it was shown, the default comes back. */
    fun removeOwnPicture(p: Picture) { kv.put("own_pictures" to (ownPictures - p).joinToString(",") { it.key }); bump() }
    var shuffle: Shuffle get() = enum("shuffle", Shuffle.TURN_BACK); set(v) = set("shuffle", v.name)
    /** Wallpaper brightness, 10 to 100. */
    var glow: Int get() = int("glow", 80); set(v) = set("glow", v.coerceIn(10, 100))

    /** The wallpaper stays one still picture. The pause screen still breathes. */
    var stillWallpaper: Boolean get() = kv.get("still") == "true"; set(v) = set("still", v)
    /** The pictures a shuffle may choose; all of them until the user unticks one. */
    var shufflePictures: Set<Picture>
        get() = (Scene.entries.map(::Picture) + ownPictures).let { all ->
            kv.get("shuffle_scenes")?.split(',')?.let { keys -> all.filter { it.key in keys } } ?: all
        }.toSet()
        set(v) = set("shuffle_scenes", v.joinToString(",") { it.key })

    var clockFace: ClockFace get() = enum("clock_face", ClockFace.DOTS); set(v) = set("clock_face", v.name)
    /** The app list opens with the keyboard ready to search. */
    var searchFirst: Boolean get() = kv.get("search_first") == "true"; set(v) = set("search_first", v)

    /** All apps lists the newest installs first instead of A to Z. */
    var newestFirst: Boolean get() = kv.get("newest_first") == "true"; set(v) = set("newest_first", v)

    /** Which icons Night Sky shows: its own characters, a built-in style, or the package name of an icon pack. */
    var iconStyle: String get() = kv.get("icons") ?: "night"; set(v) = set("icons", v)

    /** null until the first review, so the app can offer its preselection once. */
    val allowedOrNull: Set<String>? get() = kv.get("allowed")?.split(',')?.filter { it.isNotEmpty() }?.toSet()
    var allowed: Set<String> get() = allowedOrNull.orEmpty(); set(v) = set("allowed", v.sorted().joinToString(","))

    /** Apps shown in the drawer of secondary apps; null until first set up. Being here does not wake an app. */
    val drawerOrNull: List<String>? get() = kv.get("drawer")?.split(',')?.filter { it.isNotEmpty() }
    /** In the user's own order. */
    var drawer: List<String> get() = drawerOrNull.orEmpty(); set(v) { kv.put("drawer_ordered" to "true", "drawer" to v.distinct().joinToString(",")); bump() }
    /** False for a list saved before 1.4, which was sorted by package name. */
    val drawerOrdered: Boolean get() = kv.get("drawer_ordered") == "true"

    // A drawer widget can have apps and a name of its own, by Android's id of the widget. 0 is the main drawer, behind the Drawer icon.
    /** null while the widget shows the apps of the main drawer. */
    fun ownDrawer(id: Int): List<String>? = if (id == 0) null else kv.get("drawer_of_$id")?.split(',')?.filter { it.isNotEmpty() }
    fun drawerOf(id: Int): List<String>? = ownDrawer(id) ?: drawerOrNull
    fun setDrawer(id: Int, apps: List<String>) { if (id == 0) drawer = apps else set("drawer_of_$id", apps.distinct().joinToString(",")) }
    /** The widget shows the apps of the main drawer again. */
    fun shareDrawer(id: Int) { kv.put("drawer_of_$id" to null); bump() }
    fun drawerName(id: Int): String = kv.get("drawer_name_$id").orEmpty()
    fun setDrawerName(id: Int, name: String) {
        val new = name.trim().take(MAX_DRAWER_NAME)
        if (id != 0 && new != drawerName(id)) { kv.put("drawer_name_$id" to new.ifEmpty { null }); bump() }
    }
    /** For a widget that was taken off the screen. */
    fun forgetDrawer(id: Int) {
        if (ownDrawer(id) == null && drawerName(id).isEmpty()) return
        kv.put("drawer_of_$id" to null, "drawer_name_$id" to null); bump()
    }

    /** Pages of the full theme's home screen; null until first set up. */
    val homePagesOrNull: List<HomePage>? get() = kv.get("home_pages")?.let(HomePages::decode)
    var homePages: List<HomePage> get() = homePagesOrNull.orEmpty(); set(v) = set("home_pages", HomePages.encode(v))
    /** Apps at the bottom of every home page, in the user's order; null until first set up. */
    val dockOrNull: List<String>? get() = kv.get("dock")?.split(',')?.filter { it.isNotEmpty() }
    var dock: List<String> get() = dockOrNull.orEmpty(); set(v) = set("dock", v.distinct().take(HomePages.MAX_DOCK).joinToString(","))
    /** The tip about the old launcher shows on the home screen after switching the full theme on, until it is closed. */
    var swipeTip: Boolean get() = kv.get("swipe_tip") == "true"; set(v) = set("swipe_tip", v)
    /** Tapping an empty place of the home screen twice turns the screen off. */
    var doubleTapOff: Boolean get() = kv.get("double_off") == "true"; set(v) = set("double_off", v)

    /** A newly installed app can be woken without the breath. */
    var newWakesFree: Boolean get() = kv.get("new_free") == "true"; set(v) = set("new_free", v)
    /** Apps installed from now on start awake. */
    var newStartsAwake: Boolean get() = kv.get("new_awake") == "true"; set(v) = set("new_awake", v)
    /** When each app was first seen on this phone, in time since 1970; an app that comes back keeps its first time. */
    var seenApps: Map<String, Long>
        get() = kv.get("seen_apps").orEmpty().split(';').mapNotNull { e -> e.substringAfter('=', "").toLongOrNull()?.let { e.substringBefore('=') to it } }.toMap()
        set(v) { kv.put("seen_apps" to v.entries.joinToString(";") { "${it.key}=${it.value}" }) }

    /** Shortcuts on the lock screen, off until the user turns them on. */
    var lockLinksOn: Boolean get() = kv.get("lock_on") == "true"; set(v) = set("lock_on", v)
    var lockLinks: List<Link> get() = HomePages.shortcuts(kv.get("lock_links")?.lines()?.mapNotNull(Link::decode), homePages)
        set(v) = set("lock_links", v.distinct().take(HomePages.MAX_LINKS).joinToString("\n") { it.encode() })

    /** Notification control is off until the user turns it on; off means every notification is left alone. */
    var manageNotifications: Boolean get() = kv.get("notify_on") == "true"; set(v) = set("notify_on", v)
    /** The user's own choice for an app, or null when it follows the default for its kind. */
    fun notifyChoice(pkg: String): NotifyMode? = kv.get("notify_$pkg")?.let { v -> NotifyMode.entries.firstOrNull { it.name == v } }
    fun setNotify(pkg: String, mode: NotifyMode?) { kv.put("notify_$pkg" to mode?.name); bump() }
    /** Messaging apps always reach the user, sleeping apps wait for the digest or are silent, the rest is untouched. */
    fun notifyMode(pkg: String, isAsleep: Boolean): NotifyMode = usable(
        notifyChoice(pkg) ?: when {
            Sleepy.isMessaging(pkg) -> NotifyMode.ALWAYS
            isAsleep -> if (digestAsleep) NotifyMode.DIGEST else NotifyMode.SILENT
            else -> NotifyMode.RING
        },
    )
    /** Without any time a digest would never come, so its apps are only silent. */
    fun usable(mode: NotifyMode) = if (mode == NotifyMode.DIGEST && digestTimes.isEmpty()) NotifyMode.SILENT else mode

    /** Sleeping apps without a choice of their own wait for the digest. */
    var digestAsleep: Boolean get() = kv.get("digest_asleep") != "false"; set(v) = set("digest_asleep", v)
    var digestTimes: List<DigestTime> get() = kv.get("digest_times")?.let(Digest::decode) ?: Digest.START
        set(v) = set("digest_times", Digest.encode(v.distinctBy { it.time }.sortedBy { it.time }.take(Digest.MAX_TIMES)))
    var quietTimes: List<QuietTime> get() = Quiet.decode(kv.get("quiet").orEmpty()); set(v) = set("quiet", Quiet.encode(v))

    fun shufflePicture(random: kotlin.random.Random = kotlin.random.Random.Default) {
        // With nothing else ticked the picture stays.
        shufflePictures.filter { it != picture }.randomOrNull(random)?.let { picture = it }
    }

    companion object { const val MAX_DRAWER_NAME = 24 }
}

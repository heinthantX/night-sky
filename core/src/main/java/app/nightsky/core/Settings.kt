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

    var scene: Scene get() = enum("scene", Scene.STARS); set(v) = set("scene", v.name)
    var shuffle: Shuffle get() = enum("shuffle", Shuffle.TURN_BACK); set(v) = set("shuffle", v.name)
    /** Wallpaper brightness, 10 to 100. */
    var glow: Int get() = int("glow", 50); set(v) = set("glow", v.coerceIn(10, 100))

    /** Which icons Night Sky shows: its own characters, a built-in style, or the package name of an icon pack. */
    var iconStyle: String get() = kv.get("icons") ?: "night"; set(v) = set("icons", v)

    /** null until the first review, so the app can offer its preselection once. */
    val allowedOrNull: Set<String>? get() = kv.get("allowed")?.split(',')?.filter { it.isNotEmpty() }?.toSet()
    var allowed: Set<String> get() = allowedOrNull.orEmpty(); set(v) = set("allowed", v.sorted().joinToString(","))

    /** Apps shown in the drawer of secondary apps; null until first set up. Being here does not wake an app. */
    val drawerOrNull: Set<String>? get() = kv.get("drawer")?.split(',')?.filter { it.isNotEmpty() }?.toSet()
    var drawer: Set<String> get() = drawerOrNull.orEmpty(); set(v) = set("drawer", v.sorted().joinToString(","))

    /** Pages of the full theme's home screen; null until first set up. */
    val homePagesOrNull: List<HomePage>? get() = kv.get("home_pages")?.let(HomePages::decode)
    var homePages: List<HomePage> get() = homePagesOrNull.orEmpty(); set(v) = set("home_pages", HomePages.encode(v))
    /** Shortcuts on the lock screen, off until the user turns them on. */
    var lockLinksOn: Boolean get() = kv.get("lock_on") == "true"; set(v) = set("lock_on", v)
    var lockLinks: List<Link> get() = HomePages.shortcuts(kv.get("lock_links")?.lines()?.mapNotNull(Link::decode), homePages)
        set(v) = set("lock_links", v.distinct().take(HomePages.MAX_LINKS).joinToString("\n") { it.encode() })

    /** Notification control is off until the user turns it on; off means every notification is left alone. */
    var manageNotifications: Boolean get() = kv.get("notify_on") == "true"; set(v) = set("notify_on", v)
    /** The user's own choice for an app, or null when it follows the default for its kind. */
    fun notifyChoice(pkg: String): NotifyMode? = kv.get("notify_$pkg")?.let { v -> NotifyMode.entries.firstOrNull { it.name == v } }
    fun setNotify(pkg: String, mode: NotifyMode?) { kv.put("notify_$pkg" to mode?.name); bump() }
    /** Messaging apps always reach the user, sleeping apps are silent, the rest is untouched. */
    fun notifyMode(pkg: String, isAsleep: Boolean): NotifyMode = notifyChoice(pkg) ?: when {
        Sleepy.isMessaging(pkg) -> NotifyMode.ALWAYS
        isAsleep -> NotifyMode.SILENT
        else -> NotifyMode.RING
    }
    var quietTimes: List<QuietTime> get() = Quiet.decode(kv.get("quiet").orEmpty()); set(v) = set("quiet", Quiet.encode(v))

    fun shuffleScene(random: kotlin.random.Random = kotlin.random.Random.Default) {
        scene = Scene.entries.filter { it != scene }.random(random)
    }
}

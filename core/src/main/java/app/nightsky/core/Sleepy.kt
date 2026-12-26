package app.nightsky.core

/** The first guess of which apps sleep. The user reviews it before Start; apps installed later always start asleep. */
object Sleepy {
    /** ApplicationInfo.category values: game 0, video 2, social 4, news 5. */
    private val categories = setOf(0, 2, 4, 5)

    private val known = setOf(
        "com.google.android.youtube", "com.facebook.katana", "com.facebook.lite", "com.instagram.android", "com.instagram.barcelona",
        "com.zhiliaoapp.musically", "com.ss.android.ugc.trill", "com.reddit.frontpage", "com.twitter.android", "com.snapchat.android",
        "com.pinterest", "com.netflix.mediaclient", "com.google.android.googlequicksearchbox", "com.google.android.play.games",
        "com.lazada.android", "com.shopee.th", "com.zzkko", "com.chess",
        "com.stremio.one", "com.mxtech.videoplayer.ad",
    )

    /** People must always be able to reach the user, whatever category the store gives these. */
    private val messaging = setOf(
        "com.google.android.apps.messaging", "com.whatsapp", "com.viber.voip", "jp.naver.line.android", "org.telegram.messenger",
        "com.facebook.orca", "com.discord", "com.Slack", "com.microsoft.teams", "com.skype.raider", "us.zoom.videomeetings",
        "com.google.android.apps.tachyon", "org.thoughtcrime.securesms", "com.google.android.gm",
    )

    fun isMessaging(pkg: String) = pkg in messaging

    fun byDefault(pkg: String, category: Int, isBrowser: Boolean): Boolean =
        pkg !in messaging && (pkg in known || isBrowser || category in categories)
}

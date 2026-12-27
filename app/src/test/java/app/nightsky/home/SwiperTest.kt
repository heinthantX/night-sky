package app.nightsky.home

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SwiperTest {
    private val homes = listOf("com.old.launcher", "app.nightsky", "com.android.settings")
    private fun swiper(recents: String?, mode: Int = 2) = FullTheme.swiperOf(recents, mode, homes, "app.nightsky")

    @Test fun `the launcher that draws the swipe is named`() = assertEquals("com.old.launcher", swiper("com.old.launcher/com.quickstep.Recents"))

    @Test fun `nothing to say with buttons, without a launcher behind the swipe, or when it is Night Sky`() {
        assertNull(swiper("com.old.launcher/com.quickstep.Recents", mode = 0))
        assertNull(swiper(null))
        assertNull(swiper(""))
        assertNull(swiper("com.android.systemui/.Recents"))
        assertNull(swiper("app.nightsky/.Recents"))
    }
}

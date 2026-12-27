package app.nightsky.look

import app.nightsky.core.Mood
import app.nightsky.core.Picture
import app.nightsky.core.Scene
import java.io.File
import java.time.LocalTime
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SkyArtTest {
    @Test fun everyPictureHasItsFile() {
        val files = File("src/main/assets/sky").list()!!.toSet()
        assertEquals((Scene.entries.map(::Picture) + Picture("own_1")).map { SkyArt.file(it) + ".agsl" }.toSet() + "common.agsl" + "end.agsl", files)
    }

    @Test fun theTapIsMeasuredFromTheMiddle() {
        assertArrayEquals(floatArrayOf(0f, 0f, 1f), SkyArt.touch(Tap(.5f, .5f, 1f), .5f, 1f), 1e-6f)
        // The top right corner of a screen twice as high as wide.
        assertArrayEquals(floatArrayOf(.5f, 1f, 0f), SkyArt.touch(Tap(1f, 0f, 0f), .5f, 1f), 1e-6f)
        assertTrue(SkyArt.touch(null, .5f, 1f)[2] > 10f)
    }

    @Test fun brightnessClockAndMoods() {
        assertEquals(1f, SkyArt.gain(100), 0f); assertTrue(SkyArt.gain(50) > .75f); assertTrue(SkyArt.gain(10) < .5f)
        assertEquals(.5f, SkyArt.hour(LocalTime.NOON), 0f)
        assertEquals(listOf(1f, -.9f, 0f), SkyArt.moods(listOf(Mood.CALM, Mood.HEAVY)).take(3))
        assertEquals(12, SkyArt.moods(List(20) { Mood.SOSO }).size)
    }

    @Test fun aSlowPhoneGetsFewerPointsThenFewerFrames() {
        val p = Pace()
        repeat(36) { p.took(10) }; assertEquals(.5f, p.scale, 0f)
        p.took(900); repeat(35) { p.took(5) }; assertEquals(.5f, p.scale, 0f)
        repeat(36) { p.took(40) }; assertEquals(.36f, p.scale, 0f); assertEquals(42L, p.frameMs)
        repeat(36) { p.took(40) }; assertEquals(83L, p.frameMs)
        p.reset(); assertEquals(.5f, p.scale, 0f)
    }
}

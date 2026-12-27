package app.nightsky.look

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OwnPicturesTest {
    @Test fun thePictureNeverLeavesTheScreen() {
        // A wide photo on a tall screen: at zoom 1 it can only move sideways.
        assertEquals(Placing(1f, 1.5f, 0f), OwnPictures.hold(Placing(1f, 9f, 9f), 400f, 200f, 100f, 200f))
        assertEquals(Placing(1f, -1.5f, 0f), OwnPictures.hold(Placing(1f, -9f, -9f), 400f, 200f, 100f, 200f))
        // All of it visible: it stays in the middle. Smaller than that is not possible, nor larger than the limit.
        assertEquals(Placing(.25f, 0f, 0f), OwnPictures.hold(Placing(.01f, 1f, 1f), 400f, 200f, 100f, 200f))
        assertEquals(OwnPictures.MAX_ZOOM, OwnPictures.hold(Placing(99f), 400f, 200f, 100f, 200f).zoom, 0f)
    }

    @Test fun extremeDrawingsStillHaveASize() {
        assertEquals(2600 to 1300, OwnPictures.size(2f)); assertEquals(1300 to 2600, OwnPictures.size(.5f))
        assertEquals(2600 to 1, OwnPictures.size(1e6f)); assertEquals(1 to 2600, OwnPictures.size(1e-6f))
    }

    @Test fun aPlainEdgeGivesItsColour() {
        assertEquals(0xFF102030.toInt(), OwnPictures.plain(listOf(0xFF102030.toInt(), 0xFF152535.toInt())))
        assertEquals(null, OwnPictures.plain(listOf(0xFF102030.toInt(), 0xFF902030.toInt()))); assertEquals(null, OwnPictures.plain(emptyList()))
    }

    @Test fun onlyDarkLinesNeedALightGround() {
        assertTrue(OwnPictures.isDark(intArrayOf(0, 0, 0xFF000000.toInt())))
        assertFalse(OwnPictures.isDark(intArrayOf(0, 0, 0xFFFFFFFF.toInt())))
        assertFalse("an empty drawing", OwnPictures.isDark(intArrayOf(0, 0)))
    }
}

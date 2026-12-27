package app.nightsky.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class GridTest {
    @Test fun oldHeightsBecomeFullRowsInTheSameOrder() = assertEquals(
        listOf(PageSlot(7, 0, 0, 4, 2), PageSlot(9, 0, 2, 4, 3), PageSlot(4, 0, 5, 4, 1)), PageSlot.decode("7:160,9:300,x:1,7:200,4:10"),
    )

    @Test fun placesSurviveSavingAndStayInside() {
        val s = listOf(PageSlot(7, 0, 0, 2, 2), PageSlot(9, 2, 0, 2, 1))
        assertEquals(s, PageSlot.decode(PageSlot.encode(s) + ",1:2:3,broken")); assertEquals(emptyList<PageSlot>(), PageSlot.decode(""))
        assertEquals(PageSlot(3, 0, 0, 4, 6), PageSlot.decode("3:9:-2:9:99").single())
    }

    @Test fun aDroppedWidgetLandsAndTheOthersMoveDown() {
        val a = PageSlot(1, 0, 0, 2, 2); val b = PageSlot(2, 2, 0, 2, 2); val c = PageSlot(3, 0, 2, 4, 1)
        assertEquals(listOf(a.copy(x = 2), b.copy(y = 2), c.copy(y = 4)), Grid.drop(listOf(a, b, c), a.copy(x = 2)))
        assertEquals(listOf(c.copy(y = 0), a.copy(y = 1), b.copy(y = 1)), Grid.drop(listOf(a, b, c), c.copy(y = 0)))
    }

    @Test fun movedDownOntoAnotherOneTheyChangePlaces() {
        val a = PageSlot(1, 0, 0, 4, 2); val b = PageSlot(2, 0, 2, 4, 1)
        assertEquals(listOf(b.copy(y = 0), a.copy(y = 1)), Grid.drop(listOf(a, b), a.copy(y = 2)))
    }

    @Test fun aNewOneTakesTheFirstFreePlace() {
        val a = PageSlot(1, 0, 0, 2, 2)
        assertEquals(PageSlot(2, 2, 0, 2, 2), Grid.add(listOf(a), 2, 2, 2).last()); assertEquals(PageSlot(2, 0, 2, 3, 1), Grid.add(listOf(a), 2, 3, 1).last())
    }

    @Test fun removingClosesTheHole() =
        assertEquals(listOf(PageSlot(1, 0, 0, 4, 1), PageSlot(3, 0, 1, 4, 1)), Grid.remove(listOf(PageSlot(1, 0, 0, 4, 1), PageSlot(2, 0, 1, 4, 2), PageSlot(3, 0, 3, 4, 1)), 2))

    /** Whatever the user does, no widget covers another, leaves the page or gets lost. */
    @Test fun anyOrderOfMovesKeepsThePageWhole() = repeat(300) { seed ->
        val r = Random(seed)
        var s = emptyList<PageSlot>()
        repeat(40) { step ->
            s = when {
                s.size < 3 || r.nextInt(5) == 0 && s.size < 8 -> Grid.add(s, step, r.nextInt(1, 5), r.nextInt(1, 7))
                r.nextInt(8) == 0 -> Grid.remove(s, s.random(r).id)
                else -> s.random(r).let { m ->
                    val to = m.copy(x = r.nextInt(-2, 6), y = r.nextInt(-2, 12), w = r.nextInt(0, 6), h = r.nextInt(0, 8))
                    Grid.drop(s, to).also { assertEquals(s.map { it.id }.toSet(), it.map { it.id }.toSet()) }
                }
            }
            assertTrue(s.all { it.x >= 0 && it.x + it.w <= 4 && it.y >= 0 && it.h in 1..6 }); assertTrue(s.none { a -> s.any(a::hits) })
            assertEquals(s, PageSlot.decode(PageSlot.encode(s)))
        }
    }
}

package app.nightsky.core

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class HomeDropTest {
    private val a = HomePage("a", "A", listOf("x", "y", "z"))
    private val b = HomePage("b", "B", listOf("y"))
    private val dock = listOf("d", "e")
    private fun drop(entry: String, from: Spot?, to: Spot?, index: Int, pages: List<HomePage> = listOf(a, b), low: List<String> = dock, here: (String) -> Boolean = { true }) =
        HomePages.drop(pages, low, entry, from, to, index, here)

    @Test fun onItsOwnPageItOnlyChangesPlace() {
        assertEquals(listOf(a.copy(apps = listOf("y", "z", "x")), b) to dock, drop("x", Spot.Page("a"), Spot.Page("a"), 2))
        assertEquals(listOf(a, b) to dock, drop("x", Spot.Page("a"), Spot.Page("a"), 0))
        assertEquals(listOf(a.copy(apps = listOf("y", "z", "x")), b) to dock, drop("x", Spot.Page("a"), Spot.Page("a"), 99))
    }

    @Test fun itMovesBetweenPagesAndTheBottomRow() {
        assertEquals(listOf(a.copy(apps = listOf("y", "z")), b.copy(apps = listOf("x", "y"))) to dock, drop("x", Spot.Page("a"), Spot.Page("b"), 0))
        assertEquals(listOf(a.copy(apps = listOf("y", "z")), b) to listOf("d", "x", "e"), drop("x", Spot.Page("a"), Spot.Bottom, 1))
        assertEquals(listOf(a, b.copy(apps = listOf("y", "d"))) to listOf("e"), drop("d", Spot.Bottom, Spot.Page("b"), 1))
    }

    @Test fun alreadyThereItIsNotThereTwice() =
        assertEquals(listOf(a.copy(apps = listOf("x", "z")), b) to dock, drop("y", Spot.Page("a"), Spot.Page("b"), 0))

    @Test fun fromTheAppListItIsAddedAndTheOldPlacesStay() {
        assertEquals(listOf(a.copy(apps = listOf("x", "d", "y", "z")), b) to dock, drop("d", null, Spot.Page("a"), 1))
        assertEquals(listOf(a, b) to listOf("d", "e", "x"), drop("x", null, Spot.Bottom, 2))
        assertEquals(listOf(a, b) to dock, drop("x", null, null, 0))
    }

    @Test fun removingTakesItOffThatPlaceOnly() {
        assertEquals(listOf(a.copy(apps = listOf("x", "z")), b) to dock, drop("y", Spot.Page("a"), null, 0))
        assertEquals(listOf(a, b) to listOf("e"), drop("d", Spot.Bottom, null, 0))
    }

    @Test fun aFullPlaceTakesNoMoreAndNothingIsLost() {
        val full = HomePage("f", "F", (1..HomePages.MAX_APPS).map { "p$it" })
        val row = (1..HomePages.MAX_DOCK).map { "q$it" }
        assertEquals(listOf(a, full) to row, drop("x", Spot.Page("a"), Spot.Page("f"), 0, listOf(a, full), row))
        assertEquals(listOf(a, full) to row, drop("x", Spot.Page("a"), Spot.Bottom, 0, listOf(a, full), row))
        assertEquals(listOf(a, full) to row, drop("x", Spot.Page("a"), Spot.Page("gone"), 0, listOf(a, full), row))
        // Still sortable, and an app that left the phone makes room.
        assertEquals("p8", drop("p8", Spot.Page("f"), Spot.Page("f"), 0, listOf(full), row).first.single().apps.first())
        val roomy = drop("x", null, Spot.Page("f"), 0, listOf(full), row) { it != "p3" }.first.single().apps
        assertEquals(8, roomy.size); assertTrue("p3" !in roomy && roomy.first() == "x")
    }

    @Test fun theFingerFindsItsPlace() {
        assertEquals(listOf(0, 0, 1, 2, 3, 3), listOf(-50f, 99f, 201f, 399f, 401f, 999f).map { HomePages.placeAt(it, 100f, 300f, 3) })
        assertEquals(0, HomePages.placeAt(500f, 100f, 0f, 0))
    }

    /** Whatever is dragged where, every place keeps its limit, holds nothing twice, and the rest keeps its order. */
    @Test fun anyDragKeepsEverythingElse() = repeat(300) { seed ->
        val r = Random(seed)
        var pages = listOf(a, b, HomePage("c", "C", emptyList())); var low = dock
        val all = (1..14).map { "n$it" } + a.apps + dock
        val spots = pages.map { Spot.Page(it.id) } + Spot.Bottom
        fun at(s: Spot, p: List<HomePage>, d: List<String>) = if (s is Spot.Page) p.first { it.id == s.id }.apps else d
        repeat(40) {
            val from = spots.random(r).takeIf { s -> r.nextInt(3) > 0 && at(s, pages, low).isNotEmpty() }
            val entry = from?.let { at(it, pages, low).random(r) } ?: all.random(r)
            val to = spots.random(r).takeIf { r.nextInt(6) > 0 }
            val (p, d) = HomePages.drop(pages, low, entry, from, to, r.nextInt(-1, 10)) { true }
            spots.forEach { s ->
                val now = at(s, p, d); val old = at(s, pages, low)
                assertEquals(now.distinct(), now); assertTrue(now.size <= if (s is Spot.Page) HomePages.MAX_APPS else HomePages.MAX_DOCK)
                assertEquals(old - entry, now - entry)
            }
            if (from != null && to != null) assertTrue(spots.any { entry in at(it, p, d) })
            pages = p; low = d
        }
    }
}

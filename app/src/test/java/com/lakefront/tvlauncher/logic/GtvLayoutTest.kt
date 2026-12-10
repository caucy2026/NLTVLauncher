package com.lakefront.tvlauncher.logic

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class GtvLayoutTest {
    private fun row(id: String, present: Boolean = true) = PosterRow(
        id, id, if (present) listOf(Poster(id, id, null, null, null, null)) else emptyList(),
    )

    @Test fun appsStayBetweenRealPublisherShelves() {
        val rows = listOf(row("empty", false), row("first"), row("second"), row("third"))
        assertEquals(listOf("first", GtvLayout.HOME_APPS, "second", "third"), GtvLayout.shelves(rows))
    }

    @Test fun noRecommendationsStillHasApps() {
        assertEquals(listOf(GtvLayout.HOME_APPS), GtvLayout.shelves(listOf(row("empty", false))))
    }

    @Test fun allTwelveTilesKeepTheirColumnAcrossRows() {
        for (column in 0..5) {
            assertEquals(column + 6, GtvLayout.featuredNeighbor(column, 6, 12, 0, 1))
            assertEquals(column, GtvLayout.featuredNeighbor(column + 6, 6, 12, 0, -1))
        }
    }

    @Test fun horizontalMovementDoesNotWrapAtEitherEdge() {
        for (row in 0..1) {
            val first = row * 6
            assertNull(GtvLayout.featuredNeighbor(first, 6, 12, -1, 0))
            assertEquals(first + 1, GtvLayout.featuredNeighbor(first, 6, 12, 1, 0))
            assertNull(GtvLayout.featuredNeighbor(first + 5, 6, 12, 1, 0))
        }
        assertNull(GtvLayout.featuredNeighbor(6, 6, 12, 0, 1))
        assertNull(GtvLayout.featuredNeighbor(0, 6, 12, 0, -1))
    }

    @Test fun invalidMovesCannotStealFocus() {
        assertNull(GtvLayout.featuredNeighbor(-1, 6, 12, 1, 0))
        assertNull(GtvLayout.featuredNeighbor(5, 6, 9, 0, 1))
        assertNull(GtvLayout.featuredNeighbor(0, 6, 12, 1, 1))
        assertNull(GtvLayout.featuredNeighbor(0, 6, 12, 0, 0))
    }

    @Test fun restorationKeepsTheSameStableKeyOrFallsBack() {
        assertEquals("B", GtvLayout.restore("B", listOf("A", "B", "C")))
        assertEquals("A", GtvLayout.restore("B", listOf("A", "C")))
        assertNull(GtvLayout.restore("B", emptyList()))
    }
}

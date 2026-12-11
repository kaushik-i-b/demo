package com.crimson.launcher

import com.crimson.launcher.domain.WidgetSlot
import com.crimson.launcher.search.Payload
import com.crimson.launcher.search.Ranking
import com.crimson.launcher.search.ResultKind
import com.crimson.launcher.search.SearchResult
import com.crimson.launcher.widgets.WidgetGrid
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SearchAndWidgetTest {
    @Test fun rankingOrder() {
        assertEquals(1f, Ranking.score("nick", "Nick"))
        assertTrue(Ranking.score("nic", "Nick Fury") > Ranking.score("fur", "Nick Fury") - 0.1f)
        assertTrue(Ranking.score("nf", "Nick Fury") > 0f)          // initials
        assertTrue(Ranking.score("blue", "Bluetooth") > 0.9f)       // prefix
        assertEquals(0f, Ranking.score("zzz", "Bluetooth"))
    }

    @Test fun aliasExpansion() = assertTrue("resume" in Ranking.expand("cv"))

    @Test fun sectionsSortedByBestWeightedScore() {
        fun r(k: ResultKind, s: Float) = SearchResult("${k.name}$s", k, "t", "", s, Payload.History("x"))
        val sections = Ranking.sections(listOf(r(ResultKind.MEDIA, 0.9f), r(ResultKind.APP, 0.85f), r(ResultKind.CONTACT, 1f)))
        assertEquals(listOf(ResultKind.CONTACT, ResultKind.APP, ResultKind.MEDIA), sections.map { it.kind })
    }

    @Test fun widgetPackingFirstFit() {
        val placed = WidgetGrid.pack(listOf(WidgetSlot("a", spanX = 2, spanY = 2), WidgetSlot("b", spanX = 4, spanY = 1), WidgetSlot("c", spanX = 2, spanY = 1)))
        assertEquals(Triple(0, 0, "a"), Triple(placed[0].x, placed[0].y, placed[0].slot.id))
        assertEquals(Triple(0, 2, "b"), Triple(placed[1].x, placed[1].y, placed[1].slot.id))
        assertEquals(Triple(2, 0, "c"), Triple(placed[2].x, placed[2].y, placed[2].slot.id)) // fills the gap beside "a"
        assertEquals(3, WidgetGrid.rows(placed))
    }
}

package com.nuvio.tv.livetv.data

import com.nuvio.tv.livetv.model.EpgProgram
import org.junit.Assert.*
import org.junit.Test

class ArcGuideTimelineTest {
    @Test fun clipsOverlapsAndFillsGaps() {
        val cells = ArcGuideTimeline.cells(listOf(
            EpgProgram(-20, 20, "First"),
            EpgProgram(10, 35, "Overlap"),
            EpgProgram(50, 120, "Last")
        ), 0, 100)
        assertEquals(listOf(0L to 20L, 20L to 35L, 35L to 50L, 50L to 100L),
            cells.map { it.from to it.to })
        assertEquals(listOf("First", "Overlap", null, "Last"), cells.map { it.programme?.title })
    }

    @Test fun shiftsListingsAndEmptyRowsRemainOneCell() {
        val p = EpgProgram(0, 60_000, "Shifted")
        val cells = ArcGuideTimeline.cells(listOf(p), 0, 180_000, 1)
        assertEquals(listOf(0L to 60_000L, 60_000L to 120_000L, 120_000L to 180_000L),
            cells.map { it.from to it.to })
        assertEquals(60_000L, cells[1].programme?.startMs)
        assertNull(ArcGuideTimeline.cells(emptyList(), 0, 100).single().programme)
    }
}

package com.nuvio.tv.livetv.data

import com.nuvio.tv.livetv.model.EpgProgram

/** Clip a programme row to a visible time window, including explicit unknown-listing gaps.
 * Overlapping provider entries are clipped rather than drawing over one another.
 */
internal object ArcGuideTimeline {
    data class Cell(val from: Long, val to: Long, val programme: EpgProgram?)
    const val HOUR = 3_600_000L
    const val PAGE = 2 * HOUR

    fun cells(programmes: List<EpgProgram>, from: Long, to: Long, shiftMinutes: Int = 0): List<Cell> {
        require(to > from)
        val shift = shiftMinutes.toLong() * 60_000L
        val out = ArrayList<Cell>()
        var cursor = from
        val sorted = programmes.sortedBy { it.startMs }
        for (entry in sorted) {
            if (cursor >= to) break
            val start = entry.startMs + shift
            val stop = entry.stopMs + shift
            if (stop <= cursor || stop <= start || start >= to) continue
            if (start > cursor) {
                val end = minOf(start, to)
                out += Cell(cursor, end, null)
                cursor = end
            }
            val end = minOf(stop, to)
            if (end > cursor) {
                out += Cell(cursor, end, if (shift == 0L) entry else entry.copy(startMs = start, stopMs = stop))
                cursor = end
            }
        }
        if (cursor < to) out += Cell(cursor, to, null)
        return out
    }
}

package com.hentaipark.hentai_park.miuix.ui.screens

import org.junit.Assert.assertEquals
import org.junit.Test

class PageAccumulatorTest {
    @Test
    fun appendKeepsFirstOccurrenceAndPageOrder() {
        val accumulator = PageAccumulator<String, String> { it.substringBefore(':') }

        assertEquals(listOf("a:first", "b:first"), accumulator.append(listOf("a:first", "b:first")))
        assertEquals(listOf("c:new"), accumulator.append(listOf("b:duplicate", "c:new", "a:duplicate")))
        assertEquals(emptyList<String>(), accumulator.append(listOf("a:again", "b:again", "c:again")))
    }

    @Test
    fun clearStartsAnIndependentPagingSession() {
        val accumulator = PageAccumulator<String, String> { it }
        assertEquals(listOf("a"), accumulator.append(listOf("a")))

        accumulator.clear()

        assertEquals(listOf("a", "b"), accumulator.append(listOf("a", "b")))
    }

    @Test
    fun keyWorkIsLinearInItemsReceivedRatherThanAccumulatedHistory() {
        val pageCount = 6
        val pageSize = 100
        val overlap = 20
        val pages = (0 until pageCount).map { page ->
            val start = page * (pageSize - overlap)
            (start until start + pageSize).toList()
        }

        var optimizedKeyCalls = 0
        val accumulator = PageAccumulator<Int, Int> { optimizedKeyCalls++; it }
        accumulator.append(pages.first())
        pages.drop(1).forEach(accumulator::append)

        var oldKeyCalls = 0
        var merged = pages.first()
        pages.drop(1).forEach { page ->
            merged = (merged + page).distinctBy { oldKeyCalls++; it }
        }

        assertEquals(pageCount * pageSize, optimizedKeyCalls)
        assertEquals(1_800, oldKeyCalls)
        assertEquals(500, merged.size)
    }
}

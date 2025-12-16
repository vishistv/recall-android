package dev.vishistv.recall.search

import org.junit.Assert.assertEquals
import org.junit.Test

class TopKTest {

    @Test
    fun `keeps the highest scores best first`() {
        val top = TopK(3)
        listOf(0.1f, 0.9f, 0.5f, 0.7f, 0.3f).forEachIndexed { id, score -> top.offer(id.toLong(), score) }

        assertEquals(listOf(ScoredChunk(1, 0.9f), ScoredChunk(3, 0.7f), ScoredChunk(2, 0.5f)), top.toList())
    }

    @Test
    fun `fewer offers than k returns them all`() {
        val top = TopK(10)
        top.offer(1, 0.2f)
        top.offer(2, 0.4f)

        assertEquals(listOf(ScoredChunk(2, 0.4f), ScoredChunk(1, 0.2f)), top.toList())
    }
}

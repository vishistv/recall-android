package dev.vishistv.recall.search

import dev.vishistv.recall.Hit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RankerTest {

    @Test
    fun `fusion of two lists matches the hand computed table`() {
        val fused = reciprocalRankFusion(listOf(listOf(1L, 2L, 3L), listOf(3L, 1L, 4L)), k = 60)

        assertEquals(listOf(1L, 3L, 2L, 4L), fused.map { it.chunkId })
        val expected = listOf(
            1.0 / 61 + 1.0 / 62,
            1.0 / 63 + 1.0 / 61,
            1.0 / 62,
            1.0 / 63,
        )
        fused.zip(expected).forEach { (hit, score) -> assertEquals(score.toFloat(), hit.score, 1e-7f) }
    }

    @Test
    fun `an id present in both lists outranks the sole leader of one list`() {
        val fused = reciprocalRankFusion(listOf(listOf(9L, 1L), listOf(1L, 2L)), k = 60)

        assertEquals(1L, fused.first().chunkId)
    }

    @Test
    fun `k of zero degrades to plain reciprocal rank`() {
        val fused = reciprocalRankFusion(listOf(listOf(7L, 8L)), k = 0)

        assertEquals(1f, fused[0].score, 0f)
        assertEquals(0.5f, fused[1].score, 0f)
    }

    @Test
    fun `empty rankings fuse to nothing`() {
        assertTrue(reciprocalRankFusion(emptyList(), k = 60).isEmpty())
        assertTrue(reciprocalRankFusion(listOf(emptyList(), emptyList()), k = 60).isEmpty())
    }

    @Test
    fun `grouping keeps the best chunk per document`() {
        val hits = listOf(
            hit("a", 0, 0.9f),
            hit("b", 2, 0.8f),
            hit("a", 3, 0.7f),
            hit("c", 1, 0.6f),
            hit("b", 0, 0.5f),
        )

        assertEquals(listOf(hit("a", 0, 0.9f), hit("b", 2, 0.8f), hit("c", 1, 0.6f)), bestChunkPerDocument(hits))
    }

    private fun hit(documentId: String, chunkIndex: Int, score: Float) =
        Hit(documentId, "chunk $chunkIndex", chunkIndex, score, emptyMap())
}

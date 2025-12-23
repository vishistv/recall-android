package dev.vishistv.recall.search

import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.ln
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class KeywordScorerTest {

    @Test
    fun `matches the hand computed bm25 value`() {
        val score = bm25Score(matchInfo(totalRows = 10, averageLength = 20, rowLength = 10, hits = listOf(Triple(2, 5, 3))))

        val idf = ln(1 + (10 - 3 + 0.5) / (3 + 0.5))
        val termPart = 2 * 2.2 / (2 + 1.2 * (1 - 0.75 + 0.75 * 10.0 / 20))
        assertEquals((idf * termPart).toFloat(), score, 1e-5f)
    }

    @Test
    fun `more hits in the row score higher`() {
        val once = bm25Score(matchInfo(10, 20, 20, listOf(Triple(1, 5, 3))))
        val twice = bm25Score(matchInfo(10, 20, 20, listOf(Triple(2, 5, 3))))
        assertTrue(twice > once)
    }

    @Test
    fun `a term found in fewer rows scores higher`() {
        val common = bm25Score(matchInfo(100, 20, 20, listOf(Triple(1, 90, 90))))
        val rare = bm25Score(matchInfo(100, 20, 20, listOf(Triple(1, 2, 2))))
        assertTrue(rare > common)
    }

    @Test
    fun `a longer row scores lower for the same hits`() {
        val short = bm25Score(matchInfo(10, 20, 10, listOf(Triple(1, 5, 3))))
        val long = bm25Score(matchInfo(10, 20, 40, listOf(Triple(1, 5, 3))))
        assertTrue(short > long)
    }

    @Test
    fun `phrases add up and absent phrases contribute nothing`() {
        val one = bm25Score(matchInfo(10, 20, 20, listOf(Triple(1, 5, 3))))
        val two = bm25Score(matchInfo(10, 20, 20, listOf(Triple(1, 5, 3), Triple(1, 5, 3))))
        val withAbsent = bm25Score(matchInfo(10, 20, 20, listOf(Triple(1, 5, 3), Triple(0, 5, 3))))
        assertEquals(one * 2, two, 1e-6f)
        assertEquals(one, withAbsent, 0f)
    }

    /** Builds a single column `pcnalx` blob the way SQLite lays it out. */
    private fun matchInfo(totalRows: Int, averageLength: Int, rowLength: Int, hits: List<Triple<Int, Int, Int>>): ByteArray {
        val ints = mutableListOf(hits.size, 1, totalRows, averageLength, rowLength)
        hits.forEach { (inRow, inAll, rows) -> ints += listOf(inRow, inAll, rows) }
        val buffer = ByteBuffer.allocate(ints.size * Int.SIZE_BYTES).order(ByteOrder.nativeOrder())
        ints.forEach { buffer.putInt(it) }
        return buffer.array()
    }
}

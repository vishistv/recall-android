package dev.vishistv.recall.search

import kotlin.random.Random
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class VectorIndexTest {

    private val dimensions = 16
    private val random = Random(42)
    private val vectors = (1L..500L).associateWith { unitVector() }

    @Test
    fun `top k agrees with a naive full scan`() {
        val index = VectorIndex(dimensions)
        vectors.forEach { (id, vector) -> index.add(id, vector) }

        repeat(20) {
            val query = unitVector()
            assertEquals(naiveTopK(vectors, query, 10), index.topK(query, 10).map { it.chunkId })
        }
    }

    @Test
    fun `scores are the dot products`() {
        val index = VectorIndex(dimensions)
        vectors.forEach { (id, vector) -> index.add(id, vector) }
        val query = unitVector()

        for (hit in index.topK(query, 5)) {
            assertEquals(dot(vectors.getValue(hit.chunkId), query), hit.score, 1e-5f)
        }
    }

    @Test
    fun `remove and re-add keep results consistent`() {
        val index = VectorIndex(dimensions)
        vectors.forEach { (id, vector) -> index.add(id, vector) }
        val query = unitVector()
        val before = index.topK(query, 10).map { it.chunkId }
        val removed = before.take(3) + listOf(499L, 500L)

        removed.forEach { assertTrue(index.remove(it)) }
        assertEquals(vectors.size - removed.size, index.size)
        val remaining = vectors.filterKeys { it !in removed }
        assertEquals(naiveTopK(remaining, query, 10), index.topK(query, 10).map { it.chunkId })

        removed.forEach { index.add(it, vectors.getValue(it)) }
        assertEquals(before, index.topK(query, 10).map { it.chunkId })
    }

    @Test
    fun `removing an unknown id is reported`() {
        val index = VectorIndex(dimensions)
        index.add(1L, unitVector())
        assertFalse(index.remove(2L))
        assertTrue(index.remove(1L))
        assertFalse(index.remove(1L))
        assertEquals(0, index.size)
    }

    @Test
    fun `adding an existing id replaces its vector`() {
        val index = VectorIndex(dimensions)
        val target = unitVector()
        index.add(1L, unitVector())
        index.add(1L, target)

        assertEquals(1, index.size)
        assertEquals(1f, index.topK(target, 1).single().score, 1e-5f)
    }

    @Test
    fun `k larger than the index returns everything best first`() {
        val index = VectorIndex(dimensions)
        val small = vectors.entries.take(7).associate { it.key to it.value }
        small.forEach { (id, vector) -> index.add(id, vector) }
        val query = unitVector()

        val hits = index.topK(query, 50)

        assertEquals(naiveTopK(small, query, 7), hits.map { it.chunkId })
        assertEquals(hits.sortedByDescending { it.score }, hits)
    }

    @Test
    fun `empty index and zero k return nothing`() {
        val index = VectorIndex(dimensions)
        assertTrue(index.topK(unitVector(), 10).isEmpty())
        index.add(1L, unitVector())
        assertTrue(index.topK(unitVector(), 0).isEmpty())
    }

    @Test
    fun `clear forgets every vector`() {
        val index = VectorIndex(dimensions)
        vectors.forEach { (id, vector) -> index.add(id, vector) }
        index.clear()
        assertEquals(0, index.size)
        assertTrue(index.topK(unitVector(), 10).isEmpty())
    }

    private fun unitVector(): FloatArray {
        val vector = FloatArray(dimensions) { random.nextFloat() * 2f - 1f }
        val norm = Math.sqrt(vector.sumOf { it.toDouble() * it }).toFloat()
        return FloatArray(dimensions) { vector[it] / norm }
    }

    private fun naiveTopK(candidates: Map<Long, FloatArray>, query: FloatArray, k: Int): List<Long> =
        candidates.entries.sortedByDescending { dot(it.value, query) }.take(k).map { it.key }

    private fun dot(a: FloatArray, b: FloatArray): Float {
        var sum = 0f
        for (i in a.indices) sum += a[i] * b[i]
        return sum
    }
}

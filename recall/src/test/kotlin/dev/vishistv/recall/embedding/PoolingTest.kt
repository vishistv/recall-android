package dev.vishistv.recall.embedding

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

class PoolingTest {

    @Test
    fun `masked positions do not contribute to the mean`() {
        // Two items, three positions, two dimensions. The third position of the first item is padding.
        val hidden = floatArrayOf(
            1f, 2f, 3f, 4f, 100f, 100f,
            1f, 0f, 0f, 1f, 1f, 0f,
        )
        val mask = longArrayOf(1, 1, 0, 1, 1, 1)

        val vectors = meanPool(hidden, mask, batchSize = 2, sequenceLength = 3, dimensions = 2)

        // First item: mean of (1,2) and (3,4) is (2,3), norm sqrt(13).
        assertArrayEquals(floatArrayOf(0.5547002f, 0.8320503f), vectors[0], 1e-6f)
        // Second item: mean is (2/3, 1/3), norm sqrt(5)/3.
        assertArrayEquals(floatArrayOf(0.8944272f, 0.4472136f), vectors[1], 1e-6f)
    }

    @Test
    fun `pooled vectors have unit length`() {
        val hidden = FloatArray(4 * 3) { (it * 7 % 5 - 2).toFloat() }
        val vectors = meanPool(hidden, longArrayOf(1, 1, 1, 1), batchSize = 1, sequenceLength = 4, dimensions = 3)
        val norm = Math.sqrt(vectors[0].sumOf { it.toDouble() * it })
        assertEquals(1.0, norm, 1e-6)
    }

    @Test
    fun `a zero vector stays zero instead of becoming nan`() {
        assertArrayEquals(floatArrayOf(0f, 0f, 0f), floatArrayOf(0f, 0f, 0f).l2Normalize(), 0f)
    }

    @Test
    fun `normalizing scales in place`() {
        val vector = floatArrayOf(3f, 4f)
        val result = vector.l2Normalize()
        assertArrayEquals(floatArrayOf(0.6f, 0.8f), vector, 1e-6f)
        assertEquals(vector, result)
    }
}

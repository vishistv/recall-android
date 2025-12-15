package dev.vishistv.recall.search

/**
 * Brute force nearest neighbour search over unit vectors held in one contiguous matrix. Rows are removed by
 * swapping the last row into the gap, so [add] and [remove] are O(dimensions) and [topK] is one pass.
 */
internal class VectorIndex(private val dimensions: Int) {

    private var matrix = FloatArray(dimensions * INITIAL_CAPACITY)
    private var ids = LongArray(INITIAL_CAPACITY)
    private val rows = HashMap<Long, Int>()

    val size: Int get() = rows.size

    fun add(chunkId: Long, vector: FloatArray) {
        require(vector.size == dimensions) { "Expected $dimensions dimensions, got ${vector.size}" }
        val row = rows[chunkId] ?: allocateRow(chunkId)
        vector.copyInto(matrix, destinationOffset = row * dimensions)
    }

    fun remove(chunkId: Long): Boolean {
        val row = rows.remove(chunkId) ?: return false
        val last = rows.size
        if (row != last) {
            matrix.copyInto(matrix, row * dimensions, last * dimensions, (last + 1) * dimensions)
            ids[row] = ids[last]
            rows[ids[row]] = row
        }
        return true
    }

    fun clear() {
        rows.clear()
    }

    fun topK(query: FloatArray, k: Int): List<ScoredChunk> {
        require(query.size == dimensions) { "Expected $dimensions dimensions, got ${query.size}" }
        val top = TopK(k)
        for (row in 0 until rows.size) {
            val base = row * dimensions
            var dot = 0f
            for (d in 0 until dimensions) dot += matrix[base + d] * query[d]
            top.offer(ids[row], dot)
        }
        return top.toList()
    }

    private fun allocateRow(chunkId: Long): Int {
        val row = rows.size
        if (row == ids.size) {
            ids = ids.copyOf(ids.size * 2)
            matrix = matrix.copyOf(matrix.size * 2)
        }
        ids[row] = chunkId
        rows[chunkId] = row
        return row
    }

    private companion object {
        const val INITIAL_CAPACITY = 64
    }
}

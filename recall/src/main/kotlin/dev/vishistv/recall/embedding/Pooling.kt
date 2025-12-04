package dev.vishistv.recall.embedding

import kotlin.math.sqrt

/**
 * Attention mask weighted mean pooling over a `last_hidden_state` tensor laid out row major as
 * `[batchSize, sequenceLength, dimensions]`, with each pooled vector L2 normalized in place.
 */
internal fun meanPool(
    hiddenStates: FloatArray,
    attentionMask: LongArray,
    batchSize: Int,
    sequenceLength: Int,
    dimensions: Int,
): List<FloatArray> {
    val vectors = ArrayList<FloatArray>(batchSize)
    for (item in 0 until batchSize) {
        val vector = FloatArray(dimensions)
        var count = 0
        for (position in 0 until sequenceLength) {
            val token = item * sequenceLength + position
            if (attentionMask[token] == 0L) continue
            count++
            val base = token * dimensions
            for (d in 0 until dimensions) vector[d] += hiddenStates[base + d]
        }
        if (count > 0) for (d in 0 until dimensions) vector[d] /= count
        vectors.add(vector.l2Normalize())
    }
    return vectors
}

/** Scales the vector to unit length in place. A zero vector is left as it is rather than becoming NaN. */
internal fun FloatArray.l2Normalize(): FloatArray {
    var sum = 0.0
    for (v in this) sum += v.toDouble() * v
    val norm = sqrt(sum)
    if (norm == 0.0) return this
    for (i in indices) this[i] = (this[i] / norm).toFloat()
    return this
}

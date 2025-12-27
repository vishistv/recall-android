package dev.vishistv.recall.search

/** Dot product of [query] with the row of [matrix] that starts at [offset]. */
internal fun dot(matrix: FloatArray, offset: Int, query: FloatArray): Float {
    var sum = 0f
    for (d in query.indices) sum += matrix[offset + d] * query[d]
    return sum
}

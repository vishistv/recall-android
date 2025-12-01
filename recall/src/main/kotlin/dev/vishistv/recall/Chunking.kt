package dev.vishistv.recall

/**
 * How documents are split before embedding. Chunks hold whole sentences up to [maxChars] and each chunk
 * starts with the last [overlapChars] of the previous one so a match near a boundary is not lost.
 */
public data class Chunking(
    val maxChars: Int = 600,
    val overlapChars: Int = 80,
) {
    init {
        require(maxChars > 0) { "maxChars must be positive, was $maxChars" }
        require(overlapChars in 0 until maxChars) { "overlapChars must be in 0 until maxChars, was $overlapChars" }
    }
}

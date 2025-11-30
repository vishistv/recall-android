package dev.vishistv.recall

/**
 * Turns text into fixed size vectors.
 *
 * Recall works with any implementation. [OnnxEmbedder] is the one that ships with the library; tests and
 * callers with their own model can provide another. Implementations must return one vector per input, in the
 * same order, each exactly [dimensions] long and L2 normalized so that similarity is a plain dot product.
 */
public interface Embedder {
    /** Stable identifier for the model, reported through [IndexStats]. */
    public val id: String

    /** Length of every vector returned by [embed]. */
    public val dimensions: Int

    public suspend fun embed(texts: List<String>): List<FloatArray>
}

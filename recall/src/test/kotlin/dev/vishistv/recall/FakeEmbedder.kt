package dev.vishistv.recall

import dev.vishistv.recall.embedding.l2Normalize
import kotlin.random.Random

/**
 * Deterministic stand-in for a model. Every word maps to a fixed pseudo random direction seeded by its hash and
 * a text is the normalized sum of its words, so texts that share words are close and anything else is not.
 */
class FakeEmbedder(override val dimensions: Int = 16) : Embedder {

    override val id: String = "fake"

    /** Every text passed to [embed], in order, across all calls. */
    val embedded = mutableListOf<String>()

    override suspend fun embed(texts: List<String>): List<FloatArray> {
        embedded += texts
        return texts.map { vectorFor(it) }
    }

    fun vectorFor(text: String): FloatArray {
        val vector = FloatArray(dimensions)
        for (word in text.lowercase().split(Regex("[^a-z0-9]+")).filter { it.isNotEmpty() }) {
            val random = Random(word.hashCode())
            for (d in 0 until dimensions) vector[d] += random.nextFloat() * 2f - 1f
        }
        return vector.l2Normalize()
    }
}

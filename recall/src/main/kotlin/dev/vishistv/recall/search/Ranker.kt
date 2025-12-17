package dev.vishistv.recall.search

import dev.vishistv.recall.Hit

/**
 * Reciprocal rank fusion: every id scores `1 / (k + rank)` in each list that contains it, ranks starting at 1,
 * and the sums are sorted best first. With the usual `k = 60` an id near the top of both lists beats an id at
 * the very top of only one.
 */
internal fun reciprocalRankFusion(rankings: List<List<Long>>, k: Int): List<ScoredChunk> {
    val scores = LinkedHashMap<Long, Double>()
    for (ranking in rankings) {
        ranking.forEachIndexed { index, chunkId ->
            scores[chunkId] = (scores[chunkId] ?: 0.0) + 1.0 / (k + index + 1)
        }
    }
    return scores.entries
        .sortedByDescending { it.value }
        .map { ScoredChunk(it.key, it.value.toFloat()) }
}

/** Keeps the first, and therefore best, hit of each document. Expects hits sorted best first. */
internal fun bestChunkPerDocument(hits: List<Hit>): List<Hit> {
    val seen = HashSet<String>()
    return hits.filter { seen.add(it.documentId) }
}

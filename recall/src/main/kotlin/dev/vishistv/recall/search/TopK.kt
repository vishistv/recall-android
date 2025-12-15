package dev.vishistv.recall.search

import java.util.PriorityQueue

/** Keeps the [k] highest scoring chunks seen so far in a min-heap, so each offer is O(log k). */
internal class TopK(private val k: Int) {

    private val heap = PriorityQueue<ScoredChunk>(maxOf(k, 1), compareBy { it.score })

    fun offer(chunkId: Long, score: Float) {
        if (k <= 0) return
        if (heap.size == k) {
            if (score <= heap.element().score) return
            heap.poll()
        }
        heap.add(ScoredChunk(chunkId, score))
    }

    /** Best first. */
    fun toList(): List<ScoredChunk> = heap.sortedByDescending { it.score }
}

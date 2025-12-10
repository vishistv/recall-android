package dev.vishistv.recall.storage

/** One FTS row that matched, with the raw `matchinfo(..., 'pcnalx')` blob used to score it. */
internal class KeywordMatch(
    val chunkId: Long,
    val matchInfo: ByteArray,
)

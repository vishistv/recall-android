package dev.vishistv.recall

/**
 * One search result.
 *
 * [score] depends on the [SearchMode]: a cosine similarity in 0 to 1 for [SearchMode.Semantic], a keyword
 * relevance score for [SearchMode.Keyword], and a reciprocal rank fusion score for [SearchMode.Hybrid].
 * Scores are comparable within one result list, not across modes.
 */
public data class Hit(
    val documentId: String,
    val chunkText: String,
    val chunkIndex: Int,
    val score: Float,
    val metadata: Map<String, String>,
)

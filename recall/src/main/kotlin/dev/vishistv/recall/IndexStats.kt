package dev.vishistv.recall

public data class IndexStats(
    val documents: Int,
    val chunks: Int,
    val embedderId: String,
    val dimensions: Int,
)

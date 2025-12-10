package dev.vishistv.recall.storage

internal class StoredEmbedding(
    val id: Long,
    val textHash: String,
    val embedding: ByteArray,
)

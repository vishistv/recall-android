package dev.vishistv.recall.storage

/** Everything needed to turn a ranked chunk id into a search hit. */
internal data class ChunkRow(
    val id: Long,
    val documentId: String,
    val ordinal: Int,
    val text: String,
    val metadataJson: String,
)

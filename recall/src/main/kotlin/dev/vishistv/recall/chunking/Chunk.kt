package dev.vishistv.recall.chunking

/** A piece of a document. [text] is exactly the substring of the source that starts at character [offset]. */
internal data class Chunk(
    val index: Int,
    val offset: Int,
    val text: String,
)

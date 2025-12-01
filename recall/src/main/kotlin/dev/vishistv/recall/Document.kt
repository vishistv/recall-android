package dev.vishistv.recall

/**
 * A unit of text to index. [id] must be unique within the index; indexing the same id again replaces the
 * earlier version. [metadata] is stored verbatim, returned with every [Hit], and available to search filters.
 */
public data class Document(
    val id: String,
    val text: String,
    val metadata: Map<String, String> = emptyMap(),
)

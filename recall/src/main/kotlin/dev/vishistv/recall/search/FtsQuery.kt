package dev.vishistv.recall.search

private val nonAlphanumeric = Regex("[^\\p{L}\\p{N}]+")

/**
 * Turns free text into an FTS4 MATCH expression: every alphanumeric run becomes a quoted term and the terms
 * are joined with spaces, which FTS treats as AND. Quoting keeps operators and punctuation from being parsed.
 * Returns null when the text has no searchable term.
 */
internal fun ftsQuery(text: String): String? {
    val terms = text.split(nonAlphanumeric).filter { it.isNotEmpty() }
    return if (terms.isEmpty()) null else terms.joinToString(" ") { "\"$it\"" }
}

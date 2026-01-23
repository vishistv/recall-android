package dev.vishistv.recall.sample.ui

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight

private val words = Regex("[\\p{L}\\p{N}]+")

/** Bolds every whole word of [text] that matches a query word, ignoring case. Single letters are skipped. */
fun highlight(text: String, query: String): AnnotatedString {
    val terms = words.findAll(query).map { it.value }.filter { it.length > 1 }.distinct().toList()
    if (terms.isEmpty()) return AnnotatedString(text)
    val pattern = Regex("\\b(?:" + terms.joinToString("|") { Regex.escape(it) } + ")\\b", RegexOption.IGNORE_CASE)
    return buildAnnotatedString {
        append(text)
        for (match in pattern.findAll(text)) {
            addStyle(SpanStyle(fontWeight = FontWeight.Bold), match.range.first, match.range.last + 1)
        }
    }
}

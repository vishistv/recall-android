package dev.vishistv.recall.chunking

import java.text.BreakIterator
import java.util.Locale

/**
 * Splits text into chunks of at most [maxChars] characters along sentence boundaries. Each chunk after the
 * first begins with up to [overlapChars] of the previous one, cut back to a word boundary, unless that would
 * push the chunk over the limit.
 */
internal class Chunker(
    private val maxChars: Int,
    private val overlapChars: Int,
) {

    fun chunk(text: String): List<Chunk> {
        val units = sentenceUnits(text)
        if (units.isEmpty()) return emptyList()
        val chunks = ArrayList<Chunk>()
        var start = units.first().start
        var end = start
        var holdsSentence = false
        for (unit in units) {
            if (holdsSentence && unit.end - start > maxChars) {
                chunks.add(Chunk(chunks.size, start, text.substring(start, end)))
                start = overlapStart(text, start, end)
                holdsSentence = false
            }
            if (!holdsSentence && (start == end || unit.end - start > maxChars)) start = unit.start
            end = unit.end
            holdsSentence = true
        }
        chunks.add(Chunk(chunks.size, start, text.substring(start, end)))
        return chunks
    }

    private fun overlapStart(text: String, chunkStart: Int, chunkEnd: Int): Int {
        var start = maxOf(chunkStart, chunkEnd - overlapChars)
        if (start > chunkStart && !text[start - 1].isWhitespace()) {
            while (start < chunkEnd && !text[start].isWhitespace()) start++
        }
        while (start < chunkEnd && text[start].isWhitespace()) start++
        return start
    }

    /** Sentences no longer than [maxChars], as spans into [text]. Line breaks always end a sentence. */
    private fun sentenceUnits(text: String): List<Span> {
        val units = ArrayList<Span>()
        val iterator = BreakIterator.getSentenceInstance(Locale.ROOT)
        var lineStart = 0
        while (lineStart <= text.length) {
            val newline = text.indexOf('\n', lineStart)
            val lineEnd = if (newline < 0) text.length else newline
            iterator.setText(text.substring(lineStart, lineEnd))
            var begin = iterator.first()
            var boundary = iterator.next()
            while (boundary != BreakIterator.DONE) {
                addTrimmed(text, lineStart + begin, lineStart + boundary, units)
                begin = boundary
                boundary = iterator.next()
            }
            lineStart = lineEnd + 1
        }
        return units
    }

    private fun addTrimmed(text: String, from: Int, to: Int, into: MutableList<Span>) {
        var start = from
        var end = to
        while (start < end && text[start].isWhitespace()) start++
        while (end > start && text[end - 1].isWhitespace()) end--
        when {
            start == end -> Unit
            end - start <= maxChars -> into.add(Span(start, end))
            else -> splitAtWhitespace(text, start, end, into)
        }
    }

    private fun splitAtWhitespace(text: String, from: Int, to: Int, into: MutableList<Span>) {
        var groupStart = -1
        var groupEnd = -1
        var i = from
        while (i < to) {
            while (i < to && text[i].isWhitespace()) i++
            if (i == to) break
            val wordStart = i
            while (i < to && !text[i].isWhitespace()) i++
            val wordEnd = i
            when {
                groupStart < 0 -> {
                    groupStart = wordStart
                    groupEnd = wordEnd
                }
                wordEnd - groupStart <= maxChars -> groupEnd = wordEnd
                else -> {
                    into.add(Span(groupStart, groupEnd))
                    groupStart = wordStart
                    groupEnd = wordEnd
                }
            }
            // A single word longer than the limit has no boundary to use, so it is cut at the limit.
            while (groupEnd - groupStart > maxChars) {
                into.add(Span(groupStart, groupStart + maxChars))
                groupStart += maxChars
            }
            if (groupStart == groupEnd) groupStart = -1
        }
        if (groupStart >= 0) into.add(Span(groupStart, groupEnd))
    }

    private class Span(val start: Int, val end: Int)
}

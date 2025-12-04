package dev.vishistv.recall.chunking

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ChunkerTest {

    private val sentences = "Alpha one. Bravo two. Charlie three. Delta four. Echo five."

    @Test
    fun `short text is a single chunk at offset zero`() {
        assertEquals(listOf(Chunk(0, 0, sentences)), Chunker(600, 80).chunk(sentences))
    }

    @Test
    fun `sentences are grouped up to the limit and the next chunk overlaps at a word boundary`() {
        val chunks = Chunker(maxChars = 40, overlapChars = 12).chunk(sentences)
        assertEquals(
            listOf(
                Chunk(0, 0, "Alpha one. Bravo two. Charlie three."),
                Chunk(1, 30, "three. Delta four. Echo five."),
            ),
            chunks,
        )
    }

    @Test
    fun `overlap is kept only when the next sentence still fits beside it`() {
        val chunks = Chunker(maxChars = 21, overlapChars = 10).chunk(sentences)
        assertEquals(
            listOf("Alpha one. Bravo two.", "Charlie three.", "three. Delta four.", "four. Echo five."),
            chunks.map { it.text },
        )
    }

    @Test
    fun `every chunk is the substring of the input at its offset and within the limit`() {
        val text = (1..200).joinToString(" ") { "Sentence number $it has a few words in it." }
        val chunks = Chunker(maxChars = 120, overlapChars = 30).chunk(text)
        assertTrue(chunks.size > 10)
        chunks.forEachIndexed { i, chunk ->
            assertEquals(i, chunk.index)
            assertEquals(chunk.text, text.substring(chunk.offset, chunk.offset + chunk.text.length))
            assertTrue("chunk $i has ${chunk.text.length} chars", chunk.text.length <= 120)
        }
    }

    @Test
    fun `consecutive chunks share the tail of the previous one`() {
        val text = (1..50).joinToString(" ") { "Sentence number $it has a few words in it." }
        val chunks = Chunker(maxChars = 120, overlapChars = 30).chunk(text)
        chunks.zipWithNext { previous, next ->
            val shared = previous.text.length - (next.offset - previous.offset)
            assertTrue("no overlap between ${previous.index} and ${next.index}", shared in 1..30)
            assertTrue(next.text.startsWith(previous.text.takeLast(shared)))
        }
    }

    @Test
    fun `a single huge sentence splits at whitespace`() {
        val text = (1..100).joinToString(" ") { "word$it" }
        val chunks = Chunker(maxChars = 50, overlapChars = 0).chunk(text)
        assertTrue(chunks.size > 10)
        assertTrue(chunks.all { it.text.length <= 50 })
        assertEquals(text, chunks.joinToString(" ") { it.text })
    }

    @Test
    fun `a word longer than the limit is cut at the limit`() {
        val chunks = Chunker(maxChars = 10, overlapChars = 0).chunk("a".repeat(25))
        assertEquals(listOf("aaaaaaaaaa", "aaaaaaaaaa", "aaaaa"), chunks.map { it.text })
        assertEquals(listOf(0, 10, 20), chunks.map { it.offset })
    }

    @Test
    fun `line breaks end a sentence even without punctuation`() {
        val chunks = Chunker(maxChars = 12, overlapChars = 0).chunk("Title\nBody one. Body two.")
        assertEquals(listOf("Title", "Body one.", "Body two."), chunks.map { it.text })
        assertEquals(listOf(0, 6, 16), chunks.map { it.offset })
    }

    @Test
    fun `empty and whitespace input produce no chunks`() {
        assertEquals(emptyList<Chunk>(), Chunker(600, 80).chunk(""))
        assertEquals(emptyList<Chunk>(), Chunker(600, 80).chunk(" \n\t "))
    }
}

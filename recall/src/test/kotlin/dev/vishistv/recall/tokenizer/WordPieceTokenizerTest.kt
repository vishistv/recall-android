package dev.vishistv.recall.tokenizer

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class WordPieceTokenizerTest {

    private val vocab: Map<String, Int> = javaClass.getResourceAsStream("/vocab.txt")!!.bufferedReader()
        .useLines { lines -> lines.withIndex().associate { (index, token) -> token to index } }
    private val tokenizer = WordPieceTokenizer(vocab, maxTokens = 256)

    @Test
    fun `hello world matches the reference encoding`() {
        assertArrayEquals(intArrayOf(101, 7592, 1010, 2088, 999, 102), tokenizer.tokenize("Hello, world!"))
    }

    @Test
    fun `loading from a stream gives the same ids as the parsed map`() {
        val loaded = WordPieceTokenizer.load(javaClass.getResourceAsStream("/vocab.txt")!!, maxTokens = 256)
        assertArrayEquals(tokenizer.tokenize("Hello, world!"), loaded.tokenize("Hello, world!"))
    }

    @Test
    fun `a word outside the vocabulary becomes subword pieces`() {
        val ids = tokenizer.tokenize("unaffable")
        assertArrayEquals(intArrayOf(101, vocab["una"]!!, vocab["##ffa"]!!, vocab["##ble"]!!, 102), ids)
    }

    @Test
    fun `a character the vocabulary lacks becomes unk`() {
        assertArrayEquals(intArrayOf(101, vocab["[UNK]"]!!, 102), tokenizer.tokenize("🦄"))
    }

    @Test
    fun `input is lowercased and accents are stripped`() {
        assertArrayEquals(tokenizer.tokenize("cafe"), tokenizer.tokenize("CAFÉ"))
    }

    @Test
    fun `cjk characters are tokenized one at a time`() {
        val ids = tokenizer.tokenize("你好")
        assertEquals(4, ids.size)
        assertEquals(vocab["你"] ?: vocab["[UNK]"], ids[1])
        assertEquals(vocab["好"] ?: vocab["[UNK]"], ids[2])
    }

    @Test
    fun `punctuation splits words without whitespace`() {
        assertArrayEquals(tokenizer.tokenize("hello , world"), tokenizer.tokenize("hello,world"))
    }

    @Test
    fun `truncation keeps sep at the end`() {
        val short = WordPieceTokenizer(vocab, maxTokens = 8)
        val ids = short.tokenize("the quick brown fox jumps over the lazy dog again and again")
        assertEquals(8, ids.size)
        assertEquals(101, ids.first())
        assertEquals(102, ids.last())
        assertFalse(ids.contains(0))
    }

    @Test
    fun `empty text is just cls and sep`() {
        assertArrayEquals(intArrayOf(101, 102), tokenizer.tokenize("   "))
    }

    @Test
    fun `padding produces the right mask`() {
        val batch = tokenizer.encode(listOf("Hello", "Hello, world!"))
        assertEquals(2, batch.batchSize)
        assertEquals(6, batch.sequenceLength)
        assertArrayEquals(longArrayOf(101, 7592, 102, 0, 0, 0, 101, 7592, 1010, 2088, 999, 102), batch.inputIds)
        assertArrayEquals(longArrayOf(1, 1, 1, 0, 0, 0, 1, 1, 1, 1, 1, 1), batch.attentionMask)
        assertTrue(batch.tokenTypeIds.all { it == 0L })
    }

    @Test
    fun `a vocabulary without special tokens is rejected`() {
        val result = runCatching { WordPieceTokenizer(mapOf("hello" to 0), maxTokens = 8) }
        assertTrue(result.exceptionOrNull() is IllegalArgumentException)
    }
}

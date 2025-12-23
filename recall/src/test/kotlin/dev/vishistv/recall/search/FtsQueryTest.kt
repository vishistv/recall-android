package dev.vishistv.recall.search

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FtsQueryTest {

    @Test
    fun `terms are quoted and joined with spaces`() {
        assertEquals("\"Hello\" \"World\"", ftsQuery("Hello, World!"))
    }

    @Test
    fun `punctuation inside a word splits it the way the tokenizer does`() {
        assertEquals("\"don\" \"t\" \"stop\"", ftsQuery("don't stop"))
    }

    @Test
    fun `operators and quotes are neutralized`() {
        assertEquals("\"apple\" \"OR\" \"pear\"", ftsQuery("\"apple\" OR pear*"))
    }

    @Test
    fun `non latin letters are kept`() {
        assertEquals("\"café\" \"日本語\"", ftsQuery("café 日本語"))
    }

    @Test
    fun `text without a searchable term gives no query`() {
        assertNull(ftsQuery("   "))
        assertNull(ftsQuery("?! -- ..."))
    }
}

package dev.vishistv.recall.storage

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test

class VectorCodecTest {

    @Test
    fun `floats round trip through bytes`() {
        val vector = floatArrayOf(0f, 1f, -1.5f, 3.4028235E38f, 1.4E-45f)
        assertArrayEquals(vector, vector.toLittleEndianBytes().toFloatArray(), 0f)
    }

    @Test
    fun `bytes are little endian float32`() {
        assertArrayEquals(byteArrayOf(0, 0, -128, 63), floatArrayOf(1f).toLittleEndianBytes())
    }

    @Test
    fun `text hash is stable sha256 hex`() {
        assertEquals("2cf24dba5fb0a30e26e83b2ac5b9e29e1b161e5c1fa7425e73043362938b9824", textHash("hello"))
        assertEquals(textHash("a"), textHash("a"))
    }

    @Test
    fun `metadata round trips through json`() {
        val metadata = mapOf("title" to "Notes \"quoted\"", "tags" to "a,b")
        assertEquals(metadata, metadata.toMetadataJson().toMetadata())
        assertEquals(emptyMap<String, String>(), emptyMap<String, String>().toMetadataJson().toMetadata())
    }
}

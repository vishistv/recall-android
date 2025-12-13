package dev.vishistv.recall.storage

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class RecallDaoTest {

    private val database = Room
        .inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), RecallDatabase::class.java)
        .build()
    private val dao = database.dao()

    @After
    fun close() {
        database.close()
    }

    @Test
    fun `inserted chunks come back in ordinal order with their embeddings`() = runTest {
        dao.upsertDocument(DocumentEntity("doc", "{}", 1L))
        val ids = dao.insertChunks(
            listOf(
                chunk("doc", 1, "second piece", floatArrayOf(0f, 1f)),
                chunk("doc", 0, "first piece", floatArrayOf(1f, 0f)),
            ),
        )

        val stored = dao.embeddingsOf("doc")

        assertEquals(listOf(ids[1], ids[0]), stored.map { it.id })
        assertArrayEquals(floatArrayOf(1f, 0f), stored[0].embedding.toFloatArray(), 0f)
        assertEquals(textHash("first piece"), stored[0].textHash)
    }

    @Test
    fun `fts match finds the chunk containing the term`() = runTest {
        dao.upsertDocument(DocumentEntity("doc", "{}", 1L))
        val ids = dao.insertChunks(
            listOf(
                chunk("doc", 0, "The quick brown fox", floatArrayOf(1f)),
                chunk("doc", 1, "Lazy dogs sleep all day", floatArrayOf(1f)),
            ),
        )

        val matches = dao.keywordMatches("\"fox\"")

        assertEquals(listOf(ids[0]), matches.map { it.chunkId })
        assertTrue(matches.single().matchInfo.isNotEmpty())
    }

    @Test
    fun `chunk rows join the document metadata`() = runTest {
        dao.upsertDocument(DocumentEntity("doc", """{"title":"Foxes"}""", 1L))
        val ids = dao.insertChunks(listOf(chunk("doc", 0, "The quick brown fox", floatArrayOf(1f))))

        val rows = dao.chunkRows(ids)

        assertEquals(listOf(ChunkRow(ids[0], "doc", 0, "The quick brown fox", """{"title":"Foxes"}""")), rows)
    }

    @Test
    fun `deleting a document removes its chunks and their fts rows`() = runTest {
        dao.upsertDocument(DocumentEntity("doc", "{}", 1L))
        dao.upsertDocument(DocumentEntity("other", "{}", 1L))
        dao.insertChunks(listOf(chunk("doc", 0, "The quick brown fox", floatArrayOf(1f))))
        dao.insertChunks(listOf(chunk("other", 0, "A fox of another colour", floatArrayOf(1f))))

        assertEquals(1, dao.deleteDocument("doc"))

        assertEquals(1, dao.countDocuments())
        assertEquals(1, dao.countChunks())
        assertEquals(listOf("other"), dao.chunkRows(dao.keywordMatches("\"fox\"").map { it.chunkId }).map { it.documentId })
    }

    @Test
    fun `upsert replaces the metadata of an existing document`() = runTest {
        dao.upsertDocument(DocumentEntity("doc", """{"v":"1"}""", 1L))
        dao.insertChunks(listOf(chunk("doc", 0, "text", floatArrayOf(1f))))

        dao.upsertDocument(DocumentEntity("doc", """{"v":"2"}""", 2L))

        assertEquals(1, dao.countDocuments())
        assertEquals("""{"v":"2"}""", dao.chunkRows(dao.embeddingsOf("doc").map { it.id }).single().metadataJson)
    }

    @Test
    fun `embeddings page forward by id`() = runTest {
        dao.upsertDocument(DocumentEntity("doc", "{}", 1L))
        val ids = dao.insertChunks((0 until 5).map { chunk("doc", it, "chunk $it", floatArrayOf(it.toFloat())) })

        val first = dao.embeddingsAfter(afterId = 0, limit = 2)
        val second = dao.embeddingsAfter(afterId = first.last().id, limit = 2)
        val third = dao.embeddingsAfter(afterId = second.last().id, limit = 2)

        assertEquals(ids, (first + second + third).map { it.id })
        assertTrue(dao.embeddingsAfter(afterId = third.last().id, limit = 2).isEmpty())
    }

    private fun chunk(documentId: String, ordinal: Int, text: String, vector: FloatArray) = ChunkEntity(
        documentId = documentId,
        ordinal = ordinal,
        text = text,
        textHash = textHash(text),
        embedding = vector.toLittleEndianBytes(),
    )
}

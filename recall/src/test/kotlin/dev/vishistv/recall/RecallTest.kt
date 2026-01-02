package dev.vishistv.recall

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import java.util.UUID
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class RecallTest {

    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val embedder = FakeEmbedder()
    private val opened = mutableListOf<Recall>()

    private val recipe = Document("recipe", "Apple pie with cinnamon and a flaky butter crust.", mapOf("kind" to "food"))
    private val travel = Document("travel", "Train timetable from Paris to Lyon, platform seven.", mapOf("kind" to "travel"))
    private val code = Document("code", "Kotlin coroutines cheat sheet for structured concurrency.", mapOf("kind" to "work"))

    @After
    fun closeAll() {
        opened.forEach { it.close() }
    }

    @Test
    fun `open on a fresh database reports empty stats and warms the embedder`() = runTest {
        val recall = open()

        assertEquals(IndexStats(documents = 0, chunks = 0, embedderId = "fake", dimensions = 16), recall.stats.value)
        assertEquals(1, embedder.embedded.size)
    }

    @Test
    fun `semantic search returns the closest chunk with a cosine score`() = runTest {
        val recall = open()
        recall.index(listOf(recipe, travel, code))

        val hits = recall.search("cinnamon apple crust", mode = SearchMode.Semantic)

        assertEquals("recipe", hits.first().documentId)
        assertEquals(recipe.text, hits.first().chunkText)
        assertEquals(0, hits.first().chunkIndex)
        assertEquals(recipe.metadata, hits.first().metadata)
        assertTrue(hits.first().score > 0f && hits.first().score <= 1f)
        assertTrue(hits.all { it.score >= 0f })
    }

    @Test
    fun `keyword search finds exact words only`() = runTest {
        val recall = open()
        recall.index(listOf(recipe, travel, code))

        assertEquals(listOf("travel"), recall.search("paris platform", mode = SearchMode.Keyword).map { it.documentId })
        assertTrue(recall.search("parisian", mode = SearchMode.Keyword).isEmpty())
        assertTrue(recall.search("?!", mode = SearchMode.Keyword).isEmpty())
    }

    @Test
    fun `hybrid ranks a document found by both retrievers first and reports fusion scores`() = runTest {
        val recall = open()
        recall.index(listOf(recipe, travel, code))

        val hits = recall.search("kotlin coroutines", mode = SearchMode.Hybrid)

        assertEquals("code", hits.first().documentId)
        assertEquals((1.0 / 61 + 1.0 / 61).toFloat(), hits.first().score, 1e-6f)
        assertTrue(hits.drop(1).all { it.score < hits.first().score })
    }

    @Test
    fun `re-indexing embeds only the chunks whose text changed`() = runTest {
        val recall = open(Chunking(maxChars = 40, overlapChars = 0))
        recall.index(Document("note", "First sentence stays the same. Second sentence will change."))
        assertEquals(2, recall.stats.value.chunks)
        embedder.embedded.clear()

        recall.index(Document("note", "First sentence stays the same. Second sentence is now different."))

        assertEquals(listOf("Second sentence is now different."), embedder.embedded)
        assertEquals(IndexStats(1, 2, "fake", 16), recall.stats.value)
        assertEquals(1, recall.search("different", mode = SearchMode.Keyword).size)
        assertTrue(recall.search("change", mode = SearchMode.Keyword).isEmpty())
    }

    @Test
    fun `re-indexing identical text embeds nothing and keeps search working`() = runTest {
        val recall = open()
        recall.index(recipe)
        embedder.embedded.clear()

        recall.index(recipe.copy(metadata = mapOf("kind" to "dessert")))

        assertTrue(embedder.embedded.isEmpty())
        assertEquals(mapOf("kind" to "dessert"), recall.search("apple pie", mode = SearchMode.Semantic).single().metadata)
    }

    @Test
    fun `the last document wins when a batch repeats an id`() = runTest {
        val recall = open()

        recall.index(listOf(recipe, recipe.copy(text = "Pear tart with almond cream.")))

        assertEquals(IndexStats(1, 1, "fake", 16), recall.stats.value)
        assertEquals("Pear tart with almond cream.", recall.search("pear", mode = SearchMode.Keyword).single().chunkText)
    }


    private suspend fun open(
        chunking: Chunking = Chunking(),
        groupByDocument: Boolean = true,
        cacheVectorsInMemory: Boolean = true,
        databaseName: String = "recall-${UUID.randomUUID()}.db",
    ): Recall {
        val config = RecallConfig(
            embedder = embedder,
            chunking = chunking,
            databaseName = databaseName,
            groupByDocument = groupByDocument,
            cacheVectorsInMemory = cacheVectorsInMemory,
        )
        return Recall.open(context, config).also { opened += it }
    }
}

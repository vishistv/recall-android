package dev.vishistv.recall

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import app.cash.turbine.test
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

    @Test
    fun `filter runs on metadata before the limit`() = runTest {
        val recall = open()
        recall.index(listOf(recipe, travel, code))

        val hits = recall.search("apple pie paris", limit = 1, mode = SearchMode.Hybrid) { it["kind"] == "travel" }

        assertEquals(listOf("travel"), hits.map { it.documentId })
    }

    @Test
    fun `grouping keeps the best chunk per document unless turned off`() = runTest {
        val text = (1..6).joinToString(" ") { "Sentence $it mentions apples and nothing else." }
        val grouped = open(Chunking(maxChars = 50, overlapChars = 0))
        grouped.index(Document("apples", text))
        val ungrouped = open(Chunking(maxChars = 50, overlapChars = 0), groupByDocument = false)
        ungrouped.index(Document("apples", text))

        assertEquals(1, grouped.search("apples", mode = SearchMode.Keyword).size)
        assertEquals(6, ungrouped.search("apples", mode = SearchMode.Keyword).size)
    }

    @Test
    fun `remove drops the document from every mode and unknown ids are ignored`() = runTest {
        val recall = open()
        recall.index(listOf(recipe, travel))

        recall.remove("travel")
        recall.remove("missing")

        assertEquals(IndexStats(1, 1, "fake", 16), recall.stats.value)
        assertTrue(recall.search("paris", mode = SearchMode.Keyword).isEmpty())
        assertEquals(listOf("recipe"), recall.search("train paris lyon", mode = SearchMode.Semantic).map { it.documentId })
        assertEquals(listOf("recipe"), recall.search("train paris lyon", mode = SearchMode.Hybrid).map { it.documentId })
    }

    @Test
    fun `clear empties the index`() = runTest {
        val recall = open()
        recall.index(listOf(recipe, travel, code))

        recall.clear()

        assertEquals(IndexStats(0, 0, "fake", 16), recall.stats.value)
        assertTrue(recall.search("apple", mode = SearchMode.Hybrid).isEmpty())
    }

    @Test
    fun `stats emit after every write`() = runTest {
        val recall = open()

        recall.stats.test {
            assertEquals(0, awaitItem().documents)
            recall.index(recipe)
            assertEquals(IndexStats(1, 1, "fake", 16), awaitItem())
            recall.index(travel)
            assertEquals(IndexStats(2, 2, "fake", 16), awaitItem())
            recall.remove("recipe")
            assertEquals(IndexStats(1, 1, "fake", 16), awaitItem())
        }
    }

    @Test
    fun `the index survives reopening with and without the vector cache`() = runTest {
        val name = "recall-${UUID.randomUUID()}.db"
        val first = open(databaseName = name)
        first.index(listOf(recipe, travel, code))
        val expected = first.search("cinnamon apple", mode = SearchMode.Semantic)
        first.close()

        val cached = open(databaseName = name)
        val scanned = open(databaseName = name, cacheVectorsInMemory = false)

        assertEquals(IndexStats(3, 3, "fake", 16), cached.stats.value)
        assertEquals(expected, cached.search("cinnamon apple", mode = SearchMode.Semantic))
        assertEquals(expected, scanned.search("cinnamon apple", mode = SearchMode.Semantic))
    }

    @Test
    fun `a document without text is stored with no chunks`() = runTest {
        val recall = open()

        recall.index(Document("empty", "   ", mapOf("kind" to "blank")))

        assertEquals(IndexStats(1, 0, "fake", 16), recall.stats.value)
        assertTrue(recall.search("anything").isEmpty())
    }

    @Test
    fun `blank queries and bad arguments are rejected up front`() = runTest {
        val recall = open()
        recall.index(recipe)

        assertTrue(recall.search("  ").isEmpty())
        assertTrue(runCatching { recall.search("apple", limit = 0) }.exceptionOrNull() is IllegalArgumentException)
        assertTrue(runCatching { recall.index(Document(" ", "text")) }.exceptionOrNull() is IllegalArgumentException)
    }

    @Test
    fun `calls after close fail loudly`() = runTest {
        val recall = open()
        recall.close()

        assertTrue(runCatching { recall.search("apple") }.exceptionOrNull() is IllegalStateException)
        assertTrue(runCatching { recall.index(recipe) }.exceptionOrNull() is IllegalStateException)
    }

    @Test
    fun `an embedder that lies about its dimensions fails at open`() = runTest {
        val liar = object : Embedder {
            override val id = "liar"
            override val dimensions = 32
            override suspend fun embed(texts: List<String>) = texts.map { FloatArray(8) }
        }

        val failure = runCatching { Recall.open(context, RecallConfig(liar, databaseName = "liar.db")) }.exceptionOrNull()

        assertTrue(failure is RecallException.DimensionMismatch)
        assertEquals(32, (failure as RecallException.DimensionMismatch).expected)
        assertEquals(8, failure.actual)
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

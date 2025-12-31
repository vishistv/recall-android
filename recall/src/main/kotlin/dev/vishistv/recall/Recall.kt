package dev.vishistv.recall

import android.content.Context
import androidx.room.withTransaction
import dev.vishistv.recall.chunking.Chunk
import dev.vishistv.recall.chunking.Chunker
import dev.vishistv.recall.search.ScoredChunk
import dev.vishistv.recall.search.TopK
import dev.vishistv.recall.search.VectorIndex
import dev.vishistv.recall.search.bestChunkPerDocument
import dev.vishistv.recall.search.bm25Score
import dev.vishistv.recall.search.dot
import dev.vishistv.recall.search.ftsQuery
import dev.vishistv.recall.search.reciprocalRankFusion
import dev.vishistv.recall.storage.ChunkEntity
import dev.vishistv.recall.storage.DocumentEntity
import dev.vishistv.recall.storage.RecallDao
import dev.vishistv.recall.storage.RecallDatabase
import dev.vishistv.recall.storage.StoredEmbedding
import dev.vishistv.recall.storage.textHash
import dev.vishistv.recall.storage.toFloatArray
import dev.vishistv.recall.storage.toLittleEndianBytes
import dev.vishistv.recall.storage.toMetadata
import dev.vishistv.recall.storage.toMetadataJson
import java.util.concurrent.locks.ReentrantReadWriteLock
import kotlin.concurrent.read
import kotlin.concurrent.write
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * On-device semantic and keyword search over your own text.
 *
 * Open one instance per database with [open], feed it [Document]s with [index], and query it with [search].
 * Everything runs on [Dispatchers.IO] apart from embedding, which the configured [Embedder] schedules itself.
 * Writes are serialized; searches run concurrently with each other and with writes. Close the instance when
 * done. The embedder is owned by the caller and is not closed here.
 */
public class Recall private constructor(
    private val config: RecallConfig,
    private val database: RecallDatabase,
    private val vectors: VectorIndex?,
    initialStats: IndexStats,
) : AutoCloseable {

    private val dao: RecallDao = database.dao()
    private val embedder: Embedder = config.embedder
    private val chunker = Chunker(config.chunking.maxChars, config.chunking.overlapChars)
    private val writes = Mutex()
    private val vectorLock = ReentrantReadWriteLock()
    private val mutableStats = MutableStateFlow(initialStats)

    @Volatile
    private var closed = false

    /** Live counts for the index. Updated after every successful write. */
    public val stats: StateFlow<IndexStats> = mutableStats.asStateFlow()

    /** Indexes or replaces one document. See [index] for the batch form. */
    public suspend fun index(document: Document) {
        index(listOf(document))
    }

    /**
     * Indexes or replaces every document in one write. A document that already exists is re-chunked, and only
     * chunks whose text changed are embedded again. When an id appears more than once the last one wins.
     */
    public suspend fun index(documents: List<Document>) {
        ensureOpen()
        if (documents.isEmpty()) return
        val unique = documents.associateBy { it.id }.values.toList()
        unique.forEach { require(it.id.isNotBlank()) { "Document id must not be blank" } }
        withContext(Dispatchers.IO) {
            writes.withLock {
                val prepared = unique.map { document -> prepare(document) }
                val fresh = embedMissing(prepared)
                val changes = database.withTransaction { prepared.map { store(it, fresh) } }
                vectorLock.write {
                    for (change in changes) {
                        change.removed.forEach { vectors?.remove(it) }
                        change.added.forEach { (id, vector) -> vectors?.add(id, vector) }
                    }
                }
                refreshStats()
            }
        }
    }

    /** Removes a document and its chunks. Unknown ids are ignored. */
    public suspend fun remove(documentId: String) {
        ensureOpen()
        withContext(Dispatchers.IO) {
            writes.withLock {
                val stale = dao.embeddingsOf(documentId).map { it.id }
                if (dao.deleteDocument(documentId) == 0) return@withLock
                vectorLock.write { stale.forEach { vectors?.remove(it) } }
                refreshStats()
            }
        }
    }

    /**
     * Finds the chunks closest to [query].
     *
     * [SearchMode.Semantic] scores are cosine similarities clamped to 0 to 1. [SearchMode.Keyword] scores are
     * BM25 values from the full text index. [SearchMode.Hybrid] takes the top 50 of each, fuses them with
     * reciprocal rank fusion (k = 60), and reports the fusion score, so hybrid scores are small numbers that
     * only make sense relative to each other. [filter] sees each hit's metadata after retrieval and before
     * [limit] is applied. With [RecallConfig.groupByDocument] only the best chunk of each document is kept.
     */
    public suspend fun search(
        query: String,
        limit: Int = 10,
        mode: SearchMode = SearchMode.Hybrid,
        filter: ((Map<String, String>) -> Boolean)? = null,
    ): List<Hit> {
        ensureOpen()
        require(limit > 0) { "limit must be positive, was $limit" }
        if (query.isBlank()) return emptyList()
        return withContext(Dispatchers.IO) {
            val depth = maxOf(limit, CANDIDATES)
            val ranked = when (mode) {
                SearchMode.Semantic -> semantic(query, depth)
                SearchMode.Keyword -> keyword(query, depth)
                SearchMode.Hybrid -> reciprocalRankFusion(
                    listOf(semantic(query, depth).map { it.chunkId }, keyword(query, depth).map { it.chunkId }),
                    k = FUSION_K,
                )
            }
            val rows = dao.chunkRows(ranked.map { it.chunkId }).associateBy { it.id }
            val metadataByJson = HashMap<String, Map<String, String>>()
            var hits = ranked.mapNotNull { scored ->
                val row = rows[scored.chunkId] ?: return@mapNotNull null
                val metadata = metadataByJson.getOrPut(row.metadataJson) { row.metadataJson.toMetadata() }
                Hit(row.documentId, row.text, row.ordinal, scored.score, metadata)
            }
            if (filter != null) hits = hits.filter { filter(it.metadata) }
            if (config.groupByDocument) hits = bestChunkPerDocument(hits)
            hits.take(limit)
        }
    }

    /** Removes every document. */
    public suspend fun clear() {
        ensureOpen()
        withContext(Dispatchers.IO) {
            writes.withLock {
                dao.deleteAllDocuments()
                vectorLock.write { vectors?.clear() }
                refreshStats()
            }
        }
    }

    override fun close() {
        if (closed) return
        closed = true
        database.close()
    }

    private suspend fun prepare(document: Document): Prepared {
        val chunks = chunker.chunk(document.text)
        return Prepared(document, chunks, chunks.map { textHash(it.text) }, dao.embeddingsOf(document.id))
    }

    private suspend fun embedMissing(prepared: List<Prepared>): Map<String, FloatArray> {
        val pending = LinkedHashMap<String, String>()
        for (item in prepared) {
            val known = item.existing.mapTo(HashSet()) { it.textHash }
            item.chunks.forEachIndexed { i, chunk ->
                val hash = item.hashes[i]
                if (hash !in known) pending.putIfAbsent(hash, chunk.text)
            }
        }
        return pending.keys.zip(embed(pending.values.toList())).toMap()
    }

    private suspend fun store(item: Prepared, fresh: Map<String, FloatArray>): Change {
        val reusable = HashMap<String, ByteArray>()
        item.existing.forEach { reusable.putIfAbsent(it.textHash, it.embedding) }
        val entities = item.chunks.mapIndexed { i, chunk ->
            val hash = item.hashes[i]
            ChunkEntity(
                documentId = item.document.id,
                ordinal = chunk.index,
                text = chunk.text,
                textHash = hash,
                embedding = reusable[hash] ?: fresh.getValue(hash).toLittleEndianBytes(),
            )
        }
        dao.upsertDocument(
            DocumentEntity(item.document.id, item.document.metadata.toMetadataJson(), System.currentTimeMillis()),
        )
        dao.deleteChunksOf(item.document.id)
        val ids = dao.insertChunks(entities)
        val added = if (vectors == null) emptyList() else ids.zip(entities.map { it.embedding.toFloatArray() })
        return Change(removed = item.existing.map { it.id }, added = added)
    }

    private suspend fun semantic(query: String, depth: Int): List<ScoredChunk> {
        val vector = embed(listOf(query)).single()
        val nearest = if (vectors != null) vectorLock.read { vectors.topK(vector, depth) } else scan(vector, depth)
        return nearest.map { it.copy(score = it.score.coerceIn(0f, 1f)) }
    }

    private suspend fun scan(query: FloatArray, depth: Int): List<ScoredChunk> {
        val top = TopK(depth)
        forEachStoredEmbedding(dao) { top.offer(it.id, dot(it.embedding.toFloatArray(), 0, query)) }
        return top.toList()
    }

    private suspend fun keyword(query: String, depth: Int): List<ScoredChunk> {
        val match = ftsQuery(query) ?: return emptyList()
        val top = TopK(depth)
        for (hit in dao.keywordMatches(match)) top.offer(hit.chunkId, bm25Score(hit.matchInfo))
        return top.toList()
    }

    private suspend fun embed(texts: List<String>): List<FloatArray> {
        if (texts.isEmpty()) return emptyList()
        val result = embedder.embed(texts)
        check(result.size == texts.size) { "Embedder returned ${result.size} vectors for ${texts.size} texts" }
        result.forEach {
            if (it.size != embedder.dimensions) throw RecallException.DimensionMismatch(embedder.dimensions, it.size)
        }
        return result
    }

    private suspend fun refreshStats() {
        mutableStats.value = IndexStats(dao.countDocuments(), dao.countChunks(), embedder.id, embedder.dimensions)
    }

    private fun ensureOpen() = check(!closed) { "Recall is closed" }

    private class Prepared(
        val document: Document,
        val chunks: List<Chunk>,
        val hashes: List<String>,
        val existing: List<StoredEmbedding>,
    )

    private class Change(
        val removed: List<Long>,
        val added: List<Pair<Long, FloatArray>>,
    )

    public companion object {
        private const val CANDIDATES = 50
        private const val FUSION_K = 60
        private const val PAGE_SIZE = 512
        private const val WARM_UP_TEXT = "warm up"

        /**
         * Opens or creates the index stored under [RecallConfig.databaseName], loads vectors into memory when
         * [RecallConfig.cacheVectorsInMemory] is set, and runs one embedding so the model is warm before the
         * first real call. An embedder whose vectors do not match its declared dimensions fails here.
         */
        public suspend fun open(context: Context, config: RecallConfig): Recall = withContext(Dispatchers.IO) {
            val database = RecallDatabase.open(context.applicationContext, config.databaseName)
            val dao = database.dao()
            val vectors = if (config.cacheVectorsInMemory) VectorIndex(config.embedder.dimensions) else null
            if (vectors != null) forEachStoredEmbedding(dao) { vectors.add(it.id, it.embedding.toFloatArray()) }
            val stats = IndexStats(
                documents = dao.countDocuments(),
                chunks = dao.countChunks(),
                embedderId = config.embedder.id,
                dimensions = config.embedder.dimensions,
            )
            Recall(config, database, vectors, stats).also { recall -> recall.embed(listOf(WARM_UP_TEXT)) }
        }

        private suspend inline fun forEachStoredEmbedding(dao: RecallDao, action: (StoredEmbedding) -> Unit) {
            var after = 0L
            while (true) {
                val page = dao.embeddingsAfter(after, PAGE_SIZE)
                if (page.isEmpty()) return
                page.forEach(action)
                after = page.last().id
            }
        }
    }
}

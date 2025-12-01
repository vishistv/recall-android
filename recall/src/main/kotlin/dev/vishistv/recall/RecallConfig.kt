package dev.vishistv.recall

/**
 * @property embedder produces the vectors. The only component that knows about a model.
 * @property databaseName name of the SQLite file kept in the app's database directory.
 * @property groupByDocument when true a search returns only the best chunk of each document.
 * @property cacheVectorsInMemory when true all vectors are held in RAM for search; when false they are
 * streamed from SQLite in blocks, which is slower but bounded in memory.
 */
public data class RecallConfig(
    val embedder: Embedder,
    val chunking: Chunking = Chunking(),
    val databaseName: String = "recall.db",
    val groupByDocument: Boolean = true,
    val cacheVectorsInMemory: Boolean = true,
)

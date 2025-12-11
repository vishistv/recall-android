package dev.vishistv.recall.storage

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Upsert

@Dao
internal interface RecallDao {

    @Upsert
    suspend fun upsertDocument(document: DocumentEntity)

    @Query("DELETE FROM documents WHERE id = :id")
    suspend fun deleteDocument(id: String): Int

    @Query("DELETE FROM documents")
    suspend fun deleteAllDocuments()

    @Query("SELECT COUNT(*) FROM documents")
    suspend fun countDocuments(): Int

    @Query("SELECT COUNT(*) FROM chunks")
    suspend fun countChunks(): Int

    @Insert
    suspend fun insertChunks(chunks: List<ChunkEntity>): List<Long>

    @Query("DELETE FROM chunks WHERE documentId = :documentId")
    suspend fun deleteChunksOf(documentId: String)

    @Query("SELECT id, textHash, embedding FROM chunks WHERE documentId = :documentId ORDER BY ordinal")
    suspend fun embeddingsOf(documentId: String): List<StoredEmbedding>

    @Query("SELECT id, textHash, embedding FROM chunks WHERE id > :afterId ORDER BY id LIMIT :limit")
    suspend fun embeddingsAfter(afterId: Long, limit: Int): List<StoredEmbedding>

    @Query(
        "SELECT chunks.id, chunks.documentId, chunks.ordinal, chunks.text, documents.metadataJson " +
            "FROM chunks JOIN documents ON documents.id = chunks.documentId WHERE chunks.id IN (:ids)",
    )
    suspend fun chunkRows(ids: List<Long>): List<ChunkRow>

    @Query("SELECT rowid AS chunkId, matchinfo(chunks_fts, 'pcnalx') AS matchInfo FROM chunks_fts WHERE chunks_fts MATCH :query")
    suspend fun keywordMatches(query: String): List<KeywordMatch>
}

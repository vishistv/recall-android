package dev.vishistv.recall.storage

import androidx.room.Entity
import androidx.room.Fts4
import androidx.room.FtsOptions

/** External content FTS table over [ChunkEntity.text], kept in sync by the triggers Room generates. */
@Fts4(contentEntity = ChunkEntity::class, tokenizer = FtsOptions.TOKENIZER_UNICODE61)
@Entity(tableName = "chunks_fts")
internal data class ChunkFts(
    val text: String,
)

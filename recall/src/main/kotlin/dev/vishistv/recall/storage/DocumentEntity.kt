package dev.vishistv.recall.storage

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "documents")
internal data class DocumentEntity(
    @PrimaryKey val id: String,
    val metadataJson: String,
    val updatedAt: Long,
)

package dev.vishistv.recall.storage

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [DocumentEntity::class, ChunkEntity::class, ChunkFts::class],
    version = 1,
    exportSchema = false,
)
internal abstract class RecallDatabase : RoomDatabase() {

    abstract fun dao(): RecallDao

    companion object {
        fun open(context: Context, name: String): RecallDatabase =
            Room.databaseBuilder(context, RecallDatabase::class.java, name).build()
    }
}

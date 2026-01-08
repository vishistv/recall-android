package dev.vishistv.recall.sample

import android.content.Context
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json

/** Keeps the notes themselves in a JSON file. Recall only holds the index, not the source of truth. */
class NotesStore(context: Context) {

    private val file = File(context.filesDir, "notes.json")
    private val serializer = ListSerializer(Note.serializer())

    suspend fun load(): List<Note> = withContext(Dispatchers.IO) {
        if (file.isFile) Json.decodeFromString(serializer, file.readText()) else seedNotes.also { save(it) }
    }

    suspend fun save(notes: List<Note>) = withContext(Dispatchers.IO) {
        file.writeText(Json.encodeToString(serializer, notes))
    }
}

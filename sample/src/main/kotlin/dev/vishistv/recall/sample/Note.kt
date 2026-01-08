package dev.vishistv.recall.sample

import dev.vishistv.recall.Document
import kotlinx.serialization.Serializable

@Serializable
data class Note(
    val id: String,
    val title: String,
    val body: String,
    val topic: Topic,
)

@Serializable
enum class Topic(val label: String) {
    Recipes("Recipes"),
    Travel("Travel"),
    Work("Work"),
    Code("Code"),
}

/** The title goes in as the first line so it is searchable and lands in the first chunk. */
fun Note.toDocument(): Document = Document(
    id = id,
    text = "$title\n$body",
    metadata = mapOf(METADATA_TITLE to title, METADATA_TOPIC to topic.name),
)

const val METADATA_TITLE = "title"
const val METADATA_TOPIC = "topic"

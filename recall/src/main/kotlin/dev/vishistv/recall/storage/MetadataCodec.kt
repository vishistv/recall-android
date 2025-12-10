package dev.vishistv.recall.storage

import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

private val serializer = MapSerializer(String.serializer(), String.serializer())

internal fun Map<String, String>.toMetadataJson(): String = Json.encodeToString(serializer, this)

internal fun String.toMetadata(): Map<String, String> = Json.decodeFromString(serializer, this)

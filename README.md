# Recall

[![CI](https://github.com/vishistv/recall-android/actions/workflows/ci.yml/badge.svg)](https://github.com/vishistv/recall-android/actions/workflows/ci.yml)

On-device semantic search for Android: chunk your text, embed it with a small sentence-transformer through ONNX Runtime, store the vectors in SQLite, and answer "find things that mean X" in milliseconds with no network.

## Why this exists

Every app that holds notes, messages, or documents eventually wants search that understands meaning, not
just spelling. The usual answer is a server and an embeddings API, which means accounts, latency, cost, and
shipping private text off the device. Recall keeps the whole pipeline local: a hand-written WordPiece
tokenizer, a 23 MB quantized MiniLM model running through ONNX Runtime, vectors in a Room database, SQLite
full text search for exact matches, and reciprocal rank fusion to combine the two. It sits behind a five
method API and the whole thing is tested without the model present, so the interesting parts have real
coverage.

## Features

- Semantic, keyword, and hybrid search over your own documents, all offline.
- Sentence aware chunking with overlap, so a match near a boundary is not lost.
- Upserts that only re-embed chunks whose text actually changed.
- Vectors held in memory for search, or streamed from SQLite when memory matters more than speed.
- Metadata stored with each document, returned with every hit, and available to a post-retrieval filter.
- `StateFlow` of index statistics.
- A model download helper with progress, SHA-256 verification, and atomic replacement.
- The embedder is an interface. Bring your own model, or a fake for tests.
- Kotlin coroutines throughout. No callbacks, no RxJava, no reflection.

## Installation

Add JitPack in `settings.gradle.kts`:

```kotlin
dependencyResolutionManagement {
    repositories {
        google()
        mavenCentral()
        maven("https://jitpack.io")
    }
}
```

Then depend on the library:

```kotlin
dependencies {
    implementation("com.github.vishistv:recall-android:0.1.0")
}
```

Minimum SDK is 24. The library pulls in `onnxruntime-android`, which adds native code to your app. See
[size and speed](#size-and-speed) below before shipping.

## Quick start

```kotlin
val models = File(context.filesDir, "models")
val model = ModelSource.Download(
    url = "https://huggingface.co/Xenova/all-MiniLM-L6-v2/resolve/main/onnx/model_quantized.onnx",
    destination = File(models, "all-MiniLM-L6-v2.onnx"),
)
val vocab = ModelSource.Download(
    url = "https://huggingface.co/Xenova/all-MiniLM-L6-v2/resolve/main/vocab.txt",
    destination = File(models, "vocab.txt"),
)

// Once, on first launch. Emits Progress, then Done or Failed.
ModelDownloader.ensure(model).collect { state -> /* show progress */ }
ModelDownloader.ensure(vocab).collect { state -> /* show progress */ }

val embedder = OnnxEmbedder(context, model, vocab)
val recall = Recall.open(context, RecallConfig(embedder))

recall.index(Document("note-1", "Feed the sourdough starter every morning.", mapOf("kind" to "recipe")))
recall.index(Document("note-2", "Trains to Lyon leave from Gare de Lyon.", mapOf("kind" to "travel")))

val hits = recall.search("bread baking routine")
hits.first().documentId // "note-1", found by meaning rather than shared words

recall.close()
embedder.close()
```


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
    implementation("com.github.vishistv.recall-android:recall:0.1.0")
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

## How it works

Indexing:

```
text -> Chunker -> chunks -> WordPieceTokenizer -> token ids -> ONNX model -> mean pooling
     -> L2 normalize -> float32 vectors -> SQLite (Room) + FTS4 table + in-memory matrix
```

Searching:

```
query -> embed -> dot product against every vector -> top 50 by cosine   \
                                                                           -> reciprocal rank fusion -> filter -> group -> limit
query -> escape -> FTS4 MATCH -> BM25 from matchinfo -> top 50 by score  /
```

The pieces, each its own small class:

- `WordPieceTokenizer` loads `vocab.txt` and implements BERT basic tokenization (lowercase, strip accents,
  split punctuation, isolate CJK characters) followed by greedy longest match WordPiece.
- `OnnxEmbedder` owns one `OrtSession` on a dedicated thread, runs batches of up to 16 texts, and pools the
  `last_hidden_state` output under the attention mask.
- `Chunker` groups whole sentences up to `maxChars`, carries the tail of the previous chunk into the next one,
  and splits sentences that are too long at whitespace.
- Room stores `documents`, `chunks` (with the embedding as a little-endian float32 blob), and an external
  content FTS4 table over the chunk text.
- `VectorIndex` is a brute force scan over a contiguous `FloatArray` with a bounded min-heap for the top k.
- Reciprocal rank fusion with `k = 60` merges the two ranked lists in hybrid mode.

## API overview

```kotlin
public class Recall : AutoCloseable {
    public companion object {
        public suspend fun open(context: Context, config: RecallConfig): Recall
    }
    public suspend fun index(document: Document)
    public suspend fun index(documents: List<Document>)
    public suspend fun remove(documentId: String)
    public suspend fun search(
        query: String,
        limit: Int = 10,
        mode: SearchMode = SearchMode.Hybrid,
        filter: ((Map<String, String>) -> Boolean)? = null,
    ): List<Hit>
    public suspend fun clear()
    public val stats: StateFlow<IndexStats>
}
```

`index` is an upsert. Re-indexing a document removes its old chunks, chunks the new text, and only embeds
chunks whose text hash changed. If the same id appears twice in one list, the last one wins.

```kotlin
recall.search("kotlin flows", mode = SearchMode.Semantic)   // cosine similarity, 0 to 1
recall.search("kotlin flows", mode = SearchMode.Keyword)    // BM25 over FTS4, exact words only
recall.search("kotlin flows", mode = SearchMode.Hybrid)     // fusion of the two, default
recall.search("kotlin flows", limit = 5) { it["kind"] == "code" }
```

What the score in a `Hit` means depends on the mode:

- `Semantic`: cosine similarity between the query and the chunk, clamped to 0 to 1.
- `Keyword`: a BM25 score computed from FTS4's `matchinfo`. Higher is better, no fixed range.
- `Hybrid`: the reciprocal rank fusion score, `sum(1 / (60 + rank))` across the two lists. A chunk that is
  first in both lists scores about 0.033; a chunk that appears in only one list scores at most 0.016. Use it
  to order results, not to judge relevance in absolute terms.

`filter` runs after retrieval on each hit's metadata and before `limit` is applied, so it never costs an
extra database query. With `groupByDocument` (the default) only the best chunk of each document is returned.

`stats` reports document and chunk counts along with the embedder id and its dimensions, and emits after
every write.

`ModelDownloader.ensure(source)` returns a `Flow<DownloadState>`. It streams to a temporary file, checks the
SHA-256 when one was given, and renames into place, so a destination that exists is always complete. A
destination that already exists with the right hash is not downloaded again.

Errors you can act on are subclasses of `RecallException`: `ModelMissing`, `ChecksumMismatch`,
`DownloadFailed`, and `DimensionMismatch`. Misuse (blank ids, a closed instance) fails with the usual
`IllegalArgumentException` and `IllegalStateException`.

## Configuration and customization

```kotlin
RecallConfig(
    embedder = embedder,
    chunking = Chunking(maxChars = 600, overlapChars = 80),
    databaseName = "recall.db",
    groupByDocument = true,
    cacheVectorsInMemory = true,
)
```

- `chunking`: chunks never exceed `maxChars`. The overlap is carried over only when the next sentence still
  fits beside it, and it is cut back to a word boundary.
- `databaseName`: one `Recall` per database. Use different names for different indexes.
- `cacheVectorsInMemory`: on, every vector lives in RAM (1.5 KB per chunk at 384 dimensions) and a search is
  one pass over a `FloatArray`. Off, semantic search pages through SQLite in blocks of 512 chunks, which is
  slower but bounded in memory.

`OnnxEmbedder` takes `maxTokens` (default 256), an `id` reported through `stats`, and the `dimensions` the
model produces (default 384, checked against the model when it loads). It works with any BERT style export
that takes `input_ids`, `attention_mask`, and optionally `token_type_ids` and returns `last_hidden_state`.
KleidiAI kernels are turned off in the session options because the Android emulator on Apple silicon
advertises SME without being able to execute it, which crashes session creation; the plain NEON kernels are
plenty for a model this size.

### Plugging in a different embedder

`Embedder` is the only part of Recall that knows about a model:

```kotlin
public interface Embedder {
    public val id: String
    public val dimensions: Int
    public suspend fun embed(texts: List<String>): List<FloatArray>
}
```

Return one L2 normalized vector per input, in order, each `dimensions` long. Anything that satisfies that
works: a different ONNX model through `OnnxEmbedder` with a different `vocab.txt`, a TFLite model, a remote
API, or a deterministic fake. The library's own end-to-end tests run against a fake that hashes words into
random directions, which is how the whole pipeline is tested on the JVM without a model.

## Size and speed

- Model: `all-MiniLM-L6-v2` int8, 22.9 MB on disk plus a 232 KB vocabulary. Downloaded once by your app,
  never bundled in the library.
- ONNX Runtime: the `onnxruntime-android` package carries native code for four ABIs. Installed size grows by
  about 32 MB for arm64-v8a alone (23 MB for armeabi-v7a), roughly 12 MB per ABI over the wire once the
  store compresses it. Ship an App Bundle or split by ABI so a device only downloads its own.
- Recall itself: the AAR is a few hundred kilobytes and depends on Room and kotlinx-serialization.

Measured on the Android emulator (API 36, arm64 system image, Apple M-series host), so a mid range phone
will be somewhat slower and a flagship similar or faster:

| Operation | Time |
| --- | --- |
| Open: create the ONNX session and run one warm-up embedding | 0.8 to 0.9 s |
| Index 22 notes (22 chunks, all new) | 1.09 s, about 50 ms per chunk |
| Re-index the same notes unchanged | 64 ms, no embedding at all |
| Keyword search | 2 to 9 ms |
| Semantic search, warm | 6 to 20 ms including the query embedding |
| Semantic search, first query after a pause | 60 to 130 ms |
| Hybrid search, warm | 6 to 20 ms |

Search time is dominated by embedding the query. The vector scan itself is a few microseconds per chunk.

## Sample app

`sample/` is a notes app that exercises every public feature: a first-launch download screen with a
progress bar, about twenty seeded notes on recipes, travel, work, and code, a search bar with a segmented
control for the three modes, topic chips that map to the metadata `filter`, results with the matched chunk
(query terms in bold), the score, and the search latency, an editor that indexes on save and removes on
delete, and a reset action that clears and reseeds the index. The APK is split by ABI because of the ONNX
Runtime native libraries.

```
./gradlew :sample:installDebug
```

Try "vacation in japan" (matches "Kyoto in November" by meaning), "version control" (matches the git
note), or "paris" in keyword mode.

## Roadmap

1. `observeSearch(query, mode)` returning a Flow that re-runs when the index changes.
2. Multilingual embedder configuration with `paraphrase-multilingual-MiniLM-L12-v2`.
3. An HNSW index option for indexes above 100k chunks, with a benchmark comparing it to brute force.
4. Cross-encoder reranking of the top 20 hits as an optional stage.
5. Store the embedder id with the index and rebuild automatically when the model changes.

## License

Apache License 2.0. See [LICENSE](LICENSE).

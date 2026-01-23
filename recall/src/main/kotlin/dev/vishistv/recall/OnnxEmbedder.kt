package dev.vishistv.recall

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import ai.onnxruntime.TensorInfo
import android.content.Context
import dev.vishistv.recall.embedding.meanPool
import dev.vishistv.recall.tokenizer.WordPieceTokenizer
import java.io.FileInputStream
import java.io.InputStream
import java.nio.LongBuffer
import java.util.concurrent.Executors
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.withContext

/**
 * Embeds text with a BERT style sentence-transformer exported to ONNX, such as `all-MiniLM-L6-v2`.
 *
 * The model expects `input_ids`, `attention_mask`, and `token_type_ids` and produces `last_hidden_state`,
 * which is mean pooled under the attention mask and L2 normalized. The session is created on first use on a
 * dedicated thread, so the first call pays the model load. Call [close] when done; closing a [Recall] does not
 * close the embedder it was given.
 *
 * @param maxTokens longest token sequence fed to the model. Longer texts are truncated.
 * @param id name reported through [IndexStats]. Change it when pointing at a different model.
 * @param dimensions vector length the model produces. Checked against the model when it loads.
 */
public class OnnxEmbedder(
    context: Context,
    private val model: ModelSource,
    private val vocab: ModelSource,
    private val maxTokens: Int = DEFAULT_MAX_TOKENS,
    override val id: String = DEFAULT_ID,
    override val dimensions: Int = DEFAULT_DIMENSIONS,
) : Embedder, AutoCloseable {

    private val context = context.applicationContext
    private val executor = Executors.newSingleThreadExecutor { runnable -> Thread(runnable, "recall-onnx") }
    private val dispatcher = executor.asCoroutineDispatcher()

    @Volatile
    private var closed = false

    // Only touched on the executor thread.
    private var loaded: Loaded? = null

    override suspend fun embed(texts: List<String>): List<FloatArray> {
        if (texts.isEmpty()) return emptyList()
        check(!closed) { "OnnxEmbedder is closed" }
        return withContext(dispatcher) {
            val session = loaded ?: load().also { loaded = it }
            texts.chunked(BATCH_SIZE).flatMap { batch -> session.embed(batch) }
        }
    }

    override fun close() {
        if (closed) return
        closed = true
        executor.execute {
            loaded?.close()
            loaded = null
        }
        executor.shutdown()
    }

    private fun load(): Loaded {
        val tokenizer = open(vocab).use { WordPieceTokenizer.load(it, maxTokens) }
        val environment = OrtEnvironment.getEnvironment()
        val session = OrtSession.SessionOptions().use { options ->
            options.setIntraOpNumThreads(INTRA_OP_THREADS)
            // KleidiAI probes SME at load time, which raises SIGILL on emulators that advertise SME but cannot
            // run it. The plain NEON kernels are more than fast enough for a model this small.
            options.addConfigEntry(DISABLE_KLEIDIAI_KEY, "1")
            when (model) {
                is ModelSource.Asset -> environment.createSession(open(model).use { it.readBytes() }, options)
                is ModelSource.File -> environment.createSession(existing(model, model.file).absolutePath, options)
                is ModelSource.Download ->
                    environment.createSession(existing(model, model.destination).absolutePath, options)
            }
        }
        val actual = (session.outputInfo.values.first().info as TensorInfo).shape.last().toInt()
        if (actual != dimensions) {
            session.close()
            throw RecallException.DimensionMismatch(expected = dimensions, actual = actual)
        }
        return Loaded(environment, session, tokenizer)
    }

    private fun open(source: ModelSource): InputStream = when (source) {
        is ModelSource.Asset -> context.assets.open(source.path)
        is ModelSource.File -> FileInputStream(existing(source, source.file))
        is ModelSource.Download -> FileInputStream(existing(source, source.destination))
    }

    private fun existing(source: ModelSource, file: java.io.File): java.io.File {
        if (!file.isFile) throw RecallException.ModelMissing(source)
        return file
    }

    private inner class Loaded(
        private val environment: OrtEnvironment,
        private val session: OrtSession,
        private val tokenizer: WordPieceTokenizer,
    ) : AutoCloseable {
        // Some exports of the same architecture leave token_type_ids out, so only feed what the model declares.
        private val wantsTokenTypes = "token_type_ids" in session.inputNames

        fun embed(batch: List<String>): List<FloatArray> {
            val encoded = tokenizer.encode(batch)
            val shape = longArrayOf(encoded.batchSize.toLong(), encoded.sequenceLength.toLong())
            return OnnxTensor.createTensor(environment, LongBuffer.wrap(encoded.inputIds), shape).use { ids ->
                OnnxTensor.createTensor(environment, LongBuffer.wrap(encoded.attentionMask), shape).use { mask ->
                    OnnxTensor.createTensor(environment, LongBuffer.wrap(encoded.tokenTypeIds), shape).use { types ->
                        val inputs = buildMap {
                            put("input_ids", ids)
                            put("attention_mask", mask)
                            if (wantsTokenTypes) put("token_type_ids", types)
                        }
                        session.run(inputs).use { result ->
                            val buffer = (result[0] as OnnxTensor).floatBuffer
                            val hidden = FloatArray(buffer.remaining())
                            buffer.get(hidden)
                            meanPool(hidden, encoded.attentionMask, encoded.batchSize, encoded.sequenceLength, dimensions)
                        }
                    }
                }
            }
        }

        override fun close() {
            session.close()
            environment.close()
        }
    }

    public companion object {
        public const val DEFAULT_ID: String = "all-MiniLM-L6-v2"
        public const val DEFAULT_DIMENSIONS: Int = 384
        public const val DEFAULT_MAX_TOKENS: Int = 256
        private const val BATCH_SIZE = 16
        private const val INTRA_OP_THREADS = 2
        private const val DISABLE_KLEIDIAI_KEY = "mlas.disable_kleidiai"
    }
}

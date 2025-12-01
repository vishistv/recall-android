package dev.vishistv.recall.tokenizer

import java.io.InputStream

/** Greedy longest match WordPiece over a BERT vocabulary, producing `[CLS] ... [SEP]` sequences. */
internal class WordPieceTokenizer(
    private val vocab: Map<String, Int>,
    private val maxTokens: Int,
) {
    private val clsId = specialId("[CLS]")
    private val sepId = specialId("[SEP]")
    private val padId = specialId("[PAD]")
    private val unkId = specialId("[UNK]")

    init {
        require(maxTokens >= MIN_TOKENS) { "maxTokens must be at least $MIN_TOKENS, was $maxTokens" }
    }

    /** Token ids for one text, wrapped in `[CLS]` and `[SEP]` and truncated to `maxTokens`. */
    fun tokenize(text: String): IntArray {
        val budget = maxTokens - 2
        val pieces = ArrayList<Int>()
        for (word in BasicTokenizer.tokenize(text)) {
            wordPiece(word, pieces)
            if (pieces.size >= budget) break
        }
        val kept = minOf(pieces.size, budget)
        val ids = IntArray(kept + 2)
        ids[0] = clsId
        for (i in 0 until kept) ids[i + 1] = pieces[i]
        ids[kept + 1] = sepId
        return ids
    }

    /** Tokenizes every text and pads the batch to its longest sequence with `[PAD]` and a zero mask. */
    fun encode(texts: List<String>): EncodedBatch {
        require(texts.isNotEmpty()) { "Cannot encode an empty batch" }
        val sequences = texts.map(::tokenize)
        val sequenceLength = sequences.maxOf { it.size }
        val size = texts.size * sequenceLength
        val inputIds = LongArray(size) { padId.toLong() }
        val attentionMask = LongArray(size)
        val tokenTypeIds = LongArray(size)
        sequences.forEachIndexed { row, ids ->
            val offset = row * sequenceLength
            ids.forEachIndexed { i, id ->
                inputIds[offset + i] = id.toLong()
                attentionMask[offset + i] = 1L
            }
        }
        return EncodedBatch(inputIds, attentionMask, tokenTypeIds, texts.size, sequenceLength)
    }

    private fun wordPiece(word: String, into: MutableList<Int>) {
        if (word.length > MAX_WORD_CHARS) {
            into.add(unkId)
            return
        }
        val pieces = ArrayList<Int>()
        var start = 0
        while (start < word.length) {
            var end = word.length
            var match = -1
            while (start < end) {
                val candidate = if (start == 0) word.substring(start, end) else "##" + word.substring(start, end)
                val id = vocab[candidate]
                if (id != null) {
                    match = id
                    break
                }
                end--
            }
            if (match < 0) {
                into.add(unkId)
                return
            }
            pieces.add(match)
            start = end
        }
        into.addAll(pieces)
    }

    private fun specialId(token: String): Int = requireNotNull(vocab[token]) { "Vocabulary has no $token token" }

    companion object {
        private const val MAX_WORD_CHARS = 100
        private const val MIN_TOKENS = 3

        /** Reads a `vocab.txt` where the line number of each token is its id. The stream is not closed. */
        fun load(vocab: InputStream, maxTokens: Int): WordPieceTokenizer {
            val ids = HashMap<String, Int>(VOCAB_CAPACITY)
            vocab.bufferedReader().lineSequence().forEachIndexed { index, token -> ids[token] = index }
            return WordPieceTokenizer(ids, maxTokens)
        }

        private const val VOCAB_CAPACITY = 40_000
    }
}

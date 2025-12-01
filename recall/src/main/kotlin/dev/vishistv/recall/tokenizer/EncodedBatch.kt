package dev.vishistv.recall.tokenizer

/** Model inputs for a batch of texts, padded to [sequenceLength] and laid out row major for tensor creation. */
internal class EncodedBatch(
    val inputIds: LongArray,
    val attentionMask: LongArray,
    val tokenTypeIds: LongArray,
    val batchSize: Int,
    val sequenceLength: Int,
)

package dev.vishistv.recall.search

import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.ln

private const val K1 = 1.2
private const val B = 0.75

/**
 * BM25 over the `matchinfo(table, 'pcnalx')` blob FTS4 returns for a matched row. The blob is a sequence of
 * native order 32-bit integers: phrase count, column count, total rows, then per column the average and the
 * current row's token counts, then per phrase and column the hits in this row, hits in all rows, and rows with
 * hits. The idf uses the `ln(1 + ...)` form so it never goes negative on tiny indexes.
 */
internal fun bm25Score(matchInfo: ByteArray): Float {
    val ints = ByteBuffer.wrap(matchInfo).order(ByteOrder.nativeOrder()).asIntBuffer()
    val phrases = ints.get(0)
    val columns = ints.get(1)
    val totalRows = ints.get(2).toDouble()
    val averageLengths = 3
    val rowLengths = averageLengths + columns
    val hits = rowLengths + columns
    var score = 0.0
    for (phrase in 0 until phrases) {
        for (column in 0 until columns) {
            val base = hits + 3 * (phrase * columns + column)
            val termFrequency = ints.get(base).toDouble()
            if (termFrequency == 0.0) continue
            val rowsWithHits = ints.get(base + 2).toDouble()
            val idf = ln(1 + (totalRows - rowsWithHits + 0.5) / (rowsWithHits + 0.5))
            val rowLength = ints.get(rowLengths + column).toDouble()
            val averageLength = ints.get(averageLengths + column).toDouble().coerceAtLeast(1.0)
            val normalized = termFrequency + K1 * (1 - B + B * rowLength / averageLength)
            score += idf * termFrequency * (K1 + 1) / normalized
        }
    }
    return score.toFloat()
}

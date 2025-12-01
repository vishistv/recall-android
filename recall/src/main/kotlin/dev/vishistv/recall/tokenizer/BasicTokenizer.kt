package dev.vishistv.recall.tokenizer

import java.text.Normalizer

/**
 * BERT style pre-tokenization for uncased models: drop control characters, isolate CJK characters, lowercase,
 * strip accents, and split on whitespace and punctuation.
 */
internal object BasicTokenizer {

    fun tokenize(text: String): List<String> {
        val cleaned = StringBuilder(text.length)
        var i = 0
        while (i < text.length) {
            val codePoint = text.codePointAt(i)
            i += Character.charCount(codePoint)
            when {
                codePoint == 0 || codePoint == REPLACEMENT_CHARACTER || isControl(codePoint) -> Unit
                isWhitespace(codePoint) -> cleaned.append(' ')
                isCjk(codePoint) -> cleaned.append(' ').appendCodePoint(codePoint).append(' ')
                else -> cleaned.appendCodePoint(codePoint)
            }
        }
        val tokens = ArrayList<String>()
        for (word in cleaned.split(' ')) {
            if (word.isEmpty()) continue
            splitOnPunctuation(stripAccents(word.lowercase()), tokens)
        }
        return tokens
    }

    private fun stripAccents(word: String): String {
        val decomposed = Normalizer.normalize(word, Normalizer.Form.NFD)
        val out = StringBuilder(decomposed.length)
        var i = 0
        while (i < decomposed.length) {
            val codePoint = decomposed.codePointAt(i)
            i += Character.charCount(codePoint)
            if (Character.getType(codePoint) != Character.NON_SPACING_MARK.toInt()) out.appendCodePoint(codePoint)
        }
        return out.toString()
    }

    private fun splitOnPunctuation(word: String, into: MutableList<String>) {
        val current = StringBuilder()
        var i = 0
        while (i < word.length) {
            val codePoint = word.codePointAt(i)
            i += Character.charCount(codePoint)
            if (isPunctuation(codePoint)) {
                if (current.isNotEmpty()) {
                    into.add(current.toString())
                    current.setLength(0)
                }
                into.add(String(Character.toChars(codePoint)))
            } else {
                current.appendCodePoint(codePoint)
            }
        }
        if (current.isNotEmpty()) into.add(current.toString())
    }

    private fun isWhitespace(codePoint: Int): Boolean =
        codePoint == ' '.code || codePoint == '\t'.code || codePoint == '\n'.code || codePoint == '\r'.code ||
            Character.getType(codePoint) == Character.SPACE_SEPARATOR.toInt()

    private fun isControl(codePoint: Int): Boolean {
        if (codePoint == '\t'.code || codePoint == '\n'.code || codePoint == '\r'.code) return false
        return when (Character.getType(codePoint)) {
            Character.CONTROL.toInt(),
            Character.FORMAT.toInt(),
            Character.PRIVATE_USE.toInt(),
            Character.SURROGATE.toInt(),
            Character.UNASSIGNED.toInt(),
            -> true
            else -> false
        }
    }

    private fun isPunctuation(codePoint: Int): Boolean {
        // BERT treats every non-alphanumeric ASCII character as punctuation, not only the Unicode P categories.
        if (codePoint in 33..47 || codePoint in 58..64 || codePoint in 91..96 || codePoint in 123..126) return true
        return when (Character.getType(codePoint)) {
            Character.CONNECTOR_PUNCTUATION.toInt(),
            Character.DASH_PUNCTUATION.toInt(),
            Character.START_PUNCTUATION.toInt(),
            Character.END_PUNCTUATION.toInt(),
            Character.INITIAL_QUOTE_PUNCTUATION.toInt(),
            Character.FINAL_QUOTE_PUNCTUATION.toInt(),
            Character.OTHER_PUNCTUATION.toInt(),
            -> true
            else -> false
        }
    }

    private fun isCjk(codePoint: Int): Boolean =
        codePoint in 0x4E00..0x9FFF ||
            codePoint in 0x3400..0x4DBF ||
            codePoint in 0x20000..0x2A6DF ||
            codePoint in 0x2A700..0x2B73F ||
            codePoint in 0x2B740..0x2B81F ||
            codePoint in 0x2B820..0x2CEAF ||
            codePoint in 0xF900..0xFAFF ||
            codePoint in 0x2F800..0x2FA1F

    private const val REPLACEMENT_CHARACTER = 0xFFFD
}

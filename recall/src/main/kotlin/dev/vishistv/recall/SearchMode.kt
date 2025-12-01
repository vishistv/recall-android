package dev.vishistv.recall

public enum class SearchMode {
    /** Nearest neighbours by embedding similarity. Finds meaning, not spelling. */
    Semantic,

    /** SQLite full text search. Finds exact words and prefixes. */
    Keyword,

    /** Reciprocal rank fusion of the top 50 results from both of the above. */
    Hybrid,
}

package dev.vishistv.recall

/** Where a model or vocabulary file comes from. */
public sealed interface ModelSource {
    /** A file packaged under the app's `assets/` directory. */
    public data class Asset(val path: String) : ModelSource

    /** A file already present on disk. */
    public data class File(val file: java.io.File) : ModelSource

    /**
     * A file fetched from [url] into [destination] by [ModelDownloader]. When [expectedSha256] is given the
     * download is verified against it and an existing destination with the right hash is reused.
     */
    public data class Download(
        val url: String,
        val destination: java.io.File,
        val expectedSha256: String? = null,
    ) : ModelSource
}

package dev.vishistv.recall

/** Errors raised by Recall that a caller can reasonably act on. */
public sealed class RecallException(message: String, cause: Throwable? = null) : Exception(message, cause) {
    /** A [ModelSource] pointed at a file that is not there. Run [ModelDownloader.ensure] first for downloads. */
    public class ModelMissing(public val source: ModelSource) :
        RecallException("Model file not found for $source")

    /** A download completed but its SHA-256 did not match the expected value. */
    public class ChecksumMismatch(public val expected: String, public val actual: String) :
        RecallException("Checksum mismatch: expected $expected but got $actual")

    /** The server answered with a non-success status or the connection failed. */
    public class DownloadFailed(public val url: String, cause: Throwable? = null) :
        RecallException("Download failed for $url", cause)

    /** A model or [Embedder] produced vectors of a different length than the declared [Embedder.dimensions]. */
    public class DimensionMismatch(public val expected: Int, public val actual: Int) :
        RecallException("Embedder promised $expected dimensions but returned $actual")
}

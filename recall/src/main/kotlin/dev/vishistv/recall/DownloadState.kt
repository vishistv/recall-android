package dev.vishistv.recall

/** Progress of a [ModelDownloader.ensure] call. */
public sealed interface DownloadState {
    /** [totalBytes] is null when the server does not report a content length. */
    public data class Progress(val bytesRead: Long, val totalBytes: Long?) : DownloadState

    public data object Done : DownloadState

    public data class Failed(val cause: Throwable) : DownloadState
}

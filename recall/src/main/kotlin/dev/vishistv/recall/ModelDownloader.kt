package dev.vishistv.recall

import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.FlowCollector
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn

/** Fetches model files over HTTP so that a [ModelSource.Download] can be handed to [OnnxEmbedder]. */
public object ModelDownloader {

    private const val BUFFER_SIZE = 64 * 1024
    private const val CONNECT_TIMEOUT_MS = 15_000
    private const val READ_TIMEOUT_MS = 30_000

    /**
     * Makes sure the file behind [source] is present. A [ModelSource.Download] is streamed to a temporary file,
     * checked against its SHA-256 when one is given, and moved into place in one rename, so a destination that
     * exists is always complete. A destination that already exists with the right hash is not fetched again.
     * A [ModelSource.File] only has its existence checked and a [ModelSource.Asset] is always done.
     *
     * Failures arrive as [DownloadState.Failed] carrying a [RecallException] or the underlying [IOException];
     * the flow itself completes normally.
     */
    public fun ensure(source: ModelSource, onProgress: ((Long, Long?) -> Unit)? = null): Flow<DownloadState> = flow {
        when (source) {
            is ModelSource.Asset -> emit(DownloadState.Done)
            is ModelSource.File ->
                emit(if (source.file.isFile) DownloadState.Done else DownloadState.Failed(RecallException.ModelMissing(source)))
            is ModelSource.Download -> download(source, onProgress)
        }
    }.flowOn(Dispatchers.IO)

    private suspend fun FlowCollector<DownloadState>.download(
        source: ModelSource.Download,
        onProgress: ((Long, Long?) -> Unit)?,
    ) {
        val destination = source.destination
        if (destination.isFile && (source.expectedSha256 == null || matches(destination, source.expectedSha256))) {
            emit(DownloadState.Done)
            return
        }
        destination.parentFile?.mkdirs()
        val partial = File(destination.parentFile, destination.name + ".part")
        try {
            val actual = fetch(source.url, partial) { read, total ->
                emit(DownloadState.Progress(read, total))
                onProgress?.invoke(read, total)
            }
            if (source.expectedSha256 != null && !actual.equals(source.expectedSha256, ignoreCase = true)) {
                throw RecallException.ChecksumMismatch(expected = source.expectedSha256, actual = actual)
            }
            if (!partial.renameTo(destination)) throw IOException("Could not move $partial to $destination")
            emit(DownloadState.Done)
        } catch (e: IOException) {
            partial.delete()
            emit(DownloadState.Failed(RecallException.DownloadFailed(source.url, e)))
        } catch (e: RecallException) {
            partial.delete()
            emit(DownloadState.Failed(e))
        }
    }

    /** Streams [url] into [target] and returns the SHA-256 of what was written. */
    private suspend inline fun fetch(url: String, target: File, progress: (Long, Long?) -> Unit): String {
        val connection = URL(url).openConnection() as HttpURLConnection
        connection.connectTimeout = CONNECT_TIMEOUT_MS
        connection.readTimeout = READ_TIMEOUT_MS
        try {
            val code = connection.responseCode
            if (code !in 200..299) throw IOException("HTTP $code")
            val total = connection.contentLengthLong.takeIf { it >= 0 }
            val digest = MessageDigest.getInstance("SHA-256")
            var read = 0L
            progress(read, total)
            connection.inputStream.use { input ->
                FileOutputStream(target).use { output ->
                    val buffer = ByteArray(BUFFER_SIZE)
                    while (true) {
                        val count = input.read(buffer)
                        if (count < 0) break
                        output.write(buffer, 0, count)
                        digest.update(buffer, 0, count)
                        read += count
                        progress(read, total)
                    }
                }
            }
            return digest.digest().toHex()
        } finally {
            connection.disconnect()
        }
    }

    private fun matches(file: File, expectedSha256: String): Boolean {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(BUFFER_SIZE)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
        }
        return digest.digest().toHex().equals(expectedSha256, ignoreCase = true)
    }

    private fun ByteArray.toHex(): String = joinToString("") { byte -> "%02x".format(byte) }
}

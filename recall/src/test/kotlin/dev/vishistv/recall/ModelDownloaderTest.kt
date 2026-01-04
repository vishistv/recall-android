package dev.vishistv.recall

import app.cash.turbine.test
import java.io.File
import java.security.MessageDigest
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.runTest
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ModelDownloaderTest {

    @get:Rule
    val temp = TemporaryFolder()

    private val server = MockWebServer()
    private val body = "not really a model but good enough"
    private val bodySha256 = sha256(body)
    private lateinit var destination: File

    @Before
    fun start() {
        server.start()
        destination = File(temp.root, "models/model.onnx")
    }

    @After
    fun stop() {
        server.close()
    }

    @Test
    fun `downloads into place and reports progress up to the total`() = runTest {
        server.enqueue(MockResponse(body = body))
        val reported = mutableListOf<Pair<Long, Long?>>()

        val states = ModelDownloader.ensure(download(bodySha256)) { read, total -> reported += read to total }.toList()

        assertEquals(DownloadState.Done, states.last())
        assertEquals(body, destination.readText())
        val progress = states.dropLast(1).map { it as DownloadState.Progress }
        assertEquals(0L, progress.first().bytesRead)
        assertEquals(body.length.toLong(), progress.last().bytesRead)
        assertTrue(progress.all { it.totalBytes == body.length.toLong() })
        assertEquals(progress.map { it.bytesRead to it.totalBytes }, reported)
        assertFalse(File(temp.root, "models/model.onnx.part").exists())
    }

    @Test
    fun `a checksum mismatch fails and leaves no file behind`() = runTest {
        server.enqueue(MockResponse(body = body))

        val states = ModelDownloader.ensure(download(expectedSha256 = "00".repeat(32))).toList()

        val failure = states.last() as DownloadState.Failed
        assertTrue(failure.cause is RecallException.ChecksumMismatch)
        assertEquals(bodySha256, (failure.cause as RecallException.ChecksumMismatch).actual)
        assertFalse(destination.exists())
        assertFalse(File(temp.root, "models/model.onnx.part").exists())
    }

    @Test
    fun `an existing file with the right hash is not fetched again`() = runTest {
        destination.parentFile!!.mkdirs()
        destination.writeText(body)

        ModelDownloader.ensure(download(bodySha256)).test {
            assertEquals(DownloadState.Done, awaitItem())
            awaitComplete()
        }
        assertEquals(0, server.requestCount)
    }

    @Test
    fun `an existing file is trusted when no hash is given`() = runTest {
        destination.parentFile!!.mkdirs()
        destination.writeText("something else")

        assertEquals(listOf(DownloadState.Done), ModelDownloader.ensure(download(expectedSha256 = null)).toList())
        assertEquals(0, server.requestCount)
    }

    @Test
    fun `an existing file with the wrong hash is replaced`() = runTest {
        destination.parentFile!!.mkdirs()
        destination.writeText("stale")
        server.enqueue(MockResponse(body = body))

        val states = ModelDownloader.ensure(download(bodySha256)).toList()

        assertEquals(DownloadState.Done, states.last())
        assertEquals(body, destination.readText())
        assertEquals(1, server.requestCount)
    }

    @Test
    fun `an http error is reported as a failure`() = runTest {
        server.enqueue(MockResponse(code = 404))

        ModelDownloader.ensure(download(bodySha256)).test {
            val failure = awaitItem() as DownloadState.Failed
            assertTrue(failure.cause is RecallException.DownloadFailed)
            awaitComplete()
        }
        assertFalse(destination.exists())
    }

    @Test
    fun `a file source is done when present and failed when missing`() = runTest {
        val present = temp.newFile("vocab.txt")

        assertEquals(listOf(DownloadState.Done), ModelDownloader.ensure(ModelSource.File(present)).toList())
        val missing = ModelDownloader.ensure(ModelSource.File(File(temp.root, "nope"))).toList().single()
        assertTrue((missing as DownloadState.Failed).cause is RecallException.ModelMissing)
    }

    @Test
    fun `an asset source has nothing to do`() = runTest {
        assertEquals(listOf(DownloadState.Done), ModelDownloader.ensure(ModelSource.Asset("model.onnx")).toList())
    }

    private fun download(expectedSha256: String?) =
        ModelSource.Download(server.url("/model.onnx").toString(), destination, expectedSha256)

    private fun sha256(text: String): String =
        MessageDigest.getInstance("SHA-256").digest(text.toByteArray()).joinToString("") { "%02x".format(it) }
}

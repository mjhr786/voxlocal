package app.voxlocal.data.download

import android.app.Application
import app.voxlocal.data.catalog.FixtureCatalog
import app.voxlocal.data.files.ManagedModelFiles
import app.voxlocal.domain.download.DownloadRequest
import app.voxlocal.domain.download.DownloadTransport
import app.voxlocal.domain.download.ModelJobStore
import app.voxlocal.domain.download.OpenedDownload
import app.voxlocal.domain.download.RedirectRejectedException
import app.voxlocal.domain.model.ActivationFacts
import app.voxlocal.domain.model.ActivationPolicy
import app.voxlocal.domain.model.CatalogEntry
import app.voxlocal.domain.model.ChecksumResult
import app.voxlocal.domain.model.DownloadError
import app.voxlocal.domain.model.DownloadJob
import app.voxlocal.domain.model.DownloadState
import app.voxlocal.domain.model.EpochClock
import app.voxlocal.domain.model.ModelCatalog
import app.voxlocal.domain.model.ModelFormat
import app.voxlocal.domain.model.ModelId
import app.voxlocal.domain.model.ModelRole
import app.voxlocal.domain.model.PolicyDecision
import app.voxlocal.domain.model.ShippingEngine
import app.voxlocal.domain.model.notDownloadedJob
import java.io.File
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import java.nio.file.Files
import java.security.MessageDigest
import javax.net.ssl.SSLSocketFactory
import javax.net.ssl.X509TrustManager
import kotlinx.coroutines.runBlocking
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import okhttp3.Request
import okhttp3.tls.HandshakeCertificates
import okhttp3.tls.HeldCertificate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = Application::class)
class DownloadExecutorTest {
    @Test
    fun aBadChecksumCannotBecomeActive() = runBlocking {
        val body = "bad!".toByteArray()
        val root = tempRoot()
        try {
            withHttpsServer { server, transport ->
                server.enqueue(MockResponse.Builder().body(String(body, Charsets.US_ASCII)).build())
                val entry = entry(
                    id = "speech-small",
                    url = server.url("/model.gguf").toString(),
                    size = body.size.toLong(),
                    sha256Hex = sha256("good".toByteArray()),
                )
                val jobs = MemoryJobs()
                jobs.saveAll(listOf(queued(entry.id)))
                val ready = executor(listOf(entry), jobs, root, transport).run(entry.id, pauseOnCancel = false)
                assertFalse(ready)
                val job = jobs.all().single()
                assertEquals(DownloadState.Failed, job.state)
                assertEquals(DownloadError.ChecksumMismatch, job.errorCode)
                assertEquals(ChecksumResult.Mismatch, job.checksumResult)
                assertFalse(ManagedModelFiles(root).final(entry.id).exists())
                val decision = ActivationPolicy.decide(
                    ActivationFacts(
                        entry = entry,
                        state = job.state,
                        checksumResult = job.checksumResult,
                        remoteSize = job.remoteSize,
                        fileExists = false,
                        fileLength = 0,
                        freshSha256 = null,
                        inferenceIdle = true,
                        alreadySoleActive = false,
                    ),
                )
                assertEquals(PolicyDecision.Deny(DownloadError.Unknown), decision)
            }
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun aResumedBodyHashesTheWholeFile() = runBlocking {
        val full = "0123456789".toByteArray()
        val root = tempRoot()
        try {
            withHttpsServer { server, transport ->
                server.enqueue(
                    MockResponse.Builder()
                        .code(206)
                        .addHeader("Content-Range", "bytes 4-9/${full.size}")
                        .body(String(full.copyOfRange(4, full.size), Charsets.US_ASCII))
                        .build(),
                )
                val entry = entry("speech-small", server.url("/model.gguf").toString(), full.size.toLong(), sha256(full))
                val jobs = MemoryJobs()
                jobs.saveAll(listOf(queued(entry.id)))
                val partial = ManagedModelFiles(root).partial(entry.id)
                partial.parentFile?.mkdirs()
                partial.writeBytes(full.copyOfRange(0, 4))
                val ready = executor(listOf(entry), jobs, root, transport).run(entry.id, pauseOnCancel = false)
                assertTrue(ready)
                val seen = server.takeRequest()
                assertEquals("bytes=4-", seen.headers["Range"])
                assertEquals("VoxLocal/0.1.0 (Android; arm64-v8a)", seen.headers["User-Agent"])
                val job = jobs.all().single()
                assertEquals(DownloadState.Downloaded, job.state)
                assertEquals(ChecksumResult.Match, job.checksumResult)
                assertEquals(full.size.toLong(), job.remoteSize)
                val finalFile = ManagedModelFiles(root).final(entry.id)
                assertTrue(finalFile.readBytes().contentEquals(full))
                assertFalse(partial.exists())
            }
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun aFullBodyReplacesAPartialWithoutTheDiscardedPrefix() = runBlocking {
        val full = "0123456789".toByteArray()
        val root = tempRoot()
        try {
            withHttpsServer { server, transport ->
                server.enqueue(MockResponse.Builder().body(String(full, Charsets.US_ASCII)).build())
                val entry = entry("speech-small", server.url("/model.gguf").toString(), full.size.toLong(), sha256(full))
                val jobs = MemoryJobs()
                jobs.saveAll(listOf(queued(entry.id)))
                val files = ManagedModelFiles(root)
                val partial = files.partial(entry.id)
                partial.parentFile?.mkdirs()
                partial.writeBytes("PREFIX!!".toByteArray())
                val ready = executor(listOf(entry), jobs, root, transport).run(entry.id, pauseOnCancel = false)
                assertTrue(ready)
                val saved = files.final(entry.id).readBytes()
                assertTrue(saved.contentEquals(full))
                assertFalse(String(saved, Charsets.US_ASCII).contains("PREFIX"))
                assertEquals(DownloadState.Downloaded, jobs.all().single().state)
                assertFalse(partial.exists())
            }
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun aFixtureNeverOpensTheTransport() = runBlocking {
        val root = tempRoot()
        try {
            val transport = RefuseTransport()
            val jobs = MemoryJobs()
            val ready = executor(listOf(FixtureCatalog.speech), jobs, root, transport).run(FixtureCatalog.speech.id, pauseOnCancel = false)
            assertFalse(ready)
            assertFalse(transport.opened)
            assertTrue(jobs.all().isEmpty())
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun lowSpaceFailsBeforeTheSocketOpens() = runBlocking {
        val root = tempRoot()
        try {
            val transport = RefuseTransport()
            val entry = entry("speech-small", "https://example.invalid/model.gguf", 4, sha256(ByteArray(4)))
            val jobs = MemoryJobs()
            jobs.saveAll(listOf(queued(entry.id)))
            val ready = executor(listOf(entry), jobs, root, transport, available = { 0L }).run(entry.id, pauseOnCancel = false)
            assertFalse(ready)
            assertFalse(transport.opened)
            val job = jobs.all().single()
            assertEquals(DownloadState.Failed, job.state)
            assertEquals(DownloadError.DiskFull, job.errorCode)
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun aSizeMismatchDeletesThePartialAndKeepsAVerifiedFile() = runBlocking {
        val root = tempRoot()
        try {
            withHttpsServer { server, transport ->
                server.enqueue(MockResponse.Builder().body("HELLO").build())
                val entry = entry("speech-small", server.url("/model.gguf").toString(), 4, sha256("HELL".toByteArray()))
                val jobs = MemoryJobs()
                jobs.saveAll(listOf(queued(entry.id)))
                val files = ManagedModelFiles(root)
                val partial = files.partial(entry.id)
                partial.parentFile?.mkdirs()
                partial.writeBytes("HELL".toByteArray())
                val kept = files.final(entry.id)
                kept.parentFile?.mkdirs()
                kept.writeBytes("KEEP".toByteArray())
                val ready = executor(listOf(entry), jobs, root, transport).run(entry.id, pauseOnCancel = false)
                assertFalse(ready)
                assertEquals(DownloadError.SizeMismatch, jobs.all().single().errorCode)
                assertFalse(partial.exists())
                assertTrue(kept.readBytes().contentEquals("KEEP".toByteArray()))
            }
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun productionClientRejectsCleartextAndAnHttpRedirect() = runBlocking {
        val clear = createProductionClient("0.1.0")
        val clearError = runCatching {
            clear.newCall(Request.Builder().url("http://example.invalid/model.gguf").build()).execute()
        }.exceptionOrNull()
        assertTrue(clearError?.javaClass?.name ?: "no exception", clearError.isRedirectRejected())
        withHttpsServer { server, transport ->
            server.enqueue(
                MockResponse.Builder()
                    .code(302)
                    .addHeader("Location", "http://example.invalid/nope")
                    .body("")
                    .build(),
            )
            val redirected = runCatching {
                transport.open(DownloadRequest(server.url("/model.gguf").toString(), null)).close()
            }.exceptionOrNull()
            assertTrue(redirected?.javaClass?.name ?: "no exception", redirected.isRedirectRejected())
            assertEquals(1, server.requestCount)
        }
    }

    @Test
    fun anHttpsRedirectIsFollowedAndTheFinalBodyIsHashed() = runBlocking {
        val full = "0123456789".toByteArray()
        val root = tempRoot()
        try {
            withHttpsServer { server, transport ->
                server.enqueue(
                    MockResponse.Builder()
                        .code(302)
                        .addHeader("Location", server.url("/final.gguf").toString())
                        .body("REDIRECT")
                        .build(),
                )
                server.enqueue(MockResponse.Builder().body(String(full, Charsets.US_ASCII)).build())
                val entry = entry("speech-small", server.url("/model.gguf").toString(), full.size.toLong(), sha256(full))
                val jobs = MemoryJobs()
                jobs.saveAll(listOf(queued(entry.id)))
                val ready = executor(listOf(entry), jobs, root, transport).run(entry.id, pauseOnCancel = false)
                assertTrue(ready)
                assertEquals(2, server.requestCount)
                assertEquals("/model.gguf", server.takeRequest().url.encodedPath)
                val followed = server.takeRequest()
                assertEquals("/final.gguf", followed.url.encodedPath)
                assertEquals("VoxLocal/0.1.0 (Android; arm64-v8a)", followed.headers["User-Agent"])
                val saved = ManagedModelFiles(root).final(entry.id).readBytes()
                assertTrue(saved.contentEquals(full))
                assertFalse(String(saved, Charsets.US_ASCII).contains("REDIRECT"))
                assertEquals(DownloadState.Downloaded, jobs.all().single().state)
                assertEquals(ChecksumResult.Match, jobs.all().single().checksumResult)
            }
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun aTransportFailureStaysFailedAndDoesNotActivate() = runBlocking {
        val root = tempRoot()
        try {
            val transport = object : DownloadTransport {
                override suspend fun open(request: DownloadRequest): OpenedDownload {
                    throw IOException("offline")
                }
            }
            val entry = entry("speech-small", "https://example.invalid/model.gguf", 4, sha256(ByteArray(4)))
            val jobs = MemoryJobs()
            jobs.saveAll(listOf(queued(entry.id)))
            val ready = executor(listOf(entry), jobs, root, transport).run(entry.id, pauseOnCancel = false)
            assertFalse(ready)
            val job = jobs.all().single()
            assertEquals(DownloadState.Failed, job.state)
            assertEquals(DownloadError.Http, job.errorCode)
            assertFalse(ManagedModelFiles(root).final(entry.id).exists())
        } finally {
            root.deleteRecursively()
        }
    }

    @Test
    fun aCancelledTransferKeepsThePartialAndPauses() = runBlocking {
        val root = tempRoot()
        try {
            val transport = object : DownloadTransport {
                override suspend fun open(request: DownloadRequest): OpenedDownload {
                    throw CancellationException("stop")
                }
            }
            val entry = entry("speech-small", "https://example.invalid/model.gguf", 4, sha256(ByteArray(4)))
            val jobs = MemoryJobs()
            jobs.saveAll(listOf(queued(entry.id)))
            val files = ManagedModelFiles(root)
            val partial = files.partial(entry.id)
            partial.parentFile?.mkdirs()
            partial.writeBytes("KEEP".toByteArray())
            val stopped = runCatching {
                executor(listOf(entry), jobs, root, transport).run(entry.id, pauseOnCancel = true)
            }.exceptionOrNull()
            assertTrue(stopped is CancellationException)
            val job = jobs.all().single()
            assertEquals(DownloadState.Paused, job.state)
            assertEquals(null, job.errorCode)
            assertTrue(partial.readBytes().contentEquals("KEEP".toByteArray()))
            assertFalse(files.final(entry.id).exists())
        } finally {
            root.deleteRecursively()
        }
    }
}

private class RefuseTransport : DownloadTransport {
    var opened: Boolean = false

    override suspend fun open(request: DownloadRequest): OpenedDownload {
        opened = true
        error("socket opened")
    }
}

private class MemoryJobs : ModelJobStore {
    private val rows = linkedMapOf<ModelId, DownloadJob>()

    override suspend fun all(): List<DownloadJob> = rows.values.toList()

    override fun observe(): Flow<List<DownloadJob>> = flowOf(rows.values.toList())

    override suspend fun saveAll(jobs: List<DownloadJob>) {
        jobs.forEach { rows[it.modelId] = it }
    }
}

private class ListCatalog(override val entries: List<CatalogEntry>) : ModelCatalog

private fun executor(
    entries: List<CatalogEntry>,
    jobs: MemoryJobs,
    root: File,
    transport: DownloadTransport,
    available: () -> Long = { Long.MAX_VALUE },
) = DownloadExecutor(
    catalog = ListCatalog(entries),
    jobs = jobs,
    files = ManagedModelFiles(root),
    transport = transport,
    clock = EpochClock { 1_700_000_000_000 },
    availableBytes = available,
)

private fun queued(id: ModelId): DownloadJob = notDownloadedJob(id, 1L).copy(state = DownloadState.Queued)

private fun entry(id: String, url: String, size: Long, sha256Hex: String) = CatalogEntry(
    id = ModelId(id),
    displayName = id,
    version = "1",
    languages = listOf("en"),
    role = ModelRole.Speech,
    format = ModelFormat.Gguf,
    engineId = ShippingEngine.ID,
    url = url,
    sizeBytes = size,
    sha256Hex = sha256Hex,
    licenseName = "test",
    attribution = "test",
    minimumRamBytes = 0,
    abi = ShippingEngine.ABI,
    isFixture = false,
)

private fun sha256(bytes: ByteArray): String =
    MessageDigest.getInstance("SHA-256").digest(bytes).joinToString(separator = "") { "%02x".format(it) }

private fun tempRoot(): File = Files.createTempDirectory("voxlocal-download").toFile()

private fun Throwable?.isRedirectRejected(): Boolean {
    var current = this
    while (current != null) {
        if (current is RedirectRejectedException) return true
        current = current.cause
    }
    return false
}

private class TestCertificates(
    val socketFactory: SSLSocketFactory,
    val trustManager: X509TrustManager,
)

private fun localhostCertificates(): TestCertificates {
    val held = HeldCertificate.Builder()
        .commonName("localhost")
        .addSubjectAlternativeName("localhost")
        .build()
    val handshake = HandshakeCertificates.Builder()
        .heldCertificate(held)
        .addTrustedCertificate(held.certificate)
        .build()
    return TestCertificates(handshake.sslSocketFactory(), handshake.trustManager)
}

private suspend fun withHttpsServer(block: suspend (MockWebServer, DownloadTransport) -> Unit) {
    val server = MockWebServer()
    val certificates = localhostCertificates()
    server.useHttps(certificates.socketFactory)
    server.start()
    val client = productionBuilder("0.1.0")
        .sslSocketFactory(certificates.socketFactory, certificates.trustManager)
        .build()
    try {
        block(server, OkHttpDownloadClient(client))
    } finally {
        server.close()
    }
}

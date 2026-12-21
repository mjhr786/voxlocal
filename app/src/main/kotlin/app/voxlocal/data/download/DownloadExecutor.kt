package app.voxlocal.data.download

import app.voxlocal.AppLog
import app.voxlocal.LogCode
import app.voxlocal.data.files.ManagedModelFiles
import app.voxlocal.data.files.sha256Hex
import app.voxlocal.domain.download.DownloadRequest
import app.voxlocal.domain.download.DownloadTransport
import app.voxlocal.domain.download.ModelJobStore
import app.voxlocal.domain.download.OpenedDownload
import app.voxlocal.domain.download.RedirectRejectedException
import app.voxlocal.domain.model.CatalogEntry
import app.voxlocal.domain.model.DownloadError
import app.voxlocal.domain.model.DownloadEvent
import app.voxlocal.domain.model.DownloadJob
import app.voxlocal.domain.model.DownloadState
import app.voxlocal.domain.model.EpochClock
import app.voxlocal.domain.model.ModelCatalog
import app.voxlocal.domain.model.ModelId
import app.voxlocal.domain.model.ModelPaths
import app.voxlocal.domain.model.Transition
import app.voxlocal.domain.model.DownloadStateMachine
import app.voxlocal.domain.model.advance
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * One transfer. The caller holds no socket of its own.
 * Returns true only when the verified file is in its final path.
 * A fixture returns false before [transport] is opened.
 */
class DownloadExecutor internal constructor(
    private val catalog: ModelCatalog,
    private val jobs: ModelJobStore,
    private val files: ManagedModelFiles,
    private val transport: DownloadTransport,
    private val clock: EpochClock,
    private val availableBytes: () -> Long,
) {
    suspend fun run(
        modelId: ModelId,
        pauseOnCancel: Boolean,
        onProgress: suspend (Long, Long?) -> Unit = { _, _ -> },
    ): Boolean {
        return DownloadLocks.mutex(modelId.value).withLock {
            DownloadLocks.endHandoff(modelId.value)
            try {
                transfer(modelId, onProgress)
            } catch (cancelled: CancellationException) {
                if (pauseOnCancel && !DownloadLocks.isHandoff(modelId.value)) {
                    withContext(NonCancellable) { pauseKeepingPartial(modelId) }
                }
                throw cancelled
            }
        }
    }

    /** User or platform pause. The partial stays. Does not start another transfer. */
    suspend fun pauseKeepingPartial(modelId: ModelId) {
        val current = jobs.all().firstOrNull { it.modelId == modelId } ?: return
        val event = when (current.state) {
            DownloadState.Downloading -> DownloadEvent.UserPaused
            DownloadState.Verifying -> DownloadEvent.ProcessDied
            else -> return
        }
        apply(current, event)
    }

    private suspend fun transfer(modelId: ModelId, onProgress: suspend (Long, Long?) -> Unit): Boolean {
        val entry = catalog.find(modelId) ?: return false
        if (entry.isFixture) return false
        var job = jobs.all().firstOrNull { it.modelId == modelId } ?: return false
        if (job.state == DownloadState.Paused ||
            job.state == DownloadState.Failed ||
            job.state == DownloadState.NotDownloaded
        ) {
            job = apply(job, DownloadEvent.Enqueue) ?: return false
        }
        if (job.state == DownloadState.Queued) {
            val blocked = preconditionFailure(entry)
            if (blocked != null) {
                apply(job, DownloadEvent.PreconditionsFailed, failure = blocked)
                return false
            }
            job = apply(job, DownloadEvent.TransferStarted) ?: return false
            job = job.copy(
                partialRelativePath = ModelPaths.partialRelative(modelId),
                finalRelativePath = ModelPaths.finalRelative(modelId),
            )
            jobs.saveAll(listOf(job))
        }
        if (job.state == DownloadState.Verifying) {
            return finish(entry, job)
        }
        if (job.state != DownloadState.Downloading) return false
        return download(entry, job, onProgress)
    }

    private fun preconditionFailure(entry: CatalogEntry): DownloadError? {
        if (!isHttps(entry.url)) return DownloadError.RedirectRejected
        if (entry.sizeBytes <= 0L) return DownloadError.SizeMismatch
        if (availableBytes() < reserved(entry.sizeBytes)) return DownloadError.DiskFull
        return null
    }

    private suspend fun download(
        entry: CatalogEntry,
        start: DownloadJob,
        onProgress: suspend (Long, Long?) -> Unit,
    ): Boolean {
        var job = start
        val partial = files.partial(entry.id)
        partial.parentFile?.mkdirs()
        val range = partial.takeIf { it.isFile && it.length() > 0L }?.length()
        val opened = try {
            transport.open(DownloadRequest(entry.url, range))
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (rejected: IOException) {
            val error = if (rejected.isRedirectRejected()) DownloadError.RedirectRejected else DownloadError.Http
            apply(job, DownloadEvent.TransportFailed, failure = error)
            return false
        }
        return opened.use { response ->
            when (response.statusCode) {
                200, 206 -> writeBody(entry, job, partial, response, range != null, onProgress)
                404 -> {
                    partial.delete()
                    apply(job, DownloadEvent.TransportFailed, failure = DownloadError.Http)
                    false
                }
                416 -> {
                    if (partial.isFile && partial.length() == entry.sizeBytes) {
                        job = apply(job, DownloadEvent.BytesComplete) ?: return@use false
                        finish(entry, job)
                    } else {
                        apply(job, DownloadEvent.TransportFailed, failure = DownloadError.Http)
                        false
                    }
                }
                else -> {
                    apply(job, DownloadEvent.TransportFailed, failure = DownloadError.Http)
                    false
                }
            }
        }
    }

    private suspend fun writeBody(
        entry: CatalogEntry,
        start: DownloadJob,
        partial: File,
        response: OpenedDownload,
        hadPartial: Boolean,
        onProgress: suspend (Long, Long?) -> Unit,
    ): Boolean {
        var job = start
        val httpSize = response.totalSize
        if (httpSize == null || httpSize != entry.sizeBytes) {
            partial.delete()
            apply(job, DownloadEvent.TransportFailed, failure = DownloadError.SizeMismatch)
            return false
        }
        if (availableBytes() < reserved(httpSize)) {
            apply(job, DownloadEvent.TransportFailed, failure = DownloadError.DiskFull)
            return false
        }
        val replace = response.statusCode == 200 && hadPartial
        if (replace) {
            FileOutputStream(partial).use { output -> output.channel.truncate(0) }
        }
        val append = response.statusCode == 206
        var written = if (append && partial.isFile) partial.length() else 0L
        var sinceSave = 0L
        try {
            FileOutputStream(partial, append).use { output ->
                val buffer = ByteArray(DEFAULT_BUFFER_SIZE)
                while (true) {
                    coroutineContext.ensureActive()
                    val read = response.body.read(buffer)
                    if (read < 0) break
                    output.write(buffer, 0, read)
                    written += read
                    sinceSave += read
                    if (sinceSave >= PERSIST_EVERY_BYTES) {
                        sinceSave = 0L
                        job = persistProgress(job, written, httpSize, response.statusCode == 206)
                        onProgress(written, httpSize)
                    }
                }
                output.fd.sync()
            }
        } catch (cancelled: CancellationException) {
            withContext(NonCancellable) {
                persistProgress(job, partial.length(), httpSize, response.statusCode == 206)
            }
            throw cancelled
        } catch (_: IOException) {
            persistProgress(job, partial.length(), httpSize, response.statusCode == 206)
            apply(job, DownloadEvent.TransportFailed, failure = DownloadError.Http)
            return false
        }
        job = persistProgress(job, partial.length(), httpSize, response.statusCode == 206)
        onProgress(job.bytesDownloaded, httpSize)
        if (partial.length() != entry.sizeBytes) {
            apply(job, DownloadEvent.TransportFailed, failure = DownloadError.SizeMismatch)
            return false
        }
        job = apply(job, DownloadEvent.BytesComplete) ?: return false
        return finish(entry, job)
    }

    private suspend fun finish(entry: CatalogEntry, start: DownloadJob): Boolean {
        val partial = files.partial(entry.id)
        if (!partial.isFile || partial.length() != entry.sizeBytes) {
            apply(start, DownloadEvent.ProcessDied)
            return false
        }
        val digest = sha256Hex(partial)
        if (!digest.equals(entry.sha256Hex, ignoreCase = true)) {
            partial.delete()
            apply(start, DownloadEvent.HashMismatch)
            return false
        }
        if (!files.promote(entry.id)) {
            apply(start, DownloadEvent.ProcessDied)
            return false
        }
        val saved = apply(start, DownloadEvent.HashMatched) ?: return false
        jobs.saveAll(
            listOf(
                saved.copy(
                    bytesDownloaded = entry.sizeBytes,
                    remoteSize = entry.sizeBytes,
                    partialRelativePath = null,
                    finalRelativePath = ModelPaths.finalRelative(entry.id),
                ),
            ),
        )
        return true
    }

    private suspend fun persistProgress(
        job: DownloadJob,
        bytes: Long,
        remoteSize: Long,
        supportsRange: Boolean,
    ): DownloadJob {
        val progressed = apply(job, DownloadEvent.Progress) ?: job
        val saved = progressed.copy(
            bytesDownloaded = bytes,
            remoteSize = remoteSize,
            supportsRange = supportsRange,
        )
        jobs.saveAll(listOf(saved))
        return saved
    }

    private suspend fun apply(
        job: DownloadJob,
        event: DownloadEvent,
        failure: DownloadError = DownloadError.Unknown,
    ): DownloadJob? {
        val transition = DownloadStateMachine.on(job.state, event, failure = failure)
        if (transition !is Transition.Applied) return null
        val updated = job.advance(transition, clock.nowEpochMs())
        jobs.saveAll(listOf(updated))
        AppLog.event(
            LogCode.DownloadTransition,
            mapOf("modelId" to job.modelId.value, "state" to updated.state.name),
        )
        return updated
    }
}

private fun reserved(size: Long): Long = size + size / 5

private fun isHttps(url: String): Boolean {
    val scheme = url.substringBefore(':', missingDelimiterValue = "")
    return scheme.equals("https", ignoreCase = true) && url.startsWith("$scheme://", ignoreCase = true)
}

private fun IOException.isRedirectRejected(): Boolean {
    var current: Throwable? = this
    while (current != null) {
        if (current is RedirectRejectedException) return true
        current = current.cause
    }
    return false
}

private const val PERSIST_EVERY_BYTES = 256L * 1024L

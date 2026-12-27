package app.voxlocal.data.catalog

import app.voxlocal.AppLog
import app.voxlocal.LogCode
import app.voxlocal.domain.download.CommandResult
import app.voxlocal.domain.download.DownloadCoordinator
import app.voxlocal.domain.download.ModelJobStore
import app.voxlocal.domain.download.UnattendedResume
import app.voxlocal.domain.model.ActivationFacts
import app.voxlocal.domain.model.ActivationPolicy
import app.voxlocal.domain.model.CatalogEntry
import app.voxlocal.domain.model.ChecksumResult
import app.voxlocal.domain.model.DownloadError
import app.voxlocal.domain.model.DownloadEvent
import app.voxlocal.domain.model.DownloadJob
import app.voxlocal.domain.model.DownloadState
import app.voxlocal.domain.model.DownloadStateMachine
import app.voxlocal.domain.model.EpochClock
import app.voxlocal.domain.model.FileFacts
import app.voxlocal.domain.model.InferenceGate
import app.voxlocal.domain.model.ModelCatalog
import app.voxlocal.domain.model.ModelFileStore
import app.voxlocal.domain.model.ModelId
import app.voxlocal.domain.model.ModelRole
import app.voxlocal.domain.model.PolicyDecision
import app.voxlocal.domain.model.Transition
import app.voxlocal.domain.model.advance
import app.voxlocal.domain.model.notDownloadedJob
import app.voxlocal.domain.settings.SettingsRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow

class RoomDownloadCoordinator(
    private val catalog: ModelCatalog,
    private val jobs: ModelJobStore,
    private val files: ModelFileStore,
    private val settings: SettingsRepository,
    private val gate: InferenceGate,
    private val clock: EpochClock,
    private val resume: UnattendedResume,
    private val sweepAudio: () -> Unit,
) : DownloadCoordinator {
    private val names = MutableStateFlow<String?>(null)
    override val activeDisplayName: Flow<String?> = names.asStateFlow()

    override suspend fun enqueue(modelId: ModelId): CommandResult {
        val entry = catalog.find(modelId) ?: return reject(modelId, DownloadError.Unknown)
        if (entry.isFixture) return reject(modelId, DownloadError.FixtureBlocked)
        val now = clock.nowEpochMs()
        val existing = jobs.all().firstOrNull { it.modelId == modelId }
        val current = existing ?: notDownloadedJob(modelId, now)
        when (val transition = DownloadStateMachine.on(current.state, DownloadEvent.Enqueue)) {
            is Transition.Rejected -> return CommandResult.Rejected(transition.error)
            is Transition.Applied -> {
                jobs.saveAll(listOf(current.advance(transition, now)))
                log(modelId, DownloadState.Queued)
                return CommandResult.Applied
            }
        }
    }

    override suspend fun activate(modelId: ModelId): CommandResult {
        val entry = catalog.find(modelId) ?: return reject(modelId, DownloadError.Unknown)
        val now = clock.nowEpochMs()
        val all = jobs.all()
        val current = all.firstOrNull { it.modelId == modelId } ?: notDownloadedJob(modelId, now)
        val sameRoleActive = all.filter { other ->
            other.modelId != modelId &&
                other.state == DownloadState.Active &&
                catalog.find(other.modelId)?.role == entry.role
        }
        val file = if (entry.isFixture) FileFacts.Missing else files.inspect(modelId, current.finalRelativePath)
        val decision = ActivationPolicy.decide(
            ActivationFacts(
                entry = entry,
                state = current.state,
                checksumResult = current.checksumResult,
                remoteSize = current.remoteSize,
                fileExists = file.exists,
                fileLength = file.lengthBytes,
                freshSha256 = file.sha256Hex,
                inferenceIdle = gate.isIdle(),
                alreadySoleActive = current.state == DownloadState.Active && sameRoleActive.isEmpty(),
            ),
        )
        if (decision is PolicyDecision.Deny) {
            return refuse(entry, current, decision.error, now)
        }
        if (current.state == DownloadState.Active && sameRoleActive.isEmpty()) {
            cacheActive(entry, modelId.value)
            publish(all)
            return CommandResult.Applied
        }
        val activated = current.copy(
            state = DownloadState.Active,
            errorCode = null,
            checksumResult = ChecksumResult.Match,
            finalRelativePath = file.relativePath,
            updatedAtEpochMs = now,
        )
        val demoted = sameRoleActive.map { other ->
            when (val transition = DownloadStateMachine.on(other.state, DownloadEvent.ActivateOther)) {
                is Transition.Applied -> other.advance(transition, now)
                is Transition.Rejected -> return reject(other.modelId, transition.error)
            }
        }
        val saved = all.map { job ->
            when (job.modelId) {
                modelId -> activated
                in sameRoleActive.map { it.modelId } -> demoted.first { it.modelId == job.modelId }
                else -> job
            }
        }
        jobs.saveAll(saved.filter { it.modelId == modelId || it.modelId in sameRoleActive.map { row -> row.modelId } })
        cacheActive(entry, modelId.value)
        publish(saved)
        log(modelId, DownloadState.Active)
        return CommandResult.Applied
    }

    override suspend fun deactivate(modelId: ModelId): CommandResult {
        val entry = catalog.find(modelId) ?: return reject(modelId, DownloadError.Unknown)
        if (!gate.isIdle()) return reject(modelId, DownloadError.Busy)
        val now = clock.nowEpochMs()
        val all = jobs.all()
        val current = all.firstOrNull { it.modelId == modelId } ?: return reject(modelId, DownloadError.Unknown)
        val updated = when (val transition = DownloadStateMachine.on(current.state, DownloadEvent.Deactivate, inferenceIdle = true)) {
            is Transition.Rejected -> return CommandResult.Rejected(transition.error)
            is Transition.Applied -> current.advance(transition, now)
        }
        jobs.saveAll(listOf(updated))
        cacheActive(entry, null)
        publish(all.map { if (it.modelId == modelId) updated else it })
        log(modelId, updated.state)
        return CommandResult.Applied
    }

    override suspend fun pause(modelId: ModelId): CommandResult {
        val entry = catalog.find(modelId) ?: return reject(modelId, DownloadError.Unknown)
        if (entry.isFixture) return reject(modelId, DownloadError.FixtureBlocked)
        val now = clock.nowEpochMs()
        val current = jobs.all().firstOrNull { it.modelId == modelId } ?: return reject(modelId, DownloadError.Unknown)
        val updated = when (val transition = DownloadStateMachine.on(current.state, DownloadEvent.UserPaused)) {
            is Transition.Rejected -> return CommandResult.Rejected(transition.error)
            is Transition.Applied -> current.advance(transition, now)
        }
        jobs.saveAll(listOf(updated))
        log(modelId, updated.state)
        return CommandResult.Applied
    }

    override suspend fun resume(modelId: ModelId): CommandResult {
        val entry = catalog.find(modelId) ?: return reject(modelId, DownloadError.Unknown)
        if (entry.isFixture) return reject(modelId, DownloadError.FixtureBlocked)
        val current = jobs.all().firstOrNull { it.modelId == modelId }
        if (current?.state == DownloadState.Queued || current?.state == DownloadState.Downloading) {
            return CommandResult.Applied
        }
        return enqueue(modelId)
    }

    override suspend fun cancel(modelId: ModelId): CommandResult {
        val entry = catalog.find(modelId) ?: return reject(modelId, DownloadError.Unknown)
        if (entry.isFixture) return reject(modelId, DownloadError.FixtureBlocked)
        val now = clock.nowEpochMs()
        val current = jobs.all().firstOrNull { it.modelId == modelId } ?: return CommandResult.Applied
        val file = files.inspect(modelId, current.finalRelativePath)
        val verified = file.exists &&
            file.sha256Hex != null &&
            file.sha256Hex.equals(entry.sha256Hex, ignoreCase = true) &&
            file.lengthBytes == entry.sizeBytes &&
            current.remoteSize == file.lengthBytes
        val updated = when (
            val transition = DownloadStateMachine.on(
                current.state,
                DownloadEvent.Cancel,
                verifiedFileExists = verified,
            )
        ) {
            is Transition.Rejected -> return CommandResult.Rejected(transition.error)
            is Transition.Applied -> {
                if (verified) files.deletePartial(modelId) else files.deleteManaged(modelId)
                current.advance(transition, now)
            }
        }
        jobs.saveAll(listOf(updated))
        if (current.state == DownloadState.Active) cacheActive(entry, null)
        publish(jobs.all())
        log(modelId, updated.state)
        return CommandResult.Applied
    }

    override suspend fun delete(modelId: ModelId): CommandResult {
        val entry = catalog.find(modelId) ?: return reject(modelId, DownloadError.Unknown)
        val now = clock.nowEpochMs()
        val all = jobs.all()
        val current = all.firstOrNull { it.modelId == modelId }
        if (current == null) {
            if (!gate.isIdle()) return reject(modelId, DownloadError.Busy)
            files.deleteManaged(modelId)
            return CommandResult.Applied
        }
        val updated = when (val transition = DownloadStateMachine.on(current.state, DownloadEvent.Delete, inferenceIdle = gate.isIdle())) {
            is Transition.Rejected -> return CommandResult.Rejected(transition.error)
            is Transition.Applied -> {
                files.deleteManaged(modelId)
                current.advance(transition, now)
            }
        }
        jobs.saveAll(listOf(updated))
        if (current.state == DownloadState.Active) cacheActive(entry, null)
        publish(all.map { if (it.modelId == modelId) updated else it })
        log(modelId, updated.state)
        return CommandResult.Applied
    }

    override suspend fun reconcileOnStartup() {
        sweepAudio()
        val now = clock.nowEpochMs()
        val original = jobs.all()
        val paused = original.map { job -> pauseIfSocketDied(job, now) }
        val repaired = repairActive(paused, now)
        val originalById = original.associateBy { it.modelId }
        jobs.saveAll(repaired.filter { it != originalById[it.modelId] })
        scheduleProcessDeath(repaired)
        val speechKeeper = roleKeeper(repaired, ModelRole.Speech)
        val polishKeeper = roleKeeper(repaired, ModelRole.Polish)
        writeSpeechCache(speechKeeper?.value)
        writePolishCache(polishKeeper?.value)
        names.value = speechKeeper?.let { catalog.find(it)?.displayName }
    }

    private fun pauseIfSocketDied(job: DownloadJob, now: Long): DownloadJob {
        if (job.state != DownloadState.Downloading && job.state != DownloadState.Verifying) return job
        val transition = DownloadStateMachine.on(job.state, DownloadEvent.ProcessDied)
        if (transition !is Transition.Applied) return job
        log(job.modelId, transition.state)
        return job.advance(transition, now)
    }

    private fun scheduleProcessDeath(rows: List<DownloadJob>) {
        for (job in rows) {
            if (job.state != DownloadState.Paused || job.errorCode != DownloadError.ProcessDeath) continue
            val entry = catalog.find(job.modelId) ?: continue
            if (entry.isFixture) continue
            resume.schedule(job.modelId)
        }
    }

    /**
     * Keeps at most one verified active row for each role.
     * A missing or bad active file becomes Failed / MissingFile and is not loaded.
     */
    private fun repairActive(rows: List<DownloadJob>, now: Long): List<DownloadJob> {
        val keepers = HashSet<ModelId>()
        val verifiedIds = HashSet<ModelId>()
        val actives = rows.filter { it.state == DownloadState.Active }
        for ((role, group) in actives.groupBy { catalog.find(it.modelId)?.role }) {
            if (role == null) continue
            val verified = group.filter { verifies(it) }.sortedBy { it.modelId.value }
            verified.forEach { verifiedIds += it.modelId }
            if (verified.isNotEmpty()) keepers += verified.first().modelId
        }
        return rows.map { job ->
            when {
                job.state != DownloadState.Active -> job
                job.modelId in keepers -> job
                job.modelId in verifiedIds -> job.copy(
                    state = DownloadState.Downloaded,
                    errorCode = null,
                    updatedAtEpochMs = now,
                )
                else -> demote(job, now)
            }
        }
    }

    private fun verifies(job: DownloadJob): Boolean {
        val entry = catalog.find(job.modelId) ?: return false
        if (entry.isFixture) return false
        val file = files.inspect(job.modelId, job.finalRelativePath)
        if (!file.exists || file.sha256Hex == null) return false
        if (!file.sha256Hex.equals(entry.sha256Hex, ignoreCase = true)) return false
        if (file.lengthBytes != entry.sizeBytes) return false
        if (job.remoteSize == null || job.remoteSize != file.lengthBytes) return false
        return job.checksumResult == ChecksumResult.Match
    }

    private fun demote(job: DownloadJob, now: Long): DownloadJob {
        val entry = catalog.find(job.modelId)
        val file = files.inspect(job.modelId, job.finalRelativePath)
        val hashFailed = file.exists && (
            entry == null ||
                file.sha256Hex == null ||
                !file.sha256Hex.equals(entry.sha256Hex, ignoreCase = true)
            )
        val checksum = when {
            hashFailed -> ChecksumResult.Mismatch
            !file.exists -> ChecksumResult.NotChecked
            else -> job.checksumResult
        }
        return job.copy(
            state = DownloadState.Failed,
            errorCode = DownloadError.MissingFile,
            checksumResult = checksum,
            updatedAtEpochMs = now,
        )
    }

    private fun roleKeeper(rows: List<DownloadJob>, role: ModelRole): ModelId? =
        rows.firstOrNull { job ->
            job.state == DownloadState.Active && catalog.find(job.modelId)?.role == role
        }?.modelId

    private suspend fun refuse(
        entry: CatalogEntry,
        current: DownloadJob,
        error: DownloadError,
        now: Long,
    ): CommandResult {
        if (error != DownloadError.MissingFile && error != DownloadError.ChecksumMismatch) {
            return reject(entry.id, error)
        }
        if (error == DownloadError.ChecksumMismatch) files.deleteManaged(entry.id)
        val failed = current.copy(
            state = DownloadState.Failed,
            errorCode = error,
            checksumResult = if (error == DownloadError.ChecksumMismatch) {
                ChecksumResult.Mismatch
            } else {
                current.checksumResult
            },
            updatedAtEpochMs = now,
        )
        jobs.saveAll(listOf(failed))
        if (current.state == DownloadState.Active) cacheActive(entry, null)
        publish(jobs.all())
        return reject(entry.id, error)
    }

    private suspend fun publish(rows: List<DownloadJob>) {
        names.value = roleKeeper(rows, ModelRole.Speech)?.let { catalog.find(it)?.displayName }
    }

    private suspend fun cacheActive(entry: CatalogEntry, modelId: String?) {
        when (entry.role) {
            ModelRole.Speech -> writeSpeechCache(modelId)
            ModelRole.Polish -> writePolishCache(modelId)
        }
    }

    private suspend fun writeSpeechCache(modelId: String?) = writeCache(modelId, speech = true)

    private suspend fun writePolishCache(modelId: String?) = writeCache(modelId, speech = false)

    private suspend fun writeCache(modelId: String?, speech: Boolean) {
        try {
            if (speech) settings.setActiveSpeechModelId(modelId) else settings.setActivePolishModelId(modelId)
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            val fields = if (modelId == null) emptyMap() else mapOf("modelId" to modelId)
            AppLog.event(LogCode.SettingsWriteFailed, fields)
        }
    }

    private fun reject(modelId: ModelId, error: DownloadError): CommandResult {
        AppLog.event(
            LogCode.DownloadTransition,
            mapOf("modelId" to modelId.value, "state" to error.name),
        )
        return CommandResult.Rejected(error)
    }

    private fun log(modelId: ModelId, state: DownloadState) {
        AppLog.event(
            LogCode.DownloadTransition,
            mapOf("modelId" to modelId.value, "state" to state.name),
        )
    }
}



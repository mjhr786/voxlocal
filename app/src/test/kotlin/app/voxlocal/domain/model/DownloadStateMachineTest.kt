package app.voxlocal.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DownloadStateMachineTest {
    @Test
    fun legalTransitionsMatchTheCatalogRules() {
        assertApplied(DownloadState.NotDownloaded, DownloadEvent.Enqueue, DownloadState.Queued)
        assertApplied(DownloadState.Failed, DownloadEvent.Enqueue, DownloadState.Queued)
        assertApplied(DownloadState.Paused, DownloadEvent.Enqueue, DownloadState.Queued)
        assertApplied(DownloadState.Queued, DownloadEvent.TransferStarted, DownloadState.Downloading)
        assertApplied(
            DownloadState.Queued,
            DownloadEvent.PreconditionsFailed,
            DownloadState.Failed,
            failure = DownloadError.Offline,
            error = DownloadError.Offline,
        )
        assertApplied(DownloadState.Downloading, DownloadEvent.Progress, DownloadState.Downloading)
        assertApplied(DownloadState.Downloading, DownloadEvent.UserPaused, DownloadState.Paused)
        assertApplied(DownloadState.Downloading, DownloadEvent.BytesComplete, DownloadState.Verifying)
        assertApplied(
            DownloadState.Downloading,
            DownloadEvent.TransportFailed,
            DownloadState.Failed,
            failure = DownloadError.Http,
            error = DownloadError.Http,
        )
        assertApplied(
            DownloadState.Downloading,
            DownloadEvent.ProcessDied,
            DownloadState.Paused,
            error = DownloadError.ProcessDeath,
        )
        assertApplied(
            DownloadState.Verifying,
            DownloadEvent.ProcessDied,
            DownloadState.Paused,
            error = DownloadError.ProcessDeath,
        )
        assertApplied(
            DownloadState.Verifying,
            DownloadEvent.HashMatched,
            DownloadState.Downloaded,
            checksum = ChecksumResult.Match,
        )
        assertApplied(
            DownloadState.Verifying,
            DownloadEvent.HashMismatch,
            DownloadState.Failed,
            error = DownloadError.ChecksumMismatch,
            checksum = ChecksumResult.Mismatch,
        )
        assertApplied(DownloadState.Downloaded, DownloadEvent.Activate, DownloadState.Active)
        assertApplied(DownloadState.Active, DownloadEvent.Deactivate, DownloadState.Downloaded)
        assertApplied(DownloadState.Active, DownloadEvent.ActivateOther, DownloadState.Downloaded)
        assertApplied(DownloadState.Failed, DownloadEvent.Retry, DownloadState.Queued)
        listOf(
            DownloadState.Downloaded,
            DownloadState.Failed,
            DownloadState.NotDownloaded,
            DownloadState.Paused,
        ).forEach { state ->
            assertApplied(
                state,
                DownloadEvent.Delete,
                DownloadState.NotDownloaded,
                checksum = ChecksumResult.NotChecked,
            )
        }
        DownloadState.entries.filter { it != DownloadState.Active }.forEach { state ->
            assertApplied(
                state,
                DownloadEvent.Cancel,
                DownloadState.NotDownloaded,
                checksum = ChecksumResult.NotChecked,
            )
            assertApplied(
                state,
                DownloadEvent.Cancel,
                DownloadState.Downloaded,
                verified = true,
                checksum = ChecksumResult.Match,
            )
        }
    }

    @Test
    fun illegalTransitionsAreRejected() {
        assertRejected(DownloadState.Failed, DownloadEvent.Activate)
        assertRejected(DownloadState.Failed, DownloadEvent.HashMatched)
        assertRejected(DownloadState.Verifying, DownloadEvent.Activate)
        assertRejected(DownloadState.Downloading, DownloadEvent.Activate)
        assertRejected(DownloadState.Active, DownloadEvent.Delete)
        assertRejected(DownloadState.Active, DownloadEvent.Cancel)
        assertRejected(DownloadState.Queued, DownloadEvent.Enqueue)
        assertRejected(DownloadState.Downloading, DownloadEvent.Delete)
        assertRejected(DownloadState.Verifying, DownloadEvent.Delete)
        DownloadState.entries.forEach { state ->
            val result = DownloadStateMachine.on(state, DownloadEvent.Delete, inferenceIdle = false)
            assertTrue(result is Transition.Rejected)
            assertEquals(DownloadError.Busy, (result as Transition.Rejected).error)
        }
        val deactivate = DownloadStateMachine.on(
            DownloadState.Active,
            DownloadEvent.Deactivate,
            inferenceIdle = false,
        )
        assertEquals(DownloadError.Busy, (deactivate as Transition.Rejected).error)
    }

    private fun assertApplied(
        from: DownloadState,
        event: DownloadEvent,
        to: DownloadState,
        verified: Boolean = false,
        failure: DownloadError = DownloadError.Unknown,
        error: DownloadError? = null,
        checksum: ChecksumResult? = null,
    ) {
        val result = DownloadStateMachine.onOrThrow(
            state = from,
            event = event,
            verifiedFileExists = verified,
            failure = failure,
        )
        assertEquals(to, result.state)
        assertEquals(error, result.error)
        assertEquals(checksum, result.checksum)
    }

    private fun assertRejected(from: DownloadState, event: DownloadEvent) {
        assertTrue(DownloadStateMachine.on(from, event) is Transition.Rejected)
    }
}

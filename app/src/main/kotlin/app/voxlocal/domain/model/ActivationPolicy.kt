package app.voxlocal.domain.model

sealed interface PolicyDecision {
    data object Allow : PolicyDecision
    data class Deny(val error: DownloadError) : PolicyDecision
}

data class ActivationFacts(
    val entry: CatalogEntry,
    val state: DownloadState,
    val checksumResult: ChecksumResult,
    val remoteSize: Long?,
    val fileExists: Boolean,
    val fileLength: Long,
    val freshSha256: String?,
    val inferenceIdle: Boolean,
    val alreadySoleActive: Boolean,
)

object ActivationPolicy {
    fun decide(facts: ActivationFacts): PolicyDecision {
        val entry = facts.entry
        if (entry.isFixture) return PolicyDecision.Deny(DownloadError.FixtureBlocked)
        if (!engineMatches(entry)) return PolicyDecision.Deny(DownloadError.Incompatible)
        if (!facts.inferenceIdle) return PolicyDecision.Deny(DownloadError.Busy)
        val recheck = facts.state == DownloadState.Active && facts.alreadySoleActive
        if (facts.state != DownloadState.Downloaded && !recheck) {
            return PolicyDecision.Deny(DownloadError.Unknown)
        }
        if (!facts.fileExists) return PolicyDecision.Deny(DownloadError.MissingFile)
        val hashMatches = facts.freshSha256 != null &&
            facts.freshSha256.equals(entry.sha256Hex, ignoreCase = true)
        if (!hashMatches || facts.checksumResult != ChecksumResult.Match) {
            return PolicyDecision.Deny(DownloadError.ChecksumMismatch)
        }
        if (facts.remoteSize == null || facts.fileLength != entry.sizeBytes || facts.fileLength != facts.remoteSize) {
            return PolicyDecision.Deny(DownloadError.SizeMismatch)
        }
        return PolicyDecision.Allow
    }

    private fun engineMatches(entry: CatalogEntry): Boolean {
        if (entry.format != ShippingEngine.FORMAT || entry.abi != ShippingEngine.ABI) return false
        return when (entry.role) {
            ModelRole.Speech -> entry.engineId == ShippingEngine.ID
            ModelRole.Polish -> entry.engineId == PolishEngine.ID
        }
    }
}
